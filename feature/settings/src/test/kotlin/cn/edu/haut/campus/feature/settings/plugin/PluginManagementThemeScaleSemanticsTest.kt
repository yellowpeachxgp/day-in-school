package cn.edu.haut.campus.feature.settings.plugin

import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.plugin.preview.PluginManagementPreviewFixtures
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiAction
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiState
import cn.edu.haut.campus.feature.settings.plugin.ui.PluginManagementScreen
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * N-12 / AC-33 插件管理页主题、200% 字号、完整 11 态矩阵、确认弹窗与无障碍语义测试。
 *
 * 所有黄金截图只在 devbox Linux 录制与校验。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class PluginManagementThemeScaleSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. 深色与 200% 字号截图（补齐 PluginManagementRoborazziTest 浅色 4 态） ---

    @Test
    @Config(sdk = [36], qualifiers = TALL_QUALIFIERS)
    fun pluginManagementContentDark() = captureState(
        state = PluginManagementPreviewFixtures.content,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun pluginManagementContentFont200() = captureState(
        state = PluginManagementPreviewFixtures.content,
        fontScale = 2f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_QUALIFIERS)
    fun pluginManagementPermissionDiffDark() = captureState(
        state = PluginManagementPreviewFixtures.content.copy(
            plugins = listOf(PluginManagementPreviewFixtures.restoredUpgradePlugin)
        ),
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun pluginManagementPermissionDiffFont200() = captureState(
        state = PluginManagementPreviewFixtures.content.copy(
            plugins = listOf(PluginManagementPreviewFixtures.restoredUpgradePlugin)
        ),
        fontScale = 2f
    )

    @Test
    fun pluginManagementEmptyDark() = captureState(
        state = PluginManagementPreviewFixtures.empty,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun pluginManagementEmptyFont200() = captureState(
        state = PluginManagementPreviewFixtures.empty,
        fontScale = 2f
    )

    @Test
    fun pluginManagementNeedsPermissionDark() = captureState(
        state = PluginManagementPreviewFixtures.needsPermission,
        darkTheme = true
    )

    // --- 2. 完整 11 态矩阵其余 7 态 + 异常验签与 Liquid Glass 主题 ---

    @Test
    fun pluginManagementLoadingLight() = captureState(
        state = PluginManagementPreviewFixtures.loading
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_QUALIFIERS)
    fun pluginManagementPartialLight() = captureState(
        state = PluginManagementPreviewFixtures.partial
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_QUALIFIERS)
    fun pluginManagementStaleLight() = captureState(
        state = PluginManagementPreviewFixtures.stale
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_QUALIFIERS)
    fun pluginManagementErrorRetryableLight() = captureState(
        state = PluginManagementPreviewFixtures.errorRetryable
    )

    @Test
    fun pluginManagementErrorTerminalLight() = captureState(
        state = PluginManagementPreviewFixtures.errorTerminal
    )

    @Test
    fun pluginManagementNeedsLoginLight() = captureState(
        state = PluginManagementPreviewFixtures.needsLogin
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_QUALIFIERS)
    fun pluginManagementOfflineLight() = captureState(
        state = PluginManagementPreviewFixtures.offline
    )

    @Test
    fun pluginManagementUnsupportedLight() = captureState(
        state = PluginManagementPreviewFixtures.unsupported
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_QUALIFIERS)
    fun pluginManagementUnverifiedErrorsDark() = captureState(
        state = PluginManagementPreviewFixtures.unverifiedAndErrorsState,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_QUALIFIERS)
    fun pluginManagementLiquidGlassDark() = captureState(
        state = PluginManagementPreviewFixtures.content,
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key
    )

    // --- 3. 回滚与卸载二次确认弹窗黄金截图 ---

    @Test
    fun pluginManagementRollbackConfirmDialogLight() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                PluginManagementScreen(
                    state = PluginManagementPreviewFixtures.content,
                    onAction = {},
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                )
            }
        }
        composeRule.onAllNodesWithTag("rollback-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage()
    }

    @Test
    fun pluginManagementUninstallConfirmDialogDark() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
                PluginManagementScreen(
                    state = PluginManagementPreviewFixtures.content,
                    onAction = {},
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                )
            }
        }
        composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("uninstall-confirm-dialog").assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage()
    }

    // --- 4. 无障碍触控热区、标题语义与 D1 来源诚实性验证 ---

    @Test
    fun allLifecycleRevokeAndDialogButtonsMeetMinimum48dpTouchTarget() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                PluginManagementScreen(
                    state = PluginManagementPreviewFixtures.content,
                    onAction = {},
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                )
            }
        }

        composeRule.onNodeWithText("导入签名插件包").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("revoke-network.request").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onAllNodesWithTag("toggle-plugin")[0].performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onAllNodesWithTag("rollback-plugin")[0].performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("confirm-upgrade").performScrollTo().assertHeightIsAtLeast(48.dp)

        // 验证二次确认弹窗内按钮同样满足 >= 48dp
        composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("cancel-uninstall-dialog").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("confirm-uninstall-dialog").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun headingsProvenanceHonestyAndStaticLoadingSemanticsArePresent() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                PluginManagementScreen(
                    state = PluginManagementPreviewFixtures.unverifiedAndErrorsState,
                    onAction = {},
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                )
            }
        }

        val headings = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNodes()
        assertTrue("插件管理页应声明可导航的 heading 语义", headings.size >= 2)

        // D1 诚实性：已验签第三方插件绝不宣称为校方系统官方记录
        val officialClaims = composeRule.onAllNodes(
            SemanticsMatcher("no official claim") { node ->
                node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }
                    .orEmpty()
                    .any { it.contains("校方系统原始记录") }
            }
        ).fetchSemanticsNodes()
        assertTrue("第三方插件徽章不得宣称来自校方系统原始记录", officialClaims.isEmpty())
    }

    @Test
    fun loadingStateUsesDeterminateStaticIndicatorWithoutInfiniteHang() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = false) {
                PluginManagementScreen(
                    state = PluginManagementPreviewFixtures.loading,
                    onAction = {},
                    modifier = Modifier.padding(SpacingTokens.Xl)
                )
            }
        }

        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = SHORT_FONT_200_QUALIFIERS)
    fun uninstallConfirmDialogScrollsWarningBodyAt200FontScaleInShortLiquidGlassViewport() {
        RuntimeEnvironment.setFontScale(2f)
        try {
            composeRule.setContent {
                CampusPreviewHarness(
                    darkTheme = true,
                    fontScale = 2f,
                    reduceMotion = true,
                    uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key
                ) {
                    PluginManagementScreen(
                        state = PluginManagementPreviewFixtures.content,
                        onAction = {},
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(SpacingTokens.Xl)
                    )
                }
            }

            composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().performClick()
            composeRule.onNodeWithTag("uninstall-confirm-dialog").assertIsDisplayed()

            val scrollNode = composeRule.onNodeWithTag("uninstall-dialog-message-scroll")
            val initialRange = scrollNode.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            assertTrue(
                "200% 字号矮视口下卸载警示正文应允许纵向滚动，避免裁切末尾不可撤销警示",
                initialRange.maxValue() > 0f
            )
            scrollNode.performSemanticsAction(SemanticsActions.ScrollBy) { action ->
                action(0f, initialRange.maxValue())
            }
            composeRule.waitForIdle()

            val scrolledRange = scrollNode.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            assertTrue("卸载警示正文应能滚至末尾", scrolledRange.value() >= initialRange.maxValue() * 0.99f)
            composeRule.onNodeWithText("此操作不可撤销", substring = true).assertIsDisplayed()

            val scrollBounds = scrollNode.fetchSemanticsNode().boundsInRoot
            val confirmNode = composeRule.onNodeWithTag("confirm-uninstall-dialog")
            val cancelNode = composeRule.onNodeWithTag("cancel-uninstall-dialog")
            confirmNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            cancelNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            assertTrue(
                "确认按钮应保留在正文滚动区外且不被遮挡",
                confirmNode.fetchSemanticsNode().boundsInRoot.top >= scrollBounds.bottom - 1f
            )
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = SHORT_FONT_200_QUALIFIERS)
    fun rollbackConfirmDialogScrollsWarningBodyAt200FontScaleInShortViewport() {
        RuntimeEnvironment.setFontScale(2f)
        try {
            composeRule.setContent {
                CampusPreviewHarness(
                    darkTheme = false,
                    fontScale = 2f,
                    reduceMotion = true,
                    uiDesignStyleKey = UiDesignStyle.FLUTTER_M3.key
                ) {
                    PluginManagementScreen(
                        state = PluginManagementPreviewFixtures.content,
                        onAction = {},
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(SpacingTokens.Xl)
                    )
                }
            }

            composeRule.onAllNodesWithTag("rollback-plugin")[0].performScrollTo().performClick()
            composeRule.onNodeWithTag("rollback-confirm-dialog").assertIsDisplayed()

            val scrollNode = composeRule.onNodeWithTag("rollback-dialog-message-scroll")
            val initialRange = scrollNode.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            assertTrue(
                "200% 字号矮视口下回滚警示正文应允许纵向滚动，避免裁切权限收缩提示",
                initialRange.maxValue() > 0f
            )
            scrollNode.performSemanticsAction(SemanticsActions.ScrollBy) { action ->
                action(0f, initialRange.maxValue())
            }
            composeRule.waitForIdle()

            val scrolledRange = scrollNode.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            assertTrue("回滚警示正文应能滚至末尾", scrolledRange.value() >= initialRange.maxValue() * 0.99f)
            composeRule.onNodeWithText("超出权限将立即失效", substring = true).assertIsDisplayed()

            val scrollBounds = scrollNode.fetchSemanticsNode().boundsInRoot
            val confirmNode = composeRule.onNodeWithTag("confirm-rollback-dialog")
            val cancelNode = composeRule.onNodeWithTag("cancel-rollback-dialog")
            confirmNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            cancelNode.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            assertTrue(
                "回滚确认按钮应保留在正文滚动区外且不被遮挡",
                confirmNode.fetchSemanticsNode().boundsInRoot.top >= scrollBounds.bottom - 1f
            )
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    @Test
    fun confirmDialogAutoDismissesAndClearsWhenListHiddenOrTargetInvalidated() {
        var uiState by mutableStateOf(PluginManagementPreviewFixtures.content)
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                PluginManagementScreen(
                    state = uiState,
                    onAction = {},
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                )
            }
        }

        // 1. 切入 !showPluginList（如 NEEDS_LOGIN）后立即收起并归零，恢复 CONTENT 也不复活重弹
        composeRule.onAllNodesWithTag("rollback-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertIsDisplayed()
        composeRule.runOnIdle {
            uiState = uiState.copy(matrix = SettingsUiMatrix.NeedsLogin)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertDoesNotExist()
        composeRule.runOnIdle {
            uiState = PluginManagementPreviewFixtures.content
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertDoesNotExist()

        // 2. 目标插件从 state.plugins 消失后立即收起并归零，后续同名插件重现也不重弹
        composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("uninstall-confirm-dialog").assertIsDisplayed()
        composeRule.runOnIdle {
            uiState = uiState.copy(plugins = emptyList())
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uninstall-confirm-dialog").assertDoesNotExist()
        composeRule.runOnIdle {
            uiState = PluginManagementPreviewFixtures.content
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uninstall-confirm-dialog").assertDoesNotExist()

        // 3. 目标回滚能力（previousVersion）失效后立即收起并归零，后续恢复也不重弹
        composeRule.onAllNodesWithTag("rollback-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertIsDisplayed()
        composeRule.runOnIdle {
            uiState = uiState.copy(
                plugins = uiState.plugins.map { plugin ->
                    if (plugin.pluginId == "org.example.repair-club") {
                        plugin.copy(previousVersion = null)
                    } else {
                        plugin
                    }
                }
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertDoesNotExist()
        composeRule.runOnIdle {
            uiState = PluginManagementPreviewFixtures.content
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertDoesNotExist()
    }

    @Test
    fun confirmDialogRapidClicksDispatchOnlyOnceAndDismissRequestClosesCleanly() {
        val actions = mutableListOf<PluginManagementUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                PluginManagementScreen(
                    state = PluginManagementPreviewFixtures.content,
                    onAction = { actions += it },
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                )
            }
        }

        // 1. 回滚弹窗同帧连续触发确认回调 3 次，仅派发 1 次 Rollback
        composeRule.onAllNodesWithTag("rollback-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertIsDisplayed()
        val rollbackConfirmClick = checkNotNull(
            composeRule.onNodeWithTag("confirm-rollback-dialog")
                .fetchSemanticsNode()
                .config[SemanticsActions.OnClick]
                .action
        )
        composeRule.runOnUiThread {
            rollbackConfirmClick()
            rollbackConfirmClick()
            rollbackConfirmClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rollback-confirm-dialog").assertDoesNotExist()
        assertEquals(
            listOf(PluginManagementUiAction.Rollback("org.example.repair-club")),
            actions
        )

        // 2. 卸载弹窗快速双击确认按钮，仅派发 1 次 Uninstall
        composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("uninstall-confirm-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm-uninstall-dialog").performTouchInput {
            click()
            advanceEventTime(16L)
            click()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uninstall-confirm-dialog").assertDoesNotExist()
        assertEquals(
            listOf(
                PluginManagementUiAction.Rollback("org.example.repair-club"),
                PluginManagementUiAction.Uninstall("org.example.repair-club")
            ),
            actions
        )

        // 3. 系统返回触发 onDismissRequest 关闭弹窗且不派发额外 Action
        composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("uninstall-confirm-dialog").assertIsDisplayed()
        composeRule.runOnUiThread {
            val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "expected active confirmation dialog" }
            if (dialog is ComponentDialog) {
                dialog.onBackPressedDispatcher.onBackPressed()
            } else {
                dialog.cancel()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uninstall-confirm-dialog").assertDoesNotExist()
        assertEquals(2, actions.size)
    }

    private fun captureState(
        state: PluginManagementUiState,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key
    ) {
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true,
                uiDesignStyleKey = uiDesignStyleKey
            ) {
                PluginManagementScreen(
                    state = state,
                    onAction = {},
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                )
            }
        }
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val TALL_QUALIFIERS = "w393dp-h1200dp-440dpi"
        const val FONT_200_QUALIFIERS = "w393dp-h1800dp-440dpi"
        const val SHORT_FONT_200_QUALIFIERS = "w393dp-h360dp-440dpi"
    }
}
