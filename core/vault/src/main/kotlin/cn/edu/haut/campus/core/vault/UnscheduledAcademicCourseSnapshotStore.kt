package cn.edu.haut.campus.core.vault

import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.PracticalCourseKey
import cn.edu.haut.campus.core.database.UnscheduledAcademicCourseEntity
import cn.edu.haut.campus.core.events.CanonicalJson
import cn.edu.haut.campus.core.model.ChangeKind
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.json.JsonValue

/** 课次删除的待排子记录。备份同步的行引用使用另一种键，由原行快照读取器处理。 */
internal class UnscheduledAcademicCourseSnapshotStore(database: HautDatabase) : EntitySnapshotStore {
    private val dao = database.campusDao()
    override val type = EntityType.UNSCHEDULED_ACADEMIC_COURSE

    override suspend fun read(ref: EntityRef): CanonicalJson? {
        require(ref.type == type) { "待排快照只能读取待排课程" }
        val key = PracticalCourseKey.fromExternalId(ref.id) ?: return null
        val row = dao.getUnscheduledCoursesSnapshot().singleOrNull { key.matches(it) } ?: return null
        return canonicalJsonOf(
            jsonObjectOf(
                "format" to JsonValue.Str(FORMAT),
                "termId" to JsonValue.Str(row.termId),
                "sourceKey" to JsonValue.Str(row.sourceKey),
                "sourceId" to jsonString(row.sourceId),
                "name" to JsonValue.Str(row.name),
                "teacher" to jsonString(row.teacher),
                "creditPlain" to jsonString(row.creditPlain),
                "rawWeeks" to JsonValue.Str(row.rawWeeks),
                "category" to JsonValue.Str(row.category),
                "syncedAtEpochMilli" to jsonLong(row.syncedAtEpochMilli)
            )
        )
    }

    override suspend fun apply(ref: EntityRef, snapshot: CanonicalJson?) {
        require(ref.type == type) { "待排快照只能恢复待排课程" }
        val key = requireNotNull(PracticalCourseKey.fromExternalId(ref.id)) { "待排课程引用缺少学期或来源键" }
        if (snapshot == null) {
            dao.deleteUnscheduledCourseByKey(key.termId, key.sourceKey)
            return
        }
        val root = parseCanonicalObject(snapshot)
        require(root.requiredString("format") == FORMAT) { "待排课程快照格式不受支持" }
        val row = UnscheduledAcademicCourseEntity(
            termId = root.requiredString("termId"),
            sourceKey = root.requiredString("sourceKey"),
            sourceId = root.nullableString("sourceId"),
            name = root.requiredString("name"),
            teacher = root.nullableString("teacher"),
            creditPlain = root.nullableString("creditPlain"),
            rawWeeks = root.requiredString("rawWeeks"),
            category = root.requiredString("category"),
            syncedAtEpochMilli = root.requiredLong("syncedAtEpochMilli")
        )
        require(key.matches(row)) { "待排课程快照的学期或来源键与引用不一致" }
        dao.upsertUnscheduledCourses(listOf(row))
    }

    /** 回放前比较子记录的 after，避免覆盖后来同步的行，也避免恢复已重新排课的实践课。 */
    suspend fun validateCourseRevert(
        change: EntityChange,
        current: CanonicalJson?,
        pendingChanges: List<EntityChange>
    ) {
        val ruleDeletion = change.op == ChangeKind.DELETED && change.actorDetail == "course-rule-delete"
        if (!ruleDeletion && pendingChanges.isEmpty()) return
        val key = practicalCourseKeyInSnapshot(change.before ?: change.after)
        if (key == null && pendingChanges.isEmpty()) return
        if (key == null || pendingChanges.size > 1 || current?.text != change.after?.text) {
            throw JournalRevertInvariantException("实践课已发生变化，无法安全撤销")
        }

        val ref = EntityRef(type, key.externalId, change.ref.scope)
        val pending = pendingChanges.singleOrNull()
        if (pending != null && pending.ref != ref) {
            throw JournalRevertInvariantException("待排记录的身份、学期或来源键与实践课不一致")
        }
        if (dao.getCoursesSnapshot().any { it.id != change.ref.id && key.matches(it) }) {
            throw JournalRevertInvariantException("实践课已有其他排课，无法安全撤销")
        }
        if (read(ref)?.text != pending?.after?.text) {
            // 历史记录只有课程快照，无从区分当次生成的待排与原有待排。
            val message = if (pending == null) "历史记录缺少待排归属，无法安全撤销"
            else "待排课程已发生变化，无法安全撤销"
            throw JournalRevertInvariantException(message)
        }
    }

    private companion object {
        const val FORMAT = "unscheduled-academic-course/v1"
    }
}
