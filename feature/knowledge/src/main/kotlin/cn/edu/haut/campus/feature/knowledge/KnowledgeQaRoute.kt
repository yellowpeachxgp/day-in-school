package cn.edu.haut.campus.feature.knowledge

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import cn.edu.haut.campus.feature.knowledge.ui.CourseMaterialImportDialog
import cn.edu.haut.campus.feature.knowledge.ui.ExtractionReviewDialog
import cn.edu.haut.campus.feature.knowledge.ui.KnowledgeQaScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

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
    profileLabel: String,
    maxPhotoPixels: Long,
    onNavigateToLogin: () -> Unit,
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
    var showImport by remember(viewModel) { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                KnowledgeQaUiEffect.NavigateToLogin -> onNavigateToLogin()
                KnowledgeQaUiEffect.OpenImportDialog -> showImport = true
            }
        }
    }

    KnowledgeQaScreen(state = state, onAction = viewModel::onAction, onBack = onBack, profileLabel = profileLabel)

    state.extractionReview?.let { review ->
        val context = LocalContext.current
        val pageIndex = review.page.index
        var original by remember(review.id, pageIndex) { mutableStateOf<ImageBitmap?>(null) }
        var loadingOriginal by remember(review.id, pageIndex) { mutableStateOf(true) }
        LaunchedEffect(viewModel, review.id, pageIndex) {
            try {
                original = withContext(Dispatchers.IO) {
                    val bytes = viewModel.readReviewOriginal(review.id) ?: return@withContext null
                    try {
                        renderCourseMaterialOriginalPage(context, bytes, review.pdf, pageIndex).asImageBitmap()
                    } finally {
                        bytes.fill(0)
                    }
                }
                if (original != null) viewModel.originalPageDisplayed(review.id, pageIndex)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                original = null
            } finally {
                loadingOriginal = false
            }
        }
        ExtractionReviewDialog(review, original, loadingOriginal, viewModel::onAction)
    }

    // 挑选结果和课程输入随会话 owner 一起销毁，旧身份的返回结果不能落进新身份。
    key(viewModel) {
        val resolver = LocalContext.current.contentResolver
        var pendingCourse by remember { mutableStateOf<Pair<String, Int>?>(null) }
        val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val selection = pendingCourse
            pendingCourse = null
            if (uri != null && selection != null) {
                viewModel.importMaterial(selection.first, selection.second) { course ->
                    readCourseMaterialDocument(resolver, uri, scope, course, maxPhotoPixels)
                }
            }
        }
        if (showImport) {
            CourseMaterialImportDialog(
                initialCourseName = state.courses.find { it.id == state.selectedCourseId }?.name.orEmpty(),
                maxPhotoPixels = maxPhotoPixels,
                onDismiss = { showImport = false },
                onChooseFile = { courseName, teachingWeek ->
                    pendingCourse = courseName to teachingWeek
                    showImport = false
                    try {
                        openDocument.launch(courseMaterialMimeTypes.toTypedArray())
                    } catch (_: ActivityNotFoundException) {
                        pendingCourse = null
                        viewModel.documentPickerUnavailable()
                    }
                }
            )
        }
    }
}
