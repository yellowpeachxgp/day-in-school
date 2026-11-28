package cn.edu.haut.campus.feature.grades

import cn.edu.haut.campus.feature.grades.preview.GradesPreviewFixtures
import cn.edu.haut.campus.feature.grades.state.GradesScreenStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun regularFixturesPinAlignedTermContextForTimeStableGoldens() {
        GradesScreenStatus.entries.forEach { status ->
            val state = GradesPreviewFixtures.stateFor(status)
            assertEquals(status.name + " 必须固定自然学期，避免截图随日期漂移", "2025-2026-1", state.termContext?.naturalTermId)
            assertNull(status.name + " 默认矩阵不得携带学期错配 banner", state.termMismatchBanner)
        }
    }

    @Test
    fun termMismatchFixtureCarriesRequiredBannerText() {
        val banner = GradesPreviewFixtures.termMismatchContentState.termMismatchBanner
        assertNotNull(banner)
        assertEquals("正在查看 2025-2026-1 · 切换到本学期", banner!!.text)
    }
}
