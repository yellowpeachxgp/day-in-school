package cn.edu.haut.campus.feature.map.replay

import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.BuildingAlias
import cn.edu.haut.campus.core.model.BuildingMatchStatus
import cn.edu.haut.campus.core.model.CalendarOverride
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.ExamScheduleItem
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.timeline.CourseOccurrenceTimelineMetadata
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineInputProvider
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.CourseTimelineSource
import cn.edu.haut.campus.core.timeline.DefaultTimelineService
import cn.edu.haut.campus.core.timeline.ExamTimelineInputProvider
import cn.edu.haut.campus.core.timeline.ExamTimelineSnapshot
import cn.edu.haut.campus.core.timeline.ExamTimelineSource
import cn.edu.haut.campus.core.timeline.PersonalEventTimelineInputProvider
import cn.edu.haut.campus.core.timeline.PersonalTimelineSource
import cn.edu.haut.campus.core.timeline.PracticeTimelineSource
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineEvent
import cn.edu.haut.campus.core.timeline.TimelineFilter
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineSource
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import cn.edu.haut.campus.core.vault.RoomPersonalEventTimelineInputProvider
import cn.edu.haut.campus.feature.map.state.MapPlaceTargetResolver
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

/**
 * TimelineEvent → 回放输入的映射与教室→楼宇解析。
 *
 * 课程/实践课从 sourceMetadata 取 rawRoom/buildingId 证据；考试行 rawRoom 不进
 * Timeline 信封，由装配层按事件 stableKey（考试行 ID）从仓库考试表补齐；
 * 办事只用校园图中同校的稳定楼栋引用，线上截止和只有校区信息的步骤不参与路线。
 */
internal object DayReplayTimelineMapper {

    fun toStopInput(
        event: TimelineEvent,
        zone: ZoneId,
        examRoomsById: Map<String, String>
    ): DayReplayStopInput {
        val input = mapEvent(event, zone, examRoomsById)
        if (event.kind != TimelineKind.PROCEDURE_STEP || event.timeSemantics == TimelineTimeSemantics.DEADLINE) return input
        val ref = event.place ?: return input
        // 已知楼栋及校区级提示沿用地图的映射。更细的地点只能沿校园图找到所属楼栋。
        if (input.campusIdHint != null) return input
        val building = MapPlaceTargetResolver.enclosingBuilding(ref, event.scope.schoolId)
        // 明确登记了地点但无法核实时仍保留一次到访，两侧路段均未知，不能跨过该点连线。
        return input.copy(
            timeOnly = false,
            buildingIdHint = building?.legacyBuildingId,
            campusIdHint = building?.campusId?.value
        )
    }

    private fun mapEvent(
        event: TimelineEvent,
        zone: ZoneId,
        examRoomsById: Map<String, String>
    ): DayReplayStopInput {
        val metadata = event.sourceMetadata
        val rawRoom = when (event.kind) {
            TimelineKind.COURSE, TimelineKind.PRACTICE -> metadata[CourseOccurrenceTimelineMetadata.RAW_ROOM]
            TimelineKind.EXAM -> examRoomsById[event.id.stableKey]
            else -> null
        }
        val procedurePlace = if (event.kind == TimelineKind.PROCEDURE_STEP) {
            event.place?.takeIf { it.schoolId == event.scope.schoolId }?.let {
                MapPlaceTargetResolver.resolve(it.id, event.scope.schoolId)
            }
        } else null
        val buildingHint = when (event.kind) {
            TimelineKind.PROCEDURE_STEP -> procedurePlace?.legacyBuildingId
            TimelineKind.COURSE, TimelineKind.PRACTICE -> metadata[CourseOccurrenceTimelineMetadata.BUILDING_ID]
            else -> null
        }
        val start = minuteOfDay(event.start, zone)
        return DayReplayStopInput(
            eventId = event.id.value,
            kind = event.kind,
            title = event.title,
            startMinute = start,
            endMinute = event.end?.let { endMinuteOfDay(event.start, it, zone) }?.takeIf { it > start },
            rawRoom = rawRoom?.ifBlank { null },
            buildingIdHint = buildingHint?.ifBlank { null },
            status = event.status,
            campusIdHint = procedurePlace?.campusId?.value,
            timeOnly = event.timeSemantics == TimelineTimeSemantics.DEADLINE ||
                event.kind == TimelineKind.OPPORTUNITY_MILESTONE ||
                (event.kind == TimelineKind.PROCEDURE_STEP && buildingHint == null) ||
                (event.kind == TimelineKind.PERSONAL && event.place == null)
        )
    }

