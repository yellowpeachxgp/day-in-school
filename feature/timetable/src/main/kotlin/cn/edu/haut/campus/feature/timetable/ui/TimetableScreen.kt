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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.unit.Density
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
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.domain.ScheduleEngine
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.domain.TimelineScheduleAdapter
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.feature.timetable.R
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.state.TimetableUiState
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteKind
import cn.edu.haut.campus.feature.timetable.state.timelineEventsForTerm
import java.time.LocalDate
import kotlinx.coroutines.delay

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
    val eventsByDate = remember(timelineEvents) {
        timelineEvents.groupBy { it.start.atZone(it.zone).toLocalDate() }
    }
    val buildings = state.buildings
    val unscheduledCourses = state.unscheduledCourses
    val pendingLegacyReviewTargets = state.pendingLegacyReviewTargets
    val restoreNotice = state.restoreNotice
    val restoreWritePending = state.pendingWrites.any { it.kind == TimetableWriteKind.RestoreCanceledGroup }
    val legacyDeletePending = state.pendingWrites.any { it.kind == TimetableWriteKind.DeleteLegacyOccurrenceOverride }

    val onNavigateToImporter: () -> Unit = { onAction(TimetableUiAction.OpenImporter) }
    val onNavigateToMapWithRoom: (String) -> Unit = { room -> onAction(TimetableUiAction.OpenMapRoom(room)) }

    val timetableClock = LocalTimetableClock.current
    var today by remember(timetableClock) { mutableStateOf(timetableClock.today()) }
    var now by remember(timetableClock) { mutableStateOf(timetableClock.now()) }
    LaunchedEffect(timetableClock) {
        while (now != null) {
            delay((60L - (now?.second ?: 0)) * 1000L)
            today = timetableClock.today()
            now = timetableClock.now()
        }
    }
    // 网格按实际日期翻页，调休只改变当天课程，不能把「回本周」带到被借用的教学周。
    val calendarWeek = term?.let { TeachingWeekCalculator.calculateRawTeachingWeek(today, it) }
    val currentActualWeek = calendarWeek ?: 1
    var showWeekPicker by remember { mutableStateOf(false) }
    var compact by remember { mutableStateOf(true) }
    var enlarged by remember { mutableStateOf(false) }
    val textScale = if (enlarged) fontScale * 1.2f else fontScale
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

    val termCanceledGroups = remember(occurrenceOverrides, term, timelineEvents) {
        val rows = occurrenceOverrides.filter { it.termId == term?.id }
        val canceled = timelineEvents.filter { it.status == cn.edu.haut.campus.core.timeline.EventStatus.CANCELLED_TODAY }
            .map { cn.edu.haut.campus.core.timeline.CourseOccurrenceTimelineMetadata.decode(it) }
        // 连堂只按投影的成员恢复，同一门课在同一天的独立时段不能一起删除。
        val stops = rows.filter {
            it.canceled && it.moveId.isNullOrBlank() && it.reason?.startsWith("MERGED_INTO:") != true
        }.groupBy { row ->
            val occurrence = canceled.firstOrNull {
                it.date == row.date && row.courseRuleId?.let { id -> id in it.mergedRuleIds } == true
            }
            if (row.reason?.startsWith("已调至 ") == true) row.id else occurrence?.occurrenceId ?: row.id
        }.values
        val moves = rows.filter {
            !it.moveId.isNullOrBlank() && it.moveRole == OccurrenceOverride.MOVE_ROLE_SOURCE
        }.groupBy { it.moveId }.values
        val edits = rows.filter { !it.canceled && it.moveId.isNullOrBlank() && it.courseRuleId != null }.map { main ->
            listOf(main) + rows.filter {
                it.date == main.date && it.canceled && it.courseRuleId != null &&
                    it.reason == "MERGED_INTO:${main.courseRuleId}"
            }
        }
        (stops + moves + edits).sortedByDescending { it.first().date }
    }
    val termCanceledOverrides = remember(termCanceledGroups) {
        termCanceledGroups.map { it.first() }
    }

    val prevWeekLabel = stringResource(R.string.cis_timetable_action_prev_week)
    val nextWeekLabel = stringResource(R.string.cis_timetable_action_next_week)
    val maxWeekCount = term?.weekCount?.coerceAtLeast(1) ?: 1
    if (showWeekPicker && term != null) {
        WeekPicker(
            term, selectedWeek, calendarWeek, compact, enlarged,
            onCompact = { compact = it },
            onEnlarged = { enlarged = it },
            onSelect = {
                selectedWeek = it
                showWeekPicker = false
            },
            onDismiss = { showWeekPicker = false }
        )
    }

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
            subtitle = if (term == null || viewMode == 2) term?.displayName ?: "选择学期" else {
                val dates = TeachingWeekCalculator.datesOfTeachingWeek(term, selectedWeek)
                "${term.displayName} · ${dates.first().format(SHORT_DATE_FMT)}–${dates.last().format(SHORT_DATE_FMT)}"
            },
            badgeText = if (viewMode == 2) {
                stringResource(R.string.cis_timetable_badge_all_term)
            } else if (selectedWeek == calendarWeek) {
                stringResource(R.string.cis_timetable_badge_current_week)
            } else if (term != null && calendarWeek == null) {
                if (today < term.startDate) "未开学" else "非教学周"
            } else {
                null
            },
            onSubtitleClick = { showTermSwitcherDialog = true },
            actions = {
                if (viewMode != 2 && calendarWeek != null && selectedWeek != currentActualWeek) {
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
                .semantics { isTraversalGroup = true }
                .then(if (viewMode == 2) Modifier else Modifier.swipeWeek(selectedWeek, maxWeekCount) { selectedWeek = it }),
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
                        text = if (term == null) "选择学期" else "选周 ▾",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .testTag("timetable_week_picker")
                            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive, minWidth = TouchTargetTokens.MinInteractive)
                            .clickable(role = Role.Button) {
                                if (term == null) showTermSwitcherDialog = true else showWeekPicker = true
                            }
                            .padding(horizontal = SpacingTokens.Xs, vertical = SpacingTokens.Md)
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
                label = when {
                    naturalTerm == null -> "本学期暂无数据，前往导入"
                    term.id == state.lockedTermId -> "已锁定其他学期 · 回本学期"
                    else -> "正在查看其他学期 · 回本学期"
                },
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
                .clickable(role = Role.Button) {
                    if (pendingCourses.size == 1) schedulingPracticalCourse = pendingCourses.single()
                    else showUnscheduled = true
                }
                .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md)
            FlowRow(
                modifier = practicalBannerMod,
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = "${pendingCourses.size} 门实践课待排",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "全屏排课 ▸",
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
                    text = "停课与单次调整 · ${termCanceledOverrides.size} 条",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val only = termCanceledGroups.singleOrNull()
                if (only != null) {
                    val quickUndo = rememberTimetableWriteLifecycle(
                        key = "quick-undo",
                        writeCompletions = state.writeCompletions,
                        onConsumeCompletion = { onAction(TimetableUiAction.ConsumeWriteCompletion(it)) }
                    )
                    CampusTextButton(
                        label = if (only.first().canceled && only.first().moveId.isNullOrBlank()) "恢复上课" else "撤销本次调整",
                        enabled = !quickUndo.pending && !restoreWritePending,
                        onClick = {
                            val token = quickUndo.begin(TimetableWriteKind.RestoreCanceledGroup)
                            onAction(TimetableUiAction.RestoreCanceledGroup(term?.id, only, occurrenceOverrides, token))
                        }
                    )
                    quickUndo.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                } else {
                    Text("查看与撤销 ▸", style = MaterialTheme.typography.labelMedium, color = XPeachTheme.readablePrimary)
                }
            }
        }
        if (!showCanceledCoursesDialog && restoreNotice != null) {
            Text(restoreNotice, color = MaterialTheme.colorScheme.error)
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
                        text = "停课与单次调整 (${termCanceledOverrides.size})",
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
                                text = "暂无停课和调整记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "以下为恢复后的时间和教室，其他周保持不变。",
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
                                val originalTime = if (term != null && minSp != null && maxEp != null) {
                                    val map = ScheduleEngine.periodMapForDate(ov.date, term, periodTimes)
                                    val start = groupRules.minByOrNull { it.startPeriod }?.customStartTime ?: map[minSp]?.startLocalTime
                                    val end = groupRules.maxByOrNull { it.endPeriod }?.customEndTime ?: map[maxEp]?.endLocalTime
                                    if (start != null && end != null) "${start.format(PERIOD_TIME_FMT)}–${end.format(PERIOD_TIME_FMT)}" else null
                                } else null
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
                                                    originalTime?.let { append(" · $it") }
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
                                            label = when {
                                                restoreWriteLifecycle.pending -> "恢复中…"
                                                isMoveGroup -> "撤销本次调课"
                                                !ov.canceled -> "撤销本次调整"
                                                else -> "恢复上课"
                                            },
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
            visible = term != null && currentTermRuleCount == 0 && otherTermsWithCourses.isNotEmpty(),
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

        val density = LocalDensity.current
        val displayDensity = remember(density, textScale) { Density(density.density, textScale) }
        CompositionLocalProvider(LocalDensity provides displayDensity) {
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
                modifier = Modifier.fillMaxSize().testTag("timetable_week_body").then(
                    if (viewMode == 2) Modifier else Modifier.swipeWeek(selectedWeek, maxWeekCount) { selectedWeek = it }
                )
            ) { (activeMode, activeWeek) ->
                val activeWeekDates = remember(term, activeWeek, today) {
                    term?.let { TeachingWeekCalculator.datesOfTeachingWeek(it, activeWeek) }
                        ?: (0L..6L).map { today.plusDays(it) }
                }
                val activeWeekOccurrencesMap = remember(
                    activeWeekDates,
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
                            events = eventsByDate[date].orEmpty(),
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
                        val periodAxisWidth = TouchTargetTokens.MinInteractive * textScale.coerceAtLeast(1f)
                        val toggleDaysA11y = stringResource(
                            if (showSevenDays) {
                                R.string.cis_timetable_toggle_to_5_days_a11y
                            } else {
                                R.string.cis_timetable_toggle_to_7_days_a11y
                            }
                        )

                        // 窄屏和大字号保留最小列宽，避免课程与教室互相挤压。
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
                            if (activeWeekOccurrencesMap.values.all { it.isEmpty() }) {
                                Text(
                                    if (term == null) "选择学期或导入课表" else "第 $activeWeek 周暂无排课 · ${state.examsByTerm[term.id] ?: 0} 场学期考试",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(SpacingTokens.Sm)
                                )
                            }
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                val minDay = (if (compact) SizeTokens.Size48 else SizeTokens.Size72) * textScale.coerceAtLeast(1f)
                                val gridWidth = maxOf(maxWidth, periodAxisWidth + minDay * visibleDates.size + SpacingTokens.Xs * 2)
                                Column(Modifier.horizontalScroll(rememberScrollState(), enabled = gridWidth > maxWidth).width(gridWidth)) {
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
                                                    text = if (isLargeFont || showSevenDays) "${date.dayOfMonth}" else date.format(SHORT_DATE_FMT),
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

                                    val slotHeightDp = (if (compact) SizeTokens.Size72 else SizeTokens.Size96) * textScale.coerceAtLeast(1f)
                                    val maxOccEndPeriod = remember(activeWeekOccurrencesMap) {
                                        activeWeekOccurrencesMap.values.flatten().maxOfOrNull { it.endPeriod } ?: 10
                                    }
                                    val displayedPeriodMap = remember(activeWeekDates, term, periodTimes, today) {
                                        val weekStart = today.takeIf { it in activeWeekDates } ?: activeWeekDates.firstOrNull()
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
                                                val groupedBySlot = remember(dayOccurrences) { gridGroups(dayOccurrences) }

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

                                                    for (group in groupedBySlot) {
                                                        WeekCourseBlock(
                                                            group, dayOccurrences, slotHeightDp, now.takeIf { isToday }, compact, openOccurrenceEditor
                                                        )
                                                    }
                                                    if (isToday) {
                                                        now?.let { periodLinePosition(it, displayedPeriodMap.values) }?.let { position ->
                                                            Box(
                                                                Modifier.fillMaxWidth().offset(y = slotHeightDp * position)
                                                                    .height(BorderTokens.ChartGuide)
                                                                    .background(MaterialTheme.colorScheme.tertiary)
                                                                    .testTag("timetable_now_line")
                                                            )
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
            }
        }
    }

    TimetableEditingDialogs(
        editingOccurrence = editingOccurrence?.takeIf { it.ownerTermId == term?.id },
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
        schedule = state,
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
