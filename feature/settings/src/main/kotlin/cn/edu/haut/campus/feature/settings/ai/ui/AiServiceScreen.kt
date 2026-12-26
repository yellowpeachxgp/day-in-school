package cn.edu.haut.campus.feature.settings.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import cn.edu.haut.campus.core.designsystem.XPeachSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.ai.state.AiConnectivityStage
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiAction
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiState
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * BYOK AI 服务配置页（D3 隐私边界 + N-01 设计系统）：
 * 本 composable 保持纯渲染：Key 只存在于配置弹窗局部 [SecureKeyInput] 的可清零缓冲区，
 * consent token 只存在于 ViewModel 的 confirm 调用栈中，二者都不进入本状态树。
 */
@Composable
fun AiServiceScreenContent(
    state: AiServiceUiState,
    onBack: () -> Unit,
    actions: AiServiceUiAction,
    modifier: Modifier = Modifier
) {
    val viewState = resolveAiCampusViewState(state = state, onBack = onBack, actions = actions)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
    ) {
        XPeachTopBar(
            title = stringResource(R.string.settings_ai_topbar_title),
            subtitle = stringResource(R.string.settings_ai_topbar_subtitle),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.settings_ai_topbar_back_cd),
                    onClick = onBack,
                    modifier = Modifier
                        .sizeIn(
                            minWidth = TouchTargetTokens.MinTouchTarget,
                            minHeight = TouchTargetTokens.MinTouchTarget
                        )
                        .testTag("ai-back-button")
                )
            }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(
                    start = SpacingTokens.PageHorizontal,
                    top = SpacingTokens.SectionGap,
                    end = SpacingTokens.PageHorizontal,
                    bottom = SpacingTokens.Xl
                ),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            state.statusMessage?.let { message ->
                XPeachFeedbackBanner(
                    message = message,
                    tone = resolveStatusBannerTone(message),
                    modifier = Modifier.testTag("ai-status-message")
                )
            }

            CampusStateContainer(
                state = viewState,
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = state.endpointHost != null
            ) {
                AiServiceConfiguredBody(state = state, actions = actions)
            }
        }
    }

    if (state.editorVisible) {
        AiConfigurationDialog(state = state, actions = actions)
    }
    if (state.confirmClearVisible) {
        AiClearConfirmationDialog(actions = actions)
    }
    val preview = state.connectivity.preview
    if (preview != null && state.connectivity.stage in setOf(AiConnectivityStage.PREVIEW_READY, AiConnectivityStage.SENDING)) {
        AiSendPreviewDialog(
            preview = preview,
            sending = state.connectivity.stage == AiConnectivityStage.SENDING,
            onCancel = actions::cancelConnectivityTest,
            onSend = { actions.confirmConnectivitySend(preview) }
        )
    }
}

