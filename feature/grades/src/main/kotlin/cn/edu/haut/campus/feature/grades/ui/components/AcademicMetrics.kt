package cn.edu.haut.campus.feature.grades.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.ExamScheduleItem
import cn.edu.haut.campus.core.model.TermGpaTrendPoint
import cn.edu.haut.campus.feature.grades.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamScheduleRowItem(
    exam: ExamScheduleItem,
    showTermBadge: Boolean,
    navigateToMapWithRoom: (String) -> Unit
) {
    val stackAction = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val stageBadge = if (showTermBadge) "${exam.termId} · ${exam.examStageLabel}" else exam.examStageLabel
    val roomSummary = buildString {
        append(exam.rawRoom)
        if (!exam.seatNumber.isNullOrBlank()) {
            append(" · 座位 ${exam.seatNumber}号")
        }
        append(" · ${exam.examFormat}")
    }
    val actionLabel = stringResource(R.string.cis_grades_action_go_exam_room)

    if (stackAction) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SpacingTokens.Lg),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = exam.courseName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                XPeachStatusDotText(text = stageBadge)
            }
            Text(
                text = exam.rawTimeText,
                style = MaterialTheme.typography.labelMedium,
                color = XPeachTheme.readablePrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = roomSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            CampusTonalButton(
                label = actionLabel,
                onClick = { navigateToMapWithRoom(exam.rawRoom) }
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SpacingTokens.Lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = SpacingTokens.Regular),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Compact)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Text(
                        text = exam.courseName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    XPeachStatusDotText(text = stageBadge)
                }
                Text(
                    text = exam.rawTimeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = XPeachTheme.readablePrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = roomSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            XPeachFilterPill(
                label = actionLabel,
                selected = true,
                compact = true,
                onClick = { navigateToMapWithRoom(exam.rawRoom) }
            )
        }
    }
}

@Composable
internal fun GpaCompactStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TermTrendChart(
    points: List<TermGpaTrendPoint>,
    metricIndex: Int,
    privacyMasked: Boolean
) {
    val lineColor = XPeachTheme.readablePrimary
    val values = points.map { pt ->
        when (metricIndex) {
            0 -> pt.gpa?.toFloat()
            1 -> pt.weightedAverageScore?.toFloat()
            else -> pt.earnedCredits.toFloat()
        }
    }
    val available = values.filterNotNull()
    val maxVal = (available.maxOrNull() ?: 4.0f).coerceAtLeast(1f)
    val minVal = (available.minOrNull() ?: 0f).coerceAtLeast(0f)
    val span = (maxVal - minVal).coerceAtLeast(0.5f)
    val metricLabel = when (metricIndex) {
        0 -> stringResource(R.string.cis_grades_metric_gpa)
        1 -> stringResource(R.string.cis_grades_metric_avg)
        else -> stringResource(R.string.cis_grades_metric_credits)
    }
    val chartA11y = stringResource(R.string.cis_grades_a11y_trend_chart, points.size, metricLabel)

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(SizeTokens.Size96)
                .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md)
                .semantics { contentDescription = chartA11y }
        ) {
            if (privacyMasked || available.isEmpty()) return@Canvas
            val stepX = if (values.size > 1) size.width / (values.size - 1) else size.width / 2f
            val path = Path()

            // 缺失学期保留空位，不能画成零分或连到上一个有数据的学期。
            values.forEachIndexed { idx, v ->
                if (v == null) return@forEachIndexed
                val x = if (values.size > 1) idx * stepX else size.width / 2f
                val normalized = ((v - minVal) / span).coerceIn(0f, 1f)
                val y = size.height * (1f - normalized)
                if (idx == 0 || values[idx - 1] == null) path.moveTo(x, y) else path.lineTo(x, y)
                drawCircle(
                    color = lineColor,
                    radius = TouchTargetTokens.MetricChartPointRadius.toPx(),
                    center = Offset(x, y)
                )
            }

            if (values.size > 1) {
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = BorderTokens.Medium.toPx())
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xl)
        ) {
            for (pt in points) {
                val valText = if (privacyMasked) {
                    "∗∗"
                } else {
                    when (metricIndex) {
                        0 -> pt.gpa?.toPlainString() ?: "—"
                        1 -> pt.weightedAverageScore?.toPlainString() ?: "—"
                        else -> "${pt.earnedCredits}学分"
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    Text(
                        text = valText,
                        style = MaterialTheme.typography.labelMedium,
                        color = XPeachTheme.readablePrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = pt.termLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
