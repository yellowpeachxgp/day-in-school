package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedContent
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.designsystem.tokens.TypographyTokens
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.domain.ScheduleEngine
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.domain.TimelineScheduleAdapter
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.feature.timetable.R
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.state.TimetableUiState
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteKind
import cn.edu.haut.campus.feature.timetable.state.timelineEventsForTerm
import java.time.LocalDate

@Composable
fun TimetableScreen(
    state: TimetableUiState,
    onAction: (TimetableUiAction) -> Unit,
    modifier: Modifier = Modifier,
    resetTrigger: Int = 0
) {
    when (state.status) {
        TimetableScreenStatus.LOADING,
        TimetableScreenStatus.ERROR_RETRYABLE,
        TimetableScreenStatus.ERROR_TERMINAL,
        TimetableScreenStatus.NEEDS_PERMISSION,
        TimetableScreenStatus.NEEDS_LOGIN,
        TimetableScreenStatus.UNSUPPORTED -> TimetableStatusScaffold(
            status = state.status,
            onAction = onAction,
            modifier = modifier
        )
        else -> TimetableLegacyContent(
            state = state,
            onAction = onAction,
            modifier = modifier,
            resetTrigger = resetTrigger
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimetableLegacyContent(
    state: TimetableUiState,
    onAction: (TimetableUiAction) -> Unit,
    modifier: Modifier = Modifier,
    resetTrigger: Int = 0
) {
    val fontScale = LocalDensity.current.fontScale
    val isLargeFont = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val controlShape = RoundedCornerShape(RadiusTokens.Control)

    val terms = state.terms
    val term = state.currentTerm
    val courses = state.courses
    val rules = state.scheduleRules
    val periodTimes = state.periodTimes
    val periodTimeSchemes = state.periodTimeSchemes
    val calendarOverrides = state.calendarOverrides
    val occurrenceOverrides = state.occurrenceOverrides
    val timelineEvents = state.timelineEventsForTerm(term)
    val buildings = state.buildings
    val unscheduledCourses = state.unscheduledCourses
    val pendingLegacyReviewTargets = state.pendingLegacyReviewTargets
    val restoreNotice = state.restoreNotice
    val restoreWritePending = state.pendingWrites.any { it.kind == TimetableWriteKind.RestoreCanceledGroup }
    val legacyDeletePending = state.pendingWrites.any { it.kind == TimetableWriteKind.DeleteLegacyOccurrenceOverride }

    val onNavigateToImporter: () -> Unit = { onAction(TimetableUiAction.OpenImporter) }
    val onNavigateToMapWithRoom: (String) -> Unit = { room -> onAction(TimetableUiAction.OpenMapRoom(room)) }

    val timetableClock = LocalTimetableClock.current
    val today = remember { timetableClock.today() }
    val currentActualWeek = remember(term, today, calendarOverrides) {
        term?.let { TeachingWeekCalculator.resolveDate(today, it, calendarOverrides).teachingWeek } ?: 1
    }

    val naturalId = cn.edu.haut.campus.core.model.AcademicTermResolver.defaultTermId(today)
    val naturalTerm = terms.firstOrNull { it.id == naturalId }
    val viewingOtherTerm = term != null && term.id != naturalId
    val interactionState = rememberTimetableInteractionState(currentActualWeek)
    var showUnscheduled by interactionState.showUnscheduled
    var selectedWeek by interactionState.selectedWeek
    LaunchedEffect(currentActualWeek, term?.id) {
        selectedWeek = currentActualWeek
    }
    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            selectedWeek = currentActualWeek
        }
    }

    var editingOccurrence by interactionState.editingOccurrence
    var editingMasterRule by interactionState.editingMasterRule
    var schedulingPracticalCourse by interactionState.schedulingPracticalCourse
    var showCanceledCoursesDialog by interactionState.showCanceledCoursesDialog
    var showAddCourseDialog by interactionState.showAddCourseDialog
    var showTermSwitcherDialog by interactionState.showTermSwitcherDialog
    var showPeriodScheduleEditor by interactionState.showPeriodScheduleEditor
    var confirmDeleteMasterRule by interactionState.confirmDeleteMasterRule
    var viewMode by interactionState.viewMode // 0: 周网格, 1: 周清单, 2: 总课表
    var manualSevenDayOverride by remember(selectedWeek) { mutableStateOf<Boolean?>(null) }
    val openOccurrenceEditor: (ClassOccurrence) -> Unit = { occurrence ->
        term?.id?.let { ownerTermId ->
            editingOccurrence = TimetableEditingOccurrence(
                occurrence = occurrence,
                ownerTermId = ownerTermId
            )
        }
    }

    // 已取消分组语义（与恢复一致）：
    // - 新版跨日调课（moveId != null）按 moveId 折叠为一个原子恢复动作；
    // - 普通停课（无 moveId、非「已调至」reason）按 日期+真实课程 折叠；
    // - 旧版模糊调课（无 moveId、reason 为「已调至 …」）逐项单列并标注「待核对」，
    //   避免同日同课程的独立调课被错误合并，也避免误删可能不相关的调入目标。
    val termCanceledGroups = remember(occurrenceOverrides, term?.id, rules) {
        val ruleMap = rules.associateBy { it.id }
        val canceledRows = occurrenceOverrides
            .filter {
                it.termId == term?.id &&
                    it.canceled &&
                    it.reason?.startsWith("MERGED_INTO:") != true
            }
        val movedGroups = canceledRows
            .filter { !it.moveId.isNullOrBlank() }
            .groupBy { it.moveId!! }
            .values
            .map { rows ->
                rows.sortedBy { ov ->
                    ov.courseRuleId?.let { rId -> ruleMap[rId]?.startPeriod } ?: ov.startPeriod ?: 99
                }
            }
        val legacyMoveRows = canceledRows
            .filter { it.moveId.isNullOrBlank() && it.reason?.startsWith("已调至 ") == true }
            .map { listOf(it) }
        val plainGroups = canceledRows
            .filter { it.moveId.isNullOrBlank() && it.reason?.startsWith("已调至 ") != true }
            .groupBy { ov ->
                val resolvedCourseId = ov.courseId ?: ov.courseRuleId?.let { ruleMap[it]?.courseId } ?: ov.id
                ov.date to resolvedCourseId
            }
            .values
            .map { it.sortedBy { ov -> ov.courseRuleId?.let { rId -> ruleMap[rId]?.startPeriod } ?: ov.startPeriod ?: 99 } }
        (movedGroups + legacyMoveRows + plainGroups)
            .sortedByDescending { it.first().date }
    }
    val termCanceledOverrides = remember(termCanceledGroups) {
        termCanceledGroups.map { it.first() }
    }

    val prevWeekLabel = stringResource(R.string.cis_timetable_action_prev_week)
    val nextWeekLabel = stringResource(R.string.cis_timetable_action_next_week)
    val maxWeekCount = term?.weekCount ?: 20

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
    ) {
        // 严格遵守视觉指南 §2.1：TopBar 右侧最多 2 个图标按钮 + 最多 1 个临时上下文胶囊
        XPeachTopBar(
            title = if (viewMode == 2) {
                stringResource(R.string.cis_timetable_master_title)
            } else {
                stringResource(R.string.cis_timetable_week_title, selectedWeek)
            },
            subtitle = term?.displayName ?: "选择学期",
            badgeText = if (viewMode == 2) {
                stringResource(R.string.cis_timetable_badge_all_term)
            } else if (selectedWeek == currentActualWeek) {
                stringResource(R.string.cis_timetable_badge_current_week)
            } else {
                null
            },
            onSubtitleClick = { showTermSwitcherDialog = true },
            actions = {
                if (viewMode != 2 && selectedWeek != currentActualWeek) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_timetable_action_back_current_week),
                        selected = true,
                        compact = true,
                        onClick = { selectedWeek = currentActualWeek }
                    )
                }
                XPeachIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.cis_timetable_action_add_course),
                    onClick = { showAddCourseDialog = true }
                )
                XPeachIconButton(
                    icon = Icons.Default.CloudDownload,
                    contentDescription = stringResource(R.string.cis_timetable_action_import),
                    onClick = onNavigateToImporter
                )
            }
        )

        Box(modifier = Modifier.padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xs)) {
            XPeachSegmentedTabs(
                items = listOf("周网格", "周清单", "总课表"),
                selectedIndex = viewMode,
                onSelect = { viewMode = it }
            )
        }

        // 周次切换与作息快捷工具栏（48dp 无障碍触控热区，大字号自动折行不挤压顶栏标题）
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xxs)
                .semantics { isTraversalGroup = true },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            if (viewMode != 2) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Box(
                        modifier = Modifier
                            .testTag("timetable_prev_week_button")
                            .defaultMinSize(
                                minWidth = TouchTargetTokens.MinInteractive,
                                minHeight = TouchTargetTokens.MinInteractive
                            )
                            .clip(RoundedCornerShape(RadiusTokens.Md))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .semantics(mergeDescendants = true) {
                                contentDescription = prevWeekLabel
                            }
                            .clickable(enabled = selectedWeek > 1, role = Role.Button) {
                                if (selectedWeek > 1) selectedWeek--
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = null,
                            tint = if (selectedWeek > 1) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(SizeTokens.IconMd)
                        )
                    }
                    Text(
                        text = stringResource(R.string.cis_timetable_week_title, selectedWeek),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = SpacingTokens.Xs)
                    )
                    Box(
                        modifier = Modifier
                            .testTag("timetable_next_week_button")
                            .defaultMinSize(
                                minWidth = TouchTargetTokens.MinInteractive,
                                minHeight = TouchTargetTokens.MinInteractive
                            )
                            .clip(RoundedCornerShape(RadiusTokens.Md))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .semantics(mergeDescendants = true) {
                                contentDescription = nextWeekLabel
                            }
                            .clickable(enabled = selectedWeek < maxWeekCount, role = Role.Button) {
                                if (selectedWeek < maxWeekCount) selectedWeek++
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = if (selectedWeek < maxWeekCount) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(SizeTokens.IconMd)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive),
                contentAlignment = Alignment.CenterEnd
            ) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_timetable_action_period_schedule),
                    selected = false,
                    compact = true,
                    onClick = { showPeriodScheduleEditor = true }
                )
            }
        }

        TimetableStatusBanner(
            status = state.status,
            onAction = onAction,
            modifier = Modifier.padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xs)
        )

        if (viewingOtherTerm && term != null) {
            CampusTextButton(
                label = if (naturalTerm != null) "正在查看其他学期 · 回本学期" else "本学期暂无数据，前往导入",
                onClick = {
                    if (naturalTerm != null) onAction(TimetableUiAction.SelectCurrentTerm(naturalId))
                    else onNavigateToImporter()
                }
            )
        }
        val pendingCourses = unscheduledCourses.filter { it.termId == term?.id }
        ReducedAnimatedVisibility(
            visible = pendingCourses.isNotEmpty(),
            enter = expandVertically(tween(MotionTokens.MediumMs)) + fadeIn(tween(MotionTokens.ToggleMs)),
            exit = shrinkVertically(tween(MotionTokens.ToggleMs)) + fadeOut(tween(MotionTokens.FastMs))
        ) {
            val practicalBannerMod = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xs)
                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                .clip(controlShape)
                .background(XPeachTheme.secondaryAccentCardColor)
                .then(
                    if (XPeachTheme.isLiquidGlass) {
                        Modifier.border(BorderTokens.Cream, XPeachTheme.specularRimBrush(), controlShape)
                    } else {
                        Modifier
                    }
                )
                .clickable(role = Role.Button) { showUnscheduled = true }
                .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md)
            FlowRow(
                modifier = practicalBannerMod,
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = "${pendingCourses.size} 门实践课时间待定（可自定义排课时间）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "设置时间 ▸",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = XPeachTheme.readablePrimary
                )
            }
        }
        ReducedAnimatedVisibility(
            visible = termCanceledOverrides.isNotEmpty(),
            enter = expandVertically(tween(MotionTokens.MediumMs)) + fadeIn(tween(MotionTokens.ToggleMs)),
            exit = shrinkVertically(tween(MotionTokens.ToggleMs)) + fadeOut(tween(MotionTokens.FastMs))
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Compact)
                    .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                    .clip(controlShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .clickable(role = Role.Button) { showCanceledCoursesDialog = true }
                    .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = "本学期有 ${termCanceledOverrides.size} 节课已设为单日停课",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "恢复上课 ▸",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = XPeachTheme.readablePrimary
                )
            }
        }
        if (showUnscheduled) {
            XPeachAlertDialog(
                onDismissRequest = { showUnscheduled = false },
                title = {
                    Text(
                        text = "时间待定实践课程 (${pendingCourses.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Text(
                            text = "以下实践/集中课程教务未安排固定节次，点击「设置时间」可将其排入课表与提醒",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        for (course in pendingCourses) {
                            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(end = SpacingTokens.Md),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                    ) {
                                        Text(
                                            text = course.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                course.teacher?.takeIf { it.isNotBlank() }?.let { "教师：$it" },
                                                course.rawWeeks.takeIf { it.isNotBlank() }?.let { "周次：$it" },
                                                course.creditPlain?.takeIf { it.isNotBlank() }?.let { "${it}学分" },
                                                course.category.takeIf { it.isNotBlank() }
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    XPeachFilterPill(
                                        label = "设置时间",
                                        selected = true,
                                        compact = true,
                                        onClick = {
                                            showUnscheduled = false
                                            schedulingPracticalCourse = course
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    CampusTextButton(
                        label = "关闭",
                        onClick = { showUnscheduled = false }
                    )
                }
            )
        }
        val periodEditorTerm = term
        if (showPeriodScheduleEditor && periodEditorTerm != null) {
            PeriodScheduleSchemeEditorDialog(
                term = periodEditorTerm,
                periodTimes = periodTimes,
                schemes = periodTimeSchemes,
                writeCompletions = state.writeCompletions,
                onDismiss = { showPeriodScheduleEditor = false },
                onAction = onAction
            )
        }
        if (showCanceledCoursesDialog) {
            val courseById = remember(courses) { courses.associateBy { it.id } }
            val ruleById = remember(rules) { rules.associateBy { it.id } }
            XPeachAlertDialog(
                onDismissRequest = { if (!restoreWritePending) showCanceledCoursesDialog = false },
                title = {
                    Text(
                        text = "单日停课记录 (${termCanceledOverrides.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        if (termCanceledOverrides.isEmpty()) {
                            Text(
                                text = "当前没有已设单日停课的记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "点击「恢复上课」可立即恢复该日排课、桌面小组件与课前提醒",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            restoreNotice?.let { notice ->
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            for (group in termCanceledGroups) {
                                val ov = group.first()
                                val restoreWriteLifecycle = rememberTimetableWriteLifecycle(
                                    key = "restore-group-" + (ov.moveId ?: group.joinToString("+") { it.id }),
                                    writeCompletions = state.writeCompletions,
                                    onConsumeCompletion = { token ->
                                        onAction(TimetableUiAction.ConsumeWriteCompletion(token))
                                    }
                                )
                                val groupRules = group.mapNotNull { g -> g.courseRuleId?.let { ruleById[it] } }
                                val r = groupRules.firstOrNull()
                                val minSp = groupRules.minOfOrNull { it.startPeriod } ?: ov.startPeriod
                                val maxEp = groupRules.maxOfOrNull { it.endPeriod } ?: ov.endPeriod
                                val c = (ov.courseId ?: r?.courseId)?.let { courseById[it] }
                                val isMoveGroup = !ov.moveId.isNullOrBlank()
                                val isLegacyMove = ov.moveId.isNullOrBlank() &&
                                    ov.reason?.startsWith("已调至 ") == true
                                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(end = SpacingTokens.Md),
                                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                        ) {
                                            Text(
                                                text = c?.name ?: "课程记录",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = buildString {
                                                    append("${ov.date} (${ov.date.dayOfWeek.ChineseLabel})")
                                                    if (minSp != null && maxEp != null) {
                                                        append(" · 第${minSp}-${maxEp}节")
                                                    }
                                                    val roomLabel = r?.rawRoom ?: ov.room
                                                    if (!roomLabel.isNullOrBlank()) {
                                                        append(" · $roomLabel")
                                                    }
                                                    if (isMoveGroup) {
                                                        append(" · 已调出，恢复将撤销本次调课")
                                                    } else if (isLegacyMove) {
                                                        append(" · 旧版调课记录·待核对")
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isLegacyMove) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        XPeachFilterPill(
                                            label = if (restoreWriteLifecycle.pending) "恢复中…" else "恢复上课",
                                            selected = true,
                                            compact = true,
                                            modifier = Modifier.alpha(if (restoreWriteLifecycle.pending) 0.58f else 1f),
                                            onClick = {
                                                if (!restoreWriteLifecycle.pending) {
                                                    // 点击瞬间冻结组内行与覆盖快照；token 只关联本次恢复，同 kind 结果不错位。
                                                    val writeToken = restoreWriteLifecycle.begin(TimetableWriteKind.RestoreCanceledGroup)
                                                    onAction(
                                                        TimetableUiAction.RestoreCanceledGroup(
                                                            termId = term?.id,
                                                            groupRows = group.toList(),
                                                            occurrenceOverrides = occurrenceOverrides,
                                                            writeToken = writeToken
                                                        )
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    restoreWriteLifecycle.errorMessage?.let { message ->
                                        Text(
                                            text = message,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    CampusTextButton(
                        label = "关闭",
                        onClick = { showCanceledCoursesDialog = false },
                        enabled = !restoreWritePending
                    )
                }
            )
        }

        // 旧版模糊调课恢复后的待核对目标：源停课已恢复，列出疑似调入目标由用户逐项决定删除或保留
        if (pendingLegacyReviewTargets.isNotEmpty()) {
            XPeachAlertDialog(
                onDismissRequest = { if (!legacyDeletePending) onAction(TimetableUiAction.ClearLegacyReviewTargets) },
                title = { Text("核对旧版调课调入记录") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Text(
                            text = "该停课记录来自旧版调课，源时段已恢复。以下调入记录可能与之关联，请逐条确认是否删除（删除后不再重复排课）；不确定时可保留待核对。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        for (target in pendingLegacyReviewTargets) {
                            val targetCourse = target.courseId?.let { cid -> courses.firstOrNull { it.id == cid } }
                            val deleteWriteLifecycle = rememberTimetableWriteLifecycle(
                                key = "legacy-delete-" + target.id,
                                writeCompletions = state.writeCompletions,
                                onConsumeCompletion = { token ->
                                    onAction(TimetableUiAction.ConsumeWriteCompletion(token))
                                }
                            )
                            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(end = SpacingTokens.Md),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                    ) {
                                        Text(
                                            text = targetCourse?.name ?: "课程记录",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = buildString {
                                                append("调入 ${target.date} (${target.date.dayOfWeek.ChineseLabel})")
                                                if (target.startPeriod != null && target.endPeriod != null) {
                                                    append(" · 第${target.startPeriod}-${target.endPeriod}节")
                                                }
                                                target.room?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    XPeachFilterPill(
                                        label = if (deleteWriteLifecycle.pending) "删除中…" else "删除",
                                        selected = false,
                                        compact = true,
                                        modifier = Modifier.alpha(if (deleteWriteLifecycle.pending) 0.58f else 1f),
                                        onClick = {
                                            if (!deleteWriteLifecycle.pending) {
                                                val writeToken = deleteWriteLifecycle.begin(TimetableWriteKind.DeleteLegacyOccurrenceOverride)
                                                onAction(
                                                    TimetableUiAction.DeleteLegacyOccurrenceOverride(
                                                        overrideId = target.id,
                                                        writeToken = writeToken
                                                    )
                                                )
                                            }
                                        }
                                    )
                                }
                                deleteWriteLifecycle.errorMessage?.let { message ->
                                    Text(
                                        text = message,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    CampusTextButton(
                        label = "保留待核对",
                        onClick = { onAction(TimetableUiAction.ClearLegacyReviewTargets) },
                        enabled = !legacyDeletePending
                    )
                }
            )
        }

        val currentTermRuleCount = remember(term?.id, rules) {
            rules.count { it.termId == term?.id }
        }
        val otherTermsWithCourses = remember(terms, term?.id, rules) {
            terms.filter { t -> t.id != term?.id && rules.any { it.termId == t.id } }
        }

        ReducedAnimatedVisibility(
            visible = currentTermRuleCount == 0 && otherTermsWithCourses.isNotEmpty(),
            enter = expandVertically(tween(MotionTokens.MediumMs)) + fadeIn(tween(MotionTokens.ToggleMs)),
            exit = shrinkVertically(tween(MotionTokens.ToggleMs)) + fadeOut(tween(MotionTokens.FastMs))
        ) {
            val targetOtherTerm = otherTermsWithCourses.firstOrNull()
            if (targetOtherTerm != null) {
                val quickTermWriteLifecycle = rememberTimetableWriteLifecycle(
                    key = "quick-term-switch-" + targetOtherTerm.id,
                    writeCompletions = state.writeCompletions,
                    onConsumeCompletion = { token ->
                        onAction(TimetableUiAction.ConsumeWriteCompletion(token))
                    }
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xs)
                        .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                        .clip(controlShape)
                        .background(XPeachTheme.primaryAccentCardColor)
                        .then(
                            if (XPeachTheme.isLiquidGlass) {
                                Modifier.border(BorderTokens.Cream, XPeachTheme.specularRimBrush(), controlShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(enabled = !quickTermWriteLifecycle.pending, role = Role.Button) {
                            if (otherTermsWithCourses.size == 1) {
                                val writeToken = quickTermWriteLifecycle.begin(TimetableWriteKind.SelectCurrentTerm)
                                onAction(TimetableUiAction.SelectCurrentTerm(targetOtherTerm.id, writeToken = writeToken))
                            } else {
                                showTermSwitcherDialog = true
                            }
                        }
                        .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = quickTermWriteLifecycle.errorMessage
                            ?: "所选学期无排课 · ${state.examsByTerm[term?.id] ?: 0} 场考试",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (quickTermWriteLifecycle.errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = if (quickTermWriteLifecycle.pending) "切换中…" else "查看其他学期 ▸",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.readablePrimary
                    )
                }
            }
        }

        ReducedAnimatedContent(
            targetState = viewMode to selectedWeek,
            transitionSpec = {
                val (initMode, initWeek) = initialState
                val (targetMode, targetWeek) = targetState
                val forward = if (initMode != targetMode) {
                    targetMode >= initMode
                } else {
                    targetWeek >= initWeek
                }
                val direction = if (forward) {
                    AnimatedContentTransitionScope.SlideDirection.Start
                } else {
                    AnimatedContentTransitionScope.SlideDirection.End
                }
                (slideIntoContainer(
                    towards = direction,
                    animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
                ) { it / 10 } + fadeIn(tween(MotionTokens.ToggleMs))) togetherWith
                    (slideOutOfContainer(
                        towards = direction,
                        animationSpec = tween(MotionTokens.ToggleMs, easing = FastOutSlowInEasing)
                    ) { it / 12 } + fadeOut(tween(MotionTokens.FastMs)))
            },
            label = "timetableViewWeekTransition",
            modifier = Modifier.fillMaxSize()
        ) { (activeMode, activeWeek) ->
            val activeWeekDates = remember(term, activeWeek) {
                term?.let { TeachingWeekCalculator.datesOfTeachingWeek(it, activeWeek) }
                    ?: (0L..6L).map { today.plusDays(it) }
            }
            val activeWeekOccurrencesMap = remember(
                activeWeek,
                term,
                timelineEvents,
                courses,
                rules,
                periodTimes,
                calendarOverrides,
                occurrenceOverrides,
                buildings
            ) {
                val activeTerm = term ?: return@remember emptyMap<LocalDate, List<ClassOccurrence>>()
                activeWeekDates.associateWith { date ->
                    TimelineScheduleAdapter.resolveOccurrencesForDateFromEvents(
                        date = date,
                        events = timelineEvents,
                        term = activeTerm,
                        periodTimes = periodTimes,
                        courses = courses,
                        rules = rules,
                        calendarOverrides = calendarOverrides,
                        occurrenceOverrides = occurrenceOverrides,
                        buildings = buildings
                    )
                }
            }

            when (activeMode) {
                1 -> {
                    TimetableWeekListView(
                        weekDates = activeWeekDates,
                        today = today,
                        weekOccurrencesMap = activeWeekOccurrencesMap,
                        onEditOccurrence = openOccurrenceEditor,
                        onNavigateToMapWithRoom = onNavigateToMapWithRoom
                    )
                }
                2 -> {
                    RawMasterTimetableView(
                        termDisplayName = term?.displayName ?: "当前学期",
                        termId = term?.id,
                        courses = courses,
                        rules = rules,
                        unscheduledCourses = pendingCourses,
                        canceledOverridesCount = termCanceledOverrides.size,
                        onAddManualCourse = { showAddCourseDialog = true },
                        onEditRule = { editingMasterRule = it },
                        onScheduleUnscheduledCourse = { schedulingPracticalCourse = it },
                        onOpenCanceledCourses = { showCanceledCoursesDialog = true },
                        onNavigateToImporter = onNavigateToImporter,
                        onNavigateToMapWithRoom = onNavigateToMapWithRoom
                    )
                }
                else -> {
                    val hasWeekendClasses = remember(activeWeekDates, activeWeekOccurrencesMap) {
                        activeWeekDates.drop(5).any { activeWeekOccurrencesMap[it].orEmpty().isNotEmpty() }
                    }
                    val showSevenDays = manualSevenDayOverride ?: hasWeekendClasses
                    val visibleDates = remember(activeWeekDates, showSevenDays) {
                        if (showSevenDays) activeWeekDates else activeWeekDates.take(5)
                    }
                    val periodAxisWidth = if (isLargeFont) {
                        SizeTokens.Size64
                    } else {
                        TouchTargetTokens.MinInteractive
                    }
                    val toggleDaysA11y = stringResource(
                        if (showSevenDays) {
                            R.string.cis_timetable_toggle_to_5_days_a11y
                        } else {
                            R.string.cis_timetable_toggle_to_7_days_a11y
                        }
                    )

                    // 宽阔课表卡片容器（自适应 5日/7日 + 课程名与底部教室胶囊分层解耦 + Liquid Glass 磨砂折射支持）
                    val sheetShape = RoundedCornerShape(
                        topStart = RadiusTokens.LiquidCard,
                        topEnd = RadiusTokens.LiquidCard
                    )
                    val sheetBgColor = if (XPeachTheme.isLiquidGlass || XPeachTheme.hasActiveBackdrop) {
                        MaterialTheme.colorScheme.surface.copy(
                            alpha = (XPeachTheme.glassCardAlpha * 0.90f).coerceIn(0.62f, 0.94f)
                        )
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Xs)
                            .clip(sheetShape)
                            .background(sheetBgColor)
                            .then(
                                if (XPeachTheme.isLiquidGlass) {
                                    Modifier.border(
                                        BorderTokens.LiquidCardRim,
                                        XPeachTheme.specularRimBrush(intensity = 1.0f),
                                        sheetShape
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        // 顶部星期栏（左上角 48dp 无障碍热区一键切换 5日/7日，无周末课时自动展开 5 列大宽格）
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = SpacingTokens.Sm, horizontal = SpacingTokens.Xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .testTag("timetable_day_count_toggle")
                                    .width(periodAxisWidth)
                                    .defaultMinSize(
                                        minWidth = TouchTargetTokens.MinInteractive,
                                        minHeight = TouchTargetTokens.MinInteractive
                                    )
                                    .clip(RoundedCornerShape(RadiusTokens.Sm))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = toggleDaysA11y
                                    }
                                    .clickable(role = Role.Button) { manualSevenDayOverride = !showSevenDays }
                                    .padding(vertical = SpacingTokens.Xs),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = dateMonthLabel(activeWeekDates.firstOrNull()),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = XPeachTheme.readablePrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = if (showSevenDays) "7日▾" else "5日▾",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            for (date in visibleDates) {
                                val isToday = date == today
                                val dayCount = activeWeekOccurrencesMap[date].orEmpty().size
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = SpacingTokens.Hairline)
                                        .clip(RoundedCornerShape(RadiusTokens.Md))
                                        .background(
                                            if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent
                                        )
                                        .padding(vertical = SpacingTokens.Xs),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = date.dayOfWeek.ChineseLabel.replace("周", ""),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = if (isLargeFont) "${date.dayOfMonth}" else date.format(SHORT_DATE_FMT),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isToday) {
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                                        } else if (dayCount > 0) {
                                            XPeachTheme.readablePrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        XPeachInsetDivider(verticalPadding = SpacingTokens.None)

                        // 1-10/12 节高透气网格（行高随 fontScale 自适应增大 + 午休/晚间视觉分段线 + 底部 Dock 避让）
                        val baseSlotHeight = if (showSevenDays) {
                            SizeTokens.Size64 + SpacingTokens.Xs
                        } else {
                            SizeTokens.Size72
                        }
                        val slotHeightDp = if (isLargeFont) {
                            baseSlotHeight * fontScale.coerceIn(1f, 1.6f)
                        } else {
                            baseSlotHeight
                        }
                        val maxOccEndPeriod = remember(activeWeekOccurrencesMap) {
                            activeWeekOccurrencesMap.values.flatten().maxOfOrNull { it.endPeriod } ?: 10
                        }
                        val displayedPeriodMap = remember(activeWeekDates, term, periodTimes) {
                            val weekStart = activeWeekDates.firstOrNull()
                            val activeTerm = term
                            if (activeTerm == null || weekStart == null) {
                                emptyMap()
                            } else {
                                ScheduleEngine.periodMapForDate(weekStart, activeTerm, periodTimes)
                            }
                        }
                        val maxPeriods = maxOf(
                            10,
                            displayedPeriodMap.keys.maxOrNull() ?: 10,
                            maxOccEndPeriod
                        )
                        val periodByNo = displayedPeriodMap

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = SpacingTokens.Xs, vertical = SpacingTokens.Xs)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.width(periodAxisWidth)
                                ) {
                                    for (p in 1..maxPeriods) {
                                        val pt = periodByNo[p]
                                        val isSectionEnd = p == 4 || p == 8
                                        Box(
                                            modifier = Modifier
                                                .height(slotHeightDp)
                                                .fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = "$p",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                if (pt != null) {
                                                    Text(
                                                        text = pt.startLocalTime.format(PERIOD_TIME_FMT),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (isSectionEnd) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(BorderTokens.ChartGuide)
                                                        .align(Alignment.BottomCenter)
                                                        .background(XPeachTheme.readablePrimary.copy(alpha = 0.22f))
                                                )
                                            }
                                        }
                                    }
                                }

                                for (date in visibleDates) {
                                    val dayOccurrences = activeWeekOccurrencesMap[date].orEmpty()
                                    val isToday = date == today
                                    val groupedBySlot = remember(dayOccurrences) {
                                        dayOccurrences
                                            .sortedBy { it.startPeriod }
                                            .groupBy { it.startPeriod to it.endPeriod }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(slotHeightDp * maxPeriods)
                                            .clip(RoundedCornerShape(RadiusTokens.Sm))
                                            .background(
                                                if (isToday) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f)
                                                else Color.Transparent
                                            )
                                    ) {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            for (p in 1..maxPeriods) {
                                                val isSectionEnd = p == 4 || p == 8
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(slotHeightDp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(if (isSectionEnd) BorderTokens.ChartGuide else BorderTokens.Hairline)
                                                            .align(Alignment.BottomCenter)
                                                            .background(
                                                                if (isSectionEnd) {
                                                                    XPeachTheme.readablePrimary.copy(alpha = 0.22f)
                                                                } else {
                                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                                                                }
                                                            )
                                                    )
                                                }
                                            }
                                        }

                                        for ((_, slotGroup) in groupedBySlot) {
                                            val occ = slotGroup.first()
                                            val overlapExtra = slotGroup.size - 1
                                            val span = (occ.endPeriod - occ.startPeriod + 1).coerceAtLeast(1)
                                            val topOffset = slotHeightDp * (occ.startPeriod - 1)
                                            val blockHeight = slotHeightDp * span
                                            val accentColor = XPeachTheme.courseAccent(occ.colorArgb)
                                            val blockBg = XPeachTheme.courseContainer(occ.colorArgb, active = isToday)
                                            val blockBorder = XPeachTheme.courseBorder(occ.colorArgb, active = isToday)
                                            val compactRoom = if (isLargeFont) {
                                                formatLargeFontCompactGridRoom(occ.rawRoom)
                                            } else {
                                                formatCompactGridRoom(occ.rawRoom, compact = showSevenDays)
                                            }
                                            val cellShape = RoundedCornerShape(
                                                if (showSevenDays) RadiusTokens.Md else RadiusTokens.Control
                                            )
                                            val cellA11y = stringResource(
                                                R.string.cis_timetable_course_cell_a11y,
                                                occ.courseName,
                                                occ.startPeriod,
                                                occ.endPeriod,
                                                occ.rawRoom
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .offset(y = topOffset)
                                                    .height(blockHeight)
                                                    .padding(
                                                        horizontal = if (showSevenDays) SpacingTokens.Hairline else SpacingTokens.Xxs,
                                                        vertical = SpacingTokens.Xxs
                                                    )
                                                    .clip(cellShape)
                                                    .background(blockBg)
                                                    .border(BorderTokens.Fresh, blockBorder, cellShape)
                                                    .semantics(mergeDescendants = true) {
                                                        contentDescription = cellA11y
                                                    }
                                                    .clickable(role = Role.Button) { openOccurrenceEditor(occ) }
                                            ) {
                                                Column(modifier = Modifier.fillMaxSize()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(SizeTokens.IndicatorThin)
                                                            .background(accentColor)
                                                    )
                                                    Column(
                                                        verticalArrangement = Arrangement.SpaceBetween,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(
                                                                horizontal = if (showSevenDays) SpacingTokens.Compact else SpacingTokens.Sm,
                                                                vertical = SpacingTokens.Xs
                                                            )
                                                    ) {
                                                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                                                            Text(
                                                                text = occ.courseName,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                style = if (showSevenDays || isLargeFont) {
                                                                    MaterialTheme.typography.labelSmall.copy(
                                                                        fontWeight = FontWeight.Bold,
                                                                        lineHeight = TypographyTokens.CompactLabelLineHeight
                                                                    )
                                                                } else {
                                                                    MaterialTheme.typography.labelMedium.copy(
                                                                        fontWeight = FontWeight.Bold,
                                                                        lineHeight = TypographyTokens.LabelSmallLineHeight
                                                                    )
                                                                },
                                                                maxLines = if (isLargeFont) {
                                                                    if (span >= 3) 4 else 3
                                                                } else if (span >= 3) {
                                                                    6
                                                                } else if (showSevenDays) {
                                                                    4
                                                                } else {
                                                                    5
                                                                },
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            if (!showSevenDays && (!isLargeFont || span >= 3) && !occ.teacher.isNullOrBlank() && overlapExtra == 0) {
                                                                Text(
                                                                    text = occ.teacher!!,
                                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                                        fontSize = TypographyTokens.CompactLabelSize,
                                                                        lineHeight = TypographyTokens.MicroLineHeight
                                                                    ),
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            if (overlapExtra > 0) {
                                                                Text(
                                                                    text = "+${overlapExtra}门重课",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = accentColor,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    maxLines = 1
                                                                )
                                                            }
                                                        }

                                                        if (compactRoom.isNotBlank()) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .clip(
                                                                        RoundedCornerShape(
                                                                            if (showSevenDays) RadiusTokens.Xxs else RadiusTokens.Xs
                                                                        )
                                                                    )
                                                                    .background(accentColor.copy(alpha = 0.13f))
                                                                    .padding(
                                                                        horizontal = if (showSevenDays) SpacingTokens.Compact else SpacingTokens.Xs,
                                                                        vertical = SpacingTokens.Xxs
                                                                    )
                                                            ) {
                                                                Text(
                                                                    text = compactRoom,
                                                                    color = accentColor,
                                                                    style = if (showSevenDays) {
                                                                        MaterialTheme.typography.labelSmall.copy(
                                                                            fontSize = TypographyTokens.CompactLabelSize,
                                                                            fontWeight = FontWeight.SemiBold,
                                                                            lineHeight = TypographyTokens.MicroTightLineHeight
                                                                        )
                                                                    } else {
                                                                        MaterialTheme.typography.labelSmall.copy(
                                                                            fontWeight = FontWeight.SemiBold,
                                                                            lineHeight = TypographyTokens.CompactLabelLineHeight
                                                                        )
                                                                    },
                                                                    maxLines = if (isLargeFont) 1 else 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(
                                modifier = Modifier
                                    .testTag("timetable_grid_dock_clearance")
                                    .navigationBarsPadding()
                                    .height(SpacingTokens.FloatingDockClearance)
                            )
                        }
                    }
                }
            }
        }
    }

    TimetableEditingDialogs(
        editingOccurrence = editingOccurrence,
        onEditingOccurrenceDismiss = { editingOccurrence = null },
        editingMasterRule = editingMasterRule,
        onEditingMasterRuleDismiss = { editingMasterRule = null },
        confirmDeleteMasterRule = confirmDeleteMasterRule,
        onConfirmDeleteMasterRuleChange = { confirmDeleteMasterRule = it },
        schedulingPracticalCourse = schedulingPracticalCourse,
        schedulingPracticalCourseIsCurrent = schedulingPracticalCourse?.let {
            it.termId == term?.id && it in unscheduledCourses
        } ?: true,
        onSchedulingPracticalCourseDismiss = { schedulingPracticalCourse = null },
        showAddCourseDialog = showAddCourseDialog,
        onAddCourseDialogDismiss = { showAddCourseDialog = false },
        showTermSwitcherDialog = showTermSwitcherDialog,
        onTermSwitcherDialogDismiss = { showTermSwitcherDialog = false },
        term = term,
        terms = terms,
        examsByTerm = state.examsByTerm,
        courses = courses,
        rules = rules,
        today = today,
        writeCompletions = state.writeCompletions,
        onAction = onAction,
        onNavigateToImporter = onNavigateToImporter,
        onNavigateToMapWithRoom = onNavigateToMapWithRoom
    )
}

/** 大字号周网格教室简称：先经 [formatCompactGridRoom] 规整校区与楼宇前缀，再取空格末段。 */
internal fun formatLargeFontCompactGridRoom(rawRoom: String): String {
    val normalized = formatCompactGridRoom(rawRoom, compact = true).trim()
    return normalized.substringAfterLast(' ').ifBlank { normalized }
}
