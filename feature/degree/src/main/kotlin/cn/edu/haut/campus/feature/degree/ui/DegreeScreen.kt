package cn.edu.haut.campus.feature.degree.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.degree.TrainingPlanImportRecord
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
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
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.plan.AuditReport
import cn.edu.haut.campus.core.plan.AuditStep
import cn.edu.haut.campus.core.plan.GroupProgress
import cn.edu.haut.campus.core.plan.PlanSource
import cn.edu.haut.campus.core.plan.Provenance
import cn.edu.haut.campus.core.plan.TrainingPlanImporter
import cn.edu.haut.campus.feature.degree.R
import cn.edu.haut.campus.feature.degree.state.DegreeStatus
import cn.edu.haut.campus.feature.degree.state.DegreeUiAction
import cn.edu.haut.campus.feature.degree.state.DegreeUiState
import cn.edu.haut.campus.feature.degree.state.OverrideDraft
import java.math.BigDecimal
import java.math.RoundingMode

/** group-total 等规则级轨迹没有课程名；标题不得把 null 拼进用户可见文案。 */
internal fun auditStepTitle(step: AuditStep): String {
    val courseName = step.courseName?.takeIf { it.isNotBlank() }
    return if (courseName != null) courseName + " · " + step.decision else step.decision
}

@Composable
internal fun DegreeUiState.toCampusViewState(
    onAction: (DegreeUiAction) -> Unit
): CampusViewState = when (status) {
    DegreeStatus.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.cis_degree_loading_title),
        description = stringResource(R.string.cis_degree_loading_desc)
    )
    DegreeStatus.EMPTY -> CampusViewState.Empty(
        title = stringResource(R.string.cis_degree_empty_title),
        description = stringResource(R.string.cis_degree_empty_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_degree_action_import_plan),
            onClick = { onAction(DegreeUiAction.OpenImportDialog) }
        )
    )
    DegreeStatus.ERROR -> CampusViewState.Error(
        title = stringResource(R.string.cis_degree_error_title),
        description = errorMessage ?: stringResource(R.string.cis_degree_error_default),
        retryable = true,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_degree_action_retry),
            onClick = { onAction(DegreeUiAction.Refresh) }
        )
    )
    DegreeStatus.READY -> CampusViewState.Content
}

/** 毕业进度看板页面：只渲染 UiState、发送 UiAction，不持有业务逻辑。 */
@Composable
fun DegreeScreen(
    state: DegreeUiState,
    onAction: (DegreeUiAction) -> Unit,
    onBack: () -> Unit,
    stateOverride: CampusViewState? = null
) {
    val resolvedState = stateOverride ?: state.toCampusViewState(onAction)
    var showSummaryBasisDialog by remember { mutableStateOf(false) }
    var basisDialogGroupId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .navigationBarsPadding()
            .imePadding()
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_degree_title),
            subtitle = stringResource(R.string.cis_degree_subtitle),
            navigationIcon = {
                DegreeBackIconButton(onClick = onBack)
            },
            actions = {
                CampusTextButton(
                    label = stringResource(R.string.cis_degree_action_import),
                    onClick = { onAction(DegreeUiAction.OpenImportDialog) }
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SpacingTokens.PageHorizontal),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            state.notice?.let { notice ->
                DegreeNoticeBanner(
                    notice = notice,
                    onDismiss = { onAction(DegreeUiAction.DismissNotice) }
                )
            }

            CampusStateContainer(
                state = resolvedState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = true
            ) {
                ReadyContent(
                    state = state,
                    onAction = onAction,
                    onOpenSummaryBasis = { showSummaryBasisDialog = true },
                    onOpenGroupBasisDialog = { groupId -> basisDialogGroupId = groupId }
                )
            }
        }
    }

    if (showSummaryBasisDialog) {
        state.report?.let { report ->
            SummaryBasisDialog(
                report = report,
                activeImport = state.imports.firstOrNull { it.importId == state.activeImportId }
                    ?: state.imports.firstOrNull { it.active },
                disclaimer = state.disclaimer,
                onDismiss = { showSummaryBasisDialog = false }
            )
        }
    }

    basisDialogGroupId?.let { groupId ->
        val report = state.report
        val group = report?.groups?.firstOrNull { it.groupId == groupId }
        if (report != null && group != null) {
            GroupBasisDialog(
                group = group,
                report = report,
                onDismiss = { basisDialogGroupId = null },
                onAction = onAction
            )
        }
    }

    if (state.showImportDialog) {
        ImportDialog(state = state, onAction = onAction)
    }
    state.overrideDraft?.let { draft ->
        OverrideDialog(state = state, draft = draft, onAction = onAction)
    }
}

