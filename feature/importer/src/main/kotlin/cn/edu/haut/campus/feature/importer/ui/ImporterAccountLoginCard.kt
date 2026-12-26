package cn.edu.haut.campus.feature.importer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.importer.R

/**
 * Tab 0：统一认证账号登录与直连同步卡片。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImporterAccountLoginCard(
    snapshot: ImporterUiSnapshot,
    actions: ImporterUiActions,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val stackLayout = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val reducedMotion = LocalReducedMotion.current
    val controlShape = RoundedCornerShape(RadiusTokens.Control)

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("importer_account_login_card")
            .semantics { isTraversalGroup = true }
    ) {
        ImporterCardHeader(
            title = stringResource(R.string.importer_tab_account_login),
            provenanceKind = ProvenanceBadgeKind.OFFICIAL,
            provenanceLabel = stringResource(R.string.importer_provenance_official_sync),
            provenanceDetail = stringResource(R.string.importer_provenance_official_detail),
            statusDotText = stringResource(R.string.importer_scope_summary),
            badgeTestTag = "importer_account_provenance_badge"
        )

        if (snapshot.academicReauthenticationRequired) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            XPeachWell(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("importer_reauth_warning")
                    .semantics { liveRegion = LiveRegionMode.Polite },
                containerColor = XPeachTheme.dangerContainer
            ) {
                Text(
                    text = stringResource(R.string.importer_reauth_required),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = XPeachTheme.onDangerContainer
                )
            }
        }

        if (snapshot.hasSavedCredentials && !snapshot.academicReauthenticationRequired) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            SavedCredentialsWell(
                savedStudentId = snapshot.savedStudentId.orEmpty(),
                isSyncing = snapshot.isSyncing,
                stackLayout = stackLayout,
                onSyncNow = {
                    focusManager.clearFocus()
                    actions.onTriggerDirectSync()
                }
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        OutlinedTextField(
            value = snapshot.studentIdInput,
            onValueChange = actions.onStudentIdChange,
            label = { Text(text = stringResource(R.string.importer_field_student_id)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
            shape = controlShape,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("importer_input_student_id")
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        OutlinedTextField(
            value = snapshot.passwordInput,
            onValueChange = actions.onPasswordChange,
            label = {
                Text(
                    text = stringResource(
                        if (snapshot.hasSavedCredentials) {
                            R.string.importer_field_password_saved
                        } else {
                            R.string.importer_field_password
                        }
                    )
                )
            },
            singleLine = true,
            visualTransformation = if (snapshot.showPassword) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    actions.onTriggerDirectSync()
                }
            ),
            trailingIcon = {
                IconButton(onClick = actions.onToggleShowPassword) {
                    Icon(
                        imageVector = if (snapshot.showPassword) {
                            Icons.Default.VisibilityOff
                        } else {
                            Icons.Default.Visibility
                        },
                        contentDescription = stringResource(
                            if (snapshot.showPassword) {
                                R.string.importer_action_hide_password
                            } else {
                                R.string.importer_action_show_password
                            }
                        )
                    )
                }
            },
            shape = controlShape,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("importer_input_password")
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        ImporterTermSelector(
            selectedXnm = snapshot.selectedXnm,
            selectedXqm = snapshot.selectedXqm,
            academicYears = snapshot.academicYears,
            onSelectAcademicYear = actions.onSelectAcademicYear,
            onSelectSemester = actions.onSelectSemester
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        ImporterCheckboxRow(
            checked = snapshot.rememberForAutoSync,
            label = stringResource(R.string.importer_checkbox_auto_sync),
            onCheckedChange = actions.onRememberForAutoSyncChange,
            textStyle = MaterialTheme.typography.bodyMedium,
            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("importer_checkbox_auto_sync")
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        val syncingA11y = stringResource(R.string.importer_syncing_a11y)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            CampusPrimaryButton(
                label = stringResource(
                    if (snapshot.isSyncing) {
                        R.string.importer_action_syncing
                    } else {
                        R.string.importer_action_start_sync
                    }
                ),
                enabled = snapshot.canStartDirectSync,
                onClick = {
                    focusManager.clearFocus()
                    actions.onTriggerDirectSync()
                },
                modifier = if (stackLayout) {
                    Modifier
                        .fillMaxWidth()
                        .testTag("importer_btn_start_sync")
                } else {
                    Modifier.testTag("importer_btn_start_sync")
                }
            )
            if (snapshot.isSyncing) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .testTag("importer_syncing_indicator")
                        .semantics(mergeDescendants = true) {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = syncingA11y
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    if (reducedMotion) {
                        CircularProgressIndicator(
                            progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                            modifier = Modifier
                                .size(TouchTargetTokens.CompactLoadingIndicatorSize)
                                .testTag("importer_syncing_static_progress"),
                            strokeWidth = BorderTokens.Medium
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(TouchTargetTokens.CompactLoadingIndicatorSize),
                            strokeWidth = BorderTokens.Medium
                        )
                    }
                    Text(
                        text = stringResource(R.string.importer_action_syncing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedCredentialsWell(
    savedStudentId: String,
    isSyncing: Boolean,
    stackLayout: Boolean,
    onSyncNow: () -> Unit
) {
    XPeachWell(modifier = Modifier.fillMaxWidth()) {
        val savedAccountText = stringResource(R.string.importer_saved_student_id, savedStudentId)
        val savedAccountDesc = stringResource(R.string.importer_saved_credentials_desc)
        val syncNowLabel = stringResource(R.string.importer_action_sync_now)

        if (stackLayout) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                    Text(
                        text = savedAccountText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = savedAccountDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CampusTonalButton(
                    label = syncNowLabel,
                    enabled = !isSyncing,
                    onClick = onSyncNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("importer_btn_sync_now")
                )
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
                        .padding(end = SpacingTokens.Regular),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                ) {
                    Text(
                        text = savedAccountText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = savedAccountDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CampusTonalButton(
                    label = syncNowLabel,
                    enabled = !isSyncing,
                    onClick = onSyncNow,
                    modifier = Modifier.testTag("importer_btn_sync_now")
                )
            }
        }
    }
}
