package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.community.CommunityCacheDirectories
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FacilityRadarLocalDirectories {
    /**
     * 收藏与手动计时是 Profile 私有数据。目录放在 community cache 的 account 分区下，
     * ProfileDataWiper 现有的 community-cache wipe 会连同父目录原子删除；不新增 Room 表。
     */
    fun rootForProfile(filesDir: File, profileId: String): File =
        File(CommunityCacheDirectories.rootForProfile(filesDir, profileId), "facility-radar")
}

interface FacilityFavoritesStore {
    suspend fun read(): Set<String>
    suspend fun write(favorites: Set<String>)
}

interface FacilityTimerStore {
    suspend fun read(): List<FacilityTimer>
    suspend fun write(timers: List<FacilityTimer>)
}

data class FacilityLocalStores(
    val favorites: FacilityFavoritesStore,
    val timers: FacilityTimerStore,
) {
    companion object {
        fun fileBacked(filesDir: File, profileId: String): FacilityLocalStores {
            val root = FacilityRadarLocalDirectories.rootForProfile(filesDir, profileId)
            return FacilityLocalStores(
                favorites = FileFacilityFavoritesStore(root),
                timers = FileFacilityTimerStore(root),
            )
        }
    }
}

internal object FacilityLocalIo {
    private val locks = ConcurrentHashMap<String, Any>()

    fun lockFor(file: File): Any = locks.computeIfAbsent(file.absoluteFile.toPath().normalize().toString()) { Any() }

    fun writeAtomic(file: File, value: JsonValue) {
        val parent = file.parentFile ?: throw IOException("缺少本地目录")
        if (!parent.exists() && !parent.mkdirs()) throw IOException("无法创建设施雷达本地目录")
        val bytes = Json.canonical(value).toByteArray(Charsets.UTF_8)
        if (bytes.size > 256 * 1024) throw IOException("设施雷达本地数据超过 256KiB 上限")
        val temp = File(parent, file.name + ".tmp")
        try {
            Files.write(temp.toPath(), bytes)
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (temp.exists() && !temp.delete()) throw IOException("设施雷达临时文件清理失败")
        }
    }

    fun readObject(file: File): JsonValue.Obj? {
        if (!file.isFile) return null
        if (file.length() > 256 * 1024) throw IOException("设施雷达本地数据超过 256KiB 上限")
        val parsed = try {
            Json.parse(file.readText(Charsets.UTF_8)).asObjOrNull
        } catch (error: Exception) {
            throw IOException("设施雷达本地数据损坏，已 fail-closed", error)
        }
        return parsed ?: throw IOException("设施雷达本地数据根节点必须是对象")
    }
}

class FileFacilityFavoritesStore internal constructor(
    private val rootDir: File,
) : FacilityFavoritesStore {
    private val file = File(rootDir, "favorites.json")

    override suspend fun read(): Set<String> = withContext(Dispatchers.IO) {
        synchronized(FacilityLocalIo.lockFor(file)) {
            val root = FacilityLocalIo.readObject(file) ?: return@synchronized emptySet<String>()
            if (root.number("schema_version") != 1L) throw IOException("设施收藏 schema 不受支持")
            val refs = root.array("favorites").map { it.stringOrNull() ?: throw IOException("设施收藏包含非字符串") }
            validateRefs(refs)
            refs.toSet()
        }
    }

    override suspend fun write(favorites: Set<String>) = withContext(Dispatchers.IO) {
        require(favorites.size <= 200) { "收藏设施最多 200 个" }
        validateRefs(favorites.toList())
        synchronized(FacilityLocalIo.lockFor(file)) {
            FacilityLocalIo.writeAtomic(
                file,
                JsonValue.Obj(
                    linkedMapOf(
                        "schema_version" to JsonValue.Num("1"),
                        "favorites" to JsonValue.Arr(favorites.sorted().map { JsonValue.Str(it) }),
                    ),
                ),
            )
        }
        Unit
    }

    private fun validateRefs(refs: List<String>) {
        require(refs.distinct().size == refs.size) { "收藏设施 placeRef 重复" }
        refs.forEach { ref ->
            require(ref.length <= 256 && ref.split('/').size == 4) { "收藏设施 placeRef 形状非法" }
        }
    }
}

