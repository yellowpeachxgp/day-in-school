package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.model.ClassOccurrence
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimetableWeekListView(
    weekDates: List<LocalDate>,
    today: LocalDate,
    weekOccurrencesMap: Map<LocalDate, List<ClassOccurrence>>,
    onEditOccurrence: (ClassOccurrence) -> Unit,
    onNavigateToMapWithRoom: (String) -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
    ) {
        val totalClasses = weekOccurrencesMap.values.sumOf { it.size }
        if (totalClasses == 0) {
            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "本周无课",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                Text(
                    text = "可在「总课表」查看全学期课程",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        for (date in weekDates) {
            val dayList = weekOccurrencesMap[date].orEmpty().sortedBy { it.startTime }
            if (dayList.isEmpty()) continue
            val isToday = date == today

            XPeachCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (isToday) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
                }
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Text(
                            text = "${date.dayOfWeek.ChineseLabel} (${date.format(SHORT_DATE_FMT)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isToday) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (isToday) {
                            XPeachStatusDotText(
                                text = "今天",
                                dotColor = XPeachTheme.readablePrimary,
                                textColor = XPeachTheme.readablePrimary
                            )
                        }
                    }
                    Text(
                        text = "${dayList.size} 节课",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(SpacingTokens.Sm))

                Column {
                    dayList.forEachIndexed { idx, occ ->
                        val accentColor = XPeachTheme.courseAccent(occ.colorArgb)
                        val conflict = dayList.any { occ.conflictsWith(it) }
                        val timeLabel = occ.formatTimeOrPeriodRange(PERIOD_TIME_FMT) +
                            if (conflict) " · 时间冲突" else if (occ.overrideId != null) " · 已调整" else ""
                        XPeachInsetDivider(verticalPadding = if (idx == 0) SpacingTokens.Xs else SpacingTokens.Md)
                        if (isLargeFont) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                    .clip(RoundedCornerShape(RadiusTokens.Md))
                                    .clickable(role = Role.Button) { onEditOccurrence(occ) }
                                    .padding(vertical = SpacingTokens.Xs),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(SizeTokens.IndicatorThin)
                                        .clip(RoundedCornerShape(RadiusTokens.Xxs))
                                        .background(accentColor)
                                )
                                Text(
                                    text = occ.courseName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (conflict) MaterialTheme.colorScheme.error else accentColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = occ.rawRoom.ifBlank { "地点待定" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (occ.rawRoom.isNotBlank()) {
                                    XPeachFilterPill(
                                        label = "去教室",
                                        selected = false,
                                        compact = true,
                                        onClick = { onNavigateToMapWithRoom(occ.rawRoom) }
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                    .height(IntrinsicSize.Min)
                                    .clip(RoundedCornerShape(RadiusTokens.Md))
                                    .clickable(role = Role.Button) { onEditOccurrence(occ) }
                                    .padding(vertical = SpacingTokens.Xxs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(SizeTokens.IndicatorThin)
                                        .fillMaxHeight()
                                        .padding(vertical = SpacingTokens.Xxs)
                                        .clip(RoundedCornerShape(RadiusTokens.Xxs))
                                        .background(accentColor)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.Regular))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = SpacingTokens.Regular),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = occ.courseName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = timeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = if (conflict) MaterialTheme.colorScheme.error else accentColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = occ.rawRoom.ifBlank { "地点待定" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (occ.rawRoom.isNotBlank()) {
                                    XPeachFilterPill(
                                        label = "去教室",
                                        selected = false,
                                        compact = true,
                                        onClick = { onNavigateToMapWithRoom(occ.rawRoom) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(
            modifier = Modifier
                .testTag("timetable_weeklist_dock_clearance")
                .navigationBarsPadding()
                .height(SpacingTokens.FloatingDockClearance)
        )
    }
}
