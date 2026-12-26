package cn.edu.haut.campus.feature.settings.root.update.ui

import cn.edu.haut.campus.core.designsystem.xiaxia.xiaxiaProgress
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachSwitch
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.root.data.ui.isSecondaryLargeFontScale
import cn.edu.haut.campus.feature.settings.root.data.ui.toSecondaryCampusViewState
import cn.edu.haut.campus.feature.settings.root.update.state.SettingsUpdateUiAction
import cn.edu.haut.campus.feature.settings.root.update.state.SettingsUpdateUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsUpdateSectionContent(
    state: SettingsUpdateUiState,
    onAction: (SettingsUpdateUiAction) -> Unit = {}
) {
    val largeFont = isSecondaryLargeFontScale()
    val routeSummary = state.prefs.networkProxyConfig.statusSummaryLabel()
    val viewState = state.matrix.toSecondaryCampusViewState(
        loadingTitle = stringResource(R.string.settings_sec_update_loading_title),
        loadingDescription = stringResource(R.string.settings_sec_update_loading_desc),
        offlineHasCachedContent = true,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_sec_action_retry),
            onClick = { onAction(SettingsUpdateUiAction.CheckNow) }
        )
    )

    CampusStateContainer(
        state = viewState,
        compact = true,
        overlayContentOnPartialAndStale = true,
        overlayContentOnOffline = true
    ) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            val headerBadge: @Composable () -> Unit = {
                val release = state.releaseInfo
                if (release?.hasNewerVersion == true) {
                    XPeachStatusBadge(
                        text = stringResource(R.string.settings_sec_update_new_badge, release.tagName),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary
                    )
                } else {
                    XPeachStatusDotText(
                        text = "v${state.currentInstalledVersion}",
                        dotColor = XPeachTheme.readablePrimary
                    )
                }
            }

            if (largeFont) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Text(
                        text = stringResource(R.string.settings_sec_update_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(R.string.settings_sec_update_subtitle, routeSummary),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    headerBadge()
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            text = stringResource(R.string.settings_sec_update_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.settings_sec_update_subtitle, routeSummary),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    headerBadge()
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Sm))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md)
                ) {
                    Text(
                        text = stringResource(R.string.settings_sec_update_auto_check_title),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.settings_sec_update_auto_check_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                XPeachSwitch(
                    checked = state.prefs.autoCheckUpdateEnabled,
                    onCheckedChange = { enabled ->
                        onAction(SettingsUpdateUiAction.SetAutoCheckUpdateEnabled(enabled))
                    }
                )
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Md)

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = state.releaseStatusMessage
                        ?: if (state.isCheckingRelease) {
                            stringResource(R.string.settings_sec_update_checking_msg, routeSummary)
                        } else {
                            stringResource(
                                R.string.settings_sec_update_current_version_msg,
                                state.currentInstalledVersion,
                                Build.VERSION.RELEASE
                            )
                        },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (state.releaseInfo?.hasNewerVersion == true) {
                        XPeachTheme.readablePrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )

                state.releaseInfo?.let { info ->
                    val latestText = stringResource(
                        R.string.settings_sec_update_latest_info,
                        info.releaseTitle,
                        info.tagName,
                        info.resolvedViaRoute
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Text(
                            text = latestText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        if (info.changelog.isNotBlank()) {
                            TextButton(
                                onClick = { onAction(SettingsUpdateUiAction.ShowReleaseNotes) },
                                contentPadding = PaddingValues(
                                    horizontal = SpacingTokens.Md,
                                    vertical = SpacingTokens.Xs
                                ),
                                modifier = Modifier.defaultMinSize(
                                    minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                    minHeight = TouchTargetTokens.MinTouchTarget
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_sec_update_view_notes),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    if (info.changelog.isNotBlank()) {
                        XPeachWell(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                .clickable(role = Role.Button) {
                                    onAction(SettingsUpdateUiAction.ShowReleaseNotes)
                                }
                        ) {
                            Text(
                                text = stringResource(R.string.settings_sec_update_changelog_header, info.tagName),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = XPeachTheme.readablePrimary
                            )
                            Text(
                                text = info.changelog,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (state.isDownloadingApk) {
                    Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                    LinearProgressIndicator(
                        progress = { state.apkDownloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.xiaxiaProgress(state.apkDownloadProgress)
                            .fillMaxWidth()
                            .height(SizeTokens.ProgressTrackDefault)
                            .clip(CircleShape),
                        color = XPeachTheme.readablePrimary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            val checkButton: @Composable (Modifier) -> Unit = { btnModifier ->
                OutlinedButton(
                    enabled = !state.isCheckingRelease && !state.isDownloadingApk,
                    onClick = { onAction(SettingsUpdateUiAction.CheckNow) },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Lg,
                        vertical = SpacingTokens.Md
                    ),
                    modifier = btnModifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(
                        text = if (state.isCheckingRelease) {
                            stringResource(R.string.settings_sec_update_checking_btn)
                        } else {
                            stringResource(R.string.settings_sec_update_check_btn)
                        }
                    )
                }
            }
            val downloadButton: @Composable (Modifier) -> Unit = { btnModifier ->
                Button(
                    enabled = !state.isDownloadingApk && !state.isCheckingRelease,
                    onClick = { onAction(SettingsUpdateUiAction.DownloadOrInstall) },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Lg,
                        vertical = SpacingTokens.Md
                    ),
                    modifier = btnModifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(
                        text = when {
                            state.isDownloadingApk -> stringResource(R.string.settings_sec_update_downloading_btn)
                            state.downloadedApkFile?.exists() == true -> stringResource(R.string.settings_sec_update_install_btn)
                            state.releaseInfo?.hasNewerVersion == true -> stringResource(R.string.settings_sec_update_download_new_btn)
                            else -> stringResource(R.string.settings_sec_update_download_pkg_btn)
                        }
                    )
                }
            }

            if (largeFont) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    checkButton(Modifier.fillMaxWidth())
                    downloadButton(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    checkButton(Modifier.weight(1f))
                    downloadButton(Modifier.weight(1f))
                }
            }
        }
    }

    val dialogReleaseInfo = state.releaseInfo
    if (state.showReleaseNotesDialog && dialogReleaseInfo != null) {
        XPeachAlertDialog(
            onDismissRequest = { onAction(SettingsUpdateUiAction.HideReleaseNotes) },
            title = {
                Text(
                    text = if (dialogReleaseInfo.hasNewerVersion) {
                        stringResource(R.string.settings_sec_update_dialog_new_title, dialogReleaseInfo.tagName)
                    } else {
                        stringResource(R.string.settings_sec_update_dialog_notes_title, dialogReleaseInfo.tagName)
                    },
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    Text(
                        text = if (dialogReleaseInfo.hasNewerVersion) {
                            stringResource(
                                R.string.settings_sec_update_dialog_upgrade_summary,
                                state.currentInstalledVersion,
                                dialogReleaseInfo.tagName,
                                dialogReleaseInfo.resolvedViaRoute
                            )
                        } else {
                            stringResource(
                                R.string.settings_sec_update_dialog_latest_summary,
                                state.currentInstalledVersion,
                                dialogReleaseInfo.resolvedViaRoute
                            )
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = XPeachTheme.readablePrimary
                    )
                    XPeachWell(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = TouchTargetTokens.DialogMinWidth)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = dialogReleaseInfo.changelog.ifBlank {
                                stringResource(R.string.settings_sec_update_default_changelog)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onAction(SettingsUpdateUiAction.HideReleaseNotes) },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(
                        text = if (dialogReleaseInfo.hasNewerVersion) {
                            stringResource(R.string.settings_sec_update_go_download)
                        } else {
                            stringResource(R.string.settings_sec_action_acknowledge)
                        }
                    )
                }
            }
        )
    }
}
