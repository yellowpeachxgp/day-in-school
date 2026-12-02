package cn.edu.haut.campus.feature.settings.ai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import android.content.res.Configuration
import cn.edu.haut.campus.core.ai.AiMessage
import cn.edu.haut.campus.core.ai.AiMessageRole
import cn.edu.haut.campus.core.ai.AiPurpose
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.RedactionKind
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R

private const val MIN_AI_DIALOG_SURFACE_ALPHA = 0.82f

/**
 * 解析 AI 配置与发送预览弹窗表面色：
 * 统一走 [XPeachTheme.dialogSurfaceColor]，同时保证最低不透明度 >= 0.82f，
 * 避免自定义壁纸低透明度下干扰外发摘要与安全确认的可读性。
 */
@Composable
internal fun resolveAiDialogSurfaceColor(): Color {
    val base = XPeachTheme.dialogSurfaceColor
    return if (base.alpha < MIN_AI_DIALOG_SURFACE_ALPHA) {
        base.copy(alpha = MIN_AI_DIALOG_SURFACE_ALPHA)
    } else {
        base
    }
}

/**
 * 弹窗窗口密度/字号透传包装：
 * Android `Dialog` 会创建独立 `AndroidComposeView` 并重设 `LocalDensity`/`LocalConfiguration`；
 * 将宿主环境的 `hostDensity`/`hostConfiguration` 透传进弹窗槽位，确保真实系统大字号与
 * 预览/测试环境（200% fontScale）在弹窗内部完全一致。
 */
@Composable
internal fun AiDialogScaleScope(
    hostDensity: Density,
    hostConfiguration: Configuration,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalDensity provides hostDensity,
        LocalConfiguration provides hostConfiguration,
        content = content
    )
}

/**
 * 发送前预览对话框（D3 强制）：展示脱敏后的完整出站消息、目标 host、模型、
 * 用量上限与脱敏类别计数；「确认发送」按钮触发单次 consent 的签发与原子消费。
 * 对话框从不展示 Key、Authorization 或被脱敏的原始 PII。
 *
 * 当前服务于连通性测试；后续领域功能（收件箱解析等）的发送预览复用同一
 * AiConsentCenter 机制，可在有第二个消费方时抽取到共享模块。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSendPreviewDialog(
    preview: AiSendPreview,
    sending: Boolean,
    onCancel: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hostDensity = LocalDensity.current
    val hostConfiguration = LocalConfiguration.current
    val compactWellPadding = PaddingValues(
        horizontal = SpacingTokens.Lg,
        vertical = SpacingTokens.Sm
    )

    XPeachAlertDialog(
        onDismissRequest = { if (!sending) onCancel() },
        modifier = modifier.fillMaxWidth(),
        containerColor = resolveAiDialogSurfaceColor(),
        title = {
            AiDialogScaleScope(hostDensity, hostConfiguration) {
                Text(
                    text = stringResource(R.string.settings_ai_preview_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
            }
        },
        text = {
            AiDialogScaleScope(hostDensity, hostConfiguration) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .semantics { isTraversalGroup = true },
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    XPeachWell(
                        contentPadding = compactWellPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { traversalIndex = 0f }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.settings_ai_preview_target_model,
                                    preview.endpointHost,
                                    preview.model
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    R.string.settings_ai_preview_metrics,
                                    preview.textChars,
                                    preview.attachmentCount,
                                    preview.maxTokens,
                                    preview.estimatedRequestBytes
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    XPeachWell(
                        containerColor = if (preview.redactions.isNotEmpty()) {
                            XPeachTheme.successContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentPadding = compactWellPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { traversalIndex = 1f }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                        ) {
                            if (preview.redactions.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_ai_preview_redaction_none),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.settings_ai_preview_redaction_hit_header),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = XPeachTheme.onSuccessContainer
                                )
                                preview.redactions.forEach { redaction ->
                                    Text(
                                        text = stringResource(
                                            R.string.settings_ai_preview_redaction_item,
                                            redactionLabel(redaction.kind),
                                            redaction.count
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = XPeachTheme.onSuccessContainer
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { traversalIndex = 2f },
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_ai_preview_outbound_heading),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        preview.outboundMessages.forEachIndexed { index, message ->
                            OutboundMessageCard(
                                index = index,
                                message = message,
                                contentPadding = compactWellPadding
                            )
                        }
                    }

                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { traversalIndex = 3f },
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.settings_ai_preview_purpose_line,
                                purposeLabel(preview.purpose)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (preview.attachmentSha256.isNotEmpty()) {
                            val digestSummary = preview.attachmentSha256.joinToString("、") { it.take(12) }
                            Text(
                                text = stringResource(
                                    R.string.settings_ai_preview_attachment_digest,
                                    preview.attachmentSha256.size,
                                    digestSummary
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            ProvenanceBadge(
                                kind = ProvenanceBadgeKind.ESTIMATED,
                                compact = true,
                                detailHint = stringResource(R.string.settings_ai_preview_estimated_detail)
                            )
                            ProvenanceBadge(
                                kind = ProvenanceBadgeKind.UNVERIFIED,
                                compact = true,
                                detailHint = stringResource(R.string.settings_ai_provenance_byok_detail)
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_ai_preview_one_time_notice),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            AiDialogScaleScope(hostDensity, hostConfiguration) {
                AiAdaptiveDialogActions(
                    confirmLabel = stringResource(
                        if (sending) R.string.settings_ai_preview_sending else R.string.settings_ai_preview_send
                    ),
                    cancelLabel = stringResource(R.string.settings_ai_preview_cancel),
                    confirmEnabled = !sending,
                    cancelEnabled = !sending,
                    onConfirm = onSend,
                    onCancel = onCancel,
                    confirmTag = "ai-preview-send",
                    cancelTag = "ai-preview-cancel",
                    fontScale = hostDensity.fontScale
                )
            }
        }
    )
}

/**
 * 弹窗底部自适应操作栏：
 * - 常规字号下水平右对齐展示次操作与主操作，全部按钮满足 >= 48dp 无障碍触控热区；
 * - 大字号（>= 1.5x，含 200%）下自动切换为全宽纵向堆叠，主确认在上、取消在下，焦点顺序明确。
 */
