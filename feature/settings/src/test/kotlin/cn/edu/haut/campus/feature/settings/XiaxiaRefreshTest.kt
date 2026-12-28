package cn.edu.haut.campus.feature.settings

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSampleTheme
import cn.edu.haut.campus.core.model.*
import cn.edu.haut.campus.feature.settings.hub.preview.CampusCommunityPreviewFixtures as Directory
import cn.edu.haut.campus.feature.settings.hub.state.CampusCommunityUiAction
import cn.edu.haut.campus.feature.settings.hub.ui.CampusCommunityScreenContent
import cn.edu.haut.campus.feature.settings.root.ui.StudioSample
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class XiaxiaRefreshTest {
    @get:Rule val compose = createComposeRule()
    private val effects = XiaxiaCatalog.all.filter { it.issue == 36 }
    private var effect by mutableStateOf(effects.first())
    private val mix get() = XiaxiaMix(overrides = mapOf(MotionSlot.REFRESH to effect.id))
    private val indicator get() = compose.onNodeWithTag("xiaxia_refresh_indicator")
    private val requests = mutableListOf<CompletableDeferred<Result<CampusCommunityCloudCatalog>>>()

    private fun directory(quiet: Boolean) {
        val actions = object : CampusCommunityUiAction by Directory.previewActions {
            override suspend fun refreshCampusCommunityContent(): Result<CampusCommunityCloudCatalog> {
                val response = CompletableDeferred<Result<CampusCommunityCloudCatalog>>()
                requests += response
                return response.await()
            }
        }
        compose.setContent {
            CampusPreviewHarness(reduceMotion = quiet) {
                XiaxiaSampleTheme(mix) {
                    CampusCommunityScreenContent(Directory.richContent, actions, onBack = {})
                }
            }
        }
        // 页面首次装载会自动同步，单独核对，不计入手动刷新。
        compose.runOnIdle { requests.single().complete(Result.success(Directory.richCatalog)) }
        compose.waitForIdle()
        indicator.assertDoesNotExist()
    }

    private fun drag() {
        compose.onRoot().performTouchInput {
            down(percentOffset(.72f,.34f))
            moveTo(percentOffset(.72f,.42f), 120)
            moveTo(percentOffset(.72f,.65f), 320)
        }
    }

    @Test fun everySceneCommitsOnceOnReleaseAndGuardsBothEntrancesUntilReply() {
        directory(false)
        val screen = compose.onRoot()
        for ((index, fx) in effects.withIndex()) {
            compose.runOnIdle { effect = fx }
            val start = 1+index*2
            screen.performTouchInput { swipe(percentOffset(.72f,.34f),percentOffset(.72f,.44f),300) }
            compose.mainClock.advanceTimeBy(450)
            indicator.assertDoesNotExist()
            drag()
            indicator.assertContentDescriptionEquals("松手刷新")
            screen.performTouchInput { cancel() }
            compose.mainClock.advanceTimeBy(450)
            indicator.assertDoesNotExist()
            drag()
            screen.performTouchInput { moveTo(percentOffset(.72f,.43f),300) }
            indicator.assertContentDescriptionEquals("继续下拉")
            screen.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(450)
            compose.runOnIdle { assertEquals(fx.id,start,requests.size) }
            drag()
            compose.runOnIdle { assertEquals(fx.id,start,requests.size) }
            screen.performTouchInput { up() }
            indicator.assertContentDescriptionEquals("正在刷新")
            compose.onNodeWithText("刷新中…").performClick()
            drag()
            screen.performTouchInput { up() }
            compose.runOnIdle {
                assertEquals(fx.id,start+1,requests.size)
                requests.last().complete(Result.failure(java.io.IOException()))
            }
            compose.mainClock.advanceTimeBy(700)
            indicator.assertDoesNotExist()
            compose.onNodeWithText("当前无法连接目录服务", substring = true).assertExists()
            compose.onNodeWithText("刷新").performClick()
            indicator.assertContentDescriptionEquals("正在刷新")
            compose.runOnIdle {
                assertEquals(fx.id,start+2,requests.size)
                requests.last().complete(Result.success(Directory.richCatalog))
            }
            compose.mainClock.advanceTimeBy(700)
            indicator.assertDoesNotExist()
            compose.onNodeWithText("已更新目录", substring = true).assertExists()
        }
    }

    @Test fun staticScenesKeepGestureAndButtonWithoutSubmittingOnMultiTouch() {
        directory(true)
        for ((i, fx) in effects.withIndex()) {
            compose.runOnIdle { effect = fx }
            drag()
            compose.onRoot().performTouchInput { down(1,center); up(1); up(0) }
            indicator.assertDoesNotExist()
            compose.runOnIdle { assertEquals(fx.id,1+i,requests.size) }
            drag()
            indicator.assertContentDescriptionEquals("松手刷新")
            compose.onRoot().performTouchInput { up() }
            compose.mainClock.advanceTimeBy(1550)
            indicator.assertContentDescriptionEquals("正在刷新")
            compose.onNodeWithText("刷新中…").performClick()
            compose.runOnIdle {
                assertEquals(fx.id,2+i,requests.size)
                requests.last().complete(Result.success(Directory.richCatalog))
            }
            indicator.assertDoesNotExist()
        }
    }

    @Test fun everySampleHasIndependentTrialAndAccessibleButton() {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) { StudioSample(mix, MotionSlot.REFRESH) }
        }
        for (fx in effects) {
            compose.runOnIdle { effect = fx }
            val button = compose.onNodeWithTag("xiaxia_refresh")
            button.assertTextContains("试用刷新 · 0").performClick()
            button.assertIsNotEnabled()
            compose.mainClock.advanceTimeBy(1300)
            button.assertTextContains("试用刷新 · 1")
            compose.onNodeWithTag("xiaxia_pull").performTouchInput {
                swipe(percentOffset(.85f,.01f),percentOffset(.85f,.99f),500)
            }
            compose.mainClock.advanceTimeBy(1300)
            button.assertTextContains("试用刷新 · 2")
        }
    }
}
