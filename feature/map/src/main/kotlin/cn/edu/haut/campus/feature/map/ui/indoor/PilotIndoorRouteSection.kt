package cn.edu.haut.campus.feature.map.ui.indoor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.campusgraph.IndoorGraphNode
import cn.edu.haut.campus.core.campusgraph.IndoorRouteStepKind
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.location.GisIndoorRoom

/** W6-03 骨架 UI：试点室内路网的数据可信度、手动/室外入口起点、跨楼层路线步骤。 */
@Composable
internal fun PilotIndoorRouteSection(
    load: PilotIndoorGraphLoad,
    selectedRoom: GisIndoorRoom?,
    targetNode: IndoorGraphNode?,
    manualStartNode: IndoorGraphNode?,
    route: PilotRoutePresentation?,
    onUseOutdoorStart: () -> Unit,
    onUseEntranceStart: (String) -> Unit,
    onSetSelectedRoomAsStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "室内路网试点",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            XPeachStatusDotText(
                text = "UNVERIFIED",
                dotColor = XPeachTheme.onWarnContainer
            )
        }

        when {
            load.loading -> {
                Text(
                    text = "正在校验并加载 5号楼室内路网数据包…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            load.error != null -> {
                Text(
                    text = load.error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            load.graph != null -> {
                val graph = requireNotNull(load.graph)
                Text(
                    text = "来源：河南工业大学官方 GIS 公开平面图；走廊连接与跨楼层成本为派生拓扑，未现场核验。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    XPeachFilterPill(
                        label = "室外定位",
                        selected = manualStartNode == null,
                        compact = true,
                        onClick = onUseOutdoorStart
                    )
                    graph.entrances().forEach { entrance ->
                        XPeachFilterPill(
                            label = entrance.title.substringBefore("（"),
                            selected = manualStartNode?.id == entrance.id,
                            compact = true,
                            onClick = { onUseEntranceStart(entrance.id) }
                        )
                    }
                    if (selectedRoom != null) {
                        OutlinedButton(
                            onClick = onSetSelectedRoomAsStart,
                            enabled = targetNode != null
                        ) {
                            Text("设为起点", maxLines = 1, softWrap = false)
                        }
                    }
                }

                if (selectedRoom != null && targetNode == null) {
                    Text(
                        text = "该房间暂无法可靠映射到 5号楼试点路网（不会跨楼或跨坐标猜测）。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (route != null) {
                    Text(
                        text = buildString {
                            append(route.startLabel)
                            append(" · 约 ")
                            append(route.totalDistanceMeters)
                            append("m / ")
                            append(route.estimatedWalkMinutes)
                            append("分钟")
                            if (route.floorSwitches > 0) append(" · 跨楼层 ").append(route.floorSwitches).append(" 次")
                            route.entranceTitle?.let { append(" · 入口：").append(it) }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    route.steps.take(4).forEach { step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = when (step.kind) {
                                    IndoorRouteStepKind.OUTDOOR_APPROACH -> "外"
                                    IndoorRouteStepKind.WALK -> "走"
                                    IndoorRouteStepKind.STAIRS -> "梯"
                                    IndoorRouteStepKind.ELEVATOR -> "电"
                                    IndoorRouteStepKind.ARRIVAL -> "到"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = XPeachTheme.readablePrimary,
                                modifier = Modifier.padding(top = 1.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = step.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (route.steps.size > 4) {
                        Text(
                            text = "另有 " + (route.steps.size - 4) + " 步；切换右侧楼层可对照当前平面图。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (targetNode != null) {
                    Text(
                        text = "当前起点与目标之间未找到连通路线；派生拓扑可能不完整，已按 fail-closed 停止。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
