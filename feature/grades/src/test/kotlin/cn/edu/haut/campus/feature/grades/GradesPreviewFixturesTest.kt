package cn.edu.haut.campus.feature.grades

import cn.edu.haut.campus.feature.grades.preview.GradesPreviewFixtures
import cn.edu.haut.campus.feature.grades.state.GradesScreenStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class GradesPreviewFixturesTest {
    @Test
    fun fixturesCoverCompleteStatusMatrix() {
        assertEquals(GradesScreenStatus.entries.size, GradesPreviewFixtures.states.size)
        GradesScreenStatus.entries.forEach { status ->
            assertEquals(status, GradesPreviewFixtures.stateFor(status).status)
        }
    }

    @Test
    fun termMismatchFixtureCarriesRequiredBannerText() {
        val banner = GradesPreviewFixtures.termMismatchContentState.termMismatchBanner
        assertNotNull(banner)
        assertEquals("正在查看 2025-2026-1 · 切换到本学期", banner!!.text)
    }
}
