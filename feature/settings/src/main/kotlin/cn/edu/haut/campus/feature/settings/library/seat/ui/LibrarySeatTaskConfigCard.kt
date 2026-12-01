package cn.edu.haut.campus.feature.settings.library.seat.ui

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.LibraryBookingSchoolWindow
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.R
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val SEAT_WINDOW_HM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun buildDynamicQuickTimePresets(
    window: LibraryBookingSchoolWindow
): List<Pair<LocalTime, String>> {
    val startLabel = "${window.startsAt.format(SEAT_WINDOW_HM_FMT)} 窗口起点"
    val candidates = linkedMapOf(
        window.startsAt to startLabel,
        LocalTime.of(7, 30) to "07:30",
        LocalTime.of(8, 0) to "08:00",
        LocalTime.of(8, 30) to "08:30",
        LocalTime.of(9, 0) to "09:00",
        LocalTime.of(12, 30) to "12:30",
        LocalTime.of(14, 0) to "14:00",
        LocalTime.of(18, 0) to "18:00",
        LocalTime.of(20, 59) to "20:59"
    )
    return candidates.entries
        .filter { (time, _) -> time in window }
        .sortedBy { it.key }
        .map { it.key to it.value }
}

internal fun allowedHoursInWindow(window: LibraryBookingSchoolWindow): List<Int> {
    val lastValidMinute = window.endsBefore.minusMinutes(1)
    val startH = window.startsAt.hour
    val endH = lastValidMinute.hour
    return if (startH <= endH) (startH..endH).toList() else listOf(startH)
}

internal fun allowedMinutesForHour(
    hour: Int,
    window: LibraryBookingSchoolWindow
): List<Int> {
    val baseOptions = listOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 59)
    val valid = baseOptions.filter { minute -> LocalTime.of(hour, minute) in window }
    return valid.ifEmpty { listOf(window.startsAt.minute) }
}

