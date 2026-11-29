package cn.edu.haut.campus.core.inbox.ai

import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.ParseIssue
import cn.edu.haut.campus.core.inbox.ProposalGeneration
import cn.edu.haut.campus.core.inbox.ProposedAction

/** AI 入口不可用类别；解释文案是固定类别说明，不携带通知、Key 或远端响应内容。 */
enum class AiNoticeUnavailableReason {
    FEATURE_DISABLED,
    NOT_CONFIGURED,
    INVALID_CONFIGURATION,
    INPUT_TOO_LARGE,
    CONTEXT_TOO_LARGE,
    INVALID_INPUT
}

data class AiNoticeParserAvailability(
    val reason: AiNoticeUnavailableReason?,
    val explanation: String,
    val endpoint: AiEndpoint? = null
) {
    init {
        require(explanation.isNotBlank() && explanation.length <= 256) { "AI 解析入口说明为空或过长" }
        require(explanation.none { it.isISOControl() }) { "AI 解析入口说明不能包含控制字符" }
        require((reason == null) == (endpoint != null)) { "AI 解析可用状态必须且只能携带 endpoint" }
    }

    val available: Boolean get() = reason == null && endpoint != null

    companion object {
        fun available(endpoint: AiEndpoint): AiNoticeParserAvailability = AiNoticeParserAvailability(
            reason = null,
            explanation = "AI 解析可用；发送前仍会逐次预览并要求确认。",
            endpoint = endpoint
        )

        fun unavailable(reason: AiNoticeUnavailableReason): AiNoticeParserAvailability {
            val explanation = when (reason) {
                AiNoticeUnavailableReason.FEATURE_DISABLED -> "BYOK AI 默认关闭；开启并配置后才能使用 AI 解析，规则解析仍可用。"
                AiNoticeUnavailableReason.NOT_CONFIGURED -> "尚未配置 AI endpoint 或 Key；AI 解析不可用，规则解析仍可用。"
                AiNoticeUnavailableReason.INVALID_CONFIGURATION -> "AI 配置或 Key 不可用；AI 解析不可用，规则解析仍可用。"
                AiNoticeUnavailableReason.INPUT_TOO_LARGE -> "通知文本超出 AI 解析上限；规则解析仍可用。"
                AiNoticeUnavailableReason.CONTEXT_TOO_LARGE -> "课程上下文超出 AI 解析上限；规则解析仍可用。"
                AiNoticeUnavailableReason.INVALID_INPUT -> "通知为空或包含 AI 解析不支持的控制字符；规则解析仍可用。"
            }
            return AiNoticeParserAvailability(reason = reason, explanation = explanation)
        }
    }
}

sealed interface AiNoticePreviewResult {
    data class Ready(val preview: AiNoticeParsePreview) : AiNoticePreviewResult
    data class Unavailable(val availability: AiNoticeParserAvailability) : AiNoticePreviewResult
}

/**
 * 一次 AI 解析预览会话。request/input/context 仅供同模块创建 consent-bound parser；
 * UI 只能展示 sendPreview.outboundMessages，不得把 request 原文当出站内容或写入日志。
 */
class AiNoticeParsePreview internal constructor(
    val endpoint: AiEndpoint,
    val sendPreview: AiSendPreview,
    internal val request: AiRequest,
    internal val input: ExtractedText,
    internal val context: ParseContext
)

enum class AiNoticeParseStatus {
    SUCCESS,
    PARTIAL_SUCCESS,
    NO_ACTION,
    PROVIDER_FAILED,
    INVALID_RESPONSE,
    INPUT_MISMATCH
}

/** AI 单次解析报告。detail 不回传远端或通知原文；调用方用 status/aiError 做类别化降级。 */
data class AiNoticeParseReport(
    val status: AiNoticeParseStatus,
    val actions: List<ProposedAction> = emptyList(),
    val issues: List<ParseIssue> = emptyList(),
    val aiError: AiError? = null,
    val model: String? = null,
    val rejectedCandidateCount: Int = 0
) {
    init {
        require(rejectedCandidateCount >= 0) { "AI 拒绝候选计数不能为负" }
        require(model == null || (model.isNotBlank() && model.length <= 256 && model.none { it.isISOControl() })) {
            "AI 模型名非法"
        }
        require(actions.all { it.generation == ProposalGeneration.MODEL_GENERATED }) {
            "AI 解析报告的候选必须标记为模型生成"
        }
    }
}

/** 规则优先增强管道的完整报告；AI 失败时 actions 仍保留规则结果。 */
data class AiEnhancedParseReport(
    val actions: List<ProposedAction>,
    val ruleIssues: List<ParseIssue>,
    val aiReport: AiNoticeParseReport?,
    val aiAttempted: Boolean,
    val aiContributedCount: Int,
    val duplicateAiCandidateCount: Int,
    val fellBackToRules: Boolean
) {
    init {
        require(aiContributedCount >= 0 && duplicateAiCandidateCount >= 0) { "AI 增强计数不能为负" }
        require((aiReport != null) == aiAttempted) { "AI 报告与尝试标记不一致" }
    }
}

enum class AiNoticeInputRejectReason {
    INVALID_INPUT,
    NOTICE_TOO_LARGE,
    COURSE_CONTEXT_TOO_LARGE,
    UNSUPPORTED_CONTROL_CHARACTERS,
    PROMPT_TOO_LARGE
}

class AiNoticeInputException(
    val reason: AiNoticeInputRejectReason
) : IllegalArgumentException(reason.name)

/** consent 只在预览页「发送」点击后进入本类型；模块不在此处代用户签发 token。 */
data class AiNoticeConsentBinding(
    val preview: AiNoticeParsePreview,
    val token: AiConsentToken
)
