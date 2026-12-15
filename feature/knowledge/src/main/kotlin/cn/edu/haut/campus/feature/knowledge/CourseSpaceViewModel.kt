package cn.edu.haut.campus.feature.knowledge

import androidx.lifecycle.ViewModel
import cn.edu.haut.campus.core.knowledge.ReviewBlockState
import cn.edu.haut.campus.feature.knowledge.state.CourseBlockUi
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import cn.edu.haut.campus.core.knowledge.CourseMaterial
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeRepository
import cn.edu.haut.campus.core.knowledge.KnowledgeSearchHit
import cn.edu.haut.campus.core.knowledge.KnowledgeCoordinateSpace
import cn.edu.haut.campus.core.knowledge.ReviewTask
import cn.edu.haut.campus.core.knowledge.ReviewTaskState
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import cn.edu.haut.campus.feature.knowledge.state.CourseDeadlineUi
import cn.edu.haut.campus.feature.knowledge.state.CourseMaterialCardUi
import cn.edu.haut.campus.feature.knowledge.state.CourseReviewTaskUi
import cn.edu.haut.campus.feature.knowledge.state.CourseSearchHitUi
import cn.edu.haut.campus.feature.knowledge.state.searchTarget
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceStatus
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceUiAction
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceUiEffect
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 课程空间状态边界。ui/ 只渲染 UiState/发送 UiAction；KnowledgeRepository 由本 VM 独占，
 * 组合作用域 Owner 清理 VM 时同步 close，防止旧 Profile 的 outbox/索引进程越过会话。
 */
