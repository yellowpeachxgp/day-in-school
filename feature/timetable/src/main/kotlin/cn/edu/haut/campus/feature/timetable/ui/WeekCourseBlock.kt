package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.model.ClassOccurrence
import java.time.LocalTime

@Composable
internal fun WeekCourseBlock(
    rows: List<ClassOccurrence>,
    day: List<ClassOccurrence>,
    slotHeight: Dp,
    now: LocalTime?,
    compact: Boolean,
    onOpen: (ClassOccurrence) -> Unit
) {
    var choosing by remember(rows) { mutableStateOf(false) }
    val current = rows.firstOrNull { now != null && it.hasResolvedTime && now >= it.startTime && now < it.endTime }
    val first = current ?: rows.first()
    val start = rows.first().startPeriod
    val span = (rows.maxOf { it.endPeriod } - start + 1).coerceAtLeast(1)
    val conflict = rows.any { row -> day.any { row.conflictsWith(it) } }
    val label = when {
        conflict -> if (rows.size > 1) "冲突${rows.size}" else "冲突"
        rows.size > 1 -> "${rows.size}门"
        current != null -> "上课中"
        first.overrideId != null -> "已调"
        else -> null
    }
    val shape = RoundedCornerShape(RadiusTokens.Md)
    val accent = XPeachTheme.courseAccent(first.colorArgb)
    val room = formatCompactGridRoom(first.rawRoom, compact).ifBlank { first.rawRoom.ifBlank { "待定" } }
    val summary = rows.joinToString("，") {
        "${it.date.dayOfWeek.ChineseLabel} ${it.courseName} ${it.formatTimeOrPeriodRange(PERIOD_TIME_FMT)} ${it.rawRoom}"
    }
    Column(
        modifier = Modifier.fillMaxWidth()
            .offset(y = slotHeight * (start - 1))
            .height(slotHeight * span)
            .padding(SpacingTokens.Hairline)
            .testTag("timetable_cell_${first.occurrenceId}")
            .clip(shape)
            .background(XPeachTheme.courseContainer(first.colorArgb, active = current != null))
            .border(BorderTokens.Fresh, if (conflict) MaterialTheme.colorScheme.error else accent, shape)
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(label, summary).joinToString("，") }
            .clickable(role = Role.Button) {
                if (rows.size > 1) choosing = true else onOpen(first)
            }
            .padding(SpacingTokens.Xxs),
        verticalArrangement = Arrangement.Center
    ) {
        val style = MaterialTheme.typography.labelSmall
        if (label != null) {
            Text(
                label, style = style, fontWeight = FontWeight.Bold, maxLines = 1,
                color = if (conflict) MaterialTheme.colorScheme.error else accent
            )
        }
        Text(
            if (first.hasResolvedTime) first.startTime.format(PERIOD_TIME_FMT) else "待确认",
            style = style, maxLines = 1, fontWeight = FontWeight.Bold
        )
        Text(
            room, style = style, color = accent, fontWeight = FontWeight.Bold,
            maxLines = if (span == 1) 1 else 2, overflow = TextOverflow.Ellipsis
        )
        Text(
            first.courseName, style = style, maxLines = if (span == 1) 1 else if (compact) 3 else 5,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (choosing) {
        XPeachAlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(if (conflict) "时间冲突 · 选择课程" else "同一时段 · 选择课程") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (row in rows) {
                        Text(
                            "${row.formatTimeOrPeriodRange(PERIOD_TIME_FMT)} · ${row.rawRoom}\n${row.courseName} · ${row.teacher.orEmpty()}",
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .clickable(role = Role.Button) {
                                    choosing = false
                                    onOpen(row)
                                }.padding(vertical = SpacingTokens.Sm)
                        )
                    }
                }
            },
            confirmButton = { CampusTextButton(label = "关闭", onClick = { choosing = false }) }
        )
    }
}
