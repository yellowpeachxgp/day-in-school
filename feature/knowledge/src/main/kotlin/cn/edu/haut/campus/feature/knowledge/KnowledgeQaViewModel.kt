package cn.edu.haut.campus.feature.knowledge

import androidx.lifecycle.ViewModel
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiProviderException
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.AiMessageRole
import cn.edu.haut.campus.core.ai.RedactionKind
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterial
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeExtractionReview
import cn.edu.haut.campus.core.knowledge.KnowledgeQaAnswer
import cn.edu.haut.campus.core.knowledge.KnowledgeQaEvidence
import cn.edu.haut.campus.core.knowledge.KnowledgeQaPreparation
import cn.edu.haut.campus.core.knowledge.KnowledgeQaRequest
import cn.edu.haut.campus.core.knowledge.KnowledgeQaResult
import cn.edu.haut.campus.core.knowledge.KnowledgeQaSegmentKind
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaAnswerUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaCourseUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaEvidenceUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPendingMaterialUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPreviewMessageUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPreviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaReviewLineUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaReviewPageUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaReviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaSegmentUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiEffect
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 课程问答状态边界。Key 永远不进入本类；issueConsent 只是回调，token 是局部变量且立即消费。
 * preparation/preview 只作为进程内存态保存，用于保证用户看到的出站文本与实际发送完全一致。
 */
