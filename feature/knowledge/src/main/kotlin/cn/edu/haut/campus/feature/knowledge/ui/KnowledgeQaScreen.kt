package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.knowledge.R
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaAnswerUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaEvidenceUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPreviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState

@Composable
internal fun KnowledgeQaUiState.toCampusViewState(
    onAction: (KnowledgeQaUiAction) -> Unit
): CampusViewState = when (status) {
    KnowledgeQaStatus.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.cis_knowledge_qa_loading_title),
        description = stringResource(R.string.cis_knowledge_qa_loading_desc)
    )
    KnowledgeQaStatus.EMPTY -> CampusViewState.Empty(
        title = stringResource(R.string.cis_knowledge_qa_empty_title),
        description = stringResource(R.string.cis_knowledge_qa_empty_desc),
        primaryAction = if (canImport) {
            CampusStateAction(
                label = stringResource(R.string.cis_knowledge_qa_action_import_course),
                onClick = { onAction(KnowledgeQaUiAction.ImportClicked) }
            )
        } else {
            null
        }
    )
    KnowledgeQaStatus.CONTENT -> CampusViewState.Content
    KnowledgeQaStatus.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.cis_knowledge_qa_partial_title),
        description = stringResource(R.string.cis_knowledge_qa_partial_desc),
        provenanceKind = ProvenanceBadgeKind.UNVERIFIED
    )
    KnowledgeQaStatus.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.cis_knowledge_qa_stale_title),
        description = stringResource(R.string.cis_knowledge_qa_stale_desc)
    )
    KnowledgeQaStatus.ERROR_RETRYABLE -> CampusViewState.Error(
        title = stringResource(R.string.cis_knowledge_qa_error_retryable_title),
        description = errorMessage ?: stringResource(R.string.cis_knowledge_qa_error_retryable_title),
        retryable = true,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_knowledge_space_action_retry),
            onClick = { onAction(KnowledgeQaUiAction.RetryClicked) }
        )
    )
    KnowledgeQaStatus.ERROR_TERMINAL -> CampusViewState.Error(
        title = stringResource(R.string.cis_knowledge_qa_error_terminal_title),
        description = errorMessage ?: stringResource(R.string.cis_knowledge_qa_error_terminal_title),
        retryable = false
    )
    KnowledgeQaStatus.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.cis_knowledge_qa_permission_title),
        description = stringResource(R.string.cis_knowledge_qa_permission_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_knowledge_qa_permission_action),
            onClick = { onAction(KnowledgeQaUiAction.ImportClicked) }
        )
    )
    KnowledgeQaStatus.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.cis_knowledge_qa_login_title),
        description = stringResource(R.string.cis_knowledge_qa_login_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_knowledge_qa_login_action),
            onClick = { onAction(KnowledgeQaUiAction.LoginRequested) }
        )
    )
    KnowledgeQaStatus.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.cis_knowledge_qa_offline_title),
        description = errorMessage ?: stringResource(R.string.cis_knowledge_qa_offline_desc),
        hasCachedContent = true
    )
    KnowledgeQaStatus.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.cis_knowledge_qa_unsupported_title),
        description = stringResource(R.string.cis_knowledge_qa_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED
    )
}

/** 课程资料问答页面：先完整预览出站内容，再凭用户当次点击发送，严格区分原文引文与模型补充。 */
@Composable
fun KnowledgeQaScreen(
    state: KnowledgeQaUiState,
    onAction: (KnowledgeQaUiAction) -> Unit,
    onBack: () -> Unit,
    profileLabel: String = "当前身份",
    onOpenSource: ((KnowledgeQaEvidenceUi) -> Unit)? = null,
    onStudy: (() -> Unit)? = null,
    questionScroll: ScrollState = rememberScrollState()
) {
    val resolvedViewState = state.toCampusViewState(onAction)
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .navigationBarsPadding()
            .imePadding()
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_knowledge_qa_title),
            subtitle = stringResource(R.string.cis_knowledge_qa_subtitle),
            badgeText = if (isLargeFont) null else stringResource(R.string.cis_knowledge_qa_badge),
            navigationIcon = {
                QaBackIconButton(onClick = onBack)
            },
            actions = {
                if (state.courses.isNotEmpty()) {
                    CampusTextButton(
                        label = stringResource(R.string.cis_knowledge_qa_action_import),
                        enabled = state.canImport,
                        onClick = { onAction(KnowledgeQaUiAction.ImportClicked) }
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(questionScroll)
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            if (onStudy != null) {
                CampusOutlinedButton(label = "课程空间 · 资料与复习", enabled = state.canImport, onClick = onStudy)
            }
            if (state.importing) {
                QaNoticeBanner(text = stringResource(R.string.cis_knowledge_qa_importing_notice))
            }
            state.notice?.let { QaNoticeBanner(text = it) }
            PendingExtractionsBlock(state = state, profileLabel = profileLabel, onAction = onAction)

            CampusStateContainer(
                state = resolvedViewState,
                modifier = Modifier.fillMaxWidth(),
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = true
            ) {
                KnowledgeQaContent(state = state, onAction = onAction, onOpenSource = onOpenSource)
            }

            Text(
                text = stringResource(R.string.cis_knowledge_qa_privacy_boundary),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = SpacingTokens.Lg)
            )
        }
    }
}

