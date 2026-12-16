package cn.edu.haut.campus.feature.inbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SemanticColorPair
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.feature.inbox.R
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxProposalUiModel

@Immutable
internal data class InboxSegmentProposalLink(
    val proposalId: String,
    val proposalKindLabel: String,
    val matchedFieldKey: String?,
    val matchedFieldLabel: String?
)

@Immutable
internal data class InboxHighlightSegment(
    val number: Int,
    val startOffset: Int,
    val endOffset: Int,
    val snippet: String,
    val lineIndex: Int?,
    val pageIndex: Int?,
    val proposalId: String,
    val proposalKindLabel: String,
    val matchedFieldKey: String?,
    val matchedFieldLabel: String?,
    val paletteIndex: Int,
    val proposalLinks: List<InboxSegmentProposalLink> = listOf(
        InboxSegmentProposalLink(
            proposalId = proposalId,
            proposalKindLabel = proposalKindLabel,
            matchedFieldKey = matchedFieldKey,
            matchedFieldLabel = matchedFieldLabel
        )
    )
) {
    val proposalIds: Set<String>
        get() = proposalLinks.mapTo(LinkedHashSet()) { it.proposalId }

    fun linkForProposal(targetProposalId: String): InboxSegmentProposalLink? =
        proposalLinks.firstOrNull { it.proposalId == targetProposalId }

    fun matchesProposalField(targetProposalId: String, fieldKey: String): Boolean =
        proposalLinks.any { it.proposalId == targetProposalId && it.matchedFieldKey == fieldKey }
}

private val whitespaceRegex = Regex("""\s+""")
private val periodSnippetRegex = Regex(
    """(?:第\s*|(?<!\d))\d{1,2}\s*(?:[-–—~～到至]\s*\d{1,2})?\s*节"""
)
private val periodTokenRegex = Regex(
    """(?:第\s*|(?<!\d))(\d{1,2})\s*(?:[-–—~～到至]\s*(\d{1,2}))?\s*节"""
)
private val timeSnippetRegex = Regex(
    """(?<!\d)(?:[01]?\d|2[0-3])\s*[:：]\s*[0-5]\d(?!\d)|""" +
        """(?:上午|中午|下午|晚上|晚间|傍晚|夜里|早上|早晨|清晨|凌晨|明早|明晚)?\s*(?<!\d)(?:[01]?\d|2[0-3])\s*点(?:\s*(?:半|[0-5]?\d\s*分?))?(?!\d)"""
)
private val clockTokenRegex = Regex(
    """(?<!\d)(?:([01]?\d|2[0-3])\s*[:：]\s*([0-5]\d)(?!\d)|([01]?\d|2[0-3])\s*点(?:\s*(?:([0-9]{1,2})\s*分?|半))?(?!\d))"""
)
private val dateSnippetRegex = Regex(
    """第\s*(?:\d{1,2}|[零〇一二三四五六七八九十两]{1,4})\s*周\s*(?:(?:周|星期|礼拜)\s*)?[一二三四五六日天末1-7]|""" +
        """(?:(?:本|这|[上下]+)\s*(?:个)?\s*)?(?:周|星期|礼拜)\s*(?:(?:周|星期|礼拜)\s*)?[一二三四五六日天末1-7]|""" +
        """今天晚上|大后天|后天|明天|明晚|今晚|今天|""" +
        """(?<!\d)\d{4}\s*[-/.年]\s*\d{1,2}\s*[-/.月]\s*\d{1,2}(?:\s*[日号])?(?!\d)|""" +
        """(?<!\d)\d{1,2}\s*月\s*\d{1,2}\s*[日号]"""
)
private val fullDateTokenRegex = Regex(
    """(?<!\d)(\d{4})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})(?:\s*[日号])?(?!\d)"""
)
private val monthDayDateTokenRegex = Regex(
    """(?<!\d)(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]"""
)
private val roomSnippetRegex = Regex(
    """(?<![A-Za-z0-9])[A-Za-z]{1,3}\d{2,4}[A-Za-z]?(?![A-Za-z0-9])|""" +
        """\d{3,4}\s*教室|""" +
        """(?:\d{1,3}号楼|[\u4E00-\u9FFFA-Za-z0-9]{0,6}(?:楼|栋|馆|区|(?<!讲)座|中心|机房|实验室))\s*\d{2,5}[A-Za-z]?(?![A-Za-z0-9])|""" +
        """(?:[\u4E00-\u9FFFA-Za-z0-9]{1,6}(?:楼|栋|馆|区|中心)|[A-Za-z0-9东南西北主副前后中]座|机房|实验室)$"""
)

