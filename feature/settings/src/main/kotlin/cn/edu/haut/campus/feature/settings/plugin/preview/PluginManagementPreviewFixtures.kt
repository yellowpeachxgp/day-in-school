package cn.edu.haut.campus.feature.settings.plugin.preview

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.packages.v2.ExtensionPublisherInfo
import cn.edu.haut.campus.feature.settings.plugin.revocationSummary
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementPluginUi
import cn.edu.haut.campus.feature.settings.plugin.state.PluginReviewUi
import cn.edu.haut.campus.feature.settings.plugin.state.PublisherDirectoryUi
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiState
import cn.edu.haut.campus.feature.settings.plugin.state.PluginPermissionDiff
import cn.edu.haut.campus.feature.settings.plugin.ui.PluginManagementScreen
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/** 插件管理页 11 状态 fixtures；全部为合成发布者、合成权限与固定时间。 */
object PluginManagementPreviewFixtures {
    private const val UPDATED_AT = 1769901600000L

    val enabledPlugin = PluginManagementPluginUi(
        pluginId = "org.example.repair-club",
        name = "计算机服务社维修预约",
        publisherId = "fixture-official-examples",
        schemaFormat = "dis-extension/v2",
        activeVersion = "1.0.0",
        previousVersion = "0.9.0",
        pendingVersion = null,
        status = "ENABLED",
        signatureVerified = true,
        declaredPermissions = listOf("ui.slot.render", "network.request"),
        grantedPermissions = setOf("ui.slot.render", "network.request"),
        pendingPermissionDiff = PluginPermissionDiff(),
        storageFiles = 2,
        storageBytes = 2048,
        cacheFiles = 1,
        cacheBytes = 512,
        recentErrors = emptyList(),
        disabledReason = null,
        uiSlotCount = 2,
        updatedAtEpochMillis = UPDATED_AT
    )

    val pendingUpgradePlugin = enabledPlugin.copy(
        pluginId = "org.example.parcel-notes",
        name = "快递备注助手",
        activeVersion = "1.0.0",
        previousVersion = "0.9.0",
        pendingVersion = "1.1.0",
        pendingManifestDigest = "0123456789abcdef".repeat(4),
        status = "PENDING_PERMISSION_REVIEW",
        declaredPermissions = listOf("ui.slot.render", "parcel.ai.invoke"),
        grantedPermissions = setOf("ui.slot.render", "parcel.ai.invoke"),
        pendingPermissionDiff = PluginPermissionDiff(
            added = listOf("network.request"),
            removed = listOf("parcel.ai.invoke")
        )
    )

    val disabledPlugin = enabledPlugin.copy(
        pluginId = "org.example.disabled",
        name = "已停用示例插件",
        status = "DISABLED",
        disabledReason = "连续 3 次声明式模型错误"
    )

    private val contentPlugins = listOf(enabledPlugin, pendingUpgradePlugin)

