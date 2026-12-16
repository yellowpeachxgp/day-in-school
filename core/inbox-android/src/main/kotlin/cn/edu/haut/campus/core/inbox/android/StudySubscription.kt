package cn.edu.haut.campus.core.inbox.android

import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.inbox.StudyBucket
import cn.edu.haut.campus.core.inbox.StudySource
import cn.edu.haut.campus.core.inbox.StudyStatus
import cn.edu.haut.campus.core.inbox.StudyTask
import cn.edu.haut.campus.core.inbox.StudyTextSource
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StudyRecord(
    val task: StudyTask,
    val confirmedAt: Instant,
    val revision: UUID = UUID.randomUUID()
)

data class StudyBoard(
    val records: List<StudyRecord>,
    val scheduled: Map<UUID, Int>,
    val notificationsAllowed: Boolean,
    val schedulerAvailable: Boolean
)

internal data class StudyAlarm(val id: UUID, val revision: UUID, val minutes: Int)

internal interface StudyReminderPort {
    fun allowed(): Boolean
    fun pending(): List<StudyAlarm>
    fun enqueue(revision: UUID, minutes: Int, delayMs: Long)
    fun cancel(revision: UUID)
    suspend fun clear()
    fun post(revision: UUID)
}

/** 会话锁 → 擦除屏障 → 短事务。系统排程留在本机，导入备份不会启动提醒。 */
class StudySubscription internal constructor(
    private val runtime: InboxRuntime,
    database: HautDatabase,
    private val reminders: StudyReminderPort,
    private val now: () -> Instant = Instant::now,
    private val source: StudySource = StudyTextSource
) {
    private val store = StudyStore(database, runtime.scope)

    fun preview(text: String): List<StudyTask> = source.preview(text, runtime.zone())

    private suspend fun <T : Any> access(generation: Long, block: suspend () -> T): T =
        withContext(Dispatchers.IO) { checkNotNull(runtime.withCurrentSession(generation, block)) }

    suspend fun read(generation: Long): StudyBoard = access(generation) {
        val records = store.read()
        val alarms = try {
            if (records.isEmpty()) emptyList() else reminders.pending()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            null
        }
        StudyBoard(
            records,
            alarms.orEmpty().associate { it.revision to it.minutes },
            reminders.allowed(),
            alarms != null
        )
    }

    /** 确认时重解析本人预览的原文，拒绝旧页面覆盖新数据。未在本次摘录里出现的课程保留。 */
    suspend fun confirm(generation: Long, expected: List<StudyRecord>, text: String) = access(generation) {
        val updates = preview(text)
        val merged = expected.associateByTo(linkedMapOf()) { it.task.key }
        val confirmed = now()
        for (task in updates) {
            if (merged[task.key]?.task != task) merged[task.key] = StudyRecord(task, confirmed)
        }
        save(expected, merged.values.toList())
    }

    suspend fun remove(generation: Long, expected: List<StudyRecord>, revision: UUID) = access(generation) {
        save(expected, expected.filterNot { it.revision == revision })
    }

    suspend fun unsubscribe(generation: Long, expected: List<StudyRecord>) = access(generation) {
        store.replace(expected, emptyList())
        reminders.clear()
    }

    private suspend fun save(expected: List<StudyRecord>, next: List<StudyRecord>) {
        store.replace(expected, next)
        val kept = next.mapTo(hashSetOf()) { it.revision }
        // 即使系统取消失败，旧回调也无法命中新版本。
        val removed = expected.filterNot { it.revision in kept }
        if (removed.isNotEmpty()) {
            val pending = reminders.pending().mapTo(hashSetOf()) { it.revision }
            removed.filter { it.revision in pending }.forEach { reminders.cancel(it.revision) }
        }
    }

    suspend fun setReminder(generation: Long, revision: UUID, minutes: Int?) = access(generation) {
        val record = store.read().single { it.revision == revision }
        if (minutes == null) {
            reminders.cancel(revision)
        } else {
            check(reminders.allowed())
            val current = now()
            val trigger = checkNotNull(record.task.trigger(current, minutes))
            reminders.enqueue(revision, minutes, trigger.toEpochMilli() - current.toEpochMilli())
        }
    }

    /** 返回 false 仅表示唤醒过早。再次读取实际队列，替换、撤销、过期及旧身份全部静默结束。 */
    internal suspend fun deliver(generation: Long, id: UUID): Boolean = access(generation) {
        val alarm = reminders.pending().singleOrNull { it.id == id } ?: return@access true
        val records = store.read()
        val row = records.singleOrNull { it.revision == alarm.revision } ?: return@access true
        val deadline = row.task.deadline ?: return@access true
        val current = now()
        if (alarm.minutes !in listOf(10, 60) || row.task.bucket(current) != StudyBucket.TODO) return@access true
        if (current < deadline.minusSeconds(alarm.minutes * 60L)) return@access false
        if (reminders.allowed()) {
            // 在通知前消费本版本。进程在提交系统后被杀，重试也不能再次投递。
            store.replace(records, records.map { if (it == row) it.copy(revision = UUID.randomUUID()) else it })
            if (now() < deadline) reminders.post(row.revision)
        }
        true
    }
}

