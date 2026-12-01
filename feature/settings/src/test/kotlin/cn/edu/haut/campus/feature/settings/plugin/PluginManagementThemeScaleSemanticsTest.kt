package cn.edu.haut.campus.feature.settings.plugin

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.plugin.preview.PluginManagementPreviewFixtures
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiState
import cn.edu.haut.campus.feature.settings.plugin.ui.PluginManagementScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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

        val importBounds = composeRule.onNodeWithText("导入签名插件包").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("导入按钮高度应 >= 48dp，实际 ${importBounds.height}", importBounds.height >= 48.dp)

        val revokeBounds = composeRule.onNodeWithTag("revoke-network.request").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("撤权按钮高度应 >= 48dp，实际 ${revokeBounds.height}", revokeBounds.height >= 48.dp)

        val toggleBounds = composeRule.onAllNodesWithTag("toggle-plugin")[0].performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("启停按钮高度应 >= 48dp，实际 ${toggleBounds.height}", toggleBounds.height >= 48.dp)

        val rollbackBounds = composeRule.onAllNodesWithTag("rollback-plugin")[0].performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("回滚按钮高度应 >= 48dp，实际 ${rollbackBounds.height}", rollbackBounds.height >= 48.dp)

        val uninstallBounds = composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("卸载按钮高度应 >= 48dp，实际 ${uninstallBounds.height}", uninstallBounds.height >= 48.dp)

        val upgradeBounds = composeRule.onNodeWithTag("confirm-upgrade").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("确认升级按钮高度应 >= 48dp，实际 ${upgradeBounds.height}", upgradeBounds.height >= 48.dp)

        // 验证二次确认弹窗内按钮同样满足 >= 48dp
        composeRule.onAllNodesWithTag("uninstall-plugin")[0].performScrollTo().performClick()
        val cancelBounds = composeRule.onNodeWithTag("cancel-uninstall-dialog").getUnclippedBoundsInRoot()
        val confirmBounds = composeRule.onNodeWithTag("confirm-uninstall-dialog").getUnclippedBoundsInRoot()
        assertTrue("弹窗取消按钮高度应 >= 48dp，实际 ${cancelBounds.height}", cancelBounds.height >= 48.dp)
        assertTrue("弹窗确认按钮高度应 >= 48dp，实际 ${confirmBounds.height}", confirmBounds.height >= 48.dp)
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
    }
}
