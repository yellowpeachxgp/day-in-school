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
    val paletteIndex: Int
)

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
 */
internal fun buildInboxHighlightSegments(
    extractedText: String,
    proposals: List<InboxProposalUiModel>,
    focusedProposalId: String? = null
): List<InboxHighlightSegment> {
    if (extractedText.isEmpty() || proposals.isEmpty()) return emptyList()
    val targetProposals = if (focusedProposalId != null) {
        proposals.filter { it.proposalId == focusedProposalId }
    } else {
        proposals
    }
    data class RawAnchor(
        val start: Int,
        val end: Int,
        val span: TextSpan,
        val proposal: InboxProposalUiModel
    )
    val anchors = mutableListOf<RawAnchor>()
    val seenRange = LinkedHashSet<Pair<Int, Int>>()
    targetProposals.forEach { proposal ->
        proposal.sourceSpans.forEach { span ->
            val safeStart = span.startOffset.coerceIn(0, extractedText.length)
            val safeEnd = span.endOffset.coerceIn(0, extractedText.length)
            if (safeEnd > safeStart && seenRange.add(safeStart to safeEnd)) {
                anchors += RawAnchor(safeStart, safeEnd, span, proposal)
            }
        }
    }
    anchors.sortWith(compareBy<RawAnchor> { it.start }.thenBy { it.end })
    return anchors.mapIndexed { idx, anchor ->
        val snippet = extractedText.substring(anchor.start, anchor.end).trim()
        val matchedField = matchFieldForSnippet(snippet, anchor.proposal.fields)
        InboxHighlightSegment(
            number = idx + 1,
            startOffset = anchor.start,
            endOffset = anchor.end,
            snippet = snippet.ifEmpty { extractedText.substring(anchor.start, anchor.end) },
            lineIndex = anchor.span.lineIndex,
            pageIndex = anchor.span.pageIndex,
            proposalId = anchor.proposal.proposalId,
            proposalKindLabel = anchor.proposal.kindLabel,
            matchedFieldKey = matchedField?.key,
            matchedFieldLabel = matchedField?.label,
            paletteIndex = idx
        )
    }
}

private fun matchFieldForSnippet(
    snippet: String,
    fields: List<ApplyPreviewField>
): ApplyPreviewField? {
    val clean = snippet.trim()
    if (clean.isEmpty() || fields.isEmpty()) return null
    fields.firstOrNull { field ->
        val after = field.after.orEmpty()
        val before = field.before.orEmpty()
        (after.isNotBlank() && (after.contains(clean) || clean.contains(after))) ||
            (before.isNotBlank() && (before.contains(clean) || clean.contains(before)))
    }?.let { return it }

    val looksLikePeriod = clean.contains("节")
    if (looksLikePeriod) {
        fields.firstOrNull { it.key.contains("period") || it.label.contains("节次") }?.let { return it }
    }
    val looksLikeTime = clean.contains(":") || clean.contains("点")
    if (looksLikeTime) {
        fields.firstOrNull { it.key.contains("time") || it.key.contains("start") || it.label.contains("时间") }
            ?.let { return it }
    }
    val looksLikeDate = clean.contains("周") || clean.contains("明天") || clean.contains("今天") ||
        clean.contains("月") || clean.contains("日") || Regex("\\d{4}-\\d{2}-\\d{2}").containsMatchIn(clean)
    if (looksLikeDate) {
        fields.firstOrNull { it.key.contains("date") || it.label.contains("日期") || it.label.contains("时间") }
            ?.let { return it }
    }
    val looksLikeRoom = clean.contains("教室") || clean.contains("楼") ||
        Regex("[A-Za-z]\\d{2,4}").containsMatchIn(clean)
    if (looksLikeRoom) {
        fields.firstOrNull {
            it.key.contains("room") || it.key.contains("place") ||
                it.label.contains("教室") || it.label.contains("地点")
        }?.let { return it }
    }
    return null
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
    val totalSpans = remember(detail.proposals) {
        detail.proposals.sumOf { it.sourceSpans.size }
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
            if (detail.proposals.size > 1 && totalSpans > 0) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_inbox_source_filter_all, totalSpans),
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
                        CampusOutlinedButton(
                            label = stringResource(R.string.cis_inbox_source_view_original, original.label),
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
    val fieldLabel = segment.matchedFieldLabel ?: stringResource(R.string.cis_inbox_source_chip_default_field)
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
        locationSuffix.ifBlank { segment.proposalKindLabel }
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
