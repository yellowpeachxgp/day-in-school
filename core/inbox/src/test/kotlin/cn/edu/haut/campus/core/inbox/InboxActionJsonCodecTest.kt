package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.FieldChange
import cn.edu.haut.campus.core.model.FieldChangeKind
import cn.edu.haut.campus.core.model.FieldDiff
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxActionJsonCodecTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("synthetic-school"),
        accountId = AccountId("synthetic-account"),
        profileId = ProfileId("synthetic-profile")
    )
    private val span = TextSpan(2, 9, lineIndex = 0, pageIndex = null)
    private val confidence = linkedMapOf("title" to Confidence.HIGH, "date" to Confidence.MEDIUM)

    private fun roundTrip(action: ProposedAction): ProposedAction {
        val encoded = InboxActionJsonCodec.encodeAction(action)
        val text = Json.canonical(encoded)
        val parsed = Json.parse(text)
        val decoded = InboxActionJsonCodec.decodeAction(parsed)
        return InboxActionJsonCodec.withMetadata(decoded, confidence, listOf(span))
    }

    @Test
    fun createTaskRoundTripsThroughCanonicalJson() {
        val action = ProposedAction.CreateTask(
            title = "提交实验报告",
            due = Instant.parse("2026-11-30T12:00:00Z"),
            checklist = listOf("封面", "数据表"),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val restored = roundTrip(action) as ProposedAction.CreateTask
        assertEquals(action.title, restored.title)
        assertEquals(action.due, restored.due)
        assertEquals(action.checklist, restored.checklist)
        assertEquals(confidence, restored.confidence)
        assertEquals(listOf(span), restored.sourceSpans)
    }

    @Test
    fun modelGeneratedTaskPreservesThePreviewWarningAfterDecoding() {
        val proposed = ProposedAction.CreateTask(
            title = "提交实验报告", due = null, checklist = emptyList(),
            confidence = confidence, sourceSpans = listOf(span), generation = ProposalGeneration.MODEL_GENERATED
        )
        val restored = roundTrip(proposed)
        assertEquals(ProposalGeneration.MODEL_GENERATED, restored.generation)
        assertTrue(InboxApplyPlanner.buildItem("test", restored).warnings.any { it.contains("模型生成") })
    }

    @Test
    fun createTaskWithoutDueRoundTrips() {
        val action = ProposedAction.CreateTask(
            title = "无截止待办",
            due = null,
            checklist = emptyList(),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val restored = roundTrip(action) as ProposedAction.CreateTask
        assertNull(restored.due)
        assertEquals(emptyList<String>(), restored.checklist)
    }

    @Test
    fun modifyCourseOccurrenceRescheduleRoundTrips() {
        val action = ProposedAction.ModifyCourseOccurrence(
            courseRef = EntityRef(EntityType.COURSE, "course-math", scope),
            date = LocalDate.of(2026, 11, 27),
            change = OccurrenceChange.Reschedule(
                targetDate = LocalDate.of(2026, 11, 30),
                startTime = LocalTime.of(19, 0),
                endTime = null,
                startPeriod = null,
                endPeriod = null,
                room = "A203"
            ),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val restored = roundTrip(action) as ProposedAction.ModifyCourseOccurrence
        assertEquals(action.courseRef, restored.courseRef)
        assertEquals(action.date, restored.date)
        val change = restored.change as OccurrenceChange.Reschedule
        assertEquals(LocalDate.of(2026, 11, 30), change.targetDate)
        assertEquals(LocalTime.of(19, 0), change.startTime)
        assertNull(change.endTime)
        assertNull(change.startPeriod)
        assertEquals("A203", change.room)
    }

    @Test
    fun modifyCourseOccurrenceCancelAndRoomChangeRoundTrip() {
        val cancel = ProposedAction.ModifyCourseOccurrence(
            courseRef = EntityRef(EntityType.COURSE, "course-math", scope),
            date = LocalDate.of(2026, 11, 27),
            change = OccurrenceChange.Cancel(reason = "教师出差"),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val restoredCancel = roundTrip(cancel) as ProposedAction.ModifyCourseOccurrence
        assertEquals("教师出差", (restoredCancel.change as OccurrenceChange.Cancel).reason)

        val roomChange = ProposedAction.ModifyCourseOccurrence(
            courseRef = EntityRef(EntityType.COURSE, "course-math", scope),
            date = LocalDate.of(2026, 11, 27),
            change = OccurrenceChange.ChangeRoom(room = "B101", buildingId = "haut-lianhuajie-a"),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val restoredRoom = roundTrip(roomChange) as ProposedAction.ModifyCourseOccurrence
        val change = restoredRoom.change as OccurrenceChange.ChangeRoom
        assertEquals("B101", change.room)
        assertEquals("haut-lianhuajie-a", change.buildingId)
    }

    @Test
    fun createEventRoundTripsWithFullDraft() {
        val provenance = DataProvenance(
            providerId = "inbox-test",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "synthetic-notice",
            sourceRecordId = "rec-1",
            fetchedAt = Instant.parse("2026-11-25T01:00:00Z"),
            trust = VerificationLevel.UNVERIFIED,
            schemaVersion = 1
        )
        val draft = PersonalEventDraft(
            id = TimelineEventId("personal:inbox-test-1"),
            scope = scope,
            kind = TimelineKind.PERSONAL,
            title = "讲座",
            note = "带学生证",
            start = Instant.parse("2026-11-30T11:00:00Z"),
            end = Instant.parse("2026-11-30T12:30:00Z"),
            timeSemantics = TimelineTimeSemantics.TIMED,
            zone = zone,
            placeText = "图书馆报告厅",
            status = EventStatus.SCHEDULED,
            busy = BusyLevel.BUSY,
            termId = "2026-2027-1",
            provenance = provenance,
            sourceEntity = EntityRef(EntityType.INBOX_ITEM, "item-1", scope),
            links = listOf(EntityRef(EntityType.INBOX_ITEM, "item-1", scope))
        )
        val action = ProposedAction.CreateEvent(
            draft = draft,
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val restored = roundTrip(action) as ProposedAction.CreateEvent
        assertEquals(draft, restored.draft)
    }

    @Test
    fun updateExistingRoundTripsDiffWithAbsentSlots() {
        val diff = FieldDiff(
            listOf(
                FieldChange("/title", FieldChangeKind.MODIFIED, JsonValue.Str("旧"), JsonValue.Str("新")),
                FieldChange("/note", FieldChangeKind.ADDED, null, JsonValue.Str("补充")),
                FieldChange("/placeText", FieldChangeKind.REMOVED, JsonValue.Str("A203"), null)
            )
        )
        val action = ProposedAction.UpdateExisting(
            target = EntityRef(EntityType.PERSONAL_EVENT, "personal:inbox-x", scope),
            diff = diff,
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val restored = roundTrip(action) as ProposedAction.UpdateExisting
        assertEquals(action.target, restored.target)
        assertEquals(3, restored.diff.changes.size)
        val added = restored.diff.changes[1]
        assertNull(added.before)
        assertEquals(JsonValue.Str("补充"), added.after)
        val removed = restored.diff.changes[2]
        assertEquals(JsonValue.Str("A203"), removed.before)
        assertNull(removed.after)
    }

    @Test
    fun confidenceAndSpansRoundTrip() {
        val encodedConfidence = InboxActionJsonCodec.encodeConfidence(confidence)
        val confidenceText = Json.canonical(encodedConfidence)
        assertEquals(confidence, InboxActionJsonCodec.decodeConfidence(Json.parse(confidenceText)))

        val spans = listOf(TextSpan(0, 4, 0, null), TextSpan(10, 18, 2, 1))
        val encodedSpans = InboxActionJsonCodec.encodeSpans(spans)
        assertEquals(spans, InboxActionJsonCodec.decodeSpans(Json.parse(Json.canonical(encodedSpans))))
    }

    @Test
    fun decodeRejectsUnknownType() {
        val bad = JsonValue.Obj(mapOf("type" to JsonValue.Str("unknown-action")))
        val error = runCatching { InboxActionJsonCodec.decodeAction(bad) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
}
