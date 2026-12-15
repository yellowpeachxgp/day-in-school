package cn.edu.haut.campus.feature.settings.root.data.ui

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CampusIconPreviewTest {
    @Test
    fun onlyOneEffectiveAliasCountsAsConfirmed() {
        val standard = PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val off = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val on = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        assertEquals(false, confirmedIconSelection(standard, standard))
        assertEquals(true, confirmedIconSelection(off, on))
        assertEquals(false, confirmedIconSelection(on, off))
        assertNull(confirmedIconSelection(standard, on))
        assertNull(confirmedIconSelection(on, on))
        assertNull(confirmedIconSelection(off, off))
    }
}
