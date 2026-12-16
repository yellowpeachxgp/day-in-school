package cn.edu.haut.campus.feature.dorm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.dorm.DormCollaborationRuntime
import cn.edu.haut.campus.feature.dorm.DormDutyRota
import cn.edu.haut.campus.feature.dorm.DormRotationSchedule
import cn.edu.haut.campus.feature.dorm.DormSnapshot
import cn.edu.haut.campus.feature.dorm.RotaChange
import cn.edu.haut.campus.feature.dorm.dormGroupDigest
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DormRotationControls(
    snapshot: DormSnapshot,
    runtime: DormCollaborationRuntime,
    enabled: Boolean,
    onRefresh: (String) -> Unit,
) {
    val group = snapshot.groups.singleOrNull { it.groupId == snapshot.selectedGroupId } ?: return
    val identity = runtime.rotationScope ?: return
    val port = runtime.rotations ?: return
    val admin = group.myRole == "OWNER" || group.myRole == "ADMIN"
    val context = LocalContext.current
    val target = remember(group.groupId) { dormGroupDigest(group.groupId) }
    val schedule = remember(identity, target) { DormRotationSchedule(context, identity, target) }
    val scope = rememberCoroutineScope()
    var scheduled by remember(schedule) { mutableStateOf<Boolean?>(null) }
    var message by remember(schedule) { mutableStateOf<String?>(null) }
    var busy by remember(schedule) { mutableStateOf(false) }
    var removing by remember(snapshot) { mutableStateOf<DormDutyRota?>(null) }
    val active = snapshot.members.filter { it.isActive }.map { it.memberId }.toSet()

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                block()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message = "未能核实操作结果，请刷新轮班和调度状态。"
            } finally {
                busy = false
            }
        }
    }

    fun apply(rota: DormDutyRota?, change: RotaChange) = run {
        val report = port.renew(group.schoolId, target, Instant.now(), rota, change)
        onRefresh(when {
            report.failed > 0 -> "部分轮班未能确认，请核对任务后重试。"
            report.blocked > 0 -> "有室友已离群，请核对轮班名单。"
            report.updated == 0 -> "没有可更新的轮班，已重新读取。"
            else -> "已更新 ${report.updated} 个轮班，原有任务保留。"
        })
    }

    LaunchedEffect(schedule) {
        run { scheduled = schedule.enabled() }
    }
    val available = enabled && !busy
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            SectionTitle("轮班安排", "暂停期间不排新任务，恢复后从当天续排。已生成的任务保留原负责人和处理记录。")
            message?.let { Text(it) }
            if (admin || scheduled == true) {
                Text("开启后，本机联网时约每 12 小时核对本群轮班。换账号或重新登录后需重新开启。")
                val current = scheduled
                if (current != null) {
                    CampusOutlinedButton(
                        if (current) "关闭本机自动续排" else "开启本机自动续排",
                        {
                            run {
                                schedule.setEnabled(!current)
                                scheduled = schedule.enabled()
                            }
                        }, enabled = !busy && (current || enabled),
                    )
                } else if (!busy) {
                    CampusTextButton("重新检查调度", { run { scheduled = schedule.enabled() } })
                }
                if (admin) CampusOutlinedButton("立即核对续排", { apply(null, RotaChange.EXTEND) }, enabled = available)
            }
            for (rota in snapshot.rotas) {
                val status = when (rota.status) {
                    "ACTIVE" -> "进行中"
                    "PAUSED" -> "已暂停"
                    else -> "已归档"
                }
                Text("${rota.title} · $status · ${rota.timeZone}")
                Text("已排至 " + (rota.generatedThroughDate ?: "尚无记录"))
                if (!admin || rota.status == "ARCHIVED") continue
                val remaining = rota.rotationMemberIds.filter { it in active }
                val changed = remaining != rota.rotationMemberIds
                if (changed) {
                    Text("轮班中有人已离群，请先核对后续人员。已排任务如需改派，请另外处理。")
                    if (remaining.size >= 2) {
                        CampusOutlinedButton("核对在群名单", { removing = rota }, enabled = available)
                    } else Text("在群人员不足两人，请暂停原轮班，人员确定后再创建新轮班。")
                }
                if (rota.status == "ACTIVE") {
                    CampusTextButton("暂停后续排班", { apply(rota, RotaChange.PAUSE) }, enabled = available)
                } else if (!changed) {
                    CampusTextButton("恢复排班", { apply(rota, RotaChange.RESUME) }, enabled = available)
                }
            }
        }
    }

    removing?.let { rota ->
        val names = rota.rotationMemberIds.filter { it in active }.joinToString("、") { memberLabel(snapshot.members, it) }
        XPeachAlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("更新「${rota.title}」后续名单") },
            text = { Text("仅保留 $names。不会改派已经生成的任务。") },
            dismissButton = { CampusTextButton("取消", { removing = null }) },
            confirmButton = {
                CampusPrimaryButton("确认名单", {
                    removing = null
                    apply(rota, RotaChange.REMOVE_DEPARTED)
                }, enabled = available)
            },
        )
    }
}
