package cn.edu.haut.campus.feature.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** 全局搜索 ViewModel 会话标识：profileId + sessionGeneration；切号/世代重建绝不复用旧 VM。 */
internal fun globalSearchSessionKey(profileId: String, sessionGeneration: Long): String =
    profileId + ":" + sessionGeneration

/** 组合作用域 ViewModelStoreOwner：离开全局搜索组合即清理 VM、搜索协程与 journal 订阅。 */
internal class GlobalSearchCompositionViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

@Composable
internal fun rememberGlobalSearchViewModelStoreOwner(sessionKey: String): GlobalSearchCompositionViewModelStoreOwner {
    val owner = remember(sessionKey) { GlobalSearchCompositionViewModelStoreOwner() }
    DisposableEffect(owner) {
        onDispose { owner.viewModelStore.clear() }
    }
    return owner
}
