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
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPreviewMessageUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPreviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaSegmentUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiEffect
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
    private val serviceLazy = lazy(LazyThreadSafetyMode.NONE, serviceFactory)
    private val service: KnowledgeQaService get() = serviceLazy.value
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val inputLock = Any()
    private var refreshJob: Job? = null
    private var prepareJob: Job? = null
    private var sendJob: Job? = null
    private var settingsJob: Job? = null
    private var currentPreparation: KnowledgeQaPreparation? = null
    private var currentPreview: AiSendPreview? = null
    private var currentInputGeneration: Long? = null

    @Volatile
    private var currentSettings = AiSettings()

    @Volatile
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
            KnowledgeQaUiAction.CancelPreviewClicked -> invalidatePendingInputs()
            KnowledgeQaUiAction.SendWithConsentClicked -> sendWithConsent()
            KnowledgeQaUiAction.RetryClicked -> refresh()
            KnowledgeQaUiAction.ImportClicked -> if (_uiState.value.canImport) emit(KnowledgeQaUiEffect.OpenImportDialog)
            KnowledgeQaUiAction.LoginRequested -> emit(KnowledgeQaUiEffect.NavigateToLogin)
        }
    }

    private fun observeAiSettings() {
        settingsJob?.cancel()
        settingsJob = coroutineScope.launch {
            aiSettings.collect { settings ->
                currentSettings = settings
                _uiState.update {
                    it.copy(
                        byokConfigured = settings.configured,
                        byokEnabled = settings.enabled,
                        endpointHost = settings.endpoint?.host
                    )
                }
            }
        }
    }

    private fun refresh(preferredCourseId: String? = null, successNotice: String? = null) {
        refreshJob?.cancel()
        refreshJob = coroutineScope.launch {
            _uiState.update { it.copy(status = KnowledgeQaStatus.LOADING, errorMessage = null, notice = null) }
            try {
                val courses = service.listCourses(scope).map { course ->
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
                    "资料已归档。抽取文本待确认，当前仅供参考。"
                } else {
                    "资料已归档到当前身份。"
                }
                refresh(preferredCourseId = material.course.courseId, successNotice = notice)
            } catch (error: CancellationException) {
                throw error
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

    private fun updateQuestion(value: String) {
        invalidatePendingInputs()
        _uiState.update { it.copy(question = value.take(2_000), answer = null, notice = null) }
    }

    private fun selectCourse(courseId: String?) {
        invalidatePendingInputs()
        _uiState.update { it.copy(selectedCourseId = courseId, answer = null, notice = null) }
    }

    private fun preparePreview() {
        val snapshot = _uiState.value
        if (snapshot.question.isBlank() || !snapshot.canImport) return
        if (!snapshot.byokEnabled || !snapshot.byokConfigured) {
            _uiState.update { it.copy(notice = "BYOK 未开启或尚未配置 endpoint/Key，课程问答不可用。") }
            return
        }
        val generation = inputGeneration
        prepareJob?.cancel()
        prepareJob = coroutineScope.launch {
            clearPendingRequest()
            _uiState.update { it.copy(preparing = true, preview = null, previewEvidence = emptyList(), answer = null, notice = null, errorMessage = null) }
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
                val committed = ifInputCurrent(generation) {
                    currentPreparation = preparation
                    currentPreview = preview
                    currentInputGeneration = generation
                    val evidenceUi = preparation.evidence.map(::toEvidenceUi)
                    _uiState.update {
                        it.copy(
                            preparing = false,
                            preview = toPreviewUi(preview),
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

    private fun sendWithConsent() {
        val preparation = currentPreparation ?: return
        val preview = currentPreview ?: return
        val generation = currentInputGeneration ?: return
        val endpoint = currentSettings.endpoint ?: run {
            _uiState.update { it.copy(notice = "AI endpoint 已失效，请重新配置后再次预览。") }
            clearPendingRequest()
            return
        }
        if (_uiState.value.sending || sendJob?.isActive == true) return
        sendJob = coroutineScope.launch {
            _uiState.update { it.copy(sending = true, notice = null, errorMessage = null) }
            try {
                val consent = issueConsent(endpoint, preview)
                val result = service.answer(preparation, consent)
                val committed = ifInputCurrent(generation) {
                    when (result) {
                        is KnowledgeQaResult.Success -> {
                            val answerUi = toAnswerUi(result.answer, configuredModel = endpoint.model)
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
                ifInputCurrent(generation) {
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
        synchronized(inputLock) {
            inputGeneration++
            prepareJob?.cancel()
            sendJob?.cancel()
            clearPendingRequest()
        }
    }

    private fun ifInputCurrent(generation: Long, block: () -> Unit): Boolean = synchronized(inputLock) {
        val fresh = generation == inputGeneration
        if (fresh) block()
        fresh
    }

    private fun clearPendingRequest() {
        currentPreparation = null
        currentPreview = null
        currentInputGeneration = null
        _uiState.update { it.copy(preparing = false, preview = null, previewEvidence = emptyList(), sending = false) }
    }

    private fun toPreviewUi(preview: AiSendPreview): KnowledgeQaPreviewUi = KnowledgeQaPreviewUi(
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
        refreshJob?.cancel()
        prepareJob?.cancel()
        sendJob?.cancel()
        settingsJob?.cancel()
        coroutineScope.cancel()
        if (serviceLazy.isInitialized()) service.close()
    }
}
