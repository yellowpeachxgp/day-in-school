package cn.edu.haut.campus.feature.opportunities

import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.feature.opportunities.preview.OpportunitiesPreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpportunitiesPreviewFixturesTest {

    @Test
    fun matrixCoversRequiredSkeletonStates() {
        assertEquals(0, OpportunitiesPreviewFixtures.emptyFilter().items.size)
        assertTrue(OpportunitiesPreviewFixtures.error().errorMessage!!.isNotBlank())
        assertTrue(OpportunitiesPreviewFixtures.needsVerification().items.single().missingRequirementIds.isNotEmpty())
        assertTrue(OpportunitiesPreviewFixtures.manualOverride().items.single().manuallyOverridden)
        val defaultMaterial = OpportunitiesPreviewFixtures.item().materials.single()
        assertEquals(null, defaultMaterial.completedAt)
        assertEquals(null, defaultMaterial.expiresAt)
        assertFalse(defaultMaterial.effectivelyCompleted)
        val expiredMaterial = OpportunitiesPreviewFixtures.trackedProgressExpiredMaterial().items.single().materials.single()
        assertTrue(expiredMaterial.expired)
        assertNotNull(expiredMaterial.completedAt)
        assertEquals(EligibilityState.NEEDS_VERIFICATION, OpportunitiesPreviewFixtures.trackedProgressExpiredMaterial().items.single().effectiveEligibility)
    }

    @Test
    fun userAttestationFixtureNeverPretendsAutomaticComputedSatisfaction() {
        val requirement = OpportunitiesPreviewFixtures.item().requirements.first { it.id == "gpa-3" }
        assertEquals(null, requirement.factSource)
        assertEquals(RequirementSatisfaction.UNKNOWN, requirement.automaticSatisfaction)

        val computed = OpportunitiesPreviewFixtures.item(requirementSource = RequirementFactSource.COMPUTED)
            .requirements.first { it.id == "gpa-3" }
        assertEquals(RequirementFactSource.COMPUTED, computed.factSource)
        assertEquals(RequirementSatisfaction.SATISFIED, computed.automaticSatisfaction)
    }

    @Test
    fun attestationReviewDueDeadlineAndSubmittedFixturesAreHonest() {
        val attestedItem = OpportunitiesPreviewFixtures.userAttestationStillNeedsVerification().items.single()
        val attested = attestedItem.requirements.first { it.id == "materials" }
        assertEquals(RequirementFactSource.USER_ATTESTATION, attested.factSource)
        assertEquals(RequirementSatisfaction.SATISFIED, attested.satisfaction)
        assertEquals(RequirementSatisfaction.UNKNOWN, attested.automaticSatisfaction)
        assertEquals(EligibilityState.NEEDS_VERIFICATION, attestedItem.effectiveEligibility)

        assertEquals(DataPackFreshness.REVIEW_DUE, OpportunitiesPreviewFixtures.reviewDue().items.single().freshness)

        val submitted = OpportunitiesPreviewFixtures.submittedDeadline().items.single()
        assertEquals(OpportunityApplicationStatus.SUBMITTED, submitted.applicationStatus)
        assertTrue(submitted.deadlineAt!!.isNotBlank())
    }
}
