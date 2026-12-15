package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.timeline.LocalTimeWindow
import cn.edu.haut.campus.core.timeline.SlotConstraints
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineService
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** 一个教学班、一个学期的复习命令。任务与日程均经既有仓库提交，显示前再从仓库读取。 */
class CourseReviewPlan(
    private val repository: KnowledgeRepository,
    private val scope: SchoolAccountScope,
    private val course: CourseAssociation,
    private val zone: ZoneId,
    private val timeline: TimelineService,
    private val clock: () -> Instant = Instant::now
) {
    private val scheduler = TimelineReviewScheduler(scope, repository, timeline, clock = clock)

    suspend fun add(
        title: String,
        week: Int,
        minutes: Int,
        dueAt: Instant?,
        start: Instant? = null,
        materialId: String? = null
    ): ReviewTask {
        val now = clock()
        require(dueAt == null || dueAt > now)
        if (materialId != null) {
            val material = requireNotNull(repository.getMaterial(scope, materialId))
            require(material.course.courseId == course.courseId && material.course.termId == course.termId)
        }
        val id = "review-" + UUID.randomUUID()
        require(minutes in 1..1440)
        val schedule = start?.let {
            val duration = Duration.ofMinutes(minutes.toLong())
            val end = start.plus(duration)
            require(start > now && (dueAt == null || end <= dueAt))
            val available = timeline.freeSlots(scope, TimeWindow(start, end), duration, SlotConstraints(zone))
            require(available.isNotEmpty()) { "所选时间已有安排" }
            ReviewSchedule(
                "manual", 1, now, zone, dueAt,
                listOf(ReviewBlock(
                    "manual-$id", 1, start, start, end, ReviewBlockState.PLANNED,
                    TimelineReviewScheduler.reviewBlockEventId(id, 1, 1)
                ))
            )
        }
        return repository.upsertReviewTask(ReviewTask(
            id, scope, course.copy(teachingWeek = week), materialId, title.trim(), null, ReviewTaskState.TODO,
            dueAt, minutes, 1, now, now, schedule = schedule
        ))
    }

    suspend fun scheduleWeek(
        from: LocalTime,
        until: LocalTime,
        examId: String? = null,
        onlyTask: String? = null
    ): ReviewScheduleResult {
        val tasks = pending().filter { onlyTask == null || it.id == onlyTask }
        if (tasks.isEmpty()) return ReviewScheduleResult(ReviewScheduleResultStatus.EMPTY, emptyList(), emptyList(), emptyList())
        val now = clock()
        return scheduler.schedule(
            ReviewScheduleRequest(
                scope = scope,
                window = TimeWindow(now, now.atZone(zone).plusDays(7).toInstant()),
                constraints = SlotConstraints(zone, dailyWindows = listOf(LocalTimeWindow(from, until))),
                courseId = course.courseId,
                taskIds = tasks.map { it.id }.toSet(),
                examIds = setOfNotNull(examId)
            )
        )
    }

    suspend fun complete(taskId: String, blockId: String?, mastery: Int): ReviewTask {
        val task = pending().single { it.id == taskId }
        if (blockId != null) {
            require(task.schedule?.blocks?.any { it.id == blockId } == true)
            return scheduler.completeReviewBlock(taskId, blockId, mastery)
        }
        val now = clock()
        val history = task.schedule?.blocks.orEmpty().filterNot { it.state == ReviewBlockState.PLANNED && it.start > now }
            .map { block ->
                if (block.state != ReviewBlockState.PLANNED) block
                else block.copy(state = if (block.end <= now) ReviewBlockState.MISSED else ReviewBlockState.DONE)
            }
        return repository.upsertReviewTask(task.copy(
            state = ReviewTaskState.DONE, revision = task.revision + 1, updatedAt = now,
            masteryPercent = mastery, lastReviewedAt = now,
            schedule = task.schedule?.copy(blocks = history)
        ))
    }

    private suspend fun pending() = repository.listReviewTasks(scope, course.courseId, ReviewTaskState.TODO)
        .filter { it.course.termId == course.termId }
}
