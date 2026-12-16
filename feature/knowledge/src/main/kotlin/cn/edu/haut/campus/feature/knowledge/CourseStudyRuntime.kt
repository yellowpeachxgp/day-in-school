package cn.edu.haut.campus.feature.knowledge

import android.content.Context
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseReviewPlan
import cn.edu.haut.campus.core.knowledge.KnowledgeRepository
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.core.textextract.android.AndroidTextExtractors
import cn.edu.haut.campus.core.textextract.ocr.PaddleOcrConfig
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineInputProvider
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.CourseTimelineSource
import cn.edu.haut.campus.core.timeline.DefaultTimelineService
import cn.edu.haut.campus.core.timeline.ExamTimelineInputProvider
import cn.edu.haut.campus.core.timeline.ExamTimelineSnapshot
import cn.edu.haut.campus.core.timeline.ExamTimelineSource
import cn.edu.haut.campus.core.timeline.PersonalTimelineSource
import cn.edu.haut.campus.core.timeline.PracticeTimelineSource
import cn.edu.haut.campus.core.timeline.examStartAt
import cn.edu.haut.campus.core.vault.RoomPersonalEventTimelineInputProvider
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

internal data class StudyExam(val id: String, val label: String, val start: Instant)
internal data class StudyCourse(
    val association: CourseAssociation,
    val label: String,
    val exams: List<StudyExam>,
    val ambiguous: Boolean
)

/** 不要求配置问答。只有用户实际导入照片或文档时才加载本机抽取器。 */
internal class CourseStudyRuntime(context: Context, active: ActiveSession) : AutoCloseable {
    private val repository = active.repository
    val scope = repository.currentAccountScope
    val zone = repository.timeZone
    private val database = repository.currentAccountDatabase
    private val ocr = PaddleOcrConfig()
    val maxPhotoPixels = ocr.maxInputPixels
    private val extractor = lazy { AndroidTextExtractors.create(context.applicationContext, ocr) }
    private val port = object : TextExtractPort {
        override suspend fun extractImage(request: ImageExtractionRequest) = extractor.value.extractImage(request)
        override suspend fun extractPdf(request: PdfExtractionRequest) = extractor.value.extractPdf(request)
        override fun close() { if (extractor.isInitialized()) extractor.value.close() }
    }

    fun open() = KnowledgeRuntimeFactory.create(database, scope, port)

    override fun close() = port.close()

    private fun provenance(record: String) = DataProvenance(
        providerId = "local.room", schoolId = scope.schoolId, accountId = scope.accountId,
        sourceSystem = "account-database", sourceRecordId = record, completeness = SnapshotCompleteness.UNKNOWN,
        trust = VerificationLevel.UNVERIFIED, schemaVersion = 1
    )

    private suspend fun academicSnapshot(): CourseScheduleTimelineSnapshot {
        val timetable = repository.timetableRepository
        val terms = repository.termRepository
        return CourseScheduleTimelineSnapshot(
            zone, provenance("course-schedule"), 1,
            terms.termsFlow.first(), timetable.coursesFlow.first(), timetable.rulesFlow.first(),
            terms.periodTimesFlow.first(), terms.calendarOverridesFlow.first(), timetable.occurrenceOverridesFlow.first()
        )
    }

    suspend fun catalog(): List<StudyCourse> {
        val schedule = academicSnapshot()
        val exams = repository.examRepository.getExamSchedulesSnapshot()
        val courses = schedule.courses.associateBy { it.id }
        val terms = schedule.terms.associateBy { it.id }
        val today = LocalDate.now(zone)
        val school = (schedule.rules.map { it.courseId to it.termId } +
            schedule.occurrenceOverrides.mapNotNull { item -> item.courseId?.let { it to item.termId } })
            .distinct().mapNotNull { (id, termId) ->
                val course = courses[id] ?: return@mapNotNull null
                val week = terms[termId]?.let { ChronoUnit.WEEKS.between(it.startDate, today).toInt() + 1 } ?: 1
                CourseAssociation(id, course.name, course.externalId?.trim()?.takeIf(String::isNotBlank)?.take(128), termId, week.coerceIn(1, 60))
            }
        val saved = open().use { store ->
            store.listMaterials(scope).map { it.course } + store.listReviewTasks(scope).map { it.course }
        }
        val all = (school + saved).distinctBy { it.courseId to it.termId }
        return all.map { course ->
            val term = course.termId?.let(terms::get)
            val label = listOfNotNull(
                term?.displayName ?: course.termId ?: "本地课程", courses[course.courseId]?.teacher,
                course.courseCode?.takeIf { it.isNotBlank() }, "课程标识 " + course.courseId.takeLast(8)
            ).joinToString(" · ")
            val choices = exams.filter { exam ->
                course.termId == exam.termId && (exam.courseName.trim() == course.courseName.trim() ||
                    (exam.courseCode.isNotBlank() && exam.courseCode == course.courseCode))
            }.mapNotNull { exam ->
                val start = exam.examStartAt(zone)?.takeIf { it > Instant.now() } ?: return@mapNotNull null
                val time = exam.startTime?.toString() ?: "仅有日期，按当日零点截止"
                StudyExam(exam.id, "${exam.examDate} $time · ${exam.courseCode} ${exam.examBatchName} ${exam.rawRoom}", start)
            }.sortedBy { it.start }
            StudyCourse(course, label, choices, all.count {
                it.courseName == course.courseName && it.termId == course.termId
            } > 1)
        }.sortedWith(compareByDescending<StudyCourse> { terms[it.association.termId]?.current == true }
            .thenBy { it.association.courseName }.thenBy { it.label })
    }

    suspend fun plan(store: KnowledgeRepository, course: CourseAssociation, exam: StudyExam? = null): CourseReviewPlan {
        val schedule = academicSnapshot()
        val exams = repository.examRepository.getExamSchedulesSnapshot()
        if (exam != null) require(exams.any {
            it.id == exam.id && it.termId == course.termId && it.examStartAt(zone) == exam.start && exam.start > Instant.now()
        })
        val classes = CourseScheduleTimelineInputProvider { _, _ -> flowOf(schedule) }
        val tests = ExamTimelineInputProvider { _, _ ->
            flowOf(ExamTimelineSnapshot(zone, provenance("exam-schedule"), 1, exams))
        }
        return CourseReviewPlan(store, scope, course, zone, DefaultTimelineService(
            CourseTimelineSource(classes), PracticeTimelineSource(classes), ExamTimelineSource(tests),
            PersonalTimelineSource(RoomPersonalEventTimelineInputProvider(database, scope))
        ))
    }
}
