package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.PeriodTimeEditor
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.PeriodTimeScheme
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.feature.timetable.R
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteCompletion
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteKind
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val HH_MM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private const val MINUTES_PER_DAY = 24 * 60
private const val SINGLE_ROW_STEP_MINUTES = 5
private val BATCH_SHIFT_DELTAS = listOf(-30, -10, -5, 5, 10, 30)

private data class PeriodDraftRow(
    val key: String,
    val sourceId: String,
    val periodNo: String,
    val start: String,
    val end: String
)

private fun shiftHhMmOrNull(raw: String, deltaMinutes: Int): String? {
    val parsed = runCatching { LocalTime.parse(raw.trim()) }.getOrNull() ?: return null
    val total = parsed.hour * 60 + parsed.minute + deltaMinutes
    if (total !in 0 until MINUTES_PER_DAY) return null
    return LocalTime.of(total / 60, total % 60).format(HH_MM_FMT)
}

/**
 * #22 节次与作息方案编辑器（N-03 精修版）：
 * - 支持默认作息整组编辑与按日期区间生效的作息方案；
 * - 提供批量平移（全天/仅下午晚间）与单节步进/上下调序的无障碍语义按钮替代动作，不依赖拖拽手势；
 * - 接入 [PeriodTimeEditor] 实时冲突检测与高亮横幅，200% 字号自动纵向排布。
 */
@Composable
fun PeriodScheduleSchemeEditorDialog(
    term: Term,
    periodTimes: List<PeriodTime>,
    schemes: List<PeriodTimeScheme>,
    writeCompletions: Map<String, TimetableWriteCompletion>,
    onDismiss: () -> Unit,
    onAction: (TimetableUiAction) -> Unit,
    initialTarget: String = "base"
) {
    PeriodScheduleSchemeEditorHost(
        term = term,
        periodTimes = periodTimes,
        schemes = schemes,
        writeCompletions = writeCompletions,
        onDismiss = onDismiss,
        onAction = onAction,
        initialTarget = initialTarget
    ) { title, body, confirmButton, dismissButton, writePending ->
        XPeachAlertDialog(
            onDismissRequest = { if (!writePending) onDismiss() },
            modifier = Modifier.testTag("period_scheme_editor_dialog"),
            title = title,
            text = body,
            confirmButton = confirmButton,
            dismissButton = dismissButton
        )
    }
}

/**
 * 供 Preview 与 Roborazzi 截图复用的 `#22` 节次方案编辑器弹窗卡片壳（与生产 `XPeachAlertDialog`
 * 共享 100% 业务状态与正文 Composable，仅剥离 Android 原生 `DialogWindow` 避免 Robolectric SDK 36 焦点空闲挂死）。
 */
