package cn.edu.haut.campus.feature.today

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.HomeCardModule
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.core.database.ProfileDataWipePhase
import cn.edu.haut.campus.core.database.ProfileDataWipeState
import cn.edu.haut.campus.feature.today.state.TodayUiState
import cn.edu.haut.campus.feature.today.preview.TodayPreviewFixtures
import cn.edu.haut.campus.feature.today.preview.TodayStageNPreviewHarness
import cn.edu.haut.campus.feature.today.state.TodayScreenStatus
import cn.edu.haut.campus.feature.today.state.TodayUiAction
import cn.edu.haut.campus.feature.today.ui.CampusDiningRecommendationDialog
import cn.edu.haut.campus.feature.today.ui.LocalTodayClock
import cn.edu.haut.campus.feature.today.ui.STRIP_CENTER_INDEX
import cn.edu.haut.campus.feature.today.ui.TodayClock
import cn.edu.haut.campus.feature.today.ui.TodayScreen
import cn.edu.haut.campus.feature.today.ui.computeWeekStripStartIndex
import java.time.LocalDate
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun cardLayoutBlocksBothEntrancesUntilPreferencesArrive() {
        val initial = TodayUiState(status = TodayScreenStatus.CONTENT)
        var state by mutableStateOf(initial)
        val actions = mutableListOf<TodayUiAction>()
        composeRule.setContent { TodayStageNPreviewHarness(state = state, reduceMotion = true) { actions += it } }
        composeRule.onNodeWithText("常用功能").assertExists()
        composeRule.onNodeWithText("编辑").assertDoesNotExist()
        val hidden = HomeCardModule.defaultOrderIds.toSet()
        composeRule.runOnIdle { state = initial.copy(prefs = initial.prefs.copy(hiddenHomeCards = hidden)) }
        composeRule.onNodeWithText("卡片已全部隐藏，点击恢复").assertDoesNotExist()
        composeRule.runOnIdle { state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT).copy(prefs = state.prefs) }
        composeRule.onNodeWithText("卡片已全部隐藏，点击恢复").performScrollTo().performClick()
        composeRule.onNodeWithText("卡片管理").assertExists()
        composeRule.runOnIdle { state = state.copy(preferencesLoaded = false, preferencesReadFailed = true) }
        composeRule.onNodeWithText("卡片管理").assertDoesNotExist()
        composeRule.onNodeWithText("卡片已全部隐藏，点击恢复").assertDoesNotExist()
        composeRule.onNodeWithText("重试读取卡片布局").performScrollTo().performClick()
        assertEquals(listOf(TodayUiAction.RetryPreferences), actions)
        composeRule.runOnIdle { state = initial }
        composeRule.onNodeWithText("编辑").assertDoesNotExist()
        composeRule.runOnIdle { state = initial.copy(preferencesLoaded = true) }
        composeRule.onNodeWithText("编辑").performScrollTo().performClick()
        composeRule.onNodeWithText("卡片管理").assertExists()
    }

    @Test
    fun layoutMoveButtonsOnlyCommitTheSavedDraft() {
        val state = TodayUiState(status = TodayScreenStatus.CONTENT, preferencesLoaded = true)
        val actions = mutableListOf<TodayUiAction>()
        composeRule.setContent { TodayStageNPreviewHarness(state = state, reduceMotion = true) { actions += it } }
        fun open() = composeRule.onNodeWithText("编辑").performScrollTo().performClick()
        val original = HomeCardLayout(state.prefs)
        val last = original.order.lastIndex
        val tail = requireNotNull(HomeCardModule.fromId(original.order.last())).title
        val penultimate = requireNotNull(HomeCardModule.fromId(original.order[last - 1])).title
        // 先采集各位置的语义，再统一断言，保证首尾误触、取消和保存都实际执行。
        val issues = mutableListOf<String>()
        fun arrow(name: String, enabled: Boolean) = composeRule.onNodeWithContentDescription(name).apply {
            performScrollTo().assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinTouchTarget)
                .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
            val config = fetchSemanticsNode().config
            assertEquals(listOf(name), config[SemanticsProperties.ContentDescription])
            assertNull("按钮不应再朗读箭头字符", config.getOrNull(SemanticsProperties.Text))
            val role = config.getOrNull(SemanticsProperties.Role)
            if (role != Role.Button) issues += "$name 角色为 $role"
            if (config.getOrNull(SemanticsProperties.Selected) != null ||
                config.getOrNull(SemanticsProperties.StateDescription) != null
            ) issues += "$name 带选择态"
            if ((config.getOrNull(SemanticsProperties.Disabled) == null) != enabled) issues += "$name 可用性不符"
            if (enabled) assertHasClickAction()
            else {
                performTouchInput { click() }
                performSemanticsAction(SemanticsActions.OnClick)
            }
        }

        open()
        arrow("上移 近期考试", false)
        arrow("下移 $tail", false)
        arrow("下移 自习专注", true)
        arrow("上移 自习专注", true).performClick()
        composeRule.onNodeWithText("1. 自习专注").assertExists()
        arrow("上移 自习专注", false)
        arrow("上移 近期考试", true)
        composeRule.onNodeWithText("取消").performClick()
        composeRule.onNodeWithText("卡片管理").assertDoesNotExist()
        assertTrue(actions.isEmpty())

        open()
        composeRule.onNodeWithText("1. 近期考试").assertExists()
        arrow("下移 $penultimate", true).performClick()
        composeRule.onNodeWithText("${last + 1}. $penultimate").assertExists()
        arrow("下移 $penultimate", false)
        arrow("下移 $tail", true)
        assertTrue(actions.isEmpty())
        composeRule.onNodeWithText("保存").performClick()
        composeRule.onNodeWithText("卡片管理").assertDoesNotExist()
        val commit = actions.single() as TodayUiAction.CommitHomeCardLayout
        assertTrue(commit.edit.matches(state))
        val saved = original.order.toMutableList().apply { add(last - 1, removeAt(last)) }
        assertEquals(original.copy(order = saved), commit.replacement)
        assertTrue(issues.joinToString(), issues.isEmpty())
    }

    @Test
    fun cardEditorCannotSurviveConflatedSameValueRetry() = checkConflatedEdit(wipe = false)

    @Test
    fun layoutWipeClosesEditorEvenIfBothFramesShowDefaultLayout() = checkConflatedEdit(wipe = true)

    private fun checkConflatedEdit(wipe: Boolean) {
        val before = ProfileDataWipeState(1L, ProfileDataWipePhase.SUCCEEDED)
        var state by mutableStateOf(
            TodayUiState(status = TodayScreenStatus.CONTENT, preferencesLoaded = true, layoutWipeState = before)
        )
        val actions = mutableListOf<TodayUiAction>()
        composeRule.setContent { TodayStageNPreviewHarness(state = state, reduceMotion = true) { actions += it } }
        fun open() = composeRule.onNodeWithText("编辑").performScrollTo().performClick()
        open()
        val oldSave = composeRule.onNodeWithText("保存").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        // 同值重读或完整擦除发生在两帧之间，界面只见到新的代次。
        composeRule.runOnIdle {
            state = if (wipe) state.copy(layoutWipeState = before.copy(generation = 2L))
            else state.copy(preferencesReadEpoch = 1)
        }
        composeRule.onNodeWithText("卡片管理").assertDoesNotExist()
        composeRule.runOnIdle {
            assertEquals(TodayUiAction.CardEditExpired, actions.single())
            actions.clear()
        }
        open()
        composeRule.runOnIdle { oldSave() }
        composeRule.onNodeWithText("卡片管理").assertExists()
        composeRule.onNodeWithText("恢复默认").performScrollTo().performClick()
        val commit = actions.single() as TodayUiAction.CommitHomeCardLayout
        assertTrue(commit.edit.matches(state))
        assertEquals(null, commit.replacement)
    }

    @Test
    fun layoutFeedbackCanBeDismissedSeparatelyFromSync() {
        val actions = mutableListOf<TodayUiAction>()
        val state = TodayUiState(
            status = TodayScreenStatus.CONTENT,
            cardLayoutFeedback = "卡片布局未保存",
            dynamicSyncBanner = "正在同步快递…"
        )
        composeRule.setContent { TodayStageNPreviewHarness(state = state, reduceMotion = true) { actions += it } }
        composeRule.onNodeWithText("正在同步快递…").assertExists()
        composeRule.onNodeWithText("卡片布局未保存").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("收起布局提示").performScrollTo().performClick()
        assertEquals(listOf(TodayUiAction.DismissCardLayoutFeedback), actions)
    }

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
        val prevDescriptions = prevButton.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
        assertEquals("上一周按钮仅应播报一次语义描述", listOf("上一周"), prevDescriptions)

        val nextButton = composeRule.onNodeWithTag("today_week_next_button")
        nextButton.assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val nextDescriptions = nextButton.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
        assertEquals("下一周按钮仅应播报一次语义描述", listOf("下一周"), nextDescriptions)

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

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-440dpi")
    fun weekSelectorKeepsSundayVisibleAt200PercentScaleOnInitialNextPrevAndBackToday() {
        val sundayNow = ZonedDateTime.of(2026, 1, 11, 8, 0, 0, 0, HAUT_ZONE_ID)
        composeRule.setContent {
            CompositionLocalProvider(LocalTodayClock provides TodayClock { sundayNow }) {
                CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                    TodayScreen(
                        state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
                        onAction = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. 首屏（今天为周日）：1月11日 周日 完整落于日期条视口内
        assertSelectedDateFullyVisibleInWeekStrip("1月11日 周日，今天")

        // 2. 点击「下一周」：选中下周日 1月18日，保持完整可见而非滚回周一导致越界
        composeRule.onNodeWithTag("today_week_next_button").performClick()
        composeRule.waitForIdle()
        assertSelectedDateFullyVisibleInWeekStrip("1月18日 周日")

        // 3. 点击「回今天」：回到周日 1月11日，保持完整可见
        composeRule.onNodeWithText("回今天").performClick()
        composeRule.waitForIdle()
        assertSelectedDateFullyVisibleInWeekStrip("1月11日 周日，今天")

        // 4. 点击「上一周」：选中上周日 1月4日，同样保持完整可见
        composeRule.onNodeWithTag("today_week_prev_button").performClick()
        composeRule.waitForIdle()
        assertSelectedDateFullyVisibleInWeekStrip("1月4日 周日")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-440dpi")
    fun weekSelectorKeepsSaturdayVisibleAt200PercentScaleAndPreservesMondayAlignmentForMidweek() {
        val saturdayNow = ZonedDateTime.of(2026, 1, 10, 8, 0, 0, 0, HAUT_ZONE_ID)
        composeRule.setContent {
            CompositionLocalProvider(LocalTodayClock provides TodayClock { saturdayNow }) {
                CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                    TodayScreen(
                        state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
                        onAction = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 首屏（今天为周六）、点下一周、点回今天均须完整落于可视区内（不被裁切）
        assertSelectedDateFullyVisibleInWeekStrip("1月10日 周六，今天")
        composeRule.onNodeWithTag("today_week_next_button").performClick()
        composeRule.waitForIdle()
        assertSelectedDateFullyVisibleInWeekStrip("1月17日 周六")
        composeRule.onNodeWithText("回今天").performClick()
        composeRule.waitForIdle()
        assertSelectedDateFullyVisibleInWeekStrip("1月10日 周六，今天")

        // 边界函数校验：周一至周五（含基线周三 2026-01-07）在 5 格窗口下仍以周一对齐，周六/周日向右钳制
        val wednesday = LocalDate.of(2026, 1, 7)
        val mondayIndex = STRIP_CENTER_INDEX - 2
        assertEquals(mondayIndex, computeWeekStripStartIndex(wednesday, wednesday, visibleCount = 5))
        assertEquals(mondayIndex, computeWeekStripStartIndex(LocalDate.of(2026, 1, 9), wednesday, visibleCount = 5))
        assertEquals(mondayIndex + 1, computeWeekStripStartIndex(LocalDate.of(2026, 1, 10), wednesday, visibleCount = 5))
        assertEquals(mondayIndex + 2, computeWeekStripStartIndex(LocalDate.of(2026, 1, 11), wednesday, visibleCount = 5))
        assertEquals(mondayIndex, computeWeekStripStartIndex(LocalDate.of(2026, 1, 11), wednesday, visibleCount = 7))
    }

    private fun assertSelectedDateFullyVisibleInWeekStrip(dayDescSubstring: String) {
        val prevBounds = composeRule.onNodeWithTag("today_week_prev_button").getUnclippedBoundsInRoot()
        val nextBounds = composeRule.onNodeWithTag("today_week_next_button").getUnclippedBoundsInRoot()
        val dayNode = composeRule.onNodeWithContentDescription(dayDescSubstring, substring = true)
        dayNode.assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
        val dayBounds = dayNode.getUnclippedBoundsInRoot()
        assertTrue(
            "$dayDescSubstring 应完整落于日期条视口内: day=$dayBounds, viewport=[${prevBounds.right}, ${nextBounds.left}]",
            dayBounds.left >= prevBounds.right - 1.dp && dayBounds.right <= nextBounds.left + 1.dp
        )
    }

    @Test
    fun quickWeekChoiceRetainsWeekdayAndCanReturnToToday() {
        composeRule.setContent {
            TodayStageNPreviewHarness(state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT))
        }
        composeRule.onNodeWithText("选周").performScrollTo().performClick()
        composeRule.onNodeWithText("第 2 周 ·", substring = true).performScrollTo().performClick()
        composeRule.waitForIdle()
        assertSelectedDateFullyVisibleInWeekStrip("1月14日 周三")
        composeRule.onNodeWithText("回今天").performClick()
        composeRule.waitForIdle()
        assertSelectedDateFullyVisibleInWeekStrip("1月7日 周三，今天")
    }

    @Test
    fun courseDetailSavesOnlySelectedRoom() {
        val actions = mutableListOf<TodayUiAction>()
        composeRule.setContent {
            TodayStageNPreviewHarness(
                state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
                onAction = { actions += it }
            )
        }
        composeRule.onNodeWithText("示例高等数学").performScrollTo().performClick()
        composeRule.onNodeWithTag("today_once_room").performScrollTo().performTextReplacement("新教室")
        composeRule.onNodeWithText("保存本次").performScrollTo().performClick()
        val edit = actions.filterIsInstance<TodayUiAction.ChangeRoomOnce>().single()
        assertEquals("新教室", edit.room)
        assertEquals(TodayPreviewFixtures.fixedNow.toLocalDate(), edit.detailState.occurrence.date)
    }
}
