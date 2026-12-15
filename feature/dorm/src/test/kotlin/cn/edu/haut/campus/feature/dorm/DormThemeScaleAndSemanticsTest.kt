package cn.edu.haut.campus.feature.dorm

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.dorm.preview.DormPreviewFixtures
import cn.edu.haut.campus.feature.dorm.preview.DormStageNPreviewHarness
import cn.edu.haut.campus.feature.dorm.state.DormScreenStatus
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.DutyLeaveKey
import cn.edu.haut.campus.feature.dorm.ui.DormScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 宿舍协作阶段 N 黄金图（账本/值日/报修 Tab + UCR-003 降级 + 浅/深/200%）与无障碍语义测试。
 * Golden 仅允许在 `<devbox>` Linux 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class DormThemeScaleAndSemanticsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun contentDarkGolden() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.stateFor(DormScreenStatus.CONTENT),
                darkTheme = true,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun contentFontScale200Golden() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.stateFor(DormScreenStatus.CONTENT),
                fontScale = 2f,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun dutyTabLightGolden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.dutyTabContent, darkTheme = false)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun dutyTabDarkGolden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.dutyTabContent, darkTheme = true)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun dutyTabFontScale200Golden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.dutyTabContent, fontScale = 2f)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun repairsTabLightGolden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.repairsTabContent, darkTheme = false)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun repairsTabDarkGolden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.repairsTabContent, darkTheme = true)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun repairsTabFontScale200Golden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.repairsTabContent, fontScale = 2f)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ucr003CloudUnsupportedLightGolden() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.cloudGracefulDegradeUnsupported,
                darkTheme = false,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        compose.onNodeWithText("当前云端暂未启用宿舍协作能力").assertIsDisplayed()
        compose.onNodeWithText("Route not found", substring = true).assertDoesNotExist()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ucr003CloudUnsupportedDarkGolden() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.cloudGracefulDegradeUnsupported,
                darkTheme = true,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ledgerAmountRowsAndActionButtonsDoNotClipAt200PercentFontScale() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.stateFor(DormScreenStatus.CONTENT),
                fontScale = 2f,
            )
        }
        val submitBtn = compose.onNodeWithText("追加记账（不付款）").performScrollTo().assertIsDisplayed()
        assertTrue("追加记账按钮高度不足 48dp", submitBtn.getUnclippedBoundsInRoot().height >= 48.dp)

        compose.onNodeWithText("¥6.66").performScrollTo().assertIsDisplayed()
        val proposeBtn = compose.onNodeWithText("按当前余额提出结算").performScrollTo().assertIsDisplayed()
        assertTrue("提出结算按钮高度不足 48dp", proposeBtn.getUnclippedBoundsInRoot().height >= 48.dp)
    }

    @Test
    fun repairRatingButtonsWrapAndExposeSemanticsAt200PercentFontScale() {
        val actions = mutableListOf<DormUiAction>()
        compose.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                DormScreen(
                    state = DormPreviewFixtures.repairsTabContent,
                    onAction = { actions += it },
                )
            }
        }
        val rating5 = compose.onNodeWithContentDescription("给该报修协调打 5 分")
            .performScrollTo()
            .assertIsDisplayed()
        val bounds = rating5.getUnclippedBoundsInRoot()
        assertTrue("评分按钮高度不足 48dp: ${bounds.height}", bounds.height >= 48.dp)
        assertTrue("评分按钮宽度不足 48dp: ${bounds.width}", bounds.width >= 48.dp)

        rating5.performClick()
        assertEquals(
            listOf(DormUiAction.ReviewRepair("70000000-0000-4000-8000-000000000002", 5)),
            actions,
        )
    }

    @Test
    fun leaveEditorAndSubmitUseTheVisibleTaskAndGroup() {
        val source = DormPreviewFixtures.contentSnapshot
        val key = DutyLeaveKey(DormPreviewFixtures.groupId, source.dutyTasks.single().taskId)
        val state = DormPreviewFixtures.dutyTabContent.copy(
            leaveReasons = mapOf(key to "本次外出", key.copy(groupId = "other") to "另一个群的草稿"),
        )
        val actions = mutableListOf<DormUiAction>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                DormScreen(state = state, onAction = { actions += it })
            }
        }
        compose.onNodeWithText("另一个群的草稿").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText("本次外出")).performScrollTo().performTextReplacement("实习")
        compose.onNodeWithText("请假").performScrollTo().performClick()
        assertEquals(
            listOf(DormUiAction.UpdateLeaveReason(key, "实习"), DormUiAction.SkipDutyTask(key)),
            actions,
        )
    }

    @Test
    fun anotherMemberCanInspectLegacyDutyNotesWithoutChangingTheRecord() {
        val source = DormPreviewFixtures.contentSnapshot
        val task = source.dutyTasks.single().copy(
            status = DormDutyTaskStatus.CONFIRMED,
            completionNote = "骨架 UI 确认完成",
            confirmationNote = "骨架 UI 复核确认",
        )
        val skipped = task.copy(
            taskId = "leave",
            status = DormDutyTaskStatus.SKIPPED,
            completionNote = null,
            confirmationNote = null,
            skipReason = "请假且暂无 accepted 代值",
        )
        val state = DormPreviewFixtures.dutyTabContent.copy(
            currentCloudUserId = DormPreviewFixtures.cloudUser3,
            snapshot = source.copy(dutyTasks = listOf(task, skipped), dutySwaps = emptyList()),
        )
        val actions = mutableListOf<DormUiAction>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                DormScreen(state = state, onAction = { actions += it })
            }
        }

        compose.onNodeWithText("骨架 UI", substring = true).assertDoesNotExist()
        compose.onNodeWithText("accepted", substring = true).assertDoesNotExist()
        compose.onNodeWithText("查看原始确认说明").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("查看原始完成说明").performScrollTo().performClick()
        compose.onNodeWithText("完成说明：骨架 UI 确认完成").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("收起原始完成说明").performScrollTo().performClick()
        compose.onNodeWithText("骨架 UI", substring = true).assertDoesNotExist()
        compose.onNodeWithText("查看原始请假原因").performScrollTo().performClick()
        compose.onNodeWithText("请假原因：请假且暂无 accepted 代值").performScrollTo().assertIsDisplayed()
        assertTrue(actions.isEmpty())
        assertEquals("骨架 UI 确认完成", state.snapshot?.dutyTasks?.first()?.completionNote)
    }

    @Test
    fun dutyHistoryMatchesOnlyTheExactFieldAndCoverType() {
        val source = DormPreviewFixtures.contentSnapshot
        val task = source.dutyTasks.single().copy(
            completionNote = "骨架 UI 确认完成，已清扫",
            confirmationNote = "骨架 UI 确认完成",
        )
        val cover = source.dutySwaps.single().copy(reason = "骨架 UI 发起单次代值请求")
        val swap = cover.copy(swapId = "swap", type = "SWAP")
        val state = DormPreviewFixtures.dutyTabContent.copy(
            snapshot = source.copy(dutyTasks = listOf(task), dutySwaps = listOf(cover, swap)),
        )
        compose.setContent { DormStageNPreviewHarness(state) }

        compose.onNodeWithText("完成说明：骨架 UI 确认完成，已清扫").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("确认说明：骨架 UI 确认完成").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("查看原始原因").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("原因：骨架 UI 发起单次代值请求").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settlementHistoryFoldsTheOldTemplateButShowsAnIdenticalLedgerNote() {
        val source = DormPreviewFixtures.contentSnapshot
        val text = "由宿舍协作骨架按当前余额生成；确认只记账，不付款"
        val state = DormPreviewFixtures.stateFor(DormScreenStatus.CONTENT).copy(
            snapshot = source.copy(
                settlements = listOf(source.settlements.single().copy(note = text)),
                ledgerEntries = listOf(source.ledgerEntries.last().copy(note = text)),
            ),
        )
        compose.setContent { DormStageNPreviewHarness(state) }

        compose.onNodeWithText("结算备注：$text").assertDoesNotExist()
        compose.onNodeWithText("记账备注：$text").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("查看原始结算备注").performScrollTo().performClick()
        compose.onNodeWithText("结算备注：$text").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun repairHistoryKeepsDescriptionAndFoldsOnlyTheLegacyResolution() {
        val source = DormPreviewFixtures.contentSnapshot
        val repair = source.repairs.single().copy(
            description = "骨架 UI 状态流转",
            resolutionNote = "骨架 UI 状态流转",
        )
        val state = DormPreviewFixtures.repairsTabContent.copy(snapshot = source.copy(repairs = listOf(repair)))
        compose.setContent { DormStageNPreviewHarness(state) }

        compose.onNodeWithText("骨架 UI 状态流转").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("处理备注：骨架 UI 状态流转").assertDoesNotExist()
        compose.onNodeWithText("查看原始处理备注").performScrollTo().performClick()
        compose.onNodeWithText("处理备注：骨架 UI 状态流转").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun staleGroupExplainsWhichDetailsRequireRefresh() {
        compose.setContent { DormStageNPreviewHarness(DormPreviewFixtures.stateFor(DormScreenStatus.STALE)) }

        compose.onNodeWithText("正在显示本机保存的群组信息").assertIsDisplayed()
        compose.onNodeWithText("群组信息可能已过期。请联网刷新后查看成员、账本、值日和报修明细。").assertIsDisplayed()
        compose.onNodeWithText("我的角色 群主 · 上次保存的信息", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("元数据", substring = true).assertDoesNotExist()
    }

    @Test
    fun loadingStateUsesDeterminateProgressIndicator() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.stateFor(DormScreenStatus.LOADING))
        }
        compose.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        compose.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
    }
}
