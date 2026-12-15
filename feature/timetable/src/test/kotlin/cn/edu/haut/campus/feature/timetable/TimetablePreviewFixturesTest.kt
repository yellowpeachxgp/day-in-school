package cn.edu.haut.campus.feature.timetable

import cn.edu.haut.campus.core.model.TimeEvidence
import cn.edu.haut.campus.core.timeline.CourseOccurrenceTimelineMetadata
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import cn.edu.haut.campus.feature.timetable.preview.TimetablePreviewFixtures
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import cn.edu.haut.campus.feature.timetable.preview.TimetablePreviewFixtures.WeekSample
import cn.edu.haut.campus.feature.timetable.ui.conflictsWith
import cn.edu.haut.campus.feature.timetable.ui.gridGroups
import cn.edu.haut.campus.feature.timetable.ui.periodLinePosition
import cn.edu.haut.campus.core.timeline.EventStatus
import java.time.LocalTime
import cn.edu.haut.campus.feature.timetable.state.withTerms
import cn.edu.haut.campus.feature.timetable.ui.SchedulePreview
import cn.edu.haut.campus.feature.timetable.ui.parseScheduleWeeks
import cn.edu.haut.campus.core.model.OccurrenceRule
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetablePreviewFixturesTest {
    @Test
    fun fixturesCoverUnifiedElevenStateMatrix() {
        assertEquals(11, TimetablePreviewFixtures.states.size)
        assertEquals(TimetableScreenStatus.entries.size, TimetablePreviewFixtures.states.size)
        TimetableScreenStatus.entries.forEach { status ->
            assertTrue("缺少状态 " + status, TimetablePreviewFixtures.states.containsKey(status))
            assertEquals(status, TimetablePreviewFixtures.stateFor(status).status)
        }
    }

    @Test
    fun partialFixtureReprojectsUncertainTimelineSemantics() {
        val contentEvent = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT)
            .timelineEvents
            .first { it.kind == TimelineKind.COURSE }
        assertEquals(TimelineTimeSemantics.TIMED, contentEvent.timeSemantics)

        val uncertainEvent = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.PARTIAL)
            .timelineEvents
            .first { it.kind == TimelineKind.COURSE }
        assertEquals(TimelineTimeSemantics.UNCERTAIN, uncertainEvent.timeSemantics)
        assertNull("PARTIAL 作息缺失时不能复用精确 end", uncertainEvent.end)
        val decoded = CourseOccurrenceTimelineMetadata.decode(uncertainEvent)
        assertFalse(decoded.hasResolvedTime)
        assertEquals(TimeEvidence.UNRESOLVED, decoded.timeEvidence)
    }

    @Test
    fun sixWeekSamplesPreserveOccupancyNamesRoomsAndPreciseTimes() {
        val date = TimetablePreviewFixtures.fixedDate
        fun events(sample: WeekSample) = TimetablePreviewFixtures.weekSample(sample).timelineEvents
            .filter { it.status != EventStatus.CANCELLED_TODAY }
            .map { CourseOccurrenceTimelineMetadata.decode(it) }
        assertTrue(events(WeekSample.BLANK).isEmpty())
        val full = events(WeekSample.FULL).filter { it.teachingWeek == 1 }
        assertEquals(35, full.size)
        assertTrue(full.all { it.courseName.length > 12 && it.rawRoom.isNotBlank() })
        val oddEven = events(WeekSample.PARITY)
        assertEquals(2, oddEven.count { it.date == date })
        assertEquals(1, oddEven.count { it.date == date.plusWeeks(1) })
        val lunch = events(WeekSample.LUNCH).single { it.date == date }
        assertEquals(LocalTime.of(11, 25), lunch.startTime)
        assertEquals(LocalTime.of(15, 10), lunch.endTime)
        val moved = events(WeekSample.MOVED)
        assertFalse(moved.any { it.date == date })
        assertEquals("临时教室", moved.single { it.date == date.plusDays(1) }.rawRoom)
        assertEquals("示例教学楼 A101", moved.single { it.date == date.plusWeeks(1) }.rawRoom)
        val overlap = events(WeekSample.PARTIAL_OVERLAP).filter { it.date == date }
        val group = gridGroups(overlap).single()
        assertEquals(2, group.map { it.courseId }.distinct().size)
        assertTrue(group.first().conflictsWith(group.last()))
        assertFalse(group.first().conflictsWith(group.last().copy(startTime = group.first().endTime)))
    }

    @Test
    fun nowLineUsesPeriodTimesAndDoesNotInventMissingSlots() {
        val periods = TimetablePreviewFixtures.weekSample(WeekSample.FULL).periodTimes
        assertEquals(0f, periodLinePosition(LocalTime.of(8, 30), periods))
        assertEquals(4f, periodLinePosition(LocalTime.NOON, periods))
        assertNull(periodLinePosition(LocalTime.of(9, 30), emptyList()))
        assertNull(periodLinePosition(LocalTime.of(22, 0), periods))
    }

    @Test
    fun practicePreviewUsesExactClocksTemporaryScheduleAndHalfOpenBoundaries() {
        val sample = TimetablePreviewFixtures.weekSample(WeekSample.LUNCH)
        val date = TimetablePreviewFixtures.fixedDate
        val period = sample.periodTimes.first().copy(
            id = "temporary", schemeId = "exam", termId = sample.currentTerm?.id,
            validStartDate = date, validEndDate = date,
            startLocalTime = LocalTime.of(7, 20), endLocalTime = LocalTime.of(8, 10)
        )
        val preview = SchedulePreview(sample.copy(periodTimes = sample.periodTimes + period))
        val draft = OccurrenceRule(DayOfWeek.WEDNESDAY, 1, 1, setOf(1), "新楼")
        assertEquals(period.startLocalTime, preview.practice(listOf(draft)).single().start)
        val custom = draft.copy(customStartTime = LocalTime.NOON, customEndTime = LocalTime.of(13, 15))
        assertEquals(1, preview.practice(listOf(custom)).single().conflicts.size)
        val adjacent = custom.copy(customStartTime = LocalTime.of(15, 10), customEndTime = LocalTime.of(15, 50))
        assertTrue(preview.practice(listOf(adjacent)).single().conflicts.isEmpty())
        assertTrue(parseScheduleWeeks("1-999999999").isEmpty())
        assertTrue(parseScheduleWeeks("1-3,错误").isEmpty())
        assertEquals(setOf(1, 3, 5), parseScheduleWeeks("1-5单周"))
    }

    @Test
    fun lockedHistoryCanReturnToNaturalTermAndFollowNextRollover() {
        val state = TimetablePreviewFixtures.weekSample(WeekSample.FULL)
        val old = requireNotNull(state.currentTerm)
        val next = old.copy(id = "2025-2026-2", termNumber = 2, current = false)
        val selected = state.copy(lockedTermId = old.id).withTerms(listOf(old, next), next.id)
        assertEquals(next, selected.currentTerm)
        assertTrue(selected.timelineEvents.isEmpty())
        val promoted = selected.withTerms(listOf(next.copy(current = true), old.copy(current = false)))
        assertNull(promoted.viewedTermId)
        assertEquals(old.id, promoted.withTerms(listOf(old, next)).currentTerm?.id)
        assertNull(selected.withTerms(emptyList()).currentTerm)
    }
}
