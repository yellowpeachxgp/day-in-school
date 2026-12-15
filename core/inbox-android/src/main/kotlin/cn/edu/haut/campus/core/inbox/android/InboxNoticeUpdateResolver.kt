package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.NoticeUpdateParser
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.ParseIssue
import cn.edu.haut.campus.core.inbox.ParseIssueKind
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.RuleNoticeParser
import cn.edu.haut.campus.core.inbox.RuleParseReport
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import java.time.LocalDate

/** 从已应用通知或明确的原定时间识别唯一目标；歧义和失效目标保留原件供核对。 */
internal class InboxNoticeUpdateResolver(
    private val store: RoomInboxStore,
    private val personalEvents: RoomPersonalEventStore?,
    private val courses: InboxOccurrenceResolver,
    private val readText: suspend (InboxItemEntity) -> String?
) {
    suspend fun resolve(
        input: ExtractedText,
        context: ParseContext,
        parser: RuleNoticeParser,
        standard: RuleParseReport
    ): RuleParseReport {
        if (standard.issues.any { it.kind == ParseIssueKind.MISSING_REFERENCE_DATE }) return standard
        val evidence = NoticeUpdateParser.updateEvidence(input, context) ?: return standard
        val replacement = evidence.replacement ?: return unresolved()
        val parsed = parser.parseReport(ExtractedText.fromPlainText(replacement), context)
        val action = parsed.actions.singleOrNull() ?: return unresolved()
        val refs = evidence.noticeId?.let { id ->
            store.appliedSources().flatMap { (item, refs) ->
                if (readText(item)?.let(NoticeUpdateParser::noticeIds) == setOf(id)) refs else emptyList()
            }.distinct()
        }
        val sourceSpans = originalSpans(input, replacement, action.sourceSpans)
        val revised = when (action) {
            is ProposedAction.ModifyCourseOccurrence -> {
                val matched = exactActiveCourse(action, refs.orEmpty()) ?: return unresolved()
                action.copy(date = matched.first, expectedOccurrenceId = matched.second, sourceSpans = sourceSpans)
            }
            is ProposedAction.CreateEvent, is ProposedAction.CreateTask -> {
                if (!NoticeUpdateParser.hasSingleNewTime(replacement, context)) return unresolved()
                val events = personalEvents ?: return unresolved()
                val kind = if (action is ProposedAction.CreateTask) TimelineKind.TASK_DUE else TimelineKind.PERSONAL
                val title = evidence.oldTitle ?: when (action) {
                    is ProposedAction.CreateEvent -> action.draft.title
                    is ProposedAction.CreateTask -> action.title
                    else -> error("仅支持日程与待办")
                }
                val candidates = if (refs != null) {
                    refs.filter { it.type == EntityType.PERSONAL_EVENT }.mapNotNull {
                        events.readDraft(TimelineEventId(it.id))
                    }
                } else {
                    val oldStart = evidence.oldStart ?: return unresolved()
                    events.readDraftsStartingAt(oldStart)
                }
                val target = candidates.map { it.draft }.singleOrNull {
                    it.kind == kind && it.status == EventStatus.SCHEDULED &&
                        NoticeUpdateParser.cleanTitle(it.title) == NoticeUpdateParser.cleanTitle(title) &&
                        (evidence.oldStart == null || it.start == evidence.oldStart)
                } ?: return unresolved()
                val event = action as? ProposedAction.CreateEvent
                val start = event?.draft?.start ?: (action as? ProposedAction.CreateTask)?.due
                InboxEventUpdate.propose(target, action, start, event?.draft?.placeText)?.copy(sourceSpans = sourceSpans)
                    ?: return RuleParseReport(emptyList(), listOf(ParseIssue(
                        ParseIssueKind.UPDATE_ALREADY_CURRENT, "已有事项的时间与地点已一致"
                    )))
            }
            is ProposedAction.UpdateExisting -> return unresolved()
        }
        return RuleParseReport(listOf(revised), emptyList())
    }

    /** 解析用的新正文可能已去掉编号、更新标题或原定时间。只定位能唯一回查的片段。 */
    private fun originalSpans(input: ExtractedText, replacement: String, spans: List<TextSpan>): List<TextSpan> {
        val text = input.plainText
        val offset = text.indexOf(replacement)
        if (offset >= 0 && offset == text.lastIndexOf(replacement)) {
            return spans.map { input.span(offset + it.startOffset, offset + it.endOffset) }
        }
        val unique = spans.mapNotNull { span ->
            val fragment = replacement.substring(span.startOffset, span.endOffset)
            val start = text.indexOf(fragment)
            if (start < 0 || start != text.lastIndexOf(fragment)) null
            else input.span(start, start + fragment.length)
        }
        // 重新拼接的片段若均有歧义，保留文档级出处，不猜测某一页。
        return unique.ifEmpty { listOf(TextSpan(0, text.length)) }
    }

    private suspend fun exactActiveCourse(
        action: ProposedAction.ModifyCourseOccurrence,
        refs: List<EntityRef>
    ): Pair<LocalDate, String>? {
        val data = courses.read()
        return refs.filter { it.type == EntityType.COURSE_OCCURRENCE }.mapNotNull { ref ->
            val date = runCatching { LocalDate.parse(ref.id.take(10)) }.getOrNull() ?: return@mapNotNull null
            courses.activeOn(data, date).singleOrNull {
                it.occurrenceId == ref.id && it.courseId == action.courseRef.id
            }?.let { date to it.occurrenceId }
        }.singleOrNull()
    }

    private fun unresolved() = RuleParseReport(emptyList(), listOf(ParseIssue(
        ParseIssueKind.UPDATE_TARGET_UNRESOLVED, "无法确定唯一的原事项，请核对通知编号和原定时间"
    )))
}
