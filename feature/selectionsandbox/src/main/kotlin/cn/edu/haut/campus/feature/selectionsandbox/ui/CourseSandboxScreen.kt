package cn.edu.haut.campus.feature.selectionsandbox.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.selectionsandbox.R
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiAction
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState
import cn.edu.haut.campus.feature.selectionsandbox.state.GeneratedPlanUi
import cn.edu.haut.campus.feature.selectionsandbox.state.LocalCandidatesUi
import cn.edu.haut.campus.feature.selectionsandbox.state.SavedScenarioUi

@Composable
internal fun CourseSandboxUiState.toCampusViewState(
    onAction: (CourseSandboxUiAction) -> Unit
): CampusViewState = when (status) {
    CourseSandboxStatus.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.cis_sandbox_loading_title),
        description = stringResource(R.string.cis_sandbox_loading_desc)
    )
    CourseSandboxStatus.CONTENT,
    CourseSandboxStatus.EMPTY -> CampusViewState.Content
    CourseSandboxStatus.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.cis_sandbox_partial_title),
        description = stringResource(R.string.cis_sandbox_partial_desc),
        provenanceKind = ProvenanceBadgeKind.SIMULATED
    )
    CourseSandboxStatus.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.cis_sandbox_stale_title),
        description = stringResource(R.string.cis_sandbox_stale_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_sandbox_action_refresh),
            onClick = { onAction(CourseSandboxUiAction.RefreshClicked) }
        )
    )
    CourseSandboxStatus.ERROR_RETRYABLE -> CampusViewState.Error(
        title = stringResource(R.string.cis_sandbox_error_retryable_title),
        description = errorMessage ?: stringResource(R.string.cis_sandbox_error_retryable_desc),
        retryable = true,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_sandbox_action_retry),
            onClick = { onAction(CourseSandboxUiAction.RetryClicked) }
        )
    )
    CourseSandboxStatus.ERROR_TERMINAL -> CampusViewState.Error(
        title = stringResource(R.string.cis_sandbox_error_terminal_title),
        description = errorMessage ?: stringResource(R.string.cis_sandbox_error_terminal_desc),
        retryable = false
    )
    CourseSandboxStatus.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.cis_sandbox_needs_permission_title),
        description = errorMessage ?: stringResource(R.string.cis_sandbox_needs_permission_desc)
    )
    CourseSandboxStatus.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.cis_sandbox_needs_login_title),
        description = errorMessage ?: stringResource(R.string.cis_sandbox_needs_login_desc)
    )
    CourseSandboxStatus.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.cis_sandbox_offline_title),
        description = errorMessage ?: stringResource(R.string.cis_sandbox_offline_desc),
        hasCachedContent = savedScenarios.isNotEmpty() || generatedPlans.isNotEmpty(),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_sandbox_action_retry),
            onClick = { onAction(CourseSandboxUiAction.RetryClicked) }
        )
    )
    CourseSandboxStatus.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.cis_sandbox_unsupported_title),
        description = errorMessage ?: stringResource(R.string.cis_sandbox_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED
    )
}

/** 选课沙盘页面：接入统一设计系统、完整 11 态矩阵与 200% 自适应排版。 */
@Composable
fun CourseSandboxScreen(
    state: CourseSandboxUiState,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    val resolvedViewState = state.toCampusViewState(onAction)
    val showInlineErrorBanner = state.errorMessage != null && (
        state.status == CourseSandboxStatus.EMPTY ||
            state.status == CourseSandboxStatus.CONTENT ||
            state.status == CourseSandboxStatus.PARTIAL ||
            state.status == CourseSandboxStatus.STALE
        )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .navigationBarsPadding()
            .imePadding()
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_sandbox_title),
            subtitle = state.termLabel.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.cis_sandbox_subtitle_default),
            navigationIcon = {
                CampusTextButton(
                    label = stringResource(R.string.cis_sandbox_action_back),
                    leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                    onClick = { onAction(CourseSandboxUiAction.BackClicked) }
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            state.notice?.let { notice ->
                SandboxNoticeBanner(
                    text = notice,
                    error = false,
                    onDismiss = { onAction(CourseSandboxUiAction.DismissNotice) }
                )
            }
            if (showInlineErrorBanner) {
                state.errorMessage?.let { errorText ->
                    SandboxNoticeBanner(text = errorText, error = true, onDismiss = null)
                }
            }

            CampusStateContainer(
                state = resolvedViewState,
                modifier = Modifier.fillMaxWidth(),
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = false
            ) {
                SandboxContent(state = state, onAction = onAction)
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Xxxl))
        }
    }
}

