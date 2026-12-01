package cn.edu.haut.campus.feature.today.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.model.CalendarOverride
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.model.TermDateStatus
import cn.edu.haut.campus.feature.today.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

internal const val STRIP_TOTAL_DAYS = 2001
internal const val STRIP_CENTER_INDEX = 1000

/**
 * 计算日期条首个可见下标：优先以所在周周一对齐；当视口可容纳格数不足 7 天（如 200% 大字号或窄屏）
 * 且选中日超出周一对齐窗口（如周六/周日）时，将首项向右钳制以保证选中日完整落入可视区。
 */
internal fun computeWeekStripStartIndex(
    selectedDate: LocalDate,
    todayDate: LocalDate,
    visibleCount: Int
): Int {
    val safeVisibleCount = visibleCount.coerceIn(1, 7)
    val selectedIndex = (STRIP_CENTER_INDEX + ChronoUnit.DAYS.between(todayDate, selectedDate).toInt())
        .coerceIn(0, STRIP_TOTAL_DAYS - 1)
    val targetMonday = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val mondayIndex = (STRIP_CENTER_INDEX + ChronoUnit.DAYS.between(todayDate, targetMonday).toInt())
        .coerceIn(0, STRIP_TOTAL_DAYS - 1)
    val minStartForSelected = selectedIndex - (safeVisibleCount - 1)
    val maxValidStart = (STRIP_TOTAL_DAYS - safeVisibleCount).coerceAtLeast(0)
    return maxOf(mondayIndex, minStartForSelected).coerceIn(0, maxValidStart)
}

internal fun doesDateHaveClasses(
    date: LocalDate,
    term: Term?,
    termRules: List<CourseScheduleRule>,
    calendarOverrides: List<CalendarOverride>,
    occurrenceOverrides: List<OccurrenceOverride>
): Boolean {
    if (term == null || termRules.isEmpty()) return false
    val resolved = TeachingWeekCalculator.resolveDate(date, term, calendarOverrides)
    if (resolved.status == TermDateStatus.HOLIDAY_NO_CLASS) return false
    val weekNo = resolved.teachingWeek ?: return false
    val canceledRulesOnDate = occurrenceOverrides
        .filter { it.date == date && it.canceled }
        .mapNotNull { it.courseRuleId }
        .toSet()
    return termRules.any { rule ->
        rule.id !in canceledRulesOnDate &&
            rule.weekday == resolved.weekdayUsed &&
            (rule.weeks.isEmpty() || weekNo in rule.weeks)
    }
}

