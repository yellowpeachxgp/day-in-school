package cn.edu.haut.campus.feature.procedures

import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.feature.procedures.preview.ProceduresPreviewFixtures
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProceduresPreviewFixturesTest {

    @Test
    fun matrixCoversAllSkeletonStates() {
        val expected = setOf(
            "loading", "error", "unsupported", "empty-filter", "untracked", "awaiting-question",
            "in-progress-materials", "scheduled-reminder", "completed", "review-due",
            "definition-changed", "busy", "schedule-dialog", "feedback-dialog", "restart-confirmation"
        )
        assertEquals(expected, ProceduresPreviewFixtures.matrix.keys)
        assertEquals(ProceduresStatus.LOADING, ProceduresPreviewFixtures.loading().status)
        assertEquals(ProceduresStatus.ERROR, ProceduresPreviewFixtures.error().status)
        assertEquals(ProceduresStatus.UNSUPPORTED, ProceduresPreviewFixtures.unsupported().status)
        assertTrue(ProceduresPreviewFixtures.emptyFilter().items.isEmpty())
    }

    @Test
    fun branchProgressReminderAndCompletionFixturesAreHonest() {
        val awaiting = ProceduresPreviewFixtures.awaitingQuestion().items.single()
        assertTrue(awaiting.hasConditionalBranch)
        assertTrue(awaiting.questions.single().actionable)
        assertFalse(awaiting.pathComplete)

        val progress = ProceduresPreviewFixtures.inProgress().items.single()
        assertEquals(GuideRunStatus.IN_PROGRESS, progress.runStatus)
        assertTrue(progress.materials.single().completed)
        assertNotNull(progress.materials.single().userNote)

        val scheduled = ProceduresPreviewFixtures.scheduledReminder().items.single()
        assertTrue(scheduled.steps.any { it.scheduledStartAt != null })

        val completed = ProceduresPreviewFixtures.completed().items.single()
        assertEquals(GuideRunStatus.COMPLETED, completed.runStatus)
        assertEquals(completed.resolvedStepCount, completed.completedCount)
    }

    @Test
    fun freshnessDefinitionChangeAndDialogFixturesAreExplicit() {
        assertEquals(DataPackFreshness.REVIEW_DUE, ProceduresPreviewFixtures.reviewDue().items.single().freshness)
        val changed = ProceduresPreviewFixtures.definitionChanged()
        assertTrue(changed.items.single().definitionChanged)
        assertEquals(1, changed.outdatedProgressCount)
        assertNotNull(ProceduresPreviewFixtures.scheduleDialog().scheduleDraft)
        assertNotNull(ProceduresPreviewFixtures.feedbackDialog().feedbackDraft?.generatedText)
        assertNotNull(ProceduresPreviewFixtures.restartConfirmation().restartConfirmItemId)
    }
}
