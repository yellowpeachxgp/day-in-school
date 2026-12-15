package cn.edu.haut.campus.feature.knowledge

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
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
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaEvidenceUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiEffect
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState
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
    private val issueConsent: (endpoint: AiEndpoint, preview: AiSendPreview) -> AiConsentToken,
    private val inspectPdfPageCount: (ByteArray) -> Int,
    private val session: KnowledgeQaSession
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(KnowledgeQaViewModel::class.java))
        return KnowledgeQaViewModel(
            serviceFactory = serviceFactory,
            scope = scope,
            aiSettings = aiSettings,
            issueConsent = issueConsent,
            inspectPdfPageCount = inspectPdfPageCount,
            session = session
        ) as T
    }
}

/** 课程问答装配边界：会话 ViewModel、一次性导航 Effect 与 service/repository 生命周期都在这里承接。 */
@Composable
fun KnowledgeQaRoute(
    serviceFactory: () -> KnowledgeQaService,
    scope: SchoolAccountScope,
    aiSettings: Flow<AiSettings>,
    issueConsent: (endpoint: AiEndpoint, preview: AiSendPreview) -> AiConsentToken,
    coordinator: AccountSessionCoordinator,
    readySession: AccountSessionState.Ready,
    maxPhotoPixels: Long,
    onNavigateToLogin: () -> Unit,
    onBack: () -> Unit
) {
    key(readySession) {
        val activeSession = readySession.active
        val context = LocalContext.current.applicationContext
        val viewModelStoreOwner = rememberCourseSpaceViewModelStoreOwner("knowledge-qa")
        val session = remember(coordinator, scope) {
            AccountKnowledgeQaSession(coordinator, scope, activeSession)
        }
        val factory = remember(serviceFactory, scope, aiSettings, issueConsent, context, session) {
            KnowledgeQaViewModelFactory(
                serviceFactory = serviceFactory,
                scope = scope,
                aiSettings = aiSettings,
                issueConsent = issueConsent,
                inspectPdfPageCount = { bytes -> inspectLocalCoursePdfPageCount(context, bytes) },
                session = session
            )
        }
        val viewModel: KnowledgeQaViewModel = viewModel(
            viewModelStoreOwner = viewModelStoreOwner,
            factory = factory
        )
        KnowledgeQaSessionContent(viewModel, activeSession, scope, maxPhotoPixels, onNavigateToLogin, onBack)
    }
}

/** 会话键只负责隔离和释放。把页面分支留在具名函数内，避免从内联组合块提前返回。 */
@Composable
private fun KnowledgeQaSessionContent(
    viewModel: KnowledgeQaViewModel,
    activeSession: ActiveSession,
    scope: SchoolAccountScope,
    maxPhotoPixels: Long,
    onNavigateToLogin: () -> Unit,
    onBack: () -> Unit
) {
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

    var studying by remember(viewModel) { mutableStateOf(false) }
    val questionScroll = rememberScrollState()
    if (studying) {
        CourseSpaceRoute(activeSession, state.selectedCourseId, state.selectedTermId) {
            studying = false
            viewModel.onAction(KnowledgeQaUiAction.RetryClicked)
        }
    } else {
        KnowledgeQaPanel(viewModel, activeSession, state, questionScroll, onBack, onStudy = { studying = true })
        key(viewModel) {
            KnowledgeQaDocumentPicker(viewModel, state, scope, maxPhotoPixels, showImport, onDismiss = { showImport = false })
        }
    }
}

@Composable
private fun KnowledgeQaPanel(
    viewModel: KnowledgeQaViewModel,
    activeSession: ActiveSession,
    state: KnowledgeQaUiState,
    questionScroll: ScrollState,
    onBack: () -> Unit,
    onStudy: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    var source by remember(viewModel, state.answer, state.preview?.id) { mutableStateOf<KnowledgeQaEvidenceUi?>(null) }
    KnowledgeQaScreen(
        state = state, onAction = viewModel::onAction, onBack = onBack,
        profileLabel = activeSession.label, onOpenSource = { source = it }, onStudy = onStudy,
        questionScroll = questionScroll
    )
    source?.let { hit ->
        CourseOriginalRoute(
            activeSession, hit.materialId, hit.pageIndex, hit.lineIndex,
            hit.courseId, hit.termId, hit.revision, hit.excerpt, allowCourseLink = true, onBack = { source = null }
        )
    }

    val review = state.extractionReview
    if (review != null) {
        val pageIndex = review.position
        var original by remember(review.id, pageIndex) { mutableStateOf<ImageBitmap?>(null) }
        var loadingOriginal by remember(review.id, pageIndex) { mutableStateOf(true) }
        LaunchedEffect(viewModel, review.id, pageIndex) {
            try {
                val rendered = withContext(Dispatchers.IO) {
                    val bytes = viewModel.readReviewOriginal(review.id, pageIndex) ?: return@withContext null
                    try {
                        renderCourseMaterialOriginalPage(context, bytes, review.material.pdf, pageIndex).asImageBitmap()
                    } finally {
                        bytes.fill(0)
                    }
                }
                if (rendered != null && viewModel.originalPageDisplayed(review.id, pageIndex)) original = rendered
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
}

/** 选择器在等待系统结果时仍留在当前问答会话，切换身份时由外层会话键一起释放。 */
@Composable
private fun KnowledgeQaDocumentPicker(
    viewModel: KnowledgeQaViewModel,
    state: KnowledgeQaUiState,
    scope: SchoolAccountScope,
    maxPhotoPixels: Long,
    showImport: Boolean,
    onDismiss: () -> Unit
) {
    val resolver = LocalContext.current.contentResolver
    var pendingCourse by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val selection = pendingCourse
        pendingCourse = null
        if (uri != null && selection != null) {
            viewModel.importMaterial(selection.first, selection.second) { course, permit ->
                readCourseMaterialDocument(resolver, uri, scope, course, maxPhotoPixels, permit)
            }
        }
    }
    if (showImport) {
        CourseMaterialImportDialog(
            initialCourseName = state.courses.find { it.id == state.selectedCourseId }?.name.orEmpty(),
            maxPhotoPixels = maxPhotoPixels,
            onDismiss = onDismiss,
            onChooseFile = { courseName, teachingWeek ->
                pendingCourse = courseName to teachingWeek
                onDismiss()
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
