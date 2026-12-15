package cn.edu.haut.campus.feature.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.feature.inbox.state.InboxUiEffect
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen

/** 收件箱骨架 Route：只负责组合作用域 owner、当前账号 runtime、ViewModel 与一次性 Effect。 */
@Composable
fun InboxRoute(activeSession: ActiveSession, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val runtime = InboxRuntime.current(activeSession) ?: InboxRuntime.bind(context, activeSession)
    val wipe by runtime.wipeState.collectAsState()
    val sessionKey = inboxSessionKey(activeSession.profileId, activeSession.generation)
    val viewModelStoreOwner = rememberInboxViewModelStoreOwner(sessionKey)
    val viewModel: InboxViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = InboxViewModel.factory(runtime)
    )
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                InboxUiEffect.NavigateBack -> onBack()
                is InboxUiEffect.ShowMessage -> Unit // 消息由 UiState 横幅承载；不引入第二通道。
            }
        }
    }

    val presented = viewModel.stateForDisplay(state, wipe.generation)
    val original = presented.detail?.openOriginal
    val permitted = viewModel.canUseStudySource(wipe.generation)
    var studyText by remember(runtime, wipe.generation, permitted) { mutableStateOf<String?>(null) }
    val text = studyText
    if (permitted && text != null) {
        key(runtime, wipe.generation) {
            StudyRoute(runtime, wipe.generation, text, onBack = { studyText = null })
        }
        return
    }
    InboxScreen(
        onOpenStudy = if (permitted) ({ source: String -> studyText = source }) else null,
        state = presented,
        onAction = viewModel::dispatch,
        canReadOriginal = { it == original?.ref && viewModel.canReadOriginal(original) }
    )
}