@Composable
internal fun AiAdaptiveDialogActions(
    confirmLabel: String,
    cancelLabel: String,
    confirmEnabled: Boolean,
    cancelEnabled: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    confirmTag: String,
    cancelTag: String,
    modifier: Modifier = Modifier,
    fontScale: Float = LocalDensity.current.fontScale
) {
    val stackVertically = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    if (stackVertically) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .semantics { isTraversalGroup = true },
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            CampusPrimaryButton(
                label = confirmLabel,
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(confirmTag)
                    .semantics { traversalIndex = 0f }
            )
            CampusOutlinedButton(
                label = cancelLabel,
                onClick = onCancel,
                enabled = cancelEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(cancelTag)
                    .semantics { traversalIndex = 1f }
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .semantics { isTraversalGroup = true },
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CampusTextButton(
                label = cancelLabel,
                onClick = onCancel,
                enabled = cancelEnabled,
                modifier = Modifier
                    .testTag(cancelTag)
                    .semantics { traversalIndex = 1f }
            )
            CampusPrimaryButton(
                label = confirmLabel,
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier
                    .testTag(confirmTag)
                    .semantics { traversalIndex = 0f }
            )
        }
    }
}

@Composable
private fun OutboundMessageCard(
    index: Int,
    message: AiMessage,
    contentPadding: PaddingValues
) {
    XPeachWell(
        contentPadding = contentPadding,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai-preview-message-$index")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = when (message.role) {
                    AiMessageRole.SYSTEM -> stringResource(R.string.settings_ai_role_system)
                    AiMessageRole.USER -> stringResource(R.string.settings_ai_role_user)
                    AiMessageRole.ASSISTANT -> stringResource(R.string.settings_ai_role_assistant)
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = XPeachTheme.readablePrimary
            )
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun purposeLabel(purpose: AiPurpose): String = when (purpose) {
    AiPurpose.INBOX_PARSE -> stringResource(R.string.settings_ai_purpose_inbox_parse)
    AiPurpose.KNOWLEDGE_QA -> stringResource(R.string.settings_ai_purpose_knowledge_qa)
    AiPurpose.QUIZ -> stringResource(R.string.settings_ai_purpose_quiz)
    AiPurpose.CONNECTIVITY_TEST -> stringResource(R.string.settings_ai_purpose_connectivity_test)
}

@Composable
internal fun redactionLabel(kind: RedactionKind): String = when (kind) {
    RedactionKind.STUDENT_ID -> stringResource(R.string.settings_ai_redaction_student_id)
    RedactionKind.PHONE_NUMBER -> stringResource(R.string.settings_ai_redaction_phone)
    RedactionKind.NATIONAL_ID -> stringResource(R.string.settings_ai_redaction_national_id)
    RedactionKind.DORM_ROOM -> stringResource(R.string.settings_ai_redaction_dorm_room)
}
