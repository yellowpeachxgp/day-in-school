package cn.edu.haut.campus.feature.settings.library.seat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.ComputedTripleSchedule
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.R

/**
 * 纯本地模拟抢座演练区块（`SIMULATED`）：
 *
 * 允许用户针对任意自定义目标时刻 T，在本机演练 `T−30 初检 → T−5 复检 → T 到达` 三阶段流程，
 * 明确标注 [ProvenanceBadgeKind.SIMULATED]，零网络写操作，绝不冒充校方真实预约结果。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatMockDrillSection(
    targetTimeText: String,
    computedSchedule: ComputedTripleSchedule?,
    initialDrillStep: Int = 0,
    modifier: Modifier = Modifier
) {
    var drillStep by rememberSaveable(targetTimeText, initialDrillStep) {
        mutableIntStateOf(initialDrillStep.coerceIn(0, 3))
    }

    val precheckHms = computedSchedule?.let {
        DualEngineReservationPlanner.formatEpochToShanghaiHms(it.precheckAtEpochMillis)
    } ?: "T−30"
    val finalCheckHms = computedSchedule?.let {
        DualEngineReservationPlanner.formatEpochToShanghaiHms(it.finalCheckAtEpochMillis)
    } ?: "T−5"
    val fireHms = computedSchedule?.let {
        DualEngineReservationPlanner.formatLocalTimeHms(it.targetLocalTime)
    } ?: targetTimeText

    val stageMessage = when (drillStep) {
        0 -> stringResource(R.string.settings_libtools_seat_drill_stage_idle, targetTimeText)
        1 -> stringResource(R.string.settings_libtools_seat_drill_stage_precheck, precheckHms)
        2 -> stringResource(R.string.settings_libtools_seat_drill_stage_final, finalCheckHms)
        else -> stringResource(R.string.settings_libtools_seat_drill_stage_fire, fireHms)
    }

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("library_seat_mock_drill_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_libtools_seat_drill_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.SIMULATED,
                    compact = true,
                    detailHint = "纯本机三阶段模拟演练，不写入学校系统"
                )
            }

            Text(
                text = stringResource(R.string.settings_libtools_seat_drill_desc, targetTimeText),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        DrillStageLabel(
                            title = stringResource(R.string.settings_libtools_seat_stage_precheck),
                            timeText = precheckHms,
                            completed = drillStep >= 1
                        )
                        DrillStageLabel(
                            title = stringResource(R.string.settings_libtools_seat_stage_final_check),
                            timeText = finalCheckHms,
                            completed = drillStep >= 2
                        )
                        DrillStageLabel(
                            title = stringResource(R.string.settings_libtools_seat_stage_fire),
                            timeText = fireHms,
                            completed = drillStep >= 3
                        )
                    }
                    Text(
                        text = stageMessage,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (drillStep > 0) {
                            XPeachTheme.readablePrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            CampusServicesAdaptiveActionPair(
                primary = { btnMod ->
                    CampusTonalButton(
                        label = when (drillStep) {
                            0 -> stringResource(R.string.settings_libtools_seat_drill_start)
                            3 -> stringResource(R.string.settings_libtools_seat_drill_reset)
                            else -> stringResource(R.string.settings_libtools_seat_drill_next)
                        },
                        onClick = {
                            drillStep = if (drillStep >= 3) 0 else drillStep + 1
                        },
                        modifier = btnMod.testTag("library_seat_mock_drill_action")
                    )
                },
                secondary = if (drillStep in 1..2) {
                    { btnMod ->
                        CampusOutlinedButton(
                            label = stringResource(R.string.settings_libtools_seat_drill_reset),
                            onClick = { drillStep = 0 },
                            modifier = btnMod
                        )
                    }
                } else {
                    null
                }
            )
        }
    }
}

@Composable
private fun DrillStageLabel(
    title: String,
    timeText: String,
    completed: Boolean
) {
    Text(
        text = if (completed) "✓ $title ($timeText)" else "○ $title ($timeText)",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (completed) FontWeight.SemiBold else FontWeight.Normal,
        color = if (completed) {
            XPeachTheme.onSuccessContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    )
}
