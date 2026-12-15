package cn.edu.haut.campus.feature.map

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.PlaceRef
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SourceRef
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.CourseOccurrenceTimelineMetadata
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineEvent
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import cn.edu.haut.campus.feature.map.replay.DayReplayTimelineMapper
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TimelineEvent → 回放输入映射的边界：分钟换算、跨午夜 end、考试地点桥接、元数据提取。 */
class DayReplayTimelineMapperTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("tester"),
        profileId = ProfileId("haut-tester")
    )

    private fun provenance() = DataProvenance(
        providerId = "test",
        schoolId = scope.schoolId,
        accountId = scope.accountId,
        sourceSystem = "test"
    )

    private fun event(
        id: String,
        kind: TimelineKind,
        start: Instant,
        end: Instant?,
        metadata: Map<String, String> = emptyMap()
    ): TimelineEvent {
        // EntityRef 稳定 ID 不允许冒号；TimelineEventId 的 source 前缀不属于实体身份。
        val entity = EntityRef(EntityType.COURSE_OCCURRENCE, id.substringAfter(':'), scope)
        return TimelineEvent(
            id = TimelineEventId(id),
            scope = scope,
            kind = kind,
            title = "标题",
            start = start,
            end = end,
            zone = zone,
            place = null,
            source = SourceRef(entity, provenance()),
            provenance = provenance(),
            status = EventStatus.SCHEDULED,
            busy = if (end == null) BusyLevel.FREE else BusyLevel.BUSY,
            timeSemantics = if (end == null) TimelineTimeSemantics.DEADLINE else TimelineTimeSemantics.TIMED,
            revision = 1,
            links = listOf(entity),
            sourceMetadata = metadata
        )
    }

    private fun instant(date: LocalDate, hour: Int, minute: Int): Instant =
        date.atTime(hour, minute).atZone(zone).toInstant()

    private val date = LocalDate.of(2026, 11, 30)

    @Test
    fun courseMetadataProvidesRoomAndBuildingHint() {
        val e = event(
            id = "course:occ1",
            kind = TimelineKind.COURSE,
            start = instant(date, 8, 0),
            end = instant(date, 9, 40),
            metadata = mapOf(
                CourseOccurrenceTimelineMetadata.RAW_ROOM to "3教3201",
                CourseOccurrenceTimelineMetadata.BUILDING_ID to "b_t3"
            )
        )
        val input = DayReplayTimelineMapper.toStopInput(e, zone, emptyMap())
        assertEquals(8 * 60, input.startMinute)
        assertEquals(9 * 60 + 40, input.endMinute)
        assertEquals("3教3201", input.rawRoom)
        assertEquals("b_t3", input.buildingIdHint)
    }

    @Test
    fun crossMidnightEndExtendsBeyond1440() {
        val e = event(
            id = "course:night",
            kind = TimelineKind.COURSE,
            start = instant(date, 22, 30),
            end = instant(date.plusDays(1), 0, 30)
        )
        val input = DayReplayTimelineMapper.toStopInput(e, zone, emptyMap())
        assertEquals(22 * 60 + 30, input.startMinute)
        assertEquals(1440 + 30, input.endMinute)
    }

    @Test
    fun examRoomIsBridgedByStableKeyLookup() {
        val e = event(
            id = "exam:row42",
            kind = TimelineKind.EXAM,
            start = instant(date, 14, 0),
            end = instant(date, 16, 0)
        )
        val input = DayReplayTimelineMapper.toStopInput(e, zone, mapOf("row42" to "3教1101"))
        assertEquals("3教1101", input.rawRoom)
        assertNull(input.buildingIdHint)
    }

    @Test
    fun examWithoutLookupStaysUnresolved() {
        val e = event(
            id = "exam:row99",
            kind = TimelineKind.EXAM,
            start = instant(date, 14, 0),
            end = instant(date, 16, 0)
        )
        val input = DayReplayTimelineMapper.toStopInput(e, zone, emptyMap())
        assertNull(input.rawRoom)
    }

    @Test
    fun personalEventHasNoRoomEvidence() {
        val e = event(
            id = "personal:p1",
            kind = TimelineKind.PERSONAL,
            start = instant(date, 19, 0),
            end = instant(date, 20, 0)
        )
        val input = DayReplayTimelineMapper.toStopInput(e, zone, emptyMap())
        assertNull(input.rawRoom)
        assertNull(input.buildingIdHint)
    }

    @Test
    fun deadlineEventHasNullEndMinute() {
        val e = event(
            id = "personal:d1",
            kind = TimelineKind.TASK_DUE,
            start = instant(date, 23, 59),
            end = null
        )
        val input = DayReplayTimelineMapper.toStopInput(e, zone, emptyMap())
        assertNull(input.endMinute)
    }

    @Test
    fun campusOnlyProcedureAndOnlineDeadlineRemainRemindersEvenWithMisleadingRoomMetadata() {
        val campus = PlaceRef("haut/lianhuajie/campus/lianhuajie", scope.schoolId, CampusId("lianhuajie"))
        val step = event(
            "guide:step", TimelineKind.PROCEDURE_STEP, instant(date, 9, 0), instant(date, 9, 30)
        ).copy(place = campus)
        val deadline = event(
            "guide:deadline", TimelineKind.OPPORTUNITY_MILESTONE, instant(date, 10, 0), null,
            mapOf(CourseOccurrenceTimelineMetadata.BUILDING_ID to "b_t5")
        )
        listOf(step, deadline).forEach { source ->
            val input = DayReplayTimelineMapper.toStopInput(source, zone, emptyMap())
            assertTrue(input.timeOnly)
            assertNull(input.buildingIdHint)
        }
    }

    @Test
    fun isOnDateMatchesLocalDateInZone() {
        val e = event(
            id = "course:x",
            kind = TimelineKind.COURSE,
            start = instant(date, 0, 30),
            end = instant(date, 2, 0)
        )
        assertTrue(DayReplayTimelineMapper.isOnDate(e, date, zone))
        assertTrue(!DayReplayTimelineMapper.isOnDate(e, date.plusDays(1), zone))
        assertTrue(!DayReplayTimelineMapper.isOnDate(e, date.minusDays(1), zone))
    }
}
