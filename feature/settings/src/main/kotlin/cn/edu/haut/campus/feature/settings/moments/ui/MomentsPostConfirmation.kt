package cn.edu.haut.campus.feature.settings.moments.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton

internal enum class MomentsDecision(val label: String, val explanation: String) {
    FINISH("确认完结", "交接完成后，本帖将停止接收认领申请和回复。历史线索和已授权联系方式仍保留。需要撤销授权时请先屏蔽相应申请人。"),
    REOPEN("确认重开", "重新开启后，本帖会再次接受认领申请和线索。"),
    DELETE("确认删除", "帖子和关联线索将从云端移除，删除后无法在应用内恢复。对方已保存的内容无法收回。"),
    SHARE("确认共享", "该申请人将看到你在本帖留下的联系方式。共享不会转让帖子，也不代表已完成交接。"),
    BLOCK("确认屏蔽", "将撤销此人在本帖的联系授权，隐藏其留言，停止接收其申请和回复。已复制的内容无法收回。"),
    REPORT("提交举报", "请说明认领争议、旧帖归属或不实信息。说明随举报提交给平台，不会公开。请勿填写认领码或联系方式。")
}

internal data class MomentsConfirmation(val decision: MomentsDecision, val requestId: String? = null)

@Composable
internal fun MomentsPostConfirmation(
    confirmation: MomentsConfirmation,
    postTitle: String,
    applicant: String?,
    onCancel: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember(confirmation) { mutableStateOf("") }
    val decision = confirmation.decision
    val report = decision == MomentsDecision.REPORT
    XPeachAlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (report) "举报说明" else "请核对本次操作") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("《$postTitle》")
                if (applicant != null) Text("关联申请人 · $applicant")
                Text(decision.explanation)
                if (report) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(160) },
                        label = { Text("举报说明（最多 160 字）") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = decision.label,
                enabled = !report || reason.isNotBlank(),
                onClick = { onConfirm(reason.trim()) }
            )
        },
        dismissButton = { CampusTextButton(label = "取消", onClick = onCancel) }
    )
}
