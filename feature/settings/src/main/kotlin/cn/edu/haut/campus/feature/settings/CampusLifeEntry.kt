package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.canOpenCampusLife
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.HomeCardModule

/** 包在工作台外，避免旧快捷方式或组件在服务关闭后仍先创建网络请求。 */
@Composable
internal fun CampusLifeEntry(
    module: HomeCardModule,
    repository: CampusRepository?,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val sessions = remember(context) { AccountSessionCoordinator.getInstance(context) }
    val state by sessions.states.collectAsStateWithLifecycle()
    val active = (state as? AccountSessionState.Ready)?.active
    if (active == null || sessions.currentSnapshot() !== active ||
        (repository != null && repository !== active.repository)
    ) {
        UnavailableLifeService("档案正在切换，请返回后重新进入。", onBack)
        return
    }
    key(state) {
        val owner = active.repository
        val prefs by owner.campusServicesRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
        val settings = prefs
        when {
            settings == null -> Text("正在核对服务开关…")
            settings.canOpenCampusLife(module, owner.supportsHautServices) -> content()
            module == HomeCardModule.DORM_ELECTRICITY && !owner.supportsHautServices -> content()
            else -> {
                val hint = if (owner.supportsHautServices || module == HomeCardModule.STUDY_FOCUS) {
                    "服务已关闭，可在我的数据设置中重新开启。已有计划请先在原服务核对。"
                } else {
                    "本校尚未接入该服务，请通过本校公布的渠道查询。"
                }
                UnavailableLifeService(module.title + " · " + hint, onBack)
            }
        }
    }
}

@Composable
private fun UnavailableLifeService(message: String, back: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(SpacingTokens.PageHorizontal),
        verticalArrangement = Arrangement.Center
    ) {
        Text(message)
        CampusTextButton(label = "返回", onClick = back)
    }
}
