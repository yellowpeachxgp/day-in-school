package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.model.HomeCardModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusLifeAccessTest {
    @Test
    fun togglingServicesNeverRewritesPersonalLayout() {
        val initial = AppPreferencesState(hiddenHomeCards = setOf(HomeCardModule.STUDY_FOCUS.id))
        val disabled = initial.copy(utilitiesEnabled = false, libraryNativeEnabled = false, librarySeatEnabled = false)
        val visible = disabled.effectiveHiddenHomeCards(true)
        for (module in listOf(HomeCardModule.DORM_ELECTRICITY, HomeCardModule.LIBRARY_CATALOG, HomeCardModule.LIBRARY_SEAT)) {
            assertTrue(module.id in visible)
            assertFalse(disabled.canOpenCampusLife(module, true))
        }
        val restored = disabled.copy(utilitiesEnabled = true, libraryNativeEnabled = true, librarySeatEnabled = true)
        assertEquals(initial.hiddenHomeCards, restored.effectiveHiddenHomeCards(true))
        assertEquals(initial.homeCardOrder, restored.homeCardOrder)
        assertEquals(initial.fullWidthHomeCards, restored.fullWidthHomeCards)
    }

    @Test
    fun externalSchoolCannotInheritSchoolBoundCardsEvenFromOldEnabledLayout() {
        val settings = AppPreferencesState()
        assertTrue(settings.canOpenCampusLife(HomeCardModule.STUDY_FOCUS, false))
        assertFalse(settings.copy(focusEnabled = false).canOpenCampusLife(HomeCardModule.STUDY_FOCUS, true))
        for (module in listOf(HomeCardModule.DORM_ELECTRICITY, HomeCardModule.LIBRARY_CATALOG,
            HomeCardModule.LIBRARY_SEAT, HomeCardModule.EMPTY_CLASSROOM, HomeCardModule.CAMPUS_DINING,
            HomeCardModule.CAMPUS_COMMUNITY, HomeCardModule.COMPETITION_GUIDE)) {
            assertFalse(settings.canOpenCampusLife(module, false))
        }
    }
}