/**
 * 第一步：日期与自定义目标时刻 T 配置卡。
 *
 * 严格遵守 SYSTEM_CONTRACT §I.1 / AGENTS §6：
 * 目标时刻 T 完全由用户在校方规则窗口 `[schoolWindow.startsAt, schoolWindow.endsBefore)` 内自由自定义，
 * 绝不把 07:00 写死为唯一或固定预约时间。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatTaskConfigCard(
    context: Context,
    schoolWindow: LibraryBookingSchoolWindow,
    dateSelection: String,
    todayDate: LocalDate,
    tomorrowDate: LocalDate,
    targetDate: LocalDate,
    selectedHour: Int,
    selectedMinute: Int,
    targetTimeText: String,
    showMoreTimeSlots: Boolean,
    selectedRepeatDays: Int,
    onChooseDate: (String) -> Unit,
    onSelectTime: (hour: Int, minute: Int) -> Unit,
    onToggleMoreTimeSlots: () -> Unit,
    onSelectRepeatDays: (Int) -> Unit,
    clock: Clock = Clock.system(schoolWindow.zoneId),
    modifier: Modifier = Modifier
) {
    val reducedMotion = XPeachTheme.reducedMotion
    val useTomorrow = dateSelection == "TOMORROW"
    val windowStartText = remember(schoolWindow) { schoolWindow.startsAt.format(SEAT_WINDOW_HM_FMT) }
    val windowEndText = remember(schoolWindow) { schoolWindow.endsBefore.format(SEAT_WINDOW_HM_FMT) }
    val quickPresets = remember(schoolWindow) { buildDynamicQuickTimePresets(schoolWindow) }
    val hourOptions = remember(schoolWindow) { allowedHoursInWindow(schoolWindow) }
    val minuteOptions = remember(selectedHour, schoolWindow) { allowedMinutesForHour(selectedHour, schoolWindow) }

    XPeachCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Text(
                text = "1. 选择日期与自定义目标时刻 T",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(
                    R.string.settings_libtools_seat_window_hint,
                    windowStartText,
                    windowEndText
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = "明天 ($tomorrowDate)",
                    selected = useTomorrow,
                    onClick = { onChooseDate("TOMORROW") }
                )
                XPeachFilterPill(
                    label = "今天 ($todayDate)",
                    selected = dateSelection == "TODAY",
                    onClick = {
                        onChooseDate("TODAY")
                        val nowLocal = LocalTime.now(clock)
                        val picked = LocalTime.of(selectedHour, selectedMinute)
                        if (picked.isBefore(nowLocal) && nowLocal in schoolWindow) {
                            val nextMin = ((nowLocal.minute / 5) + 1) * 5
                            val candidate = if (nextMin < 60) {
                                LocalTime.of(nowLocal.hour, nextMin)
                            } else {
                                LocalTime.of((nowLocal.hour + 1).coerceAtMost(23), 0)
                            }
                            if (candidate in schoolWindow) {
                                onSelectTime(candidate.hour, candidate.minute)
                            }
                        }
                    }
                )
                CampusTextButton(
                    label = if (dateSelection !in setOf("TODAY", "TOMORROW")) {
                        "指定日期：$targetDate"
                    } else {
                        "选择指定日期"
                    },
                    onClick = {
                        DatePickerDialog(
                            context,
                            { _, year, month, day ->
                                onChooseDate(LocalDate.of(year, month + 1, day).toString())
                            },
                            targetDate.year,
                            targetDate.monthValue - 1,
                            targetDate.dayOfMonth
                        ).show()
                    }
                )
            }

            Text(
                text = "今天、明天会随日期更新并重新查询；指定日期保持固定。跨日后请核实座位并重新确认。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "目标提醒时刻 T（当前已选 $targetTimeText）",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for ((presetTime, label) in quickPresets) {
                    XPeachFilterPill(
                        label = label,
                        selected = selectedHour == presetTime.hour && selectedMinute == presetTime.minute,
                        onClick = { onSelectTime(presetTime.hour, presetTime.minute) }
                    )
                }
                XPeachFilterPill(
                    label = if (showMoreTimeSlots) "收起自定义 ▲" else "自定义时间 ▼",
                    selected = showMoreTimeSlots,
                    onClick = onToggleMoreTimeSlots
                )
            }

            AnimatedVisibility(
                visible = showMoreTimeSlots,
                enter = expandVertically(MotionTokens.tweenOrSnap(MotionTokens.TrackMs, reducedMotion)) +
                    fadeIn(MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion)),
                exit = shrinkVertically(MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion)) +
                    fadeOut(MotionTokens.tweenOrSnap(MotionTokens.FastMs, reducedMotion))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = SpacingTokens.Xs),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Text(
                        text = "选择小时（窗口 $windowStartText 起，$windowEndText 前）：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for (h in hourOptions) {
                            XPeachFilterPill(
                                label = "%02d点".format(h),
                                selected = selectedHour == h,
                                onClick = {
                                    val validMins = allowedMinutesForHour(h, schoolWindow)
                                    val nextMinute = if (selectedMinute in validMins) {
                                        selectedMinute
                                    } else {
                                        validMins.first()
                                    }
                                    onSelectTime(h, nextMinute)
                                }
                            )
                        }
                    }
                    Text(
                        text = "选择分钟：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for (m in minuteOptions) {
                            XPeachFilterPill(
                                label = "%02d分".format(m),
                                selected = selectedMinute == m,
                                onClick = { onSelectTime(selectedHour, m) }
                            )
                        }
                    }
                }
            }

            Text(
                text = "连续预约周期",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                val repeatOptions = listOf(
                    1 to "仅提醒 1 天",
                    3 to "连续 3 天",
                    7 to "连续 7 天",
                    14 to "连续 14 天",
                    30 to "连续 30 天"
                )
                for ((days, label) in repeatOptions) {
                    XPeachFilterPill(
                        label = label,
                        selected = selectedRepeatDays == days,
                        onClick = { onSelectRepeatDays(days) }
                    )
                }
            }
            if (selectedRepeatDays > 1) {
                Text(
                    text = "$targetDate 至 ${targetDate.plusDays((selectedRepeatDays - 1).toLong())}，每天 $targetTimeText 提醒你到学校官方页面手动预约。",
                    style = MaterialTheme.typography.labelSmall,
                    color = XPeachTheme.readablePrimary
                )
            }
        }
    }
}