private val clockBoundaryChars: Set<Char> =
    setOf('\n', '\r', '。', '！', '？', '；', ';', '!', '?', '，', ',', '、', '：', ':')

private enum class ClockDaypart {
    NONE,
    MORNING,
    NOON,
    AFTERNOON,
    EVENING
}

private val clockDaypartTokens: List<Pair<String, ClockDaypart>> = listOf(
    "今天晚上" to ClockDaypart.EVENING,
    "今晚" to ClockDaypart.EVENING,
    "明晚" to ClockDaypart.EVENING,
    "晚上" to ClockDaypart.EVENING,
    "晚间" to ClockDaypart.EVENING,
    "傍晚" to ClockDaypart.EVENING,
    "夜里" to ClockDaypart.EVENING,
    "下午" to ClockDaypart.AFTERNOON,
    "中午" to ClockDaypart.NOON,
    "上午" to ClockDaypart.MORNING,
    "早上" to ClockDaypart.MORNING,
    "早晨" to ClockDaypart.MORNING,
    "清晨" to ClockDaypart.MORNING,
    "凌晨" to ClockDaypart.MORNING,
    "明早" to ClockDaypart.MORNING,
    "晚" to ClockDaypart.EVENING
)

private data class NormalizedDateToken(
    val year: Int?,
    val month: Int,
    val day: Int
) {
    fun matches(other: NormalizedDateToken): Boolean =
        month == other.month &&
            day == other.day &&
            (year == null || other.year == null || year == other.year)
}

/**
 * 复用 `:core:designsystem` WCAG AA（>= 4.5:1）成对语义色板为原文高亮片段分配颜色。
 */
internal fun inboxHighlightPalette(paletteIndex: Int, isDark: Boolean): SemanticColorPair {
    val slot = ((paletteIndex % 5) + 5) % 5
    return when (slot) {
        0 -> if (isDark) ColorTokens.Provenance.OfficialDark else ColorTokens.Provenance.OfficialLight
        1 -> if (isDark) ColorTokens.Provenance.EstimatedDark else ColorTokens.Provenance.EstimatedLight
        2 -> if (isDark) ColorTokens.Provenance.UserReportedDark else ColorTokens.Provenance.UserReportedLight
        3 -> if (isDark) ColorTokens.Provenance.PredictedDark else ColorTokens.Provenance.PredictedLight
        else -> if (isDark) ColorTokens.Provenance.DerivedDark else ColorTokens.Provenance.DerivedLight
    }
}

/**
 * 从 `detail.extractedText` 与各候选透传的 `sourceSpans` 构建有序、安全裁剪的高亮对照索引。
 * 同一原文区间被多候选共享时保留单个视觉锚点，并完整聚合所有贡献候选及各自匹配字段。
 */
