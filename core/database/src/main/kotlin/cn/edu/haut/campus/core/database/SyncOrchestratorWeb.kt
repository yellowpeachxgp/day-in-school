package cn.edu.haut.campus.core.database

import androidx.room.withTransaction
import cn.edu.haut.campus.core.academic.UnscheduledAcademicCourse
import cn.edu.haut.campus.core.domain.ImportDiffEngine
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.ExamScheduleItem
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.ImportCourseCandidate
import cn.edu.haut.campus.core.model.ImportDiffPreview
import cn.edu.haut.campus.core.model.StudentProfile
import java.time.LocalDate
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