class KnowledgeQaViewModel(
    serviceFactory: () -> KnowledgeQaService,
    private val scope: SchoolAccountScope,
    private val aiSettings: Flow<AiSettings>,
    private val issueConsent: (endpoint: AiEndpoint, preview: AiSendPreview) -> cn.edu.haut.campus.core.ai.AiConsentToken
) : ViewModel() {
    private val serviceLazy = lazy(serviceFactory)
    private val service: KnowledgeQaService get() = serviceLazy.value
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inputLock = Any()
    private var refreshJob: Job? = null
    private var prepareJob: Job? = null
    private var sendJob: Job? = null
    private var settingsJob: Job? = null
    private var reviewJob: Job? = null
    private var reviewGeneration = 0L
    private var activeReview: KnowledgeExtractionReview? = null
    private data class PendingPreview(
        val id: Long,
        val preparation: KnowledgeQaPreparation,
        val payload: AiSendPreview,
        val endpoint: AiEndpoint
    )

    // 待发预览、输入代际和配置都在 inputLock 内读取及更新。
    private var pendingPreview: PendingPreview? = null
    private var currentSettings = AiSettings()
    private var inputGeneration = 0L

    private val _uiState = MutableStateFlow(
        KnowledgeQaUiState(status = KnowledgeQaStatus.LOADING, question = "")
    )
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<KnowledgeQaUiEffect>(extraBufferCapacity = 8)
    val effects = _effects.asSharedFlow()

    init {
        observeAiSettings()
        refresh()
    }

    fun onAction(action: KnowledgeQaUiAction) {
        when (action) {
            is KnowledgeQaUiAction.QuestionChanged -> updateQuestion(action.value)
            is KnowledgeQaUiAction.CourseSelected -> selectCourse(action.courseId)
            KnowledgeQaUiAction.PreparePreviewClicked -> preparePreview()
            is KnowledgeQaUiAction.CancelPreviewClicked -> cancelPreview(action.previewId)
            is KnowledgeQaUiAction.SendWithConsentClicked -> sendWithConsent(action.previewId)
            KnowledgeQaUiAction.RetryClicked -> refresh()
            KnowledgeQaUiAction.ImportClicked -> if (_uiState.value.canImport) emit(KnowledgeQaUiEffect.OpenImportDialog)
            is KnowledgeQaUiAction.OpenExtractionReview -> openReview(action.materialId)
            is KnowledgeQaUiAction.ShowReviewPage -> showReviewPage(action.reviewId, action.position)
            is KnowledgeQaUiAction.CloseExtractionReview -> closeReview(action.reviewId)
            is KnowledgeQaUiAction.ConfirmExtraction -> confirmExtraction(action.reviewId)
            KnowledgeQaUiAction.LoginRequested -> emit(KnowledgeQaUiEffect.NavigateToLogin)
        }
    }

    private fun observeAiSettings() {
        settingsJob?.cancel()
        settingsJob = coroutineScope.launch {
            aiSettings.collect { settings ->
                synchronized(inputLock) {
                    val state = _uiState.value
                    val invalidate = settings != currentSettings && (state.preparing || state.preview != null || state.sending)
                    currentSettings = settings
                    if (invalidate) invalidatePendingInputs()
                    _uiState.update {
                        it.copy(
                            byokConfigured = settings.configured,
                            byokEnabled = settings.enabled,
                            endpointHost = settings.endpoint?.host,
                            notice = if (invalidate) "AI 配置已变更，请重新生成发送预览。" else it.notice
                        )
                    }
                }
            }
        }
    }

    private fun refresh(preferredCourseId: String? = null, successNotice: String? = null) {
        refreshJob?.cancel()
        refreshJob = coroutineScope.launch {
            _uiState.update { it.copy(status = KnowledgeQaStatus.LOADING, errorMessage = null, notice = null) }
            try {
                val catalog = service.catalog(scope)
                val courses = catalog.courses.map { course ->
                    KnowledgeQaCourseUi(
                        id = course.courseId,
                        name = course.courseName,
                        teachingWeekLabel = "第 " + course.teachingWeek + " 周"
                    )
                }
                _uiState.update {
                    val selected = (preferredCourseId ?: it.selectedCourseId)
                        ?.takeIf { selectedId -> courses.any { course -> course.id == selectedId } }
                    it.copy(
                        status = if (courses.isEmpty()) KnowledgeQaStatus.EMPTY else KnowledgeQaStatus.CONTENT,
                        courses = courses,
                        pendingExtractions = catalog.pendingExtractions.map(::toPendingMaterialUi),
                        selectedCourseId = selected,
                        errorMessage = null,
                        notice = successNotice
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        status = KnowledgeQaStatus.ERROR_RETRYABLE,
                        errorMessage = error.message?.takeIf(String::isNotBlank) ?: "课程资料索引加载失败"
                    )
                }
            }
        }
    }

    internal fun importMaterial(
        courseName: String,
        teachingWeek: Int,
        readDocument: suspend (CourseAssociation) -> ArchiveMaterialRequest
    ) {
        synchronized(inputLock) {
            if (!_uiState.value.canImport) return
            _uiState.update { it.copy(importing = true, notice = null) }
        }
        coroutineScope.launch {
            try {
                val name = courseName.trim()
                val course = service.listCourses(scope).singleOrNull { it.courseName == name }
                    ?.copy(teachingWeek = teachingWeek)
                    ?: CourseAssociation(
                        courseId = "local-course-" + Digests.sha256Hex("local-knowledge-course-v1", name),
                        courseName = name,
                        teachingWeek = teachingWeek
                    )
                val request = readDocument(course)
                val material = try {
                    require(request.scope == scope && request.course == course) { "导入资料的身份或课程已失效" }
                    service.archiveMaterial(request)
                } finally {
                    request.contentBytes.fill(0)
                }
                val notice = if (material.extraction?.confirmationState == ExtractionConfirmationState.UNCONFIRMED) {
                    "资料已归档。请在待确认列表中核对原件，确认后即可检索。"
                } else {
                    "资料已归档到当前身份。"
                }
                refresh(preferredCourseId = material.course.courseId, successNotice = notice)
            } catch (error: CancellationException) {
                throw error
            } catch (error: CoursePhotoTooLarge) {
                val limit = NumberFormat.getIntegerInstance().format(error.maxPixels)
                _uiState.update { it.copy(notice = "照片超过端侧 OCR 的 $limit 像素上限。请缩小照片后重试。") }
            } catch (_: Exception) {
                _uiState.update { it.copy(notice = "导入失败，请检查文件格式与大小后重试。") }
            } finally {
                _uiState.update { it.copy(importing = false) }
            }
        }
    }

    internal fun documentPickerUnavailable() {
        _uiState.update { it.copy(notice = "此设备无法打开文件选择器。") }
    }

    private fun updateQuestion(value: String) = synchronized(inputLock) {
        invalidatePendingInputs()
        _uiState.update { it.copy(question = value.take(2_000), answer = null, notice = null) }
    }

    private fun selectCourse(courseId: String?) = synchronized(inputLock) {
        invalidatePendingInputs()
        discardReview()
        _uiState.update { it.copy(selectedCourseId = courseId, answer = null, notice = null) }
    }

    private fun openReview(materialId: String) = synchronized(inputLock) {
        val state = _uiState.value
        if (!state.canImport) return
        val entry = state.visiblePendingExtractions.find { it.id == materialId && it.hasText } ?: return
        val generation = ++reviewGeneration
        _uiState.update { it.copy(reviewLoading = true, notice = null) }
        reviewJob = coroutineScope.launch {
            try {
                val review = service.loadExtractionReview(scope, entry.id, entry.courseId)
                synchronized(inputLock) {
                    if (generation != reviewGeneration) return@launch
                    activeReview = review
                    _uiState.update {
                        it.copy(
                            reviewLoading = false,
                            extractionReview = review?.let { snapshot -> toReviewUi(generation, snapshot) },
                            notice = if (review == null) "资料已变更或没有可核对的抽取行，请重新加载。" else null
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                finishReview(generation, "读取抽取文本失败，请重新打开资料。")
            }
        }
    }

    internal suspend fun readReviewOriginal(reviewId: Long): ByteArray? {
        val review = synchronized(inputLock) {
            activeReview.takeIf { _uiState.value.extractionReview?.id == reviewId }
        } ?: return null
        return service.readReviewOriginal(review)
    }

    internal fun originalPageDisplayed(reviewId: Long, pageIndex: Int) {
        synchronized(inputLock) {
            val review = _uiState.value.extractionReview ?: return
            if (review.id != reviewId || review.page.index != pageIndex) return
            _uiState.update { it.copy(extractionReview = review.copy(originalsOpened = review.originalsOpened + pageIndex)) }
        }
    }

    private fun showReviewPage(reviewId: Long, position: Int) {
        synchronized(inputLock) {
            val review = _uiState.value.extractionReview ?: return
            if (review.id != reviewId || review.confirming || position !in review.pages.indices) return
            _uiState.update { it.copy(extractionReview = review.copy(position = position)) }
        }
    }

    private fun closeReview(reviewId: Long) {
        synchronized(inputLock) {
            val review = _uiState.value.extractionReview ?: return
            if (review.id == reviewId && !review.confirming) discardReview()
        }
    }

    private fun confirmExtraction(reviewId: Long) = synchronized(inputLock) {
        val review = _uiState.value.extractionReview ?: return
        val snapshot = activeReview ?: return
        if (review.id != reviewId || !review.canConfirm) return
        _uiState.update { it.copy(extractionReview = review.copy(confirming = true)) }
        reviewJob = coroutineScope.launch {
            try {
                service.confirmExtraction(snapshot)
                finishReview(reviewId, "已确认原文，资料正文可用于检索和问答。")
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                finishReview(reviewId, "确认失败，请刷新并重新核对原件。")
            }
        }
    }

    private fun finishReview(generation: Long, notice: String) {
        synchronized(inputLock) {
            if (generation != reviewGeneration) return
            activeReview = null
            _uiState.update { it.copy(extractionReview = null, reviewLoading = false) }
            refresh(successNotice = notice)
        }
    }

    private fun discardReview() {
        reviewGeneration++
        activeReview = null
        reviewJob?.cancel()
        _uiState.update { it.copy(extractionReview = null, reviewLoading = false) }
    }

    private fun toPendingMaterialUi(material: CourseMaterial): KnowledgeQaPendingMaterialUi =
        KnowledgeQaPendingMaterialUi(
            id = material.id,
            title = material.title,
            courseId = material.course.courseId,
            courseName = material.course.courseName,
            teachingWeek = material.course.teachingWeek,
            hasText = (material.extraction?.lineCount ?: 0) > 0
        )

    private fun toReviewUi(id: Long, review: KnowledgeExtractionReview): KnowledgeQaReviewUi {
        val material = review.material
        return KnowledgeQaReviewUi(
            id = id,
            material = toPendingMaterialUi(material),
            pdf = material.kind == CourseMaterialKind.PDF || material.mimeType.equals("application/pdf", ignoreCase = true) ||
                material.fileName.endsWith(".pdf", ignoreCase = true),
            pages = review.lines.groupBy { it.pageIndex }.toSortedMap().map { (index, lines) ->
                KnowledgeQaReviewPageUi(index, lines.map { KnowledgeQaReviewLineUi(it.lineIndex, it.text) })
            }
        )
    }

    private fun preparePreview() = synchronized(inputLock) {
        val snapshot = _uiState.value
        if (snapshot.question.isBlank() || !snapshot.canImport) return
        val settings = currentSettings
        val endpoint = settings.endpoint
        if (endpoint == null || !settings.enabled || !settings.configured) {
            _uiState.update { it.copy(notice = "BYOK 未开启或尚未配置 endpoint/Key，课程问答不可用。") }
            return
        }
        val generation = ++inputGeneration
        _uiState.update { it.copy(preparing = true, answer = null, notice = null, errorMessage = null) }
        prepareJob = coroutineScope.launch {
            try {
                val preparation = service.prepare(
                    KnowledgeQaRequest(
                        scope = scope,
                        question = snapshot.question,
                        courseId = snapshot.selectedCourseId,
                        teachingWeek = null,
                        maxEvidence = 6
                    )
                )
                val preview = service.preview(preparation)
                if (preview.configurationGeneration != settings.configurationGeneration ||
                    preview.endpointHost != endpoint.host || preview.model != endpoint.model
                ) {
                    throw AiProviderException(AiError.CONSENT_MISMATCH, "AI 配置已变更，请重新生成发送预览。")
                }
                val committed = ifInputCurrent(generation) {
                    pendingPreview = PendingPreview(generation, preparation, preview, endpoint)
                    val evidenceUi = preparation.evidence.map(::toEvidenceUi)
                    _uiState.update {
                        it.copy(
                            preparing = false,
                            preview = toPreviewUi(generation, preview),
                            previewEvidence = evidenceUi,
                            status = when {
                                preparation.evidence.any(KnowledgeQaEvidence::extractionNeedsConfirmation) -> KnowledgeQaStatus.PARTIAL
                                it.status == KnowledgeQaStatus.EMPTY || it.status == KnowledgeQaStatus.LOADING -> it.status
                                else -> KnowledgeQaStatus.CONTENT
                            },
                            notice = if (preparation.evidence.isEmpty()) {
                                "没有检索到可定位资料。发送后，回答将显示为模型补充。"
                            } else {
                                null
                            }
                        )
                    }
                }
                if (!committed) return@launch
            } catch (error: CancellationException) {
                throw error
            } catch (error: AiProviderException) {
                ifInputCurrent(generation) {
                    clearPendingRequest()
                    _uiState.update {
                        it.copy(
                            preparing = false,
                            notice = error.message ?: when (error.error) {
                                AiError.FEATURE_DISABLED -> "BYOK 默认关闭，请先在 AI 服务中开启。"
                                AiError.NOT_CONFIGURED -> "尚未配置 AI endpoint 或 Key。"
                                else -> "AI 服务不可用。"
                            }
                        )
                    }
                }
            } catch (error: Throwable) {
                ifInputCurrent(generation) {
                    clearPendingRequest()
                    _uiState.update {
                        it.copy(
                            preparing = false,
                            status = KnowledgeQaStatus.ERROR_RETRYABLE,
                            errorMessage = error.message?.takeIf(String::isNotBlank) ?: "问答预览准备失败"
                        )
                    }
                }
            }
        }
    }

    private fun cancelPreview(previewId: Long) {
        synchronized(inputLock) {
            if (pendingPreview?.id == previewId) invalidatePendingInputs()
        }
    }

    private fun sendWithConsent(previewId: Long) = synchronized(inputLock) {
        val pending = pendingPreview ?: return
        val state = _uiState.value
        if (pending.id != previewId || state.preview?.id != previewId || state.preparing || state.sending) return
        // 校验界面所见的标识、领取出站快照和进入发送态在同一临界区内完成。
        pendingPreview = null
        _uiState.update { it.copy(sending = true, notice = null, errorMessage = null) }
        sendJob = coroutineScope.launch {
            try {
                val consent = synchronized(inputLock) {
                    if (pending.id != inputGeneration) return@launch
                    ensureActive()
                    issueConsent(pending.endpoint, pending.payload)
                }
                val result = service.answer(pending.preparation, consent)
                val committed = ifInputCurrent(pending.id) {
                    when (result) {
                        is KnowledgeQaResult.Success -> {
                            val answerUi = toAnswerUi(result.answer, configuredModel = pending.endpoint.model)
                            clearPendingRequest()
                            _uiState.update {
                                it.copy(
                                    sending = false,
                                    preview = null,
                                    previewEvidence = emptyList(),
                                    answer = answerUi,
                                    status = if (result.answer.parseDegraded || result.answer.evidence.any(KnowledgeQaEvidence::extractionNeedsConfirmation)) {
                                        KnowledgeQaStatus.PARTIAL
                                    } else {
                                        KnowledgeQaStatus.CONTENT
                                    }
                                )
                            }
                        }
                        is KnowledgeQaResult.Failure -> {
                            clearPendingRequest()
                            _uiState.update {
                                it.copy(
                                    sending = false,
                                    preview = null,
                                    previewEvidence = emptyList(),
                                    status = when (result.error) {
                                        AiError.NETWORK_OFFLINE, AiError.TIMEOUT -> KnowledgeQaStatus.OFFLINE
                                        else -> if (result.retryable) KnowledgeQaStatus.ERROR_RETRYABLE else KnowledgeQaStatus.ERROR_TERMINAL
                                    },
                                    errorMessage = result.detail ?: "AI 请求失败：" + result.error.name
                                )
                            }
                        }
                    }
                }
                if (!committed) return@launch
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                ifInputCurrent(pending.id) {
                    clearPendingRequest()
                    _uiState.update {
                        it.copy(
                            sending = false,
                            status = KnowledgeQaStatus.ERROR_RETRYABLE,
                            errorMessage = error.message?.takeIf(String::isNotBlank) ?: "发送失败，未得到答案"
                        )
                    }
                }
            }
        }
    }

    private fun invalidatePendingInputs() {
        inputGeneration++
        prepareJob?.cancel()
        sendJob?.cancel()
        clearPendingRequest()
    }

    private fun ifInputCurrent(generation: Long, block: () -> Unit): Boolean = synchronized(inputLock) {
        val fresh = generation == inputGeneration
        if (fresh) block()
        fresh
    }

    private fun clearPendingRequest() {
        pendingPreview = null
        _uiState.update { it.copy(preparing = false, preview = null, previewEvidence = emptyList(), sending = false) }
    }

    private fun toPreviewUi(id: Long, preview: AiSendPreview): KnowledgeQaPreviewUi = KnowledgeQaPreviewUi(
        id = id,
        endpointHost = preview.endpointHost,
        model = preview.model,
        textChars = preview.textChars,
        redactionSummary = preview.redactions.takeIf { it.isNotEmpty() }?.joinToString("、") { redaction ->
            redactionKindLabel(redaction.kind) + "×" + redaction.count
        },
        messages = preview.outboundMessages.map { message ->
            KnowledgeQaPreviewMessageUi(
                roleLabel = when (message.role) {
                    AiMessageRole.SYSTEM -> "系统约束"
                    AiMessageRole.USER -> "用户与资料"
                    AiMessageRole.ASSISTANT -> "助手上下文"
                },
                text = message.text
            )
        }
    )

    private fun redactionKindLabel(kind: RedactionKind): String = when (kind) {
        RedactionKind.STUDENT_ID -> "学号"
        RedactionKind.PHONE_NUMBER -> "手机号"
        RedactionKind.NATIONAL_ID -> "证件号"
        RedactionKind.DORM_ROOM -> "宿舍房间"
    }

    private fun toAnswerUi(answer: KnowledgeQaAnswer, configuredModel: String): KnowledgeQaAnswerUi = KnowledgeQaAnswerUi(
        segments = answer.segments.map { segment ->
            KnowledgeQaSegmentUi(
                text = segment.text,
                kindLabel = if (segment.kind == KnowledgeQaSegmentKind.MATERIAL_BACKED) "资料原文" else "模型补充",
                isModelSupplement = segment.kind == KnowledgeQaSegmentKind.MODEL_SUPPLEMENT,
                citationIds = segment.citationIds
            )
        },
        evidence = answer.segments.flatMap { it.citationIds }.toSet().let { usedIds ->
            answer.evidence.filter { it.id in usedIds }.map(::toEvidenceUi)
        },
        insufficientEvidence = answer.insufficientEvidence,
        parseDegraded = answer.parseDegraded,
        modelLabel = configuredModel
    )

    private fun toEvidenceUi(evidence: KnowledgeQaEvidence): KnowledgeQaEvidenceUi {
        val location = buildString {
            append("第 ").append(evidence.pageIndex + 1).append(" 页")
            evidence.lineIndex?.let { append(" 第 ").append(it + 1).append(" 行") }
        }
        return KnowledgeQaEvidenceUi(
            id = evidence.id,
            materialId = evidence.materialId,
            title = evidence.materialTitle,
            courseName = evidence.course.courseName,
            locationLabel = location,
            excerpt = evidence.excerpt,
            needsConfirmation = evidence.confirmationState == ExtractionConfirmationState.UNCONFIRMED
        )
    }

    private fun emit(effect: KnowledgeQaUiEffect) {
        check(_effects.tryEmit(effect)) { "课程问答事件缓冲已满" }
    }

    override fun onCleared() {
        synchronized(inputLock) {
            coroutineScope.cancel()
            invalidatePendingInputs()
            discardReview()
        }
        if (serviceLazy.isInitialized()) service.close()
    }
}