internal fun buildInboxHighlightSegments(
    extractedText: String,
    proposals: List<InboxProposalUiModel>,
    focusedProposalId: String? = null
): List<InboxHighlightSegment> {
    if (extractedText.isEmpty() || proposals.isEmpty()) return emptyList()
    val effectiveFocusedId = focusedProposalId?.takeIf { id ->
        proposals.any { it.proposalId == id }
    }
    val targetProposals = if (effectiveFocusedId != null) {
        proposals.filter { it.proposalId == effectiveFocusedId }
    } else {
        proposals
    }
    data class RawAnchorGroup(
        val start: Int,
        val end: Int,
        var lineIndex: Int?,
        var pageIndex: Int?,
        val proposals: MutableList<InboxProposalUiModel> = mutableListOf(),
        val seenProposalIds: MutableSet<String> = LinkedHashSet()
    )
    val grouped = LinkedHashMap<Pair<Int, Int>, RawAnchorGroup>()
    targetProposals.forEach { proposal ->
        proposal.sourceSpans.forEach { span ->
            val safeStart = span.startOffset.coerceIn(0, extractedText.length)
            val safeEnd = span.endOffset.coerceIn(0, extractedText.length)
            if (safeEnd > safeStart) {
                val rangeKey = safeStart to safeEnd
                val group = grouped.getOrPut(rangeKey) {
                    RawAnchorGroup(
                        start = safeStart,
                        end = safeEnd,
                        lineIndex = span.lineIndex,
                        pageIndex = span.pageIndex
                    )
                }
                if (group.lineIndex == null && span.lineIndex != null) {
                    group.lineIndex = span.lineIndex
                }
                if (group.pageIndex == null && span.pageIndex != null) {
                    group.pageIndex = span.pageIndex
                }
                if (group.seenProposalIds.add(proposal.proposalId)) {
                    group.proposals += proposal
                }
            }
        }
    }
    val anchors = grouped.values.sortedWith(compareBy<RawAnchorGroup> { it.start }.thenBy { it.end })
    return anchors.mapIndexed { idx, anchor ->
        val rawSnippet = extractedText.substring(anchor.start, anchor.end)
        val leadingWhitespace = rawSnippet.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
        val snippet = rawSnippet.trim()
        val displaySnippet = snippet.ifEmpty { rawSnippet }
        val snippetStartOffset = if (snippet.isEmpty()) anchor.start else anchor.start + leadingWhitespace
        val links = anchor.proposals.map { proposal ->
            val matchedField = matchFieldForSnippet(
                snippet = displaySnippet,
                fields = proposal.fields,
                sourceText = extractedText,
                snippetStartOffset = snippetStartOffset
            )
            InboxSegmentProposalLink(
                proposalId = proposal.proposalId,
                proposalKindLabel = proposal.kindLabel,
                matchedFieldKey = matchedField?.key,
                matchedFieldLabel = matchedField?.label
            )
        }
        val primary = links.first()
        InboxHighlightSegment(
            number = idx + 1,
            startOffset = anchor.start,
            endOffset = anchor.end,
            snippet = displaySnippet,
            lineIndex = anchor.lineIndex,
            pageIndex = anchor.pageIndex,
            proposalId = primary.proposalId,
            proposalKindLabel = primary.proposalKindLabel,
            matchedFieldKey = primary.matchedFieldKey,
            matchedFieldLabel = primary.matchedFieldLabel,
            paletteIndex = idx,
            proposalLinks = links
        )
    }
}

private fun nearestClockDaypart(text: String, timeStart: Int): ClockDaypart {
    val anchor = timeStart.coerceIn(0, text.length)
    var segmentStart = 0
    for (i in anchor - 1 downTo 0) {
        if (text[i] in clockBoundaryChars) {
            segmentStart = i + 1
            break
        }
    }
    val prefixStart = maxOf(segmentStart, anchor - 8)
    val prefix = text.substring(prefixStart, anchor)
    var bestKind = ClockDaypart.NONE
    var bestDistance = Int.MAX_VALUE
    var bestLength = -1
    clockDaypartTokens.forEach { (token, kind) ->
        var index = prefix.indexOf(token, startIndex = 0)
        while (index >= 0) {
            val isDeadlineSuperlative = token == "晚" && index > 0 && prefix[index - 1] == '最'
            if (!isDeadlineSuperlative) {
                val end = index + token.length
                val distance = prefix.length - end
                if (distance < bestDistance || (distance == bestDistance && token.length > bestLength)) {
                    bestDistance = distance
                    bestLength = token.length
                    bestKind = kind
                }
            }
            index = prefix.indexOf(token, startIndex = index + token.length)
        }
    }
    return bestKind
}

