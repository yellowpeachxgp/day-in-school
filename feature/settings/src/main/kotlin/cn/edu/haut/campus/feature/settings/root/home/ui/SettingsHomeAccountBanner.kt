package cn.edu.haut.campus.feature.settings.root.home.ui

import cn.edu.haut.campus.core.designsystem.xiaxia.xiaxiaProgress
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.ImportAudit
import cn.edu.haut.campus.core.model.StudentProfile
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.root.ui.ProfileMetricItem
import cn.edu.haut.campus.feature.settings.root.ui.StudentDigitalIdHeader
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

internal data class SettingsHomeMetricSpec(
    val id: String,
    val label: String,
    val value: String,
    val highlight: Boolean = false
)

/**
 * 「我的」主页顶部的数字学籍、核心学业指标、学分构成与本学期校历进度卡。
 *
 * 在 `fontScale >= 1.5f` 下自动切换为单列流式排布，避免大字号挤压与文字截断。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsHomeAccountBanner(
    studentProfile: StudentProfile?,
    activeSchoolName: String,
    privacyMasked: Boolean,
    latestAudit: ImportAudit?,
    metrics: List<SettingsHomeMetricSpec>,
    gpaProvenanceKind: ProvenanceBadgeKind?,
    gpaProvenanceDetail: String?,
    categoryCredits: List<Pair<String, String>>,
    currentTerm: Term?,
    terms: List<Term>,
    rulesCountByTerm: Map<String, Int>,
    currentTeachingWeek: Int,
    totalWeeks: Int,
    daysToExam: Long?,
    onSwitchSchool: () -> Unit,
    onEditProfile: () -> Unit,
    onSyncNow: () -> Unit,
    onSelectTerm: (String) -> Unit
) {
    val isSingleColumn = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val weekProgress = (currentTeachingWeek.toFloat() / totalWeeks.coerceAtLeast(1).toFloat()).coerceIn(0.05f, 1f)
    val progressPercent = (weekProgress * 100).toInt()

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_home_account_banner")
            .semantics { isTraversalGroup = true }
    ) {
        StudentDigitalIdHeader(
            profile = studentProfile,
            schoolLabel = activeSchoolName,
            privacyMasked = privacyMasked,
            lastAudit = latestAudit,
            onSwitchSchool = onSwitchSchool,
            onEditProfile = onEditProfile,
            onSyncNow = onSyncNow
        )

        XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = stringResource(R.string.settings_home_academic_overview_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .semantics { heading() }
            )
            if (gpaProvenanceKind != null) {
                ProvenanceBadge(
                    kind = gpaProvenanceKind,
                    compact = true,
                    detailHint = gpaProvenanceDetail,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .testTag("settings_home_gpa_provenance_badge")
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        if (isSingleColumn) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_home_metrics_single_column"),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                metrics.forEach { metric ->
                    val metricA11y = stringResource(R.string.settings_home_metric_a11y_fmt, metric.label, metric.value)
                    XPeachWell(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_home_metric_${metric.id}")
                            .semantics(mergeDescendants = true) {
                                contentDescription = metricA11y
                            },
                        contentPadding = PaddingValues(
                            horizontal = SpacingTokens.Lg,
                            vertical = SpacingTokens.Md
                        )
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = metric.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            Text(
                                text = metric.value,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (metric.highlight) {
                                    XPeachTheme.readablePrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_home_metrics_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                metrics.forEach { metric ->
                    ProfileMetricItem(
                        label = metric.label,
                        value = metric.value,
                        highlight = metric.highlight,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_home_metric_${metric.id}")
                    )
                }
            }
        }

        if (categoryCredits.isNotEmpty()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            if (isSingleColumn) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    categoryCredits.forEach { (categoryLabel, creditsText) ->
                        CategoryCreditBadge(
                            text = stringResource(R.string.settings_home_category_credit_fmt, categoryLabel, creditsText),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    categoryCredits.forEach { (categoryLabel, creditsText) ->
                        CategoryCreditBadge(
                            text = stringResource(R.string.settings_home_category_credit_fmt, categoryLabel, creditsText)
                        )
                    }
                }
            }
        }

        XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)

        val termDisplayName = currentTerm?.displayName ?: stringResource(R.string.settings_home_current_term_default)
        val termWeekText = stringResource(
            R.string.settings_home_term_week_fmt,
            termDisplayName,
            currentTeachingWeek,
            totalWeeks
        )
        val examCountdownSuffix = if (daysToExam != null && daysToExam > 0L) {
            stringResource(R.string.settings_home_term_days_to_exam_fmt, daysToExam)
        } else {
            ""
        }
        val progressA11y = stringResource(R.string.settings_home_term_progress_cd_fmt, progressPercent)

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = termWeekText + examCountdownSuffix,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            XPeachStatusDotText(
                text = stringResource(R.string.settings_home_term_progress_fmt, progressPercent),
                dotColor = XPeachTheme.readablePrimary,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

        LinearProgressIndicator(
            progress = { weekProgress },
            modifier = Modifier.xiaxiaProgress(weekProgress)
                .fillMaxWidth()
                .height(SizeTokens.ProgressTrackDefault)
                .clip(CircleShape)
                .semantics { contentDescription = progressA11y },
            color = XPeachTheme.readablePrimary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )

        if (terms.size > 1) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            if (isSingleColumn) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    terms.forEach { term ->
                        val count = rulesCountByTerm[term.id] ?: 0
                        XPeachFilterPill(
                            label = stringResource(R.string.settings_home_term_pill_fmt, term.displayName, count),
                            selected = term.id == currentTerm?.id,
                            compact = false,
                            onClick = { onSelectTerm(term.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .testTag("settings_home_term_pill_${term.id}")
                        )
                    }
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    terms.forEach { term ->
                        val count = rulesCountByTerm[term.id] ?: 0
                        XPeachFilterPill(
                            label = stringResource(R.string.settings_home_term_pill_fmt, term.displayName, count),
                            selected = term.id == currentTerm?.id,
                            compact = false,
                            onClick = { onSelectTerm(term.id) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .testTag("settings_home_term_pill_${term.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCreditBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    XPeachWell(
        modifier = modifier,
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.Md,
            vertical = SpacingTokens.Sm
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SettingsHomeEditProfileDialog(
    studentProfile: StudentProfile?,
    onSave: (StudentProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var nameInput by remember(studentProfile) { mutableStateOf(studentProfile?.displayName ?: "") }
    var schoolIdInput by remember(studentProfile) { mutableStateOf(studentProfile?.schoolId ?: "") }
    var majorInput by remember(studentProfile) { mutableStateOf(studentProfile?.major ?: "") }
    var yearInput by remember(studentProfile) { mutableStateOf(studentProfile?.enrollmentYear?.toString() ?: "2023") }
    val unsetSchoolIdFallback = stringResource(R.string.settings_home_edit_profile_unset_school_id)

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = XPeachTheme.dialogSurfaceColor,
        modifier = Modifier
            .testTag("settings_home_edit_profile_dialog")
            .semantics { isTraversalGroup = true },
        title = {
            Text(
                text = stringResource(R.string.settings_home_edit_profile_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.settings_home_edit_profile_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = schoolIdInput,
                    onValueChange = { schoolIdInput = it },
                    label = { Text(stringResource(R.string.settings_home_edit_profile_school_id_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = majorInput,
                    onValueChange = { majorInput = it },
                    label = { Text(stringResource(R.string.settings_home_edit_profile_major_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = yearInput,
                    onValueChange = { yearInput = it },
                    label = { Text(stringResource(R.string.settings_home_edit_profile_year_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.settings_home_dialog_save),
                onClick = {
                    onSave(
                        StudentProfile(
                            id = studentProfile?.id ?: "stu_local",
                            schoolId = schoolIdInput.trim().ifBlank { unsetSchoolIdFallback },
                            displayName = nameInput.trim().ifBlank { null },
                            major = majorInput.trim().ifBlank { null },
                            enrollmentYear = yearInput.trim().toIntOrNull()
                        )
                    )
                },
                modifier = Modifier.testTag("settings_home_edit_profile_save")
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_home_dialog_cancel),
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_home_edit_profile_cancel")
            )
        }
    )
}

@Composable
internal fun SettingsUiMatrix.toSettingsHomeViewState(
    hasCachedContent: Boolean,
    lastUpdatedText: String?,
    onSyncNow: () -> Unit,
    onGoLogin: () -> Unit,
    onOpenSchoolCenter: () -> Unit
): CampusViewState = when (status) {
    SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.settings_home_state_loading_title),
        description = message ?: stringResource(R.string.settings_home_state_loading_desc)
    )
    SettingsUiMatrix.Status.EMPTY -> CampusViewState.Empty(
        title = stringResource(R.string.settings_home_state_empty_title),
        description = message ?: stringResource(R.string.settings_home_state_empty_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_sync_now),
            onClick = onSyncNow
        ),
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_switch_school),
            onClick = onOpenSchoolCenter
        )
    )
    SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
    SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.settings_home_state_partial_title),
        description = message ?: stringResource(R.string.settings_home_state_partial_desc),
        provenanceKind = ProvenanceBadgeKind.ESTIMATED,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_sync_now),
            onClick = onSyncNow
        )
    )
    SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.settings_home_state_stale_title),
        description = message ?: stringResource(R.string.settings_home_state_stale_desc),
        lastUpdatedText = lastUpdatedText,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_refresh_now),
            onClick = onSyncNow
        )
    )
    SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
        title = stringResource(R.string.settings_home_state_error_title),
        description = message ?: stringResource(
            if (retryable) {
                R.string.settings_home_state_error_retryable_desc
            } else {
                R.string.settings_home_state_error_terminal_desc
            }
        ),
        retryable = retryable,
        primaryAction = if (retryable) {
            CampusStateAction(
                label = stringResource(R.string.settings_home_action_retry_sync),
                onClick = onSyncNow
            )
        } else {
            null
        },
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_open_school_center),
            onClick = onOpenSchoolCenter
        )
    )
    SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.settings_home_state_needs_permission_title),
        description = message ?: stringResource(R.string.settings_home_state_needs_permission_desc),
        permissionSummary = stringResource(R.string.settings_home_state_needs_permission_summary),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_open_school_center),
            onClick = onOpenSchoolCenter
        )
    )
    SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.settings_home_state_needs_login_title),
        description = message ?: stringResource(R.string.settings_home_state_needs_login_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_go_login),
            onClick = onGoLogin
        ),
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_switch_school),
            onClick = onOpenSchoolCenter
        )
    )
    SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.settings_home_state_offline_title),
        description = message ?: stringResource(R.string.settings_home_state_offline_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_retry_sync),
            onClick = onSyncNow
        ),
        hasCachedContent = hasCachedContent
    )
    SettingsUiMatrix.Status.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.settings_home_state_unsupported_title),
        description = message ?: stringResource(R.string.settings_home_state_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.settings_home_action_open_school_center),
            onClick = onOpenSchoolCenter
        )
    )
}
