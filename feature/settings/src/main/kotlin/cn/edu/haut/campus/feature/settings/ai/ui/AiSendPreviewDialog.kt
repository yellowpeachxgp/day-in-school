package cn.edu.haut.campus.feature.settings.ai.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.ai.AiMessage
import cn.edu.haut.campus.core.ai.AiMessageRole
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.RedactionKind
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider

/**
 * 发送前预览对话框（D3 强制）：展示脱敏后的完整出站消息、目标 host、模型、
 * 用量上限与脱敏类别计数；「确认发送」按钮触发单次 consent 的签发与原子消费。
 * 对话框从不展示 Key、Authorization 或被脱敏的原始 PII。
 *
 * 当前服务于连通性测试；后续领域功能（收件箱解析等）的发送预览复用同一
 * AiConsentCenter 机制，可在有第二个消费方时抽取到共享模块。
 */
@Composable
fun AiSendPreviewDialog(
    preview: AiSendPreview,
    sending: Boolean,
    onCancel: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = { if (!sending) onCancel() },
        modifier = modifier,
        title = { Text("发送前预览") },
        text = {
            Column(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "目标：" + preview.endpointHost + " · 模型：" + preview.model,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "文本 " + preview.textChars + " 字 · 附件 " + preview.attachmentCount +
                        " · maxTokens " + preview.maxTokens + " · 约 " + preview.estimatedRequestBytes + " 字节",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (preview.redactions.isEmpty()) {
                    Text("本地脱敏：未命中规则", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("本地脱敏命中（只显示类别和次数）：", style = MaterialTheme.typography.bodySmall)
                    preview.redactions.forEach { redaction ->
                        Text(
                            "· " + redactionLabel(redaction.kind) + " × " + redaction.count,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                XPeachInsetDivider(verticalPadding = 8.dp)
                Text("完整出站内容", style = MaterialTheme.typography.titleSmall)
                preview.outboundMessages.forEachIndexed { index, message ->
                    Spacer(modifier = Modifier.height(6.dp))
                    OutboundMessageCard(index = index, message = message)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "确认后只发送这一次；内容不会被云端代理或保存。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onSend, enabled = !sending, modifier = Modifier.testTag("ai-preview-send")) {
                Text(if (sending) "发送中…" else "确认发送")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !sending, modifier = Modifier.testTag("ai-preview-cancel")) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun OutboundMessageCard(index: Int, message: AiMessage) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().testTag("ai-preview-message-" + index)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                when (message.role) {
                    AiMessageRole.SYSTEM -> "system"
                    AiMessageRole.USER -> "user"
                    AiMessageRole.ASSISTANT -> "assistant"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(message.text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

internal fun redactionLabel(kind: RedactionKind): String = when (kind) {
    RedactionKind.STUDENT_ID -> "学号"
    RedactionKind.PHONE_NUMBER -> "手机号"
    RedactionKind.NATIONAL_ID -> "身份证号"
    RedactionKind.DORM_ROOM -> "宿舍号"
}