@Composable
private fun SandboxContent(
    state: CourseSandboxUiState,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        SummaryCard(state)
        PlanningCatalogCard(state, onAction)

        if (state.showEmptyCatalog) {
            val emptyDescription = when {
                state.localCandidates != null -> stringResource(R.string.cis_sandbox_empty_desc_local)
                state.catalogAvailable -> stringResource(R.string.cis_sandbox_empty_desc_catalog)
                else -> stringResource(R.string.cis_sandbox_empty_desc_unavailable)
            }
            CampusStateView(
                state = CampusViewState.Empty(
                    title = stringResource(R.string.cis_sandbox_empty_title),
                    description = emptyDescription
                ),
                compact = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        state.localCandidates?.let { editor ->
            LocalCandidatesCard(editor = editor, working = state.working, onAction = onAction)
        }

        if (state.candidateConflictMessages.isNotEmpty()) {
            XPeachCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = XPeachTheme.warnContainer,
                borderColor = XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.DefaultCardBorder)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = XPeachTheme.onWarnContainer,
                            modifier = Modifier.size(TouchTargetTokens.IconMd)
                        )
                        Text(
                            text = stringResource(R.string.cis_sandbox_candidate_conflicts_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = XPeachTheme.onWarnContainer,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    state.candidateConflictMessages.forEach { message ->
                        Text(
                            text = "· $message",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        ConstraintEditorCard(state = state, onAction = onAction)
        DraftEvidenceCard(state = state)

        if (state.generatedPlans.isNotEmpty()) {
            GeneratedPlansCard(state = state, onAction = onAction)
        }
        if (state.emptyOutcomeLabel != null) {
            EmptyOutcomeCard(label = state.emptyOutcomeLabel)
        }
        if (state.infeasibleStatusLabel != null) {
            InfeasibleCard(state = state)
        }

        SavedScenariosCard(state = state, onAction = onAction)
        if (state.comparisonScenarios.size >= 2) {
            ComparisonCard(state = state)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(state: CourseSandboxUiState) {
    val degreeSummary = state.degreeGapCount?.let { count ->
        stringResource(R.string.cis_sandbox_summary_degree_known, count, state.requirementMatchCount)
    } ?: stringResource(R.string.cis_sandbox_summary_degree_unknown)

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_sandbox_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { heading() }
                )
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.SIMULATED,
                    detailHint = stringResource(R.string.cis_sandbox_simulated_hint),
                    modifier = Modifier.testTag("sandbox_simulated_badge")
                )
            }

            Text(
                text = stringResource(
                    R.string.cis_sandbox_summary_term_draft,
                    state.termLabel,
                    state.draftEntryCount,
                    degreeSummary
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                containerColor = XPeachTheme.elevatedWellColor
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = XPeachTheme.readablePrimary,
                            modifier = Modifier.size(TouchTargetTokens.IconMd)
                        )
                        Text(
                            text = stringResource(R.string.cis_sandbox_summary_no_submit_badge),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                    Text(
                        text = stringResource(R.string.cis_sandbox_summary_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalCandidatesCard(
    editor: LocalCandidatesUi,
    working: Boolean,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            XPeachSectionHeader(title = stringResource(R.string.cis_sandbox_local_candidates_title))
            Text(
                text = stringResource(R.string.cis_sandbox_local_candidates_desc),
                style = MaterialTheme.typography.bodyMedium
            )
            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = stringResource(R.string.cis_sandbox_local_candidates_format),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.cis_sandbox_local_candidates_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedTextField(
                value = editor.text,
                onValueChange = { onAction(CourseSandboxUiAction.LocalCandidatesChanged(it)) },
                label = { Text(stringResource(R.string.cis_sandbox_local_candidates_field_label)) },
                minLines = 2,
                maxLines = 6,
                enabled = !working,
                isError = editor.error != null,
                modifier = Modifier.fillMaxWidth()
            )
            editor.error?.let { err ->
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                text = stringResource(R.string.cis_sandbox_local_candidates_saved_count, editor.teachingClassCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (editor.hasChanges) {
                Text(
                    text = stringResource(R.string.cis_sandbox_local_candidates_pending),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            CampusOutlinedButton(
                label = stringResource(R.string.cis_sandbox_action_save_local_candidates),
                onClick = { onAction(CourseSandboxUiAction.SaveLocalCandidatesClicked) },
                enabled = editor.hasChanges && !working
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConstraintEditorCard(
    state: CourseSandboxUiState,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    val stack = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val currentDailyLimit = state.constraints.maxSectionsPerDay
    val decreaseA11y = stringResource(R.string.cis_sandbox_a11y_decrease_daily_sections, currentDailyLimit)
    val increaseA11y = stringResource(R.string.cis_sandbox_a11y_increase_daily_sections, currentDailyLimit)

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_sandbox_constraints_title),
                subtitle = stringResource(R.string.cis_sandbox_constraints_subtitle)
            )

            CreditRangeFields(state = state, onAction = onAction, stacked = stack)

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                ToggleChip(
                    label = stringResource(R.string.cis_sandbox_chip_exclude_full),
                    selected = state.constraints.excludeFullClasses,
                    enabled = !state.working
                ) { onAction(CourseSandboxUiAction.ToggleExcludeFullClasses) }
                ToggleChip(
                    label = stringResource(R.string.cis_sandbox_chip_allow_unknown_capacity),
                    selected = state.constraints.allowUnknownCapacity,
                    enabled = !state.working
                ) { onAction(CourseSandboxUiAction.ToggleAllowUnknownCapacity) }
                ToggleChip(
                    label = stringResource(R.string.cis_sandbox_chip_exclude_first),
                    selected = state.constraints.excludeFirstSection,
                    enabled = !state.working
                ) { onAction(CourseSandboxUiAction.ToggleExcludeFirstSection) }
                ToggleChip(
                    label = stringResource(R.string.cis_sandbox_chip_allow_unknown_travel),
                    selected = state.constraints.allowUnknownTravel,
                    enabled = !state.working
                ) { onAction(CourseSandboxUiAction.ToggleAllowUnknownTravel) }
                ToggleChip(
                    label = stringResource(R.string.cis_sandbox_chip_prefer_degree),
                    selected = state.constraints.preferDegreeRequirements,
                    enabled = !state.working
                ) { onAction(CourseSandboxUiAction.TogglePreferDegreeRequirements) }
            }

            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                if (stack) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                        Text(
                            text = stringResource(R.string.cis_sandbox_daily_limit_label, currentDailyLimit),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DailyLimitStepperButton(
                                symbol = "−",
                                a11yDescription = decreaseA11y,
                                enabled = !state.working,
                                testTag = "sandbox_daily_limit_decrease",
                                onClick = { onAction(CourseSandboxUiAction.MaxSectionsPerDayChanged(currentDailyLimit - 1)) }
                            )
                            DailyLimitStepperButton(
                                symbol = "+",
                                a11yDescription = increaseA11y,
                                enabled = !state.working,
                                testTag = "sandbox_daily_limit_increase",
                                onClick = { onAction(CourseSandboxUiAction.MaxSectionsPerDayChanged(currentDailyLimit + 1)) }
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.cis_sandbox_daily_limit_label, currentDailyLimit),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DailyLimitStepperButton(
                                symbol = "−",
                                a11yDescription = decreaseA11y,
                                enabled = !state.working,
                                testTag = "sandbox_daily_limit_decrease",
                                onClick = { onAction(CourseSandboxUiAction.MaxSectionsPerDayChanged(currentDailyLimit - 1)) }
                            )
                            DailyLimitStepperButton(
                                symbol = "+",
                                a11yDescription = increaseA11y,
                                enabled = !state.working,
                                testTag = "sandbox_daily_limit_increase",
                                onClick = { onAction(CourseSandboxUiAction.MaxSectionsPerDayChanged(currentDailyLimit + 1)) }
                            )
                        }
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                listOf(2, 3, 5).forEach { count ->
                    FilterChip(
                        selected = state.constraints.maxSolutions == count,
                        onClick = { onAction(CourseSandboxUiAction.MaxSolutionsSelected(count)) },
                        label = { Text(stringResource(R.string.cis_sandbox_solution_count_format, count)) },
                        enabled = !state.working,
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                    )
                }
            }

            CampusPrimaryButton(
                label = stringResource(
                    if (state.working) R.string.cis_sandbox_action_solving else R.string.cis_sandbox_action_solve
                ),
                onClick = { onAction(CourseSandboxUiAction.SolveClicked) },
                enabled = state.canSolve && !state.working && state.localCandidates?.hasChanges != true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CreditRangeFields(
    state: CourseSandboxUiState,
    onAction: (CourseSandboxUiAction) -> Unit,
    stacked: Boolean
) {
    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            OutlinedTextField(
                value = state.constraints.creditMinimumInput,
                onValueChange = { onAction(CourseSandboxUiAction.CreditMinimumChanged(it)) },
                label = { Text(stringResource(R.string.cis_sandbox_credit_min_label)) },
                singleLine = true,
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.constraints.creditMaximumInput,
                onValueChange = { onAction(CourseSandboxUiAction.CreditMaximumChanged(it)) },
                label = { Text(stringResource(R.string.cis_sandbox_credit_max_label)) },
                singleLine = true,
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            OutlinedTextField(
                value = state.constraints.creditMinimumInput,
                onValueChange = { onAction(CourseSandboxUiAction.CreditMinimumChanged(it)) },
                label = { Text(stringResource(R.string.cis_sandbox_credit_min_label)) },
                singleLine = true,
                enabled = !state.working,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.constraints.creditMaximumInput,
                onValueChange = { onAction(CourseSandboxUiAction.CreditMaximumChanged(it)) },
                label = { Text(stringResource(R.string.cis_sandbox_credit_max_label)) },
                singleLine = true,
                enabled = !state.working,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DailyLimitStepperButton(
    symbol: String,
    a11yDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(RadiusTokens.Control),
        border = BorderStroke(BorderTokens.Strong, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = XPeachTheme.readablePrimary),
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
        modifier = Modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinTouchTarget,
                minHeight = TouchTargetTokens.MinTouchTarget
            )
            .testTag(testTag)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            }
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}

@Composable
private fun ToggleChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        enabled = enabled,
        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
    )
}

@Composable
private fun DraftEvidenceCard(state: CourseSandboxUiState) {
    if (state.draftConflictMessages.isEmpty() &&
        state.unresolvedDraftMessages.isEmpty() &&
        state.droppedDraftMessages.isEmpty()
    ) {
        return
    }
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.DefaultCardBorder)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            XPeachSectionHeader(title = stringResource(R.string.cis_sandbox_draft_evidence_title))
            state.draftConflictMessages.forEach { message ->
                Text(text = message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            state.unresolvedDraftMessages.forEach { message ->
                Text(text = message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            state.droppedDraftMessages.forEach { message ->
                Text(text = message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** 空结果诚实卡片：区分「已证明无非空方案」与「预算内未知」，绝不含糊为零方案。 */
@Composable
private fun EmptyOutcomeCard(label: String) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            XPeachSectionHeader(title = stringResource(R.string.cis_sandbox_empty_outcome_title))
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneratedPlansCard(
    state: CourseSandboxUiState,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_sandbox_generated_plans_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { heading() }
                )
                ProvenanceBadge(kind = ProvenanceBadgeKind.SIMULATED, compact = true)
            }
            state.generatedPlans.forEach { plan ->
                GeneratedPlanRow(plan = plan, working = state.working, onAction = onAction)
            }
        }
    }
}

@Composable
private fun GeneratedPlanRow(
    plan: GeneratedPlanUi,
    working: Boolean,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    XPeachWell(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text(
                text = "${plan.title} · ${plan.selectionCount} 门 · ${plan.creditsLabel}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${plan.early8Label} · ${plan.gapLabel} · ${plan.travelLabel} · ${plan.dailyLoadLabel}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "${plan.requirementLabel} · ${plan.costLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            plan.coverages.forEach { coverage ->
                Text(
                    text = stringResource(R.string.cis_sandbox_coverage_prefix, coverage),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            plan.warnings.forEach { warning ->
                Text(
                    text = stringResource(R.string.cis_sandbox_warning_prefix, warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.onWarnContainer
                )
            }
            plan.selections.take(4).forEach { selection ->
                Text(
                    text = selection,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CampusOutlinedButton(
                label = stringResource(R.string.cis_sandbox_action_save_plan),
                onClick = { onAction(CourseSandboxUiAction.SaveGeneratedPlanClicked(plan.index)) },
                enabled = !working
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfeasibleCard(state: CourseSandboxUiState) {
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sandbox_infeasible_card"),
        borderColor = XPeachTheme.onDangerContainer.copy(alpha = AlphaTokens.DefaultCardBorder)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = XPeachTheme.onDangerContainer,
                        modifier = Modifier.size(TouchTargetTokens.IconRegular)
                    )
                    Text(
                        text = stringResource(R.string.cis_sandbox_infeasible_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.onDangerContainer,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                ProvenanceBadge(kind = ProvenanceBadgeKind.SIMULATED, compact = true)
            }

            Text(
                text = state.infeasibleStatusLabel.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )

            // conflictCoreLabels 仅在求解器验证最小冲突集后非空；未验证时 solver 返回空 core，此处自然不显示。
            if (state.conflictCoreLabels.isNotEmpty()) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = XPeachTheme.dangerContainer
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        state.conflictCoreLabels.forEach { core ->
                            Text(
                                text = stringResource(R.string.cis_sandbox_infeasible_core_prefix, core),
                                color = XPeachTheme.onDangerContainer,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (state.relaxationHints.isNotEmpty()) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = XPeachTheme.warnContainer
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        state.relaxationHints.forEach { hint ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = XPeachTheme.onWarnContainer,
                                    modifier = Modifier.size(TouchTargetTokens.IconMd)
                                )
                                Text(
                                    text = stringResource(R.string.cis_sandbox_infeasible_relax_prefix, hint),
                                    color = XPeachTheme.onWarnContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedScenariosCard(
    state: CourseSandboxUiState,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_sandbox_saved_title),
                subtitle = stringResource(R.string.cis_sandbox_saved_subtitle)
            )
            if (state.savedScenarios.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_sandbox_saved_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            state.savedScenarios.forEach { scenario ->
                SavedScenarioRow(scenario = scenario, working = state.working, onAction = onAction)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedScenarioRow(
    scenario: SavedScenarioUi,
    working: Boolean,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    val stack = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val compareStateDesc = stringResource(
        if (scenario.selectedForCompare) {
            R.string.cis_sandbox_a11y_compare_selected
        } else {
            R.string.cis_sandbox_a11y_compare_unselected
        }
    )

    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (scenario.selectedForCompare) {
            XPeachTheme.readablePrimary.copy(alpha = AlphaTokens.DefaultCardBorder)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                    .semantics(mergeDescendants = true) {
                        selected = scenario.selectedForCompare
                        stateDescription = compareStateDesc
                    }
                    .clickable(
                        enabled = !working,
                        role = Role.Checkbox
                    ) { onAction(CourseSandboxUiAction.ScenarioCompareToggled(scenario.id)) }
                    .padding(vertical = SpacingTokens.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Icon(
                    imageVector = if (scenario.selectedForCompare) {
                        Icons.Rounded.CheckBox
                    } else {
                        Icons.Rounded.CheckBoxOutlineBlank
                    },
                    contentDescription = null,
                    tint = if (scenario.selectedForCompare) {
                        XPeachTheme.readablePrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(TouchTargetTokens.IconLg)
                )
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = scenario.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    XPeachStatusBadge(
                        text = scenario.statusLabel,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary
                    )
                }
            }

            Text(
                text = "${scenario.creditsLabel} · ${scenario.early8Label} · ${scenario.gapLabel}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "${scenario.travelLabel} · ${scenario.dailyLoadLabel} · ${scenario.requirementLabel}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = scenario.unknownLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.cis_sandbox_updated_prefix, scenario.updatedLabel),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            scenario.checklist?.let { csv ->
                Text(scenario.courses.joinToString("、"), style = MaterialTheme.typography.bodySmall)
                cn.edu.haut.campus.core.designsystem.components.SaveLocalTableButton(
                    "导出手动选课清单", "选课方案.csv"
                ) { csv }
                CampusOutlinedButton(
                    label = "按当前余量重算，保留原方案",
                    onClick = { onAction(CourseSandboxUiAction.RecalculateSaved(scenario.id)) },
                    enabled = !working
                )
            }

            if (stack) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_sandbox_action_export_draft),
                        onClick = { onAction(CourseSandboxUiAction.ExportScenarioClicked(scenario.id)) },
                        enabled = !working,
                        modifier = Modifier.fillMaxWidth()
                    )
                    CampusTextButton(
                        label = stringResource(R.string.cis_sandbox_action_delete),
                        onClick = { onAction(CourseSandboxUiAction.DeleteScenarioClicked(scenario.id)) },
                        enabled = !working,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_sandbox_action_export_draft),
                        onClick = { onAction(CourseSandboxUiAction.ExportScenarioClicked(scenario.id)) },
                        enabled = !working
                    )
                    CampusTextButton(
                        label = stringResource(R.string.cis_sandbox_action_delete),
                        onClick = { onAction(CourseSandboxUiAction.DeleteScenarioClicked(scenario.id)) },
                        enabled = !working
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparisonCard(state: CourseSandboxUiState) {
    val stackMetrics = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sandbox_comparison_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_sandbox_comparison_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { heading() }
                )
                ProvenanceBadge(kind = ProvenanceBadgeKind.SIMULATED, compact = true)
            }
            Text(
                text = stringResource(R.string.cis_sandbox_comparison_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            state.comparisonScenarios.forEach { scenario ->
                ComparisonScenarioItem(scenario = scenario, stackMetrics = stackMetrics)
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
            Text(
                text = stringResource(R.string.cis_sandbox_comparison_footnote),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ComparisonScenarioItem(
    scenario: SavedScenarioUi,
    stackMetrics: Boolean
) {
    val metrics = listOf(
        stringResource(R.string.cis_sandbox_metric_credits) to scenario.creditsLabel,
        stringResource(R.string.cis_sandbox_metric_early8) to scenario.early8Label,
        stringResource(R.string.cis_sandbox_metric_gap) to scenario.gapLabel,
        stringResource(R.string.cis_sandbox_metric_travel) to scenario.travelLabel,
        stringResource(R.string.cis_sandbox_metric_daily_load) to scenario.dailyLoadLabel,
        stringResource(R.string.cis_sandbox_metric_requirement) to scenario.requirementLabel
    )

    XPeachWell(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text(
                text = scenario.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = XPeachTheme.readablePrimary
            )
            if (stackMetrics) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    metrics.forEach { (label, value) ->
                        ComparisonMetricBlock(label = label, value = value, modifier = Modifier.fillMaxWidth())
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    metrics.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            pair.forEach { (label, value) ->
                                ComparisonMetricBlock(
                                    label = label,
                                    value = value,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = scenario.unknownLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ComparisonMetricBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SandboxNoticeBanner(
    text: String,
    error: Boolean,
    onDismiss: (() -> Unit)?
) {
    val stack = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val containerColor = if (error) XPeachTheme.dangerContainer else MaterialTheme.colorScheme.primaryContainer
    val contentColor = if (error) XPeachTheme.onDangerContainer else MaterialTheme.colorScheme.onPrimaryContainer

    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = containerColor,
        borderColor = contentColor.copy(alpha = AlphaTokens.DefaultCardBorder)
    ) {
        if (stack && onDismiss != null) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                Text(text = text, color = contentColor, style = MaterialTheme.typography.bodyMedium)
                CampusTextButton(
                    label = stringResource(R.string.cis_sandbox_action_dismiss_notice),
                    onClick = onDismiss
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = text,
                    modifier = Modifier.weight(1f),
                    color = contentColor,
                    style = MaterialTheme.typography.bodyMedium
                )
                onDismiss?.let { dismiss ->
                    CampusTextButton(
                        label = stringResource(R.string.cis_sandbox_action_dismiss_notice),
                        onClick = dismiss
                    )
                }
            }
        }
    }
}