class FileFacilityTimerStore internal constructor(
    private val rootDir: File,
) : FacilityTimerStore {
    private val file = File(rootDir, "timers.json")

    override suspend fun read(): List<FacilityTimer> = withContext(Dispatchers.IO) {
        synchronized(FacilityLocalIo.lockFor(file)) {
            val root = FacilityLocalIo.readObject(file) ?: return@synchronized emptyList<FacilityTimer>()
            if (root.number("schema_version") != 1L) throw IOException("设施计时 schema 不受支持")
            root.array("timers").map { decodeTimer(it.asObjOrNull ?: throw IOException("设施计时条目必须是对象")) }
                .sortedBy { it.dueAtEpochMs }
        }
    }

    override suspend fun write(timers: List<FacilityTimer>) = withContext(Dispatchers.IO) {
        require(timers.size <= 100) { "设施计时最多保留 100 条" }
        require(timers.map { it.timerId }.distinct().size == timers.size) { "设施计时 ID 重复" }
        synchronized(FacilityLocalIo.lockFor(file)) {
            FacilityLocalIo.writeAtomic(
                file,
                JsonValue.Obj(
                    linkedMapOf(
                        "schema_version" to JsonValue.Num("1"),
                        "timers" to JsonValue.Arr(timers.sortedBy { it.dueAtEpochMs }.map(::encodeTimer)),
                    ),
                ),
            )
        }
        Unit
    }

    private fun encodeTimer(timer: FacilityTimer): JsonValue.Obj = JsonValue.Obj(
        linkedMapOf(
            "timer_id" to JsonValue.Str(timer.timerId),
            "place_ref" to JsonValue.Str(timer.placeRef),
            "facility_name" to JsonValue.Str(timer.facilityName),
            "kind" to JsonValue.Str(timer.kind.wireName),
            "duration_minutes" to JsonValue.Num(timer.durationMinutes.toString()),
            "started_at_epoch_ms" to JsonValue.Num(timer.startedAtEpochMs.toString()),
            "due_at_epoch_ms" to JsonValue.Num(timer.dueAtEpochMs.toString()),
            "status" to JsonValue.Str(timer.status.wireName),
            "completed_at_epoch_ms" to (timer.completedAtEpochMs?.let { JsonValue.Num(it.toString()) } ?: JsonValue.Null),
            "cancelled_at_epoch_ms" to (timer.cancelledAtEpochMs?.let { JsonValue.Num(it.toString()) } ?: JsonValue.Null),
            "reminder" to JsonValue.Str(timer.reminder.name),
        ),
    )

    private fun decodeTimer(obj: JsonValue.Obj): FacilityTimer = FacilityTimer(
        timerId = obj.requiredString("timer_id"),
        placeRef = obj.requiredString("place_ref"),
        facilityName = obj.requiredString("facility_name"),
        kind = FacilityTimerKind.fromWire(obj.requiredString("kind")),
        durationMinutes = obj.requiredLong("duration_minutes").toInt(),
        startedAtEpochMs = obj.requiredLong("started_at_epoch_ms"),
        dueAtEpochMs = obj.requiredLong("due_at_epoch_ms"),
        status = FacilityTimerStatus.fromWire(obj.requiredString("status")),
        completedAtEpochMs = obj.fields["completed_at_epoch_ms"]?.longOrNull(),
        cancelledAtEpochMs = obj.fields["cancelled_at_epoch_ms"]?.longOrNull(),
        reminder = when (val saved = obj.fields["reminder"]?.let { obj.requiredString("reminder") }) {
            null -> FacilityTimerReminder.NONE
            // 旧认领状态无法区分已经清除的通知，保留它的防重语义。
            "CLAIMED" -> FacilityTimerReminder.PUBLISHED
            else -> FacilityTimerReminder.valueOf(saved)
        },
    )

    private fun JsonValue.Obj.requiredString(key: String): String =
        fields[key]?.stringOrNull()?.takeIf { it.isNotBlank() } ?: throw IOException("设施计时缺少字符串字段: " + key)

    private fun JsonValue.Obj.requiredLong(key: String): Long =
        fields[key]?.longOrNull() ?: throw IOException("设施计时缺少整数字段: " + key)
}

private fun JsonValue.Obj.number(key: String): Long? = fields[key]?.longOrNull()
private fun JsonValue.Obj.array(key: String): List<JsonValue> =
    fields[key]?.asArrOrNull?.items ?: throw IOException("设施雷达本地数据缺少数组字段: " + key)
private fun JsonValue.longOrNull(): Long? = (this as? JsonValue.Num)?.literal?.toLongOrNull()
