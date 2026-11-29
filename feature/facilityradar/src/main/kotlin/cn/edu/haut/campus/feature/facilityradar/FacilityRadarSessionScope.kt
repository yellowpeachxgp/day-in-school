package cn.edu.haut.campus.feature.facilityradar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/** 设施雷达 ViewModel 会话标识：profileId + sessionGeneration。 */
internal fun facilityRadarSessionKey(profileId: String, sessionGeneration: Long?): String =
    profileId + ":" + (sessionGeneration ?: 0L)

/** 组合作用域 ViewModelStoreOwner：组合销毁立即清理 VM，取消在途云端/本地任务。 */
internal class FacilityRadarCompositionViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

@Composable
internal fun rememberFacilityRadarViewModelStoreOwner(sessionKey: String): FacilityRadarCompositionViewModelStoreOwner {
    val owner = remember(sessionKey) { FacilityRadarCompositionViewModelStoreOwner() }
    DisposableEffect(owner) {
        onDispose { owner.viewModelStore.clear() }
    }
    return owner
}
