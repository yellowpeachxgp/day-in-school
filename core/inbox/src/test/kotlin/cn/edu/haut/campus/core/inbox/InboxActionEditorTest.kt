package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxActionEditorTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("synthetic-school"),
        accountId = AccountId("synthetic-account"),
        profileId = ProfileId("synthetic-profile")
    )
    private val span = TextSpan(0, 5, 0, null)
    private val confidence = linkedMapOf("course" to Confidence.MEDIUM)

    private fun rescheduleAction(): ProposedAction.ModifyCourseOccurrence {
        return ProposedAction.ModifyCourseOccurrence(
            courseRef = EntityRef(EntityType.COURSE, "course-math", scope),
            date = LocalDate.of(2026, 11, 27),
            change = OccurrenceChange.Reschedule(targetDate = LocalDate.of(2026, 11, 30), room = "A203"),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
    }

    @Test
    fun dateEditReplacesTargetDateAndRaisesConfidence() {
        val edited = InboxActionEditor.applyEdits(
            rescheduleAction(),
            mapOf("date" to "2026-12-02"),
            zone
        ) as ProposedAction.ModifyCourseOccurrence
        val change = edited.change as OccurrenceChange.Reschedule
        assertEquals(LocalDate.of(2026, 12, 2), change.targetDate)
        assertEquals("A203", change.room)
        assertEquals(Confidence.HIGH, edited.confidence["date"])
    }

    @Test
    fun periodEditParsesChineseAndPlainForms() {
        val first = InboxActionEditor.applyEdits(rescheduleAction(), mapOf("period" to "第7-8节"), zone)
            as ProposedAction.ModifyCourseOccurrence
        val change = first.change as OccurrenceChange.Reschedule
        assertEquals(7, change.startPeriod)
        assertEquals(8, change.endPeriod)

        val second = InboxActionEditor.applyEdits(rescheduleAction(), mapOf("period" to "5"), zone)
            as ProposedAction.ModifyCourseOccurrence
        val single = second.change as OccurrenceChange.Reschedule
        assertEquals(5, single.startPeriod)
        assertEquals(5, single.endPeriod)
    }

    @Test
    fun invalidDateFailsClosedWithChineseMessage() {
        val error = runCatching {
            InboxActionEditor.applyEdits(rescheduleAction(), mapOf("date" to "下周三"), zone)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("yyyy-MM-dd"))
    }

    @Test
    fun invalidPeriodRangeRejected() {
        val error = runCatching {
            InboxActionEditor.applyEdits(rescheduleAction(), mapOf("period" to "9-3"), zone)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun taskDueCanBeCleared() {
        val action = ProposedAction.CreateTask(
            title = "提交报告",
            due = Instant.parse("2026-11-30T12:00:00Z"),
            checklist = listOf("封面"),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val blankIsNoOp = InboxActionEditor.applyEdits(action, mapOf("due" to ""), zone) as ProposedAction.CreateTask
        assertEquals(action.due, blankIsNoOp.due)

        val cleared = InboxActionEditor.applyEdits(action, mapOf("due" to "无"), zone) as ProposedAction.CreateTask
        assertNull(cleared.due)

        val set = InboxActionEditor.applyEdits(action, mapOf("due" to "2026-12-05 18:30"), zone) as ProposedAction.CreateTask
        assertEquals(Instant.parse("2026-12-05T10:30:00Z"), set.due)
    }

    @Test
    fun checklistEditSplitsAndTrims() {
        val action = ProposedAction.CreateTask(
            title = "提交报告",
            due = null,
            checklist = emptyList(),
            confidence = confidence,
            sourceSpans = listOf(span)
        )
        val edited = InboxActionEditor.applyEdits(action, mapOf("checklist" to "- 封面；数据表\n- 签名"), zone)
            as ProposedAction.CreateTask
        assertEquals(listOf("封面", "数据表", "签名"), edited.checklist)
    }

    @Test
    fun emptyEditsReturnSameAction() {
        val action = rescheduleAction()
        assertTrue(InboxActionEditor.applyEdits(action, emptyMap(), zone) === action)
    }
}
