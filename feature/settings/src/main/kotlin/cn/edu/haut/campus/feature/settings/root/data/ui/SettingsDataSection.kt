package cn.edu.haut.campus.feature.settings.root.data.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.academic.HautSessionManager
import cn.edu.haut.campus.core.designsystem.LauncherIconAliasReconciler
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSwitch
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.CampusHospitalPharmacyCatalog
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.hub.ui.CampusHospitalPharmacyDialog
import cn.edu.haut.campus.feature.settings.root.data.state.SettingsDataUiAction
import cn.edu.haut.campus.feature.settings.root.data.state.SettingsDataUiState
import java.io.IOException
import kotlinx.coroutines.launch

@Composable
internal fun SettingsDataSectionContent(
    state: SettingsDataUiState,
    actions: SettingsDataUiAction,
    onBack: (() -> Unit)?,
    isHautCampus: Boolean,
    onFeedback: (String) -> Unit,
    onRefreshWidgets: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = state.prefs
    val largeFont = isSecondaryLargeFontScale()
    var showWipeConfirmDialog by remember { mutableStateOf(false) }
    var isWiping by remember { mutableStateOf(false) }
    var wipeError by remember { mutableStateOf<String?>(null) }
    var showHospitalDialogInSettings by remember { mutableStateOf(false) }
    var animeLauncherAliasEnabled by remember(context) {
        mutableStateOf(
            runCatching {
                LauncherIconAliasReconciler.reconcile(context)
            }.getOrDefault(false)
        )
    }

    val animeEnabledFeedback = stringResource(R.string.settings_sec_data_anime_icon_enabled_fb)
    val animeDisabledFeedback = stringResource(R.string.settings_sec_data_anime_icon_disabled_fb)
    val animeUnsupportedFeedback = stringResource(R.string.settings_sec_data_anime_icon_unsupported_fb)
    val wipeFailedMessage = stringResource(R.string.settings_sec_data_wipe_failed)

    if (showHospitalDialogInSettings) {
        CampusHospitalPharmacyDialog(
            onDismiss = { showHospitalDialogInSettings = false },
            onOpenUrl = { _, url ->
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }.onFailure {
                    cn.edu.haut.campus.feature.settings.hub.ui.copyCommunityText(context, "目录参考链接", url)
                    onFeedback("未找到可打开该页面的应用，请从剪贴板复制链接。")
                }
            }
        )
    }

    val viewState = state.matrix.toSecondaryCampusViewState(
        loadingTitle = stringResource(R.string.settings_sec_data_loading_title),
        offlineHasCachedContent = true
    )

    CampusStateContainer(
        state = viewState,
        compact = true,
        overlayContentOnPartialAndStale = true,
        overlayContentOnOffline = true
    ) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.settings_sec_data_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Xs))

            CampusIconPreview(alternate = false)
            CampusIconPreview(alternate = true)
            SettingsToggleLine(
                title = stringResource(R.string.settings_sec_data_anime_icon_title),
                subtitle = stringResource(R.string.settings_sec_data_anime_icon_desc),
                checked = animeLauncherAliasEnabled,
                onCheckedChange = { enabled ->
                    runCatching {
                        LauncherIconAliasReconciler.applyUserIconSelection(
                            context = context,
                            enableAnimeIcon = enabled
                        )
                        check(context.readIconSelection() == enabled)
                        animeLauncherAliasEnabled = enabled
                        onRefreshWidgets()
                        onFeedback(if (enabled) animeEnabledFeedback else animeDisabledFeedback)
                    }.onFailure {
                        runCatching {
                            LauncherIconAliasReconciler.reconcile(context)
                            context.readIconSelection()
                        }.getOrNull()?.let { animeLauncherAliasEnabled = it }
                        onFeedback(animeUnsupportedFeedback)
                    }
                }
            )

            if (isHautCampus) {
                val hospitalDesc = stringResource(
                    R.string.settings_sec_data_hospital_desc,
                    CampusHospitalPharmacyCatalog.ITEMS.size
                )
                if (largeFont) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpacingTokens.Xs),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_sec_data_hospital_title),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = hospitalDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        XPeachFilterPill(
                            label = stringResource(R.string.settings_sec_data_hospital_action),
                            selected = false,
                            compact = false,
                            onClick = { showHospitalDialogInSettings = true },
                            modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpacingTokens.Xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = SpacingTokens.Md)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_sec_data_hospital_title),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = hospitalDesc,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        XPeachFilterPill(
                            label = stringResource(R.string.settings_sec_data_hospital_action),
                            selected = false,
                            compact = false,
                            onClick = { showHospitalDialogInSettings = true },
                            modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                        )
                    }
                }
            }

            if (isHautCampus) {
                SettingsToggleLine(
                    title = stringResource(R.string.settings_sec_data_utilities_toggle),
                    checked = prefs.utilitiesEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { actions.setCampusServiceFeatureFlag(utilitiesEnabled = enabled) }
                    }
                )
            }

            if (isHautCampus) {
                SettingsToggleLine(
                    title = stringResource(R.string.settings_sec_data_library_catalog_toggle),
                    checked = prefs.libraryNativeEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { actions.setCampusServiceFeatureFlag(libraryNativeEnabled = enabled) }
                    }
                )
            } else {
                Text("本校暂未接入在线水电、馆藏和选座，可使用手工台账与专注计时。")
            }

            if (isHautCampus) {
                SettingsToggleLine(
                    title = stringResource(R.string.settings_sec_data_library_seat_toggle),
                    checked = prefs.librarySeatEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { actions.setCampusServiceFeatureFlag(librarySeatEnabled = enabled) }
                    }
                )
            }

            SettingsToggleLine(
                title = stringResource(R.string.settings_sec_data_focus_toggle),
                checked = prefs.focusEnabled,
                onCheckedChange = { enabled ->
                    scope.launch { actions.setCampusServiceFeatureFlag(focusEnabled = enabled) }
                }
            )

            SettingsToggleLine(
                title = stringResource(R.string.settings_sec_data_today_focus_pill_toggle),
                checked = prefs.showTodayFocusQuickPill,
                onCheckedChange = { enabled ->
                    scope.launch { actions.setCampusServiceFeatureFlag(showTodayFocusQuickPill = enabled) }
                }
            )

            XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)

            if (isHautCampus) {
                SettingsToggleLine(
                    title = stringResource(R.string.settings_sec_data_auto_sync_title),
                    subtitle = stringResource(R.string.settings_sec_data_auto_sync_desc),
                    checked = prefs.autoSyncEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { actions.setAutoSyncEnabled(enabled) }
                    }
                )
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
            }

            SettingsToggleLine(
                title = stringResource(R.string.settings_sec_data_privacy_shield_title),
                subtitle = stringResource(R.string.settings_sec_data_privacy_shield_desc),
                checked = prefs.gpaPrivacyShieldEnabled,
                onCheckedChange = { enabled ->
                    scope.launch { actions.setGpaPrivacyShield(enabled) }
                }
            )

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            val guideButton: @Composable (Modifier) -> Unit = { btnModifier ->
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            actions.resetOnboardingForGuide()
                            onBack?.invoke()
                        }
                    },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Regular,
                        vertical = SpacingTokens.Md
                    ),
                    modifier = btnModifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(stringResource(R.string.settings_sec_data_reset_onboarding))
                }
            }
            val wipeButton: @Composable (Modifier) -> Unit = { btnModifier ->
                Button(
                    onClick = {
                        wipeError = null
                        showWipeConfirmDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Regular,
                        vertical = SpacingTokens.Md
                    ),
                    modifier = btnModifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(stringResource(R.string.settings_sec_data_wipe_personal))
                }
            }

            if (largeFont) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    guideButton(Modifier.fillMaxWidth())
                    wipeButton(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    guideButton(Modifier.weight(1f))
                    wipeButton(Modifier.weight(1f))
                }
            }
        }
    }

    if (showWipeConfirmDialog) {
        XPeachAlertDialog(
            onDismissRequest = { if (!isWiping) showWipeConfirmDialog = false },
            title = { Text(stringResource(R.string.settings_sec_data_wipe_personal)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    Text(stringResource(R.string.settings_sec_data_wipe_confirm_desc))
                    wipeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isWiping,
                    onClick = {
                        if (!isWiping) {
                            isWiping = true
                            scope.launch {
                                try {
                                    HautSessionManager.clearAuthorizedSessionCookies()
                                    actions.wipeAllPersonalData()
                                    actions.resetOnboardingForGuide()
                                    onRefreshWidgets()
                                    showWipeConfirmDialog = false
                                    onBack?.invoke()
                                } catch (_: IOException) {
                                    wipeError = wipeFailedMessage
                                    onFeedback(wipeFailedMessage)
                                } finally {
                                    isWiping = false
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(
                        text = if (wipeError == null) {
                            stringResource(R.string.settings_sec_data_wipe_confirm_btn)
                        } else {
                            stringResource(R.string.settings_sec_data_wipe_retry_btn)
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isWiping,
                    onClick = { showWipeConfirmDialog = false },
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                        minHeight = TouchTargetTokens.ActionButtonMinHeight
                    )
                ) {
                    Text(stringResource(R.string.settings_sec_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsToggleLine(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
            .padding(vertical = SpacingTokens.Xxs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = SpacingTokens.Md)
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        XPeachSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