private class StudyStore(private val database: HautDatabase, private val scope: SchoolAccountScope) {
    private val owner = EntityRef(EntityType.INBOX_ITEM, StudyTextSource.ID, scope)
    private val mime = "application/vnd.dayinschool.study-tasks+json"
    private val blobs = VaultBlobStore(database)

    suspend fun read(): List<StudyRecord> = database.withTransaction { snapshot().second }

    suspend fun replace(expected: List<StudyRecord>, next: List<StudyRecord>) = database.withTransaction {
        val (previous, records) = snapshot()
        check(expected == records)
        if (next == records) return@withTransaction
        require(next.size <= 500)
        if (next.isNotEmpty()) blobs.put(encode(next), mime, scope, owner)
        if (previous != null) check(blobs.delete(previous, scope))
    }

    private suspend fun snapshot(): Pair<String?, List<StudyRecord>> {
        val rows = database.vaultDao().getBlobMetadataForOwner(
            scope.schoolId.value, scope.accountId.value, scope.profileId.value, owner.type.name, owner.id, mime
        ).filter { it.scopeCampusId == scope.campusId?.value }
        if (rows.isEmpty()) return null to emptyList()
        val row = rows.single()
        require(row.byteCount in 1..2_000_000L)
        val bytes = checkNotNull(blobs.get(row.blobId, scope)).content()
        check(Digests.sha256Hex(bytes) == row.sha256)
        val root = Json.parse(bytes.decodeToString())
        require(root.str("schema") == "study-tasks/v1")
        val records = requireNotNull(root.arr("records")).map { item ->
            val task = StudyTask(
                requireNotNull(item.str("course")),
                item.str("assignment"),
                StudyStatus.valueOf(requireNotNull(item.str("status"))),
                item.str("progress"),
                item.str("deadline")?.let(Instant::parse)
            )
            StudyRecord(
                task, Instant.parse(requireNotNull(item.str("confirmed"))),
                UUID.fromString(requireNotNull(item.str("revision")))
            )
        }
        require(records.size in 1..500)
        require(records.distinctBy { it.task.key }.size == records.size)
        require(records.distinctBy { it.revision }.size == records.size)
        require(encode(records).contentEquals(bytes))
        return row.blobId to records
    }

    private fun encode(records: List<StudyRecord>): ByteArray = Json.canonical(
        JsonValue.Obj(mapOf(
            "schema" to JsonValue.Str("study-tasks/v1"),
            "records" to JsonValue.Arr(records.map { row ->
                JsonValue.Obj(buildMap {
                    put("course", JsonValue.Str(row.task.course))
                    row.task.assignment?.let { put("assignment", JsonValue.Str(it)) }
                    put("status", JsonValue.Str(row.task.status.name))
                    row.task.progress?.let { put("progress", JsonValue.Str(it)) }
                    row.task.deadline?.let { put("deadline", JsonValue.Str(it.toString())) }
                    put("confirmed", JsonValue.Str(row.confirmedAt.toString()))
                    put("revision", JsonValue.Str(row.revision.toString()))
                })
            })
        ))
    ).encodeToByteArray()
}
