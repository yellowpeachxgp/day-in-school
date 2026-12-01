package cn.edu.haut.campus.feature.today.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.guide.GUIDE_PROCEDURE_TITLE_METADATA_KEY
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineEvent
import cn.edu.haut.campus.core.timeline.TimelineKind
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun TodayProcedureReminders(date: LocalDate, timelineEvents: List<TimelineEvent>) {
    val reminders = remember(date, timelineEvents) {
        timelineEvents.filter { event ->
            event.kind == TimelineKind.PROCEDURE_STEP && event.status != EventStatus.CANCELLED_TODAY &&
                event.overlaps(
                    TimeWindow(
                        date.atStartOfDay(event.zone).toInstant(),
                        date.plusDays(1).atStartOfDay(event.zone).toInstant()
                    )
                )
        }
    }
    if (reminders.isEmpty()) return

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            Text(
                text = "办事提醒",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            reminders.forEach { event ->
                Column {
                    Text(event.title, style = MaterialTheme.typography.bodyMedium)
                    val start = event.start.atZone(event.zone)
                    val end = event.end?.atZone(event.zone)
                    val time = if (end == null) formatTime(start, date)
                    else formatTime(start, date) + "–" + formatTime(end, date)
                    val details = listOfNotNull(
                        time,
                        event.sourceMetadata[GUIDE_PROCEDURE_TITLE_METADATA_KEY],
                        "已完成".takeIf { event.status == EventStatus.DONE }
                    )
                    Text(
                        text = details.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val dateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.ROOT)

private fun formatTime(time: ZonedDateTime, displayedDate: LocalDate): String =
    time.format(if (time.toLocalDate() == displayedDate) timeFormatter else dateTimeFormatter)
