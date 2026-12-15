package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.database.PracticalCourseSchedulingConflictException
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.PeriodTimeEditor
import cn.edu.haut.campus.core.domain.WeeksSetParser
import cn.edu.haut.campus.core.model.OccurrenceRule
import cn.edu.haut.campus.feature.timetable.R
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.state.TimetableUiState
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteCompletion
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteKind
import cn.edu.haut.campus.feature.timetable.state.UnscheduledPracticalCourseUiModel
import java.time.DayOfWeek
import java.time.LocalTime

/** 供 Preview 与 Roborazzi 注入初始排课矩阵草稿的种子模型（不影响生产默认单组入口）。 */
internal data class PracticeMatrixGroupSeed(
    val weekdays: Set<Int> = emptySet(),
    val startPeriod: String = "1",
    val endPeriod: String = "2",
    val weeks: String = "1-16周",
    val room: String = "实践场地",
    val customStart: String = "",
    val customEnd: String = ""
)

private data class PracticeRuleGroupDraft(
    val id: String,
    val weekdays: Set<Int> = emptySet(),
    val startPeriod: String = "1",
    val endPeriod: String = "2",
    val weeks: String = "1-16周",
    val room: String = "实践场地",
    val customStart: String = "",
    val customEnd: String = ""
)

private val PERIOD_PRESETS = listOf(
    "1" to "2", "3" to "4", "5" to "6", "7" to "8",
    "9" to "10", "11" to "12", "1" to "4", "5" to "8", "1" to "8"
)

/** 限制数字范围后再展开区间，避免无效长区间阻塞输入。 */
internal fun parseScheduleWeeks(text: String): Set<Int> {
    if (text.length > 160 || Regex("[0-9]+").findAll(text).any {
            it.value.toIntOrNull()?.let { number -> number !in 1..PeriodTimeEditor.MAX_WEEK_NO } != false
        }) return emptySet()
    val segments = text.split(',', '，', ';', '；')
    if (segments.any { WeeksSetParser.parse(it).isEmpty() }) return emptySet()
    return WeeksSetParser.parse(text)
}

private fun formatWeekSetCompact(weeks: Set<Int>): String {
    val sorted = weeks.sorted()
    if (sorted.isEmpty()) return ""
    val segments = mutableListOf<String>()
    var rangeStart = sorted.first()
    var prev = rangeStart
    for (w in sorted.drop(1)) {
        if (w == prev + 1) {
            prev = w
        } else {
            segments += if (rangeStart == prev) "$rangeStart" else "$rangeStart-$prev"
            rangeStart = w
            prev = w
        }
    }
    segments += if (rangeStart == prev) "$rangeStart" else "$rangeStart-$prev"
    return segments.joinToString(",") + "周"
}

/**
 * #22 实践课「周次 × 星期」多日多选排课矩阵（N-03 精修版）：
 * - 保留多时段组配置与快照冲突拦截（完全兼容 `TimetableWriteFailureUiTest`）；
 * - 增加全局批量平移工具条（星期 ±1 天 / 节次 ±2 节 / 周次 ±1 周）与单组节次步进按钮，满足 TalkBack 无障碍替代操作；
 * - 接入 [PeriodTimeEditor.validateOccurrenceRules] 实时冲突检测与高亮横幅，200% 字号自动纵向折行。
 */
