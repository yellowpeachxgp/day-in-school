package cn.edu.haut.campus.feature.procedures

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.guide.android.GuideAndroidRuntimeRegistry
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiEffect
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import cn.edu.haut.campus.feature.procedures.ui.ProceduresScreen

/** 办事导航装配边界：学校作用域、同一账号 guide runtime、组合 owner、ViewModel 与一次性平台效果。 */
@Composable
fun ProceduresRoute(
    activeSession: ActiveSession,
    onBack: () -> Unit,
    onNavigateToMap: (String?) -> Unit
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
    val runtimeResult = remember(context, activeSession.profileId, activeSession.generation) {
        runCatching {
            GuideAndroidRuntimeRegistry.hautGuide(
                context = context,
                database = repository.currentAccountDatabase,
                zone = repository.timeZone
            )
        }
    }
    val guideRuntime = runtimeResult.getOrNull()
    if (guideRuntime == null) {
        ProceduresScreen(
            state = ProceduresUiState(
                status = ProceduresStatus.ERROR,
                errorMessage = "内置办事流程包验签或加载失败；已按 fail-closed 停用：" +
                    (runtimeResult.exceptionOrNull()?.message ?: "未知错误")
            ),
            onAction = {},
            onBack = onBack
        )
        return
    }

    val factory = remember(context, activeSession.profileId, activeSession.generation) {
        ProceduresViewModel.factory(
            accountScope = repository.currentAccountScope,
            guidePackage = guideRuntime.procedurePackage,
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

    LaunchedEffect(viewModel, context, onNavigateToMap) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ProceduresUiEffect.OpenMap -> onNavigateToMap(effect.query)
                is ProceduresUiEffect.OpenUrl -> runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(effect.url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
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
