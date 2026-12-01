package cn.edu.haut.campus.feature.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.CampusDiningRecommender
import cn.edu.haut.campus.core.domain.CanteenDishReview
import cn.edu.haut.campus.feature.today.preview.TodayPreviewFixtures
import cn.edu.haut.campus.feature.today.preview.TodayStageNPreviewHarness
import cn.edu.haut.campus.feature.today.state.TodayScreenStatus
import cn.edu.haut.campus.feature.today.state.TodayUiAction
import cn.edu.haut.campus.feature.today.ui.CampusDiningRecommendationDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02a1 今日主页无障碍与自适应排版语义测试：
 * - 验证周切换箭头 >= 48dp 触控区与 contentDescription；
 * - 验证双列 Bento 在 100% 字号并排、200% 字号自动降单列全宽；
 * - 验证 10 态统一状态视图与横幅的 heading、contentDescription、>= 48dp 按钮与 ProvenanceBadge；
 * - 验证食堂评价弹窗取消固定高度后「撤销」与星级按钮满足 >= 48dp 触控与语义；
 * - 验证透明底幕透传与悬浮 Dock 安全区避让。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class TodayAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun weekSelectorArrowsExposeContentDescriptionAnd48dpTouchTargets() {
        composeRule.setContent {
            TodayStageNPreviewHarness(
                state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
                reduceMotion = true
            )
        }

        val prevButton = composeRule.onNodeWithTag("today_week_prev_button")
        prevButton.assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val prevDesc = prevButton.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("上一周按钮需有明确语义描述", prevDesc.contains("上一周"))

        val nextButton = composeRule.onNodeWithTag("today_week_next_button")
        nextButton.assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val nextDesc = nextButton.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("下一周按钮需有明确语义描述", nextDesc.contains("下一周"))

        // 确认主页面含多个 Heading 语义（TopBar 标题 + 今日课程 + 常用功能）
        val headings = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNodes()
        assertTrue("今日主页应暴露至少 3 个 heading 语义节点，actual=${headings.size}", headings.size >= 3)

        // 确认悬浮 Dock 底部避让留白 >= 96dp
        composeRule.onNodeWithTag("today_dock_clearance_spacer")
            .performScrollTo()
            .assertHeightIsAtLeast(SpacingTokens.FloatingDockClearance)
    }

    @Test
    fun bentoGridUsesTwoColumnsAt100PercentAndSingleColumnAt200Percent() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            TodayStageNPreviewHarness(
                state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
                fontScale = fontScale,
                reduceMotion = true
            )
        }

        // 100% 字号下相邻双列卡片（自习专注 / 宿舍电费）并排同列
        val focus100 = composeRule.onNodeWithTag("today_bento_item_STUDY_FOCUS")
            .performScrollTo()
            .getUnclippedBoundsInRoot()
        val elec100 = composeRule.onNodeWithTag("today_bento_item_DORM_ELECTRICITY")
            .performScrollTo()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "100% 字号下双列 Bento 应横向并排: focus=$focus100, elec=$elec100",
            focus100.right <= elec100.left + SpacingTokens.Xl && focus100.left < elec100.left
        )

        // 200% 字号下自动降级为单列全宽竖排（仅滚动一次至后项，避免两次独立滚动把两项对齐到同一视口底缘）
        fontScale = 2f
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_bento_item_DORM_ELECTRICITY").performScrollTo()
        composeRule.waitForIdle()
        val focus200 = composeRule.onNodeWithTag("today_bento_item_STUDY_FOCUS")
            .getUnclippedBoundsInRoot()
        val elec200 = composeRule.onNodeWithTag("today_bento_item_DORM_ELECTRICITY")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "200% 字号下 Bento 应降单列竖排: focus=$focus200, elec=$elec200",
            elec200.top >= focus200.bottom - SpacingTokens.Xs && focus200.left == elec200.left
        )
        assertTrue(
            "200% 字号下单列宽度应显著大于 100% 半宽: width200=${focus200.width}, width100=${focus100.width}",
            focus200.width > focus100.width
        )
    }

    @Test
    fun allNonContentStatesAndBannersExposeHeadings48dpActionsAndProvenance() {
        var currentStatus by mutableStateOf(TodayScreenStatus.LOADING)
        val actions = mutableListOf<TodayUiAction>()

        composeRule.setContent {
            TodayStageNPreviewHarness(
                state = TodayPreviewFixtures.stateFor(currentStatus),
                reduceMotion = true,
                onAction = { actions += it }
            )
        }

        // 1. LOADING：使用确定性静态进度，不挂起主时钟
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
        composeRule.onNodeWithTag("today_status_dock_clearance")
            .assertHeightIsAtLeast(SpacingTokens.FloatingDockClearance)

        // 2. ERROR_RETRYABLE：主恢复按钮 >= 48dp 且可点击派发同步
        currentStatus = TodayScreenStatus.ERROR_RETRYABLE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_primary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertTrue(actions.any { it is TodayUiAction.OpenImporter })

        // 3. NEEDS_LOGIN / NEEDS_PERMISSION / UNSUPPORTED / ERROR_TERMINAL
        for (status in listOf(
            TodayScreenStatus.NEEDS_LOGIN,
            TodayScreenStatus.NEEDS_PERMISSION,
            TodayScreenStatus.UNSUPPORTED,
            TodayScreenStatus.ERROR_TERMINAL
        )) {
            currentStatus = status
            composeRule.waitForIdle()
            val headings = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .fetchSemanticsNodes()
            assertTrue("$status 必须包含 heading 语义", headings.isNotEmpty())
        }

        // 4. STALE 横幅：保留正文并展示 STALE ProvenanceBadge
        currentStatus = TodayScreenStatus.STALE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        composeRule.onNodeWithText("数据陈旧").assertIsDisplayed()
        composeRule.onNodeWithText("示例高等数学").assertIsDisplayed()

        // 5. PARTIAL 横幅：保留正文并展示 ESTIMATED ProvenanceBadge（横幅与下方卡片均可携带该标签）
        currentStatus = TodayScreenStatus.PARTIAL
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_partial").assertIsDisplayed()
        composeRule.onAllNodesWithText("估算参考").onFirst().assertIsDisplayed()

        // 6. OFFLINE 横幅：保留正文
        currentStatus = TodayScreenStatus.OFFLINE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithText("示例高等数学").assertIsDisplayed()
    }

    @Test
    fun diningDialogRevokeAndStarButtonsMeet48dpAt200PercentScale() {
        val sampleCanteen = CampusDiningRecommender.CANTEENS.first()
        val sampleDish = CampusDiningRecommender.DEFAULT_DISH_CATALOG.first { it.canteenBuildingId == sampleCanteen.buildingId }
        val userReview = CanteenDishReview(
            id = "review-fixture-1",
            canteenBuildingId = sampleCanteen.buildingId,
            dishName = sampleDish.dishName,
            stallLocation = sampleDish.stallLocation,
            priceYuan = sampleDish.priceYuan,
            stars = 5,
            tags = listOf("味道正"),
            comment = "热乎实惠"
        )
        val recommendation = CampusDiningRecommender.buildRecommendation(
            date = TodayPreviewFixtures.fixedNow.toLocalDate(),
            now = TodayPreviewFixtures.fixedNow.toInstant(),
            occurrences = emptyList(),
            buildings = emptyList(),
            userReviews = listOf(userReview)
        )

        composeRule.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                CampusDiningRecommendationDialog(
                    recommendation = recommendation,
                    userReviews = listOf(userReview),
                    mealRecommendEnabled = true,
                    onToggleEnabled = {},
                    onSaveReview = { _, _, _, _, _, _, _ -> },
                    onDeleteReview = { _, _ -> },
                    onShuffle = {},
                    onTestNotification = {},
                    onNavigateToCanteen = {},
                    onDismiss = {}
                )
            }
        }

        // 切换至「饭菜打星」Tab，校验撤销按钮与星级按钮高度均 >= 48dp 且无裁切
        composeRule.onAllNodesWithText("饭菜打星", substring = true).onFirst().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_dining_revoke_review_${sampleDish.dishName}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        // 先在外层纵向滚动容器中滚入星级栏，再在横向滚动中滚入第 5 星
        composeRule.onNodeWithTag("today_dining_stars_row_${sampleDish.dishName}")
            .performScrollTo()
        composeRule.waitForIdle()

        val starDesc = "给 ${sampleDish.dishName} 打 5 星"
        composeRule.onNodeWithContentDescription(starDesc)
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
    }

    @Test
    fun pageContainerBackgroundIsTransparentUnderSoftFreshAndLiquidGlassStyles() {
        var styleKey by mutableStateOf(UiDesignStyle.FRESH_BREEZE.key)
        var observedBg = Color.Unspecified

        composeRule.setContent {
            CampusPreviewHarness(
                uiDesignStyleKey = styleKey,
                themePaletteKey = if (styleKey == UiDesignStyle.LIQUID_GLASS.key) {
                    PresetThemePalette.LIQUID_GLASS.key
                } else {
                    PresetThemePalette.HAUT_BLUE.key
                },
                reduceMotion = true
            ) {
                observedBg = XPeachTheme.pageContainerBackground
                TodayStageNPreviewHarness(
                    state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
                    uiDesignStyleKey = styleKey,
                    themePaletteKey = if (styleKey == UiDesignStyle.LIQUID_GLASS.key) {
                        PresetThemePalette.LIQUID_GLASS.key
                    } else {
                        PresetThemePalette.HAUT_BLUE.key
                    },
                    reduceMotion = true
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedBg)

        styleKey = UiDesignStyle.LIQUID_GLASS.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedBg)
    }
}
