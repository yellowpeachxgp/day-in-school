package cn.edu.haut.campus.feature.importer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.components.CampusUiStateKind
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.importer.preview.ImporterPreviewFixtures
import cn.edu.haut.campus.feature.importer.preview.ImporterPreviewHarness
import cn.edu.haut.campus.feature.importer.ui.ImporterScreenContent
import cn.edu.haut.campus.feature.importer.ui.ImporterTab
import cn.edu.haut.campus.feature.importer.ui.ImporterUiActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-04b 导入器无障碍与设计系统语义测试：
 * 1. 验证全部 10 态矩阵（含可重试/不可重试双错态）均完整渲染并保留 TopBar；
 * 2. 验证 3 处 Checkbox+Text 全部合并为单一 `Role.Checkbox` 焦点且满足 >= 48dp；
 * 3. 验证 3 个 Tab 与差异确认步骤按钮全部 >= 48dp；
 * 4. 验证 `ProvenanceBadge` 诚实区分教务同步与用户导入；
 * 5. 验证 `statusBanner` 与 `isSyncing` 具备 `LiveRegionMode.Polite` 及 ReducedMotion 静态加载；
 * 6. 验证 200% 字号与 `XPeachTheme.pageContainerBackground` 壁纸/柔光底幕透传。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ImporterAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun previewFixturesCoverCompleteTenStateMatrixAndRenderCleanly() {
        val states = ImporterPreviewFixtures.stageNViewStates
        assertEquals(11, states.size)
        val coveredKinds = states.values.map { it.kind }.toSet()
        assertEquals(CampusUiStateKind.entries.toSet(), coveredKinds)

        var currentKey by mutableStateOf("loading")
        composeRule.setContent {
            ImporterPreviewHarness(
                snapshot = ImporterPreviewFixtures.accountLoginContent,
                viewState = states.getValue(currentKey),
                reduceMotion = true
            )
        }

        for ((key, state) in states) {
            currentKey = key
            composeRule.waitForIdle()

            // TopBar 标题在所有状态均保持可见
            composeRule.onNodeWithText("同步与导入").assertIsDisplayed()
            composeRule.onNodeWithContentDescription("返回").assertIsDisplayed()

            if (state is CampusViewState.Content) {
                composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
            } else {
                val stateTag = "campus_state_${state.kind.name.lowercase()}"
                composeRule.onNodeWithTag(stateTag).assertIsDisplayed()
                val summaryNode = composeRule.onNodeWithTag("campus_state_summary_${state.kind.name.lowercase()}")
                val desc = summaryNode.fetchSemanticsNode()
                    .config[SemanticsProperties.ContentDescription]
                    .joinToString(" ")
                assertTrue("$key must provide non-blank Chinese semantics description", desc.isNotBlank())
            }
        }
    }

    @Test
    fun allThreeCheckboxesUseSingleMergedRoleCheckboxWith48dpTargets() {
        var autoSyncChecked by mutableStateOf(true)
        var applyCalendarChecked by mutableStateOf(true)
        var overwriteUserEdits by mutableStateOf(false)
        var activeTab by mutableStateOf(ImporterTab.ACCOUNT_LOGIN)

        composeRule.setContent {
            val base = if (activeTab == ImporterTab.ACCOUNT_LOGIN) {
                ImporterPreviewFixtures.accountLoginContent
            } else {
                ImporterPreviewFixtures.fileImportWithDiffPreview
            }
            CampusPreviewHarness(reduceMotion = true) {
                ImporterScreenContent(
                    snapshot = base.copy(
                        selectedTab = activeTab,
                        rememberForAutoSync = autoSyncChecked,
                        applyInterchangeCalendar = applyCalendarChecked,
                        overwriteUserEdits = overwriteUserEdits
                    ),
                    actions = ImporterUiActions(
                        onRememberForAutoSyncChange = { autoSyncChecked = it },
                        onApplyInterchangeCalendarChange = { applyCalendarChecked = it },
                        onKeepLocalEditsChange = { keepLocal -> overwriteUserEdits = !keepLocal }
                    )
                )
            }
        }

        // 1. 账号登录 Tab：「启动时自动同步」唯一 Role.Checkbox 焦点 + 48dp
        val autoSyncNode = composeRule.onNodeWithTag("importer_checkbox_auto_sync")
        autoSyncNode.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "已选中"))

        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox),
            useUnmergedTree = true
        ).assertCountEquals(1)

        autoSyncNode.performClick()
        composeRule.waitForIdle()
        assertEquals(false, autoSyncChecked)
        autoSyncNode
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "未选中"))

        // 2 & 3. 文件导入差异预览：「同步日历元数据」与「保留手动修改」各自单一 Role.Checkbox + 48dp
        activeTab = ImporterTab.FILE_IMPORT
        composeRule.waitForIdle()

        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox),
            useUnmergedTree = true
        ).assertCountEquals(2)

        val applyCalendarNode = composeRule.onNodeWithTag("importer_checkbox_apply_calendar")
        applyCalendarNode.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        applyCalendarNode.performClick()
        composeRule.waitForIdle()
        assertEquals(false, applyCalendarChecked)

        val keepLocalNode = composeRule.onNodeWithTag("importer_checkbox_keep_local")
        keepLocalNode.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        keepLocalNode.performClick()
        composeRule.waitForIdle()
        assertEquals(true, overwriteUserEdits)
        keepLocalNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
    }

    @Test
    fun allStepActionButtonsAndFilterPillsMeet48dpMinimumTouchTarget() {
        var currentTab by mutableStateOf(ImporterTab.ACCOUNT_LOGIN)

        composeRule.setContent {
            val snapshot = when (currentTab) {
                ImporterTab.ACCOUNT_LOGIN -> ImporterPreviewFixtures.accountLoginContent
                ImporterTab.WEB_LOGIN -> ImporterPreviewFixtures.webLoginContent
                ImporterTab.FILE_IMPORT -> ImporterPreviewFixtures.fileImportWithDiffPreview
            }
            ImporterPreviewHarness(snapshot = snapshot, reduceMotion = true)
        }

        // Tab 0 按钮与学年/学期选择热区
        listOf(
            "importer_btn_go_practice_courses",
            "importer_btn_sync_now",
            "importer_year_2025",
            "importer_semester_1",
            "importer_semester_2",
            "importer_btn_start_sync"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // Tab 1 网页登录步骤按钮
        currentTab = ImporterTab.WEB_LOGIN
        composeRule.waitForIdle()
        listOf(
            "importer_btn_web_refresh",
            "importer_btn_web_sync",
            "importer_btn_web_clear"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // Tab 2 文件导入 + 文本解析 + 差异预览确认步骤按钮
        currentTab = ImporterTab.FILE_IMPORT
        composeRule.waitForIdle()
        listOf(
            "importer_btn_pick_file",
            "importer_btn_export_md",
            "importer_btn_export_json",
            "importer_btn_parse_text",
            "importer_btn_commit_import",
            "importer_btn_cancel_preview"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
        }
    }

    @Test
    fun provenanceBadgesHonestlyDistinguishOfficialSyncAndUserImport() {
        var currentTab by mutableStateOf(ImporterTab.ACCOUNT_LOGIN)

        composeRule.setContent {
            val snapshot = when (currentTab) {
                ImporterTab.ACCOUNT_LOGIN -> ImporterPreviewFixtures.accountLoginContent
                ImporterTab.WEB_LOGIN -> ImporterPreviewFixtures.webLoginContent
                ImporterTab.FILE_IMPORT -> ImporterPreviewFixtures.fileImportWithDiffPreview
            }
            ImporterPreviewHarness(snapshot = snapshot, reduceMotion = true)
        }

        val accountBadgeDesc = composeRule.onNodeWithTag("importer_account_provenance_badge")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("Account login badge must declare official source semantics", accountBadgeDesc.contains("官方数据"))

        currentTab = ImporterTab.WEB_LOGIN
        composeRule.waitForIdle()
        val webBadgeDesc = composeRule.onNodeWithTag("importer_web_provenance_badge")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("Web login badge must declare official source semantics", webBadgeDesc.contains("官方数据"))

        currentTab = ImporterTab.FILE_IMPORT
        composeRule.waitForIdle()
        val fileBadgeDesc = composeRule.onNodeWithTag("importer_file_provenance_badge")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("File import badge must declare user-reported semantics", fileBadgeDesc.contains("用户上报"))

        val diffBadgeNode = composeRule.onNodeWithTag("importer_diff_provenance_badge").performScrollTo()
        val diffBadgeDesc = diffBadgeNode
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("CSV/JSON diff preview must not masquerade as official", diffBadgeDesc.contains("用户上报"))
    }

    @Test
    fun statusBannerAndSyncingIndicatorExposeLiveRegionAndRespectReducedMotion() {
        composeRule.setContent {
            ImporterPreviewHarness(
                snapshot = ImporterPreviewFixtures.accountLoginSyncing,
                reduceMotion = true
            )
        }

        // ReducedMotion 下无无限循环旋转，waitForIdle 可稳定收敛
        composeRule.waitForIdle()

        val bannerNode = composeRule.onNodeWithTag("importer_status_banner")
        bannerNode.assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        val bannerDesc = bannerNode.fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(bannerDesc.contains("正在同步"))

        val syncingNode = composeRule.onNodeWithTag("importer_syncing_indicator")
        syncingNode.performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        val syncingDesc = syncingNode.fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(syncingDesc.contains("正在同步教务数据"))

        composeRule.onNodeWithTag("importer_syncing_static_progress").assertExists()
    }

    @Test
    fun fontScale200RendersFlowTabsStackedActionsAndFullDiffPreviewWithoutClipping() {
        composeRule.setContent {
            ImporterPreviewHarness(
                snapshot = ImporterPreviewFixtures.fileImportWithDiffPreview,
                fontScale = 2f,
                reduceMotion = true
            )
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("importer_tab_account_login")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("importer_tab_web_login")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("importer_tab_file_import")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        composeRule.onNodeWithTag("importer_btn_pick_file")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("importer_btn_commit_import")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("importer_btn_cancel_preview")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
    }

    @Test
    fun pageContainerBackgroundIsTransparentUnderSoftFreshAndLiquidGlassBackdrops() {
        var styleKey by mutableStateOf(UiDesignStyle.FLUTTER_M3.key)
        var paletteKey by mutableStateOf(PresetThemePalette.HAUT_BLUE.key)
        var observedBg = Color.Unspecified
        var schemeBg = Color.Unspecified

        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                uiDesignStyleKey = styleKey,
                themePaletteKey = paletteKey,
                userReducedMotion = true
            ) {
                observedBg = XPeachTheme.pageContainerBackground
                schemeBg = MaterialTheme.colorScheme.background
                ImporterScreenContent(snapshot = ImporterPreviewFixtures.accountLoginContent)
            }
        }

        composeRule.waitForIdle()
        assertEquals(schemeBg, observedBg)
        composeRule.onNodeWithTag("importer_screen_root").assertIsDisplayed()

        styleKey = UiDesignStyle.FRESH_BREEZE.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedBg)

        styleKey = UiDesignStyle.LIQUID_GLASS.key
        paletteKey = PresetThemePalette.LIQUID_GLASS.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedBg)
    }
}