@Composable
private fun AiServiceConfiguredBody(
    state: AiServiceUiState,
    actions: AiServiceUiAction
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        AiPrivacyBoundaryCard()
        AiProviderConfigCard(state = state, actions = actions)
        AiConnectivityCard(state = state, actions = actions)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiPrivacyBoundaryCard() {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            XPeachSectionHeader(
                title = stringResource(R.string.settings_ai_privacy_title),
                subtitle = stringResource(R.string.settings_ai_privacy_subtitle)
            )
            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(TouchTargetTokens.IconLg)
                    )
                    Text(
                        text = stringResource(R.string.settings_ai_privacy_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachStatusBadge(
                    text = stringResource(R.string.settings_ai_privacy_tag_keystore),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary
                )
                XPeachStatusBadge(
                    text = stringResource(R.string.settings_ai_privacy_tag_profile),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                XPeachStatusBadge(
                    text = stringResource(R.string.settings_ai_privacy_tag_no_backup),
                    containerColor = XPeachTheme.successContainer,
                    contentColor = XPeachTheme.onSuccessContainer
                )
                XPeachStatusBadge(
                    text = stringResource(R.string.settings_ai_privacy_tag_preview_first),
                    containerColor = XPeachTheme.warnContainer,
                    contentColor = XPeachTheme.onWarnContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiProviderConfigCard(
    state: AiServiceUiState,
    actions: AiServiceUiAction
) {
    val switchEnabled = state.keyStatus == AiKeyStatus.CONFIGURED
    val switchStateDesc = stringResource(
        if (state.enabled) R.string.settings_ai_switch_on_desc else R.string.settings_ai_switch_off_desc
    )
    val keyStatusLabel = keyStatusText(state.keyStatus) + stringResource(
        if (state.enabled) R.string.settings_ai_status_enabled_suffix
        else R.string.settings_ai_status_disabled_suffix
    )
    val stackButtons = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                    .clip(RoundedCornerShape(RadiusTokens.Control))
                    .toggleable(
                        value = state.enabled,
                        enabled = switchEnabled,
                        role = Role.Switch,
                        onValueChange = actions::setEnabled
                    )
                    .semantics(mergeDescendants = true) {}
                    .padding(vertical = SpacingTokens.Xs)
                    .testTag("ai-enabled-switch"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                ) {
                    Text(
                        text = stringResource(R.string.settings_ai_byok_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = switchStateDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = null,
                    enabled = switchEnabled,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                val (statusBg, statusFg) = when {
                    state.keyStatus == AiKeyStatus.INVALID ->
                        XPeachTheme.dangerContainer to XPeachTheme.onDangerContainer
                    state.keyStatus == AiKeyStatus.CONFIGURED && state.enabled ->
                        XPeachTheme.successContainer to XPeachTheme.onSuccessContainer
                    else ->
                        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                }
                XPeachStatusBadge(
                    text = keyStatusLabel,
                    containerColor = statusBg,
                    contentColor = statusFg,
                    modifier = Modifier.testTag("ai-key-status")
                )
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.UNVERIFIED,
                    compact = true,
                    detailHint = stringResource(R.string.settings_ai_provenance_byok_detail)
                )
            }

            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    if (state.endpointHost == null) {
                        Text(
                            text = stringResource(R.string.settings_ai_unconfigured_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.settings_ai_meta_endpoint, state.endpointHost),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_ai_meta_base_url, state.endpointBaseUrl.orEmpty()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                R.string.settings_ai_meta_model_vision,
                                state.model.orEmpty(),
                                stringResource(
                                    if (state.supportsVision) R.string.settings_ai_vision_supported
                                    else R.string.settings_ai_vision_undeclared
                                )
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val editorLabel = stringResource(
                if (state.endpointHost == null) R.string.settings_ai_action_configure_provider
                else R.string.settings_ai_action_update_config
            )
            val clearLabel = stringResource(R.string.settings_ai_action_clear_key)
            if (stackButtons) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    CampusTonalButton(
                        label = editorLabel,
                        onClick = actions::openEditor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai-open-editor")
                    )
                    CampusOutlinedButton(
                        label = clearLabel,
                        onClick = actions::openClearConfirmation,
                        enabled = state.keyStatus != AiKeyStatus.NONE,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai-open-clear")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    CampusTonalButton(
                        label = editorLabel,
                        onClick = actions::openEditor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai-open-editor")
                    )
                    CampusOutlinedButton(
                        label = clearLabel,
                        onClick = actions::openClearConfirmation,
                        enabled = state.keyStatus != AiKeyStatus.NONE,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai-open-clear")
                    )
                }
            }
        }
    }
}

@Composable
private fun AiConnectivityCard(state: AiServiceUiState, actions: AiServiceUiAction) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            XPeachSectionHeader(
                title = stringResource(R.string.settings_ai_connectivity_title),
                subtitle = stringResource(R.string.settings_ai_connectivity_subtitle)
            )
            Text(
                text = stringResource(R.string.settings_ai_connectivity_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            CampusPrimaryButton(
                label = stringResource(
                    when (state.connectivity.stage) {
                        AiConnectivityStage.PREPARING -> R.string.settings_ai_connectivity_preparing
                        AiConnectivityStage.SENDING -> R.string.settings_ai_connectivity_sending
                        else -> R.string.settings_ai_connectivity_start
                    }
                ),
                onClick = actions::startConnectivityTest,
                enabled = state.enabled &&
                    state.keyStatus == AiKeyStatus.CONFIGURED &&
                    state.matrix.status != SettingsUiMatrix.Status.OFFLINE &&
                    state.connectivity.stage != AiConnectivityStage.PREPARING &&
                    state.connectivity.stage != AiConnectivityStage.SENDING,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai-connectivity-start")
            )

            val hasUsage = state.connectivity.usage?.let {
                it.promptTokens != null || it.completionTokens != null
            } == true
            if (state.connectivity.resultSummary != null || hasUsage) {
                XPeachWell(
                    containerColor = XPeachTheme.successContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        state.connectivity.resultSummary?.let { summary ->
                            Text(
                                text = summary,
                                color = XPeachTheme.onSuccessContainer,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.testTag("ai-connectivity-result")
                            )
                        }
                        state.connectivity.usage?.let { usage ->
                            if (usage.promptTokens != null || usage.completionTokens != null) {
                                Text(
                                    text = stringResource(
                                        R.string.settings_ai_connectivity_usage,
                                        usage.promptTokens?.toString() ?: "-",
                                        usage.completionTokens?.toString() ?: "-",
                                        usage.totalTokens?.toString() ?: "-"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = XPeachTheme.onSuccessContainer,
                                    modifier = Modifier.testTag("ai-connectivity-usage")
                                )
                            }
                        }
                    }
                }
            }

            state.connectivity.errorMessage?.let { errorMsg ->
                val suffix = if (state.connectivity.errorRetryable) {
                    stringResource(R.string.settings_ai_connectivity_retryable_suffix)
                } else {
                    ""
                }
                XPeachWell(
                    containerColor = XPeachTheme.dangerContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMsg + suffix,
                        color = XPeachTheme.onDangerContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("ai-connectivity-error")
                    )
                }
            }
        }
    }
}

@Composable
private fun resolveAiCampusViewState(
    state: AiServiceUiState,
    onBack: () -> Unit,
    actions: AiServiceUiAction
): CampusViewState = when (state.matrix.status) {
    SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.settings_ai_state_loading_title),
        description = stringResource(R.string.settings_ai_state_loading_desc)
    )
    SettingsUiMatrix.Status.EMPTY -> if (state.keyStatus == AiKeyStatus.INVALID) {
        CampusViewState.Error(
            title = stringResource(R.string.settings_ai_state_invalid_key_title),
            description = stringResource(R.string.settings_ai_state_invalid_key_desc),
            retryable = true,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.settings_ai_state_action_retry_config),
                onClick = actions::openEditor
            ),
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.settings_ai_action_clear_key),
                onClick = actions::openClearConfirmation
            )
        )
    } else {
        CampusViewState.Empty(
            title = stringResource(R.string.settings_ai_state_empty_title),
            description = stringResource(R.string.settings_ai_state_empty_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.settings_ai_action_configure_provider),
                onClick = actions::openEditor
            )
        )
    }
    SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
    SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.settings_ai_state_partial_title),
        description = stringResource(R.string.settings_ai_state_partial_desc),
        provenanceKind = ProvenanceBadgeKind.UNVERIFIED,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_ai_action_update_config),
            onClick = actions::openEditor
        )
    )
    SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.settings_ai_state_stale_title),
        description = stringResource(R.string.settings_ai_state_stale_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_ai_action_update_config),
            onClick = actions::openEditor
        )
    )
    SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
        title = stringResource(
            if (state.matrix.retryable) R.string.settings_ai_state_error_title
            else R.string.settings_ai_state_error_terminal_title
        ),
        description = state.matrix.message ?: stringResource(R.string.settings_ai_state_error_default_desc),
        retryable = state.matrix.retryable,
        primaryAction = if (state.matrix.retryable) {
            CampusStateAction(
                label = stringResource(R.string.settings_ai_state_action_retry_config),
                onClick = actions::openEditor
            )
        } else {
            null
        },
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.settings_ai_state_action_back),
            onClick = onBack
        )
    )
    SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.settings_ai_state_needs_permission_title),
        description = stringResource(R.string.settings_ai_state_needs_permission_desc),
        permissionSummary = stringResource(R.string.settings_ai_state_needs_permission_summary),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_ai_state_action_recheck),
            onClick = actions::openEditor
        ),
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.settings_ai_state_action_back),
            onClick = onBack
        )
    )
    SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.settings_ai_state_needs_login_title),
        description = stringResource(R.string.settings_ai_state_needs_login_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_ai_state_action_back),
            onClick = onBack
        )
    )
    SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.settings_ai_state_offline_title),
        description = stringResource(
            if (state.endpointHost == null && state.keyStatus == AiKeyStatus.INVALID) {
                R.string.settings_ai_state_invalid_key_desc
            } else {
                R.string.settings_ai_state_offline_desc
            }
        ),
        hasCachedContent = state.endpointHost != null,
        primaryAction = if (state.endpointHost == null) {
            CampusStateAction(
                label = stringResource(
                    if (state.keyStatus == AiKeyStatus.INVALID) R.string.settings_ai_state_action_retry_config
                    else R.string.settings_ai_action_configure_provider
                ),
                onClick = actions::openEditor
            )
        } else {
            null
        },
        secondaryAction = if (state.endpointHost == null && state.keyStatus == AiKeyStatus.INVALID) {
            CampusStateAction(
                label = stringResource(R.string.settings_ai_action_clear_key),
                onClick = actions::openClearConfirmation
            )
        } else {
            null
        }
    )
    SettingsUiMatrix.Status.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.settings_ai_state_unsupported_title),
        description = stringResource(R.string.settings_ai_state_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED,
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.settings_ai_state_action_back),
            onClick = onBack
        )
    )
}

