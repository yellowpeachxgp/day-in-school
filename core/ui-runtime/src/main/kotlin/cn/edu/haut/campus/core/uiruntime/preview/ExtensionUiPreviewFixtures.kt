package cn.edu.haut.campus.core.uiruntime.preview

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.theme.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.packages.v2.PluginCommandDeclaration
import cn.edu.haut.campus.core.uiruntime.DEFAULT_EXTENSION_HOST_ROUTES
import cn.edu.haut.campus.core.uiruntime.ExtensionContributionStatus
import cn.edu.haut.campus.core.uiruntime.ExtensionSlotHost
import cn.edu.haut.campus.core.uiruntime.ExtensionUiContribution
import cn.edu.haut.campus.core.uiruntime.FeatureUiCardContent
import cn.edu.haut.campus.core.uiruntime.FeatureUiCardModel
import cn.edu.haut.campus.core.uiruntime.FeatureUiNode

enum class ExtensionSlotFixtureState {
    WITH_PLUGIN,
    NO_PLUGIN,
    DISABLED,
    ERROR
}

enum class ExtensionUiPreviewMatrix {
    LOADING,
    EMPTY,
    CONTENT,
    PARTIAL,
    STALE,
    ERROR_RETRYABLE,
    ERROR_TERMINAL,
    NEEDS_PERMISSION,
    NEEDS_LOGIN,
    OFFLINE,
    UNSUPPORTED
}

/** 固定、无真实学校/账号数据的 feature-ui Preview fixtures。 */
object ExtensionUiPreviewFixtures {
    val commands = listOf(
        PluginCommandDeclaration(
            name = "openSignup",
            description = "打开合成报名页",
            requiredPermission = "network.request",
            type = "open_url",
            url = "https://club.example.com/signup"
        ),
        PluginCommandDeclaration(
            name = "showPrices",
            description = "展示合成价格表",
            requiredPermission = "ui.slot.render",
            type = "show_data",
            artifactPath = "assets/prices.json"
        ),
        PluginCommandDeclaration(
            name = "openParcel",
            description = "打开快递页",
            requiredPermission = null,
            type = "open_host_route",
            route = "parcel.hub"
        )
    )
    val grantedPermissions = setOf("ui.slot.render", "network.request")
    val allowedOrigins = setOf("https://club.example.com")

    val nodeCards: Map<String, FeatureUiCardModel> = mapOf(
        "Text" to nodeCard("text", FeatureUiNode.TextNode("服务时间", "工作日 18:30–21:00")),
        "Metric" to nodeCard("metric", FeatureUiNode.MetricNode("当前排队", "3 人")),
        "KeyValue" to nodeCard("key-value", FeatureUiNode.KeyValueNode("服务地点", "W111")),
        "Badge" to nodeCard("badge", FeatureUiNode.BadgeNode("状态", "开放")),
        "ActionButton" to nodeCard("action-button", FeatureUiNode.ActionButtonNode("打开报名页", "openSignup", "HTTPS 且来源已声明")),
        "List" to nodeCard("list", FeatureUiNode.ListNode("服务项目", "清灰保养；系统重装；硬件检测")),
        "EmptyState" to nodeCard("empty-state", FeatureUiNode.EmptyStateNode("暂无排队", "当前可直接到店")),
        "ErrorState" to nodeCard("error-state", FeatureUiNode.ErrorStateNode("数据不可用", "签名数据包读取失败"))
    )

    val unknownNodeCard = FeatureUiCardModel(
        slot = "home.cards",
        componentId = "unknown-node",
        template = "key-value-card/v1",
        title = "未知节点降级",
        accessibilityLabel = "未知节点按错误状态渲染",
        nodes = listOf(
            FeatureUiNode.UnsupportedNode(
                kind = "FutureChart",
                label = "未来图表",
                reason = "未知节点 FutureChart，已按 ErrorState 降级"
            )
        )
    )

    val matrixStates: Map<ExtensionUiPreviewMatrix, List<ExtensionUiContribution>> = mapOf(
        ExtensionUiPreviewMatrix.LOADING to emptyList(),
        ExtensionUiPreviewMatrix.EMPTY to emptyList(),
        ExtensionUiPreviewMatrix.CONTENT to listOf(contributionFor("home.cards", ExtensionContributionStatus.READY)),
        ExtensionUiPreviewMatrix.PARTIAL to listOf(contributionFor("home.cards", ExtensionContributionStatus.READY)),
        ExtensionUiPreviewMatrix.STALE to listOf(contributionFor("home.cards", ExtensionContributionStatus.READY)),
        ExtensionUiPreviewMatrix.ERROR_RETRYABLE to listOf(contributionFor("home.cards", ExtensionContributionStatus.ERROR)),
        ExtensionUiPreviewMatrix.ERROR_TERMINAL to listOf(contributionFor("home.cards", ExtensionContributionStatus.ERROR)),
        ExtensionUiPreviewMatrix.NEEDS_PERMISSION to listOf(contributionFor("home.cards", ExtensionContributionStatus.PERMISSION_DENIED)),
        ExtensionUiPreviewMatrix.NEEDS_LOGIN to emptyList(),
        ExtensionUiPreviewMatrix.OFFLINE to listOf(contributionFor("home.cards", ExtensionContributionStatus.READY)),
        ExtensionUiPreviewMatrix.UNSUPPORTED to listOf(contributionFor("home.cards", ExtensionContributionStatus.ERROR, unknownNodeCard))
    )

