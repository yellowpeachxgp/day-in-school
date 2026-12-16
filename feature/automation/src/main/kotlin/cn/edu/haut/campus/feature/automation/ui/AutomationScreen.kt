package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Science
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.automation.R
import cn.edu.haut.campus.feature.automation.state.AutomationScreenMode
import cn.edu.haut.campus.feature.automation.state.AutomationScreenStatus
import cn.edu.haut.campus.feature.automation.state.AutomationUiAction
import cn.edu.haut.campus.feature.automation.state.AutomationUiState

/** 纯 UI：只渲染 UiState 并发送 UiAction；不接触 Repository、网络或调度副作用。 */
@Composable
fun AutomationScreen(
    state: AutomationUiState,
    onAction: (AutomationUiAction) -> Unit
) {
    val selectedRuleName = state.rules.firstOrNull { it.id == state.selectedRuleId }?.name
    val topBarTitle = when (state.mode) {
        AutomationScreenMode.LIST -> stringResource(R.string.cis_automation_title_list)
        AutomationScreenMode.EDITOR -> stringResource(R.string.cis_automation_title_editor)
        AutomationScreenMode.RUNS -> stringResource(R.string.cis_automation_title_runs)
    }
    val topBarSubtitle = when (state.mode) {
        AutomationScreenMode.LIST -> if (state.rules.isNotEmpty() && state.effectiveStatus == AutomationScreenStatus.CONTENT) {
            stringResource(R.string.cis_automation_subtitle_list_count, state.rules.size)
        } else {
            stringResource(R.string.cis_automation_subtitle_list_default)
        }
        AutomationScreenMode.EDITOR -> stringResource(R.string.cis_automation_subtitle_editor)
        AutomationScreenMode.RUNS -> selectedRuleName ?: stringResource(R.string.cis_automation_subtitle_runs_default)
    }
    val backDescription = if (state.mode == AutomationScreenMode.LIST) {
        stringResource(R.string.cis_automation_a11y_back_page)
    } else {
        stringResource(R.string.cis_automation_a11y_back_list)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .testTag("automation_screen_root")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            XPeachTopBar(
                title = topBarTitle,
                subtitle = topBarSubtitle,
                navigationIcon = {
                    AutomationTopIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = backDescription,
                        onClick = {
                            onAction(
                                if (state.mode == AutomationScreenMode.LIST) {
                                    AutomationUiAction.Back
                                } else {
                                    AutomationUiAction.BackToList
                                }
                            )
                        },
                        modifier = Modifier.testTag("automation_top_back")
                    )
                },
                actions = {
                    when (state.mode) {
                        AutomationScreenMode.LIST -> {
                            if (!state.isFullReplacementListState()) {
                                AutomationTopIconButton(
                                    icon = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.cis_automation_a11y_new_rule),
                                    onClick = { onAction(AutomationUiAction.NewRule) },
                                    emphasized = true,
                                    modifier = Modifier.testTag("automation_top_new_rule")
                                )
                            }
                        }
                        AutomationScreenMode.EDITOR -> {
                            AutomationTopIconButton(
                                icon = Icons.Rounded.Science,
                                contentDescription = stringResource(R.string.cis_automation_a11y_dry_run_draft),
                                onClick = { onAction(AutomationUiAction.DryRunDraft) },
                                emphasized = true,
                                modifier = Modifier.testTag("automation_top_dry_run")
                            )
                        }
                        AutomationScreenMode.RUNS -> Unit
                    }
                }
            )

            if (state.message != null || state.error != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xs),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    state.message?.let { message ->
                        AutomationNoticeBanner(
                            text = message,
                            isError = false,
                            onDismiss = { onAction(AutomationUiAction.ClearMessage) },
                            modifier = Modifier.testTag("automation_message_banner")
                        )
                    }
                    state.error?.let { error ->
                        AutomationNoticeBanner(
                            text = error,
                            isError = true,
                            onDismiss = { onAction(AutomationUiAction.ClearMessage) },
                            modifier = Modifier.testTag("automation_error_banner")
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (state.mode) {
                    AutomationScreenMode.LIST -> AutomationRuleListMode(state = state, onAction = onAction)
                    AutomationScreenMode.EDITOR -> AutomationRuleEditorSection(
                        draft = state.draft,
                        onAction = onAction,
                        recentRuns = state.runs.filter { it.ruleId == state.draft.id }.take(3)
                    )
                    AutomationScreenMode.RUNS -> AutomationRunHistorySection(
                        runs = state.runs,
                        onBackToList = { onAction(AutomationUiAction.BackToList) }
                    )
                }

                if (state.mode == AutomationScreenMode.EDITOR && state.latestDryRun != null) {
                    AutomationDryRunResultSheet(
                        run = state.latestDryRun,
                        onDismiss = { onAction(AutomationUiAction.ClearDryRun) }
                    )
                }
            }
        }
    }
}

private fun AutomationUiState.isFullReplacementListState(): Boolean {
    val hasCachedContent = rules.isNotEmpty() || templates.isNotEmpty()
    return effectiveStatus in setOf(
        AutomationScreenStatus.LOADING,
        AutomationScreenStatus.ERROR_RETRYABLE,
        AutomationScreenStatus.ERROR_NON_RETRYABLE,
        AutomationScreenStatus.NEEDS_PERMISSION,
        AutomationScreenStatus.NEEDS_LOGIN,
        AutomationScreenStatus.UNSUPPORTED
    ) || (effectiveStatus == AutomationScreenStatus.OFFLINE && !hasCachedContent)
}

@Composable
private fun AutomationRuleListMode(
    state: AutomationUiState,
    onAction: (AutomationUiAction) -> Unit
) {
    val viewState = state.toCampusViewState(onAction)
    val hasCachedContent = state.rules.isNotEmpty() || state.templates.isNotEmpty()
    val isFullReplacementState = state.isFullReplacementListState()

    if (isFullReplacementState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xl)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            CampusStateContainer(
                state = viewState,
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = false
            ) {}
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md)
            .navigationBarsPadding()
            .testTag("automation_list_scroll"),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        CampusStateContainer(
            state = viewState,
            overlayContentOnPartialAndStale = true,
            overlayContentOnOffline = hasCachedContent
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
            ) {
                AutomationSafetyGuardrailCard()
                AutomationSavedRulesSection(rules = state.rules, onAction = onAction)
                AutomationTemplateGallery(templates = state.templates, onAction = onAction)
            }
        }

        if (state.effectiveStatus == AutomationScreenStatus.EMPTY) {
            AutomationSafetyGuardrailCard()
            AutomationTemplateGallery(templates = state.templates, onAction = onAction)
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Xl))
    }
}
