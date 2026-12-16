package cn.edu.haut.campus.feature.inbox.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.inbox.R
import cn.edu.haut.campus.feature.inbox.state.InboxAiProgress
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction

@Composable
internal fun InboxAiReview(detail: InboxDetailUiModel, onAction: (InboxUiAction) -> Unit) {
    CampusOutlinedButton(
        label = stringResource(
            when (detail.aiProgress) {
                InboxAiProgress.PREPARING -> R.string.cis_inbox_ai_preparing
                InboxAiProgress.SENDING -> R.string.cis_inbox_ai_sending
                null -> R.string.cis_inbox_ai_preview
            }
        ),
        enabled = detail.canPreviewAi,
        onClick = { onAction(InboxUiAction.PreviewAi) },
        modifier = Modifier.fillMaxWidth().testTag("inbox_ai_preview")
    )
    detail.aiFeedback?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
    val preview = detail.aiPreview ?: return
    val cancel = { onAction(InboxUiAction.CancelAi(preview)) }
    XPeachAlertDialog(
        onDismissRequest = cancel,
        title = { Text(stringResource(R.string.cis_inbox_ai_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(stringResource(R.string.cis_inbox_ai_destination, preview.host, preview.model))
                Text(stringResource(R.string.cis_inbox_ai_explanation))
                preview.messages.forEach { message ->
                    Text(text = message, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_inbox_ai_cancel),
                onClick = cancel,
                modifier = Modifier.testTag("inbox_ai_cancel")
            )
        },
        confirmButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_inbox_ai_confirm),
                onClick = { onAction(InboxUiAction.SendAi(preview)) },
                modifier = Modifier.testTag("inbox_ai_send")
            )
        }
    )
}
