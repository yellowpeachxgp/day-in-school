package cn.edu.haut.campus.feature.knowledge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiEffect
import cn.edu.haut.campus.feature.knowledge.ui.KnowledgeQaScreen
import kotlinx.coroutines.flow.Flow

internal class KnowledgeQaViewModelFactory(
    private val serviceFactory: () -> KnowledgeQaService,
    private val scope: SchoolAccountScope,
    private val aiSettings: Flow<AiSettings>,
    private val issueConsent: (endpoint: AiEndpoint, preview: AiSendPreview) -> AiConsentToken
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KnowledgeQaViewModel::class.java))
        return KnowledgeQaViewModel(
            serviceFactory = serviceFactory,
            scope = scope,
            aiSettings = aiSettings,
            issueConsent = issueConsent
        ) as T
    }
}

internal fun knowledgeQaSessionKey(profileId: String, sessionGeneration: Long?): String =
    profileId + ":" + (sessionGeneration ?: 0L) + ":knowledge-qa"

/** 课程问答装配边界：会话 ViewModel、一次性导航 Effect 与 service/repository 生命周期都在这里承接。 */
@Composable
fun KnowledgeQaRoute(
    serviceFactory: () -> KnowledgeQaService,
    scope: SchoolAccountScope,
    aiSettings: Flow<AiSettings>,
    issueConsent: (endpoint: AiEndpoint, preview: AiSendPreview) -> AiConsentToken,
    sessionGeneration: Long?,
    onOpenMaterial: (String) -> Unit,
    onNavigateToLogin: () -> Unit,
    onRequestFilePermission: () -> Unit,
    onBack: () -> Unit
) {
    val sessionKey = knowledgeQaSessionKey(scope.profileId.value, sessionGeneration)
    val viewModelStoreOwner = rememberCourseSpaceViewModelStoreOwner(sessionKey)
    val factory = remember(serviceFactory, scope, aiSettings, issueConsent) {
        KnowledgeQaViewModelFactory(
            serviceFactory = serviceFactory,
            scope = scope,
            aiSettings = aiSettings,
            issueConsent = issueConsent
        )
    }
    val viewModel: KnowledgeQaViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is KnowledgeQaUiEffect.OpenMaterial -> onOpenMaterial(effect.materialId)
                KnowledgeQaUiEffect.NavigateToLogin -> onNavigateToLogin()
                KnowledgeQaUiEffect.RequestFilePermission -> onRequestFilePermission()
            }
        }
    }

    KnowledgeQaScreen(state = state, onAction = viewModel::onAction, onBack = onBack)
}
