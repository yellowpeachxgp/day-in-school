package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.database.InboxProposalEntity
import cn.edu.haut.campus.core.inbox.ChineseRelativeDateResolver
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.NoticeUpdateParser
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.ai.AiNoticeParsePreview
import cn.edu.haut.campus.core.inbox.ai.AiNoticeParseStatus
import cn.edu.haut.campus.core.inbox.ai.AiNoticeParserFactory
import cn.edu.haut.campus.core.inbox.ai.AiNoticePreviewResult
import cn.edu.haut.campus.core.model.SchoolAccountScope
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class InboxAiSource(
    val item: InboxItemEntity,
    val text: ExtractedText,
    val context: ParseContext,
    val proposals: List<InboxProposalEntity>
)

sealed interface InboxAiPreparation {
    class Unavailable(val explanation: String) : InboxAiPreparation

    /** 敏感上下文和请求只在进程内绑定到这次预览，界面只展示脱敏后的出站消息。 */
    class Ready internal constructor(
        internal val owner: InboxAiCoordinator,
        internal val generation: Long,
        internal val source: InboxAiSource,
        internal val prepared: AiNoticeParsePreview
    ) : InboxAiPreparation {
        private val used = AtomicBoolean()
        internal fun claim(): Boolean = used.compareAndSet(false, true)
        fun discard() { used.set(true) }
        val host: String get() = prepared.sendPreview.endpointHost
        val model: String get() = prepared.sendPreview.model
        val messages: List<String> get() = prepared.sendPreview.outboundMessages.map { it.text }
    }
}

/** 只写待核对候选，不持有课表或日程写入器。网络等待期间不持有账号锁或数据库事务。 */
class InboxAiCoordinator internal constructor(
    private val ingest: InboxIngestService,
    private val factory: AiNoticeParserFactory,
    private val issueConsent: (SchoolAccountScope, AiEndpoint, AiSendPreview) -> AiConsentToken
) {
    suspend fun preview(itemId: String, generation: Long): InboxAiPreparation {
        val source = ingest.aiSource(itemId, generation)
            ?: return InboxAiPreparation.Unavailable("请检查原文和学期设置，已处理的通知无需再解析。")
        if (source.context.referenceDate == null &&
            ChineseRelativeDateResolver.requiresReferenceDate(source.text.plainText)
        ) return InboxAiPreparation.Unavailable("请先补充原消息日期并重新解析。")
        // 模型不支持更新已有事项，不能把更正通知解释成新事项。
        if (NoticeUpdateParser.updateEvidence(source.text, source.context) != null) {
            return InboxAiPreparation.Unavailable("更正通知请对照原事项核对变更，AI 不会为它新建事项。")
        }
        return when (val result = factory.preview(source.text, source.context)) {
            is AiNoticePreviewResult.Unavailable -> InboxAiPreparation.Unavailable(result.availability.explanation)
            is AiNoticePreviewResult.Ready -> if (factory.isCurrent(result.preview)) {
                InboxAiPreparation.Ready(this, generation, source, result.preview)
            } else InboxAiPreparation.Unavailable(CHANGED)
        }
    }

    /** 调用点仅限预览页的本次确认。配置、原文、课程目录或候选一旦改变，必须重新预览。 */
    suspend fun sendConfirmed(review: InboxAiPreparation.Ready): String {
        if (review.owner !== this || !review.claim()) return CHANGED
        val source = review.source
        val preview = review.prepared
        if (ingest.aiSource(source.item.id, review.generation) != source || !factory.isCurrent(preview)) return CHANGED
        currentCoroutineContext().ensureActive()
        val consent = issueConsent(source.context.scope, preview.endpoint, preview.sendPreview)
        val parser = factory.parser(preview, consent)
        val report = parser.parseReport(source.text, source.context)
        currentCoroutineContext().ensureActive()
        if (!factory.isCurrent(preview)) return CHANGED
        if (report.actions.isEmpty()) return when (report.status) {
            AiNoticeParseStatus.NO_ACTION -> "AI 没有找到新事项，请继续核对原文和本机候选。"
            else -> "AI 解析未成功，请手动核对原文和本机候选。"
        }
        val added = ingest.mergeAi(source, review.generation, parser.id, report.actions) ?: return CHANGED
        return when {
            added == 0 -> "AI 建议与已有候选重复，已保留原候选。"
            report.rejectedCandidateCount > 0 -> "新增 $added 条 AI 候选，已略过证据不足的建议，请逐条核对。"
            else -> "新增 $added 条 AI 候选，核对并确认后才会写入。"
        }
    }

    suspend fun withdraw(itemId: String, proposalId: String, generation: Long): Boolean =
        ingest.withdrawAi(itemId, proposalId, generation)

    private companion object {
        const val CHANGED = "预览已失效。请重新核对通知和 AI 设置，再生成预览。"
    }
}
