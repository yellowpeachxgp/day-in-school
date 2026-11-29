package cn.edu.haut.campus.feature.procedures

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.guide.android.GuideAndroidRuntimeRegistry
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiEffect
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import cn.edu.haut.campus.feature.procedures.ui.ProceduresScreen

/** 办事导航装配边界：学校作用域、同一账号 guide runtime、组合 owner、ViewModel 与一次性平台效果。 */
@Composable
fun ProceduresRoute(
    activeSession: ActiveSession,
    onBack: () -> Unit,
    onNavigateToMap: (String) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val repository = activeSession.repository
    if (activeSession.school.id != SchoolDirectory.HAUT_SCHOOL_ID) {
        ProceduresScreen(
            state = ProceduresUiState(
                status = ProceduresStatus.UNSUPPORTED,
                errorMessage = "当前身份不是河南工业大学；内置 HAUT 办事目录已按学校作用域停用"
            ),
            onAction = {},
            onBack = onBack
        )
        return
    }

    val sessionKey = proceduresSessionKey(activeSession.profileId, activeSession.generation)
    val viewModelStoreOwner = rememberProceduresViewModelStoreOwner(sessionKey)
    val guideRuntime = remember(context, sessionKey) {
        GuideAndroidRuntimeRegistry.hautGuide(
            context = context,
            database = repository.currentAccountDatabase,
            zone = repository.timeZone
        )
    }
    val guidePackage = guideRuntime.procedurePackage.getOrNull()
    if (guidePackage == null) {
        ProceduresScreen(
            state = ProceduresUiState(
                status = ProceduresStatus.ERROR,
                errorMessage = "内置办事流程包无法读取或验签，办事目录已停用。"
            ),
            onAction = {},
            onBack = onBack
        )
        return
    }

    val factory = remember(context, activeSession.profileId, activeSession.generation) {
        ProceduresViewModel.factory(
            accountScope = repository.currentAccountScope,
            guidePackage = guidePackage,
            flowRunner = guideRuntime.flowRunner,
            progressStore = guideRuntime.progressStore,
            zone = repository.timeZone
        )
    }
    val viewModel: ProceduresViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigateToMap by rememberUpdatedState(onNavigateToMap)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAction(ProceduresUiAction.RefreshFreshness)
    }
    LaunchedEffect(viewModel, context) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ProceduresUiEffect.OpenMap -> navigateToMap(effect.placeRef)
                is ProceduresUiEffect.OpenUrl -> {
                    if (!openProcedureUrl(context, effect.url)) {
                        viewModel.onAction(ProceduresUiAction.LinkOpenFailed(effect.url, effect.sourceItemId))
                    }
                }
                is ProceduresUiEffect.CopyText -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText(effect.label, effect.text))
                }
            }
        }
    }

    ProceduresScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack
    )
}

/** 只响应用户点击，交给系统处理网页地址。 */
internal fun openProcedureUrl(context: Context, url: String): Boolean {
    val uri = Uri.parse(url)
    if (uri.scheme !in setOf("https", "http") || uri.host.isNullOrBlank()) return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (error: ActivityNotFoundException) {
        false
    } catch (error: SecurityException) {
        false
    }
}