    val loading = PluginManagementUiState(matrix = SettingsUiMatrix.Loading)
    val empty = PluginManagementUiState(matrix = SettingsUiMatrix.Empty, plugins = emptyList())
    val content = PluginManagementUiState(matrix = SettingsUiMatrix.Content, plugins = contentPlugins)
    val partial = content.copy(matrix = SettingsUiMatrix.Partial, plugins = listOf(enabledPlugin))
    val stale = content.copy(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = PluginManagementUiState(
        matrix = SettingsUiMatrix.error(retryable = true, message = "插件状态读取失败，可重试"),
        plugins = contentPlugins
    )
    val errorTerminal = PluginManagementUiState(
        matrix = SettingsUiMatrix.error(retryable = false, message = "签名存储损坏"),
        plugins = emptyList()
    )
    val needsPermission = PluginManagementUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = PluginManagementUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = content.copy(matrix = SettingsUiMatrix.Offline)
    val unsupported = PluginManagementUiState(matrix = SettingsUiMatrix.Unsupported)

    private val samplePublisher = ExtensionPublisherInfo(
        "fixture-independent", "fixture-school", "fixture-issuer", 2, "0123456789abcdef".repeat(4),
        listOf(enabledPlugin.pluginId), false
    )
    private val directory = PublisherDirectoryUi(listOf(enabledPlugin.publisherId), true, listOf(samplePublisher))
    val publisherStates = listOf(
        empty.copy(directory = directory.copy(configured = false, publishers = emptyList())),
        empty.copy(directory = directory.copy(publishers = emptyList())),
        empty.copy(directory = directory, importing = true),
        empty.copy(directory = directory, review = PluginReviewUi(
            "审核发布者更新", listOf("原目录第 1 版", "新目录第 2 版", "请核对限定插件和公钥指纹。"), "确认接入"
        )),
        content.copy(directory = directory, review = samplePublisher.revocationSummary()),
        empty.copy(directory = directory.copy(publishers = listOf(samplePublisher.copy(revoked = true)))),
        empty.copy(directory = directory.copy(publishers = emptyList(), unreadable = true))
    )

    val states11: Map<String, PluginManagementUiState> = linkedMapOf(
        "Loading" to loading,
        "Empty" to empty,
        "Content" to content,
        "Partial" to partial,
        "Stale" to stale,
        "ErrorRetryable" to errorRetryable,
        "ErrorTerminal" to errorTerminal,
        "NeedsPermission" to needsPermission,
        "NeedsLogin" to needsLogin,
        "Offline" to offline,
        "Unsupported" to unsupported
    )

    // --- 阶段 N 增量扩展夹具（仅追加，不删改既有符号与 states11 键集合） ---

    val unverifiedErrorPlugin: PluginManagementPluginUi = disabledPlugin.copy(
        pluginId = "org.example.unverified-tampered",
        name = "验签异常示例插件",
        publisherId = "未能验证",
        signatureVerified = false,
        grantedPermissions = setOf("ui.slot.render"),
        disabledReason = "签名核验失败，宿主已自动停用",
        recentErrors = listOf("当前版本未通过验签", "卡片产物摘要与清单不一致")
    )

    val restoredUpgradePlugin: PluginManagementPluginUi = pendingUpgradePlugin.copy(
        pendingPermissionDiff = pendingUpgradePlugin.pendingPermissionDiff.copy(
            restored = listOf("storage.scoped")
        )
    )

    val unverifiedAndErrorsState: PluginManagementUiState = PluginManagementUiState(
        matrix = SettingsUiMatrix.Content,
        plugins = listOf(unverifiedErrorPlugin, disabledPlugin),
        feedback = "插件包已验证，请复核升级权限"
    )
}

@Preview(name = "发布者撤销审核", showBackground = true)
@Composable
private fun PluginPublisherReviewPreview() {
    CampusPreviewHarness(reduceMotion = true) {
        PluginManagementScreen(
            state = PluginManagementPreviewFixtures.publisherStates.first { it.review?.confirmLabel == "确认撤销" },
            onAction = {},
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(SpacingTokens.Xl)
        )
    }
}

@Preview(name = "Plugin Management Light", showBackground = true)
@Composable
private fun PluginManagementLightPreview() {
    CampusPreviewHarness(reduceMotion = true) {
        PluginManagementScreen(
            state = PluginManagementPreviewFixtures.content,
            onAction = {},
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(SpacingTokens.Xl)
        )
    }
}

@Preview(name = "Plugin Management Dark", showBackground = true)
@Composable
private fun PluginManagementDarkPreview() {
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

@Preview(name = "Plugin Management Font 200", showBackground = true)
@Composable
private fun PluginManagementFont200Preview() {
    CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
        PluginManagementScreen(
            state = PluginManagementPreviewFixtures.content,
            onAction = {},
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(SpacingTokens.Xl)
        )
    }
}

@Preview(name = "Plugin Management Unverified Errors", showBackground = true)
@Composable
private fun PluginManagementUnverifiedErrorsPreview() {
    CampusPreviewHarness(reduceMotion = true) {
        PluginManagementScreen(
            state = PluginManagementPreviewFixtures.unverifiedAndErrorsState,
            onAction = {},
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(SpacingTokens.Xl)
        )
    }
}
