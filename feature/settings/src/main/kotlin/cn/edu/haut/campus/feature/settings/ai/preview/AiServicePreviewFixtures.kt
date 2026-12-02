package cn.edu.haut.campus.feature.settings.ai.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiMessage
import cn.edu.haut.campus.core.ai.AiMessageRole
import cn.edu.haut.campus.core.ai.AiPurpose
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiUsage
import cn.edu.haut.campus.core.ai.Redaction
import cn.edu.haut.campus.core.ai.RedactionKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.feature.settings.ai.state.AiConnectivityStage
import cn.edu.haut.campus.feature.settings.ai.state.AiConnectivityUiState
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiAction
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiState
import cn.edu.haut.campus.feature.settings.ai.ui.AiServiceScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W2-06 AI 服务完整状态矩阵 fixtures。契约：不得包含任何真实或可误用的 Key、
 * token 或 PII 原文；占位域名使用 .example，脱敏只展示类别和计数。
 */
object AiServicePreviewFixtures {
    val connectivityPreview = AiSendPreview(
        endpointHost = "provider.example",
        model = "chat-vision-test",
        textChars = 14,
        attachmentCount = 0,
        redactions = listOf(Redaction(RedactionKind.PHONE_NUMBER, 1)),
        outboundMessages = listOf(
            AiMessage(AiMessageRole.USER, "连通性测试：请只回复 ok。[已脱敏:手机号]")
        ),
        estimatedRequestBytes = 640,
        purpose = AiPurpose.CONNECTIVITY_TEST,
        maxTokens = 8,
        attachmentSha256 = emptyList()
    )

    val loading = AiServiceUiState(matrix = SettingsUiMatrix.Loading)
    val empty = AiServiceUiState(matrix = SettingsUiMatrix.Empty, keyStatus = AiKeyStatus.NONE)
    val content = AiServiceUiState(
        matrix = SettingsUiMatrix.Content,
        keyStatus = AiKeyStatus.CONFIGURED,
        enabled = true,
        endpointHost = "provider.example",
        endpointBaseUrl = "https://provider.example/v1",
        model = "chat-vision-test",
        supportsVision = true
    )
    val partial = content.copy(matrix = SettingsUiMatrix.Partial)
    val stale = content.copy(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = content.copy(matrix = SettingsUiMatrix.error(retryable = true, message = "AI 配置错误（可重试）"))
    val errorTerminal = content.copy(matrix = SettingsUiMatrix.error(retryable = false, message = "AI 配置错误（不可重试）"))
    val needsPermission = AiServiceUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = AiServiceUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = content.copy(matrix = SettingsUiMatrix.Offline)
    val unsupported = AiServiceUiState(matrix = SettingsUiMatrix.Unsupported, serviceAvailable = false)

    val editor = content.copy(editorVisible = true)
    val confirmClear = content.copy(confirmClearVisible = true)
    val previewReady = content.copy(
        connectivity = AiConnectivityUiState(
            stage = AiConnectivityStage.PREVIEW_READY,
            preview = connectivityPreview
        )
    )
    val connectivitySending = content.copy(
        connectivity = AiConnectivityUiState(
            stage = AiConnectivityStage.SENDING,
            preview = connectivityPreview
        )
    )
    val connectivitySuccess = content.copy(
        connectivity = AiConnectivityUiState(
            stage = AiConnectivityStage.SUCCESS,
            usage = AiUsage(promptTokens = 5, completionTokens = 2, totalTokens = 7),
            resultSummary = "连通性测试成功 · tokens 7"
        )
    )
    val connectivityFailed = content.copy(
        connectivity = AiConnectivityUiState(
            stage = AiConnectivityStage.FAILED,
            errorMessage = "Provider 拒绝了 Key，请检查是否过期或填错（HTTP 401）",
            errorRetryable = false
        )
    )

    /** 十一种契约矩阵状态：与 SettingsUiMatrix.Status 一一对应（ERROR 拆可重试/不可重试两态）。 */
    val matrixStates: Map<String, AiServiceUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to content,
        "partial" to partial,
        "stale" to stale,
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to offline,
        "unsupported" to unsupported
    )

    /** 交互态 fixtures：编辑器、清除确认、预览/发送中/成功/失败。 */
    val interactionStates: Map<String, AiServiceUiState> = linkedMapOf(
        "editor" to editor,
        "confirm_clear" to confirmClear,
        "preview_ready" to previewReady,
        "connectivity_sending" to connectivitySending,
        "connectivity_success" to connectivitySuccess,
        "connectivity_failed" to connectivityFailed
    )

    // --- 阶段 N 增量夹具（只增不删，严禁改动上述阶段 S 符号与 11 态键） ---

    /** 已配置加密 Key 与 HTTPS endpoint，但保持 BYOK 默认关闭开关态。 */
    val configuredDisabled = content.copy(
        enabled = false,
        statusMessage = "已在本机安全保存 AI 配置；默认开关仍需手动开启。"
    )