    fun contributionFor(
        slotId: String,
        status: ExtensionContributionStatus,
        card: FeatureUiCardModel? = sampleCard(slotId)
    ): ExtensionUiContribution {
        val message = when (status) {
            ExtensionContributionStatus.READY -> null
            ExtensionContributionStatus.DISABLED -> "插件已停用"
            ExtensionContributionStatus.ERROR -> "签名数据包或卡片模型错误"
            ExtensionContributionStatus.PERMISSION_DENIED -> "缺少 ui.slot.render 授权"
        }
        return ExtensionUiContribution(
            pluginId = "org.example.fixture",
            pluginName = "合成维修预约",
            publisherId = "fixture-publisher",
            activeVersion = "1.0.0",
            slotId = slotId,
            cardId = "fixture.card",
            status = status,
            card = card,
            errorMessage = message,
            commands = commands,
            grantedPermissions = if (status == ExtensionContributionStatus.PERMISSION_DENIED) emptySet() else grantedPermissions,
            allowedOrigins = allowedOrigins
        )
    }

    fun slotFixture(slotId: String, state: ExtensionSlotFixtureState): List<ExtensionUiContribution> = when (state) {
        ExtensionSlotFixtureState.WITH_PLUGIN -> listOf(contributionFor(slotId, ExtensionContributionStatus.READY))
        ExtensionSlotFixtureState.NO_PLUGIN -> emptyList()
        ExtensionSlotFixtureState.DISABLED -> listOf(contributionFor(slotId, ExtensionContributionStatus.DISABLED))
        ExtensionSlotFixtureState.ERROR -> listOf(contributionFor(slotId, ExtensionContributionStatus.ERROR))
    }

    fun sampleCard(slotId: String): FeatureUiCardModel = FeatureUiCardModel(
        slot = slotId,
        componentId = "fixture-card",
        template = "metric-card/v1",
        title = "计算机服务社维修预约",
        accessibilityLabel = "合成维修预约卡片",
        nodes = listOf(
            FeatureUiNode.TextNode("服务时间", "工作日 18:30–21:00"),
            FeatureUiNode.KeyValueNode("地点", "W111"),
            FeatureUiNode.MetricNode("排队", "3 人"),
            FeatureUiNode.BadgeNode("状态", "开放"),
            FeatureUiNode.ListNode("项目", "清灰保养；系统重装；硬件检测"),
            FeatureUiNode.ActionButtonNode("打开报名页", "openSignup")
        )
    )

    private fun nodeCard(componentId: String, node: FeatureUiNode): FeatureUiCardModel = FeatureUiCardModel(
        slot = "home.cards",
        componentId = componentId,
        template = "metric-card/v1",
        title = "节点 " + componentId,
        accessibilityLabel = "合成节点预览",
        nodes = listOf(node)
    )

    // --- 阶段 N 增量扩展夹具（仅追加，不改写上方既有符号与集合） ---

    val permissionDeniedContribution: ExtensionUiContribution =
        contributionFor("home.cards", ExtensionContributionStatus.PERMISSION_DENIED)

    val overflowHomeContributions: List<ExtensionUiContribution> = listOf(
        contributionFor("home.cards", ExtensionContributionStatus.READY),
        contributionFor("home.cards", ExtensionContributionStatus.READY).copy(
            pluginId = "org.example.fixture-second",
            pluginName = "合成自习室卡片",
            cardId = "fixture.card.2",
            card = sampleCard("home.cards").copy(title = "自习室空位参考")
        ),
        contributionFor("home.cards", ExtensionContributionStatus.READY).copy(
            pluginId = "org.example.fixture-third",
            pluginName = "合成超额插件一",
            cardId = "fixture.card.3"
        ),
        contributionFor("home.cards", ExtensionContributionStatus.READY).copy(
            pluginId = "org.example.fixture-fourth",
            pluginName = "合成超额插件二",
            cardId = "fixture.card.4"
        )
    )

    val provenanceBadgeCard: FeatureUiCardModel = FeatureUiCardModel(
        slot = "campus.services",
        componentId = "provenance-badges",
        template = "key-value-card/v1",
        title = "来源标识校验卡片",
        accessibilityLabel = "验证第三方插件来源徽章",
        nodes = listOf(
            FeatureUiNode.BadgeNode("核验级别", "UNVERIFIED"),
            FeatureUiNode.BadgeNode("演练标记", "SIMULATED"),
            FeatureUiNode.BadgeNode("伪装官方降级", "OFFICIAL")
        )
    )

