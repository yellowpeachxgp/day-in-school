package cn.edu.haut.campus.feature.settings.plugin.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementPluginUi
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiAction
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiState
import cn.edu.haut.campus.feature.settings.plugin.state.PublisherDirectoryUi
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/** 纯 UI 本地互斥破坏性操作二次确认态，禁止回滚与卸载双弹窗并存。 */
private sealed interface PendingPluginDestructiveConfirm {
    val pluginId: String

    data class Rollback(override val pluginId: String) : PendingPluginDestructiveConfirm
    data class Uninstall(override val pluginId: String) : PendingPluginDestructiveConfirm
}

/** 本机签名包导入与插件生命周期管理。 */
@Composable
fun PluginManagementScreen(
    state: PluginManagementUiState,
    onAction: (PluginManagementUiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingConfirm by remember { mutableStateOf<PendingPluginDestructiveConfirm?>(null) }

    val showPluginList = state.matrix.status != SettingsUiMatrix.Status.LOADING &&
        state.matrix.status != SettingsUiMatrix.Status.EMPTY &&
        state.matrix.status != SettingsUiMatrix.Status.NEEDS_LOGIN &&
        state.matrix.status != SettingsUiMatrix.Status.NEEDS_PERMISSION &&
        state.matrix.status != SettingsUiMatrix.Status.UNSUPPORTED

    val activeConfirmTarget: Pair<PendingPluginDestructiveConfirm, PluginManagementPluginUi>? =
        if (!showPluginList) {
            null
        } else {
            when (val confirm = pendingConfirm) {
                null -> null
                is PendingPluginDestructiveConfirm.Rollback -> state.plugins
                    .firstOrNull { it.pluginId == confirm.pluginId && it.previousVersion != null }
                    ?.let { confirm to it }
                is PendingPluginDestructiveConfirm.Uninstall -> state.plugins
                    .firstOrNull { it.pluginId == confirm.pluginId }
                    ?.let { confirm to it }
            }
        }

    LaunchedEffect(pendingConfirm, showPluginList, activeConfirmTarget) {
        if (pendingConfirm != null && activeConfirmTarget == null) {
            pendingConfirm = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        PluginMatrixBanner(state = state)

        if (state.matrix.status == SettingsUiMatrix.Status.CONTENT || state.matrix.status == SettingsUiMatrix.Status.EMPTY) {
            SignedDocumentPicker(state.directory, enabled = !state.busy && state.review == null, onAction = onAction)
        }

        state.feedback?.let { feedback ->
            PluginFeedbackBanner(
                feedback = feedback,
                onDismiss = { onAction(PluginManagementUiAction.ConsumeFeedback) }
            )
        }

        if (state.busy) {
            if (XPeachTheme.reducedMotion) {
                LinearProgressIndicator(
                    progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        when (state.matrix.status) {
            SettingsUiMatrix.Status.LOADING -> CampusStateView(
                state = CampusViewState.Loading(
                    title = stringResource(R.string.settings_plugin_state_loading_title),
                    description = stringResource(R.string.settings_plugin_state_loading_desc),
                    progress = MotionTokens.ReducedMotionStaticLoadingProgress
                )
            )
            SettingsUiMatrix.Status.EMPTY -> CampusStateView(
                state = CampusViewState.Empty(
                    title = stringResource(R.string.settings_plugin_state_empty_title),
                    description = stringResource(R.string.settings_plugin_state_empty_desc)
                )
            )
            SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusStateView(
                state = CampusViewState.NeedsLogin(
                    title = stringResource(R.string.settings_plugin_state_needs_login_title),
                    description = stringResource(R.string.settings_plugin_state_needs_login_desc)
                )
            )
            SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusStateView(
                state = CampusViewState.NeedsPermission(
                    title = stringResource(R.string.settings_plugin_state_needs_permission_title),
                    description = stringResource(R.string.settings_plugin_state_needs_permission_desc),
                    permissionSummary = stringResource(R.string.settings_plugin_state_needs_permission_summary)
                )
            )
            SettingsUiMatrix.Status.UNSUPPORTED -> CampusStateView(
                state = CampusViewState.Unsupported(
                    title = stringResource(R.string.settings_plugin_state_unsupported_title),
                    description = stringResource(R.string.settings_plugin_state_unsupported_desc),
                    capabilityState = CapabilityState.UNSUPPORTED
                )
            )
            SettingsUiMatrix.Status.ERROR -> {
                if (state.plugins.isEmpty()) {
                    CampusStateView(
                        state = CampusViewState.Error(
                            title = stringResource(
                                if (state.matrix.retryable) {
                                    R.string.settings_plugin_banner_error_retryable_title
                                } else {
                                    R.string.settings_plugin_banner_error_terminal_title
                                }
                            ),
                            description = state.matrix.message
                                ?: stringResource(R.string.settings_plugin_banner_error_default),
                            retryable = state.matrix.retryable
                        )
                    )
                }
            }
            else -> Unit
        }

        if (showPluginList) {
            state.plugins.forEach { plugin ->
                PluginCard(
                    plugin = plugin,
                    busy = state.busyPluginId == plugin.pluginId,
                    actionsEnabled = !state.busy,
                    onAction = onAction,
                    onRequestRollback = {
                        if (!state.busy && showPluginList && plugin.previousVersion != null && pendingConfirm == null) {
                            pendingConfirm = PendingPluginDestructiveConfirm.Rollback(plugin.pluginId)
                        }
                    },
                    onRequestUninstall = {
                        if (!state.busy && showPluginList && pendingConfirm == null) {
                            pendingConfirm = PendingPluginDestructiveConfirm.Uninstall(plugin.pluginId)
                        }
                    }
                )
            }
        }
    }

    state.review?.let { PluginReviewDialog(it, enabled = !state.busy, onAction = onAction) }

    activeConfirmTarget?.let { (activeConfirm, targetPlugin) ->
        when (activeConfirm) {
            is PendingPluginDestructiveConfirm.Rollback -> PluginRollbackConfirmDialog(
                plugin = targetPlugin,
                actionsEnabled = !state.busy,
                onDismiss = {
                    if (pendingConfirm == activeConfirm) {
                        pendingConfirm = null
                    }
                },
                onConfirm = {
                    if (pendingConfirm == activeConfirm && !state.busy) {
                        pendingConfirm = null
                        onAction(PluginManagementUiAction.Rollback(targetPlugin.pluginId))
                    }
                }
            )
            is PendingPluginDestructiveConfirm.Uninstall -> PluginUninstallConfirmDialog(
                plugin = targetPlugin,
                actionsEnabled = !state.busy,
                onDismiss = {
                    if (pendingConfirm == activeConfirm) {
                        pendingConfirm = null
                    }
                },
                onConfirm = {
                    if (pendingConfirm == activeConfirm && !state.busy) {
                        pendingConfirm = null
                        onAction(PluginManagementUiAction.Uninstall(targetPlugin.pluginId))
                    }
                }
            )
        }
    }
}

@Composable
private fun SignedDocumentPicker(
    directory: PublisherDirectoryUi?,
    enabled: Boolean,
    onAction: (PluginManagementUiAction) -> Unit
) {
    val context = LocalContext.current.applicationContext
    // 选档返回时不得用当时的会话替换发起选档的会话。重建页面后不恢复这个引用。
    var selectingFor by remember { mutableStateOf<ActiveSession?>(null, referentialEqualityPolicy()) }
    var pickerUnavailable by remember { mutableStateOf(false) }
    var selectingPublisher by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(LocalPluginDocument) { uri ->
        val session = selectingFor
        selectingFor = null
        if (uri != null && session != null) {
            if (selectingPublisher) onAction(PluginManagementUiAction.ImportPublisher(context, uri, session))
            else onAction(PluginManagementUiAction.ImportSignedZip(context, uri, session))
        }
    }
    fun pick(publisher: Boolean) {
        if (!enabled || selectingFor != null) return
        selectingFor = AccountSessionCoordinator.getInstance(context).currentSnapshot() ?: return
        selectingPublisher = publisher
        pickerUnavailable = false
        try {
            launcher.launch(
                if (publisher) arrayOf("application/json", "text/plain")
                else arrayOf("application/zip", "application/x-zip-compressed")
            )
        } catch (_: ActivityNotFoundException) {
            selectingFor = null
            pickerUnavailable = true
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
    ) {
        CampusOutlinedButton(
            label = stringResource(R.string.settings_plugin_import_signed_zip),
            enabled = enabled && selectingFor == null,
            leadingIcon = Icons.Rounded.FileUpload,
            onClick = { pick(false) }
        )
        if (directory != null) {
            PublisherDirectoryPanel(directory, enabled && selectingFor == null, { pick(true) }, onAction)
        }
        Text(
            text = stringResource(R.string.settings_plugin_scope_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (pickerUnavailable) {
            Text(
                text = stringResource(R.string.settings_plugin_import_picker_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

private object LocalPluginDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

@Composable
private fun PluginMatrixBanner(state: PluginManagementUiState) {
    when (state.matrix.status) {
        SettingsUiMatrix.Status.PARTIAL -> CampusStateBanner(
            state = CampusViewState.Partial(
                title = stringResource(R.string.settings_plugin_banner_partial_title),
                description = stringResource(R.string.settings_plugin_banner_partial_desc),
                provenanceKind = ProvenanceBadgeKind.UNVERIFIED
            )
        )
        SettingsUiMatrix.Status.STALE -> CampusStateBanner(
            state = CampusViewState.Stale(
                title = stringResource(R.string.settings_plugin_banner_stale_title),
                description = stringResource(R.string.settings_plugin_banner_stale_desc)
            )
        )
        SettingsUiMatrix.Status.ERROR -> {
            if (state.plugins.isNotEmpty()) {
                CampusStateBanner(
                    state = CampusViewState.Error(
                        title = stringResource(
                            if (state.matrix.retryable) {
                                R.string.settings_plugin_banner_error_retryable_title
                            } else {
                                R.string.settings_plugin_banner_error_terminal_title
                            }
                        ),
                        description = state.matrix.message
                            ?: stringResource(R.string.settings_plugin_banner_error_default),
                        retryable = state.matrix.retryable
                    )
                )
            }
        }
        SettingsUiMatrix.Status.OFFLINE -> CampusStateBanner(
            state = CampusViewState.Offline(
                title = stringResource(R.string.settings_plugin_banner_offline_title),
                description = stringResource(R.string.settings_plugin_banner_offline_desc),
                hasCachedContent = state.plugins.isNotEmpty()
            )
        )
        else -> Unit
    }
}

@Composable
private fun PluginFeedbackBanner(
    feedback: String,
    onDismiss: () -> Unit
) {
    val stackLayout = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder),
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.StateBannerHorizontal,
            vertical = SpacingTokens.StateBannerVertical
        )
    ) {
        if (stackLayout) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                CampusTextButton(
                    label = stringResource(R.string.settings_plugin_feedback_dismiss),
                    onClick = onDismiss
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = feedback,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                CampusTextButton(
                    label = stringResource(R.string.settings_plugin_feedback_dismiss),
                    onClick = onDismiss
                )
            }
        }
    }
}
