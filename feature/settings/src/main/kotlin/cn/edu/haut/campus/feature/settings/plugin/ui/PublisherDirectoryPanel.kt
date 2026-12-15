package cn.edu.haut.campus.feature.settings.plugin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.plugin.description
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiAction
import cn.edu.haut.campus.feature.settings.plugin.state.PluginReviewUi
import cn.edu.haut.campus.feature.settings.plugin.state.PublisherDirectoryUi

@Composable
internal fun PublisherDirectoryPanel(
    directory: PublisherDirectoryUi,
    enabled: Boolean,
    select: () -> Unit,
    onAction: (PluginManagementUiAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current.applicationContext
    CampusOutlinedButton(
        label = if (expanded) "收起可信发布者" else "可信发布者",
        onClick = { expanded = !expanded },
        enabled = enabled,
        modifier = Modifier.testTag("publisher-directory")
    )
    if (!expanded) return
    Text("宿主内置　" + directory.builtIn.joinToString("、"), style = MaterialTheme.typography.titleSmall)
    Text("内置公钥随宿主更新。独立发布者需先导入本校签名目录，核对公钥指纹和插件范围，再导入签名插件包。")
    if (directory.configured) {
        CampusOutlinedButton(
            label = "导入或更新签名目录",
            onClick = select,
            enabled = enabled,
            modifier = Modifier.testTag("publisher-import")
        )
    } else {
        Text("当前宿主未配置有效的目录签发公钥。请使用已配置的宿主版本，仍可导入内置发布者的签名包。")
    }
    when {
        directory.unreadable -> Text("部分目录记录无法验证，相关授权已停用。请核对宿主版本和签发来源。", color = MaterialTheme.colorScheme.error)
        directory.publishers.isEmpty() -> Text("本校尚未接入独立发布者")
    }
    directory.publishers.forEach { publisher ->
        Text(
            if (publisher.revoked) "已撤销" else "已审核",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall
        )
        publisher.description().forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (!publisher.revoked) {
            CampusTextButton(
                label = "撤销对 ${publisher.publisherId} 的信任",
                onClick = { onAction(PluginManagementUiAction.RequestRevokePublisher(context, publisher)) },
                enabled = enabled,
                modifier = Modifier.testTag("publisher-revoke-${publisher.publisherId}")
            )
        }
    }
}

@Composable
internal fun PluginReviewDialog(
    review: PluginReviewUi,
    enabled: Boolean,
    onAction: (PluginManagementUiAction) -> Unit
) {
    val cancel = { onAction(PluginManagementUiAction.CancelReview(review)) }
    XPeachAlertDialog(
        onDismissRequest = cancel,
        title = { Text(review.title, modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                review.lines.forEach { Text(it) }
            }
        },
        dismissButton = {
            CampusTextButton("取消", cancel, modifier = Modifier.testTag("cancel-publisher-review"))
        },
        confirmButton = {
            CampusPrimaryButton(
                label = review.confirmLabel,
                enabled = enabled,
                onClick = { onAction(PluginManagementUiAction.ConfirmReview(review)) },
                modifier = Modifier.testTag("confirm-publisher-review")
            )
        }
    )
}
