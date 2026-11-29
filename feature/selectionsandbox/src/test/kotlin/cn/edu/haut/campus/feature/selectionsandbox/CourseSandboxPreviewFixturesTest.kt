package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.feature.selectionsandbox.preview.CourseSandboxPreviewFixtures
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseSandboxPreviewFixturesTest {
    @Test
    fun previewFixturesCoverExactlyElevenStateMatrix() {
        assertEquals(11, CourseSandboxPreviewFixtures.states.size)
        assertEquals(CourseSandboxStatus.entries.size, CourseSandboxPreviewFixtures.states.size)
        CourseSandboxStatus.entries.forEach { status ->
            assertTrue("缺少状态 " + status, CourseSandboxPreviewFixtures.states.containsKey(status))
            assertEquals(status, CourseSandboxPreviewFixtures.stateFor(status).status)
        }
    }

    @Test
    fun contentFixtureContainsComparisonAndNoSubmitCopy() {
        val content = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT)
        assertEquals(2, content.comparisonScenarios.size)
        assertTrue(content.generatedPlans.single().coverages.isNotEmpty())
        val infeasible = CourseSandboxPreviewFixtures.infeasible()
        assertTrue(infeasible.conflictCoreLabels.size >= 2)
        assertTrue(infeasible.draftConflictMessages.single().contains("冲突"))
    }
}
