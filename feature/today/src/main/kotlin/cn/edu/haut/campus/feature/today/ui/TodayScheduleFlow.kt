package cn.edu.haut.campus.feature.today.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.ClassStatus
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.ReminderEventOverride
import cn.edu.haut.campus.core.model.ReminderTaskDomain
import cn.edu.haut.campus.core.model.ReminderTaskStatus
import cn.edu.haut.campus.core.model.ScheduleBreakInterval
import cn.edu.haut.campus.core.model.TimelineOccurrenceState
import java.time.Instant
import java.time.LocalDate

internal fun formatOccurrenceReminderBadge(
    termId: String,
    item: TimelineOccurrenceState,
    globalReminderEnabled: Boolean,
    defaultLeadMinutes: Int,
    tasksByEventKey: Map<String, ReminderTaskDomain>,
    overridesByScope: Map<String, ReminderEventOverride>
): String? {
    if (item.status == ClassStatus.FINISHED) return null
    val occ = item.occurrence
    val eventKey = "CLASS:$termId:${occ.occurrenceId}"
    val occOverride = overridesByScope["OCCURRENCE:$eventKey"]
    val courseOverride = overridesByScope["COURSE:${occ.courseId}"]
    val enabled = occOverride?.enabledOverride
        ?: courseOverride?.enabledOverride
        ?: globalReminderEnabled
    if (!enabled) return "已静音"

    val activeTask = tasksByEventKey[eventKey]
    if (activeTask != null) {
        val triggerTime = Instant.ofEpochMilli(activeTask.scheduledAtEpochMs)
            .atZone(HAUT_ZONE_ID)
            .toLocalTime()
            .format(TIME_FMT)
        return when (activeTask.status) {
            ReminderTaskStatus.SNOOZED -> "$triggerTime 再提醒"
            ReminderTaskStatus.FIRED -> "已提醒"
            ReminderTaskStatus.PENDING -> "$triggerTime 提醒"
            else -> null
        }
    }

    if (item.status == ClassStatus.UPCOMING) {
        val leadMinutes = occOverride?.leadMinutesOverride
            ?: courseOverride?.leadMinutesOverride
            ?: defaultLeadMinutes
        return "课前${leadMinutes}分钟提醒"
    }
    return null
}

@Composable
internal fun EmptyDayTimelineBox(
    hasAnyCourses: Boolean,
    nextClassHint: cn.edu.haut.campus.core.model.NextClassDayHint?,
    onJumpToDate: (LocalDate) -> Unit,
    onOpenImporter: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SpacingTokens.Lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Text(
                text = if (hasAnyCourses) "当日无课" else "所选学期暂无排课",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (nextClassHint != null) {
                CampusTonalButton(
                    label = "查看 ${nextClassHint.nextDate.format(DATE_TITLE_FMT)} (${nextClassHint.firstCourseName})",
                    onClick = { onJumpToDate(nextClassHint.nextDate) }
                )
            } else if (!hasAnyCourses) {
                CampusTonalButton(
                    label = "导入课表",
                    onClick = onOpenImporter
                )
            }
        }
    }
}

