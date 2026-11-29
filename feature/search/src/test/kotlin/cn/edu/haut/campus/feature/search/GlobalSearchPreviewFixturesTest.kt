package cn.edu.haut.campus.feature.search

import cn.edu.haut.campus.feature.search.preview.GlobalSearchPreviewFixtures
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.SearchHitDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalSearchPreviewFixturesTest {
    @Test
    fun previewFixturesCoverCompleteElevenStateMatrix() {
        assertEquals(11, GlobalSearchStatus.entries.size)
        assertEquals(GlobalSearchStatus.entries.size, GlobalSearchPreviewFixtures.states.size)
        GlobalSearchStatus.entries.forEach { status ->
            assertEquals(status, GlobalSearchPreviewFixtures.stateFor(status).status)
        }
    }

    @Test
    fun contentFixtureCoversCourseMaterialExamAndPersonalEventPositioning() {
        val content = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT)
        assertTrue(content.results.size >= 4)
        assertTrue(content.results.any { it.destination == SearchHitDestination.TIMETABLE && it.canNavigate })
        assertTrue(content.results.any { it.destination == SearchHitDestination.GRADES && it.canNavigate })
        assertTrue(content.results.any { it.destination == SearchHitDestination.TODAY && it.canNavigate })
        val material = content.results.first { it.destination == SearchHitDestination.KNOWLEDGE }
        assertFalse(material.canNavigate)
        assertEquals(2, material.pageIndex)
        assertTrue(material.locationLabel.contains("第 3 页"))
    }

    @Test
    fun historyFixtureShowsActorOperationAndRevertBoundary() {
        val drawer = GlobalSearchPreviewFixtures.historyDrawer
        assertTrue(drawer.entries.isNotEmpty())
        assertTrue(drawer.entries.any { it.opLabel == "创建" })
        assertTrue(drawer.entries.any { it.opLabel == "修改" && it.canRevert })
        assertTrue(drawer.entries.all { it.timeLabel.isNotBlank() && it.changedSummary.isNotBlank() })
    }
}
