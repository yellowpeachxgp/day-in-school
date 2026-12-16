package cn.edu.haut.campus.feature.map.simulation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.map.replay.DayReplayUiAction
import cn.edu.haut.campus.feature.map.replay.ui.DayReplayScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SimulationPanelTest {
    @get:Rule val compose = createComposeRule()

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    private fun button(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    @Test fun 回放正文接入模拟并沿用播放动作且切换通勤后清除场景() {
        val day = mutableStateOf(SimulationPreviewFixtures.replay)
        val actions = mutableListOf<DayReplayUiAction>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                DayReplayScreen(
                    state = day.value,
                    onAction = { actions.add(it) },
                    onClose = {},
                    simulation = { state, dispatch ->
                        SimulationPanel(state, state.comparisonOnly, dispatch)
                    }
                )
            }
        }
        compose.onNodeWithTag("day_replay_root").assertIsDisplayed()
        compose.onNodeWithTag("simulation_body").assertDoesNotExist()
        button("simulation_toggle")
        tap("三维片区")
        tap("按时间播放")
        assertEquals(DayReplayUiAction.TogglePlay, actions.single())

        compose.runOnIdle { day.value = SimulationPreviewFixtures.compare.copy(comparisonOnly = true) }
        compose.onNodeWithTag("simulation_body").assertDoesNotExist()
        compose.onNodeWithTag("district_scene").assertDoesNotExist()
        button("simulation_toggle")
        compose.onNodeWithTag("simulation_body").assertExists()
        compose.onNodeWithText("三维片区").assertDoesNotExist()
        compose.onNodeWithText("引导路线").assertDoesNotExist()
    }

    @Test fun 未装配模拟的回放页不显示入口() {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                DayReplayScreen(state = SimulationPreviewFixtures.replay, onAction = {}, onClose = {})
            }
        }
        compose.onNodeWithTag("day_replay_root").assertIsDisplayed()
        compose.onNodeWithTag("simulation_toggle").assertDoesNotExist()
    }

    @Test fun 独立通勤仅按需对比且收起清除情景() {
        val actions = mutableListOf<DayReplayUiAction>()
        compose.setContent {
            SimulationPreviewContent(SimulationPreviewFixtures.compare, compare = true) { actions.add(it) }
        }
        compose.onNodeWithTag("simulation_body").assertDoesNotExist()
        button("simulation_toggle")
        compose.onNodeWithText("三维片区").assertDoesNotExist()
        compose.onNodeWithText("引导路线").assertDoesNotExist()
        tap("情景参数")
        tap("雨天慢行")
        tap("教学区中路")
        compose.onNodeWithText("模拟施工 · 教学区中路").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("假设雨天每分钟 54 米", substring = true).performScrollTo().assertIsDisplayed()
        button("simulation_toggle")
        compose.onNodeWithTag("simulation_body").assertDoesNotExist()
        button("simulation_toggle")
        compose.onNodeWithText("模拟施工 · 教学区中路").assertDoesNotExist()
        compose.onNodeWithText("假设常速每分钟 72 米", substring = true).performScrollTo().assertIsDisplayed()
        assertTrue(actions.isEmpty())
    }

    @Test fun 回放通过现有游标播放且收起不再绘制片区() {
        val actions = mutableListOf<DayReplayUiAction>()
        compose.setContent {
            SimulationPreviewContent(SimulationPreviewFixtures.replay, compare = false) { actions.add(it) }
        }
        button("simulation_toggle")
        compose.onNodeWithTag("district_scene").assertDoesNotExist()
        tap("三维片区")
        compose.onNodeWithTag("district_scene").performScrollTo().assertIsDisplayed()
        tap("按时间播放")
        assertEquals(DayReplayUiAction.TogglePlay, actions.single())
        tap("三维片区")
        compose.onNodeWithTag("district_scene").assertDoesNotExist()
    }

    @Test fun 空日程仍可手选报到路线切到考试时清空旧结果() {
        compose.setContent { SimulationPreviewContent(SimulationPreviewFixtures.empty, compare = false) }
        button("simulation_toggle")
        tap("引导路线")
        compose.onNodeWithTag("guide_result").assertDoesNotExist()
        button("guide_start_r_gate_south")
        button("guide_target_0")
        compose.onNodeWithTag("guide_result").performScrollTo().assertIsDisplayed()
        tap("考试找楼")
        compose.onNodeWithTag("guide_result").assertDoesNotExist()
        compose.onNodeWithText("当天没有可引用的考试找楼行程", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("guide_target_0").assertDoesNotExist()
        tap("新生报到")
        compose.onNodeWithTag("guide_target_0").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("guide_result").assertDoesNotExist()
        button("guide_target_0")
        compose.onNodeWithTag("guide_result").assertDoesNotExist()
        button("guide_start_r_gate_south")
        compose.onNodeWithTag("guide_result").performScrollTo().assertIsDisplayed()
    }
}