/**
 * 极简流式日程列表：左列展示起止时间与节次，中列圆角彩条，右列呼吸感课程卡片，行内高亮正在上课/下一节课并提供一键去教室。
 * 在 150%+ 大字号下自动将时间槽折至卡片顶部，保障课程名与教室完整可读。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MinimalistDayScheduleFlow(
    items: List<TimelineOccurrenceState>,
    breakIntervals: List<ScheduleBreakInterval>,
    highlightedOccurrenceId: String?,
    termId: String,
    globalReminderEnabled: Boolean,
    defaultLeadMinutes: Int,
    tasksByEventKey: Map<String, ReminderTaskDomain>,
    overridesByScope: Map<String, ReminderEventOverride>,
    onItemClick: (TimelineOccurrenceState) -> Unit,
    onNavigateRoom: (String) -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val sortedItems = remember(items) {
        items.sortedBy { it.occurrence.startTime }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
    ) {
        sortedItems.forEachIndexed { index, item ->
            val occ = item.occurrence
            val isFinished = item.status == ClassStatus.FINISHED
            val isOngoing = item.status == ClassStatus.IN_PROGRESS
            val isHighlighted = isOngoing || (highlightedOccurrenceId != null && occ.occurrenceId == highlightedOccurrenceId)
            val accentColor = XPeachTheme.courseAccent(occ.colorArgb)
            val reminderBadge = formatOccurrenceReminderBadge(
                termId = termId,
                item = item,
                globalReminderEnabled = globalReminderEnabled,
                defaultLeadMinutes = defaultLeadMinutes,
                tasksByEventKey = tasksByEventKey,
                overridesByScope = overridesByScope
            )
            val cardShape = RoundedCornerShape(RadiusTokens.LiquidWell)
            val cardBorder = when {
                isOngoing -> BorderStroke(
                    BorderTokens.Strong,
                    XPeachTheme.courseBorder(occ.colorArgb, active = true)
                )
                isHighlighted -> BorderStroke(
                    BorderTokens.SpecularRim,
                    XPeachTheme.courseBorder(occ.colorArgb, active = false)
                )
                XPeachTheme.isLiquidGlass -> BorderStroke(
                    BorderTokens.Fresh,
                    XPeachTheme.specularRimBrush(intensity = 0.72f)
                )
                XPeachTheme.isDark -> BorderStroke(
                    BorderTokens.Fresh,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.60f)
                )
                else -> null
            }
            val cardColor = when {
                isOngoing -> XPeachTheme.courseContainer(occ.colorArgb, active = true)
                isHighlighted -> XPeachTheme.courseContainer(occ.colorArgb, active = false)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }

            val conflict = items.any { other ->
                val row = other.occurrence
                row.occurrenceId != occ.occurrenceId && row.hasResolvedTime && occ.hasResolvedTime &&
                    row.startTime < occ.endTime && occ.startTime < row.endTime
            }
            if (isLargeFont) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                        .alpha(if (isFinished) 0.62f else 1f)
                        .clip(cardShape)
                        .clickable(role = Role.Button) { onItemClick(item) },
                    shape = cardShape,
                    color = cardColor,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = cardBorder
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(SizeTokens.IndicatorThin)
                                .background(accentColor)
                        )
                        Column(
                            modifier = Modifier.padding(
                                horizontal = SpacingTokens.CardInnerHorizontal,
                                vertical = SpacingTokens.Lg
                            ),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                Text(
                                    text = occ.formatTimeOrPeriodRange(TIME_FMT),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = occ.periodRangeText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor
                                )
                                Text(
                                    text = if (conflict) "时间冲突" else if (occ.overrideId != null) "已调整" else item.statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (conflict) MaterialTheme.colorScheme.error else if (isHighlighted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = occ.courseName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = occ.rawRoom.ifBlank { "地点待定" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isHighlighted && occ.rawRoom.isNotBlank()) {
                                XPeachFilterPill(
                                    label = "去教室",
                                    selected = isOngoing,
                                    onClick = { onNavigateRoom(occ.rawRoom) }
                                )
                            }
                            if (!reminderBadge.isNullOrBlank()) {
                                Text(
                                    text = reminderBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = XPeachTheme.readablePrimary
                                )
                            }
                            occ.internalBreaksSummary?.let { brkText ->
                                Text(
                                    text = brkText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.activeInternalBreak != null) {
                                        XPeachTheme.readablePrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .alpha(if (isFinished) 0.62f else 1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左侧时间与节次列
                    Column(
                        modifier = Modifier
                            .width(SizeTokens.Size56)
                            .padding(vertical = SpacingTokens.Xs),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                    ) {
                        Text(
                            text = if (occ.hasResolvedTime) occ.startTime.format(TIME_FMT) else "时间",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = if (occ.hasResolvedTime) occ.endTime.format(TIME_FMT) else "待确认",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = occ.periodRangeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = accentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Spacer(modifier = Modifier.width(SpacingTokens.Lg))

                    // 竖向彩色圆角指示条
                    Box(
                        modifier = Modifier
                            .width(SizeTokens.IndicatorThin)
                            .fillMaxHeight()
                            .padding(vertical = SpacingTokens.Xs)
                            .clip(RoundedCornerShape(RadiusTokens.Xxs))
                            .background(accentColor)
                    )

                    Spacer(modifier = Modifier.width(SpacingTokens.Lg))

                    // 右侧课程内容柔和卡片
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                            .clip(cardShape)
                            .clickable(role = Role.Button) { onItemClick(item) },
                        shape = cardShape,
                        color = cardColor,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = cardBorder
                    ) {
                        Column(
                            modifier = Modifier.padding(
                                horizontal = SpacingTokens.CardInnerHorizontal,
                                vertical = SpacingTokens.Lg
                            ),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = occ.courseName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = SpacingTokens.Md)
                                )
                                Text(
                                    text = if (conflict) "时间冲突" else if (occ.overrideId != null) "已调整" else item.statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (conflict) MaterialTheme.colorScheme.error else if (isHighlighted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = occ.rawRoom.ifBlank { "地点待定" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = SpacingTokens.Md)
                                )
                                if (isHighlighted && occ.rawRoom.isNotBlank()) {
                                    XPeachFilterPill(
                                        label = "去教室",
                                        selected = isOngoing,
                                        onClick = { onNavigateRoom(occ.rawRoom) }
                                    )
                                }
                            }

                            if (!reminderBadge.isNullOrBlank()) {
                                Text(
                                    text = reminderBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = XPeachTheme.readablePrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            occ.internalBreaksSummary?.let { brkText ->
                                Text(
                                    text = brkText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.activeInternalBreak != null) {
                                        XPeachTheme.readablePrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 两门课之间的课间连接条
            val nextItem = sortedItems.getOrNull(index + 1)
            if (nextItem != null) {
                val matchingBreak = breakIntervals.firstOrNull {
                    it.startTime == occ.endTime && it.endTime == nextItem.occurrence.startTime
                }
                if (matchingBreak != null) {
                    val breakStartIndent = if (isLargeFont) {
                        SpacingTokens.Md
                    } else {
                        SizeTokens.Size56 + SpacingTokens.Lg + SpacingTokens.Hairline
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = breakStartIndent),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(BorderTokens.Medium)
                                .height(SizeTokens.Size18)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                        Spacer(modifier = Modifier.width(SpacingTokens.LgPlus))
                        Surface(
                            color = if (matchingBreak.isActiveNow) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            shape = RoundedCornerShape(RadiusTokens.Pill),
                            modifier = Modifier.then(
                                if (matchingBreak.requiresRoomChange) {
                                    Modifier
                                        .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                        .clip(RoundedCornerShape(RadiusTokens.Pill))
                                        .clickable(role = Role.Button) { onNavigateRoom(matchingBreak.toRoom) }
                                        .semantics(mergeDescendants = true) {}
                                } else {
                                    Modifier
                                }
                            )
                        ) {
                            Box(contentAlignment = Alignment.CenterStart) {
                                Text(
                                    text = buildString {
                                        append("${matchingBreak.label} ${matchingBreak.durationMinutes} 分钟")
                                        matchingBreak.roomTransferText?.let { append(" · $it") }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (matchingBreak.isActiveNow) {
                                        XPeachTheme.readablePrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = if (isLargeFont) 3 else 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(
                                        horizontal = if (matchingBreak.isActiveNow) SpacingTokens.Regular else SpacingTokens.None,
                                        vertical = SpacingTokens.Xxs
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
