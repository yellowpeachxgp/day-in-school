package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import cn.edu.haut.campus.core.academic.UnscheduledAcademicCourse
import cn.edu.haut.campus.core.domain.ImportDiffEngine
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ExamScheduleItem
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.ImportCourseCandidate
import cn.edu.haut.campus.core.model.ImportDiffPreview
import cn.edu.haut.campus.core.model.StudentProfile
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first

/** 只有完整读取才携带可写入的行。完整空列表与未读完、读取失败有不同的删除语义。 */
sealed class WebAcademicRows<out T>(val rowsOrNull: List<T>?) {
    class Complete<T>(rows: List<T>) : WebAcademicRows<T>(rows.toList())
    data object Partial : WebAcademicRows<Nothing>(null)
    data object Failed : WebAcademicRows<Nothing>(null)
}

data class WebAcademicSnapshot(
    val termId: String,
    val timetable: WebAcademicRows<ImportCourseCandidate>,
    val practices: WebAcademicRows<UnscheduledAcademicCourse>,
    val grades: WebAcademicRows<GradeAttempt>,
    val targetExams: WebAcademicRows<ExamScheduleItem>,
    val otherExams: WebAcademicRows<ExamScheduleItem>,
    val calendar: Pair<LocalDate, Int>? = null,
    val studentProfile: StudentProfile? = null,
    val viewingTermId: String? = null
) {
    val complete: Boolean
        get() = listOf(timetable, practices, grades, targetExams, otherExams).all { it.rowsOrNull != null }

    val hasUpdates: Boolean
        get() = timetable.rowsOrNull != null || grades.rowsOrNull != null ||
            targetExams.rowsOrNull != null || !otherExams.rowsOrNull.isNullOrEmpty()
}

internal data class WebTimetablePreview(
    val diff: ImportDiffPreview,
    val pending: Set<UnscheduledAcademicCourseEntity>,
    val overrides: Set<OccurrenceOverrideEntity>,
    val term: TermEntity?
)

/** 差异计算只看同一学期的教务常规课，排好的实践课、文件课和手填课均不参与匹配或删除。 */
internal suspend fun CampusRepositoryEnvironment.previewWebTimetable(
    termId: String,
    candidates: List<ImportCourseCandidate>
): WebTimetablePreview = database.withTransaction {
    val courses = dao.getCoursesSnapshot().filter {
        it.source == CourseSource.OFFICIAL_JW.name && it.externalId?.startsWith("sjk:") != true
    }
    val ids = courses.mapTo(mutableSetOf()) { it.id }
    val rules = dao.getRulesSnapshot().filter { it.termId == termId && it.courseId in ids }
    val diff = ImportDiffEngine.computeDiff(
        termId = termId,
        source = CourseSource.OFFICIAL_JW,
        existingCourses = courses.map { it.toDomain() },
        existingRules = rules.map { it.toDomain() },
        incomingCandidates = candidates
    )
    WebTimetablePreview(
        diff,
        dao.getUnscheduledCoursesSnapshot().filter { it.termId == termId }.toSet(),
        dao.getOccurrenceOverridesSnapshot().filter { it.termId == termId }.toSet(),
        dao.observeTerms().first().find { it.id == termId }
    )
}

internal suspend fun CampusDao.requireCurrentWebTimetable(preview: WebTimetablePreview) {
    val termId = preview.diff.termId
    if (getUnscheduledCoursesSnapshot().filter { it.termId == termId }.toSet() != preview.pending ||
        getOccurrenceOverridesSnapshot().filter { it.termId == termId }.toSet() != preview.overrides ||
        observeTerms().first().find { it.id == termId } != preview.term
    ) throw CourseImportConflictException()
}

/** 仅替换教务来源。与手填行同主键时保留整份旧成绩，避免先删后发现无法写全。 */
internal suspend fun CampusRepositoryEnvironment.replaceWebGrades(attempts: List<GradeAttempt>): Boolean {
    val incoming = attempts.associateBy { it.id }
    if (incoming.size != attempts.size || attempts.any { it.source != CourseSource.OFFICIAL_JW }) return false
    val applied = database.withTransaction {
        val existing = dao.getGradeAttemptsSnapshot()
        val official = existing.filter { it.source == CourseSource.OFFICIAL_JW.name }
        if (existing.any { row ->
                row.id in incoming && (row.source != CourseSource.OFFICIAL_JW.name || row.termId != incoming[row.id]?.termId)
            }
        ) {
            return@withTransaction false
        }
        val removed = official.filterNot { it.id in incoming }
        academicEntityWritePort.writeMany(
            refsProvider = {
                (removed.map { it.id } + incoming.keys).map { academicRef(EntityType.GRADE_ATTEMPT, it) }
            },
            actor = Actor.SYNC,
            actorDetail = "web-grades-import",
            writeGroupId = "web-grades-import:" + UUID.randomUUID().toString()
        ) {
            removed.forEach { dao.deleteGradeAttemptById(it.id) }
            dao.upsertGradeAttempts(attempts.map { it.toEntity() })
        }
        true
    }
    if (applied) {
        preferences.edit {
            it[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] = true
            it[CampusRepositoryPrefKeys.CLEAN_BASE_V2] = true
            it.remove(CampusRepositoryPrefKeys.OFFICIAL_GPA)
            it.remove(CampusRepositoryPrefKeys.OFFICIAL_GPA_NOTE)
        }
    }
    return applied
}

/** 目标学期以单独查询为准。跨学期查询仅涉及明确返回的其他学期，不凭缺席推断清空。 */
internal suspend fun CampusRepositoryEnvironment.replaceWebExams(
    incoming: List<ExamScheduleItem>,
    targetTermId: String,
    targetOnly: Boolean
): Boolean {
    if (!targetOnly && incoming.isEmpty()) return true
    if (incoming.any {
            it.termId.isBlank() || (it.termId == targetTermId) != targetOnly ||
                (it.originTermId != null && it.originTermId != it.termId)
        }
    ) return false
    val ids = incoming.associate { it.id to it.termId }
    if (ids.size != incoming.size) return false
    val terms = if (targetOnly) setOf(targetTermId) else ids.values.toSet()
    val applied = database.withTransaction {
        val existing = dao.getExamSchedulesSnapshot()
        // 无来源的旧行可能是手填记录。即使主键碰撞，也不能直接用学校结果覆盖。
        if (existing.any { it.id in ids && (it.originTermId != it.termId || it.termId != ids[it.id]) }) {
            return@withTransaction false
        }
        val removed = existing.filter { it.termId in terms && it.originTermId == it.termId && it.id !in ids }
        academicEntityWritePort.writeMany(
            refsProvider = {
                (removed.map { it.id } + ids.keys).map { academicRef(EntityType.EXAM, it) }
            },
            actor = Actor.SYNC,
            actorDetail = "web-exams-import",
            writeGroupId = "web-exams-import:" + UUID.randomUUID().toString()
        ) {
            removed.forEach { dao.deleteExamScheduleById(it.id) }
            dao.upsertExamSchedules(incoming.map { it.toEntity().copy(originTermId = it.termId) })
        }
        true
    }
    if (applied) notifyScheduleOrPolicyChanged("EXAMS_IMPORTED")
    return applied
}
