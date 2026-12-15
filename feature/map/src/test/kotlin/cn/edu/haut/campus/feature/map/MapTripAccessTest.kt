package cn.edu.haut.campus.feature.map

import android.content.Context
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.feature.map.state.MapTripAccess
import cn.edu.haut.campus.feature.map.state.MapTripMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MapTripAccessTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("sample"), ProfileId("sample-a"))

    @Test
    fun replayRequiresOptInAndExplicitOpenAndDisablingItClosesTheActivePage() {
        val access = MapTripAccess(context, scope)
        assertFalse(access.replayEnabled)
        access.open(MapTripMode.REPLAY)
        assertNull(access.mode)
        access.changeReplay(true)
        assertNull(access.mode)
        assertFalse(MapTripAccess(context, scope.copy(profileId = ProfileId("sample-b"))).replayEnabled)
        val restored = MapTripAccess(context, scope)
        assertTrue(restored.replayEnabled)
        assertNull(restored.mode)
        restored.open(MapTripMode.REPLAY)
        assertEquals(MapTripMode.REPLAY, restored.mode)
        restored.changeReplay(false)
        assertNull(restored.mode)
        assertFalse(MapTripAccess(context, scope).replayEnabled)
        restored.open(MapTripMode.COMPARE)
        assertEquals(MapTripMode.COMPARE, restored.mode)
        restored.close()
        restored.changeReplay(true)
        restored.open(MapTripMode.REPLAY)
        assertEquals(MapTripMode.REPLAY, restored.mode)
        restored.clear()
        assertNull(restored.mode)
        assertFalse(MapTripAccess(context, scope).replayEnabled)
    }
}
