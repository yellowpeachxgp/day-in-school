package cn.edu.haut.campus.feature.selectionsandbox

import androidx.compose.runtime.SideEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** W3-03 组合 owner 回归：profile/generation 改变即换 VM，离开组合立即清理在途求解。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CourseSandboxSessionScopeTest {
    private class ProbeViewModel : ViewModel() {
        var cleared = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }

    private val probeFactory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ProbeViewModel() as T
    }

    @Test
    fun sessionKeySeparatesProfileAndGeneration() {
        val base = courseSandboxSessionKey("profile-a", 1L)
        assertEquals("profile-a:1", base)
        assertNotEquals(base, courseSandboxSessionKey("profile-b", 1L))
        assertNotEquals(base, courseSandboxSessionKey("profile-a", 2L))
        assertEquals("profile-a:0", courseSandboxSessionKey("profile-a", null))
    }

    @Test
    fun compositionExitClearsViewModelAndSessionSwitchCreatesNewInstance() {
        val harness = CourseSandboxCompositionHarness()
        val keyA = courseSandboxSessionKey("profile-a", 1L)
        var ownerA: CourseSandboxCompositionViewModelStoreOwner? = null
        var vmA: ProbeViewModel? = null
        harness.compose {
            val owner = rememberCourseSandboxViewModelStoreOwner(keyA)
            val vm: ProbeViewModel = viewModel(viewModelStoreOwner = owner, key = keyA, factory = probeFactory)
            SideEffect {
                ownerA = owner
                vmA = vm
            }
        }
        assertNotNull(vmA)
        assertFalse(vmA!!.cleared)

        harness.dispose()
        assertTrue("组合销毁后旧 ViewModel 必须立即清除", vmA!!.cleared)

        val keyB = courseSandboxSessionKey("profile-b", 2L)
        var ownerB: CourseSandboxCompositionViewModelStoreOwner? = null
        var vmB: ProbeViewModel? = null
        harness.compose {
            val owner = rememberCourseSandboxViewModelStoreOwner(keyB)
            val vm: ProbeViewModel = viewModel(viewModelStoreOwner = owner, key = keyB, factory = probeFactory)
            SideEffect {
                ownerB = owner
                vmB = vm
            }
        }
        assertNotNull(vmB)
        assertNotSame("Profile 切换后必须是新的 ViewModelStoreOwner", ownerA, ownerB)
        assertNotSame("Profile 切换后必须是新的 ViewModel", vmA, vmB)
        assertFalse(vmB!!.cleared)
        harness.dispose()
        assertTrue(vmB!!.cleared)
    }

    @Test
    fun routeInstallsCompositionOwnerAndCloseBoundary() {
        val repoRoot = File("../..").canonicalFile
        val route = File(repoRoot, "feature/selectionsandbox/src/main/kotlin/cn/edu/haut/campus/feature/selectionsandbox/CourseSandboxRoute.kt").readText()
        val viewModel = File(repoRoot, "feature/selectionsandbox/src/main/kotlin/cn/edu/haut/campus/feature/selectionsandbox/CourseSandboxViewModel.kt").readText()

        assertTrue(route.contains("courseSandboxSessionKey(profileId, sessionGeneration)"))
        assertTrue(route.contains("rememberCourseSandboxViewModelStoreOwner(sessionKey)"))
        assertTrue(route.contains("viewModelStoreOwner = viewModelStoreOwner"))
        assertTrue(route.contains("key = sessionKey"))
        assertTrue(route.contains("viewModel.effects.collect"))
        assertTrue(viewModel.contains("closeForSessionEnd"))
        assertTrue(viewModel.contains("(scenarioStore as? AutoCloseable)?.close()"))
    }
}
