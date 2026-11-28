package cn.edu.haut.campus.feature.selectionsandbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** 选课沙盘 ViewModel 会话标识：profileId + sessionGeneration。 */
internal fun courseSandboxSessionKey(profileId: String, sessionGeneration: Long?): String =
    profileId + ":" + (sessionGeneration ?: 0L)

/** 组合作用域 ViewModelStoreOwner：离开组合立即清理 VM，取消求解并关闭本会话独占存储。 */
internal class CourseSandboxCompositionViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

@Composable
internal fun rememberCourseSandboxViewModelStoreOwner(sessionKey: String): CourseSandboxCompositionViewModelStoreOwner {
    val owner = remember(sessionKey) { CourseSandboxCompositionViewModelStoreOwner() }
    DisposableEffect(owner) {
        onDispose { owner.viewModelStore.clear() }
    }
    return owner
}
