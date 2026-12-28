package cn.edu.haut.campus

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.model.ThemeVisualDefaults
import cn.edu.haut.campus.ui.onboarding.OnboardingVisualThemeStudioStep
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.XiaxiaCatalog
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.ui.XPeachBottomDock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h851dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class XiaxiaNavigationTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app: Application = ApplicationProvider.getApplicationContext()
            Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    private val styles = XiaxiaCatalog.all.filter { it.issue == 37 }
    private var id by mutableStateOf(styles.first().id)
    private var layout by mutableStateOf(LayoutDirection.Ltr)
    private var reduced by mutableStateOf(false)
    private val choices = mutableListOf<Int>()
    private val labels = listOf("日程", "待办", "笔记")
    private var selected by mutableIntStateOf(0)

    private fun mount(dock: Boolean) {
        compose.setContent {
            val mix = XiaxiaMix(overrides = mapOf(MotionSlot.NAV to id), reduced = reduced)
            HautCampusTheme(xiaxia = mix) {
                CompositionLocalProvider(LocalLayoutDirection provides layout) {
                    Column {
                        if (dock) XPeachBottomDock(PrimaryBottomTab.entries[selected], {
                            choices.add(it.ordinal)
                            selected = it.ordinal
                        }) else XPeachSegmentedTabs(labels, selected, { choices.add(it); selected = it })
                    }
                }
            }
        }
    }

    @Test fun allDockStylesRespectDirectionAndSingleSelection() = gestures(true)
    @Test fun allSegmentStylesRespectDirectionAndSingleSelection() = gestures(false)

    private fun gestures(dock: Boolean) {
        mount(dock)
        fun tab(index: Int) = if (dock) compose.onNodeWithTag(PrimaryBottomTab.entries[index].dockTestTag)
            else compose.onNodeWithContentDescription(labels[index])
        for (fx in styles) for (direction in LayoutDirection.entries) {
            compose.runOnIdle {
                id = fx.id
                layout = direction
                selected = 0
                choices.clear()
            }
            val from = tab(0).assertIsSelected().fetchSemanticsNode().boundsInRoot.center
            val to = tab(1).fetchSemanticsNode().boundsInRoot.center
            val root = compose.onRoot()
            root.performTouchInput { down(to); cancel() }
            root.performTouchInput { down(to); down(1,from); up(1); up(0) }
            root.performTouchInput { down(to); moveTo(to.copy(y = to.y + 50.dp.toPx())); up() }
            compose.runOnIdle { assertTrue("$id $direction 取消操作 $choices", choices.isEmpty()) }
            root.performTouchInput { swipe(from,from + (to-from)*.32f,200) }
            compose.runOnIdle { assertTrue("$id $direction 短拖重选 $choices",choices.isEmpty()) }
            root.performTouchInput { swipe(from,to,240) }
            tab(1).assertIsSelected()
            compose.runOnIdle { assertEquals("$id $direction",listOf(1),choices) }
            root.performTouchInput { click(from) }
            tab(0).assertIsSelected()
            tab(2).performClick().assertIsSelected()
            tab(2).performTouchInput { click(center) }
            compose.runOnIdle { assertEquals("$id $direction",listOf(1,0,2,2),choices) }
        }
    }

    @Test fun selectedSemanticsFollowTheConfirmedTabDuringMotionAndWhenReduced() {
        mount(false)
        compose.mainClock.autoAdvance = false
        for (quiet in listOf(false,true)) for (fx in styles) {
            compose.runOnIdle { id = fx.id; selected = 0; reduced = quiet }
            compose.mainClock.advanceTimeBy(950)
            compose.onNodeWithContentDescription(labels[2]).performSemanticsAction(SemanticsActions.OnClick)
            compose.runOnIdle { assertEquals(fx.id, 2, selected) }
            // 给宿主重组和语义树各留一帧，再取动画前段。此时选框仍未到达第三项。
            compose.mainClock.advanceTimeBy(48)
            compose.onNodeWithContentDescription(labels[0]).assertIsNotSelected()
            compose.onNodeWithContentDescription(labels[1]).assertIsNotSelected()
            compose.onNodeWithContentDescription(labels[2]).assertIsSelected()
        }
    }

    @Test fun onboardingSlidersKeepSeparateGlassParametersAcrossSingleValueStyles() {
        val writes = mutableListOf<Triple<Float?,Float?,Float?>>()
        var style by mutableStateOf("33-slider-range")
        compose.setContent {
            key(style) {
                val mix = XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to style))
                HautCampusTheme(xiaxia = mix) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        OnboardingVisualThemeStudioStep(
                            prefs = AppPreferencesState(customWallpaperPath = "示例壁纸", xiaxia = mix),
                            onSelectDesignStyle = {}, onSyncDesktopWallpaper = {}, onExtractDesktopColors = {},
                            onPickGalleryWallpaper = {}, onClearWallpaper = {}, onSelectThemeMode = {},
                            onToggleDynamicColor = {}, onSelectPalette = { _,_ -> },
                            onUpdateGlassParams = { a,b,c -> writes.add(Triple(a,b,c)) }
                        )
                    }
                }
            }
        }
        for (fx in listOf("33-slider-range","18-mono-slider","33-slider-snap","34-knob-gear")) {
            compose.runOnIdle { style = fx; writes.clear() }
            compose.waitForIdle()
            val sliders = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            assertEquals("$fx 引导页滑杆数量",2,sliders.fetchSemanticsNodes().size)
            sliders[0].performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(.61f) }
            sliders[0].assertRangeInfoEquals(ProgressBarRangeInfo(.61f,ThemeVisualDefaults.WALLPAPER_CARD_ALPHA_RANGE))
            sliders[1].performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(12.5f) }
            sliders[1].assertRangeInfoEquals(ProgressBarRangeInfo(12.5f,ThemeVisualDefaults.WALLPAPER_BLUR_DP_RANGE))
            compose.runOnIdle {
                assertEquals(fx,listOf(Triple(null,null,.61f),Triple(null,12.5f,null)),writes)
            }
        }
    }
}