@Composable
private fun QaBackIconButton(onClick: () -> Unit) {
    val backLabel = stringResource(R.string.cis_knowledge_qa_action_back)
    val isDark = XPeachTheme.isDark
    val shape = RoundedCornerShape(RadiusTokens.IconButton)
    val bgColor = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
    Box(
        modifier = Modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinTouchTarget,
                minHeight = TouchTargetTokens.MinTouchTarget
            )
            .clip(shape)
            .semantics(mergeDescendants = true) {
                contentDescription = backLabel
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(TouchTargetTokens.TopBarIconButtonSize)
                .clip(shape)
                .background(bgColor)
                .border(BorderTokens.Hairline, borderColor, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(TouchTargetTokens.IconRegular)
            )
        }
    }
}

@Composable
private fun KnowledgeQaContent(
    onOpenSource: ((KnowledgeQaEvidenceUi) -> Unit)?,
    state: KnowledgeQaUiState,
    onAction: (KnowledgeQaUiAction) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        ByokStatusCard(state = state)
        CourseSelector(state = state, onAction = onAction)
        OutlinedTextField(
            value = state.question,
            onValueChange = { onAction(KnowledgeQaUiAction.QuestionChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_knowledge_qa_question_label)) },
            placeholder = { Text(stringResource(R.string.cis_knowledge_qa_question_placeholder)) },
            minLines = 3,
            maxLines = 6,
            enabled = !state.preparing && !state.sending
        )

        if (state.preparing) {
            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    if (XPeachTheme.reducedMotion) {
                        CircularProgressIndicator(
                            progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                            strokeWidth = BorderTokens.Medium,
                            modifier = Modifier.size(TouchTargetTokens.CompactLoadingIndicatorSize)
                        )
                    } else {
                        CircularProgressIndicator(
                            strokeWidth = BorderTokens.Medium,
                            modifier = Modifier.size(TouchTargetTokens.CompactLoadingIndicatorSize)
                        )
                    }
                    Text(
                        text = stringResource(R.string.cis_knowledge_qa_preparing),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_knowledge_qa_prepare_preview),
                enabled = state.canPrepare,
                onClick = { onAction(KnowledgeQaUiAction.PreparePreviewClicked) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (!state.byokConfigured || !state.byokEnabled) {
            Text(
                text = stringResource(R.string.cis_knowledge_qa_byok_unavailable_hint),
                style = MaterialTheme.typography.bodySmall,
                color = XPeachTheme.onWarnContainer
            )
        }

        state.preview?.let { preview ->
            QaPreviewBlock(
                preview = preview,
                evidence = state.previewEvidence,
                onOpenSource = onOpenSource,
                sending = state.sending,
                onAction = onAction
            )
        }

        state.answer?.let { answer ->
            QaAnswerBlock(answer = answer, onOpenSource = onOpenSource)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ByokStatusCard(state: KnowledgeQaUiState) {
    val badgeText = when {
        state.byokConfigured && state.byokEnabled -> stringResource(R.string.cis_knowledge_qa_byok_enabled)
        state.byokConfigured -> stringResource(R.string.cis_knowledge_qa_byok_disabled)
        else -> stringResource(R.string.cis_knowledge_qa_byok_unconfigured)
    }
    val statusBody = when {
        state.byokConfigured && state.byokEnabled -> stringResource(
            R.string.cis_knowledge_qa_byok_enabled_desc,
            state.endpointHost ?: stringResource(R.string.cis_knowledge_qa_byok_default_endpoint)
        )
        state.byokConfigured -> stringResource(R.string.cis_knowledge_qa_byok_disabled_desc)
        else -> stringResource(R.string.cis_knowledge_qa_byok_unconfigured_desc)
    }

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(TouchTargetTokens.IconMd)
                    )
                    Text(
                        text = stringResource(R.string.cis_knowledge_qa_byok_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                XPeachStatusBadge(
                    text = badgeText,
                    containerColor = if (state.byokConfigured && state.byokEnabled) {
                        XPeachTheme.successContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (state.byokConfigured && state.byokEnabled) {
                        XPeachTheme.onSuccessContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Text(
                text = statusBody,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CourseSelector(
    state: KnowledgeQaUiState,
    onAction: (KnowledgeQaUiAction) -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        XPeachFilterPill(
            label = stringResource(R.string.cis_knowledge_qa_course_all),
            selected = state.selectedCourseId == null,
            onClick = { onAction(KnowledgeQaUiAction.CourseSelected(null)) },
            modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
        )
        state.courses.forEach { course ->
            XPeachFilterPill(
                label = course.label,
                selected = state.selectedCourseId == course.id && state.selectedTermId == course.termId,
                onClick = { onAction(KnowledgeQaUiAction.CourseSelected(course.id, course.termId)) },
                modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QaPreviewBlock(
    preview: KnowledgeQaPreviewUi,
    evidence: List<KnowledgeQaEvidenceUi>,
    sending: Boolean,
    onAction: (KnowledgeQaUiAction) -> Unit,
    onOpenSource: ((KnowledgeQaEvidenceUi) -> Unit)? = null
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("knowledge_qa_send_preview_card"),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = AlphaTokens.DefaultCardBorder)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_knowledge_qa_preview_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { heading() }
                )
                XPeachStatusBadge(
                    text = stringResource(R.string.cis_knowledge_qa_preview_single_consent_badge),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary
                )
            }

            Text(
                text = stringResource(
                    R.string.cis_knowledge_qa_preview_meta_format,
                    preview.endpointHost,
                    preview.model,
                    preview.textChars
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            preview.redactionSummary?.let { summary ->
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = XPeachTheme.warnContainer
                ) {
                    Text(
                        text = stringResource(R.string.cis_knowledge_qa_preview_redaction_format, summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = XPeachTheme.onWarnContainer
                    )
                }
            }

            if (evidence.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cis_knowledge_qa_preview_evidence_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                evidence.forEach { item ->
                    EvidenceSummaryRow(item = item)
                    if (onOpenSource != null && (item.lineIndex == null || item.needsConfirmation)) {
                        Text("没有已核对的原文行，当前摘录仅供参考。", style = MaterialTheme.typography.bodySmall)
                    } else if (onOpenSource != null) {
                        CampusTextButton(label = "核对原文 · " + item.locationLabel, enabled = !sending,
                            onClick = { onOpenSource(item) })
                    }
                }
            }

            Text(
                text = stringResource(R.string.cis_knowledge_qa_preview_outbound_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = TouchTargetTokens.DialogMinWidth)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                preview.messages.forEach { message ->
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = XPeachTheme.elevatedWellColor
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                            Text(
                                text = message.roleLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = XPeachTheme.readablePrimary
                            )
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    CampusPrimaryButton(
                        label = stringResource(
                            if (sending) R.string.cis_knowledge_qa_preview_sending else R.string.cis_knowledge_qa_preview_send_once
                        ),
                        enabled = !sending,
                        onClick = { onAction(KnowledgeQaUiAction.SendWithConsentClicked(preview.id)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("knowledge_qa_send_once_button")
                    )
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_knowledge_qa_preview_cancel),
                        enabled = !sending,
                        onClick = { onAction(KnowledgeQaUiAction.CancelPreviewClicked(preview.id)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                ) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_knowledge_qa_preview_cancel),
                        enabled = !sending,
                        onClick = { onAction(KnowledgeQaUiAction.CancelPreviewClicked(preview.id)) },
                        modifier = Modifier.weight(1f)
                    )
                    CampusPrimaryButton(
                        label = stringResource(
                            if (sending) R.string.cis_knowledge_qa_preview_sending else R.string.cis_knowledge_qa_preview_send_once
                        ),
                        enabled = !sending,
                        onClick = { onAction(KnowledgeQaUiAction.SendWithConsentClicked(preview.id)) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("knowledge_qa_send_once_button")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EvidenceSummaryRow(item: KnowledgeQaEvidenceUi) {
    XPeachWell(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = "${item.id} · ${item.title}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                XPeachStatusBadge(
                    text = item.locationLabel,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = item.courseName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (item.needsConfirmation) {
                Text(
                    text = stringResource(R.string.cis_knowledge_qa_preview_evidence_unconfirmed),
                    style = MaterialTheme.typography.labelSmall,
                    color = XPeachTheme.onWarnContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QaAnswerBlock(answer: KnowledgeQaAnswerUi, onOpenSource: ((KnowledgeQaEvidenceUi) -> Unit)? = null) {
    var openedSource by remember(answer) { mutableStateOf<KnowledgeQaEvidenceUi?>(null) }
    val sources = answer.evidence.associateBy { it.id }
    val isDark = XPeachTheme.isDark

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_knowledge_qa_answer_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { heading() }
                )
                XPeachStatusBadge(
                    text = answer.modelLabel,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            if (answer.insufficientEvidence || answer.parseDegraded) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = XPeachTheme.warnContainer
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        if (answer.insufficientEvidence) {
                            Text(
                                text = if (answer.evidence.isEmpty()) "本次回答没有可核对的资料出处，以下内容仅为模型补充。"
                                else stringResource(R.string.cis_knowledge_qa_answer_insufficient),
                                style = MaterialTheme.typography.bodySmall,
                                color = XPeachTheme.onWarnContainer
                            )
                        }
                        if (answer.parseDegraded) {
                            Text(
                                text = stringResource(R.string.cis_knowledge_qa_answer_parse_degraded),
                                style = MaterialTheme.typography.bodySmall,
                                color = XPeachTheme.onWarnContainer
                            )
                        }
                    }
                }
            }

            answer.segments.forEachIndexed { index, segment ->
                val isSupplement = segment.isModelSupplement
                val pair = if (isSupplement) {
                    if (isDark) ColorTokens.Provenance.PredictedDark else ColorTokens.Provenance.PredictedLight
                } else {
                    if (isDark) ColorTokens.Provenance.UserReportedDark else ColorTokens.Provenance.UserReportedLight
                }

                XPeachWell(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(
                            if (isSupplement) {
                                "qa_segment_supplement_$index"
                            } else {
                                "qa_segment_quote_$index"
                            }
                        ),
                    containerColor = pair.container,
                    borderColor = pair.border
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            if (isSupplement) {
                                ProvenanceBadge(
                                    kind = ProvenanceBadgeKind.PREDICTED,
                                    compact = true,
                                    customLabel = segment.kindLabel,
                                    detailHint = stringResource(R.string.cis_knowledge_qa_supplement_detail_hint)
                                )
                                ProvenanceBadge(
                                    kind = ProvenanceBadgeKind.UNVERIFIED,
                                    compact = true
                                )
                            } else {
                                ProvenanceBadge(
                                    kind = ProvenanceBadgeKind.USER_REPORTED,
                                    compact = true,
                                    customLabel = segment.kindLabel,
                                    detailHint = stringResource(R.string.cis_knowledge_qa_quote_detail_hint)
                                )
                                ProvenanceBadge(
                                    kind = ProvenanceBadgeKind.USER_REPORTED,
                                    compact = true,
                                    customLabel = stringResource(R.string.cis_knowledge_qa_quote_citation_badge)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            Icon(
                                imageVector = if (isSupplement) Icons.Rounded.AutoAwesome else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = pair.onContainer,
                                modifier = Modifier.size(TouchTargetTokens.IconMd)
                            )
                            Text(
                                text = segment.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        segment.citationIds.mapNotNull(sources::get).forEach { source ->
                            CampusTextButton(
                                label = "${source.id} · ${source.title} · ${source.locationLabel}",
                                contentDescription = stringResource(
                                    R.string.cis_knowledge_qa_a11y_open_source,
                                    source.title,
                                    source.locationLabel
                                ),
                                onClick = { if (onOpenSource == null) openedSource = source else onOpenSource(source) }
                            )
                        }
                    }
                }
            }
        }
    }

    openedSource?.let { source ->
        XPeachAlertDialog(
            onDismissRequest = { openedSource = null },
            title = {
                Text(
                    text = source.title,
                    modifier = Modifier.semantics { heading() }
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = TouchTargetTokens.StateCardMaxWidth)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    ProvenanceBadge(
                        kind = if (source.needsConfirmation) {
                            ProvenanceBadgeKind.UNVERIFIED
                        } else {
                            ProvenanceBadgeKind.USER_REPORTED
                        },
                        compact = true
                    )
                    Text(
                        text = source.locationLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = XPeachTheme.readablePrimary
                    )
                    Text(
                        text = source.excerpt,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                CampusPrimaryButton(
                    label = stringResource(R.string.cis_knowledge_qa_source_dialog_close),
                    onClick = { openedSource = null }
                )
            }
        )
    }
}

@Composable
private fun QaNoticeBanner(text: String) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = AlphaTokens.DefaultCardBorder)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
