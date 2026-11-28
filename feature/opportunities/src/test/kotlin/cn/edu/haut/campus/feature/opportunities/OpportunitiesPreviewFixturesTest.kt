package cn.edu.haut.campus.feature.opportunities

import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.feature.opportunities.preview.OpportunitiesPreviewFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpportunitiesPreviewFixturesTest {

    @Test
    fun matrixCoversRequiredSkeletonStates() {
        assertEquals(0, OpportunitiesPreviewFixtures.emptyFilter().items.size)
        assertTrue(OpportunitiesPreviewFixtures.error().errorMessage!!.isNotBlank())
        assertTrue(OpportunitiesPreviewFixtures.needsVerification().items.single().missingRequirementIds.isNotEmpty())
        assertTrue(OpportunitiesPreviewFixtures.manualOverride().items.single().manuallyOverridden)
        assertTrue(OpportunitiesPreviewFixtures.trackedProgressExpiredMaterial().items.single().materials.single().expired)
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
}
