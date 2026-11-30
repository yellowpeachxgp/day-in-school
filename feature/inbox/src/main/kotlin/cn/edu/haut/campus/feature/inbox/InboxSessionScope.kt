package cn.edu.haut.campus.feature.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** 收件箱页 ViewModel 会话标识：profileId + generation；账号重建/世代切换后绝不复用旧 VM。 */
internal fun inboxSessionKey(profileId: String, generation: Long): String =
    profileId + ":" + generation

/** 组合作用域 ViewModelStoreOwner：overlay/账号切换离开组合时立即清理 VM。 */
internal class InboxCompositionViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

@Composable
internal fun rememberInboxViewModelStoreOwner(sessionKey: String): InboxCompositionViewModelStoreOwner {
    val owner = remember(sessionKey) { InboxCompositionViewModelStoreOwner() }
    DisposableEffect(owner) {
        onDispose { owner.viewModelStore.clear() }
    }
    return owner
}