class CourseSpaceViewModel(
    repositoryFactory: () -> KnowledgeRepository,
    private val scope: SchoolAccountScope,
    private val courseId: String,
    courseName: String,
    termLabel: String,
    private val termId: String? = null,
    private val zone: ZoneId = java.time.ZoneOffset.UTC
) : ViewModel() {
    internal val repository = repositoryFactory()
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var refreshJob: Job? = null
    private var searchJob: Job? = null
    private var loadedMaterials: List<CourseMaterial> = emptyList()
    private var loadedReviewTasks: List<ReviewTask> = emptyList()

    private val _uiState = MutableStateFlow(
        CourseSpaceUiState(
            status = CourseSpaceStatus.LOADING,
            courseName = courseName,
            termLabel = termLabel,
            selectedWeek = null,
            availableWeeks = emptyList(),
            query = ""
        )
    )
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<CourseSpaceUiEffect>(extraBufferCapacity = 8)
    val effects = _effects.asSharedFlow()

    init {
        refresh()
    }

    fun onAction(action: CourseSpaceUiAction) {
        when (action) {
            is CourseSpaceUiAction.QueryChanged -> updateQuery(action.value)
            is CourseSpaceUiAction.WeekSelected -> selectWeek(action.week)
            is CourseSpaceUiAction.MaterialOpened -> {
                val target = if (action.searchHitId != null) {
                    _uiState.value.searchTarget(action.searchHitId)
                } else {
                    loadedMaterials.singleOrNull { it.id == action.materialId }?.let {
                        CourseSpaceUiEffect.OpenMaterial(it.id, action.pageIndex, action.lineIndex, it.revision)
                    }
                }
                if (target != null) emit(target)
                else _uiState.update { it.copy(notice = "资料或筛选已变化，请重新检索。") }
            }
            is CourseSpaceUiAction.Complete -> emit(CourseSpaceUiEffect.Complete(action.taskId, action.blockId))
            is CourseSpaceUiAction.Reschedule -> emit(CourseSpaceUiEffect.Reschedule(action.taskId))
            CourseSpaceUiAction.ExportClicked -> emit(CourseSpaceUiEffect.ExportCoursePackage(courseId))
            CourseSpaceUiAction.RetryClicked -> refresh()
            CourseSpaceUiAction.PermissionRequested -> emit(CourseSpaceUiEffect.RequestFilePermission)
            CourseSpaceUiAction.LoginRequested -> emit(CourseSpaceUiEffect.NavigateToLogin)
        }
    }

    internal fun refresh() {
        searchJob?.cancel()
        refreshJob?.cancel()
        refreshJob = coroutineScope.launch {
            _uiState.update { it.copy(status = CourseSpaceStatus.LOADING, errorMessage = null, notice = null) }
            try {
                val materials = repository.listMaterials(scope, courseId).filter { it.course.termId == termId }
                val tasks = repository.listReviewTasks(scope, courseId).filter { it.course.termId == termId }
                currentCoroutineContext().ensureActive()
                loadedMaterials = materials
                loadedReviewTasks = tasks
                applyLoadedState()
                _uiState.value.query.takeIf { it.isNotBlank() }?.let(::updateQuery)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        status = CourseSpaceStatus.ERROR_RETRYABLE,
                        errorMessage = "课程资料加载失败，请重试。"
                    )
                }
            }
        }
    }

    private fun selectWeek(week: Int?) {
        _uiState.update { it.copy(selectedWeek = week) }
        applyLoadedState()
        val query = _uiState.value.query
        if (query.isNotBlank()) updateQuery(query)
    }

    private fun applyLoadedState() {
        val selectedWeek = _uiState.value.selectedWeek
        val visibleMaterials = loadedMaterials.filter { selectedWeek == null || it.course.teachingWeek == selectedWeek }
        val status = if (loadedMaterials.isEmpty() && loadedReviewTasks.isEmpty()) CourseSpaceStatus.EMPTY else CourseSpaceStatus.CONTENT
        _uiState.update {
            it.copy(
                status = status,
                availableWeeks = (loadedMaterials.map { row -> row.course.teachingWeek } +
                    loadedReviewTasks.map { row -> row.course.teachingWeek }).distinct().sorted(),
                exportEnabled = loadedMaterials.isNotEmpty(),
                materials = visibleMaterials.map(::toMaterialCard),
                deadlines = visibleMaterials.mapNotNull(::toDeadlineCard),
                reviewTasks = loadedReviewTasks.filter { row ->
                    selectedWeek == null || row.course.teachingWeek == selectedWeek
                }.map(::toReviewTaskCard),
                errorMessage = null
            )
        }
    }

    private fun updateQuery(value: String) {
        _uiState.update { it.copy(query = value, searchHits = emptyList()) }
        searchJob?.cancel()
        if (value.isBlank()) {
            _uiState.update { it.copy(searchHits = emptyList()) }
            return
        }
        val week = _uiState.value.selectedWeek
        searchJob = coroutineScope.launch {
            try {
                val hits = repository.searchWithinCourse(
                    termId = termId,
                    scope = scope,
                    text = value,
                    courseId = courseId,
                    teachingWeek = week,
                    limit = 20
                )
                _uiState.update {
                    if (it.query == value && it.selectedWeek == week) it.copy(
                        searchHits = hits.filter { hit -> hit.course.courseId == courseId && hit.course.termId == termId }.map(::toSearchHitCard), notice = null
                    ) else it
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _uiState.update {
                    if (it.query == value && it.selectedWeek == week) {
                        it.copy(notice = "搜索暂时不可用")
                    } else {
                        it
                    }
                }
            }
        }
    }

    private fun toMaterialCard(material: CourseMaterial): CourseMaterialCardUi {
        val extraction = material.extraction
        return CourseMaterialCardUi(
            id = material.id,
            title = material.title,
            kindLabel = when (material.kind) {
                CourseMaterialKind.SLIDES -> "课件"
                CourseMaterialKind.PDF -> "PDF"
                CourseMaterialKind.PHOTO -> "照片"
                CourseMaterialKind.NOTE -> "笔记"
                CourseMaterialKind.ASSIGNMENT -> "作业"
            },
            teachingWeek = material.course.teachingWeek,
            fileLabel = material.fileName,
            extractionLabel = when {
                extraction == null -> "未抽取正文"
                extraction.confirmationState == ExtractionConfirmationState.USER_CONFIRMED -> "文本已确认"
                else -> "抽取待确认"
            },
            extractionNeedsConfirmation = extraction?.confirmationState == ExtractionConfirmationState.UNCONFIRMED,
            updatedLabel = material.updatedAt.atZone(zone).toLocalDateTime().toString().replace('T', ' ').take(16)
        )
    }

    private fun toDeadlineCard(material: CourseMaterial): CourseDeadlineUi? {
        val assignment = material.assignment ?: return null
        return CourseDeadlineUi(
            id = material.id,
            title = material.title,
            dueLabel = assignment.dueAt.atZone(assignment.zone).toLocalDateTime().toString().replace('T', ' ') + " 截止",
            inTimeline = assignment.timelineEventId != null
        )
    }

    private fun toReviewTaskCard(task: ReviewTask): CourseReviewTaskUi = CourseReviewTaskUi(
        id = task.id,
        title = task.title,
        stateLabel = when (task.state) {
            ReviewTaskState.TODO -> "待做"
            ReviewTaskState.DONE -> "已完成"
            ReviewTaskState.ARCHIVED -> "已归档"
        },
        dueLabel = task.dueAt?.atZone(zone)?.toLocalDateTime()?.toString()?.replace('T', ' ')?.take(16) ?: "未设截止",
        estimatedLabel = task.estimatedMinutes?.let { "约 " + it + " 分钟" } ?: "未估时",
        pending = task.state == ReviewTaskState.TODO,
        mastery = task.masteryPercent,
        materialId = task.materialId,
        detail = task.quiz?.let {
            "自测 ${it.attempts} 次 · 答错 ${it.mistakes} 次 · " + if (it.lastCorrect) "上次答对" else "待巩固"
        } ?: task.note,
        pageIndex = task.quiz?.pageIndex,
        lineIndex = task.quiz?.lineIndex,
        blocks = task.schedule?.blocks.orEmpty().map { block ->
            val state = when (block.state) {
                ReviewBlockState.DONE -> "已完成"
                ReviewBlockState.MISSED -> "漏做"
                ReviewBlockState.PLANNED -> if (block.end <= Instant.now()) "已过时，可重排" else "待复习"
            }
            val start = block.start.atZone(zone).toLocalDateTime().toString().replace('T', ' ').take(16)
            val end = block.end.atZone(zone).toLocalTime().toString().take(5)
            CourseBlockUi(block.id, "$start 至 $end · $state", block.state != ReviewBlockState.DONE)
        }
    )

    private fun toSearchHitCard(hit: KnowledgeSearchHit): CourseSearchHitUi {
        val pageIndex = hit.pageIndex
        return CourseSearchHitUi(
            id = listOf(hit.materialId, hit.materialRevision, hit.pageIndex, hit.partIndex, hit.lineIndex).joinToString(":"),
            materialId = hit.materialId,
            title = hit.title,
            snippet = hit.snippet,
            locationLabel = when {
                hit.coordinateSpace == KnowledgeCoordinateSpace.IMAGE_PIXEL_TOP_LEFT && hit.bounds != null -> "图片区域"
                pageIndex != null -> "第 " + (pageIndex + 1) + " 页"
                else -> "资料信息"
            },
            needsConfirmation = hit.confirmationState == ExtractionConfirmationState.UNCONFIRMED,
            pageIndex = pageIndex, lineIndex = hit.lineIndex,
            revision = hit.materialRevision, partIndex = hit.partIndex
        )
    }

    private fun emit(effect: CourseSpaceUiEffect) {
        check(_effects.tryEmit(effect)) { "课程空间事件缓冲已满" }
    }

    override fun onCleared() {
        refreshJob?.cancel()
        searchJob?.cancel()
        coroutineScope.cancel()
        repository.close()
    }
}