@Composable
internal fun PeriodScheduleSchemeEditorDialogCard(
    term: Term,
    periodTimes: List<PeriodTime>,
    schemes: List<PeriodTimeScheme>,
    writeCompletions: Map<String, TimetableWriteCompletion>,
    onDismiss: () -> Unit,
    onAction: (TimetableUiAction) -> Unit,
    initialTarget: String = "base"
) {
    PeriodScheduleSchemeEditorHost(
        term = term,
        periodTimes = periodTimes,
        schemes = schemes,
        writeCompletions = writeCompletions,
        onDismiss = onDismiss,
        onAction = onAction,
        initialTarget = initialTarget
    ) { title, body, confirmButton, dismissButton, _ ->
        TimetableDialogCardShell(
            title = title,
            body = body,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            modifier = Modifier.testTag("period_scheme_editor_dialog")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodScheduleSchemeEditorHost(
    term: Term,
    periodTimes: List<PeriodTime>,
    schemes: List<PeriodTimeScheme>,
    writeCompletions: Map<String, TimetableWriteCompletion>,
    onDismiss: () -> Unit,
    onAction: (TimetableUiAction) -> Unit,
    initialTarget: String,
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
        key = term.id,
        writeCompletions = writeCompletions,
        onWriteSuccess = onDismiss,
        onConsumeCompletion = { token -> onAction(TimetableUiAction.ConsumeWriteCompletion(token)) }
    )
    val writePending = writeLifecycle.pending
    val writeError = writeLifecycle.errorMessage
    val termSchemes = remember(schemes, term.id) { schemes.filter { it.termId == term.id } }
    var target by remember(term.id, initialTarget) { mutableStateOf(initialTarget) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    var batchFeedback by remember(target) { mutableStateOf<String?>(null) }
    var afternoonOnly by remember(target) { mutableStateOf(false) }

    fun rowsForTarget(targetId: String): List<PeriodDraftRow> {
        val baseRows = periodTimes.filter { it.timeTableId == term.timeTableId && it.schemeId == null }.sortedBy { it.periodNo }
        val sourceRows = when (targetId) {
            "base", "new" -> baseRows
            else -> periodTimes.filter { it.schemeId == targetId }.sortedBy { it.periodNo }.ifEmpty { baseRows }
        }
        return sourceRows.map {
            PeriodDraftRow(
                key = it.id.ifBlank { "row_${it.periodNo}" },
                sourceId = it.id,
                periodNo = it.periodNo.toString(),
                start = it.startLocalTime.format(HH_MM_FMT),
                end = it.endLocalTime.format(HH_MM_FMT)
            )
        }
    }

    val selectedScheme = termSchemes.firstOrNull { it.id == target }
    val termEndDate = term.startDate.plusWeeks((term.weekCount - 1).coerceAtLeast(0).toLong()).plusDays(6)
    val defaultSchemeName = stringResource(R.string.cis_timetable_n03_period_new_scheme_default)
    var schemeName by remember(target) { mutableStateOf(selectedScheme?.name ?: defaultSchemeName) }
    var schemeStart by remember(target) { mutableStateOf((selectedScheme?.startDate ?: term.startDate).toString()) }
    var schemeEnd by remember(target) { mutableStateOf((selectedScheme?.endDate ?: termEndDate).toString()) }
    var rows by remember(target) { mutableStateOf(rowsForTarget(target)) }

    val timeFmtError = stringResource(R.string.cis_timetable_n03_period_error_time_fmt)
    val startLabelFmt = stringResource(R.string.cis_timetable_n03_period_error_start_label_fmt)
    val endLabelFmt = stringResource(R.string.cis_timetable_n03_period_error_end_label_fmt)
    val emptyPeriodsError = stringResource(R.string.cis_timetable_n03_period_error_empty)
    val noDigitError = stringResource(R.string.cis_timetable_n03_period_error_no_digit)
    val batchOverflowMsg = stringResource(R.string.cis_timetable_n03_period_batch_overflow)
    val batchFeedbackFmt = stringResource(R.string.cis_timetable_n03_period_batch_feedback_fmt)
    val scopeAllLabel = stringResource(R.string.cis_timetable_n03_period_scope_all)
    val scopeAfternoonLabel = stringResource(R.string.cis_timetable_n03_period_scope_afternoon)

    fun updateRow(key: String, transform: (PeriodDraftRow) -> PeriodDraftRow) {
        rows = rows.map { if (it.key == key) transform(it) else it }
    }

    fun applyBatchShift(deltaMinutes: Int) {
        val shifted = mutableListOf<PeriodDraftRow>()
        for (row in rows) {
            val no = row.periodNo.trim().toIntOrNull()
            val shouldShift = !afternoonOnly || (no != null && no >= 5)
            if (!shouldShift) {
                shifted += row
            } else {
                val nextStart = shiftHhMmOrNull(row.start, deltaMinutes)
                val nextEnd = shiftHhMmOrNull(row.end, deltaMinutes)
                if (nextStart == null || nextEnd == null) {
                    batchFeedback = batchOverflowMsg
                    return
                }
                shifted += row.copy(start = nextStart, end = nextEnd)
            }
        }
        rows = shifted
        error = null
        batchFeedback = batchFeedbackFmt.format(if (afternoonOnly) scopeAfternoonLabel else scopeAllLabel, deltaMinutes)
    }

    fun moveRow(index: Int, delta: Int) {
        val targetIndex = index + delta
        if (targetIndex !in rows.indices) return
        val mutable = rows.toMutableList()
        val current = mutable[index]
        val swap = mutable[targetIndex]
        mutable[index] = current.copy(start = swap.start, end = swap.end)
        mutable[targetIndex] = swap.copy(start = current.start, end = current.end)
        rows = mutable
        error = null
    }

    fun parseRows(): List<PeriodTime> {
        if (rows.isEmpty()) throw IllegalArgumentException(emptyPeriodsError)
        return rows.map { row ->
            val no = row.periodNo.trim().toIntOrNull() ?: throw IllegalArgumentException(noDigitError)
            val start = runCatching { LocalTime.parse(row.start.trim()) }.getOrElse {
                throw IllegalArgumentException(timeFmtError.format(startLabelFmt.format(no)))
            }
            val end = runCatching { LocalTime.parse(row.end.trim()) }.getOrElse {
                throw IllegalArgumentException(timeFmtError.format(endLabelFmt.format(no)))
            }
            PeriodTime(id = row.sourceId, timeTableId = term.timeTableId, periodNo = no, startLocalTime = start, endLocalTime = end)
        }
    }

    val liveValidationIssues = remember(rows, target, schemeName, schemeStart, schemeEnd, termSchemes) {
        val parsedPeriods = runCatching {
            rows.mapNotNull { row ->
                val no = row.periodNo.trim().toIntOrNull() ?: return@mapNotNull null
                val start = runCatching { LocalTime.parse(row.start.trim()) }.getOrNull() ?: return@mapNotNull null
                val end = runCatching { LocalTime.parse(row.end.trim()) }.getOrNull() ?: return@mapNotNull null
                PeriodTime(row.sourceId, term.timeTableId, no, start, end)
            }
        }.getOrDefault(emptyList())
        if (target == "base") {
            PeriodTimeEditor.validatePeriods(parsedPeriods)
        } else {
            val sDate = runCatching { LocalDate.parse(schemeStart.trim()) }.getOrNull()
            val eDate = runCatching { LocalDate.parse(schemeEnd.trim()) }.getOrNull()
            if (sDate != null && eDate != null) {
                PeriodTimeEditor.validateScheme(
                    name = schemeName,
                    startDate = sDate,
                    endDate = eDate,
                    periods = parsedPeriods,
                    existingSchemes = termSchemes,
                    editingSchemeId = if (target == "new") null else target
                )
            } else {
                PeriodTimeEditor.validatePeriods(parsedPeriods)
            }
        }
    }
    val conflictedPeriodNos = remember(liveValidationIssues) { liveValidationIssues.mapNotNull { it.periodNo }.toSet() }
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)

    renderContainer(
        {
            Text(
                text = stringResource(R.string.cis_timetable_n03_period_dialog_title),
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
                    ProvenanceBadge(
                        kind = if (target == "base") ProvenanceBadgeKind.OFFICIAL else ProvenanceBadgeKind.USER_REPORTED,
                        compact = true,
                        customLabel = stringResource(
                            if (target == "base") R.string.cis_timetable_n03_period_badge_default
                            else R.string.cis_timetable_n03_period_badge_custom
                        )
                    )
                }
                Text(
                    text = stringResource(R.string.cis_timetable_n03_period_dialog_desc_fmt, term.displayName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_timetable_n03_period_tab_base),
                        selected = target == "base",
                        onClick = { target = "base" },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("period_target_base")
                    )
                    for (scheme in termSchemes) {
                        XPeachFilterPill(
                            label = scheme.name,
                            selected = target == scheme.id,
                            onClick = { target = scheme.id },
                            modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("period_target_${scheme.id}")
                        )
                    }
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_timetable_n03_period_tab_new),
                        selected = target == "new",
                        onClick = { target = "new" },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("period_target_new")
                    )
                }

                if (target != "base") {
                    OutlinedTextField(
                        value = schemeName,
                        onValueChange = { schemeName = it },
                        label = { Text(stringResource(R.string.cis_timetable_n03_period_field_scheme_name)) },
                        singleLine = true,
                        shape = fieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val dateStartField: @Composable (Modifier) -> Unit = { mod ->
                        OutlinedTextField(
                            value = schemeStart,
                            onValueChange = { schemeStart = it },
                            label = { Text(stringResource(R.string.cis_timetable_n03_period_field_start_date)) },
                            placeholder = { Text(stringResource(R.string.cis_timetable_n03_period_placeholder_date)) },
                            singleLine = true,
                            shape = fieldShape,
                            modifier = mod
                        )
                    }
                    val dateEndField: @Composable (Modifier) -> Unit = { mod ->
                        OutlinedTextField(
                            value = schemeEnd,
                            onValueChange = { schemeEnd = it },
                            label = { Text(stringResource(R.string.cis_timetable_n03_period_field_end_date)) },
                            placeholder = { Text(stringResource(R.string.cis_timetable_n03_period_placeholder_date)) },
                            singleLine = true,
                            shape = fieldShape,
                            modifier = mod
                        )
                    }
                    if (stackFields) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                            dateStartField(Modifier.fillMaxWidth())
                            dateEndField(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                            dateStartField(Modifier.weight(1f))
                            dateEndField(Modifier.weight(1f))
                        }
                    }
                    if (selectedScheme != null) {
                        CampusTextButton(
                            label = stringResource(R.string.cis_timetable_n03_period_action_delete_scheme),
                            enabled = !writePending,
                            onClick = {
                                error = null
                                val token = writeLifecycle.begin(TimetableWriteKind.DeletePeriodTimeScheme)
                                onAction(TimetableUiAction.DeletePeriodTimeScheme(schemeId = selectedScheme.id, writeToken = token))
                            },
                            modifier = Modifier.testTag("period_delete_scheme_button")
                        )
                    }
                }

                // 批量平移面板（语义步进按钮替代手势拖拽，全面兼容 TalkBack）
                PeriodBatchShiftPanel(
                    afternoonOnly = afternoonOnly,
                    enabled = !writePending,
                    feedback = batchFeedback,
                    onSelectScope = { afternoonOnly = it },
                    onShift = ::applyBatchShift
                )

                if (liveValidationIssues.isNotEmpty()) {
                    PeriodConflictBanner(
                        title = stringResource(R.string.cis_timetable_n03_period_conflict_title),
                        detail = liveValidationIssues.joinToString("；") { it.message },
                        testTag = "period_editor_conflict_banner"
                    )
                }

                Text(
                    text = stringResource(R.string.cis_timetable_n03_period_list_header),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )

                rows.forEachIndexed { index, row ->
                    val periodNoInt = row.periodNo.trim().toIntOrNull()
                    val isConflicted = periodNoInt != null && periodNoInt in conflictedPeriodNos
                    PeriodDraftRowCard(
                        row = row,
                        index = index,
                        totalCount = rows.size,
                        isConflicted = isConflicted,
                        stackFields = stackFields,
                        enabled = !writePending,
                        fieldShape = fieldShape,
                        onMoveUp = { moveRow(index, -1) },
                        onMoveDown = { moveRow(index, 1) },
                        onStepMinutes = { delta ->
                            val nextStart = shiftHhMmOrNull(row.start, delta)
                            val nextEnd = shiftHhMmOrNull(row.end, delta)
                            if (nextStart != null && nextEnd != null) {
                                updateRow(row.key) { it.copy(start = nextStart, end = nextEnd) }
                                error = null
                            } else {
                                batchFeedback = batchOverflowMsg
                            }
                        },
                        onDelete = { rows = rows.filterNot { it.key == row.key } },
                        onPeriodNoChange = { raw -> updateRow(row.key) { it.copy(periodNo = raw.filter(Char::isDigit).take(2)) } },
                        onStartChange = { raw -> updateRow(row.key) { it.copy(start = raw) } },
                        onEndChange = { raw -> updateRow(row.key) { it.copy(end = raw) } }
                    )
                }

                val max30Error = stringResource(R.string.cis_timetable_n03_period_error_max_30)
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_timetable_n03_period_action_add_row),
                    enabled = !writePending,
                    onClick = {
                        val maxNo = rows.mapNotNull { it.periodNo.toIntOrNull() }.maxOrNull() ?: 0
                        if (maxNo >= PeriodTimeEditor.MAX_PERIOD_NO) {
                            error = max30Error
                        } else {
                            val next = maxNo + 1
                            val lastEnd = rows.lastOrNull()?.end?.let { raw -> runCatching { LocalTime.parse(raw) }.getOrNull() }
                            val start = (lastEnd ?: LocalTime.of(8, 0)).plusMinutes(10)
                            val end = start.plusMinutes(45)
                            rows = rows + PeriodDraftRow(
                                key = "new_${next}_${System.nanoTime()}",
                                sourceId = "",
                                periodNo = next.toString(),
                                start = start.format(HH_MM_FMT),
                                end = end.format(HH_MM_FMT)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("period_add_row_button")
                )

                val shownError = error ?: writeError
                shownError?.let { msg ->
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
            val invalidMsg = stringResource(R.string.cis_timetable_n03_period_error_invalid)
            val startDateErr = stringResource(R.string.cis_timetable_n03_period_error_start_date)
            val endDateErr = stringResource(R.string.cis_timetable_n03_period_error_end_date)
            CampusPrimaryButton(
                label = stringResource(if (writePending) R.string.cis_timetable_n03_action_saving else R.string.cis_timetable_n03_action_save),
                enabled = !writePending,
                onClick = {
                    error = null
                    val parsedPeriods = runCatching { parseRows() }.getOrElse {
                        error = it.message ?: invalidMsg
                        return@CampusPrimaryButton
                    }
                    if (target == "base") {
                        val token = writeLifecycle.begin(TimetableWriteKind.SaveBasePeriodTimes)
                        onAction(TimetableUiAction.SaveBasePeriodTimes(term.timeTableId, parsedPeriods, token))
                    } else {
                        val start = runCatching { LocalDate.parse(schemeStart.trim()) }.getOrElse {
                            error = startDateErr
                            return@CampusPrimaryButton
                        }
                        val end = runCatching { LocalDate.parse(schemeEnd.trim()) }.getOrElse {
                            error = endDateErr
                            return@CampusPrimaryButton
                        }
                        val token = writeLifecycle.begin(TimetableWriteKind.SavePeriodTimeScheme)
                        onAction(
                            TimetableUiAction.SavePeriodTimeScheme(
                                term = term,
                                schemeId = if (target == "new") null else target,
                                name = schemeName,
                                startDate = start,
                                endDate = end,
                                periods = parsedPeriods,
                                writeToken = token
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("period_scheme_save_button")
            )
        },
        {
            CampusTextButton(
                label = stringResource(R.string.cis_timetable_n03_action_cancel),
                enabled = !writePending,
                onClick = { if (!writePending) onDismiss() },
                modifier = Modifier.testTag("period_scheme_cancel_button")
            )
        },
        writePending
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodBatchShiftPanel(
    afternoonOnly: Boolean,
    enabled: Boolean,
    feedback: String?,
    onSelectScope: (Boolean) -> Unit,
    onShift: (Int) -> Unit
) {
    val scopeAll = stringResource(R.string.cis_timetable_n03_period_scope_all)
    val scopeAfternoon = stringResource(R.string.cis_timetable_n03_period_scope_afternoon)
    val activeScopeName = if (afternoonOnly) scopeAfternoon else scopeAll
    XPeachWell(
        modifier = Modifier.fillMaxWidth().testTag("period_batch_shift_panel"),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text(
                text = stringResource(R.string.cis_timetable_n03_period_batch_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.cis_timetable_n03_period_batch_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = scopeAll,
                    selected = !afternoonOnly,
                    onClick = { onSelectScope(false) },
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("period_scope_all")
                )
                XPeachFilterPill(
                    label = scopeAfternoon,
                    selected = afternoonOnly,
                    onClick = { onSelectScope(true) },
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("period_scope_afternoon")
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (delta in BATCH_SHIFT_DELTAS) {
                    val labelRes = when (delta) {
                        -30 -> R.string.cis_timetable_n03_period_shift_minus30
                        -10 -> R.string.cis_timetable_n03_period_shift_minus10
                        -5 -> R.string.cis_timetable_n03_period_shift_minus5
                        5 -> R.string.cis_timetable_n03_period_shift_plus5
                        10 -> R.string.cis_timetable_n03_period_shift_plus10
                        else -> R.string.cis_timetable_n03_period_shift_plus30
                    }
                    CampusOutlinedButton(
                        label = stringResource(labelRes),
                        enabled = enabled,
                        contentDescription = stringResource(R.string.cis_timetable_n03_period_a11y_batch_shift_fmt, activeScopeName, delta),
                        onClick = { onShift(delta) },
                        modifier = Modifier.testTag("period_batch_shift_$delta")
                    )
                }
            }
            feedback?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("period_batch_feedback").semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodDraftRowCard(
    row: PeriodDraftRow,
    index: Int,
    totalCount: Int,
    isConflicted: Boolean,
    stackFields: Boolean,
    enabled: Boolean,
    fieldShape: RoundedCornerShape,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onStepMinutes: (Int) -> Unit,
    onDelete: () -> Unit,
    onPeriodNoChange: (String) -> Unit,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth().testTag("period_row_card_${row.periodNo}"),
        borderColor = if (isConflicted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text(
                text = stringResource(R.string.cis_timetable_n03_period_row_title_fmt, row.periodNo),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isConflicted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            // 无障碍步进与调序替代按钮（替代手势拖拽）
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_period_action_move_up),
                    enabled = enabled && index > 0,
                    contentDescription = stringResource(R.string.cis_timetable_n03_period_a11y_move_up_fmt, row.periodNo),
                    onClick = onMoveUp,
                    modifier = Modifier.testTag("period_row_up_${row.periodNo}")
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_period_action_move_down),
                    enabled = enabled && index < totalCount - 1,
                    contentDescription = stringResource(R.string.cis_timetable_n03_period_a11y_move_down_fmt, row.periodNo),
                    onClick = onMoveDown,
                    modifier = Modifier.testTag("period_row_down_${row.periodNo}")
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_period_action_step_earlier),
                    enabled = enabled,
                    contentDescription = stringResource(R.string.cis_timetable_n03_period_a11y_step_earlier_fmt, row.periodNo),
                    onClick = { onStepMinutes(-SINGLE_ROW_STEP_MINUTES) },
                    modifier = Modifier.testTag("period_row_earlier_${row.periodNo}")
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_period_action_step_later),
                    enabled = enabled,
                    contentDescription = stringResource(R.string.cis_timetable_n03_period_a11y_step_later_fmt, row.periodNo),
                    onClick = { onStepMinutes(SINGLE_ROW_STEP_MINUTES) },
                    modifier = Modifier.testTag("period_row_later_${row.periodNo}")
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_timetable_n03_period_action_delete_row),
                    enabled = enabled && totalCount > 1,
                    contentDescription = stringResource(R.string.cis_timetable_n03_period_a11y_delete_row_fmt, row.periodNo),
                    onClick = onDelete,
                    modifier = Modifier.testTag("period_row_delete_${row.periodNo}")
                )
            }
            val noField: @Composable (Modifier) -> Unit = { mod ->
                OutlinedTextField(
                    value = row.periodNo,
                    onValueChange = onPeriodNoChange,
                    label = { Text(stringResource(R.string.cis_timetable_n03_period_field_no)) },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = mod
                )
            }
            val startField: @Composable (Modifier) -> Unit = { mod ->
                OutlinedTextField(
                    value = row.start,
                    onValueChange = onStartChange,
                    label = { Text(stringResource(R.string.cis_timetable_n03_period_field_start)) },
                    placeholder = { Text(stringResource(R.string.cis_timetable_n03_period_placeholder_time)) },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = mod.testTag("period_row_start_${row.periodNo}")
                )
            }
            val endField: @Composable (Modifier) -> Unit = { mod ->
                OutlinedTextField(
                    value = row.end,
                    onValueChange = onEndChange,
                    label = { Text(stringResource(R.string.cis_timetable_n03_period_field_end)) },
                    placeholder = { Text(stringResource(R.string.cis_timetable_n03_period_placeholder_time)) },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = mod.testTag("period_row_end_${row.periodNo}")
                )
            }
            if (stackFields) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    noField(Modifier.fillMaxWidth())
                    startField(Modifier.fillMaxWidth())
                    endField(Modifier.fillMaxWidth())
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    noField(Modifier.weight(0.75f))
                    startField(Modifier.weight(1f))
                    endField(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun PeriodConflictBanner(
    title: String,
    detail: String,
    testTag: String
) {
    val shape = RoundedCornerShape(RadiusTokens.Well)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.errorContainer)
            .border(BorderTokens.Strong, MaterialTheme.colorScheme.error, shape)
            .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
            .testTag(testTag)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

/**
 * 供 `#22` Preview 与 Roborazzi 截图复用的弹窗卡片壳（视觉 Token 与 [XPeachAlertDialog] 完全一致，
 * 避免 Robolectric SDK 36 录制原生 `Dialog` + `OutlinedTextField` 触发空闲循环挂死）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimetableDialogCardShell(
    title: @Composable () -> Unit,
    body: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(RadiusTokens.Dialog)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = AlphaTokens.Disabled))
            .padding(horizontal = SpacingTokens.Xl, vertical = SpacingTokens.Xxl),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = modifier
                .widthIn(min = TouchTargetTokens.DialogMinWidth, max = TouchTargetTokens.DialogMaxWidth)
                .fillMaxWidth(),
            shape = shape,
            color = XPeachTheme.dialogSurfaceColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = ElevationTokens.None,
            shadowElevation = ElevationTokens.Dialog
        ) {
            Column(
                modifier = Modifier.padding(
                    start = SpacingTokens.DialogContent,
                    top = SpacingTokens.DialogContent,
                    end = SpacingTokens.DialogContent,
                    bottom = SpacingTokens.DialogBottom
                )
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge) {
                        Box(modifier = Modifier.padding(bottom = SpacingTokens.Lg)) {
                            title()
                        }
                    }
                }
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                        Box(
                            modifier = Modifier
                                .weight(weight = 1f, fill = false)
                                .padding(bottom = SpacingTokens.DialogBottom)
                        ) {
                            body()
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    dismissButton()
                    confirmButton()
                }
            }
        }
    }
}