@Composable
internal fun WeekDaySelectorStrip(
    selectedDate: LocalDate,
    todayDate: LocalDate,
    term: Term?,
    termRules: List<CourseScheduleRule>,
    calendarOverrides: List<CalendarOverride>,
    occurrenceOverrides: List<OccurrenceOverride>,
    onSelectDate: (LocalDate) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit
) {
    val reducedMotion = XPeachTheme.reducedMotion
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val isLargeFont = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val prevWeekLabel = stringResource(R.string.cis_today_week_prev)
    val nextWeekLabel = stringResource(R.string.cis_today_week_next)

    XPeachCard(
        contentPadding = PaddingValues(horizontal = SpacingTokens.Xs, vertical = SpacingTokens.Regular)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { isTraversalGroup = true },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .testTag("today_week_prev_button")
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinInteractive,
                        minHeight = TouchTargetTokens.MinInteractive
                    )
                    .clip(RoundedCornerShape(RadiusTokens.Md))
                    .semantics(mergeDescendants = true) {
                        contentDescription = prevWeekLabel
                    }
                    .clickable(role = Role.Button, onClick = onPreviousWeek),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(SizeTokens.IconMd)
                )
            }

            BoxWithConstraints(
                modifier = Modifier.weight(1f)
            ) {
                val minCellWidth = if (isLargeFont) {
                    TouchTargetTokens.MinInteractive
                } else {
                    SizeTokens.Size32
                }
                val itemWidth = maxOf(maxWidth / 7, minCellWidth)
                val itemWidthPx = with(density) { itemWidth.roundToPx() }.coerceAtLeast(1)
                val visibleCount = if (constraints.hasBoundedWidth) {
                    (constraints.maxWidth / itemWidthPx).coerceIn(1, 7)
                } else {
                    7
                }
                val initialFirstIndex = remember(todayDate) {
                    computeWeekStripStartIndex(
                        selectedDate = selectedDate,
                        todayDate = todayDate,
                        visibleCount = visibleCount
                    )
                }
                val lazyListState = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstIndex)

                LaunchedEffect(selectedDate, todayDate, visibleCount, itemWidthPx, reducedMotion) {
                    val selectedIndex = (STRIP_CENTER_INDEX + ChronoUnit.DAYS.between(todayDate, selectedDate).toInt())
                        .coerceIn(0, STRIP_TOTAL_DAYS - 1)
                    val layoutInfo = lazyListState.layoutInfo
                    val viewportStart = layoutInfo.viewportStartOffset
                    val viewportEnd = layoutInfo.viewportEndOffset
                    val layoutMatchesCurrentWidth = layoutInfo.visibleItemsInfo.isNotEmpty() &&
                        layoutInfo.visibleItemsInfo.all { it.size == itemWidthPx }
                    val isSelectedFullyVisible = if (layoutMatchesCurrentWidth) {
                        layoutInfo.visibleItemsInfo.any { info ->
                            info.index == selectedIndex &&
                                info.offset >= viewportStart &&
                                (info.offset + info.size <= viewportEnd || info.offset == viewportStart)
                        }
                    } else {
                        val firstVisible = lazyListState.firstVisibleItemIndex
                        val firstOffset = lazyListState.firstVisibleItemScrollOffset
                        firstOffset == 0 && selectedIndex in firstVisible until (firstVisible + visibleCount)
                    }
                    if (!isSelectedFullyVisible) {
                        val targetStart = computeWeekStripStartIndex(
                            selectedDate = selectedDate,
                            todayDate = todayDate,
                            visibleCount = visibleCount
                        )
                        if (reducedMotion) {
                            lazyListState.scrollToItem(targetStart)
                        } else {
                            lazyListState.animateScrollToItem(targetStart)
                        }
                    }
                }

                LazyRow(
                    state = lazyListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(
                        count = STRIP_TOTAL_DAYS,
                        key = { index -> index }
                    ) { index ->
                        val date = remember(todayDate, index) {
                            todayDate.plusDays((index - STRIP_CENTER_INDEX).toLong())
                        }
                        val isSelected = date == selectedDate
                        val isToday = date == todayDate
                        val hasClasses = remember(date, term, termRules, calendarOverrides, occurrenceOverrides) {
                            doesDateHaveClasses(date, term, termRules, calendarOverrides, occurrenceOverrides)
                        }
                        val classStateLabel = stringResource(
                            if (hasClasses) R.string.cis_today_day_a11y_has_class else R.string.cis_today_day_a11y_no_class
                        )
                        val dayA11yDesc = if (isToday) {
                            stringResource(
                                R.string.cis_today_day_a11y_today_format,
                                date.monthValue,
                                date.dayOfMonth,
                                date.dayOfWeek.ChineseLabel,
                                classStateLabel
                            )
                        } else {
                            stringResource(
                                R.string.cis_today_day_a11y_format,
                                date.monthValue,
                                date.dayOfMonth,
                                date.dayOfWeek.ChineseLabel,
                                classStateLabel
                            )
                        }

                        Column(
                            modifier = Modifier
                                .width(itemWidth)
                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .clip(RoundedCornerShape(RadiusTokens.Control))
                                .background(
                                    when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        isToday -> MaterialTheme.colorScheme.primaryContainer
                                        else -> Color.Transparent
                                    }
                                )
                                .semantics(mergeDescendants = true) {
                                    selected = isSelected
                                    contentDescription = dayA11yDesc
                                }
                                .clickable(role = Role.Tab) { onSelectDate(date) }
                                .padding(vertical = SpacingTokens.Sm),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs, Alignment.CenterVertically)
                        ) {
                            Text(
                                text = date.dayOfWeek.ChineseLabel.replace("周", ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                                    isToday -> XPeachTheme.readablePrimary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = if (date.dayOfMonth == 1) "${date.monthValue}月" else "${date.dayOfMonth}",
                                style = if (date.dayOfMonth == 1 && date.monthValue >= 10) {
                                    MaterialTheme.typography.labelSmall
                                } else if (date.dayOfMonth == 1) {
                                    MaterialTheme.typography.labelMedium
                                } else {
                                    MaterialTheme.typography.titleMedium
                                },
                                fontWeight = if (isSelected || isToday || date.dayOfMonth == 1) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Medium
                                },
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> XPeachTheme.readablePrimary
                                    date.dayOfMonth == 1 -> XPeachTheme.readablePrimary
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                            Box(
                                modifier = Modifier
                                    .size(SizeTokens.IndicatorThin)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            !hasClasses -> Color.Transparent
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            isToday -> XPeachTheme.readablePrimary
                                            else -> XPeachTheme.readablePrimary
                                        }
                                    )
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .testTag("today_week_next_button")
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinInteractive,
                        minHeight = TouchTargetTokens.MinInteractive
                    )
                    .clip(RoundedCornerShape(RadiusTokens.Md))
                    .semantics(mergeDescendants = true) {
                        contentDescription = nextWeekLabel
                    }
                    .clickable(role = Role.Button, onClick = onNextWeek),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(SizeTokens.IconMd)
                )
            }
        }
    }
}
