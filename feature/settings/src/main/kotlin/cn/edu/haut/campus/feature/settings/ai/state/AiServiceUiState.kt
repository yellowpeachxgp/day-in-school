package cn.edu.haut.campus.feature.settings.ai.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiUsage
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/** 连通性测试只在 PREVIEW_READY 后允许生成单次同意并发送。 */
enum class AiConnectivityStage {
    IDLE,
    PREPARING,
    PREVIEW_READY,
    SENDING,
    SUCCESS,
    FAILED
}

/**
 * 连通性测试快照。usage 是 Provider 返回的 token 计数（非秘密元数据）；
 * errorMessage 只允许来自 core 层已脱敏的 AiResult.Failure 或本地兜底文案，
 * 永远不携带 Key、Authorization 或请求原文。
 */
@Immutable
data class AiConnectivityUiState(
    val stage: AiConnectivityStage = AiConnectivityStage.IDLE,
    val preview: AiSendPreview? = null,
    val usage: AiUsage? = null,
    val resultSummary: String? = null,
    val errorMessage: String? = null,
    val errorRetryable: Boolean = false
)

/**
 * AI 服务配置页不可变快照。Key 明文、Key 输入片段和 consent token 都不允许进入本状态；
 * endpoint/model/enabled 是非秘密配置元数据，可以按 Profile 展示。
 */
@Immutable
data class AiServiceUiState(
    val matrix: SettingsUiMatrix = SettingsUiMatrix.Loading,
    val serviceAvailable: Boolean = true,
    val keyStatus: AiKeyStatus = AiKeyStatus.NONE,
    val enabled: Boolean = false,
    val endpointHost: String? = null,
    val endpointBaseUrl: String? = null,
    val model: String? = null,
    val supportsVision: Boolean = false,
    val editorVisible: Boolean = false,
    val confirmClearVisible: Boolean = false,
    val connectivity: AiConnectivityUiState = AiConnectivityUiState(),
    val statusMessage: String? = null
)
