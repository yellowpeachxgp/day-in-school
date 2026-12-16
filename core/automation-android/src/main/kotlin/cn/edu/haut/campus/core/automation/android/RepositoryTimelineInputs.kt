package cn.edu.haut.campus.core.automation.android

import cn.edu.haut.campus.core.automation.CourseCampusPort
import cn.edu.haut.campus.core.automation.CourseCampuses
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.timeline.CourseOccurrenceTimelineMetadata
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineInputProvider
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.ExamTimelineInputProvider
import cn.edu.haut.campus.core.timeline.ExamTimelineSnapshot
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineEvent
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** Room 快照到 Timeline 输入的窄适配；每次调度/求值重新取快照，不在后台常驻监听。 */
class RepositoryCourseScheduleTimelineInputProvider(
    private val repository: CampusRepository,
    private val scope: SchoolAccountScope,
    private val zone: ZoneId
) : CourseScheduleTimelineInputProvider {
    override fun observe(scope: SchoolAccountScope, window: TimeWindow): Flow<CourseScheduleTimelineSnapshot> = flow {
        require(scope == this@RepositoryCourseScheduleTimelineInputProvider.scope) { "课程 Timeline 输入 scope 不一致" }
        val data = repository.timetableRepository.getDirectScheduleDataSnapshot()
        emit(
            CourseScheduleTimelineSnapshot(
                zone = zone,
                provenance = localProvenance(scope, "course-schedule"),
                revision = 1L,
                terms = listOfNotNull(data.term),
                courses = data.courses,
                rules = data.rules,
                periodTimes = data.periodTimes,
                calendarOverrides = data.calendarOverrides,
                occurrenceOverrides = data.occurrenceOverrides
            )
        )
    }
}

class RepositoryExamTimelineInputProvider(
    private val repository: CampusRepository,
    private val scope: SchoolAccountScope,
    private val zone: ZoneId
) : ExamTimelineInputProvider {
    override fun observe(scope: SchoolAccountScope, window: TimeWindow): Flow<ExamTimelineSnapshot> = flow {
        require(scope == this@RepositoryExamTimelineInputProvider.scope) { "考试 Timeline 输入 scope 不一致" }
        emit(
            ExamTimelineSnapshot(
                zone = zone,
                provenance = localProvenance(scope, "exam-schedule"),
                revision = 1L,
                exams = repository.examRepository.getExamSchedulesSnapshot()
            )
        )
    }
}

private fun localProvenance(scope: SchoolAccountScope, record: String): DataProvenance = DataProvenance(
    providerId = "local.room",
    schoolId = scope.schoolId,
    accountId = scope.accountId,
    sourceSystem = "account-database",
    sourceRecordId = record,
    completeness = SnapshotCompleteness.UNKNOWN,
    trust = VerificationLevel.SOURCE_CONFIRMED,
    schemaVersion = 1
)

/** 课表投影与用户维护的楼宇目录按稳定楼号关联。没有楼号时保留未知，不用档案校区冒充目的地。 */
internal class RepositoryCourseCampusPort(
    private val scope: SchoolAccountScope,
    private val buildings: Flow<List<Building>>,
    private val selectedCampus: suspend () -> String
) : CourseCampusPort {
    override suspend fun resolve(scope: SchoolAccountScope, event: TimelineEvent, origin: CampusId?): CourseCampuses {
        if (scope != this.scope || event.scope != scope) return CourseCampuses(null, null)
        val catalog = buildings.first()
        val buildingId = event.sourceMetadata[CourseOccurrenceTimelineMetadata.BUILDING_ID]
        val building = catalog.singleOrNull { it.id == buildingId }
        val mapped = campus(building?.campusId)
        val place = campus(event.place?.campusId?.value)
        val destination = if (place != null && mapped != null && mapped != place) null else place ?: mapped
        val from = campus(origin?.value ?: scope.campusId?.value ?: selectedCampus())
        val known = from != null && (from == campus(scope.campusId?.value) || catalog.any { campus(it.campusId) == from })
        return CourseCampuses(from.takeIf { known }, destination)
    }

    private fun campus(raw: String?): CampusId? = raw?.trim()?.takeUnless { it.isBlank() || it == "auto" }?.let {
        val canonical = if (scope.schoolId == SchoolDirectory.HAUT_SCHOOL_ID && it in setOf("lianhuajie", "songshanlu")) "haut-$it" else it
        CampusId(canonical)
    }
}
