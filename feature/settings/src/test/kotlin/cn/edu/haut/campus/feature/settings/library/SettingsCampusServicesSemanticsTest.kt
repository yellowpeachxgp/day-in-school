package cn.edu.haut.campus.feature.settings.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.dorm.preview.DormElectricityPreviewFixtures
import cn.edu.haut.campus.feature.settings.dorm.ui.DormElectricityScreenContent
import cn.edu.haut.campus.feature.settings.emptyclassroom.preview.EmptyClassroomPreviewFixtures
import cn.edu.haut.campus.feature.settings.emptyclassroom.ui.EmptyClassroomScreenContent
import cn.edu.haut.campus.feature.settings.library.catalog.preview.LibraryCatalogPreviewFixtures
import cn.edu.haut.campus.feature.settings.library.catalog.ui.LibraryCatalogScreenContent
import cn.edu.haut.campus.feature.settings.library.seat.preview.LibrarySeatPreviewFixtures
import cn.edu.haut.campus.feature.settings.library.seat.ui.LibrarySeatBookingScreenContent
import cn.edu.haut.campus.feature.settings.schoolcenter.preview.SchoolCenterPreviewFixtures
import cn.edu.haut.campus.feature.settings.schoolcenter.ui.SchoolCenterScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02c 校园生活服务 5 页无障碍语义、来源徽章（SIMULATED/DERIVED/ESTIMATED/UNVERIFIED）、
 * 48dp 触控热区、自定义目标时刻 T（不写死 07:00）、T−5 复检展示与 10 态矩阵测试。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class SettingsCampusServicesSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun libraryCatalog_hasAccessibleCoverDescriptions_min48dpSearchButton_andDistinctStates() {
        var currentState by mutableStateOf(LibraryCatalogPreviewFixtures.richContent)

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                LibraryCatalogScreenContent(
                    state = currentState,
                    onBack = {}
                )
            }
        }

        // 清零 LibraryCatalogScreen 原 2 处 a11y-missing-content-description：占位封面必须带书名语义描述
        composeRule
            .onNode(hasContentDescription("数据结构与算法分析（示例版）", substring = true))
            .assertIsDisplayed()

        // 检索主按钮满足 >= 48dp 最小触控高度
        composeRule
            .onNodeWithText("检索")
            .assertHeightIsAtLeast(48.dp)

        // 验证 10 态矩阵容器在非 Content 状态下真实切换渲染，不再与 Content 相同
        currentState = LibraryCatalogPreviewFixtures.loading
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()

        currentState = LibraryCatalogPreviewFixtures.errorRetryable
        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()

        currentState = LibraryCatalogPreviewFixtures.richContent.copy(matrix = SettingsUiMatrix.Offline)
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
    }

    @Test
    fun librarySeat_supportsCustomTargetTime_showsTMinus5Timeline_andSimulatedMockDrill() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                LibrarySeatBookingScreenContent(
                    state = LibrarySeatPreviewFixtures.richContent,
                    actions = LibrarySeatPreviewFixtures.previewActions,
                    onBack = {},
                    clock = LibrarySeatPreviewFixtures.fixedClock,
                    initialTargetHour = 8,
                    initialTargetMinute = 30,
                    initialMockDrillStep = 0
                )
            }
        }

        // 1. 模拟演练必须显式展示 ProvenanceBadge(SIMULATED) 并可在本地推进阶段
        composeRule.onNodeWithTag("library_seat_mock_drill_card").assertIsDisplayed()
        composeRule.onNodeWithText("模拟演练").assertIsDisplayed()
        composeRule.onNodeWithTag("library_seat_mock_drill_action")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("T−30 初检完成", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("library_seat_mock_drill_action").performClick()
        composeRule.onNodeWithText("演练 2/3 · 模拟 T−5 复检完成", substring = true).assertIsDisplayed()

        // 2. 自定义目标时刻 T（绝不写死 07:00）：切换到 14:00 后时间线预览随 T 联动更新
        composeRule.onNodeWithText("连续预约周期").performScrollTo()
        composeRule.onNodeWithText("目标提醒时刻 T（当前已选 08:30）").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("连续预约周期").performScrollTo()
        composeRule.onNodeWithText("14:00").performScrollTo().performClick()
        composeRule.onNodeWithText("目标提醒时刻 T（当前已选 14:00）").performScrollTo().assertIsDisplayed()

        // 3. T−30 初检与 T−5 复检时间节点必须显式可见
        composeRule.onNodeWithTag("library_seat_triple_timeline_preview")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("T−5 复检 13:55:00", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("T−30 初检 13:30:00", substring = true).performScrollTo().assertIsDisplayed()

        // 4. 主/次操作按钮满足 >= 48dp
        composeRule.onNodeWithText("开启到点提醒").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("前往学校选座").performScrollTo().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun emptyClassroom_showsDerivedBadge_andRoomChipsMeet48dpTouchTarget() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                EmptyClassroomScreenContent(
                    state = EmptyClassroomPreviewFixtures.richContent,
                    onNavigateToMapWithRoom = {},
                    onBack = {},
                    nowProvider = { EmptyClassroomPreviewFixtures.fixedNow }
                )
            }
        }

        // 存在本学期课表依据时展示 DERIVED（本地推导）徽章与完整 TalkBack 来源语义
        assertTrue(
            composeRule.onAllNodesWithText("本地推导").fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            composeRule.onAllNodes(hasContentDescription("数据来源：本地推导", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        )

        // 可点击教室卡片满足 >= 48dp x 48dp 触控热区并带导航语义描述
        composeRule
            .onAllNodes(hasContentDescription("导航前往", substring = true))
            .onFirst()
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun dormElectricity_showsEstimatedBadge_andHandlesStaleMatrixOverlay() {
        var currentState by mutableStateOf(DormElectricityPreviewFixtures.richContent)

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                DormElectricityScreenContent(
                    state = currentState,
                    actions = DormElectricityPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }

        // 在线电费续航估算必须明确标注 ESTIMATED（估算参考）
        composeRule.onNodeWithText("估算参考").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("预计可用约", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("查询电费").performScrollTo().assertHeightIsAtLeast(48.dp)

        // 切至 Stale 态时，顶部横幅叠加且保留既有缓存内容
        currentState = DormElectricityPreviewFixtures.staleCachedContent
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
    }

    @Test
    fun schoolCenter_marksUnverifiedPackagesHonestly_andMeets48dpAt200FontScale() {
        composeRule.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                SchoolCenterScreenContent(
                    state = SchoolCenterPreviewFixtures.richDirectoryContent,
                    directory = SchoolCenterPreviewFixtures.previewDirectory,
                    onBack = {}
                )
            }
        }

        // D1 红线：未核验学校数据包严禁伪装官方，必须展示 UNVERIFIED（未经核验）徽章
        assertTrue(
            composeRule.onAllNodesWithText("未经核验").fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            composeRule.onAllNodes(hasContentDescription("数据状态：未经核验", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        )
        composeRule
            .onNode(hasScrollAction())
            .performScrollToNode(hasText("如何适配我的学校"))
        composeRule
            .onNodeWithText("如何适配我的学校")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }
}