@Composable
fun PracticeCourseScheduleMatrixDialog(
    unscheduled: UnscheduledPracticalCourseUiModel,
    writeCompletions: Map<String, TimetableWriteCompletion>,
    onDismiss: () -> Unit,
    onAction: (TimetableUiAction) -> Unit,
    snapshotIsCurrent: Boolean = true
) {
    PracticeCourseScheduleMatrixDialogWithSeeds(
        unscheduled = unscheduled,
        writeCompletions = writeCompletions,
        onDismiss = onDismiss,
        onAction = onAction,
        snapshotIsCurrent = snapshotIsCurrent,
        initialSeeds = emptyList()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PracticeCourseScheduleMatrixDialogWithSeeds(
    unscheduled: UnscheduledPracticalCourseUiModel,
    writeCompletions: Map<String, TimetableWriteCompletion>,
    onDismiss: () -> Unit,
    onAction: (TimetableUiAction) -> Unit,
    snapshotIsCurrent: Boolean = true,
    initialSeeds: List<PracticeMatrixGroupSeed> = emptyList(),
    schedule: TimetableUiState? = null
) {
    PracticeCourseScheduleMatrixHost(
        unscheduled = unscheduled,
        writeCompletions = writeCompletions,
        onDismiss = onDismiss,
        onAction = onAction,
        snapshotIsCurrent = snapshotIsCurrent,
        initialSeeds = initialSeeds,
        schedule = schedule
    ) { title, body, confirmButton, dismissButton, writePending ->
        Dialog(
            onDismissRequest = { if (!writePending) onDismiss() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(Modifier.fillMaxSize().testTag("practice_matrix_dialog")) {
                Column(
                    modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding()
                        .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    title()
                    Box(Modifier.weight(1f).fillMaxWidth()) { body() }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        dismissButton()
                        confirmButton()
                    }
                }
            }
        }
    }
}

/** 预览与截图共用正式矩阵编辑内容，跳过原生窗口。 */
@Composable
internal fun PracticeCourseScheduleMatrixDialogCard(
    unscheduled: UnscheduledPracticalCourseUiModel,
    writeCompletions: Map<String, TimetableWriteCompletion>,
    onDismiss: () -> Unit,
    onAction: (TimetableUiAction) -> Unit,
    snapshotIsCurrent: Boolean = true,
    initialSeeds: List<PracticeMatrixGroupSeed> = emptyList()
) {
    PracticeCourseScheduleMatrixHost(
        unscheduled = unscheduled,
        writeCompletions = writeCompletions,
        onDismiss = onDismiss,
        onAction = onAction,
        snapshotIsCurrent = snapshotIsCurrent,
        initialSeeds = initialSeeds
    ) { title, body, confirmButton, dismissButton, _ ->
        TimetableDialogCardShell(
            title = title,
            body = body,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            modifier = Modifier.testTag("practice_matrix_dialog")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PracticeCourseScheduleMatrixHost(
    unscheduled: UnscheduledPracticalCourseUiModel,
    writeCompletions: Map<String, TimetableWriteCompletion>,
    onDismiss: () -> Unit,
    onAction: (TimetableUiAction) -> Unit,
    snapshotIsCurrent: Boolean,
    initialSeeds: List<PracticeMatrixGroupSeed>,
    schedule: TimetableUiState? = null,
    renderContainer: @Composable (
        title: @Composable () -> Unit,
        body: @Composable () -> Unit,
        confirmButton: @Composable () -> Unit,
        dismissButton: @Composable () -> Unit,
        writePending: Boolean
    ) -> Unit
) {
    val stackFields = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val writeLifecycle = rememberTimetableWriteLifecycle(
        key = unscheduled.termId to unscheduled.sourceKey,
        writeCompletions = writeCompletions,
        onWriteSuccess = onDismiss,
        onConsumeCompletion = { token -> onAction(TimetableUiAction.ConsumeWriteCompletion(token)) }
    )
    val writePending = writeLifecycle.pending
    val defaultWeeks = stringResource(R.string.cis_timetable_n03_practice_default_weeks)
    val defaultRoom = stringResource(R.string.cis_timetable_n03_practice_default_room)
    var groups by remember(unscheduled.termId, unscheduled.sourceKey, initialSeeds) {
        mutableStateOf(
            if (initialSeeds.isNotEmpty()) {
                initialSeeds.mapIndexed { idx, seed ->
                    PracticeRuleGroupDraft(
                        id = "group_${idx + 1}",
                        weekdays = seed.weekdays,
                        startPeriod = seed.startPeriod,
                        endPeriod = seed.endPeriod,
                        weeks = seed.weeks,
                        room = seed.room,
                        customStart = seed.customStart,
                        customEnd = seed.customEnd
                    )
                }
            } else {
                listOf(
                    PracticeRuleGroupDraft(
                        id = "group_1",
                        weeks = unscheduled.rawWeeks.takeIf { it.isNotBlank() && parseScheduleWeeks(it).isNotEmpty() } ?: defaultWeeks,
                        room = defaultRoom
                    )
                )
            }
        )
    }
    var error by remember(unscheduled.termId, unscheduled.sourceKey) { mutableStateOf<String?>(null) }
    var batchFeedback by remember(unscheduled.termId, unscheduled.sourceKey) { mutableStateOf<String?>(null) }
    val writeError = writeLifecycle.errorMessage
    val conflictMessage = PracticalCourseSchedulingConflictException.MESSAGE
    val staleSnapshot = !writePending && (!snapshotIsCurrent || writeError == conflictMessage)

    val customStartErr = stringResource(R.string.cis_timetable_n03_practice_error_custom_start)
    val customEndErr = stringResource(R.string.cis_timetable_n03_practice_error_custom_end)
    val batchDayEmptyMsg = stringResource(R.string.cis_timetable_n03_practice_batch_day_empty)
    val batchOverflowMsg = stringResource(R.string.cis_timetable_n03_practice_batch_range_overflow)
    val batchDayFmt = stringResource(R.string.cis_timetable_n03_practice_batch_feedback_day_fmt)
    val batchPeriodFmt = stringResource(R.string.cis_timetable_n03_practice_batch_feedback_period_fmt)
    val batchWeekFmt = stringResource(R.string.cis_timetable_n03_practice_batch_feedback_week_fmt)

    val maxWeek = schedule?.currentTerm?.weekCount ?: PeriodTimeEditor.MAX_WEEK_NO
    var previous by remember(unscheduled) { mutableStateOf<List<PracticeRuleGroupDraft>?>(null) }
    fun change(next: List<PracticeRuleGroupDraft>) {
        if (writePending || staleSnapshot || next == groups) return
        previous = groups
        groups = next
        error = null
        batchFeedback = null
    }
    fun updateGroup(id: String, transform: (PracticeRuleGroupDraft) -> PracticeRuleGroupDraft) {
        change(groups.map { if (it.id == id) transform(it) else it })
    }

    fun shiftAllWeekdays(delta: Int) {
        if (groups.all { it.weekdays.isEmpty() }) {
            batchFeedback = batchDayEmptyMsg
            return
        }
        change(groups.map { g ->
            g.copy(weekdays = g.weekdays.map { day -> ((day - 1 + delta).mod(7)) + 1 }.toSet())
        })
        error = null
        batchFeedback = batchDayFmt.format(delta)
    }

    fun shiftAllPeriods(delta: Int) {
        val shifted = groups.map { g ->
            val sp = g.startPeriod.trim().toIntOrNull()
            val ep = g.endPeriod.trim().toIntOrNull()
            if (sp == null || ep == null ||
                (sp + delta) !in 1..PeriodTimeEditor.MAX_PERIOD_NO ||
                (ep + delta) !in 1..PeriodTimeEditor.MAX_PERIOD_NO
            ) {
                batchFeedback = batchOverflowMsg
                return
            }
            g.copy(startPeriod = (sp + delta).toString(), endPeriod = (ep + delta).toString())
        }
        change(shifted)
        error = null
        batchFeedback = batchPeriodFmt.format(delta)
    }

    fun shiftAllWeeks(delta: Int) {
        val shifted = groups.map { g ->
            val parsed = parseScheduleWeeks(g.weeks)
            val next = parsed.map { it + delta }.toSet()
            if (parsed.isEmpty() || next.any { it !in 1..maxWeek }) {
                batchFeedback = batchOverflowMsg
                return
            }
            g.copy(weeks = formatWeekSetCompact(next))
        }
        change(shifted)
        error = null
        batchFeedback = batchWeekFmt.format(delta)
    }

    fun buildOccurrencesStrict(): List<OccurrenceRule> {
        val occurrences = mutableListOf<OccurrenceRule>()
        for ((index, group) in groups.withIndex()) {
            require(group.weekdays.isNotEmpty()) { "请选择第 ${index + 1} 组的上课日，或删除该组" }
            val start = group.startPeriod.trim().toIntOrNull() ?: -1
            val end = group.endPeriod.trim().toIntOrNull() ?: -1
            val weeks = parseScheduleWeeks(group.weeks)
            require(weeks.isNotEmpty() && weeks.all { it in 1..maxWeek }) { "请输入第 1 至 $maxWeek 周内的有效周次" }
            val customStart = group.customStart.trim().takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { LocalTime.parse(raw) }.getOrNull() ?: throw IllegalArgumentException(customStartErr)
            }
            val customEnd = group.customEnd.trim().takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { LocalTime.parse(raw) }.getOrNull() ?: throw IllegalArgumentException(customEndErr)
            }
            for (weekday in group.weekdays.sorted()) {
                occurrences += OccurrenceRule(
                    weekday = DayOfWeek.of(weekday),
                    startPeriod = start,
                    endPeriod = end,
                    weeks = weeks,
                    rawRoom = group.room.trim(),
                    customStartTime = customStart,
                    customEndTime = customEnd
                )
            }
        }
        return PeriodTimeEditor.requireValidOccurrenceRules(occurrences)
    }

    val liveIssues = remember(groups) {
        val hasAnySelection = groups.any { it.weekdays.isNotEmpty() }
        if (!hasAnySelection) {
            emptyList()
        } else {
            val rules = groups.flatMap { group ->
                val start = group.startPeriod.trim().toIntOrNull() ?: -1
                val end = group.endPeriod.trim().toIntOrNull() ?: -1
                val weeks = parseScheduleWeeks(group.weeks)
                val cStart = group.customStart.trim().takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                val cEnd = group.customEnd.trim().takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                group.weekdays.sorted().map { day ->
                    OccurrenceRule(DayOfWeek.of(day), start, end, weeks, group.room.trim(), cStart, cEnd)
                }
            }
            PeriodTimeEditor.validateOccurrenceRules(rules)
        }
    }
    val hasOverlapOrConflict = liveIssues.isNotEmpty()
    val parsedDraft = remember(groups, maxWeek) { runCatching { buildOccurrencesStrict() } }
    val preview = remember(schedule) { schedule?.let { SchedulePreview(it) } }
    val slots = remember(preview, parsedDraft) { preview?.practice(parsedDraft.getOrNull().orEmpty()).orEmpty() }
    val missing = remember(unscheduled, slots) {
        parseScheduleWeeks(unscheduled.rawWeeks) - slots.mapNotNull { it.week }.toSet()
    }
    val conflicts = slots.filter { it.conflicts.isNotEmpty() }
    val internalConflict = remember(slots) {
        slots.zipWithNext().firstOrNull { (left, right) ->
            left.date == right.date && left.end != null && right.start != null && right.start < left.end
        }
    }
    val needsReview = schedule != null && (missing.isNotEmpty() || conflicts.isNotEmpty() ||
        slots.any { it.start == null || it.end == null })
    var reviewed by remember(groups, slots, missing) { mutableStateOf(false) }
    var expanded by remember(groups) { mutableStateOf(false) }
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)

    renderContainer(
        {
            Text(
                text = stringResource(R.string.cis_timetable_n03_practice_dialog_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = unscheduled.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.readablePrimary
                    )
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.USER_REPORTED,
                        compact = true,
                        customLabel = stringResource(R.string.cis_timetable_n03_practice_badge)
                    )
                }
                val metaText = listOfNotNull(
                    unscheduled.teacher?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.cis_timetable_n03_practice_meta_teacher_fmt, it) },
                    unscheduled.creditPlain?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.cis_timetable_n03_practice_meta_credit_fmt, it) },
                    unscheduled.rawWeeks.takeIf { it.isNotBlank() }?.let { stringResource(R.string.cis_timetable_n03_practice_meta_weeks_fmt, it) }
                ).joinToString(" · ")
                if (metaText.isNotBlank()) {
                    Text(text = metaText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = stringResource(R.string.cis_timetable_n03_practice_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (schedule != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        Text(
                            "共 ${slots.size} 次 · ${slots.distinctBy { it.date }.size} 天 · ${conflicts.size} 次可能冲突",
                            modifier = Modifier.testTag("practice_schedule_summary")
                        )
                        if (previous != null) {
                            CampusTextButton(
                                label = "撤销上一步",
                                enabled = !writePending && !staleSnapshot,
                                onClick = {
                                    previous?.let { groups = it }
                                    previous = null
                                    batchFeedback = null
                                    error = null
                                },
                                modifier = Modifier.testTag("practice_undo_draft")
                            )
                        }
                    }
                    if (slots.isNotEmpty()) {
                        val visible = if (expanded) slots else slots.sortedByDescending { it.conflicts.isNotEmpty() }.take(3)
                        for (slot in visible) {
                            Text(
                                slot.summary, style = MaterialTheme.typography.bodySmall,
                                color = if (slot.conflicts.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                            )
                        }
                        if (slots.size > 3) {
                            CampusTextButton(
                                label = if (expanded) "收起日期" else "查看全部日期",
                                onClick = { expanded = !expanded }
                            )
                        }
                    }
                    if (missing.isNotEmpty()) {
                        Text(
                            "原周次中尚未安排 ${WeeksSetParser.format(missing)}。保存后本门课会移出待排名单。",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("practice_missing_weeks")
                        )
                    }
                }
                // 全局批量平移工具条（星期 / 节次 / 周次语义按钮，不依赖手势拖拽）
                PracticeBatchShiftPanel(
                    enabled = !writePending && !staleSnapshot,
                    feedback = batchFeedback,
                    onShiftDay = ::shiftAllWeekdays,
                    onShiftPeriod = ::shiftAllPeriods,
                    onShiftWeek = ::shiftAllWeeks
                )

                if (internalConflict != null) {
                    PeriodConflictBanner(
                        title = "同一天的两个时段重叠",
                        detail = "${internalConflict.first.summary} 与 ${internalConflict.second.time}",
                        testTag = "practice_date_conflict"
                    )
                }
                if (staleSnapshot) {
                    PeriodConflictBanner(
                        title = stringResource(R.string.cis_timetable_n03_practice_snapshot_conflict_title),
                        detail = conflictMessage,
                        testTag = "practice_matrix_snapshot_conflict_banner"
                    )
                } else if (hasOverlapOrConflict) {
                    PeriodConflictBanner(
                        title = stringResource(R.string.cis_timetable_n03_practice_conflict_title),
                        detail = liveIssues.joinToString("；") { it.message },
                        testTag = "practice_matrix_conflict_banner"
                    )
                }

                groups.forEachIndexed { idx, group ->
                    PracticeRuleGroupCard(
                        group = group,
                        groupIndex = idx + 1,
                        canDelete = groups.size > 1 && !writePending && !staleSnapshot,
                        highlightedConflict = hasOverlapOrConflict,
                        stackFields = stackFields,
                        fieldShape = fieldShape,
                        onDelete = { change(groups.filterNot { it.id == group.id }) },
                        onUpdate = { transform -> updateGroup(group.id, transform) }
                    )
                }

                CampusOutlinedButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_action_add_group),
                    enabled = !writePending && !staleSnapshot,
                    onClick = {
                        val next = groups.size + 1
                        change(groups + PracticeRuleGroupDraft(
                            id = "group_${next}_${System.nanoTime()}",
                            weeks = groups.lastOrNull()?.weeks ?: defaultWeeks,
                            room = groups.lastOrNull()?.room ?: defaultRoom
                        ))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("practice_add_group_button")
                )

                val extraError = if (staleSnapshot || schedule != null) null else error ?: writeError
                extraError?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        },
        {
            val invalidMsg = stringResource(R.string.cis_timetable_n03_practice_error_invalid)
            if (schedule != null && !staleSnapshot) {
                val message = error ?: writeError ?: if (reviewed) {
                    "可能冲突 ${conflicts.size} 次 · 未安排 ${missing.size} 周 · 作息待确认 ${slots.count { it.start == null || it.end == null }} 次"
                } else null
                message?.let {
                    Text(it, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error)
                }
            }
            CampusPrimaryButton(
                label = when {
                    writePending -> stringResource(R.string.cis_timetable_n03_action_saving)
                    reviewed -> "确认排入"
                    else -> stringResource(R.string.cis_timetable_n03_practice_action_confirm)
                },
                enabled = !writePending && !staleSnapshot,
                onClick = {
                    error = null
                    val parsed = parsedDraft.getOrElse {
                        error = it.message ?: invalidMsg
                        return@CampusPrimaryButton
                    }
                    if (internalConflict != null) {
                        error = "请先调整同一天重叠的时段"
                        return@CampusPrimaryButton
                    }
                    if (schedule != null && slots.isEmpty()) {
                        error = "校历中没有可上课的日期，请检查周次和休假安排"
                        return@CampusPrimaryButton
                    }
                    if (needsReview && !reviewed) {
                        reviewed = true
                        return@CampusPrimaryButton
                    }
                    val token = writeLifecycle.begin(TimetableWriteKind.SchedulePracticalCourseMatrix)
                    onAction(TimetableUiAction.SchedulePracticalCourseMatrix(unscheduled, parsed, token))
                },
                modifier = Modifier.testTag("practice_matrix_confirm_button")
            )
        },
        {
            CampusTextButton(
                label = stringResource(if (staleSnapshot) R.string.cis_timetable_n03_practice_action_return else R.string.cis_timetable_n03_action_cancel),
                enabled = !writePending,
                onClick = { if (!writePending) onDismiss() },
                modifier = Modifier.testTag("practice_matrix_dismiss_button")
            )
        },
        writePending
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PracticeBatchShiftPanel(
    enabled: Boolean,
    feedback: String?,
    onShiftDay: (Int) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onShiftWeek: (Int) -> Unit
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth().testTag("practice_batch_shift_panel"),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text(
                text = stringResource(R.string.cis_timetable_n03_practice_batch_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.cis_timetable_n03_practice_batch_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_shift_day_prev),
                    enabled = enabled,
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_shift_day_prev),
                    onClick = { onShiftDay(-1) },
                    modifier = Modifier.testTag("practice_batch_day_prev")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_shift_day_next),
                    enabled = enabled,
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_shift_day_next),
                    onClick = { onShiftDay(1) },
                    modifier = Modifier.testTag("practice_batch_day_next")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_shift_period_prev),
                    enabled = enabled,
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_shift_period_prev),
                    onClick = { onShiftPeriod(-2) },
                    modifier = Modifier.testTag("practice_batch_period_prev")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_shift_period_next),
                    enabled = enabled,
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_shift_period_next),
                    onClick = { onShiftPeriod(2) },
                    modifier = Modifier.testTag("practice_batch_period_next")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_shift_week_prev),
                    enabled = enabled,
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_shift_week_prev),
                    onClick = { onShiftWeek(-1) },
                    modifier = Modifier.testTag("practice_batch_week_prev")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_shift_week_next),
                    enabled = enabled,
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_shift_week_next),
                    onClick = { onShiftWeek(1) },
                    modifier = Modifier.testTag("practice_batch_week_next")
                )
            }
            feedback?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("practice_batch_feedback").semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PracticeRuleGroupCard(
    group: PracticeRuleGroupDraft,
    groupIndex: Int,
    canDelete: Boolean,
    highlightedConflict: Boolean,
    stackFields: Boolean,
    fieldShape: RoundedCornerShape,
    onDelete: () -> Unit,
    onUpdate: ((PracticeRuleGroupDraft) -> PracticeRuleGroupDraft) -> Unit
) {
    val dayLabels = listOf(
        stringResource(R.string.cis_timetable_n03_day_mon),
        stringResource(R.string.cis_timetable_n03_day_tue),
        stringResource(R.string.cis_timetable_n03_day_wed),
        stringResource(R.string.cis_timetable_n03_day_thu),
        stringResource(R.string.cis_timetable_n03_day_fri),
        stringResource(R.string.cis_timetable_n03_day_sat),
        stringResource(R.string.cis_timetable_n03_day_sun)
    )
    XPeachWell(
        modifier = Modifier.fillMaxWidth().testTag("practice_group_card_$groupIndex"),
        borderColor = if (highlightedConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cis_timetable_n03_practice_group_title_fmt, groupIndex),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (canDelete) {
                    CampusTextButton(
                        label = stringResource(R.string.cis_timetable_n03_period_action_delete_row),
                        contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_delete_group_fmt, groupIndex),
                        onClick = onDelete,
                        modifier = Modifier.testTag("practice_group_delete_$groupIndex")
                    )
                }
            }

            Text(stringResource(R.string.cis_timetable_n03_practice_weekday_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (day in 1..7) {
                    XPeachFilterPill(
                        label = dayLabels[day - 1],
                        selected = day in group.weekdays,
                        onClick = {
                            onUpdate { draft ->
                                draft.copy(weekdays = if (day in draft.weekdays) draft.weekdays - day else draft.weekdays + day)
                            }
                        },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("practice_group_${groupIndex}_day_$day")
                    )
                }
            }

            Text(stringResource(R.string.cis_timetable_n03_practice_period_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for ((sp, ep) in PERIOD_PRESETS) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_timetable_n03_practice_period_preset_fmt, sp, ep),
                        selected = group.startPeriod == sp && group.endPeriod == ep,
                        onClick = { onUpdate { it.copy(startPeriod = sp, endPeriod = ep) } },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                    )
                }
            }

            // 节次无障碍步进替代按钮（起始±1 / 结束±1）
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                fun stepPeriod(isStart: Boolean, delta: Int) {
                    onUpdate { draft ->
                        val cur = (if (isStart) draft.startPeriod else draft.endPeriod).toIntOrNull() ?: 1
                        val next = (cur + delta).coerceIn(1, PeriodTimeEditor.MAX_PERIOD_NO)
                        if (isStart) draft.copy(startPeriod = next.toString()) else draft.copy(endPeriod = next.toString())
                    }
                }
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_step_start_minus),
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_start_minus_fmt, groupIndex),
                    onClick = { stepPeriod(true, -1) },
                    modifier = Modifier.testTag("practice_group_${groupIndex}_start_minus")
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_step_start_plus),
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_start_plus_fmt, groupIndex),
                    onClick = { stepPeriod(true, 1) },
                    modifier = Modifier.testTag("practice_group_${groupIndex}_start_plus")
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_step_end_minus),
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_end_minus_fmt, groupIndex),
                    onClick = { stepPeriod(false, -1) },
                    modifier = Modifier.testTag("practice_group_${groupIndex}_end_minus")
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_practice_step_end_plus),
                    contentDescription = stringResource(R.string.cis_timetable_n03_practice_a11y_end_plus_fmt, groupIndex),
                    onClick = { stepPeriod(false, 1) },
                    modifier = Modifier.testTag("practice_group_${groupIndex}_end_plus")
                )
            }

            AdaptiveFieldPair(
                stackVertically = stackFields,
                first = { mod ->
                    OutlinedTextField(
                        value = group.startPeriod,
                        onValueChange = { raw -> onUpdate { it.copy(startPeriod = raw.filter(Char::isDigit).take(2)) } },
                        label = { Text(stringResource(R.string.cis_timetable_n03_practice_field_start_period)) },
                        singleLine = true,
                        shape = fieldShape,
                        modifier = mod.testTag("practice_group_${groupIndex}_start_field")
                    )
                },
                second = { mod ->
                    OutlinedTextField(
                        value = group.endPeriod,
                        onValueChange = { raw -> onUpdate { it.copy(endPeriod = raw.filter(Char::isDigit).take(2)) } },
                        label = { Text(stringResource(R.string.cis_timetable_n03_practice_field_end_period)) },
                        singleLine = true,
                        shape = fieldShape,
                        modifier = mod.testTag("practice_group_${groupIndex}_end_field")
                    )
                }
            )

            val weekPresets = listOf(
                stringResource(R.string.cis_timetable_n03_practice_default_weeks) to "1-16周",
                stringResource(R.string.cis_timetable_n03_practice_weeks_odd) to "1,3,5,7,9,11,13,15周",
                stringResource(R.string.cis_timetable_n03_practice_weeks_even) to "2,4,6,8,10,12,14,16周",
                stringResource(R.string.cis_timetable_n03_practice_weeks_first8) to "1-8周",
                stringResource(R.string.cis_timetable_n03_practice_weeks_last8) to "9-16周"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for ((label, expr) in weekPresets) {
                    XPeachFilterPill(
                        label = label,
                        selected = group.weeks == expr,
                        onClick = { onUpdate { it.copy(weeks = expr) } },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                    )
                }
            }

            OutlinedTextField(
                value = group.weeks,
                onValueChange = { raw -> onUpdate { it.copy(weeks = raw) } },
                label = { Text(stringResource(R.string.cis_timetable_n03_practice_field_weeks)) },
                singleLine = true,
                shape = fieldShape,
                modifier = Modifier.fillMaxWidth().testTag("practice_group_${groupIndex}_weeks_field")
            )
            OutlinedTextField(
                value = group.room,
                onValueChange = { raw -> onUpdate { it.copy(room = raw) } },
                label = { Text(stringResource(R.string.cis_timetable_n03_practice_field_room)) },
                singleLine = true,
                shape = fieldShape,
                modifier = Modifier.fillMaxWidth()
            )
            AdaptiveFieldPair(
                stackVertically = stackFields,
                first = { mod ->
                    OutlinedTextField(
                        value = group.customStart,
                        onValueChange = { raw -> onUpdate { it.copy(customStart = raw) } },
                        label = { Text(stringResource(R.string.cis_timetable_n03_practice_field_custom_start)) },
                        placeholder = { Text(stringResource(R.string.cis_timetable_n03_period_placeholder_time)) },
                        singleLine = true,
                        shape = fieldShape,
                        modifier = mod
                    )
                },
                second = { mod ->
                    OutlinedTextField(
                        value = group.customEnd,
                        onValueChange = { raw -> onUpdate { it.copy(customEnd = raw) } },
                        label = { Text(stringResource(R.string.cis_timetable_n03_practice_field_custom_end)) },
                        placeholder = { Text(stringResource(R.string.cis_timetable_n03_period_placeholder_time)) },
                        singleLine = true,
                        shape = fieldShape,
                        modifier = mod
                    )
                }
            )
        }
    }
}

@Composable
private fun AdaptiveFieldPair(
    stackVertically: Boolean,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit
) {
    if (stackVertically) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}
