package cn.edu.haut.campus.core.uiruntime

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.uiruntime.preview.ExtensionSlotFixtureState
import cn.edu.haut.campus.core.uiruntime.preview.ExtensionUiPreviewFixtures
import cn.edu.haut.campus.core.uiruntime.preview.ExtensionUiPreviewHarness
import cn.edu.haut.campus.core.uiruntime.preview.ExtensionUiStageNPreviewHarness
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-12 / AC-31 & AC-32 声明式渲染器与 6 槽位无障碍、权限边界、深色/200% 扩展测试。
 *
 * 严格遵守 49 张图红线：本测试的阶段 N 新增截图全部写入独立目录 `src/test/roborazzi/stage-n/`，
 * 绝不向受 `ExtensionUiGoldenCoverageTest` 锁定的 `src/test/roborazzi/debug/` 新增或删减文件。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class UiRuntimeAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. 阶段 N 扩展截图（写入独立目录 src/test/roborazzi/stage-n/） ---

    @Test
    fun stageNHomeCardsDark() = captureStageN("slot_homeCards_dark.png") {
        ExtensionUiPreviewHarness(darkTheme = true) {
            ExtensionSlotHost(
                slotId = "home.cards",
                contributions = ExtensionUiPreviewFixtures.slotFixture("home.cards", ExtensionSlotFixtureState.WITH_PLUGIN),
                showEmptyState = true,
                allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES
            )
        }
    }

    @Test
    fun stageNHomeCardsFont200() = captureStageN("slot_homeCards_font200.png") {
        ExtensionUiPreviewHarness(fontScale = 2f) {
            ExtensionSlotHost(
                slotId = "home.cards",
                contributions = ExtensionUiPreviewFixtures.slotFixture("home.cards", ExtensionSlotFixtureState.WITH_PLUGIN),
                showEmptyState = true,
                allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES
            )
        }
    }

    @Test
    fun stageNCampusServicesDark() = captureStageN("slot_campusServices_dark.png") {
        ExtensionUiPreviewHarness(darkTheme = true) {
            ExtensionSlotHost(
                slotId = "campus.services",
                contributions = ExtensionUiPreviewFixtures.slotFixture("campus.services", ExtensionSlotFixtureState.WITH_PLUGIN),
                showEmptyState = true,
                allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES
            )
        }
    }

    @Test
    fun stageNCampusServicesFont200() = captureStageN("slot_campusServices_font200.png") {
        ExtensionUiPreviewHarness(fontScale = 2f) {
            ExtensionSlotHost(
                slotId = "campus.services",
                contributions = ExtensionUiPreviewFixtures.slotFixture("campus.services", ExtensionSlotFixtureState.WITH_PLUGIN),
                showEmptyState = true,
                allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES
            )
        }
    }

    @Test
    fun stageNHomeCardsPermissionDeniedLight() = captureStageN("slot_homeCards_permissionDenied_light.png") {
        ExtensionUiPreviewHarness {
            ExtensionSlotHost(
                slotId = "home.cards",
                contributions = listOf(ExtensionUiPreviewFixtures.permissionDeniedContribution),
                showEmptyState = true
            )
        }
    }

    @Test
    fun stageNHomeCardsPermissionDeniedDark() = captureStageN("slot_homeCards_permissionDenied_dark.png") {
        ExtensionUiPreviewHarness(darkTheme = true) {
            ExtensionSlotHost(
                slotId = "home.cards",
                contributions = listOf(ExtensionUiPreviewFixtures.permissionDeniedContribution),
                showEmptyState = true
            )
        }
    }

    @Test
    fun stageNHomeCardsOverflowLight() = captureStageN("slot_homeCards_overflow_light.png") {
        ExtensionUiPreviewHarness {
            ExtensionSlotHost(
                slotId = "home.cards",
                contributions = ExtensionUiPreviewFixtures.overflowHomeContributions,
                showEmptyState = true
            )
        }
    }

    @Test
    fun stageNLibraryActionsDisabledFont200() = captureStageN("slot_libraryActions_disabled_font200.png") {
        ExtensionUiPreviewHarness(fontScale = 2f) {
            ExtensionSlotHost(
                slotId = "library.actions",
                contributions = ExtensionUiPreviewFixtures.slotFixture("library.actions", ExtensionSlotFixtureState.DISABLED),
                showEmptyState = true
            )
        }
    }

    @Test
    fun stageNSettingsEntriesErrorDark() = captureStageN("slot_settingsEntries_error_dark.png") {
        ExtensionUiPreviewHarness(darkTheme = true) {
            ExtensionSlotHost(
                slotId = "settings.entries",
                contributions = ExtensionUiPreviewFixtures.slotFixture("settings.entries", ExtensionSlotFixtureState.ERROR),
                showEmptyState = true
            )
        }
    }

    @Test
    fun stageNUnknownNodeDark() = captureStageN("node_unknown_dark.png") {
        ExtensionUiPreviewHarness(darkTheme = true) {
            FeatureUiCardContent(
                card = ExtensionUiPreviewFixtures.unknownNodeCard,
                commands = emptyList(),
                grantedPermissions = emptySet(),
                allowedOrigins = emptySet(),
                allowedHostRoutes = emptySet(),
                pluginId = "org.example.fixture",
                maxNodes = 10,
                onCommand = {}
            )
        }
    }

    @Test
    fun stageNUnknownNodeFont200() = captureStageN("node_unknown_font200.png") {
        ExtensionUiPreviewHarness(fontScale = 2f) {
            FeatureUiCardContent(
                card = ExtensionUiPreviewFixtures.unknownNodeCard,
                commands = emptyList(),
                grantedPermissions = emptySet(),
                allowedOrigins = emptySet(),
                allowedHostRoutes = emptySet(),
                pluginId = "org.example.fixture",
                maxNodes = 10,
                onCommand = {}
            )
        }
    }

    @Test
    fun stageNActionButtonBlockedLight() = captureStageN("node_actionButton_blocked_light.png") {
        ExtensionUiPreviewHarness {
            FeatureUiCardContent(
                card = ExtensionUiPreviewFixtures.nodeCards.getValue("ActionButton"),
                commands = ExtensionUiPreviewFixtures.commands,
                grantedPermissions = setOf("ui.slot.render"),
                allowedOrigins = ExtensionUiPreviewFixtures.allowedOrigins,
                allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES,
                pluginId = "org.example.fixture",
                maxNodes = 10,
                onCommand = {}
            )
        }
    }

    @Test
    fun stageNProvenanceBadgesLight() = captureStageN("node_provenanceBadges_light.png") {
        ExtensionUiPreviewHarness {
            FeatureUiCardContent(
                card = ExtensionUiPreviewFixtures.provenanceBadgeCard,
                commands = emptyList(),
                grantedPermissions = ExtensionUiPreviewFixtures.grantedPermissions,
                allowedOrigins = emptySet(),
                allowedHostRoutes = emptySet(),
                pluginId = "org.example.fixture",
                maxNodes = 10,
                onCommand = {}
            )
        }
    }

    @Test
    fun stageNHomeCardsLiquidGlassDark() = captureStageN("slot_homeCards_liquidGlass_dark.png") {
        ExtensionUiStageNPreviewHarness(
            darkTheme = true,
            uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key
        ) {
            ExtensionSlotHost(
                slotId = "home.cards",
                contributions = ExtensionUiPreviewFixtures.slotFixture("home.cards", ExtensionSlotFixtureState.WITH_PLUGIN),
                showEmptyState = true,
                allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES
            )
        }
    }

    @Test
    fun stageNSlotMatrixStaleDark() = captureStageN("slot_matrix_stale_dark.png") {
        ExtensionUiPreviewHarness(darkTheme = true) {
            CampusStateContainer(
                state = ExtensionUiPreviewFixtures.stageNSlotViewStates.getValue("stale"),
                compact = true
            ) {
                ExtensionSlotHost(
                    slotId = "home.cards",
                    contributions = ExtensionUiPreviewFixtures.slotFixture("home.cards", ExtensionSlotFixtureState.WITH_PLUGIN),
                    showEmptyState = true
                )
            }
        }
    }

    // --- 2. 语义、无障碍触控热区、D1 来源降级与安全门禁测试 ---

    @Test
    fun actionButtonMeets48dpTouchTargetAndEnforcesCommandGate() {
        val invoked = mutableListOf<ResolvedDeclarativeCommand>()
        composeRule.setContent {
            ExtensionUiPreviewHarness {
                FeatureUiCardContent(
                    card = ExtensionUiPreviewFixtures.nodeCards.getValue("ActionButton"),
                    commands = ExtensionUiPreviewFixtures.commands,
                    grantedPermissions = ExtensionUiPreviewFixtures.grantedPermissions,
                    allowedOrigins = ExtensionUiPreviewFixtures.allowedOrigins,
                    allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES,
                    pluginId = "org.example.fixture",
                    maxNodes = 10,
                    onCommand = { invoked += it }
                )
            }
        }

        val button = composeRule.onNodeWithText("打开报名页")
        button.assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        button.performClick()
        assertEquals(1, invoked.size)
        assertEquals("openSignup", invoked.single().declaration.name)
    }

    @Test
    fun blockedActionButtonStaysDisabledAndNeverDispatchesCommand() {
        val invoked = mutableListOf<ResolvedDeclarativeCommand>()
        composeRule.setContent {
            ExtensionUiPreviewHarness {
                FeatureUiCardContent(
                    card = ExtensionUiPreviewFixtures.nodeCards.getValue("ActionButton"),
                    commands = ExtensionUiPreviewFixtures.commands,
                    grantedPermissions = setOf("ui.slot.render"),
                    allowedOrigins = ExtensionUiPreviewFixtures.allowedOrigins,
                    allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES,
                    pluginId = "org.example.fixture",
                    maxNodes = 10,
                    onCommand = { invoked += it }
                )
            }
        }

        composeRule.onNodeWithText("打开报名页").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithText("network.request", substring = true).assertIsDisplayed()
        assertTrue("未授权命令按钮不得触发回调", invoked.isEmpty())
    }

    @Test
    fun unknownNodeRendersCampusErrorStateWithErrorCode() {
        composeRule.setContent {
            ExtensionUiPreviewHarness(darkTheme = true, fontScale = 2f) {
                FeatureUiCardContent(
                    card = ExtensionUiPreviewFixtures.unknownNodeCard,
                    commands = emptyList(),
                    grantedPermissions = emptySet(),
                    allowedOrigins = emptySet(),
                    allowedHostRoutes = emptySet(),
                    pluginId = "org.example.fixture",
                    maxNodes = 10,
                    onCommand = {}
                )
            }
        }

        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithText("节点无法渲染").assertIsDisplayed()
        composeRule.onNodeWithText("错误代码：FutureChart").assertIsDisplayed()
    }

    @Test
    fun thirdPartyPluginCannotClaimOfficialProvenanceBadge() {
        composeRule.setContent {
            ExtensionUiPreviewHarness {
                FeatureUiCardContent(
                    card = ExtensionUiPreviewFixtures.provenanceBadgeCard,
                    commands = emptyList(),
                    grantedPermissions = ExtensionUiPreviewFixtures.grantedPermissions,
                    allowedOrigins = emptySet(),
                    allowedHostRoutes = emptySet(),
                    pluginId = "org.example.fixture",
                    maxNodes = 10,
                    onCommand = {}
                )
            }
        }

        // UNVERIFIED 与被降级的 OFFICIAL 都渲染为「未经核验」，SIMULATED 渲染为「模拟演练」
        assertEquals(2, composeRule.onAllNodesWithText("未经核验").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("模拟演练").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("官方数据").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("UNVERIFIED").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("SIMULATED").fetchSemanticsNodes().size)
    }

    @Test
    fun plainBadgeWithProvenanceKeywordLabelPreservesValueInUiAndTalkBack() {
        val card = FeatureUiCardModel(
            slot = "campus.services",
            componentId = "plain-badge-keyword-label",
            template = "key-value-card/v1",
            title = "排队估算卡片",
            accessibilityLabel = "排队估算卡片",
            nodes = listOf(
                FeatureUiNode.BadgeNode(label = "Estimated", value = "15 min"),
                FeatureUiNode.BadgeNode(label = "Stale", value = "2h ago")
            )
        )
        composeRule.setContent {
            ExtensionUiPreviewHarness {
                FeatureUiCardContent(
                    card = card,
                    commands = emptyList(),
                    grantedPermissions = ExtensionUiPreviewFixtures.grantedPermissions,
                    allowedOrigins = emptySet(),
                    allowedHostRoutes = emptySet(),
                    pluginId = "org.example.fixture",
                    maxNodes = 10,
                    onCommand = {}
                )
            }
        }

        composeRule.onNodeWithText("Estimated · 15 min").assertIsDisplayed()
        composeRule.onNodeWithText("Stale · 2h ago").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("估算参考").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("数据陈旧").fetchSemanticsNodes().size)

        val estimatedSemantics = composeRule.onAllNodes(
            SemanticsMatcher("badge retains Estimated and 15 min") { node ->
                val texts = node.config.getOrElseNullable(SemanticsProperties.Text) { null }
                    .orEmpty()
                    .map { it.text }
                texts.any { it.contains("Estimated") && it.contains("15 min") }
            }
        ).fetchSemanticsNodes()
        assertEquals(1, estimatedSemantics.size)
    }

    @Test
    fun officialProvenanceDowngradeUsesStaticHintAndNeverLeaksUntrustedLabel() {
        val card = FeatureUiCardModel(
            slot = "campus.services",
            componentId = "official-downgrade-safety",
            template = "key-value-card/v1",
            title = "官方来源降级安全校验",
            accessibilityLabel = "官方来源降级安全校验",
            nodes = listOf(
                FeatureUiNode.BadgeNode(label = "OFFICIAL", value = null),
                FeatureUiNode.BadgeNode(label = "校方官方认证", value = "OFFICIAL")
            )
        )
        composeRule.setContent {
            ExtensionUiPreviewHarness {
                FeatureUiCardContent(
                    card = card,
                    commands = emptyList(),
                    grantedPermissions = ExtensionUiPreviewFixtures.grantedPermissions,
                    allowedOrigins = emptySet(),
                    allowedHostRoutes = emptySet(),
                    pluginId = "org.example.fixture",
                    maxNodes = 10,
                    onCommand = {}
                )
            }
        }

        assertEquals(2, composeRule.onAllNodesWithText("未经核验").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("官方数据").fetchSemanticsNodes().size)

        val downgradedA11yNodes = composeRule.onAllNodes(
            SemanticsMatcher("static downgrade detail hint") { node ->
                node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }
                    .orEmpty()
                    .any { it.contains("第三方插件内容，已按未核验降级展示") }
            }
        ).fetchSemanticsNodes()
        assertEquals(2, downgradedA11yNodes.size)

        val leakedUntrustedLabels = composeRule.onAllNodes(
            SemanticsMatcher("no untrusted official label leaked") { node ->
                val texts = node.config.getOrElseNullable(SemanticsProperties.Text) { null }
                    .orEmpty()
                    .map { it.text }
                val descriptions = node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }
                    .orEmpty()
                (texts + descriptions).any {
                    it.contains("OFFICIAL", ignoreCase = true) ||
                        it.contains("校方官方认证") ||
                        it.contains("校方系统原始记录")
                }
            }
        ).fetchSemanticsNodes()
        assertTrue("伪装 OFFICIAL 降级时不得透传不可信标签或官方提示", leakedUntrustedLabels.isEmpty())
    }

    @Test
    fun permissionDeniedAndOverflowRespectSlotPoliciesAndHeadings() {
        composeRule.setContent {
            ExtensionUiPreviewHarness {
                ExtensionSlotHost(
                    slotId = "home.cards",
                    contributions = listOf(ExtensionUiPreviewFixtures.permissionDeniedContribution),
                    showEmptyState = true
                )
            }
        }

        composeRule.onNodeWithTag("campus_state_needs_permission").assertIsDisplayed()
        composeRule.onNodeWithText("权限未授予").assertIsDisplayed()
        composeRule.onNodeWithText("第三方插件").assertIsDisplayed()
        val headings = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNodes()
        assertTrue("槽位卡片应声明 heading 语义", headings.isNotEmpty())
    }

    @Test
    fun homeSlotEnforcesMaxItemsCapAndReportsOverflowCount() {
        composeRule.setContent {
            ExtensionUiPreviewHarness {
                ExtensionSlotHost(
                    slotId = "home.cards",
                    contributions = ExtensionUiPreviewFixtures.overflowHomeContributions,
                    showEmptyState = true
                )
            }
        }

        composeRule.onNodeWithText("另有 2 个插件卡片因槽位数量上限未显示").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("合成超额插件一", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun stageNMatrixCoversAllElevenCampusViewStatesAndPreserves49DebugGoldens() {
        assertEquals(
            setOf(
                "loading", "empty", "content", "partial", "stale",
                "error_retryable", "error_terminal", "needs_permission",
                "needs_login", "offline", "unsupported"
            ),
            ExtensionUiPreviewFixtures.stageNSlotViewStates.keys
        )
        val debugDir = File("src/test/roborazzi/debug")
        assertTrue(debugDir.isDirectory)
        assertEquals(49, debugDir.listFiles()?.count { it.name.endsWith(".png") })
    }

    private fun captureStageN(fileName: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent { content() }
        composeRule.onRoot().captureRoboImage(filePath = "$STAGE_N_GOLDEN_DIR/$fileName")
    }

    private companion object {
        const val STAGE_N_GOLDEN_DIR = "src/test/roborazzi/stage-n"
    }
}
