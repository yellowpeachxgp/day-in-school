package cn.edu.haut.campus.feature.grades.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedContent
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.domain.GpaCalculator
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CourseCategory
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.OfficialGpaSnapshot
import cn.edu.haut.campus.core.model.RetakeInclusionStrategy
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selection.SelectionScope
import cn.edu.haut.campus.feature.grades.R
import cn.edu.haut.campus.feature.grades.state.GradesScreenStatus
import cn.edu.haut.campus.feature.grades.state.GradesUiAction
import cn.edu.haut.campus.feature.grades.state.GradesUiState
import cn.edu.haut.campus.feature.grades.state.examEmptySubtitleForTerm
import cn.edu.haut.campus.feature.grades.state.examEmptyTitleForTerm
import cn.edu.haut.campus.feature.grades.state.projectExamSchedulesForTerm
import cn.edu.haut.campus.feature.grades.ui.components.AcademicPlanProgressSection
import cn.edu.haut.campus.feature.grades.ui.components.ExamScheduleRowItem
import cn.edu.haut.campus.feature.grades.ui.components.GradesBentoGrid
import cn.edu.haut.campus.feature.grades.ui.components.GradesGpaSummaryCard
import cn.edu.haut.campus.feature.grades.ui.components.GradesStatusBanner
import cn.edu.haut.campus.feature.grades.ui.components.GradesStatusScaffold
import cn.edu.haut.campus.feature.grades.ui.components.GradesTermMismatchBanner
import cn.edu.haut.campus.feature.grades.ui.components.SelectionDraftSection
import java.time.Instant
import java.time.ZonedDateTime