private fun extractNormalizedClockTokens(
    text: String,
    sourceText: String = text,
    textStartOffset: Int = 0
): Set<String> {
    if (text.isBlank()) return emptySet()
    val tokens = LinkedHashSet<String>()
    clockTokenRegex.findAll(text).forEach { match ->
        val colonHour = match.groupValues[1]
        val colonMinute = match.groupValues[2]
        val chineseHour = match.groupValues[3]
        val chineseMinute = match.groupValues[4]
        val hourRaw = (colonHour.ifEmpty { chineseHour }).toIntOrNull() ?: return@forEach
        val minute = when {
            colonMinute.isNotEmpty() -> colonMinute.toIntOrNull()
            chineseMinute.isNotEmpty() -> chineseMinute.toIntOrNull()
            match.value.contains('半') -> 30
            else -> 0
        } ?: return@forEach
        if (minute !in 0..59) return@forEach
        val absoluteMatchStart = (textStartOffset + match.range.first).coerceIn(0, sourceText.length)
        val daypart = nearestClockDaypart(sourceText, absoluteMatchStart)
        val isPmDaypart = daypart == ClockDaypart.NOON ||
            daypart == ClockDaypart.AFTERNOON ||
            daypart == ClockDaypart.EVENING
        var hour = hourRaw
        if (isPmDaypart && hour in 1..11) {
            hour += 12
        }
        if (hour !in 0..23) return@forEach
        tokens += "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    }
    return tokens
}

private fun extractNormalizedPeriodTokens(text: String): Set<String> {
    if (text.isBlank()) return emptySet()
    val tokens = LinkedHashSet<String>()
    periodTokenRegex.findAll(text).forEach { match ->
        val start = match.groupValues[1].toIntOrNull() ?: return@forEach
        val end = match.groupValues[2].toIntOrNull() ?: start
        if (start in 1..30 && end in start..30) {
            tokens += "$start-$end"
        }
    }
    return tokens
}

private fun extractNormalizedDateTokens(text: String): List<NormalizedDateToken> {
    if (text.isBlank()) return emptyList()
    val tokens = ArrayList<NormalizedDateToken>()
    val coveredRanges = ArrayList<IntRange>()
    fullDateTokenRegex.findAll(text).forEach { match ->
        val year = match.groupValues[1].toIntOrNull() ?: return@forEach
        val month = match.groupValues[2].toIntOrNull() ?: return@forEach
        val day = match.groupValues[3].toIntOrNull() ?: return@forEach
        if (month in 1..12 && day in 1..31) {
            coveredRanges += match.range
            tokens += NormalizedDateToken(year = year, month = month, day = day)
        }
    }
    monthDayDateTokenRegex.findAll(text).forEach { match ->
        val alreadyCovered = coveredRanges.any {
            it.first <= match.range.first && it.last >= match.range.last
        }
        if (alreadyCovered) return@forEach
        val month = match.groupValues[1].toIntOrNull() ?: return@forEach
        val day = match.groupValues[2].toIntOrNull() ?: return@forEach
        if (month in 1..12 && day in 1..31) {
            tokens += NormalizedDateToken(year = null, month = month, day = day)
        }
    }
    return tokens
}

private fun containsWithDigitBoundary(haystack: String, needle: String): Boolean {
    if (haystack.isEmpty() || needle.isEmpty()) return false
    val checkLeadingDigit = needle.first().isDigit()
    val checkTrailingDigit = needle.last().isDigit()
    var index = haystack.indexOf(needle, startIndex = 0)
    while (index >= 0) {
        val leftOk = !checkLeadingDigit || index == 0 || !haystack[index - 1].isDigit()
        val end = index + needle.length
        val rightOk = !checkTrailingDigit || end == haystack.length || !haystack[end].isDigit()
        if (leftOk && rightOk) return true
        index = haystack.indexOf(needle, startIndex = index + 1)
    }
    return false
}

private fun matchFieldForSnippet(
    snippet: String,
    fields: List<ApplyPreviewField>,
    sourceText: String = snippet,
    snippetStartOffset: Int = 0
): ApplyPreviewField? {
    val clean = snippet.trim()
    if (clean.isEmpty() || fields.isEmpty()) return null
    val cleanLeadingWhitespace = snippet.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
    val cleanStartOffset = snippetStartOffset + cleanLeadingWhitespace
    val compactClean = clean.replace(whitespaceRegex, "").replace('：', ':')

    fun matchesFieldValue(value: String?): Boolean {
        val raw = value.orEmpty().trim()
        if (raw.isEmpty()) return false
        if (containsWithDigitBoundary(raw, clean) || containsWithDigitBoundary(clean, raw)) return true
        val compactRaw = raw.replace(whitespaceRegex, "").replace('：', ':')
        return compactRaw.isNotEmpty() &&
            (containsWithDigitBoundary(compactRaw, compactClean) ||
                containsWithDigitBoundary(compactClean, compactRaw))
    }

    fun selectStructuredField(
        predicate: (ApplyPreviewField) -> Boolean,
        valueMatcher: (String?) -> Boolean = ::matchesFieldValue
    ): ApplyPreviewField? {
        val candidates = fields.filter(predicate)
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { field ->
            valueMatcher(field.after) || valueMatcher(field.before)
        } ?: candidates.first()
    }

    if (periodSnippetRegex.containsMatchIn(clean)) {
        val snippetPeriods = extractNormalizedPeriodTokens(clean)
        selectStructuredField(
            predicate = { it.key.contains("period") || it.label.contains("节次") },
            valueMatcher = { fieldValue ->
                snippetPeriods.isNotEmpty() &&
                    extractNormalizedPeriodTokens(fieldValue.orEmpty()).any { it in snippetPeriods }
            }
        )?.let { return it }
    }
    if (timeSnippetRegex.containsMatchIn(clean)) {
        val snippetClocks = extractNormalizedClockTokens(
            text = clean,
            sourceText = sourceText,
            textStartOffset = cleanStartOffset
        )
        selectStructuredField(
            predicate = {
                it.key.contains("time") || it.key.contains("start") || it.key.contains("end") ||
                    it.key.contains("due") || it.label.contains("时间")
            },
            valueMatcher = { fieldValue ->
                snippetClocks.isNotEmpty() &&
                    extractNormalizedClockTokens(fieldValue.orEmpty()).any { it in snippetClocks }
            }
        )?.let { return it }
    }
    if (dateSnippetRegex.containsMatchIn(clean)) {
        val snippetDates = extractNormalizedDateTokens(clean)
        selectStructuredField(
            predicate = {
                it.key.contains("date") || it.key.contains("start") || it.key.contains("due") ||
                    it.label.contains("日期") || it.label.contains("时间")
            },
            valueMatcher = { fieldValue ->
                if (snippetDates.isNotEmpty()) {
                    val fieldDates = extractNormalizedDateTokens(fieldValue.orEmpty())
                    fieldDates.any { fieldDate -> snippetDates.any { it.matches(fieldDate) } }
                } else {
                    matchesFieldValue(fieldValue)
                }
            }
        )?.let { return it }
    }
    val looksLikeRoom = clean.contains("教室") || clean.contains("实验楼") || clean.contains("教学楼") ||
        clean.contains("报告厅") || roomSnippetRegex.containsMatchIn(clean)
    if (looksLikeRoom) {
        selectStructuredField(
            predicate = {
                it.key.contains("room") || it.key.contains("place") ||
                    it.label.contains("教室") || it.label.contains("地点")
            }
        )?.let { return it }
    }

    fields.firstOrNull { field ->
        field.after?.trim() == clean || field.before?.trim() == clean
    }?.let { return it }

    return fields.firstOrNull { field ->
        matchesFieldValue(field.after) || matchesFieldValue(field.before)
    }
}

/**
 * 构建多通道编码的原文对照高亮文本：颜色底纹（>= 4.5:1）+ 下划线 + `[编号]` 锚点标记。
 */
internal fun buildHighlightedSourceText(
    extractedText: String,
    segments: List<InboxHighlightSegment>,
    selectedSegmentNumber: Int?,
    isDark: Boolean
): AnnotatedString {
    if (extractedText.isEmpty() || segments.isEmpty()) return AnnotatedString(extractedText)
    return buildAnnotatedString {
        var cursor = 0
        for (segment in segments) {
            val start = segment.startOffset.coerceIn(cursor, extractedText.length)
            val end = segment.endOffset.coerceIn(start, extractedText.length)
            if (start > cursor) {
                append(extractedText.substring(cursor, start))
            }
            if (end > start) {
                val palette = inboxHighlightPalette(segment.paletteIndex, isDark)
                val isSelected = selectedSegmentNumber == segment.number
                withStyle(
                    SpanStyle(
                        background = if (isSelected) palette.onContainer else palette.container,
                        color = if (isSelected) palette.container else palette.onContainer,
                        fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append("[")
                    append(segment.number.toString())
                    append("]")
                    append(extractedText.substring(start, end))
                }
                cursor = end
            }
        }
        if (cursor < extractedText.length) {
            append(extractedText.substring(cursor))
        }
    }
}

internal fun InboxDetailUiModel.selectedSourceLine(segments: List<InboxHighlightSegment>, selected: Int?) =
    (segments.firstOrNull { it.number == selected } ?: segments.firstOrNull())?.let { segment ->
        sourceLines.firstOrNull { line ->
            line.lineIndex == segment.lineIndex && line.pageIndex == segment.pageIndex &&
                segment.startOffset in line.startOffset until line.endOffset
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InboxSourceHighlightCard(
    detail: InboxDetailUiModel,
    segments: List<InboxHighlightSegment>,
    focusedProposalId: String?,
    selectedSegmentNumber: Int?,
    onSelectFocusedProposal: (String?) -> Unit,
    onSelectSegment: (Int?) -> Unit,
    onOpenOriginal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = XPeachTheme.isDark
    val highlightedText = remember(detail.extractedText, segments, selectedSegmentNumber, isDark) {
        buildHighlightedSourceText(
            extractedText = detail.extractedText,
            segments = segments,
            selectedSegmentNumber = selectedSegmentNumber,
            isDark = isDark
        )
    }
    val allEvidenceCount = remember(detail.extractedText, detail.proposals) {
        buildInboxHighlightSegments(
            extractedText = detail.extractedText,
            proposals = detail.proposals,
            focusedProposalId = null
        ).size
    }
    val emptySourceFallback = stringResource(R.string.cis_inbox_source_empty_text)
    val sourceTextA11y = stringResource(
        R.string.cis_inbox_source_text_a11y,
        segments.size,
        detail.extractedText.ifBlank { emptySourceFallback }
    )
    val localizedIssues = detail.parseIssueKinds.mapNotNull { kind ->
        when (kind) {
            "MISSING_REFERENCE_DATE" -> stringResource(R.string.cis_inbox_issue_missing_ref_date)
            "MISSING_DATE", "DATE_UNRESOLVED" -> stringResource(R.string.cis_inbox_issue_date_unresolved)
            "UPDATE_TARGET_UNRESOLVED" -> stringResource(R.string.cis_inbox_issue_target_unresolved)
            "UPDATE_ALREADY_CURRENT" -> stringResource(R.string.cis_inbox_issue_already_current)
            "COURSE_NOT_MATCHED" -> stringResource(R.string.cis_inbox_issue_course_unmatched)
            "TIME_NOT_FOUND" -> stringResource(R.string.cis_inbox_issue_time_not_found)
            else -> null
        }
    }.distinct()

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inbox_source_highlight_card")
            .semantics { isTraversalGroup = true }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Highlight,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(SizeTokens.IconMd)
                    )
                    Text(
                        text = stringResource(R.string.cis_inbox_source_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.USER_REPORTED,
                    compact = true,
                    detailHint = stringResource(R.string.cis_inbox_source_provenance_hint),
                    modifier = Modifier.testTag("inbox_source_provenance_badge")
                )
            }

            Text(
                text = stringResource(R.string.cis_inbox_source_section_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 多候选时支持按候选过滤高亮范围
            if (detail.proposals.size > 1 && allEvidenceCount > 0) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_inbox_source_filter_all, allEvidenceCount),
                        selected = focusedProposalId == null,
                        onClick = { onSelectFocusedProposal(null) },
                        modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                    )
                    detail.proposals.forEach { proposal ->
                        if (proposal.sourceSpans.isNotEmpty()) {
                            XPeachFilterPill(
                                label = proposal.kindLabel,
                                selected = focusedProposalId == proposal.proposalId,
                                onClick = {
                                    onSelectFocusedProposal(
                                        if (focusedProposalId == proposal.proposalId) null else proposal.proposalId
                                    )
                                },
                                modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                            )
                        }
                    }
                }
            }

            XPeachWell(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inbox_source_text_well")
            ) {
                if (detail.extractedText.isBlank()) {
                    Text(
                        text = emptySourceFallback,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = highlightedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inbox_highlighted_source_text")
                            .semantics { contentDescription = sourceTextA11y }
                    )
                }
            }

            // 原文证据索引芯片（点击与上方高亮联动）
            if (segments.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Text(
                        text = stringResource(R.string.cis_inbox_source_legend_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        segments.forEach { segment ->
                            HighlightLegendChip(
                                segment = segment,
                                isSelected = selectedSegmentNumber == segment.number,
                                onClick = {
                                    onSelectSegment(
                                        if (selectedSegmentNumber == segment.number) null else segment.number
                                    )
                                }
                            )
                        }
                    }
                }
            } else if (detail.proposals.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cis_inbox_source_no_spans),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 原件查看按钮（严格保留 "查看" + original.label 文本）
            if (detail.originals.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    detail.originals.forEach { original ->
                        val icon = when {
                            original.label.contains("PDF", ignoreCase = true) -> Icons.Rounded.PictureAsPdf
                            original.label.contains("图片") -> Icons.Rounded.Image
                            else -> Icons.Rounded.Description
                        }
                        val page = detail.selectedSourceLine(segments, selectedSegmentNumber)?.pageIndex
                        CampusOutlinedButton(
                            label = if (page != null && original.label.contains("PDF")) {
                                stringResource(R.string.cis_inbox_view_evidence_page, page + 1)
                            } else stringResource(R.string.cis_inbox_source_view_original, original.label),
                            leadingIcon = icon,
                            onClick = { onOpenOriginal(original.blobId) },
                            modifier = Modifier.testTag("inbox_open_original_${original.blobId}")
                        )
                    }
                }
            }

            // 解析核对问题提示（高对比度语义容器）
            if (localizedIssues.isNotEmpty()) {
                val issueShape = RoundedCornerShape(RadiusTokens.Well)
                val issueColors = if (isDark) ColorTokens.State.ErrorDark else ColorTokens.State.ErrorLight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(issueShape)
                        .background(issueColors.container)
                        .border(BorderTokens.Subtle, issueColors.border, issueShape)
                        .padding(SpacingTokens.WellPadding)
                        .testTag("inbox_parse_issues_box"),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = issueColors.onContainer,
                            modifier = Modifier.size(SizeTokens.IconSm)
                        )
                        Text(
                            text = stringResource(R.string.cis_inbox_source_issues_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = issueColors.onContainer
                        )
                    }
                    localizedIssues.forEach { issue ->
                        Text(
                            text = issue,
                            style = MaterialTheme.typography.bodySmall,
                            color = issueColors.onContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightLegendChip(
    segment: InboxHighlightSegment,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isDark = XPeachTheme.isDark
    val palette = inboxHighlightPalette(segment.paletteIndex, isDark)
    val distinctFieldLabels = segment.proposalLinks
        .mapNotNull { it.matchedFieldLabel }
        .distinct()
    val fieldLabel = if (distinctFieldLabels.isEmpty()) {
        stringResource(R.string.cis_inbox_source_chip_default_field)
    } else {
        distinctFieldLabels.joinToString(" / ")
    }
    val proposalSummary = segment.proposalLinks
        .map { it.proposalKindLabel }
        .distinct()
        .joinToString(" / ")
        .ifBlank { segment.proposalKindLabel }
    val locationParts = buildList {
        segment.pageIndex?.let { add(stringResource(R.string.cis_inbox_source_chip_page, it + 1)) }
        segment.lineIndex?.let { add(stringResource(R.string.cis_inbox_source_chip_line, it + 1)) }
    }
    val locationSuffix = locationParts.joinToString(" · ")
    val chipTitle = stringResource(R.string.cis_inbox_source_chip_label, segment.number, fieldLabel)
    val selectedStateDesc = stringResource(
        if (isSelected) cn.edu.haut.campus.core.designsystem.R.string.cis_ds_a11y_selected
        else cn.edu.haut.campus.core.designsystem.R.string.cis_ds_a11y_unselected
    )
    val a11yDescription = stringResource(
        R.string.cis_inbox_source_chip_a11y,
        segment.number,
        fieldLabel,
        segment.snippet,
        locationSuffix.ifBlank { proposalSummary }
    )
    val shape = RoundedCornerShape(RadiusTokens.Control)
    val containerColor = if (isSelected) palette.onContainer else palette.container
    val contentColor = if (isSelected) palette.container else palette.onContainer
    val borderWidth = if (isSelected) BorderTokens.Medium else BorderTokens.Strong

    Box(
        modifier = Modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinInteractive,
                minHeight = TouchTargetTokens.MinInteractive
            )
            .clip(shape)
            .background(containerColor)
            .border(borderWidth, palette.border, shape)
            .testTag("inbox_highlight_chip_${segment.number}")
            .semantics(mergeDescendants = true) {
                selected = isSelected
                stateDescription = selectedStateDesc
                contentDescription = a11yDescription
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                horizontal = SpacingTokens.Lg,
                vertical = SpacingTokens.Md
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = chipTitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    textDecoration = TextDecoration.Underline
                )
                if (locationSuffix.isNotEmpty()) {
                    Text(
                        text = locationSuffix,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor
                    )
                }
            }
            Text(
                text = segment.snippet,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