private const val MAX_AI_MODEL_LENGTH = 256

private data class AiEditorValidation(
    val urlError: String?,
    val modelError: String?
)

@Composable
private fun rememberAiEditorValidation(baseUrl: String, model: String): AiEditorValidation {
    val invalidHttpsFallback = stringResource(R.string.settings_ai_editor_http_blocked_fallback)
    val modelBlankError = stringResource(R.string.settings_ai_editor_model_blank)
    val modelTooLongError = stringResource(R.string.settings_ai_editor_model_too_long)
    val modelInvalidCharsError = stringResource(R.string.settings_ai_editor_model_invalid_chars)
    val urlError = remember(baseUrl, invalidHttpsFallback) {
        validateHttpsBaseUrl(baseUrl, invalidHttpsFallback)
    }
    val modelError = remember(model, modelBlankError, modelTooLongError, modelInvalidCharsError) {
        validateModelName(
            model = model,
            blankError = modelBlankError,
            tooLongError = modelTooLongError,
            invalidCharError = modelInvalidCharsError
        )
    }
    return AiEditorValidation(urlError = urlError, modelError = modelError)
}

@Composable
private fun AiConfigurationDialog(state: AiServiceUiState, actions: AiServiceUiAction) {
    val hostDensity = LocalDensity.current
    val hostConfiguration = LocalConfiguration.current
    var baseUrl by remember(state.editorVisible, state.endpointBaseUrl) {
        mutableStateOf(state.endpointBaseUrl.orEmpty())
    }
    var model by remember(state.editorVisible, state.model) {
        mutableStateOf(state.model.orEmpty())
    }
    var supportsVision by remember(state.editorVisible, state.supportsVision) {
        mutableStateOf(state.supportsVision)
    }
    // Key 的安全持有器随对话框组合存亡：完整 Key 从不以 String 驻留，关闭即清零。
    val keyHolder = remember(state.editorVisible) { SecureKeyInput() }
    val validation = rememberAiEditorValidation(baseUrl = baseUrl, model = model)
    val canSave = baseUrl.isNotBlank() &&
        validation.urlError == null &&
        model.isNotBlank() &&
        validation.modelError == null &&
        !keyHolder.isEmpty

    XPeachAlertDialog(
        onDismissRequest = actions::closeEditor,
        modifier = Modifier.fillMaxWidth(),
        containerColor = resolveAiDialogSurfaceColor(),
        title = {
            AiDialogScaleScope(hostDensity, hostConfiguration) {
                Text(
                    text = stringResource(R.string.settings_ai_editor_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
            }
        },
        text = {
            AiDialogScaleScope(hostDensity, hostConfiguration) {
                AiConfigurationFormFields(
                    baseUrl = baseUrl,
                    onBaseUrlChange = { baseUrl = it.replace("\n", "").replace("\r", "") },
                    urlValidationError = validation.urlError,
                    model = model,
                    onModelChange = { model = it.replace("\n", "").replace("\r", "") },
                    modelValidationError = validation.modelError,
                    keyHolder = keyHolder,
                    supportsVision = supportsVision,
                    onSupportsVisionChange = { supportsVision = it }
                )
            }
        },
        confirmButton = {
            AiDialogScaleScope(hostDensity, hostConfiguration) {
                AiAdaptiveDialogActions(
                    confirmLabel = stringResource(R.string.settings_ai_editor_save),
                    cancelLabel = stringResource(R.string.settings_ai_editor_cancel),
                    confirmEnabled = canSave,
                    cancelEnabled = true,
                    onConfirm = {
                        // 取出唯一可清零副本后立即清空持有器；ViewModel 会再复制并清零入参。
                        val key = keyHolder.copySecret()
                        keyHolder.clear()
                        actions.saveConfiguration(baseUrl, model, supportsVision, key)
                    },
                    onCancel = actions::closeEditor,
                    confirmTag = "ai-save-config",
                    cancelTag = "ai-cancel-editor",
                    fontScale = hostDensity.fontScale
                )
            }
        }
    )
}

/**
 * 配置对话框内容卡片（与 [AiConfigurationDialog] 共享同一表面色、非 HTTPS 拦截逻辑、
 * [SecureKeyInputField] 与自适应按钮栏），供高密截图基线在独立弹窗窗口外稳定渲染验证。
 */
@Composable
internal fun AiConfigurationDialogCard(
    state: AiServiceUiState,
    actions: AiServiceUiAction,
    modifier: Modifier = Modifier
) {
    val hostDensity = LocalDensity.current
    val hostConfiguration = LocalConfiguration.current
    var baseUrl by remember(state.editorVisible, state.endpointBaseUrl) {
        mutableStateOf(state.endpointBaseUrl.orEmpty())
    }
    var model by remember(state.editorVisible, state.model) {
        mutableStateOf(state.model.orEmpty())
    }
    var supportsVision by remember(state.editorVisible, state.supportsVision) {
        mutableStateOf(state.supportsVision)
    }
    val keyHolder = remember(state.editorVisible) { SecureKeyInput() }
    val validation = rememberAiEditorValidation(baseUrl = baseUrl, model = model)
    val canSave = baseUrl.isNotBlank() &&
        validation.urlError == null &&
        model.isNotBlank() &&
        validation.modelError == null &&
        !keyHolder.isEmpty

    XPeachCard(
        modifier = modifier
            .widthIn(min = TouchTargetTokens.DialogMinWidth, max = TouchTargetTokens.DialogMaxWidth)
            .fillMaxWidth(),
        containerColor = resolveAiDialogSurfaceColor(),
        cornerRadius = RadiusTokens.Dialog,
        contentPadding = PaddingValues(
            start = SpacingTokens.DialogContent,
            top = SpacingTokens.DialogContent,
            end = SpacingTokens.DialogContent,
            bottom = SpacingTokens.DialogBottom
        )
    ) {
        AiDialogScaleScope(hostDensity, hostConfiguration) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
            ) {
                Text(
                    text = stringResource(R.string.settings_ai_editor_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                AiConfigurationFormFields(
                    baseUrl = baseUrl,
                    onBaseUrlChange = { baseUrl = it.replace("\n", "").replace("\r", "") },
                    urlValidationError = validation.urlError,
                    model = model,
                    onModelChange = { model = it.replace("\n", "").replace("\r", "") },
                    modelValidationError = validation.modelError,
                    keyHolder = keyHolder,
                    supportsVision = supportsVision,
                    onSupportsVisionChange = { supportsVision = it },
                    modifier = Modifier.weight(weight = 1f, fill = false)
                )
                AiAdaptiveDialogActions(
                    confirmLabel = stringResource(R.string.settings_ai_editor_save),
                    cancelLabel = stringResource(R.string.settings_ai_editor_cancel),
                    confirmEnabled = canSave,
                    cancelEnabled = true,
                    onConfirm = {
                        val key = keyHolder.copySecret()
                        keyHolder.clear()
                        actions.saveConfiguration(baseUrl, model, supportsVision, key)
                    },
                    onCancel = actions::closeEditor,
                    confirmTag = "ai-save-config",
                    cancelTag = "ai-cancel-editor",
                    fontScale = hostDensity.fontScale
                )
            }
        }
    }
}

@Composable
private fun AiConfigurationFormFields(
    baseUrl: String,
    onBaseUrlChange: (String) -> Unit,
    urlValidationError: String?,
    model: String,
    onModelChange: (String) -> Unit,
    modelValidationError: String?,
    keyHolder: SecureKeyInput,
    supportsVision: Boolean,
    onSupportsVisionChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val visionStateDesc = stringResource(
        if (supportsVision) R.string.settings_ai_a11y_checked else R.string.settings_ai_a11y_unchecked
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        Text(
            text = stringResource(R.string.settings_ai_editor_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = baseUrl,
            onValueChange = onBaseUrlChange,
            label = { Text(stringResource(R.string.settings_ai_editor_baseurl_label)) },
            isError = urlValidationError != null,
            maxLines = 3,
            shape = RoundedCornerShape(RadiusTokens.Control),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai-input-baseurl")
        )
        if (urlValidationError != null) {
            XPeachWell(
                containerColor = XPeachTheme.dangerContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("ai-https-error")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GppBad,
                        contentDescription = null,
                        tint = XPeachTheme.onDangerContainer,
                        modifier = Modifier.size(TouchTargetTokens.IconLg)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_ai_editor_http_blocked_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = XPeachTheme.onDangerContainer
                        )
                        Text(
                            text = urlValidationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = XPeachTheme.onDangerContainer
                        )
                        Text(
                            text = stringResource(R.string.settings_ai_editor_http_blocked_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = XPeachTheme.onDangerContainer
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = model,
            onValueChange = onModelChange,
            label = { Text(stringResource(R.string.settings_ai_editor_model_label)) },
            isError = modelValidationError != null,
            supportingText = modelValidationError?.let { errorText ->
                {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("ai-model-error")
                    )
                }
            },
            maxLines = 2,
            shape = RoundedCornerShape(RadiusTokens.Control),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai-input-model")
        )
        SecureKeyInputField(holder = keyHolder)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                .clip(RoundedCornerShape(RadiusTokens.Control))
                .toggleable(
                    value = supportsVision,
                    role = Role.Checkbox,
                    onValueChange = onSupportsVisionChange
                )
                .semantics(mergeDescendants = true) {
                    stateDescription = visionStateDesc
                }
                .padding(horizontal = SpacingTokens.Xs, vertical = SpacingTokens.Sm)
                .testTag("ai-input-vision-row")
        ) {
            Checkbox(
                checked = supportsVision,
                onCheckedChange = null,
                modifier = Modifier.clearAndSetSemantics {}
            )
            Text(
                text = stringResource(R.string.settings_ai_editor_supports_vision),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun validateHttpsBaseUrl(baseUrl: String, fallback: String): String? {
    val trimmed = baseUrl.trim()
    if (trimmed.isEmpty()) return null
    return runCatching { HttpsUrl(trimmed); null }.getOrElse { it.message ?: fallback }
}

private fun validateModelName(
    model: String,
    blankError: String,
    tooLongError: String,
    invalidCharError: String
): String? {
    if (model.isEmpty()) return null
    val trimmed = model.trim()
    return when {
        trimmed.isEmpty() -> blankError
        trimmed.length > MAX_AI_MODEL_LENGTH -> tooLongError
        trimmed.any { it.isISOControl() || it.isWhitespace() } -> invalidCharError
        else -> null
    }
}

@Composable
private fun AiClearConfirmationDialog(actions: AiServiceUiAction) {
    val hostDensity = LocalDensity.current
    val hostConfiguration = LocalConfiguration.current

    XPeachAlertDialog(
        onDismissRequest = actions::closeClearConfirmation,
        modifier = Modifier.fillMaxWidth(),
        containerColor = resolveAiDialogSurfaceColor(),
        title = {
            AiDialogScaleScope(hostDensity, hostConfiguration) {
                Text(
                    text = stringResource(R.string.settings_ai_clear_title),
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
                        .testTag("ai-clear-body-scroll")
                ) {
                    Text(
                        text = stringResource(R.string.settings_ai_clear_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            AiDialogScaleScope(hostDensity, hostConfiguration) {
                AiAdaptiveDialogActions(
                    confirmLabel = stringResource(R.string.settings_ai_clear_confirm),
                    cancelLabel = stringResource(R.string.settings_ai_clear_cancel),
                    confirmEnabled = true,
                    cancelEnabled = true,
                    onConfirm = actions::clearConfiguration,
                    onCancel = actions::closeClearConfirmation,
                    confirmTag = "ai-confirm-clear",
                    cancelTag = "ai-cancel-clear",
                    fontScale = hostDensity.fontScale
                )
            }
        }
    )
}

internal fun resolveStatusBannerTone(message: String): XPeachFeedbackTone = when {
    listOf(
        "失败", "损坏", "拒绝", "只允许", "不能包含", "非法", "为空",
        "过长", "缺少", "不得", "不是合法", "不可用"
    ).any { message.contains(it) } -> XPeachFeedbackTone.DANGER
    message.contains("成功") || message.contains("已在本机安全保存") -> XPeachFeedbackTone.SUCCESS
    else -> XPeachFeedbackTone.INFO
}

@Composable
private fun keyStatusText(status: AiKeyStatus): String = when (status) {
    AiKeyStatus.NONE -> stringResource(R.string.settings_ai_key_status_none)
    AiKeyStatus.CONFIGURED -> stringResource(R.string.settings_ai_key_status_configured)
    AiKeyStatus.INVALID -> stringResource(R.string.settings_ai_key_status_invalid)
}
