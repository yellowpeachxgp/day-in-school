package cn.edu.haut.campus.feature.settings.library.seat.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog

internal class LibrarySeatDialogContent(
    val onDismissRequest: () -> Unit,
    val title: @Composable () -> Unit,
    val text: @Composable () -> Unit,
    val confirmButton: @Composable () -> Unit,
    val dismissButton: @Composable () -> Unit
)

/** 预约页对话框的窗口宿主。页面保有所有字段、动作和生命周期。 */
internal val LocalLibrarySeatDialogHost = staticCompositionLocalOf<@Composable (LibrarySeatDialogContent) -> Unit> {
    { content ->
        XPeachAlertDialog(
            onDismissRequest = content.onDismissRequest,
            title = content.title,
            text = content.text,
            confirmButton = content.confirmButton,
            dismissButton = content.dismissButton
        )
    }
}

@Composable
internal fun LibrarySeatDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    LocalLibrarySeatDialogHost.current(LibrarySeatDialogContent(onDismissRequest, title, text, confirmButton, dismissButton))
}
