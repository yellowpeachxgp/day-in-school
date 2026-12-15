package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.runtime.remember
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
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.designsystem.tokens.TypographyTokens
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.domain.WeeksSetParser
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.feature.timetable.state.UnscheduledPracticalCourseUiModel
import java.time.DayOfWeek

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RawMasterTimetableView(
    termDisplayName: String,
    termId: String?,
    courses: List<Course>,
    rules: List<CourseScheduleRule>,
    unscheduledCourses: List<UnscheduledPracticalCourseUiModel> = emptyList(),
    canceledOverridesCount: Int = 0,
    onAddManualCourse: () -> Unit = {},
    onEditRule: (CourseScheduleRule) -> Unit = {},
    onScheduleUnscheduledCourse: (UnscheduledPracticalCourseUiModel) -> Unit = {},
    onOpenCanceledCourses: () -> Unit = {},
    onNavigateToImporter: () -> Unit,
    onNavigateToMapWithRoom: (String) -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val termRules = remember(rules, termId) {
        rules.filter { it.termId == termId }
    }
    val courseMap = remember(courses) { courses.associateBy { it.id } }
    val sortedRules = remember(termRules, courseMap) {
        termRules.sortedWith(
            compareBy<CourseScheduleRule> { it.weekday.value }
                .thenBy { it.startPeriod }
                .thenBy { it.weeks.minOrNull() ?: 1 }
        )
    }
    val distinctCourseCount = remember(termRules) {
        termRules.map { it.courseId }.distinct().size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        // 1. 原始全学期总表概览与课表互通入口
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Column(
                    modifier = Modifier.padding(end = SpacingTokens.Regular),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                ) {
                    Text(
                        text = termDisplayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "共 $distinctCourseCount 门课 · ${sortedRules.size} 个时段",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CampusTonalButton(
                    label = "导入/导出",
                    onClick = onNavigateToImporter
                )
            }
        }

        // 2. 教务原始 7×5 大节全周次总览表（支持横向宽列滑动，多周次课程独立成卡绝不糊字）
        XPeachCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.CardInnerHorizontal)
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.Xxs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
            ) {
                Text(
                    text = "全学期课表",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "左右滑动 ›",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Md))

            val bigSlots = remember(sortedRules) {
                buildList {
                    add(1 to 2)
                    add(3 to 4)
                    add(5 to 6)
                    add(7 to 8)
                    add(9 to 10)
                    if (sortedRules.any { it.endPeriod > 10 }) {
                        add(11 to 12)
                    }
                }
            }
            val hasWeekendRules = remember(sortedRules) {
                sortedRules.any { it.weekday.value >= 6 }
            }
            val days = remember(hasWeekendRules) {
                if (hasWeekendRules) DayOfWeek.entries else DayOfWeek.entries.take(5)
            }
            val colWidth = when {
                isLargeFont && days.size == 5 -> SizeTokens.Size96 + SpacingTokens.Xl
                isLargeFont -> SizeTokens.Size96
                days.size == 5 -> SizeTokens.Size80 + SpacingTokens.Sm
                else -> SizeTokens.Size72
            }
            val slotAxisWidth = if (isLargeFont) SizeTokens.Size48 else SizeTokens.Size32

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.width(slotAxisWidth))
                    for (d in days) {
                        Box(
                            modifier = Modifier
                                .width(colWidth)
                                .padding(horizontal = SpacingTokens.Xxs),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = d.ChineseLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                for ((sp, ep) in bigSlots) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(slotAxisWidth)
                                .padding(top = SpacingTokens.Md),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "$sp-$ep",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = XPeachTheme.readablePrimary
                            )
                            Text(
                                text = "节",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        for (d in days) {
                            val slotRules = sortedRules.filter { r ->
                                r.weekday == d && r.startPeriod <= ep && r.endPeriod >= sp
                            }
                            Column(
                                modifier = Modifier
                                    .width(colWidth)
                                    .clip(RoundedCornerShape(RadiusTokens.Sm))
                                    .background(
                                        if (slotRules.isNotEmpty()) {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                                        }
                                    )
                                    .padding(SpacingTokens.Compact),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                if (slotRules.isEmpty()) {
                                    Spacer(modifier = Modifier.height(SizeTokens.Size36))
                                } else {
                                    for (r in slotRules) {
                                        val c = courseMap[r.courseId]
                                        val rawArgb = c?.colorArgb ?: ColorTokens.HautBlueSeedArgb
                                        val accentColor = XPeachTheme.courseAccent(rawArgb)
                                        val compactRoom = formatCompactGridRoom(r.rawRoom)
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                                .clip(RoundedCornerShape(RadiusTokens.Xs))
                                                .background(XPeachTheme.courseContainer(rawArgb, active = false))
                                                .border(
                                                    BorderTokens.Subtle,
                                                    XPeachTheme.courseBorder(rawArgb, active = false),
                                                    RoundedCornerShape(RadiusTokens.Xs)
                                                )
                                                .clickable(role = Role.Button) { onEditRule(r) }
                                                .padding(horizontal = SpacingTokens.Xs, vertical = SpacingTokens.Xs),
                                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                        ) {
                                            Text(
                                                text = c?.name ?: "课程",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    lineHeight = TypographyTokens.CompactLabelLineHeight,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = if (days.size == 5) 3 else 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (compactRoom.isNotBlank()) {
                                                Text(
                                                    text = compactRoom,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        lineHeight = TypographyTokens.MicroTightLineHeight,
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = accentColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = WeeksSetParser.format(r.weeks),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    lineHeight = TypographyTokens.MicroTightLineHeight
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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

        // 3. 原始排课完整明细清单（含周次、节次、教师、教室、来源徽章、编辑与添加）
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = "课程管理与排课明细 (${sortedRules.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    if (canceledOverridesCount > 0) {
                        XPeachFilterPill(
                            label = "单次调整 ($canceledOverridesCount)",
                            selected = false,
                            compact = true,
                            onClick = onOpenCanceledCourses
                        )
                    }
                    XPeachFilterPill(
                        label = "+ 添加课程",
                        selected = true,
                        compact = true,
                        onClick = onAddManualCourse
                    )
                }
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))

            if (sortedRules.isEmpty()) {
                Text(
                    text = "暂无课程，可从教务系统同步或点击右上角手动添加",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column {
                    sortedRules.forEachIndexed { idx, rule ->
                        val course = courseMap[rule.courseId]
                        val weeksText = WeeksSetParser.format(rule.weeks)
                        val time = if (rule.customStartTime != null && rule.customEndTime != null) {
                            "${rule.customStartTime}–${rule.customEndTime}"
                        } else "第${rule.startPeriod}-${rule.endPeriod}节"
                        val isUserEdited = course?.source == CourseSource.MANUAL ||
                            course?.userModified == true ||
                            rule.userModified
                        val sourceLabel = when {
                            course?.source == CourseSource.MANUAL -> "手动添加"
                            course?.userModified == true || rule.userModified -> "已手动调整"
                            else -> "教务同步"
                        }
                        val sourceKind = if (isUserEdited) {
                            ProvenanceBadgeKind.USER_REPORTED
                        } else {
                            ProvenanceBadgeKind.OFFICIAL
                        }

                        XPeachInsetDivider(verticalPadding = if (idx == 0) SpacingTokens.Xs else SpacingTokens.Md)
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .clip(RoundedCornerShape(RadiusTokens.Md))
                                .clickable(role = Role.Button) { onEditRule(rule) }
                                .padding(vertical = SpacingTokens.Xxs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            Column(
                                modifier = Modifier.padding(end = SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = course?.name ?: "未知课程",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    ProvenanceBadge(
                                        kind = sourceKind,
                                        compact = true,
                                        customLabel = sourceLabel
                                    )
                                }
                                Text(
                                    text = "${rule.weekday.ChineseLabel} $time · $weeksText",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = XPeachTheme.readablePrimary
                                )
                                Text(
                                    text = "教室：${rule.rawRoom}${course?.teacher?.let { " · 教师：$it" } ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                XPeachFilterPill(
                                    label = "编辑",
                                    selected = false,
                                    compact = true,
                                    onClick = { onEditRule(rule) }
                                )
                                if (rule.rawRoom.isNotBlank() && !rule.rawRoom.contains("待定")) {
                                    XPeachFilterPill(
                                        label = "定位",
                                        selected = false,
                                        compact = true,
                                        onClick = { onNavigateToMapWithRoom(rule.rawRoom) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (unscheduledCourses.isNotEmpty()) {
            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "实践课程 (${unscheduledCourses.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                Text(
                    text = "教务未指定固定节次，点击「设置时间」可排入周课表",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                Column {
                    unscheduledCourses.forEachIndexed { idx, item ->
                        XPeachInsetDivider(verticalPadding = if (idx == 0) SpacingTokens.Xs else SpacingTokens.Sm)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            Column(
                                modifier = Modifier.padding(end = SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    XPeachStatusDotText(
                                        text = item.category.takeIf { it.isNotBlank() } ?: "实践环节"
                                    )
                                }
                                Text(
                                    text = listOfNotNull(
                                        item.teacher?.takeIf { it.isNotBlank() }?.let { "教师：$it" },
                                        item.rawWeeks.takeIf { it.isNotBlank() }?.let { "周次：$it" },
                                        item.creditPlain?.takeIf { it.isNotBlank() }?.let { "${it}学分" }
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            XPeachFilterPill(
                                label = "设置时间",
                                selected = true,
                                compact = true,
                                onClick = { onScheduleUnscheduledCourse(item) }
                            )
                        }
                    }
                }
            }
        }

        Spacer(
            modifier = Modifier
                .testTag("timetable_master_dock_clearance")
                .navigationBarsPadding()
                .height(SpacingTokens.FloatingDockClearance)
        )
    }
}
