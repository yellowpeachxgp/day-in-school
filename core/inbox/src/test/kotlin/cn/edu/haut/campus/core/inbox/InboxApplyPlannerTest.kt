package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxApplyPlannerTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("synthetic-school"),
        accountId = AccountId("synthetic-account"),
        profileId = ProfileId("synthetic-profile")
    )
    private val mathRef = EntityRef(EntityType.COURSE, "course-math", scope)
    private val occurrence = InboxOccurrenceSnapshot(
        occurrenceId = "occ-1",
        courseId = "course-math",
        courseName = "高等数学",
        teacher = "张老师",
        termId = "2026-2027-1",
        date = LocalDate.of(2026, 11, 27),
        teachingWeek = 12,
        startPeriod = 3,
        endPeriod = 4,
        startTime = LocalTime.of(10, 0),
        endTime = LocalTime.of(11, 40),
        room = "A101"
    )
    private val span = TextSpan(0, 5, 0, null)
    private val confidence = linkedMapOf(
        "course" to Confidence.HIGH,
        "date" to Confidence.HIGH,
        "targetDate" to Confidence.HIGH,
        "targetPeriod" to Confidence.LOW,
        "room" to Confidence.MEDIUM
    )

    private val targetPeriods = (1..12).associateWith { number ->
        val start = LocalTime.of(8, 0).plusMinutes((number - 1) * 50L)
        PeriodTime("period-$number", "test-table", number, start, start.plusMinutes(45))
    }

    @Test
    fun cancelPreviewShowsOccurrenceAndReason() = runBlocking {
        val action = ProposedAction.ModifyCourseOccurrence(
            courseRef = mathRef,
            date = LocalDate.of(2026, 11, 27),
            change = OccurrenceChange.Cancel(reason = "教师出差"),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val item = InboxApplyPlanner.buildItem("test", action, occurrence, targetPeriods)
        assertEquals("单次停课", item.kindLabel)
        assertTrue(item.applicable)
        assertTrue(item.blockingIssues.isEmpty())
        val occurrenceField = item.fields.first { it.key == "occurrence" }
        assertTrue(occurrenceField.before!!.contains("第3-4节"))
        assertEquals("停课", occurrenceField.after)
        assertEquals("教师出差", item.fields.first { it.key == "reason" }.after)
        Unit
    }

    @Test
    fun rescheduleWithoutPeriodInheritsSourceAndWarns() = runBlocking {
        val action = ProposedAction.ModifyCourseOccurrence(
            courseRef = mathRef,
            date = LocalDate.of(2026, 11, 27),
            change = OccurrenceChange.Reschedule(
                targetDate = LocalDate.of(2026, 11, 30),
                room = "B202"
            ),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val item = InboxApplyPlanner.buildItem("test", action, occurrence, targetPeriods)
        assertEquals("单次调课", item.kindLabel)
        assertTrue(item.warnings.any { it.contains("沿用原节次") })
        val periodField = item.fields.first { it.key == "period" }
        assertEquals("第3-4节", periodField.before)
        assertEquals("第3-4节", periodField.after)
        assertTrue(periodField.editable)
        val roomField = item.fields.first { it.key == "room" }
        assertEquals("A101", roomField.before)
        assertEquals("B202", roomField.after)
        Unit
    }

    @Test
    fun rescheduleUsesTargetDayClockAndBlocksMissingConversion() {
        val action = ProposedAction.ModifyCourseOccurrence(
            courseRef = mathRef,
            date = occurrence.date,
            change = OccurrenceChange.Reschedule(
                targetDate = LocalDate.of(2026, 11, 30),
                startTime = targetPeriods.getValue(7).startLocalTime,
                endTime = targetPeriods.getValue(8).endLocalTime
            ),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val item = InboxApplyPlanner.buildItem("test", action, occurrence, targetPeriods)
        val params = checkNotNull(item.effectiveReschedule)
        assertTrue(item.applicable)
        assertEquals(7, params.startPeriod)
        assertEquals(8, params.endPeriod)
        assertEquals("A101", params.room)
        assertTrue(item.warnings.any { it.contains("转换为 第7-8节") })
        assertEquals("13:00–14:35", item.fields.first { it.key == "time" }.after)

        val onlyStart = action.copy(change = (action.change as OccurrenceChange.Reschedule).copy(endTime = null))
        val single = InboxApplyPlanner.buildItem("test", onlyStart, occurrence, targetPeriods)
        assertEquals(params, single.effectiveReschedule)
        assertTrue(single.warnings.any { it.contains("按原课程节数推算") })

        val invalid = InboxApplyPlanner.buildItem("test", action, occurrence, targetPeriods - 8)
        assertFalse(invalid.applicable)
        assertTrue(invalid.blockingIssues.single().contains("无法唯一对应"))

        val edited = InboxActionEditor.applyEdits(action, mapOf("period" to "原节次"), zone)
        val rebuilt = InboxApplyPlanner.buildItem("test", edited, occurrence, targetPeriods)
        assertTrue(rebuilt.applicable)
        assertEquals(3, rebuilt.effectiveReschedule?.startPeriod)
        assertTrue(rebuilt.warnings.any { it.contains("沿用原节次") })
    }

    @Test
    fun missingOccurrenceBlocksApplication() = runBlocking {
        val action = ProposedAction.ModifyCourseOccurrence(
            courseRef = mathRef,
            date = LocalDate.of(2026, 12, 31),
            change = OccurrenceChange.Cancel(),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val item = InboxApplyPlanner.buildItem("test", action)
        assertFalse(item.applicable)
        assertTrue(item.blockingIssues.single().contains("未能"))
        Unit
    }

    @Test
    fun duplicateAppliedFingerprintSurfacesWarning() = runBlocking {
        val action = ProposedAction.CreateTask(
            title = "提交实验报告",
            due = Instant.parse("2026-11-30T12:00:00Z"),
            checklist = emptyList(),
            confidence = linkedMapOf("title" to Confidence.HIGH),
            sourceSpans = listOf(span)
        )
        val target = EntityRef(EntityType.PERSONAL_EVENT, "personal:inbox-existing", scope)
        val item = InboxApplyPlanner.buildItem("test", action, duplicates = listOf(target))
        assertTrue(item.warnings.any { it.contains("已应用") })
        assertEquals(listOf(target), item.duplicateAppliedRefs)
        Unit
    }

    @Test
    fun createEventPreviewShowsDraftFields() = runBlocking {
        val draft = PersonalEventDraft(
            scope = scope,
            kind = TimelineKind.PERSONAL,
            title = "学术讲座",
            start = Instant.parse("2026-11-30T11:00:00Z"),
            end = Instant.parse("2026-11-30T12:30:00Z"),
            timeSemantics = TimelineTimeSemantics.TIMED,
            zone = zone,
            placeText = "报告厅",
            status = EventStatus.SCHEDULED,
            busy = BusyLevel.BUSY,
            provenance = DataProvenance(
                providerId = "inbox-test",
                schoolId = scope.schoolId,
                accountId = scope.accountId,
                sourceSystem = "synthetic-notice",
                trust = VerificationLevel.UNVERIFIED
            )
        )
        val action = ProposedAction.CreateEvent(
            draft = draft,
            confidence = linkedMapOf("title" to Confidence.HIGH, "date" to Confidence.MEDIUM),
            sourceSpans = listOf(span)
        )
        val item = InboxApplyPlanner.buildItem("test", action)
        assertEquals("新建日程", item.kindLabel)
        assertEquals("学术讲座", item.fields.first { it.key == "title" }.after)
        assertTrue(item.fields.first { it.key == "start" }.after!!.contains("2026-11-30"))
        Unit
    }
}

class InboxIngestDecisionsTest {
    @Test
    fun textAndBlobHashesAreDomainSeparated() {
        val text = "高等数学本周五停课"
        val textHash = InboxIngestDecisions.contentHashForText(text)
        val blobHash = InboxIngestDecisions.contentHashForBytes(text.toByteArray(Charsets.UTF_8), "text/plain")
        assertTrue(textHash != blobHash)
        assertEquals(64, textHash.length)
        assertEquals(textHash, InboxIngestDecisions.contentHashForText(text))
    }

    @Test
    fun mimeTypeSeparatesBlobHashes() {
        val bytes = byteArrayOf(1, 2, 3)
        assertTrue(
            InboxIngestDecisions.contentHashForBytes(bytes, "image/png") !=
                InboxIngestDecisions.contentHashForBytes(bytes, "application/pdf")
        )
    }

    @Test
    fun itemStatusReductionFollowsProposalOutcomes() {
        assertEquals(
            InboxItemStatus.PENDING,
            InboxIngestDecisions.reduceItemStatus(
                listOf(InboxProposalStatus.PENDING, InboxProposalStatus.APPLIED),
                InboxItemStatus.PENDING
            )
        )
        assertEquals(
            InboxItemStatus.APPLIED,
            InboxIngestDecisions.reduceItemStatus(
                listOf(InboxProposalStatus.APPLIED, InboxProposalStatus.IGNORED),
                InboxItemStatus.PENDING
            )
        )
        assertEquals(
            InboxItemStatus.IGNORED,
            InboxIngestDecisions.reduceItemStatus(
                listOf(InboxProposalStatus.IGNORED),
                InboxItemStatus.PENDING
            )
        )
        assertEquals(
            InboxItemStatus.PARSE_FAILED,
            InboxIngestDecisions.reduceItemStatus(
                listOf(InboxProposalStatus.APPLIED),
                InboxItemStatus.PARSE_FAILED
            )
        )
    }

    @Test
    fun sanitizeStripsInvisiblePrefixAndCapsLength() {
        val stripped = InboxIngestDecisions.sanitizeSharedText("\uFEFF高等数学停课通知")
        assertEquals("高等数学停课通知", stripped)
        val long = "x".repeat(InboxIngestDecisions.MAX_SHARED_TEXT_CHARS + 100)
        assertEquals(InboxIngestDecisions.MAX_SHARED_TEXT_CHARS, InboxIngestDecisions.sanitizeSharedText(long).length)
    }
}