@Composable
private fun DegreeBackIconButton(onClick: () -> Unit) {
    val backLabel = stringResource(R.string.cis_degree_action_back)
    val isDark = XPeachTheme.isDark
    val shape = RoundedCornerShape(RadiusTokens.IconButton)
    val bgColor = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
    Box(
        modifier = Modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinTouchTarget,
                minHeight = TouchTargetTokens.MinTouchTarget
            )
            .clip(shape)
            .semantics(mergeDescendants = true) {
                contentDescription = backLabel
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(TouchTargetTokens.TopBarIconButtonSize)
                .clip(shape)
                .background(bgColor)
                .border(BorderTokens.Hairline, borderColor, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(TouchTargetTokens.IconRegular)
            )
        }
    }
}

@Composable
private fun DegreeNoticeBanner(
    notice: String,
    onDismiss: () -> Unit
) {
    val stack = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = AlphaTokens.DefaultCardBorder)
    ) {
        if (stack) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_degree_action_dismiss_notice),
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
                    text = notice,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_degree_action_dismiss_notice),
                    onClick = onDismiss
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadyContent(
    state: DegreeUiState,
    onAction: (DegreeUiAction) -> Unit,
    onOpenSummaryBasis: () -> Unit,
    onOpenGroupBasisDialog: (String) -> Unit
) {
    val report = state.report
    val activeImport = state.imports.firstOrNull { it.importId == state.activeImportId }
        ?: state.imports.firstOrNull { it.active }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap),
        contentPadding = PaddingValues(bottom = SpacingTokens.Xxxl)
    ) {
        item(key = "section:disclaimer") {
            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                containerColor = XPeachTheme.elevatedWellColor
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(TouchTargetTokens.IconRegular)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        XPeachStatusBadge(
                            text = stringResource(R.string.cis_degree_planning_reference_badge),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = XPeachTheme.readablePrimary
                        )
                        Text(
                            text = state.disclaimer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (report != null) {
            item(key = "section:summary") {
                SummaryCard(
                    report = report,
                    activeImport = activeImport,
                    onOpenBasisDialog = onOpenSummaryBasis
                )
            }

            if (report.trust == Provenance.ESTIMATED) {
                item(key = "section:estimated_warning") {
                    EstimatedPlanNoticeCard(
                        report = report,
                        activeImportId = state.activeImportId,
                        onAction = onAction
                    )
                }
            }

            item(key = "section:groups_header") {
                XPeachSectionHeader(
                    title = stringResource(R.string.cis_degree_section_groups),
                    subtitle = stringResource(R.string.cis_degree_section_groups_subtitle)
                )
            }
            items(report.groups, key = { "group:${it.groupId}" }) { group ->
                GroupCard(
                    group = group,
                    report = report,
                    state = state,
                    onAction = onAction,
                    onOpenBasisDialog = { onOpenGroupBasisDialog(group.groupId) }
                )
            }

            if (report.risks.isNotEmpty()) {
                item(key = "section:risks_header") {
                    XPeachSectionHeader(title = stringResource(R.string.cis_degree_section_risks))
                }
                itemsIndexed(report.risks, key = { index, _ -> "risk:$index" }) { _, risk ->
                    XPeachCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = XPeachTheme.warnContainer,
                        borderColor = XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.DefaultCardBorder)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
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
                                    text = risk.title,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = XPeachTheme.onWarnContainer
                                )
                            }
                            Text(
                                text = risk.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (report.unclassified.isNotEmpty()) {
                item(key = "section:unclassified_header") {
                    XPeachSectionHeader(
                        title = stringResource(R.string.cis_degree_section_unclassified),
                        subtitle = stringResource(R.string.cis_degree_section_unclassified_subtitle)
                    )
                }
                items(report.unclassified, key = { "unclassified:${it.courseKey}" }) { course ->
                    val stack = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                        if (stack) {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                                UnclassifiedCourseMeta(course.courseName, course.credits, course.courseKey)
                                CampusTonalButton(
                                    label = stringResource(R.string.cis_degree_action_manual_override),
                                    onClick = {
                                        onAction(
                                            DegreeUiAction.OpenOverride(
                                                course.representativeAttemptId ?: course.courseKey,
                                                course.courseName
                                            )
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    UnclassifiedCourseMeta(course.courseName, course.credits, course.courseKey)
                                }
                                CampusTextButton(
                                    label = stringResource(R.string.cis_degree_action_manual_override),
                                    onClick = {
                                        onAction(
                                            DegreeUiAction.OpenOverride(
                                                course.representativeAttemptId ?: course.courseKey,
                                                course.courseName
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (report.overrideApplications.isNotEmpty()) {
                item(key = "section:overrides_header") {
                    XPeachSectionHeader(
                        title = stringResource(R.string.cis_degree_section_overrides),
                        subtitle = stringResource(R.string.cis_degree_section_overrides_subtitle)
                    )
                }
                items(report.overrideApplications, key = { "override:${it.override.id}" }) { application ->
                    val target = application.targetGroupId?.let { groupId ->
                        report.groupById(groupId)?.title ?: groupId
                    } ?: stringResource(R.string.cis_degree_override_excluded)
                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                            Text(
                                text = application.courseName,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = stringResource(
                                    R.string.cis_degree_override_current_format,
                                    target,
                                    application.override.reason
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                CampusTextButton(
                                    label = stringResource(R.string.cis_degree_action_reassign),
                                    onClick = {
                                        onAction(
                                            DegreeUiAction.OpenOverride(
                                                application.representativeAttemptId ?: application.override.attemptRef.id,
                                                application.courseName
                                            )
                                        )
                                    }
                                )
                                CampusTextButton(
                                    label = stringResource(R.string.cis_degree_action_retract_override),
                                    onClick = {
                                        onAction(
                                            DegreeUiAction.RetractOverride(
                                                application.representativeAttemptId ?: application.override.attemptRef.id,
                                                application.courseName
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (report.notes.isNotEmpty()) {
                item(key = "section:notes") {
                    XPeachWell(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                            Text(
                                text = stringResource(R.string.cis_degree_section_notes),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() }
                            )
                            report.notes.forEach { note ->
                                Text(
                                    text = "· $note",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "section:unactivated") {
                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = stringResource(R.string.cis_degree_unactivated_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.cis_degree_unactivated_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (state.imports.size > 1) {
            item(key = "section:imports_header") {
                XPeachSectionHeader(title = stringResource(R.string.cis_degree_section_imports))
            }
            items(state.imports, key = { "import:${it.importId}" }) { record ->
                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                            Text(
                                text = record.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            val suffix = if (record.active) {
                                stringResource(R.string.cis_degree_import_active_suffix)
                            } else {
                                ""
                            }
                            Text(
                                text = "${record.planVersion} · ${record.format}$suffix",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!record.active) {
                            CampusTextButton(
                                label = stringResource(R.string.cis_degree_action_activate_import),
                                onClick = { onAction(DegreeUiAction.ActivateImport(record.importId)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnclassifiedCourseMeta(
    courseName: String,
    credits: BigDecimal,
    courseKey: String
) {
    Text(
        text = courseName,
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    Text(
        text = "${credits.stripTrailingZeros().toPlainString()} 学分 · $courseKey",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(
    report: AuditReport,
    activeImport: TrainingPlanImportRecord?,
    onOpenBasisDialog: () -> Unit
) {
    val badgeKind = report.trust.toBadgeKind()
    val isUnverifiedPlan = activeImport != null && (!activeImport.confirmedForStudent || activeImport.source == PlanSource.UNKNOWN)
    val earnedText = report.totalEarnedCredits.stripTrailingZeros().toPlainString()
    val requiredText = report.totalRequiredCredits.stripTrailingZeros().toPlainString()
    val remainingText = report.totalRemainingCredits.stripTrailingZeros().toPlainString()
    val progressSummaryA11y = stringResource(
        R.string.cis_degree_a11y_progress_summary,
        earnedText,
        requiredText,
        remainingText
    )
    val trustDetailHint = stringResource(R.string.cis_degree_a11y_trust_detail)
    val ratio = if (report.totalRequiredCredits > BigDecimal.ZERO) {
        report.totalEarnedCredits.divide(report.totalRequiredCredits, 4, RoundingMode.HALF_UP)
            .coerceIn(BigDecimal.ZERO, BigDecimal.ONE).toFloat()
    } else {
        0f
    }

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_degree_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { heading() }
                )
                ProvenanceBadge(
                    kind = badgeKind,
                    detailHint = trustDetailHint,
                    onClick = onOpenBasisDialog,
                    modifier = Modifier.testTag("degree_summary_provenance_badge")
                )
                if (isUnverifiedPlan) {
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.UNVERIFIED,
                        compact = true,
                        detailHint = trustDetailHint,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SizeTokens.ProgressTrackDefault)
                    .clip(RoundedCornerShape(RadiusTokens.Pill))
                    .semantics { contentDescription = progressSummaryA11y }
            )

            Text(
                text = stringResource(
                    R.string.cis_degree_summary_progress_format,
                    earnedText,
                    requiredText,
                    remainingText
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    Text(
                        text = report.basis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CampusTextButton(
                        label = stringResource(R.string.cis_degree_action_view_summary_basis),
                        onClick = onOpenBasisDialog,
                        modifier = Modifier.testTag("degree_view_summary_basis_button")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EstimatedPlanNoticeCard(
    report: AuditReport,
    activeImportId: String?,
    onAction: (DegreeUiAction) -> Unit
) {
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.warnContainer,
        borderColor = XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.DefaultCardBorder)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_degree_estimated_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = XPeachTheme.onWarnContainer,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.ESTIMATED,
                    compact = true
                )
            }
            Text(
                text = report.notes.firstOrNull { it.contains("确认") || it.contains("未知") }
                    ?: stringResource(R.string.cis_degree_estimated_default_reason),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            activeImportId?.let { activeId ->
                CampusTonalButton(
                    label = stringResource(R.string.cis_degree_action_confirm_plan),
                    onClick = { onAction(DegreeUiAction.ConfirmPlan(activeId)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupCard(
    group: GroupProgress,
    report: AuditReport,
    state: DegreeUiState,
    onAction: (DegreeUiAction) -> Unit,
    onOpenBasisDialog: () -> Unit
) {
    val expanded = group.groupId in state.expandedGroupIds
    val stack = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val earnedText = group.earnedCredits.stripTrailingZeros().toPlainString()
    val requiredText = group.requiredCredits.stripTrailingZeros().toPlainString()
    val creditLine = if (group.remainingCredits > BigDecimal.ZERO) {
        stringResource(
            R.string.cis_degree_group_credits_remaining,
            earnedText,
            requiredText,
            group.remainingCredits.stripTrailingZeros().toPlainString()
        )
    } else {
        stringResource(R.string.cis_degree_group_credits_met, earnedText, requiredText)
    }
    val groupRatio = if (group.requiredCredits > BigDecimal.ZERO) {
        group.earnedCredits.divide(group.requiredCredits, 4, RoundingMode.HALF_UP)
            .coerceIn(BigDecimal.ZERO, BigDecimal.ONE).toFloat()
    } else {
        0f
    }
    val toggleLabel = stringResource(
        if (expanded) R.string.cis_degree_action_hide_basis else R.string.cis_degree_action_view_basis
    )
    val toggleA11y = stringResource(
        if (expanded) R.string.cis_degree_a11y_toggle_basis_collapse else R.string.cis_degree_a11y_toggle_basis_expand,
        group.title
    )

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            if (stack) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    GroupTitleAndCredit(group = group, creditLine = creditLine)
                    CampusTextButton(
                        label = toggleLabel,
                        leadingIcon = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = toggleA11y,
                        onClick = { onAction(DegreeUiAction.ToggleGroupTrace(group.groupId)) },
                        modifier = Modifier.testTag("degree_group_basis_toggle_${group.groupId}")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                    ) {
                        GroupTitleAndCredit(group = group, creditLine = creditLine)
                    }
                    CampusTextButton(
                        label = toggleLabel,
                        leadingIcon = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = toggleA11y,
                        onClick = { onAction(DegreeUiAction.ToggleGroupTrace(group.groupId)) },
                        modifier = Modifier.testTag("degree_group_basis_toggle_${group.groupId}")
                    )
                }
            }

            LinearProgressIndicator(
                progress = { groupRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SizeTokens.ProgressTrackThin)
                    .clip(RoundedCornerShape(RadiusTokens.Pill))
            )

            if (group.pendingCourses.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.cis_degree_group_pending_prefix,
                        group.pendingCourses.joinToString("、") { it.name }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                GroupEvidencePanel(
                    group = group,
                    report = report,
                    onAction = onAction,
                    onOpenBasisDialog = onOpenBasisDialog
                )
            }
        }
    }
}

@Composable
private fun GroupTitleAndCredit(
    group: GroupProgress,
    creditLine: String
) {
    Text(
        text = "${group.title} · ${group.kind.label}",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    Text(
        text = creditLine,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupEvidencePanel(
    group: GroupProgress,
    report: AuditReport,
    onAction: (DegreeUiAction) -> Unit,
    onOpenBasisDialog: (() -> Unit)?
) {
    val evidenceAssignments = group.subtreeAssignedCourses.ifEmpty { group.assignedCourses }
    val steps = report.trace.filter { step ->
        evidenceAssignments.any { it.course.courseKey == step.courseKey } || (step.rule == "group-total")
    }

    XPeachWell(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_degree_trace_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = XPeachTheme.readablePrimary,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                if (onOpenBasisDialog != null) {
                    CampusTextButton(
                        label = stringResource(R.string.cis_degree_action_view_basis_dialog),
                        contentDescription = stringResource(R.string.cis_degree_a11y_open_basis_dialog, group.title),
                        onClick = onOpenBasisDialog,
                        modifier = Modifier.testTag("degree_group_basis_dialog_${group.groupId}")
                    )
                }
            }

            if (steps.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_degree_trace_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            steps.forEach { step ->
                val gradeSourceLabel = step.gradeSource?.let { gradeSourceDisplayLabel(it) }
                val evidence = buildList {
                    step.attemptId?.let { add("成绩 $it") }
                    if (step.academicYear != null && step.termNumber != null) {
                        add("${step.academicYear} 第${step.termNumber}学期")
                    }
                    gradeSourceLabel?.let { add("来源 $it") }
                }
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                    Text(
                        text = auditStepTitle(step),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val suffix = if (evidence.isNotEmpty()) "（${evidence.joinToString(" · ")}）" else ""
                    Text(
                        text = "依据：${step.basis}$suffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (evidenceAssignments.isNotEmpty()) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                Text(
                    text = stringResource(
                        if (evidenceAssignments.any { it.groupId != group.groupId }) {
                            R.string.cis_degree_assignments_subtree_title
                        } else {
                            R.string.cis_degree_assignments_title
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            evidenceAssignments.forEach { assignment ->
                val sourceTitle = report.groupById(assignment.groupId)?.title ?: assignment.groupId
                val matchLabel = stringResource(
                    if (assignment.matchedBy.name == "CODE") {
                        R.string.cis_degree_match_code
                    } else {
                        R.string.cis_degree_match_name_or_override
                    }
                )
                val overrideNote = if (assignment.overrideId != null) "；人工认定 ${assignment.overrideId}" else ""
                val stack = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
                if (stack) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = "· ${assignment.course.courseName} 入账 ${assignment.course.credits.stripTrailingZeros().toPlainString()} 学分（$matchLabel）",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "来源组：$sourceTitle$overrideNote",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        assignment.course.representativeAttemptId?.let { attemptId ->
                            CampusTextButton(
                                label = stringResource(R.string.cis_degree_action_reassign_or_exclude),
                                onClick = {
                                    onAction(DegreeUiAction.OpenOverride(attemptId, assignment.course.courseName))
                                }
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "· ${assignment.course.courseName} 入账 ${assignment.course.credits.stripTrailingZeros().toPlainString()} 学分（$matchLabel）",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "来源组：$sourceTitle$overrideNote",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        assignment.course.representativeAttemptId?.let { attemptId ->
                            CampusTextButton(
                                label = stringResource(R.string.cis_degree_action_reassign_or_exclude),
                                onClick = {
                                    onAction(DegreeUiAction.OpenOverride(attemptId, assignment.course.courseName))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryBasisDialog(
    report: AuditReport,
    activeImport: TrainingPlanImportRecord?,
    disclaimer: String,
    onDismiss: () -> Unit
) {
    val badgeKind = report.trust.toBadgeKind()
    val isUnverifiedPlan = activeImport != null && (!activeImport.confirmedForStudent || activeImport.source == PlanSource.UNKNOWN)

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.cis_degree_summary_basis_dialog_title),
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    ProvenanceBadge(kind = badgeKind, compact = true)
                    if (isUnverifiedPlan) {
                        ProvenanceBadge(kind = ProvenanceBadgeKind.UNVERIFIED, compact = true)
                    }
                    XPeachStatusBadge(
                        text = stringResource(R.string.cis_degree_planning_reference_badge),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary
                    )
                }
                Text(
                    text = stringResource(
                        R.string.cis_degree_summary_basis_plan_format,
                        report.planId,
                        report.planVersion,
                        report.generatedAt.toString()
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = report.basis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.cis_degree_summary_basis_trace_count_format, report.trace.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.notes.isNotEmpty()) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    report.notes.forEach { note ->
                        Text(
                            text = "· $note",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = stringResource(R.string.cis_degree_summary_basis_disclaimer_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = disclaimer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_degree_action_close),
                onClick = onDismiss
            )
        }
    )
}

@Composable
private fun GroupBasisDialog(
    group: GroupProgress,
    report: AuditReport,
    onDismiss: () -> Unit,
    onAction: (DegreeUiAction) -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.cis_degree_trace_dialog_title, group.title),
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
                GroupEvidencePanel(
                    group = group,
                    report = report,
                    onAction = { action ->
                        onDismiss()
                        onAction(action)
                    },
                    onOpenBasisDialog = null
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_degree_action_close),
                onClick = onDismiss
            )
        }
    )
}

@Composable
private fun ImportDialog(state: DegreeUiState, onAction: (DegreeUiAction) -> Unit) {
    XPeachAlertDialog(
        onDismissRequest = { onAction(DegreeUiAction.CloseImportDialog) },
        title = { Text(stringResource(R.string.cis_degree_import_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = "粘贴 univ-training-plan/v1 JSON（以 { 开头）或扁平 CSV 文本。CSV 列：" +
                        "group_path,kind,required_credits,course_code,course_name,offering,prerequisites。" +
                        "CSV 硬上限：" + TrainingPlanImporter.CSV_MAX_INPUT_CHARS + " 字符、" +
                        TrainingPlanImporter.CSV_MAX_ROWS + " 行、路径 " + TrainingPlanImporter.CSV_MAX_GROUP_DEPTH +
                        " 层；引号字段必须闭合",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = state.importText,
                    onValueChange = { onAction(DegreeUiAction.ImportTextChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                    placeholder = { Text(stringResource(R.string.cis_degree_import_dialog_placeholder)) }
                )
                state.importError?.let { error ->
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(
                    if (state.busy) R.string.cis_degree_action_importing else R.string.cis_degree_action_submit_import
                ),
                onClick = { onAction(DegreeUiAction.SubmitImport) },
                enabled = !state.busy
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_degree_action_cancel),
                onClick = { onAction(DegreeUiAction.CloseImportDialog) }
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverrideDialog(
    state: DegreeUiState,
    draft: OverrideDraft,
    onAction: (DegreeUiAction) -> Unit
) {
    val leafGroups = state.report?.groups.orEmpty()
    XPeachAlertDialog(
        onDismissRequest = { onAction(DegreeUiAction.CloseOverride) },
        title = { Text(stringResource(R.string.cis_degree_override_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = stringResource(R.string.cis_degree_override_dialog_course_format, draft.courseName),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.cis_degree_override_dialog_desc),
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    FilterChip(
                        selected = !draft.exclude,
                        onClick = { onAction(DegreeUiAction.OverrideTargetChanged(draft.targetGroupId, false)) },
                        label = { Text(stringResource(R.string.cis_degree_override_mode_assign)) },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                    )
                    FilterChip(
                        selected = draft.exclude,
                        onClick = { onAction(DegreeUiAction.OverrideTargetChanged(null, true)) },
                        label = { Text(stringResource(R.string.cis_degree_override_mode_exclude)) },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                    )
                }
                if (!draft.exclude) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        leafGroups.forEach { group ->
                            FilterChip(
                                selected = draft.targetGroupId == group.groupId,
                                onClick = { onAction(DegreeUiAction.OverrideTargetChanged(group.groupId, false)) },
                                label = { Text(group.title) },
                                modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = draft.reason,
                    onValueChange = { onAction(DegreeUiAction.OverrideReasonChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.cis_degree_override_reason_label)) },
                    placeholder = { Text(stringResource(R.string.cis_degree_override_reason_placeholder)) }
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_degree_action_submit_override),
                onClick = { onAction(DegreeUiAction.SubmitOverride) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_degree_action_cancel),
                onClick = { onAction(DegreeUiAction.CloseOverride) }
            )
        }
    )
}

private fun Provenance.toBadgeKind(): ProvenanceBadgeKind = when (this) {
    Provenance.OFFICIAL -> ProvenanceBadgeKind.OFFICIAL
    Provenance.DERIVED -> ProvenanceBadgeKind.DERIVED
    Provenance.ESTIMATED -> ProvenanceBadgeKind.ESTIMATED
}

@Composable
private fun gradeSourceDisplayLabel(source: CourseSource): String = when (source) {
    CourseSource.OFFICIAL_JW -> stringResource(R.string.cis_degree_grade_source_official)
    CourseSource.MANUAL -> stringResource(R.string.cis_degree_grade_source_manual)
    CourseSource.CSV_ICS -> stringResource(R.string.cis_degree_grade_source_csv_ics)
    CourseSource.OCR -> stringResource(R.string.cis_degree_grade_source_ocr)
}