    val stageNSlotViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在加载插件槽位",
            description = "正在验证签名包并解析声明式卡片",
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        ),
        "empty" to CampusViewState.Empty(
            title = "暂无插件卡片",
            description = "该槽位尚未接入已启用且通过验签的插件"
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "部分插件卡片未加载",
            description = "已展示通过验签的槽位卡片，其余条目已按安全策略隔离",
            provenanceKind = ProvenanceBadgeKind.UNVERIFIED
        ),
        "stale" to CampusViewState.Stale(
            title = "插件数据包缓存较旧",
            description = "当前展示为本机已验签快照",
            lastUpdatedText = "2026-02-01 07:20"
        ),
        "error_retryable" to CampusViewState.Error(
            title = "槽位读取暂时失败",
            description = "本机签名包读取超时，可稍后重试",
            retryable = true
        ),
        "error_terminal" to CampusViewState.Error(
            title = "插件卡片校验失败",
            description = "签名或卡片模型不符合声明式规范，已隔离",
            retryable = false,
            errorCode = "FEATURE_UI_INVALID"
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "缺少槽位渲染权限",
            description = "插件未获授予 ui.slot.render 权限",
            permissionSummary = "仅在当前账号与学校作用域内渲染声明式卡片"
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = "当前身份不可用",
            description = "切换至有效校园档案后可展示对应作用域的已安装插件"
        ),
        "offline" to CampusViewState.Offline(
            title = "离线模式",
            description = "正在展示本机已验签的离线声明式卡片",
            hasCachedContent = true
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = "当前槽位暂不支持扩展",
            description = "当前学校或宿主版本未声明该槽位能力",
            capabilityState = CapabilityState.UNSUPPORTED
        )
    )
}

@Composable
fun ExtensionUiPreviewHarness(
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    ExtensionUiStageNPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        content = content
    )
}

@Composable
fun ExtensionUiStageNPreviewHarness(
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
    content: @Composable () -> Unit
) {
    val baseDensity = LocalDensity.current
    val baseConfiguration = LocalConfiguration.current
    val overriddenConfiguration = remember(baseConfiguration, fontScale) {
        Configuration(baseConfiguration).apply {
            this.fontScale = fontScale
        }
    }
    val overriddenDensity = remember(baseDensity.density, fontScale) {
        Density(density = baseDensity.density, fontScale = fontScale)
    }
    CompositionLocalProvider(
        LocalConfiguration provides overriddenConfiguration,
        LocalDensity provides overriddenDensity,
        LocalReducedMotion provides reduceMotion
    ) {
        HautCampusTheme(
            darkTheme = darkTheme,
            themeMode = if (darkTheme) "DARK" else "LIGHT",
            uiDesignStyleKey = uiDesignStyleKey,
            themePaletteKey = themePaletteKey,
            userReducedMotion = reduceMotion
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = XPeachTheme.pageContainerBackground
            ) {
                Box(modifier = Modifier.padding(SpacingTokens.Regular)) {
                    content()
                }
            }
        }
    }
}

@Preview(name = "Slot Home Light", showBackground = true)
@Composable
private fun ExtensionSlotHomeLightPreview() {
    ExtensionUiPreviewHarness {
        ExtensionSlotHost(
            slotId = "home.cards",
            contributions = ExtensionUiPreviewFixtures.slotFixture("home.cards", ExtensionSlotFixtureState.WITH_PLUGIN),
            showEmptyState = true,
            allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES
        )
    }
}

@Preview(name = "Slot Home Dark", showBackground = true)
@Composable
private fun ExtensionSlotHomeDarkPreview() {
    ExtensionUiPreviewHarness(darkTheme = true) {
        ExtensionSlotHost(
            slotId = "home.cards",
            contributions = ExtensionUiPreviewFixtures.slotFixture("home.cards", ExtensionSlotFixtureState.WITH_PLUGIN),
            showEmptyState = true,
            allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES
        )
    }
}

@Preview(name = "Slot Home Font 200", showBackground = true)
@Composable
private fun ExtensionSlotHomeFont200Preview() {
    ExtensionUiPreviewHarness(fontScale = 2f) {
        ExtensionSlotHost(
            slotId = "home.cards",
            contributions = ExtensionUiPreviewFixtures.slotFixture("home.cards", ExtensionSlotFixtureState.WITH_PLUGIN),
            showEmptyState = true,
            allowedHostRoutes = DEFAULT_EXTENSION_HOST_ROUTES
        )
    }
}

@Preview(name = "Slot Permission Denied", showBackground = true)
@Composable
private fun ExtensionSlotPermissionDeniedPreview() {
    ExtensionUiPreviewHarness {
        ExtensionSlotHost(
            slotId = "home.cards",
            contributions = listOf(ExtensionUiPreviewFixtures.permissionDeniedContribution),
            showEmptyState = true
        )
    }
}

@Preview(name = "Unknown Node Dark", showBackground = true)
@Composable
private fun UnknownNodeDarkPreview() {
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

@Preview(name = "Slot Matrix Stale", showBackground = true)
@Composable
private fun ExtensionSlotMatrixStalePreview() {
    ExtensionUiPreviewHarness {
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
