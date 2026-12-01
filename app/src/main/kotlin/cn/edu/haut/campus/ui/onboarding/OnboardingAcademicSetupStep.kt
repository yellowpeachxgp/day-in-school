package cn.edu.haut.campus.ui.onboarding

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import cn.edu.haut.campus.R
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.SchoolProfile

/**
 * 新手引导第 4 步教务同步瞬态 UI 模型（纯展示状态，无持久化副作用）。
 */
@Immutable
data class OnboardingAcademicSyncUiState(
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

/**
 * 新手引导第 4 步：教务同步、网页/文件导入、演示课表与完成引导入口。
 *
 * 严格遵循 [cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion]，
 * 减少动画模式下同步加载采用静态确定进度弧，避免阻塞 Robolectric 主时钟。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingAcademicDataSetupStep(
    activeSchool: SchoolProfile,
    isHautSchool: Boolean,
    initialXnm: String,
    initialXqm: String,
    syncState: OnboardingAcademicSyncUiState,
    onDismissSyncStatus: () -> Unit,
    onTriggerAcademicSync: (studentId: String, passwordPlain: String, xnm: String, xqm: String) -> Unit,
    onOpenAdvancedImporter: () -> Unit,
    onLoadDemoSeedData: () -> Unit,
    onSkipToHome: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val reducedMotion = XPeachTheme.reducedMotion
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    var studentIdInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val candidateYears = remember { AcademicTermResolver.candidateAcademicYearCodes() }
    var selectedXnm by rememberSaveable(initialXnm) {
        mutableStateOf(initialXnm.ifBlank { AcademicTermResolver.defaultAcademicYearCode() })
    }
    var selectedXqm by rememberSaveable(initialXqm) {
        mutableStateOf(initialXqm.ifBlank { AcademicTermResolver.defaultSemesterCode() })
    }

    // 1. 教务在线同步卡片
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudSync,
                    contentDescription = null,
                    tint = XPeachTheme.readablePrimary,
                    modifier = Modifier.size(SizeTokens.IconLg)
                )
                Text(
                    text = stringResource(
                        if (isHautSchool) {
                            R.string.cis_onboarding_academic_sync_title
                        } else {
                            R.string.cis_onboarding_academic_import_title
                        }
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
            }
            XPeachStatusDotText(
                text = if (isHautSchool) {
                    stringResource(R.string.cis_onboarding_academic_direct_badge)
                } else {
                    activeSchool.displayName
                }
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        if (isHautSchool) {
            val triggerLoginAndSync: () -> Unit = {
                if (!syncState.isSyncing && studentIdInput.isNotBlank() && passwordInput.isNotBlank()) {
                    focusManager.clearFocus()
                    val plainPwd = passwordInput
                    passwordInput = ""
                    onTriggerAcademicSync(studentIdInput.trim(), plainPwd, selectedXnm, selectedXqm)
                }
            }

            OutlinedTextField(
                value = studentIdInput,
                onValueChange = { studentIdInput = it },
                label = { Text(stringResource(R.string.cis_onboarding_academic_student_id)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(SpacingTokens.Md))

            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text(stringResource(R.string.cis_onboarding_academic_password)) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { triggerLoginAndSync() }),
                trailingIcon = {
                    IconButton(
                        onClick = { showPassword = !showPassword },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = stringResource(
                                if (showPassword) {
                                    R.string.cis_onboarding_academic_hide_password
                                } else {
                                    R.string.cis_onboarding_academic_show_password
                                }
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selectableGroup() },
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_onboarding_academic_year_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = SpacingTokens.Sm, end = SpacingTokens.Xs)
                )
                for (yr in candidateYears) {
                    val startInt = yr.toIntOrNull() ?: 2025
                    XPeachFilterPill(
                        label = "$startInt-${startInt + 1}",
                        selected = selectedXnm == yr,
                        compact = false,
                        onClick = { selectedXnm = yr },
                        modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Sm))

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selectableGroup() },
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_onboarding_academic_term_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = SpacingTokens.Sm, end = SpacingTokens.Xs)
                )
                XPeachFilterPill(
                    label = stringResource(R.string.cis_onboarding_academic_term_autumn),
                    selected = selectedXqm == AcademicTermResolver.AUTUMN_SEMESTER_CODE,
                    compact = false,
                    onClick = { selectedXqm = AcademicTermResolver.AUTUMN_SEMESTER_CODE },
                    modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                )
                XPeachFilterPill(
                    label = stringResource(R.string.cis_onboarding_academic_term_spring),
                    selected = selectedXqm == AcademicTermResolver.SPRING_SEMESTER_CODE,
                    compact = false,
                    onClick = { selectedXqm = AcademicTermResolver.SPRING_SEMESTER_CODE },
                    modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Md))

            Text(
                text = stringResource(R.string.cis_onboarding_academic_credential_boundary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            XPeachFeedbackBanner(
                message = syncState.statusMessage,
                tone = if (syncState.isError) XPeachFeedbackTone.DANGER else XPeachFeedbackTone.INFO,
                modifier = Modifier.padding(top = SpacingTokens.Md),
                onDismiss = onDismissSyncStatus
            )

            Spacer(modifier = Modifier.height(SpacingTokens.Lg))

            val buttonShape = RoundedCornerShape(
                if (XPeachTheme.isLiquidGlass) RadiusTokens.Pill else RadiusTokens.Control
            )
            Button(
                enabled = !syncState.isSyncing && studentIdInput.isNotBlank() && passwordInput.isNotBlank(),
                onClick = triggerLoginAndSync,
                shape = buttonShape,
                contentPadding = PaddingValues(
                    horizontal = SpacingTokens.ButtonHorizontal,
                    vertical = SpacingTokens.ButtonVertical
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TouchTargetTokens.ActionButtonMinHeight)
            ) {
                if (syncState.isSyncing) {
                    if (reducedMotion) {
                        CircularProgressIndicator(
                            progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                            modifier = Modifier.size(SizeTokens.IconSm),
                            strokeWidth = BorderTokens.Medium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(SizeTokens.IconSm),
                            strokeWidth = BorderTokens.Medium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(SpacingTokens.Md))
                    Text(
                        text = stringResource(R.string.cis_onboarding_academic_syncing),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Text(
                        text = stringResource(
                            R.string.cis_onboarding_academic_login_sync_action,
                            AcademicTermResolver.formatTermLabel(selectedXnm, selectedXqm)
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Text(
                text = stringResource(R.string.cis_onboarding_academic_non_haut_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // 2. 其他导入方式与完成引导快捷入口
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.cis_onboarding_other_import_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        if (isLargeFont || !isHautSchool) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusTonalButton(
                    label = stringResource(R.string.cis_onboarding_other_import_file_action),
                    onClick = onOpenAdvancedImporter,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isHautSchool) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_onboarding_other_import_demo_action),
                        onClick = onLoadDemoSeedData,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusTonalButton(
                    label = stringResource(R.string.cis_onboarding_other_import_file_action),
                    onClick = onOpenAdvancedImporter,
                    modifier = Modifier.weight(1f)
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_onboarding_other_import_demo_action),
                    onClick = onLoadDemoSeedData,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

        CampusTextButton(
            label = stringResource(R.string.cis_onboarding_other_import_skip_home),
            onClick = onSkipToHome,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
