package cn.edu.haut.campus.core.inbox.ai

import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiProviderException
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSettingsAccess
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.NoticeFingerprintFactory
import cn.edu.haut.campus.core.inbox.NoticeParser
import cn.edu.haut.campus.core.inbox.NoticeProposalValidator
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.RuleNoticeParser
import cn.edu.haut.campus.core.model.SchoolAccountScope
import kotlinx.coroutines.CancellationException

/**
 * AI 解析会话工厂。preview 不触网；只有 parser(preview, token) 创建的会话才可能调用 provider.send。
 * token 必须由用户在预览页点击「发送」后通过 AiAndroidService.issueConsent 签发。
 */
class AiNoticeParserFactory(
    private val provider: AiProviderPort,
    private val settingsAccess: AiSettingsAccess,
    private val promptFactory: AiNoticePromptFactory = AiNoticePromptFactory(),
    private val responseDecoder: AiNoticeResponseDecoder = AiNoticeResponseDecoder()
) {
    suspend fun availability(scope: SchoolAccountScope): AiNoticeParserAvailability {
        val settings = try {
            settingsAccess.settings(scope)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return AiNoticeParserAvailability.unavailable(AiNoticeUnavailableReason.INVALID_CONFIGURATION)
        }
        if (!settings.enabled) {
            return AiNoticeParserAvailability.unavailable(AiNoticeUnavailableReason.FEATURE_DISABLED)
        }
        if (settings.keyStatus == AiKeyStatus.INVALID) {
            return AiNoticeParserAvailability.unavailable(AiNoticeUnavailableReason.INVALID_CONFIGURATION)
        }
        val endpoint = settings.endpoint
        if (settings.keyStatus != AiKeyStatus.CONFIGURED || endpoint == null) {
            return AiNoticeParserAvailability.unavailable(AiNoticeUnavailableReason.NOT_CONFIGURED)
        }
        return AiNoticeParserAvailability.available(endpoint)
    }

    /** 只构造本地请求与 BYOK 发送预览；本方法不包含也不会触发任何网络发送。 */
    suspend fun preview(input: ExtractedText, ctx: ParseContext): AiNoticePreviewResult {
        val availability = availability(ctx.scope)
        val endpoint = availability.endpoint
        if (!availability.available || endpoint == null) {
            return AiNoticePreviewResult.Unavailable(availability)
        }
        val request = try {
            promptFactory.build(input, ctx)
        } catch (inputError: AiNoticeInputException) {
            return AiNoticePreviewResult.Unavailable(
                AiNoticeParserAvailability.unavailable(inputError.reason.toUnavailableReason())
            )
        } catch (_: IllegalArgumentException) {
            return AiNoticePreviewResult.Unavailable(
                AiNoticeParserAvailability.unavailable(AiNoticeUnavailableReason.INVALID_INPUT)
            )
        }
        val sendPreview = try {
            provider.preview(ctx.scope, request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (providerError: AiProviderException) {
            return AiNoticePreviewResult.Unavailable(
                AiNoticeParserAvailability.unavailable(providerError.error.toUnavailableReason())
            )
        } catch (_: Exception) {
            return AiNoticePreviewResult.Unavailable(
                AiNoticeParserAvailability.unavailable(AiNoticeUnavailableReason.INVALID_CONFIGURATION)
            )
        }
        return AiNoticePreviewResult.Ready(
            AiNoticeParsePreview(
                endpoint = endpoint,
                sendPreview = sendPreview,
                request = request,
                input = input,
                context = ctx
            )
        )
    }

    /** 包括在同一服务地址更换密钥的情形。发送时服务端口还会在提交边界再次核验。 */
    suspend fun isCurrent(preview: AiNoticeParsePreview): Boolean {
        val settings = settingsAccess.settings(preview.context.scope)
        val outbound = preview.sendPreview
        return settings.enabled && settings.configured && settings.endpoint == preview.endpoint &&
            settings.configurationGeneration == outbound.configurationGeneration &&
            preview.endpoint.host == outbound.endpointHost && preview.endpoint.model == outbound.model
    }

    fun parser(preview: AiNoticeParsePreview, consent: AiConsentToken): AiNoticeParser =
        AiNoticeParser(
            provider = provider,
            preview = preview,
            consent = consent,
            responseDecoder = responseDecoder
        )

    fun parser(binding: AiNoticeConsentBinding): AiNoticeParser = parser(binding.preview, binding.token)

    private fun AiNoticeInputRejectReason.toUnavailableReason(): AiNoticeUnavailableReason = when (this) {
        AiNoticeInputRejectReason.INVALID_INPUT,
        AiNoticeInputRejectReason.UNSUPPORTED_CONTROL_CHARACTERS -> AiNoticeUnavailableReason.INVALID_INPUT
        AiNoticeInputRejectReason.NOTICE_TOO_LARGE,
        AiNoticeInputRejectReason.PROMPT_TOO_LARGE -> AiNoticeUnavailableReason.INPUT_TOO_LARGE
        AiNoticeInputRejectReason.COURSE_CONTEXT_TOO_LARGE -> AiNoticeUnavailableReason.CONTEXT_TOO_LARGE
    }

    private fun AiError.toUnavailableReason(): AiNoticeUnavailableReason = when (this) {
        AiError.FEATURE_DISABLED -> AiNoticeUnavailableReason.FEATURE_DISABLED
        AiError.NOT_CONFIGURED -> AiNoticeUnavailableReason.NOT_CONFIGURED
        else -> AiNoticeUnavailableReason.INVALID_CONFIGURATION
    }
}

/**
 * consent-bound NoticeParser 可选实现。input/context 与预览不一致时在网络前 fail-closed；
 * 任何 Provider、consent 或响应失败都只产生空候选报告，由规则路径继续 fallback。
 */
class AiNoticeParser internal constructor(
    private val provider: AiProviderPort,
    private val preview: AiNoticeParsePreview,
    private val consent: AiConsentToken,
    private val responseDecoder: AiNoticeResponseDecoder
) : NoticeParser {
    override val id: String = "ai-inbox-json-v1"

    override suspend fun parse(text: ExtractedText, ctx: ParseContext): List<ProposedAction> =
        parseReport(text, ctx).actions

    suspend fun parseReport(text: ExtractedText, ctx: ParseContext): AiNoticeParseReport {
        if (text != preview.input || ctx != preview.context) {
            return AiNoticeParseReport(status = AiNoticeParseStatus.INPUT_MISMATCH)
        }
        val result = try {
            provider.send(ctx.scope, preview.request, consent)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (providerError: AiProviderException) {
            return AiNoticeParseReport(
                status = AiNoticeParseStatus.PROVIDER_FAILED,
                aiError = providerError.error
            )
        } catch (_: Exception) {
            return AiNoticeParseReport(status = AiNoticeParseStatus.PROVIDER_FAILED)
        }
        return when (result) {
            is AiResult.Failure -> AiNoticeParseReport(
                status = AiNoticeParseStatus.PROVIDER_FAILED,
                aiError = result.error
            )
            is AiResult.Success -> decodeSuccess(result, text, ctx)
        }
    }

    private fun decodeSuccess(
        result: AiResult.Success,
        input: ExtractedText,
        ctx: ParseContext
    ): AiNoticeParseReport {
        val decoded = responseDecoder.decode(result.text, input, ctx)
        val status = when {
            decoded.invalidResponse -> AiNoticeParseStatus.INVALID_RESPONSE
            decoded.actions.isEmpty() && decoded.rejectedCandidateCount > 0 -> AiNoticeParseStatus.INVALID_RESPONSE
            decoded.actions.isEmpty() -> AiNoticeParseStatus.NO_ACTION
            decoded.rejectedCandidateCount > 0 -> AiNoticeParseStatus.PARTIAL_SUCCESS
            else -> AiNoticeParseStatus.SUCCESS
        }
        val safeModel = result.model.takeIf { model ->
            model.isNotBlank() && model.length <= 256 && model.none { it.isISOControl() }
        }
        return AiNoticeParseReport(
            status = status,
            actions = decoded.actions,
            issues = decoded.issues,
            model = safeModel,
            rejectedCandidateCount = decoded.rejectedCandidateCount
        )
    }
}

/** 规则解析器永远先执行；AI 只在已经持有单次 consent-bound parser 时补充，失败/重复/无效均回退到规则结果。 */
class AiEnhancedNoticeParser(
    private val ruleParser: RuleNoticeParser = RuleNoticeParser(),
    private val aiParser: AiNoticeParser? = null
) : NoticeParser {
    override val id: String = "rules-first-ai-enhanced-v1"

    override suspend fun parse(text: ExtractedText, ctx: ParseContext): List<ProposedAction> =
        parseReport(text, ctx).actions

    suspend fun parseReport(text: ExtractedText, ctx: ParseContext): AiEnhancedParseReport {
        val ruleReport = ruleParser.parseReport(text, ctx)
        val aiReport = aiParser?.let { parser ->
            try {
                parser.parseReport(text, ctx)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                AiNoticeParseReport(status = AiNoticeParseStatus.PROVIDER_FAILED)
            }
        }

        val mergedByFingerprint = LinkedHashMap<String, ProposedAction>()
        fun offer(action: ProposedAction): Boolean {
            val fingerprint = runCatching { NoticeFingerprintFactory.fingerprint(ctx.scope, action) }.getOrNull()
                ?: return false
            val before = mergedByFingerprint.size
            mergedByFingerprint.putIfAbsent(fingerprint, action)
            return mergedByFingerprint.size > before
        }

        ruleReport.actions.forEach { offer(it) }
        var aiContributed = 0
        var duplicateAi = 0
        aiReport?.actions?.forEach { action ->
            if (offer(action)) aiContributed += 1 else duplicateAi += 1
        }
        val validated = NoticeProposalValidator.validate(mergedByFingerprint.values.toList(), text, ctx)
        return AiEnhancedParseReport(
            actions = validated.actions,
            ruleIssues = (ruleReport.issues + validated.issues).distinct(),
            aiReport = aiReport,
            aiAttempted = aiReport != null,
            aiContributedCount = aiContributed,
            duplicateAiCandidateCount = duplicateAi,
            fellBackToRules = aiReport == null || aiContributed == 0
        )
    }
}