@Composable
fun GradesScreen(
    state: GradesUiState,
    onAction: (GradesUiAction) -> Unit,
    modifier: Modifier = Modifier,
    resetTrigger: Int = 0,
    onNavigateToDegree: (() -> Unit)? = null
) {
    when (state.status) {
        GradesScreenStatus.LOADING,
        GradesScreenStatus.ERROR_RETRYABLE,
        GradesScreenStatus.ERROR_TERMINAL,
        GradesScreenStatus.NEEDS_PERMISSION,
        GradesScreenStatus.NEEDS_LOGIN,
        GradesScreenStatus.UNSUPPORTED -> GradesStatusScaffold(
            status = state.status,
            onAction = onAction,
            modifier = modifier
        )
        else -> GradesContentBody(
            state = state,
            onAction = onAction,
            modifier = modifier,
            resetTrigger = resetTrigger,
            onNavigateToDegree = onNavigateToDegree
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradesContentBody(
    state: GradesUiState,
    onAction: (GradesUiAction) -> Unit,
    modifier: Modifier = Modifier,
    resetTrigger: Int = 0,
    onNavigateToDegree: (() -> Unit)? = null
) {
    val scrollState = rememberScrollState()
    val navigateToImporter: () -> Unit = { onAction(GradesUiAction.OpenImporter) }
    val navigateToMapWithRoom: (String) -> Unit = { onAction(GradesUiAction.OpenMapRoom(it)) }
    val navigateToLibrarySeats: () -> Unit = { onAction(GradesUiAction.OpenLibrarySeats) }
    val navigateToLibraryCatalog: () -> Unit = { onAction(GradesUiAction.OpenLibraryCatalog) }
    val navigateToFocus: () -> Unit = { onAction(GradesUiAction.OpenFocus) }
    val navigateToEmptyClassrooms: () -> Unit = { onAction(GradesUiAction.OpenEmptyClassrooms) }
    val navigateToCompetitions: () -> Unit = { onAction(GradesUiAction.OpenCompetitions) }

    val currentTerm = state.currentTerm
    val attempts = state.attempts
    val examSchedules = state.examSchedules
    val examTermReviewAudits = state.examTermReviewAudits
    val courses = state.courses
    val scheduleRules = state.scheduleRules
    val prefs = state.prefs
    val studentProfile = state.studentProfile
    val activeFocusSession = state.activeFocusSession
    val completedFocusSessions = state.completedFocusSessions
    val todayDate = remember { ZonedDateTime.now(HAUT_ZONE_ID).toLocalDate() }
    val termContext = state.termContext
    val activeTermId = remember(currentTerm?.id, termContext?.viewingTermId, termContext?.naturalTermId) {
        termContext?.viewingTermId?.takeIf { it.isNotBlank() }
            ?: currentTerm?.id?.takeIf { it.isNotBlank() }
            ?: termContext?.naturalTermId?.takeIf { it.isNotBlank() }
            ?: AcademicTermResolver.defaultTermId()
    }
    val naturalTermId = remember(termContext?.naturalTermId) {
        termContext?.naturalTermId?.takeIf { it.isNotBlank() } ?: AcademicTermResolver.defaultTermId()
    }

    // 纯界面交互状态随组合存活：底栏切换/账号切换离开组合即重置
    val interactionState = rememberGradesInteractionState()
    var selectedTermFilter by interactionState.selectedTermFilter
    var selectedCategoryFilter by interactionState.selectedCategoryFilter
    var activeSubTab by interactionState.activeSubTab
    var trendMetricIndex by interactionState.trendMetricIndex
    var showTrendSection by interactionState.showTrendSection
    var showSimulatorSection by interactionState.showSimulatorSection
    var simulatedNewCredits by interactionState.simulatedNewCredits
    var simulatedNewGpa by interactionState.simulatedNewGpa

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            scrollState.animateScrollTo(0)
            interactionState.resetFilters()
        }
    }

    val availableTerms = remember(attempts, examSchedules, activeTermId) {
        (listOf(activeTermId) + attempts.map { it.termId } + examSchedules.map { it.termId })
            .filter { it.isNotBlank() }
            .distinct()
            .sortedDescending()
    }
    val latestTermId = selectedTermFilter ?: activeTermId.ifBlank { availableTerms.firstOrNull() ?: "" }
    val latestAcademicYear = attempts.firstOrNull { it.termId == latestTermId }?.academicYear
        ?: latestTermId.split("-").take(2).joinToString("-").takeIf { it.contains("-") }

    val defaultOfficialNote = stringResource(R.string.cis_grades_gpa_official_note_default)
    val officialSnapshot = remember(prefs.officialGpaValuePlain, prefs.officialGpaNote, defaultOfficialNote) {
        val officialVal = prefs.officialGpaValuePlain?.toBigDecimalOrNull()
        if (officialVal != null) {
            OfficialGpaSnapshot(
                cumulativeGpa = officialVal,
                fetchedAt = Instant.now(),
                fieldDefinitionNote = prefs.officialGpaNote ?: defaultOfficialNote
            )
        } else null
    }

    val gpaReport = remember(attempts, latestTermId, latestAcademicYear, officialSnapshot) {
        GpaCalculator.calculateReport(
            attempts = attempts,
            currentTermId = latestTermId,
            currentAcademicYear = latestAcademicYear,
            officialSnapshot = officialSnapshot
        )
    }

    val privacyMasked = prefs.gpaPrivacyShieldEnabled
    val topBarSubtitle = selectedTermFilter ?: if (state.termMismatchBanner != null) {
        stringResource(R.string.cis_grades_subtitle_viewing_term, activeTermId)
    } else {
        stringResource(R.string.cis_grades_subtitle_current_term, activeTermId)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .testTag("grades_root_container")
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_grades_title),
            subtitle = topBarSubtitle,
            badgeText = if (privacyMasked) stringResource(R.string.cis_grades_badge_privacy_masked) else null,
            actions = {
                XPeachIconButton(
                    icon = if (privacyMasked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = stringResource(R.string.cis_grades_a11y_toggle_privacy),
                    onClick = { onAction(GradesUiAction.ToggleGpaPrivacyShield) }
                )
                XPeachIconButton(
                    icon = Icons.Default.Share,
                    contentDescription = stringResource(R.string.cis_grades_a11y_export_csv),
                    onClick = { onAction(GradesUiAction.ExportGradesCsv) }
                )
                XPeachIconButton(
                    icon = Icons.Default.CloudDownload,
                    contentDescription = stringResource(R.string.cis_grades_a11y_sync_grades),
                    onClick = navigateToImporter
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            GradesStatusBanner(
                status = state.status,
                onAction = onAction,
                modifier = Modifier.fillMaxWidth()
            )
            onNavigateToDegree?.let { navigate ->
                CampusTextButton(
                    label = stringResource(R.string.cis_grades_action_degree_progress),
                    onClick = navigate
                )
            }

            state.termMismatchBanner?.let { banner ->
                GradesTermMismatchBanner(
                    banner = banner,
                    onSwitchToNaturalTerm = { onAction(GradesUiAction.SwitchToNaturalTerm) }
                )
            }

            if (attempts.isEmpty()) {
                CampusStateView(
                    state = CampusViewState.Empty(
                        title = stringResource(R.string.cis_grades_empty_title),
                        description = stringResource(R.string.cis_grades_empty_desc),
                        primaryAction = CampusStateAction(
                            label = stringResource(R.string.cis_grades_action_sync),
                            onClick = navigateToImporter
                        )
                    ),
                    compact = true
                )
            }

            // 0. 学习与图书馆安排 Bento 矩阵（200% 字号下自动降单列）
            val todayDoneMins = remember(completedFocusSessions, todayDate) {
                completedFocusSessions.sumOf { s ->
                    val doneMs = s.completedAtEpochMs ?: s.expectedEndAtEpochMs
                    val d = Instant.ofEpochMilli(doneMs).atZone(HAUT_ZONE_ID).toLocalDate()
                    if (d == todayDate) s.durationMinutes else 0
                }
            }
            val runningFocus = activeFocusSession
            val focusSub = if (runningFocus != null) {
                val remMin = ((runningFocus.remainingMillis(System.currentTimeMillis()) + 59_999L) / 60_000L)
                    .coerceAtLeast(1L)
                stringResource(R.string.cis_grades_bento_focus_sub_remaining, remMin)
            } else if (todayDoneMins > 0) {
                stringResource(R.string.cis_grades_bento_focus_sub_done, todayDoneMins)
            } else {
                stringResource(R.string.cis_grades_bento_focus_sub_idle)
            }

            GradesBentoGrid(
                focusSubtitle = focusSub,
                isFocusRunning = runningFocus != null,
                competitionsCount = prefs.campusCommunityCatalog.competitions.size,
                onOpenLibrarySeats = navigateToLibrarySeats,
                onOpenLibraryCatalog = navigateToLibraryCatalog,
                onOpenFocus = navigateToFocus,
                onOpenEmptyClassrooms = navigateToEmptyClassrooms,
                onOpenCompetitions = navigateToCompetitions
            )

            // 1. 绩点汇总卡片
            GradesGpaSummaryCard(
                gpaReport = gpaReport,
                officialSnapshot = officialSnapshot,
                privacyMasked = privacyMasked,
                selectedTermFilter = selectedTermFilter,
                activeTermId = activeTermId,
                hasAttempts = attempts.isNotEmpty(),
                showSimulatorSection = showSimulatorSection,
                onToggleSimulator = { showSimulatorSection = !showSimulatorSection },
                showTrendSection = showTrendSection,
                onToggleTrend = { showTrendSection = !showTrendSection },
                simulatedNewCredits = simulatedNewCredits,
                onSimulatedNewCreditsChange = { simulatedNewCredits = it },
                simulatedNewGpa = simulatedNewGpa,
                onSimulatedNewGpaChange = { simulatedNewGpa = it },
                trendMetricIndex = trendMetricIndex,
                onTrendMetricIndexChange = { trendMetricIndex = it }
            )

            // 2. 成绩明细 / 考试安排 / 培养进度 / 选课草稿 分段切换 + 学期筛选条
            val examTabCount = remember(examSchedules, selectedTermFilter, activeTermId) {
                val targetTerm = selectedTermFilter ?: activeTermId
                examSchedules.count { it.termId == targetTerm }
            }
            XPeachSegmentedTabs(
                items = listOf(
                    stringResource(R.string.cis_grades_tab_scores, gpaReport.auditItems.size),
                    stringResource(R.string.cis_grades_tab_exams, examTabCount),
                    stringResource(R.string.cis_grades_tab_plan),
                    stringResource(R.string.cis_grades_tab_selection)
                ),
                selectedIndex = activeSubTab,
                onSelect = { activeSubTab = it }
            )

            val reducedMotion = LocalReducedMotion.current
            ReducedAnimatedVisibility(
                visible = availableTerms.isNotEmpty() && (activeSubTab == 0 || activeSubTab == 1),
                enter = expandVertically(tween(MotionTokens.durationMs(MotionTokens.ToggleMs, reducedMotion))) +
                    fadeIn(tween(MotionTokens.durationMs(MotionTokens.FastMs, reducedMotion))),
                exit = shrinkVertically(tween(MotionTokens.durationMs(MotionTokens.FastMs, reducedMotion))) +
                    fadeOut(tween(MotionTokens.durationMs(MotionTokens.FastMs, reducedMotion))),
                label = "gradesTermFilterVisibility"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_grades_filter_all_terms),
                        selected = selectedTermFilter == null,
                        onClick = { selectedTermFilter = null }
                    )
                    for (termId in availableTerms) {
                        XPeachFilterPill(
                            label = termId,
                            selected = selectedTermFilter == termId,
                            onClick = { selectedTermFilter = termId }
                        )
                    }
                }
            }

            val effectiveSelectionTermId = latestTermId.ifBlank { AcademicTermResolver.defaultTermId() }
            val selectionScope = remember(effectiveSelectionTermId) {
                SelectionScope(
                    schoolId = SchoolDirectory.HAUT_SCHOOL_ID,
                    accountId = AccountId("active-local-profile"),
                    termId = effectiveSelectionTermId.ifBlank { "current" }
                )
            }
            var hoistedSelectionDraft by remember(selectionScope) {
                mutableStateOf(SelectionDraft.empty(selectionScope))
            }

            val slideInSpec = tween<androidx.compose.ui.unit.IntOffset>(
                durationMillis = MotionTokens.durationMs(MotionTokens.MediumMs, reducedMotion),
                easing = FastOutSlowInEasing
            )
            val slideOutSpec = tween<androidx.compose.ui.unit.IntOffset>(
                durationMillis = MotionTokens.durationMs(MotionTokens.ToggleMs, reducedMotion),
                easing = FastOutSlowInEasing
            )
            val fadeInSpec = tween<Float>(MotionTokens.durationMs(MotionTokens.ToggleMs, reducedMotion))
            val fadeOutSpec = tween<Float>(MotionTokens.durationMs(MotionTokens.FastMs, reducedMotion))

            ReducedAnimatedContent(
                targetState = activeSubTab,
                transitionSpec = {
                    val direction = if (targetState >= initialState) {
                        AnimatedContentTransitionScope.SlideDirection.Start
                    } else {
                        AnimatedContentTransitionScope.SlideDirection.End
                    }
                    (slideIntoContainer(
                        towards = direction,
                        animationSpec = slideInSpec
                    ) { it / 10 } + fadeIn(fadeInSpec)) togetherWith
                        (slideOutOfContainer(
                            towards = direction,
                            animationSpec = slideOutSpec
                        ) { it / 12 } + fadeOut(fadeOutSpec))
                },
                label = "gradesSubTabTransition",
                modifier = Modifier.fillMaxWidth()
            ) { currentSubTab ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                ) {
                    when (currentSubTab) {
                        0 -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                            ) {
                                XPeachFilterPill(
                                    label = stringResource(R.string.cis_grades_filter_all_categories),
                                    selected = selectedCategoryFilter == null,
                                    compact = true,
                                    onClick = { selectedCategoryFilter = null }
                                )
                                for (cat in CourseCategory.entries) {
                                    XPeachFilterPill(
                                        label = cat.label,
                                        selected = selectedCategoryFilter == cat,
                                        compact = true,
                                        onClick = { selectedCategoryFilter = cat }
                                    )
                                }
                            }

                            val filteredAudit = remember(gpaReport.auditItems, selectedTermFilter, selectedCategoryFilter) {
                                gpaReport.auditItems.filter { item ->
                                    val att = item.selectedAttempt ?: return@filter false
                                    val termMatch = selectedTermFilter == null || att.termId == selectedTermFilter
                                    val catMatch = selectedCategoryFilter == null || att.category == selectedCategoryFilter
                                    termMatch && catMatch
                                }
                            }

                            if (filteredAudit.isNotEmpty()) {
                                XPeachCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(
                                        horizontal = SpacingTokens.Xl,
                                        vertical = SpacingTokens.Sm
                                    )
                                ) {
                                    filteredAudit.forEachIndexed { index, audit ->
                                        val att = audit.selectedAttempt ?: return@forEachIndexed
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = SpacingTokens.Lg),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = SpacingTokens.Lg),
                                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                            ) {
                                                Text(
                                                    text = att.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${att.credits} 学分 · ${att.category.label} · ${att.termId}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = if (privacyMasked) "∗∗" else att.rawGrade,
                                                    style = MaterialTheme.typography.titleLarge,
                                                    color = XPeachTheme.readablePrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = if (privacyMasked) {
                                                        "绩点 ∗.∗"
                                                    } else {
                                                        att.gradePoint?.let { "绩点 $it" } ?: att.attemptType.label
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        if (index < filteredAudit.lastIndex) {
                                            XPeachInsetDivider(verticalPadding = SpacingTokens.None)
                                        }
                                    }
                                }
                            } else {
                                CampusStateView(
                                    state = CampusViewState.Empty(
                                        title = stringResource(R.string.cis_grades_filtered_empty_title),
                                        description = stringResource(R.string.cis_grades_filtered_empty_desc),
                                        primaryAction = CampusStateAction(
                                            label = stringResource(R.string.cis_grades_action_sync_grades),
                                            onClick = navigateToImporter
                                        )
                                    ),
                                    compact = true
                                )
                            }
                        }
                        1 -> {
                            // 3B. 考试安排列表：严格区分「当前学期」与「历史学期归档」
                            if (examTermReviewAudits.isNotEmpty()) {
                                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = stringResource(
                                            R.string.cis_grades_exam_audit_warning,
                                            examTermReviewAudits.size
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            val targetExamTerm = selectedTermFilter ?: activeTermId
                            val examProjection = remember(examSchedules, targetExamTerm, selectedTermFilter) {
                                projectExamSchedulesForTerm(
                                    examSchedules = examSchedules,
                                    targetTermId = targetExamTerm,
                                    includeHistoricalArchive = selectedTermFilter == null
                                )
                            }
                            val primaryTermExams = examProjection.primaryTermExams
                            val historicalTermExams = examProjection.historicalArchivedExams

                            if (primaryTermExams.isEmpty()) {
                                CampusStateView(
                                    state = CampusViewState.Empty(
                                        title = examEmptyTitleForTerm(
                                            targetTermId = targetExamTerm,
                                            naturalTermId = naturalTermId,
                                            explicitTermFilter = selectedTermFilter
                                        ),
                                        description = examEmptySubtitleForTerm(
                                            targetTermId = targetExamTerm,
                                            naturalTermId = naturalTermId,
                                            hasHistoricalArchive = historicalTermExams.isNotEmpty()
                                        ),
                                        primaryAction = CampusStateAction(
                                            label = stringResource(R.string.cis_grades_action_go_sync),
                                            onClick = navigateToImporter
                                        )
                                    ),
                                    compact = true
                                )
                            } else {
                                XPeachCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(
                                        horizontal = SpacingTokens.Xl,
                                        vertical = SpacingTokens.Sm
                                    )
                                ) {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = SpacingTokens.Sm, bottom = SpacingTokens.Xxs),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                    ) {
                                        Text(
                                            text = if (targetExamTerm == activeTermId) {
                                                stringResource(R.string.cis_grades_exam_current_term_header, targetExamTerm)
                                            } else {
                                                stringResource(R.string.cis_grades_exam_target_term_header, targetExamTerm)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.semantics { heading() }
                                        )
                                        XPeachStatusDotText(
                                            text = stringResource(R.string.cis_grades_exam_count_badge, primaryTermExams.size)
                                        )
                                    }
                                    primaryTermExams.forEachIndexed { index, exam ->
                                        ExamScheduleRowItem(
                                            exam = exam,
                                            showTermBadge = false,
                                            navigateToMapWithRoom = navigateToMapWithRoom
                                        )
                                        if (index < primaryTermExams.lastIndex) {
                                            XPeachInsetDivider(verticalPadding = SpacingTokens.None)
                                        }
                                    }
                                }
                            }

                            if (historicalTermExams.isNotEmpty()) {
                                XPeachCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(
                                        horizontal = SpacingTokens.Xl,
                                        vertical = SpacingTokens.Md
                                    )
                                ) {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = SpacingTokens.Xs),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.cis_grades_exam_archive_header),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.semantics { heading() }
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.cis_grades_exam_archive_count,
                                                historicalTermExams.size
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)
                                    historicalTermExams.forEachIndexed { index, exam ->
                                        ExamScheduleRowItem(
                                            exam = exam,
                                            showTermBadge = true,
                                            navigateToMapWithRoom = navigateToMapWithRoom
                                        )
                                        if (index < historicalTermExams.lastIndex) {
                                            XPeachInsetDivider(verticalPadding = SpacingTokens.None)
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            AcademicPlanProgressSection(
                                attempts = attempts,
                                retakeStrategy = RetakeInclusionStrategy.HIGHEST_ATTEMPT,
                                officialSnapshot = officialSnapshot,
                                privacyMasked = privacyMasked,
                                report = state.degreeReport,
                                issue = state.degreeIssue,
                                studentMajor = studentProfile?.major,
                                competitions = prefs.campusCommunityCatalog.competitions,
                                navigateToCompetitions = navigateToCompetitions
                            )
                        }
                        else -> {
                            SelectionDraftSection(
                                scope = selectionScope,
                                draft = hoistedSelectionDraft,
                                onDraftChange = { hoistedSelectionDraft = it },
                                courses = courses,
                                scheduleRules = scheduleRules
                            )
                        }
                    }
                }
            }

            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(SpacingTokens.FloatingDockClearance)
                    .testTag("grades_dock_clearance")
            )
        }
    }
}