    fun isOnDate(event: TimelineEvent, date: LocalDate, zone: ZoneId): Boolean =
        event.start.atZone(zone).toLocalDate() == date

    private fun minuteOfDay(instant: Instant, zone: ZoneId): Int {
        val local = instant.atZone(zone)
        return local.hour * 60 + local.minute
    }

    /** end 落到次日时按 +1440 延续，保证同一天开始的事件停留窗单调。 */
    private fun endMinuteOfDay(start: Instant, end: Instant, zone: ZoneId): Int {
        val startDate = start.atZone(zone).toLocalDate()
        val endLocal = end.atZone(zone)
        val dayOffset = (endLocal.toLocalDate().toEpochDay() - startDate.toEpochDay()).toInt()
        return dayOffset * 1440 + endLocal.hour * 60 + endLocal.minute
    }
}

/** 教室/楼宇证据 → [Building] 的保守解析：只有 EXACT_VERIFIED 才采用，模糊匹配不猜测。 */
internal fun resolveReplayBuilding(
    input: DayReplayStopInput,
    buildingsById: Map<String, Building>,
    buildings: List<Building>,
    aliases: List<BuildingAlias>
): Building? {
    if (input.timeOnly) return null
    input.buildingIdHint?.let { hint ->
        val campus = input.campusIdHint
        if (campus != null) {
            return buildings.singleOrNull {
                it.id == hint && normalizedReplayCampusKey(it.campusId) == normalizedReplayCampusKey(campus)
            }
        }
        buildingsById[hint]?.let { return it }
    }
    val room = input.rawRoom?.takeIf { it.isNotBlank() } ?: return null
    val resolution = ClassroomBuildingResolver.resolve(
        rawRoom = room,
        buildings = buildings,
        aliases = aliases,
        campusContext = null
    )
    return if (resolution.status == BuildingMatchStatus.EXACT_VERIFIED) resolution.building else null
}

private data class ReplayCourseInputs(
    val term: Term?,
    val courses: List<Course>,
    val rules: List<CourseScheduleRule>,
    val periodTimes: List<PeriodTime>,
    val calendarOverrides: List<CalendarOverride>,
    val occurrenceOverrides: List<OccurrenceOverride>
)

private data class ReplayRevisionedValue<T>(
    val value: T,
    val revision: Long
)

/** 与 feature:today 相同的快照 revision 语义：同内容重放不升 revision。 */
private fun <T> Flow<T>.replayContentRevisioned(): Flow<ReplayRevisionedValue<T>> = flow {
    var initialized = false
    var previous: T? = null
    var revision = 0L
    collect { value ->
        if (!initialized || previous != value) {
            initialized = true
            previous = value
            revision += 1L
        }
        emit(ReplayRevisionedValue(value, revision))
    }
}

private fun replayTimelineProvenance(scope: SchoolAccountScope, sourceRecordId: String): DataProvenance = DataProvenance(
    providerId = "local.room",
    schoolId = scope.schoolId,
    accountId = scope.accountId,
    sourceSystem = "account-database",
    sourceRecordId = sourceRecordId
)

@Suppress("UNCHECKED_CAST")
private fun replayCourseSnapshots(
    repository: CampusRepository,
    scope: SchoolAccountScope,
    zone: ZoneId
): Flow<CourseScheduleTimelineSnapshot> = combine(
    repository.termRepository.currentTermFlow,
    repository.timetableRepository.coursesFlow,
    repository.timetableRepository.rulesFlow,
    repository.termRepository.periodTimesFlow,
    repository.termRepository.calendarOverridesFlow,
    repository.timetableRepository.occurrenceOverridesFlow
) { values ->
    ReplayCourseInputs(
        term = values[0] as Term?,
        courses = values[1] as List<Course>,
        rules = values[2] as List<CourseScheduleRule>,
        periodTimes = values[3] as List<PeriodTime>,
        calendarOverrides = values[4] as List<CalendarOverride>,
        occurrenceOverrides = values[5] as List<OccurrenceOverride>
    )
}.distinctUntilChanged().replayContentRevisioned().map { revisioned ->
    val inputs = revisioned.value
    CourseScheduleTimelineSnapshot(
        zone = zone,
        provenance = replayTimelineProvenance(scope, "course-schedule"),
        revision = revisioned.revision,
        terms = listOfNotNull(inputs.term),
        courses = inputs.courses,
        rules = inputs.rules,
        periodTimes = inputs.periodTimes,
        calendarOverrides = inputs.calendarOverrides,
        occurrenceOverrides = inputs.occurrenceOverrides
    )
}

