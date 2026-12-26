package cn.edu.haut.campus.feature.settings.root.backup

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.vault.BackupFormatConstants
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.feature.settings.R

/** D3/D16 统一安全边界提示卡：明示本地备份不含 AI Key 与敏感凭据，恢复前可预览摘要。 */
@Composable
internal fun BackupSecurityNoticeWell(modifier: Modifier = Modifier) {
    XPeachWell(
        modifier = modifier.fillMaxWidth().testTag("backup-security-boundary"),
        containerColor = XPeachTheme.elevatedWellColor,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = XPeachTheme.readablePrimary,
                modifier = Modifier.size(SizeTokens.IconMd),
            )
            Text(
                text = stringResource(R.string.settings_backup_security_boundary),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 步骤指示条：清晰呈现向导当前阶段与进度，支持 200% 大字号折行与 TalkBack 播报。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WizardStepIndicator(
    steps: List<String>,
    activeIndex: Int,
    modifier: Modifier = Modifier,
) {
    val safeIndex = activeIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
    val currentLabel = steps.getOrElse(safeIndex) { "" }
    val stepCd = stringResource(R.string.settings_backup_step_indicator_cd, safeIndex + 1, steps.size, currentLabel)
    val progress = ((safeIndex + 1).toFloat() / steps.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = stepCd },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
        ) {
            steps.forEachIndexed { index, label ->
                val active = index == safeIndex
                val completed = index < safeIndex
                XPeachStatusBadge(
                    text = label,
                    containerColor = when {
                        active -> MaterialTheme.colorScheme.primaryContainer
                        completed -> XPeachTheme.successContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when {
                        active -> XPeachTheme.readablePrimary
                        completed -> XPeachTheme.onSuccessContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(SizeTokens.ProgressTrackThin)
                .clip(RoundedCornerShape(RadiusTokens.Pill)),
            color = XPeachTheme.readablePrimary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
internal fun ExportWizardDialog(
    state: BackupCenterUiState,
    actions: BackupCenterUiAction,
) {
    var passphrase by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var noPicker by remember { mutableStateOf(false) }
    var categories by remember { mutableStateOf(BackupSelection.ALL.categories) }
    var pendingSelection by remember { mutableStateOf<BackupSelection?>(null) }
    var pendingPassphrase by remember { mutableStateOf<CharArray?>(null) }
    DisposableEffect(actions) {
        onDispose { pendingPassphrase?.fill('\u0000') }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val pending = pendingPassphrase
        val selection = pendingSelection
        pendingSelection = null
        if (uri != null && pending != null && selection != null) {
            actions.exportBackup(uri, pending, selection)
        } else {
            pending?.fill('\u0000')
        }
        pendingPassphrase = null
        passphrase = ""
        confirm = ""
    }

    val wizard = state.exportWizard
    val tooShort = passphrase.isNotEmpty() && passphrase.length < BackupFormatConstants.MIN_PASSPHRASE_CHARS
    val mismatch = confirm.isNotEmpty() && passphrase != confirm
    val valid = passphrase.length >= BackupFormatConstants.MIN_PASSPHRASE_CHARS &&
        passphrase == confirm && !wizard.running && categories.isNotEmpty() && pendingSelection == null
    val currentStep = if (wizard.running || wizard.resultMessage != null) 1 else 0
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val confirmLabel = stringResource(
        if (wizard.running) R.string.settings_backup_export_running_button else R.string.settings_backup_export_choose_target,
    )
    val closeLabel = stringResource(R.string.settings_backup_action_close)

    val triggerExport: () -> Unit = {
        pendingPassphrase?.fill('\u0000')
        pendingSelection = BackupSelection(categories.toSet())
        pendingPassphrase = passphrase.toCharArray()
        noPicker = false
        try {
            exportLauncher.launch("day-in-school-backup.disbackup")
        } catch (_: ActivityNotFoundException) {
            pendingPassphrase?.fill('\u0000')
            pendingPassphrase = null
            pendingSelection = null
            noPicker = true
        }
    }

    XPeachAlertDialog(
        onDismissRequest = { if (!wizard.running) actions.closeExportWizard() },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpacingTokens.PageHorizontal),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Text(
                text = stringResource(R.string.settings_backup_export_dialog_title),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = TouchTargetTokens.DialogMaxWidth)
                    .verticalScroll(rememberScrollState())
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
            ) {
                WizardStepIndicator(
                    steps = listOf(
                        stringResource(R.string.settings_backup_export_step_1),
                        stringResource(R.string.settings_backup_export_step_2),
                    ),
                    activeIndex = currentStep,
                )
                if (noPicker) Text("无法打开文件选择器，请检查本机文件管理应用。", color = MaterialTheme.colorScheme.error)
                Text("导出档案 · " + state.identityLabel)
                BackupSecurityNoticeWell()
                ExportCategorySelection(categories, !wizard.running && pendingSelection == null) { categories = it }
                Text(SYNC_SCOPE_NOTE, style = MaterialTheme.typography.bodySmall)
                Text(
                    text = stringResource(R.string.settings_backup_export_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = stringResource(
                            R.string.settings_backup_export_passphrase_label,
                            BackupFormatConstants.MIN_PASSPHRASE_CHARS,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        placeholder = {
                            Text(
                                text = stringResource(
                                    R.string.settings_backup_export_passphrase_label,
                                    BackupFormatConstants.MIN_PASSPHRASE_CHARS,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        isError = tooShort,
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        trailingIcon = {
                            PassphraseVisibilityButton(visible = showPassphrase, onToggle = { showPassphrase = !showPassphrase })
                        },
                        modifier = Modifier.fillMaxWidth().testTag("backup-export-passphrase"),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = stringResource(R.string.settings_backup_export_confirm_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.settings_backup_export_confirm_label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        isError = mismatch,
                        visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        trailingIcon = {
                            PassphraseVisibilityButton(visible = showConfirm, onToggle = { showConfirm = !showConfirm })
                        },
                        modifier = Modifier.fillMaxWidth().testTag("backup-export-confirm"),
                    )
                }

                if (tooShort) {
                    XPeachFeedbackBanner(
                        message = stringResource(
                            R.string.settings_backup_export_passphrase_too_short,
                            BackupFormatConstants.MIN_PASSPHRASE_CHARS,
                        ),
                        tone = XPeachFeedbackTone.WARNING,
                    )
                }
                if (mismatch) {
                    XPeachFeedbackBanner(
                        message = stringResource(R.string.settings_backup_export_passphrase_mismatch),
                        tone = XPeachFeedbackTone.DANGER,
                    )
                }
                if (valid && wizard.errorMessage == null && wizard.resultMessage == null) {
                    XPeachFeedbackBanner(
                        message = stringResource(R.string.settings_backup_export_passphrase_ready),
                        tone = XPeachFeedbackTone.SUCCESS,
                    )
                }
                if (wizard.running) {
                    CampusStateBanner(
                        state = CampusViewState.Loading(
                            title = stringResource(R.string.settings_backup_export_running_title),
                            description = stringResource(R.string.settings_backup_export_running_desc),
                        ),
                    )
                }
                wizard.errorMessage?.let { errorMsg ->
                    XPeachFeedbackBanner(message = errorMsg, tone = XPeachFeedbackTone.DANGER)
                }
                wizard.resultMessage?.let { resultMsg ->
                    XPeachFeedbackBanner(message = resultMsg, tone = XPeachFeedbackTone.SUCCESS)
                }
            }
        },
        confirmButton = {
            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                ) {
                    CampusPrimaryButton(
                        label = confirmLabel,
                        onClick = triggerExport,
                        enabled = valid,
                        leadingIcon = Icons.Rounded.Lock,
                        modifier = Modifier.fillMaxWidth().testTag("backup-export-choose-target"),
                    )
                    CampusTextButton(
                        label = closeLabel,
                        onClick = actions::closeExportWizard,
                        enabled = !wizard.running,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                CampusPrimaryButton(
                    label = confirmLabel,
                    onClick = triggerExport,
                    enabled = valid,
                    modifier = Modifier.testTag("backup-export-choose-target"),
                )
            }
        },
        dismissButton = if (stackActions) null else {
            {
                CampusTextButton(
                    label = closeLabel,
                    onClick = actions::closeExportWizard,
                    enabled = !wizard.running,
                )
            }
        },
    )
}

@Composable
internal fun PassphraseVisibilityButton(
    visible: Boolean,
    onToggle: () -> Unit,
) {
    IconButton(
        onClick = onToggle,
        modifier = Modifier.sizeIn(
            minWidth = TouchTargetTokens.MinInteractive,
            minHeight = TouchTargetTokens.MinInteractive,
        ),
    ) {
        Icon(
            imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = stringResource(
                if (visible) R.string.settings_backup_hide_passphrase_cd else R.string.settings_backup_show_passphrase_cd,
            ),
            modifier = Modifier.size(SizeTokens.IconLg),
        )
    }
}
