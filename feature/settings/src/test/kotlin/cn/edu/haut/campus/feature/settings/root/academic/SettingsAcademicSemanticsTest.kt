package cn.edu.haut.campus.feature.settings.root.academic

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CalendarOverride
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.ReminderGlobalConfig
import cn.edu.haut.campus.core.reminder.ReconcileReport
import cn.edu.haut.campus.feature.settings.root.academic.preview.NoOpSettingsAcademicActions
import cn.edu.haut.campus.feature.settings.root.academic.preview.SettingsAcademicPreviewFixtures
import cn.edu.haut.campus.feature.settings.root.academic.state.SettingsAcademicUiAction
import cn.edu.haut.campus.feature.settings.root.academic.ui.SettingsAcademicSectionContent
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-03 `#24` 教务与课表设置项 Compose 语义与无障碍测试：
 * 1. 完整消费 10 态矩阵（含确定进度 Loading，无无限动画）；
 * 2. 原 `32.dp` 调休删除按钮与全部按钮/开关均满足 `>= 48dp` 触控热区及中文 TalkBack 语义；
 * 3. `fontScale = 2.0f` 下小组件预览画廊与双按钮自动切换纵向全宽布局；
 * 4. 新增调休弹窗与单节作息时间弹窗校验和动作派发正确。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SettingsAcademicSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun academicSectionConsumesAllTenMatrixStatesViaCampusStateContainer() {
        var currentState by mutableStateOf(SettingsAcademicPreviewFixtures.richLoading)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                ) {
                    SettingsAcademicSectionContent(
                        state = currentState,
                        actions = NoOpSettingsAcademicActions,
                        onNavigateToImporter = {},
                        onFeedback = {},
                        onRefreshWidgets = {},
                        referenceDate = SettingsAcademicPreviewFixtures.fixedReferenceDate
                    )
                }
            }
        }

        // 1. Loading：确定进度指示器，无无限旋转动画
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_indeterminate").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_academic_semester_card").assertDoesNotExist()

        // 2. Content
        currentState = SettingsAcademicPreviewFixtures.richContent
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_academic_semester_card").assertIsDisplayed()

        // 3. Partial / Stale / Offline(有缓存)：顶部横幅 + 保留配置正文
        listOf(
            SettingsAcademicPreviewFixtures.richPartial to "campus_state_partial",
            SettingsAcademicPreviewFixtures.richStale to "campus_state_stale",
            SettingsAcademicPreviewFixtures.richOfflineCached to "campus_state_offline"
        ).forEach { (state, tag) ->
            currentState = state
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
            composeRule.onNodeWithTag("settings_academic_semester_card").assertExists()
        }

        // 4. Empty / Error×2 / NeedsPermission / NeedsLogin / Offline(空缓存) / Unsupported：整区替换
        listOf(
            SettingsAcademicPreviewFixtures.richEmpty to "campus_state_empty",
            SettingsAcademicPreviewFixtures.richErrorRetryable to "campus_state_error",
            SettingsAcademicPreviewFixtures.richErrorTerminal to "campus_state_error",
            SettingsAcademicPreviewFixtures.richNeedsPermission to "campus_state_needs_permission",
            SettingsAcademicPreviewFixtures.richNeedsLogin to "campus_state_needs_login",
            SettingsAcademicPreviewFixtures.richOfflineEmpty to "campus_state_offline",
            SettingsAcademicPreviewFixtures.richUnsupported to "campus_state_unsupported"
        ).forEach { (state, tag) ->
            currentState = state
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
            composeRule.onNodeWithTag("settings_academic_semester_card").assertDoesNotExist()
        }
    }

    @Test
    fun deleteOverrideAndAllInteractiveControlsMeet48dpTouchTargetAndSemantics() {
        val deletedIds = mutableListOf<String>()
        val selectedTerms = mutableListOf<String>()
        val recordingActions = object : SettingsAcademicUiAction {
            override suspend fun selectCurrentTerm(termId: String) { selectedTerms += termId }
            override suspend fun deleteCalendarOverride(overrideId: String) { deletedIds += overrideId }
            override suspend fun saveCalendarOverride(override: CalendarOverride) = Unit
            override suspend fun updatePeriodTime(periodTime: PeriodTime) = Unit
            override suspend fun updateAllWidgetDefaults(compact: Boolean?, privacyMode: Boolean?) = Unit
            override suspend fun updateReminderGlobalConfig(transform: (ReminderGlobalConfig) -> ReminderGlobalConfig) = Unit
            override suspend fun reconcileNow(reason: String, forceRescheduleAlarms: Boolean, now: Instant) =
                ReconcileReport(reason, 4, 4, 0, 0, null)
            override suspend fun triggerTestReminder(): Boolean = true
        }

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                ) {
                    SettingsAcademicSectionContent(
                        state = SettingsAcademicPreviewFixtures.richContent,
                        actions = recordingActions,
                        onNavigateToImporter = {},
                        onFeedback = {},
                        onRefreshWidgets = {},
                        referenceDate = SettingsAcademicPreviewFixtures.fixedReferenceDate
                    )
                }
            }
        }

        // 标题语义层级
        val headings = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNodes()
        assertTrue("Expected >= 5 headings across academic cards, actual=${headings.size}", headings.size >= 5)

        // 原 32dp 调休删除按钮回归验证：>= 48dp × 48dp 且带中文描述
        val deleteBtn = composeRule.onNodeWithTag("settings_academic_delete_override_ov-holiday-1")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        val deleteDesc = deleteBtn.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("Delete override button must describe item title, actual=$deleteDesc", deleteDesc.contains("清明节停课"))
        deleteBtn.performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("ov-holiday-1"), deletedIds)

        // 学期切换胶囊 >= 48dp 并触发回调
        composeRule.onNodeWithTag("settings_academic_term_2025-2026-1")
            .performScrollTo()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("2025-2026-1"), selectedTerms)

        // 小组件、作息展开、提醒开关与底部操作按钮全部 >= 48dp
        listOf(
            "settings_academic_interchange_button",
            "settings_academic_add_override_button",
            "settings_academic_widget_refresh_button",
            "settings_academic_add_timeline_widget",
            "settings_academic_add_week_widget",
            "settings_academic_switch_widget_compact",
            "settings_academic_switch_widget_privacy",
            "settings_academic_period_toggle",
            "settings_academic_switch_reminder_enabled",
            "settings_academic_refresh_reminders_button",
            "settings_academic_test_reminder_button"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // 展开作息时间表后，单节编辑按钮也严格 >= 48dp（修复原 32dp 固定高度）
        composeRule.onNodeWithTag("settings_academic_period_toggle")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_academic_period_edit_1")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
    }

    @Test
    fun highFontScaleStacksWidgetGalleryAndActionPairsVertically() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            CampusPreviewHarness(fontScale = fontScale, reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                ) {
                    SettingsAcademicSectionContent(
                        state = SettingsAcademicPreviewFixtures.richContent,
                        actions = NoOpSettingsAcademicActions,
                        onNavigateToImporter = {},
                        onFeedback = {},
                        onRefreshWidgets = {},
                        referenceDate = SettingsAcademicPreviewFixtures.fixedReferenceDate
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_academic_widget_gallery_row").assertExists()
        composeRule.onNodeWithTag("settings_academic_widget_actions_row").assertExists()
        composeRule.onNodeWithTag("settings_academic_reminder_actions_row").assertExists()

        fontScale = 2f
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_academic_widget_gallery_stacked").assertExists()
        composeRule.onNodeWithTag("settings_academic_widget_actions_stacked").assertExists()
        composeRule.onNodeWithTag("settings_academic_reminder_actions_stacked").assertExists()
    }

    @Test
    fun addCalendarOverrideDialogValidatesAndSavesOverride() {
        val saved = mutableListOf<CalendarOverride>()
        val actions = object : SettingsAcademicUiAction by NoOpSettingsAcademicActions {
            override suspend fun saveCalendarOverride(override: CalendarOverride) { saved += override }
        }
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                ) {
                    SettingsAcademicSectionContent(
                        state = SettingsAcademicPreviewFixtures.richContent,
                        actions = actions,
                        onNavigateToImporter = {},
                        onFeedback = {},
                        onRefreshWidgets = {},
                        referenceDate = SettingsAcademicPreviewFixtures.fixedReferenceDate
                    )
                }
            }
        }

        composeRule.onNodeWithTag("settings_academic_add_override_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_academic_add_override_dialog").assertIsDisplayed()

        // 事由为空点击保存显示中文错误而非静默吞掉
        composeRule.onNodeWithTag("settings_academic_override_save_button")
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("请输入合法日期（YYYY-MM-DD）并填写事由名称").assertIsDisplayed()

        // 填写事由后正常保存
        composeRule.onNodeWithText("事由名称 (如 校运会停课 / 国庆调休)").performTextInput("校运会全天停课")
        composeRule.onNodeWithTag("settings_academic_override_save_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, saved.size)
        assertEquals("校运会全天停课", saved.single().title)
    }
}
