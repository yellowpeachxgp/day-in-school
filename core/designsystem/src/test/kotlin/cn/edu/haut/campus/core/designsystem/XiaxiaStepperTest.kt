package cn.edu.haut.campus.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaStepper
import cn.edu.haut.campus.core.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class XiaxiaStepperTest {
    @get:Rule val compose = createComposeRule()
    private var value by mutableIntStateOf(10)
    private val writes = mutableListOf<Int>()

    private fun mount(id: String, range: IntRange = 1..180) {
        compose.setContent {
            val mix = XiaxiaMix(overrides = mapOf(MotionSlot.COUNT to id), reduced = true)
            HautCampusTheme(xiaxia = mix) {
                Box(Modifier.padding(12.dp)) {
                    Column {
                        XiaxiaStepper(value, range, "分钟") { value = it; writes.add(it) }
                    }
                }
            }
        }
    }

    @Test fun pullCommitsOnlyOnceOnReleaseAndCancelRestoresHandle() {
        mount("38-count-drag")
        val handle = compose.onNodeWithTag("xiaxia_count")
        handle.performTouchInput { down(center); moveTo(percentOffset(.96f, .5f)) }
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
        handle.performTouchInput { cancel() }
        handle.performTouchInput { swipe(center, percentOffset(.56f,.5f), 150) }
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
        handle.performTouchInput { swipe(center, percentOffset(.94f,.5f), 250) }
        handle.performTouchInput { swipe(center, percentOffset(.04f,.5f), 250) }
        compose.runOnIdle { assertEquals(listOf(11,10), writes) }
    }

    @Test fun longPressAcceleratesAndDoesNotClickOnReleaseOrRepeatAfterCancel() {
        mount("38-count-hold")
        val plus = compose.onNodeWithTag("xiaxia_plus")
        plus.performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(listOf(11), writes) }
        compose.mainClock.autoAdvance = false
        plus.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1100)
        val first = writes.size
        assertTrue("长按未生效 $writes", first >= 3)
        compose.mainClock.advanceTimeBy(650)
        val second = writes.size
        assertTrue("加速未生效 $writes", second - first > first - 1)
        plus.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(700)
        assertEquals(second, writes.size)
        plus.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(650)
        plus.performTouchInput { cancel() }
        val end = writes.size
        compose.mainClock.advanceTimeBy(900)
        assertEquals(end, writes.size)
        assertTrue(end > second)
        assertEquals((11..value).toList(), writes)
    }

    @Test fun glassSeekCommitsAtEndAndHonorsBounds() {
        value = 3
        mount("38-count-glass", 1..5)
        val rail = compose.onNodeWithTag("xiaxia_glass_rail")
        rail.performTouchInput { down(center); moveTo(percentOffset(.97f,.5f)) }
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
        rail.performTouchInput { cancel() }
        rail.performTouchInput { swipe(center, percentOffset(.98f,.5f), 250) }
        compose.onNodeWithTag("xiaxia_plus").assertIsNotEnabled()
        rail.performTouchInput { click(percentOffset(.01f,.5f)) }
        compose.onNodeWithTag("xiaxia_minus").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(listOf(5,1), writes) }
    }
}