private fun replayExamSnapshots(
    repository: CampusRepository,
    scope: SchoolAccountScope,
    zone: ZoneId
): Flow<ExamTimelineSnapshot> = repository.examRepository.examSchedulesFlow
    .distinctUntilChanged()
    .replayContentRevisioned()
    .map { revisioned ->
        ExamTimelineSnapshot(
            zone = zone,
            provenance = replayTimelineProvenance(scope, "exam-schedule"),
            revision = revisioned.revision,
            exams = revisioned.value
        )
    }

/**
 * 一日回放的账号级 Timeline 读取路径（只读投影，不写 personal_events）。
 *
 *  wiring 与 feature:today 的 RepositoryTodayTimelineProjection 同构；窗口覆盖当前日期
 * 前后各 370 天并并集当前学期跨度，满足「当前 vs 历史/未来周」两个日期的读取。
 *  两模块共享同一段装配逻辑是有意的轻量取舍：W1-05 全部切片落地后应由
 *  后续收敛卡把统一装配下沉到可复用位置。
 */
internal class DayReplayEventsProjection(
    private val accountScope: SchoolAccountScope,
    private val zone: ZoneId,
    currentTermFlow: Flow<Term?>,
    courseSnapshots: Flow<CourseScheduleTimelineSnapshot>,
    examSnapshots: Flow<ExamTimelineSnapshot>,
    personalInputProvider: PersonalEventTimelineInputProvider,
    private val guideSource: TimelineSource?,
    private val nowDate: () -> LocalDate = { LocalDate.now(zone) }
) {
    private val currentTermFlow = currentTermFlow.distinctUntilChanged()

    private val courseInputProvider = CourseScheduleTimelineInputProvider { requestScope, _ ->
        require(requestScope == accountScope) { "课程 Timeline 输入 scope 不一致" }
        courseSnapshots
    }
    private val examInputProvider = ExamTimelineInputProvider { requestScope, _ ->
        require(requestScope == accountScope) { "考试 Timeline 输入 scope 不一致" }
        examSnapshots
    }
    private val personalSource = PersonalTimelineSource(personalInputProvider)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeEvents(): Flow<List<TimelineEvent>> = currentTermFlow.flatMapLatest { term ->
        val timelineService = DefaultTimelineService(
            listOfNotNull(
                CourseTimelineSource(courseInputProvider),
                PracticeTimelineSource(courseInputProvider),
                ExamTimelineSource(examInputProvider),
                personalSource,
                guideSource
            )
        )
        timelineService.observe(
            scope = accountScope,
            window = windowFor(term),
            filter = TimelineFilter.ALL
        )
    }

    private fun windowFor(term: Term?): TimeWindow {
        val today = nowDate()
        var start = today.minusDays(370)
        var endInclusive = today.plusDays(370)
        if (term != null) {
            val termStart = term.startDate.minusDays(7)
            val termEndWithLookahead = term.startDate.plusWeeks(term.weekCount.toLong()).plusDays(21)
            if (termStart.isBefore(start)) start = termStart
            if (termEndWithLookahead.isAfter(endInclusive)) endInclusive = termEndWithLookahead
        }
        return TimeWindow(
            start = start.atStartOfDay(zone).toInstant(),
            end = endInclusive.plusDays(1).atStartOfDay(zone).toInstant()
        )
    }
}

/** 组装回放投影；[sharingScope] 复用 Compose 协程作用域，共享输入快照避免重复展开仓库 Flow。 */
internal fun dayReplayEventsProjection(
    repository: CampusRepository,
    sharingScope: CoroutineScope,
    guideSource: TimelineSource?
): DayReplayEventsProjection {
    val accountScope = repository.currentAccountScope
    val zone = repository.timeZone
    val courseSnapshots = replayCourseSnapshots(repository, accountScope, zone)
        .shareIn(sharingScope, SharingStarted.Lazily, replay = 1)
    val examSnapshots = replayExamSnapshots(repository, accountScope, zone)
        .shareIn(sharingScope, SharingStarted.Lazily, replay = 1)
    return DayReplayEventsProjection(
        accountScope = accountScope,
        zone = zone,
        currentTermFlow = repository.termRepository.currentTermFlow,
        courseSnapshots = courseSnapshots,
        examSnapshots = examSnapshots,
        guideSource = guideSource,
        personalInputProvider = RoomPersonalEventTimelineInputProvider(
            database = repository.currentAccountDatabase,
            scope = accountScope
        )
    )
}

/** 考试行 ID → rawRoom 的桥接表；Timeline 信封不携带考试地点文本，由仓库考试表补齐。 */
internal fun examRoomLookup(exams: List<ExamScheduleItem>): Map<String, String> =
    exams.mapNotNull { exam ->
        val room = exam.rawRoom.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        exam.id to room
    }.toMap()
