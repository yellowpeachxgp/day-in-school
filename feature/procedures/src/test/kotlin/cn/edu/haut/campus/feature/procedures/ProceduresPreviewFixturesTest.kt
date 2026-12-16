package cn.edu.haut.campus.feature.procedures

import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.feature.procedures.preview.ProceduresPreviewFixtures
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.itinerary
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
            "in-progress-materials", "emergency-branch", "scheduled-reminder", "completed", "review-due",
            "definition-changed", "busy", "schedule-dialog", "invalid-schedule", "feedback-dialog",
            "link-open-failure", "restart-confirmation"
        )
        assertEquals(expected, ProceduresPreviewFixtures.matrix.keys)
        assertEquals(ProceduresStatus.LOADING, ProceduresPreviewFixtures.loading().status)
        assertEquals(ProceduresStatus.ERROR, ProceduresPreviewFixtures.error().status)
        assertEquals(ProceduresStatus.UNSUPPORTED, ProceduresPreviewFixtures.unsupported().status)
        assertTrue(ProceduresPreviewFixtures.emptyFilter().items.isEmpty())
    }

    @Test
    fun personalItinerarySortsOnlyActiveVisitsAndKeepsTimeOnlyStepsUnlocated() {
        val state = ProceduresPreviewFixtures.scheduledReminder()
        val original = state.items.single()
        val scheduled = original.steps.single { it.scheduledStartAt != null }
        val earlier = scheduled.copy(
            id = "another-step", placeRef = null, mapTarget = null,
            scheduledStartAt = requireNotNull(scheduled.scheduledStartAt).minusSeconds(3600)
        )
        val list = state.copy(items = listOf(
            original, original.copy(id = "other", steps = listOf(earlier)),
            original.copy(id = "frozen", definitionChanged = true),
            original.copy(id = "done", steps = listOf(scheduled.copy(
                status = cn.edu.haut.campus.core.guide.GuideStepStatus.COMPLETED
            )))
        )).itinerary()
        assertEquals(listOf("other", original.id), list.map { it.item.id })
        assertEquals(null, list.first().step.mapTarget)
        assertTrue(ProceduresPreviewFixtures.unavailableCatalog().itinerary().isEmpty())
    }

    @Test
    fun branchProgressReminderAndCompletionFixturesAreHonest() {
        val awaiting = ProceduresPreviewFixtures.awaitingQuestion().items.single()
        assertTrue(awaiting.hasConditionalBranch)
        assertTrue(awaiting.questions.single().actionable)
        assertFalse(awaiting.pathComplete)
        assertEquals(listOf("confirm-scope", "prepare-materials"), awaiting.steps.map { it.id })
        assertEquals("prepare-materials", awaiting.currentStepId)
        assertTrue(awaiting.materials.single { it.name == "转诊证明" }.awaitingBranch)

        val progress = ProceduresPreviewFixtures.inProgress().items.single()
        assertEquals(GuideRunStatus.IN_PROGRESS, progress.runStatus)
        assertTrue(progress.materials.single { it.name == "转诊证明" }.required)
        assertNotNull(progress.materials.single { it.completed }.userNote)

        val emergency = ProceduresPreviewFixtures.emergencyBranch().items.single()
        assertTrue(emergency.materials.none { it.name == "转诊证明" })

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
        assertNotNull(ProceduresPreviewFixtures.invalidSchedule().scheduleDraft?.errorMessage)
        assertNotNull(ProceduresPreviewFixtures.feedbackDialog().feedbackDraft?.generatedText)
        assertNotNull(ProceduresPreviewFixtures.linkOpenFailure().linkOpenFailure)
        assertNotNull(ProceduresPreviewFixtures.restartConfirmation().restartConfirmItemId)
    }
}
