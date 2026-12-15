package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.Term
import java.time.LocalTime

internal fun Modifier.swipeWeek(week: Int, limit: Int, onSelect: (Int) -> Unit): Modifier =
    pointerInput(week, limit) {
        var drag = 0f
        val threshold = TouchTargetTokens.MinInteractive.toPx()
        detectHorizontalDragGestures(
            onDragStart = { drag = 0f },
            onHorizontalDrag = { change, distance ->
                change.consume()
                drag += distance
            },
            onDragEnd = {
                if (drag < -threshold && week < limit) onSelect(week + 1)
                if (drag > threshold && week > 1) onSelect(week - 1)
            }
        )
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeekPicker(
    term: Term,
    selected: Int,
    current: Int?,
    compact: Boolean,
    enlarged: Boolean,
    onCompact: (Boolean) -> Unit,
    onEnlarged: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选周与显示") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    XPeachFilterPill(label = "紧凑卡片", selected = compact, onClick = { onCompact(!compact) })
                    XPeachFilterPill(label = "放大课表文字", selected = enlarged, onClick = { onEnlarged(!enlarged) })
                }
                for (week in 1..term.weekCount) {
                    val dates = TeachingWeekCalculator.datesOfTeachingWeek(term, week)
                    val range = "${dates.first().format(SHORT_DATE_FMT)} – ${dates.last().format(SHORT_DATE_FMT)}"
                    Text(
                        text = "第 $week 周   $range" + if (current == week) " · 本周" else "",
                        fontWeight = if (selected == week) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected == week) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().testTag("timetable_week_$week")
                            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                            .clickable(role = Role.Button) { onSelect(week) }
                    )
                }
            }
        },
        confirmButton = { CampusTextButton(label = "完成", onClick = onDismiss) }
    )
}

/** 按网格占用区间分组，包含部分重叠和连锁重叠。精确时间冲突另行判定。 */
internal fun gridGroups(rows: List<ClassOccurrence>): List<List<ClassOccurrence>> {
    val groups = mutableListOf<MutableList<ClassOccurrence>>()
    var end = 0
    for (row in rows.sortedWith(compareBy<ClassOccurrence> { it.startPeriod }.thenBy { it.startTime })) {
        if (groups.isEmpty() || row.startPeriod > end) groups.add(mutableListOf())
        groups.last().add(row)
        end = maxOf(end, row.endPeriod)
    }
    return groups
}

internal fun ClassOccurrence.conflictsWith(other: ClassOccurrence): Boolean =
    occurrenceId != other.occurrenceId && date == other.date && hasResolvedTime && other.hasResolvedTime &&
        startTime < other.endTime && other.startTime < endTime

/** 一节课占一格。课间停在格线，缺少作息时不虚构当前时间。 */
internal fun periodLinePosition(now: LocalTime, periods: Collection<PeriodTime>): Float? {
    val seconds = now.toSecondOfDay()
    var previous: Int? = null
    for (period in periods.sortedBy { it.periodNo }) {
        val start = period.startLocalTime.toSecondOfDay()
        val end = period.endLocalTime.toSecondOfDay()
        if (end <= start) continue
        if (seconds < start) return previous?.takeIf { it + 1 == period.periodNo }?.toFloat()
        if (seconds < end) return period.periodNo - 1 + (seconds - start).toFloat() / (end - start)
        previous = period.periodNo
    }
    return null
}