    /** 配置弹窗输入非 HTTPS 地址时的即时拦截态（占位域名 .example，不含任何真实密钥）。 */
    val editorHttpBlocked = content.copy(
        editorVisible = true,
        endpointBaseUrl = "http://provider.example/v1"
    )

    /** 多条出站消息与多类本地脱敏命中的完整发送预览夹具（用于验证多行可读与 200% 字号不截断）。 */
    val fullSendPreview = AiSendPreview(
        endpointHost = "provider.example",
        model = "chat-vision-test",
        textChars = 92,
        attachmentCount = 0,
        redactions = listOf(
            Redaction(RedactionKind.STUDENT_ID, 1),
            Redaction(RedactionKind.PHONE_NUMBER, 1),
            Redaction(RedactionKind.DORM_ROOM, 1)
        ),
        outboundMessages = listOf(
            AiMessage(
                AiMessageRole.SYSTEM,
                "你是校园日程与通知抽取助手，只根据脱敏后的通知文本输出结构化要点。"
            ),
            AiMessage(
                AiMessageRole.USER,
                "请整理本周实验课调课通知：联系人 [已脱敏:学号]，电话 [已脱敏:手机号]，地点涉及 [已脱敏:宿舍号] 附近实验楼。"
            )
        ),
        estimatedRequestBytes = 1280,
        purpose = AiPurpose.CONNECTIVITY_TEST,
        maxTokens = 64,
        attachmentSha256 = emptyList()
    )

    /** 完整外发预览弹窗就绪态。 */
    val fullPreviewReady = content.copy(
        connectivity = AiConnectivityUiState(
            stage = AiConnectivityStage.PREVIEW_READY,
            preview = fullSendPreview
        )
    )
}

private val PreviewNoOpAiActions = object : AiServiceUiAction {
    override fun openEditor() = Unit
    override fun closeEditor() = Unit
    override fun saveConfiguration(baseUrl: String, model: String, supportsVision: Boolean, key: CharArray) {
        key.fill('\u0000')
    }
    override fun setEnabled(enabled: Boolean) = Unit
    override fun openClearConfirmation() = Unit
    override fun closeClearConfirmation() = Unit
    override fun clearConfiguration() = Unit
    override fun startConnectivityTest() = Unit
    override fun cancelConnectivityTest() = Unit
    override fun confirmConnectivitySend(preview: AiSendPreview) = Unit
}

@Composable
internal fun AiServicePreviewHarness(
    state: AiServiceUiState,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
        uiDesignStyleKey = uiDesignStyleKey
    ) {
        AiServiceScreenContent(
            state = state,
            onBack = {},
            actions = PreviewNoOpAiActions
        )
    }
}

@Preview(name = "AI 默认关闭（未配置·浅色）", showBackground = true)
@Composable
private fun AiServiceEmptyLightPreview() {
    AiServicePreviewHarness(state = AiServicePreviewFixtures.empty)
}

@Preview(name = "AI 已配加密 Key 默认关闭（深色）", showBackground = true)
@Composable
private fun AiServiceConfiguredDisabledDarkPreview() {
    AiServicePreviewHarness(state = AiServicePreviewFixtures.configuredDisabled, darkTheme = true)
}

@Preview(name = "AI 已配加密 Key（浅色）", showBackground = true)
@Composable
private fun AiServiceContentLightPreview() {
    AiServicePreviewHarness(state = AiServicePreviewFixtures.content)
}

@Preview(name = "AI 已配加密 Key（深色）", showBackground = true)
@Composable
private fun AiServiceContentDarkPreview() {
    AiServicePreviewHarness(state = AiServicePreviewFixtures.content, darkTheme = true)
}

@Preview(name = "AI 已配加密 Key（200% 字号）", showBackground = true, fontScale = 2f)
@Composable
private fun AiServiceContentFont200Preview() {
    AiServicePreviewHarness(state = AiServicePreviewFixtures.content, fontScale = 2f)
}

@Preview(name = "AI 非法 HTTP 拦截弹窗（浅色）", showBackground = true)
@Composable
private fun AiServiceHttpBlockedLightPreview() {
    AiServicePreviewHarness(state = AiServicePreviewFixtures.editorHttpBlocked)
}

@Preview(name = "AI 完整外发预览弹窗（深色）", showBackground = true)
@Composable
private fun AiServiceFullSendPreviewDarkPreview() {
    AiServicePreviewHarness(state = AiServicePreviewFixtures.fullPreviewReady, darkTheme = true)
}

@Preview(name = "AI 完整外发预览弹窗（200% 字号）", showBackground = true, fontScale = 2f)
@Composable
private fun AiServiceFullSendPreviewFont200Preview() {
    AiServicePreviewHarness(state = AiServicePreviewFixtures.fullPreviewReady, fontScale = 2f)
}

@Preview(name = "AI 离线横幅（Liquid Glass 深色）", showBackground = true)
@Composable
private fun AiServiceOfflineLiquidDarkPreview() {
    AiServicePreviewHarness(
        state = AiServicePreviewFixtures.offline,
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key
    )
}

