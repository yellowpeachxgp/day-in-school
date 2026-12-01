package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.knowledge.R
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaReviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PendingExtractionsBlock(
    state: KnowledgeQaUiState,
    profileLabel: String,
    onAction: (KnowledgeQaUiAction) -> Unit
) {
    val entries = state.visiblePendingExtractions
    if (entries.isEmpty()) return

    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.DefaultCardBorder)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_knowledge_pending_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { heading() }
                )
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.UNVERIFIED,
                    compact = true
                )
            }
            Text(
                text = stringResource(R.string.cis_knowledge_pending_subtitle_format, profileLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.reviewLoading) {
                Text(
                    text = stringResource(R.string.cis_knowledge_pending_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.readablePrimary
                )
            }
            entries.forEach { entry ->
                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${entry.courseName} · 第 ${entry.teachingWeek} 周",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!entry.hasText) {
                            Text(
                                text = stringResource(R.string.cis_knowledge_pending_no_text),
                                style = MaterialTheme.typography.bodySmall,
                                color = XPeachTheme.onWarnContainer
                            )
                        }
                        if (entry.pdf || entry.hasText) {
                            CampusTonalButton(
                                label = stringResource(R.string.cis_knowledge_pending_action_review),
                                enabled = state.canImport,
                                onClick = { onAction(KnowledgeQaUiAction.OpenExtractionReview(entry.id)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExtractionReviewDialog(
    review: KnowledgeQaReviewUi,
    original: ImageBitmap?,
    loadingOriginal: Boolean,
    onAction: (KnowledgeQaUiAction) -> Unit
) {
    val close = { onAction(KnowledgeQaUiAction.CloseExtractionReview(review.id)) }
    val confirmLabel = when {
        review.confirming -> stringResource(R.string.cis_knowledge_review_confirming)
        review.linesByPage.isEmpty() -> stringResource(R.string.cis_knowledge_review_finish_no_text)
        else -> stringResource(R.string.cis_knowledge_review_confirm_and_index)
    }

    XPeachAlertDialog(
        onDismissRequest = { if (!review.confirming) close() },
        title = {
            Text(
                text = stringResource(R.string.cis_knowledge_review_dialog_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = review.material.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${review.material.courseName} · 第 ${review.material.teachingWeek} 周",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(
                        R.string.cis_knowledge_review_progress_format,
                        review.checkedPageCount,
                        review.pageCount
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = XPeachTheme.readablePrimary
                )
                if (review.pageCount > 1) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        CampusTextButton(
                            label = stringResource(R.string.cis_knowledge_review_prev_page),
                            enabled = review.canShowPrevious,
                            onClick = { onAction(KnowledgeQaUiAction.ShowReviewPage(review.id, review.position - 1)) }
                        )
                        CampusTextButton(
                            label = stringResource(R.string.cis_knowledge_review_next_page),
                            enabled = review.canShowNext,
                            onClick = { onAction(KnowledgeQaUiAction.ShowReviewPage(review.id, review.position + 1)) }
                        )
                    }
                }
                key(review.position) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = TouchTargetTokens.StateCardMaxWidth)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Text(
                            text = stringResource(R.string.cis_knowledge_review_original_page_format, review.position + 1),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        when {
                            original != null -> Image(
                                bitmap = original,
                                contentDescription = stringResource(R.string.cis_knowledge_review_original_a11y),
                                modifier = Modifier.fillMaxWidth()
                            )
                            loadingOriginal -> Text(
                                text = stringResource(R.string.cis_knowledge_pending_loading),
                                style = MaterialTheme.typography.bodySmall
                            )
                            else -> Text(
                                text = stringResource(R.string.cis_knowledge_review_original_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            text = stringResource(R.string.cis_knowledge_review_extracted_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (review.lines.isEmpty()) {
                            Text(
                                text = stringResource(R.string.cis_knowledge_review_extracted_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            review.lines.forEach { line ->
                                Text(
                                    text = "${line.index + 1}  ${line.text}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                if (review.position >= review.checkedPageCount) {
                    CampusTonalButton(
                        label = stringResource(R.string.cis_knowledge_review_ack_page),
                        enabled = review.canCheckPage && original != null,
                        onClick = {
                            onAction(KnowledgeQaUiAction.AcknowledgeReviewPage(review.id, review.position))
                        }
                    )
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = confirmLabel,
                enabled = review.canConfirm && original != null,
                onClick = { onAction(KnowledgeQaUiAction.ConfirmExtraction(review.id)) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_knowledge_review_later),
                enabled = !review.confirming,
                onClick = close
            )
        }
    )
}
