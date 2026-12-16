package cn.edu.haut.campus.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.events.CanonicalJson
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.ChangeKind
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.CampusSearch
import cn.edu.haut.campus.core.vault.ChangeJournal
import cn.edu.haut.campus.core.vault.EntityChange
import cn.edu.haut.campus.core.vault.RevertStatus
import cn.edu.haut.campus.core.vault.SearchHit
import cn.edu.haut.campus.core.vault.SearchHitChannel
import cn.edu.haut.campus.core.vault.SearchCursor
import cn.edu.haut.campus.core.vault.SearchQuery
import cn.edu.haut.campus.feature.search.state.DeletedSearchHistoryUi
import cn.edu.haut.campus.feature.search.state.EntityHistoryDrawerUi
import cn.edu.haut.campus.feature.search.state.EntityHistoryEntryUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchHitUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchInputs
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiEffect
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiState
import cn.edu.haut.campus.feature.search.state.RevertConfirmation
import cn.edu.haut.campus.feature.search.state.SearchHitDestination
import cn.edu.haut.campus.feature.search.state.SearchTimeFilter
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 全局搜索状态边界。只通过 CampusSearch/ChangeJournal 读取 Vault；撤销必须先经用户显式确认，
 * 且成功/失败都留在 journal 时间线中可审计。UiState 不包含快照之外的秘密或凭据。
 */
class GlobalSearchViewModel(
    private val campusSearch: CampusSearch,
    private val changeJournal: ChangeJournal?,
    private val scope: SchoolAccountScope,
    private val zone: ZoneId,
    private val knowledgeNavigationAvailable: Boolean,
    private val clock: Clock = Clock.systemUTC(),
    private val backfillIndex: suspend () -> Unit = {},
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    initialInputs: GlobalSearchInputs = GlobalSearchInputs(),
    hideGradeScores: Boolean = false,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        GlobalSearchUiState(
            status = GlobalSearchStatus.EMPTY,
            query = initialInputs.query,
            typeFilter = initialInputs.typeFilter,
            termInput = initialInputs.termInput,
            timeFilter = initialInputs.timeFilter,
            canBrowseDeleted = changeJournal != null,
            hideGradeScores = hideGradeScores,
        )
    )
    val uiState = mutableState.asStateFlow()
    private val mutableEffects = MutableSharedFlow<GlobalSearchUiEffect>(extraBufferCapacity = 8)
    val effects = mutableEffects.asSharedFlow()

    private var searchJob: Job? = null
    private var activeQuery: SearchQuery? = null
    private var nextCursor: SearchCursor? = null
    private val historyLock = Any()
    private var historyJob: Job? = null
    private var historyRevision = 0L
    private var deletedHistoryJob: Job? = null
    private val revertingChanges = mutableSetOf<Long>()
    private val indexMutex = Mutex()
    private val indexBackfillComplete = CompletableDeferred<Unit>()
    @Volatile
    private var indexBackfillDegraded = false

    init {
        viewModelScope.launch {
            try {
                withContext(workDispatcher) {
                    indexMutex.withLock { backfillIndex() }
                }
            } catch (error: CancellationException) {
                indexBackfillComplete.complete(Unit)
                throw error
            } catch (error: Throwable) {
                indexBackfillDegraded = true
                mutableState.update {
                    it.copy(
                        notice = "本机搜索索引未能更新。仍可搜索已有内容，部分旧记录可能找不到。",
                        errorMessage = errorDescription(error, it.hideGradeScores),
                    )
                }
            }
            indexBackfillComplete.complete(Unit)
        }
        if (initialInputs.query.isNotBlank()) scheduleSearch(debounce = false)
    }

    /** 偏好切换先清空旧投影和抽屉，再用同一筛选条件检索。 */
    internal fun setGradePrivacyEnabled(enabled: Boolean) {
        val current = mutableState.value
        if (current.hideGradeScores == enabled) return
        closeHistory()
        closeDeletedHistory()
        scheduleSearch(debounce = false) { it.copy(hideGradeScores = enabled, notice = null) }
        if (current.deletedHistory != null) showDeletedHistory()
    }

    fun dispatch(action: GlobalSearchUiAction) {
        when (action) {
            GlobalSearchUiAction.BackClicked -> emit(GlobalSearchUiEffect.NavigateBack)
            GlobalSearchUiAction.RetryClicked -> scheduleSearch(debounce = false)
            is GlobalSearchUiAction.QueryChanged ->
                scheduleSearch(debounce = true) { it.copy(query = action.value.take(512)) }
            GlobalSearchUiAction.SearchSubmitted -> scheduleSearch(debounce = false)
            is GlobalSearchUiAction.TypeFilterSelected ->
                scheduleSearch(debounce = false) { it.copy(typeFilter = action.filter) }
            is GlobalSearchUiAction.TermInputChanged ->
                scheduleSearch(debounce = true) { it.copy(termInput = action.value.take(256)) }
            is GlobalSearchUiAction.TimeFilterSelected ->
                scheduleSearch(debounce = false) { it.copy(timeFilter = action.filter) }
            GlobalSearchUiAction.LoadMoreClicked -> loadMore()
            is GlobalSearchUiAction.ResultHistoryClicked -> discoveredHit(action.hit)?.let(::openHistory)
            is GlobalSearchUiAction.ResultLocateClicked -> discoveredHit(action.hit)?.let(::locate)
            GlobalSearchUiAction.ShowDeletedHistory -> showDeletedHistory()
            GlobalSearchUiAction.DismissDeletedHistory -> closeDeletedHistory()
            is GlobalSearchUiAction.DeletedHistoryClicked -> {
                mutableState.value.deletedHistory?.entries
                    ?.firstOrNull { it.ref == action.ref && it.ref.scope == scope }
                    ?.let(::openHistory)
            }
            GlobalSearchUiAction.HistoryDismissed -> closeHistory()
            is GlobalSearchUiAction.RevertRequested -> updateHistory(action.drawerGeneration) {
                if (!it.reverting && it.pendingRevert == null && action.changeId !in revertingChanges &&
                    it.entries.any { entry -> entry.changeId == action.changeId && entry.canRevert }
                ) {
                    it.copy(
                        pendingRevert = RevertConfirmation(action.changeId, action.drawerGeneration),
                        errorMessage = null,
                    )
                } else {
                    it
                }
            }
            is GlobalSearchUiAction.RevertCancelled -> updateHistory(action.confirmation.drawerGeneration) {
                if (it.pendingRevert === action.confirmation) it.copy(pendingRevert = null) else it
            }
            is GlobalSearchUiAction.RevertConfirmed -> revertPendingChange(action.confirmation)
        }
    }

    private fun scheduleSearch(
        debounce: Boolean,
        editInputs: (GlobalSearchUiState) -> GlobalSearchUiState = { it },
    ) {
        searchJob?.cancel()
        activeQuery = null
        nextCursor = null
        // 条件与世代在同一次状态更新中切换；防抖和查询排队期间旧卡片也没有操作权。
        mutableState.update { state ->
            val next = editInputs(state)
            val searching = next.query.isNotBlank()
            next.copy(
                status = if (searching) GlobalSearchStatus.LOADING else GlobalSearchStatus.EMPTY,
                searchGeneration = state.searchGeneration + 1,
                results = emptyList(),
                totalCount = 0,
                nextOffset = null,
                searching = searching,
                loadingMore = false,
                errorMessage = null,
            )
        }
        val next = mutableState.value
        if (!next.searching) return
        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            performSearch(next.searchGeneration)
        }
    }

    private fun loadMore() {
        val state = mutableState.value
        val offset = state.nextOffset ?: return
        val query = activeQuery ?: return
        if (state.loadingMore || state.searching) return
        searchJob?.cancel()
        val continuation = query.copy(offset = offset, after = nextCursor)
        searchJob = viewModelScope.launch { performSearch(state.searchGeneration, continuation) }
    }

    internal fun isCurrentSearchGeneration(generation: Long): Boolean =
        mutableState.value.searchGeneration == generation

    private suspend fun performSearch(generation: Long, continuation: SearchQuery? = null) {
        val reset = continuation == null
        val state = mutableState.value
        if (state.searchGeneration != generation) return
        val text = state.query.trim()
        if (text.isBlank()) return
        mutableState.update {
            it.copy(
                status = if (reset) GlobalSearchStatus.LOADING else it.status,
                searching = reset,
                loadingMore = !reset,
                errorMessage = null,
            )
        }
        try {
            // 相对时间筛选沿用第一页的时间边界，翻页期间不会随时钟移动。
            val query = continuation ?: buildQuery(state, text)
            indexBackfillComplete.await()
            val (page, incoming) = withContext(workDispatcher) {
                val queried = indexMutex.withLock {
                    campusSearch.query(scope, query)
                }
                queried to queried.hits.filter { it.document.ref.scope == scope }
                    .map { hit -> hit.toUi(query.hideGradeScores, generation) }
            }
            currentCoroutineContext().ensureActive()
            if (!isCurrentSearchGeneration(generation)) return
            activeQuery = query
            nextCursor = page.nextCursor
            mutableState.update { current ->
                val merged = if (reset) {
                    incoming
                } else {
                    (current.results + incoming).distinctBy { it.key }
                }
                val degraded = changeJournal == null || indexBackfillDegraded
                current.copy(
                    status = when {
                        merged.isEmpty() -> GlobalSearchStatus.EMPTY
                        degraded -> GlobalSearchStatus.PARTIAL
                        else -> GlobalSearchStatus.CONTENT
                    },
                    results = distinguishCourses(merged),
                    totalCount = page.totalCount,
                    nextOffset = page.nextOffset,
                    searching = false,
                    loadingMore = false,
                    errorMessage = when {
                        changeJournal == null -> "变更历史暂时不可用。仍可搜索，但无法查看历史或撤销修改。"
                        indexBackfillDegraded -> "本机搜索索引未能更新，结果可能缺少旧记录。"
                        else -> null
                    },
                    notice = when {
                        changeJournal == null -> "以下为本机搜索结果，暂时无法打开变更历史。"
                        indexBackfillDegraded -> "以下结果来自上次建立的本机索引，请到原页面核对重要记录。"
                        else -> current.notice
                    },
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            currentCoroutineContext().ensureActive()
            if (!isCurrentSearchGeneration(generation)) return
            mutableState.update {
                it.copy(
                    status = if (error is IllegalArgumentException) GlobalSearchStatus.ERROR_TERMINAL else GlobalSearchStatus.ERROR_RETRYABLE,
                    searching = false,
                    loadingMore = false,
                    errorMessage = "搜索失败：" + errorDescription(error, it.hideGradeScores),
                )
            }
        }
    }

    /** 合并分页后再区分同名教学班。显示提示不参与定位，跳转只使用原始标识与学期。 */
    private fun distinguishCourses(hits: List<GlobalSearchHitUi>): List<GlobalSearchHitUi> {
        val names = hits.filter { it.ref.type == EntityType.COURSE }.groupingBy { it.title }.eachCount()
        if (names.values.none { it > 1 }) return hits
        val occurrences = mutableMapOf<String, Int>()
        return hits.map { hit ->
            if (hit.ref.type != EntityType.COURSE || names.getValue(hit.title) == 1) return@map hit
            val ordinal = (occurrences[hit.title] ?: 0) + 1
            occurrences[hit.title] = ordinal
            hit.copy(locationLabel = "同名课程 $ordinal · 课程标识 " + hit.ref.id.takeLast(8))
        }
    }

    private fun buildQuery(state: GlobalSearchUiState, text: String): SearchQuery {
        val now = clock.instant()
        val (atFrom, atToExclusive) = when (state.timeFilter) {
            SearchTimeFilter.ALL -> null to null
            SearchTimeFilter.LAST_7_DAYS -> now.minusSeconds(7L * 24L * 3600L) to now.plusMillis(1L)
            SearchTimeFilter.LAST_30_DAYS -> now.minusSeconds(30L * 24L * 3600L) to now.plusMillis(1L)
            SearchTimeFilter.UPCOMING -> now to null
        }
        return SearchQuery(
            scope = scope,
            text = text,
            types = state.typeFilter.types,
            limit = PAGE_SIZE,
            termId = state.termInput.trim().ifBlank { null },
            atFrom = atFrom,
            atToExclusive = atToExclusive,
            hideGradeScores = state.hideGradeScores,
        )
    }

    private fun discoveredHit(hit: GlobalSearchHitUi): GlobalSearchHitUi? {
        val state = mutableState.value
        if (hit.searchGeneration != state.searchGeneration) return null
        return state.results.firstOrNull {
            it.searchGeneration == hit.searchGeneration && it.key == hit.key && it.ref == hit.ref && it.ref.scope == scope
        }
    }

    private fun locate(hit: GlobalSearchHitUi) {
        when (hit.destination) {
            SearchHitDestination.TIMETABLE -> emit(GlobalSearchUiEffect.NavigateToTimetable(
                hit.ref.id, hit.searchGeneration, hit.termLabel, hit.ref.type == EntityType.COURSE
            ))
            SearchHitDestination.GRADES -> emit(GlobalSearchUiEffect.NavigateToGrades(hit.searchGeneration))
            SearchHitDestination.TODAY -> emit(GlobalSearchUiEffect.NavigateToToday(hit.searchGeneration))
            SearchHitDestination.KNOWLEDGE -> {
                if (!hit.canNavigate && knowledgeNavigationAvailable) {
                    mutableState.update { it.copy(notice = hit.navigationHint) }
                } else if (knowledgeNavigationAvailable) {
                    emit(GlobalSearchUiEffect.NavigateToKnowledge(
                        materialId = knowledgeMaterialId(hit),
                        pageIndex = hit.pageIndex,
                        searchGeneration = hit.searchGeneration,
                        termId = hit.termLabel,
                        courseId = hit.materialCourseId,
                        materialRevision = hit.materialRevision,
                        partIndex = hit.partIndex
                    ))
                } else {
                    mutableState.update {
                        it.copy(notice = "暂时无法从搜索结果打开资料，请按资料名称和页码查找原文。")
                    }
                }
            }
            SearchHitDestination.NONE -> mutableState.update {
                it.copy(notice = "暂时无法从搜索结果打开这类记录。")
            }
        }
    }

    private fun showDeletedHistory() {
        val journal = changeJournal ?: return
        closeDeletedHistory()
        val hideGradeScores = mutableState.value.hideGradeScores
        mutableState.update { it.copy(deletedHistory = DeletedSearchHistoryUi()) }
        deletedHistoryJob = viewModelScope.launch {
            try {
                journal.recent(scope, REVERT_SUPPORTED_TYPES, RECENT_CHANGE_LIMIT).collect { changes ->
                    val entries = withContext(workDispatcher) {
                        changes.asSequence()
                            .filter { it.ref.scope == scope && it.ref.type in REVERT_SUPPORTED_TYPES }
                            .sortedByDescending { it.changeId }
                            .distinctBy { it.ref }
                            .filter { it.op == ChangeKind.DELETED && it.revertedByChangeId == null }
                            .map(::deletedHit)
                            .toList()
                    }
                    currentCoroutineContext().ensureActive()
                    mutableState.update { it.copy(deletedHistory = DeletedSearchHistoryUi(loading = false, entries = entries)) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                currentCoroutineContext().ensureActive()
                mutableState.update {
                    it.copy(deletedHistory = DeletedSearchHistoryUi(loading = false, errorMessage = errorDescription(error, hideGradeScores)))
                }
            }
        }
    }

    private fun closeDeletedHistory() {
        deletedHistoryJob?.cancel()
        deletedHistoryJob = null
        mutableState.update { it.copy(deletedHistory = null) }
    }

    private fun deletedHit(change: EntityChange): GlobalSearchHitUi {
        val snapshot = change.before?.let { runCatching { Json.parse(it.text).asObjOrNull }.getOrNull() }
        val names = snapshot?.fields
        val title = names?.get("course")?.asObjOrNull?.fields?.get("name")?.stringOrNull()
            ?: names?.get("row")?.asObjOrNull?.fields?.let { row ->
                val field = when (change.ref.type) {
                    EntityType.EXAM -> "courseName"
                    EntityType.PERSONAL_EVENT -> "title"
                    else -> "name"
                }
                row[field]?.stringOrNull()
            }
            ?: entityTypeLabel(change.ref.type)
        return GlobalSearchHitUi(
            key = change.ref.type.name + ":" + change.ref.id,
            ref = change.ref,
            title = title,
            typeLabel = entityTypeLabel(change.ref.type),
            channelLabel = "",
            snippet = "",
            termLabel = null,
            timeLabel = formatInstant(change.at),
            locationLabel = "",
            deeplink = null,
            destination = SearchHitDestination.NONE,
            canNavigate = false,
            navigationHint = "",
            pageIndex = null,
        )
    }

    private fun openHistory(hit: GlobalSearchHitUi) = synchronized(historyLock) {
        historyJob?.cancel()
        val revision = ++historyRevision
        val hideGradeScores = mutableState.value.hideGradeScores
        val journal = changeJournal
        if (journal == null) {
            mutableState.update {
                it.copy(
                    history = EntityHistoryDrawerUi(
                        hit = hit,
                        generation = revision,
                        loading = false,
                        errorMessage = "暂时无法读取这条记录的变更历史。",
                    )
                )
            }
            return@synchronized
        }
        val historyRef = journalRefFor(hit)
        mutableState.update { it.copy(history = EntityHistoryDrawerUi(hit = hit, generation = revision)) }
        historyJob = viewModelScope.launch {
            try {
                journal.history(historyRef)
                    .map { changes -> changes.filter { it.ref == historyRef && it.ref.scope == scope } }
                    .distinctUntilChanged()
                    .collect { scopedChanges ->
                        val entries = withContext(workDispatcher) {
                            scopedChanges.map { toHistoryEntry(it, hideGradeScores) }
                        }
                        updateHistory(revision) {
                            it.copy(
                                loading = false,
                                entries = entries,
                                errorMessage = if (scopedChanges.isEmpty()) "这条记录还没有可查看的变更历史。" else null,
                            )
                        }
                    }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateHistory(revision) {
                    it.copy(
                        loading = false,
                        errorMessage = "变更历史读取失败：" + errorDescription(error, hideGradeScores),
                    )
                }
            }
        }
    }

    private fun closeHistory() = synchronized(historyLock) {
        historyRevision++
        historyJob?.cancel()
        historyJob = null
        mutableState.update { it.copy(history = null) }
    }

    private fun revertPendingChange(confirmation: RevertConfirmation) {
        val journal = changeJournal ?: return
        val changeId = confirmation.changeId
        val revision = confirmation.drawerGeneration
        synchronized(historyLock) {
            val history = mutableState.value.history ?: return
            if (history.generation != revision || history.pendingRevert !== confirmation) return
            if (history.reverting || history.hit.ref.scope != scope) return
            if (history.entries.none { it.changeId == changeId && it.canRevert }) return
            if (!revertingChanges.add(changeId)) return
            // 核验并领取对话框凭证与发布撤销中状态处于同一临界区。
            updateHistory(revision) { it.copy(pendingRevert = null, reverting = true, errorMessage = null) }
        }
        viewModelScope.launch {
            try {
                val result = withContext(workDispatcher) { journal.revert(changeId, Actor.USER) }
                val message = when (result.status) {
                    RevertStatus.APPLIED -> "已恢复到第 " + changeId + " 号变更之前。原变更和本次恢复都已保留在历史中。"
                    RevertStatus.ALREADY_REVERTED -> "变更 #" + changeId + "此前已经撤销，未重复写入"
                }
                scheduleSearch(debounce = false)
                updateHistory(revision, notice = message) { it.copy(reverting = false, errorMessage = null) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateHistory(revision) {
                    it.copy(
                        reverting = false,
                        errorMessage = "撤销失败：" + errorDescription(error, mutableState.value.hideGradeScores),
                    )
                }
            } finally {
                synchronized(historyLock) { revertingChanges.remove(changeId) }
            }
        }
    }

    private fun SearchHit.toUi(hideGradeScores: Boolean, generation: Long): GlobalSearchHitUi {
        val document = document
        val hasBodyEvidence = channel == SearchHitChannel.BODY || SearchHitChannel.BODY in matchedChannels
        val destination = destinationFor(document.type)
        val material = destination == SearchHitDestination.KNOWLEDGE
        val page = document.type == EntityType.COURSE_MATERIAL_PAGE
        val parentId = if (page) document.ref.id.substringBeforeLast("/page-") else document.ref.id
        val facets = document.facets
        val revision = facets["materialRevision"]?.toLongOrNull()?.takeIf { it > 0 }
        val part = facets["partIndex"]?.toIntOrNull()?.takeIf { it >= 0 }
        val pageIndex = facets["pageIndex"]?.toIntOrNull()?.takeIf { index ->
            if (!page || !hasBodyEvidence || index < 0) return@takeIf false
            val suffix = document.ref.id.substringAfterLast("/page-")
            val encodedPart = suffix.substringAfter("-part-", "").toIntOrNull() ?: return@takeIf false
            encodedPart >= 0 && suffix == "$index-part-$encodedPart" &&
                ("partIndex" !in facets || part == encodedPart)
        }
        val hasValidMaterial = !material || (parentId.isNotBlank() &&
            ("materialId" !in facets || facets["materialId"] == parentId) &&
            ("materialRevision" !in facets || revision != null) &&
            ("courseId" !in facets || !facets["courseId"].isNullOrBlank()))
        val hasValidPageLocation = hasValidMaterial && (!page || pageIndex != null)
        val canNavigate = when (destination) {
            SearchHitDestination.TIMETABLE,
            SearchHitDestination.GRADES,
            SearchHitDestination.TODAY -> true
            SearchHitDestination.KNOWLEDGE -> knowledgeNavigationAvailable && hasValidPageLocation
            SearchHitDestination.NONE -> false
        }
        val semanticTime = document.at
        val maskedGrade = hideGradeScores && document.type == EntityType.GRADE_ATTEMPT
        return GlobalSearchHitUi(
            key = document.type.name + ":" + document.ref.id,
            ref = document.ref,
            title = document.title,
            typeLabel = entityTypeLabel(document.type),
            channelLabel = when (channel) {
                SearchHitChannel.TITLE -> "标题命中"
                SearchHitChannel.ALIAS -> "别名命中"
                SearchHitChannel.CODE -> "编码命中"
                SearchHitChannel.BODY -> "正文命中"
                SearchHitChannel.FALLBACK -> "全文命中"
            },
            snippet = if (maskedGrade) GRADE_MASK else snippet,
            termLabel = document.termId,
            timeLabel = when {
                document.type == EntityType.EXAM -> when {
                    semanticTime == null -> "考试时间待确认"
                    examDateOnly -> "考试日期 " + semanticTime.atZone(zone).toLocalDate()
                    else -> "开考 " + formatInstant(semanticTime)
                }
                semanticTime == null -> "索引更新 " + formatInstant(updatedAt)
                document.type == EntityType.COURSE -> "上课 " + formatInstant(semanticTime)
                document.type == EntityType.PERSONAL_EVENT || document.type == EntityType.TIMELINE_EVENT -> "开始 " + formatInstant(semanticTime)
                document.type == EntityType.COURSE_MATERIAL || document.type == EntityType.COURSE_MATERIAL_PAGE -> "更新 " + formatInstant(semanticTime)
                else -> "记录 " + formatInstant(semanticTime)
            },
            locationLabel = locationLabel(document.type, pageIndex),
            deeplink = document.deeplink.takeIf { hasValidPageLocation && !maskedGrade },
            destination = destination,
            canNavigate = canNavigate,
            navigationHint = when {
                maskedGrade -> "已按隐私设置隐藏分数，可前往学业查看记录。"
                !hasValidMaterial -> "资料归属或版本无法核对，请重新检索。"
                destination == SearchHitDestination.KNOWLEDGE && !hasValidPageLocation ->
                    "缺少有效页码，可查看资料历史"
                destination == SearchHitDestination.KNOWLEDGE && !knowledgeNavigationAvailable ->
                    "暂时无法打开资料原文"
                destination == SearchHitDestination.NONE -> "该类型暂无可跳转页面"
                else -> "跳转后可按返回键回到搜索"
            },
            pageIndex = pageIndex,
            materialCourseId = facets["courseId"].takeIf { material },
            materialRevision = revision.takeIf { material && hasValidPageLocation },
            partIndex = part.takeIf { page && hasValidPageLocation },
            searchGeneration = generation,
        )
    }

    private fun toHistoryEntry(change: EntityChange, hideGradeScores: Boolean): EntityHistoryEntryUi {
        val maskedGrade = hideGradeScores && change.ref.type == EntityType.GRADE_ATTEMPT
        val before = redactSnapshot(change.before, hideGradeScores, maskedGrade)
        val after = redactSnapshot(change.after, hideGradeScores, maskedGrade)
        return EntityHistoryEntryUi(
            changeId = change.changeId,
            opLabel = when (change.op) {
                ChangeKind.CREATED -> "创建"
                ChangeKind.UPDATED -> "修改"
                ChangeKind.DELETED -> "删除"
                ChangeKind.RESTORED -> "撤销恢复"
            },
            actorLabel = when (change.actor) {
                Actor.SYNC -> "同步"
                Actor.USER -> "用户"
                Actor.AUTOMATION -> "自动化"
                Actor.PLUGIN -> "插件"
                Actor.RESTORE -> "恢复"
                Actor.INBOX -> "收件箱"
            },
            actorDetail = change.actorDetail.takeUnless { hideGradeScores },
            timeLabel = formatInstant(change.at),
            changedSummary = if (maskedGrade) "成绩明细已隐藏" else changedPathSummary(before, after),
            beforeExcerpt = snapshotExcerpt(before),
            afterExcerpt = snapshotExcerpt(after),
            reverted = change.revertedByChangeId != null,
            canRevert = change.revertedByChangeId == null && change.ref.type in REVERT_SUPPORTED_TYPES,
        )
    }

    private fun redactSnapshot(snapshot: CanonicalJson?, enabled: Boolean, maskEntireSnapshot: Boolean): CanonicalJson? {
        if (snapshot == null || !enabled) return snapshot
        if (maskEntireSnapshot) return CanonicalJson.of(Json.canonical(JsonValue.Str(GRADE_MASK)))
        val masked = runCatching { redactIdentifiers(Json.parse(snapshot.text)) }.getOrElse { JsonValue.Str(GRADE_MASK) }
        return CanonicalJson.of(Json.canonical(masked))
    }

    private fun redactIdentifiers(value: JsonValue): JsonValue = when (value) {
        is JsonValue.Obj -> JsonValue.Obj(value.fields.mapValues { (key, child) ->
            if (key.lowercase().filter(Char::isLetterOrDigit) in STUDENT_ID_FIELDS) {
                JsonValue.Str(GRADE_MASK)
            } else {
                redactIdentifiers(child)
            }
        })
        is JsonValue.Arr -> JsonValue.Arr(value.items.map(::redactIdentifiers))
        else -> value
    }

    private fun errorDescription(error: Throwable, masked: Boolean): String =
        if (masked) "本机数据暂时不可用" else error.message?.takeIf(String::isNotBlank) ?: error::class.simpleName.orEmpty()

    private fun updateHistory(
        revision: Long,
        notice: String? = null,
        transform: (EntityHistoryDrawerUi) -> EntityHistoryDrawerUi,
    ) = synchronized(historyLock) {
        mutableState.update { state ->
            val history = state.history ?: return@update state
            if (history.generation != revision) return@update state
            state.copy(history = transform(history), notice = notice ?: state.notice)
        }
    }

    private fun emit(effect: GlobalSearchUiEffect) {
        viewModelScope.launch {
            if (effect is GlobalSearchUiEffect.ResultNavigation && !isCurrentSearchGeneration(effect.searchGeneration)) {
                return@launch
            }
            mutableEffects.emit(effect)
        }
    }

    private fun formatInstant(instant: Instant): String = DateTimeFormatter
        .ofPattern("yyyy-MM-dd HH:mm")
        .withZone(zone)
        .format(instant)

    private fun destinationFor(type: EntityType): SearchHitDestination = when (type) {
        EntityType.COURSE,
        EntityType.COURSE_SCHEDULE_RULE,
        EntityType.COURSE_OCCURRENCE -> SearchHitDestination.TIMETABLE
        EntityType.EXAM,
        EntityType.GRADE_ATTEMPT -> SearchHitDestination.GRADES
        EntityType.PERSONAL_EVENT,
        EntityType.TIMELINE_EVENT -> SearchHitDestination.TODAY
        EntityType.COURSE_MATERIAL,
        EntityType.COURSE_MATERIAL_PAGE -> SearchHitDestination.KNOWLEDGE
        else -> SearchHitDestination.NONE
    }

    private fun locationLabel(type: EntityType, pageIndex: Int?): String = when (type) {
        EntityType.COURSE_MATERIAL_PAGE -> pageIndex?.let { "第 " + (it.toLong() + 1) + " 页 · 资料正文" }
            ?: "页码未知 · 不定位"
        EntityType.COURSE_MATERIAL -> "资料信息"
        EntityType.COURSE -> "课程表"
        EntityType.EXAM -> "考试安排"
        EntityType.GRADE_ATTEMPT -> "成绩记录"
        EntityType.PERSONAL_EVENT,
        EntityType.TIMELINE_EVENT -> "个人时间流"
        else -> "本机记录"
    }

    private fun entityTypeLabel(type: EntityType): String = when (type) {
        EntityType.COURSE -> "课程"
        EntityType.COURSE_SCHEDULE_RULE -> "排课规则"
        EntityType.COURSE_OCCURRENCE -> "单次课程"
        EntityType.EXAM -> "考试"
        EntityType.GRADE_ATTEMPT -> "成绩"
        EntityType.TERM -> "学期"
        EntityType.PERSONAL_EVENT -> "日程"
        EntityType.TIMELINE_EVENT -> "时间流"
        EntityType.COURSE_MATERIAL -> "资料"
        EntityType.COURSE_MATERIAL_PAGE -> "资料页"
        EntityType.REVIEW_ITEM -> "复习"
        EntityType.AUTOMATION_RULE -> "自动化"
        EntityType.INBOX_ITEM -> "收件箱"
        EntityType.BLOB -> "附件"
        else -> type.name.lowercase().replace('_', ' ')
    }

    private fun knowledgeMaterialId(hit: GlobalSearchHitUi): String =
        if (hit.ref.type == EntityType.COURSE_MATERIAL_PAGE) {
            hit.ref.id.substringBeforeLast("/page-", hit.ref.id)
        } else {
            hit.ref.id
        }

    /** 页级搜索结果只是材料正文的索引投影；journal 的权威实体是父材料，不能给页投影伪造空历史。 */
    private fun journalRefFor(hit: GlobalSearchHitUi): EntityRef =
        if (hit.ref.type == EntityType.COURSE_MATERIAL_PAGE) {
            EntityRef(EntityType.COURSE_MATERIAL, knowledgeMaterialId(hit), hit.ref.scope)
        } else {
            hit.ref
        }

    private fun snapshotExcerpt(snapshot: CanonicalJson?): String? {
        val text = snapshot?.text ?: return null
        return if (text.length <= SNAPSHOT_EXCERPT_CHARS) text else text.take(SNAPSHOT_EXCERPT_CHARS) + "…"
    }

    private fun changedPathSummary(before: CanonicalJson?, after: CanonicalJson?): String {
        val beforeValue = before?.let { runCatching { Json.parse(it.text) }.getOrNull() }
        val afterValue = after?.let { runCatching { Json.parse(it.text) }.getOrNull() }
        val paths = linkedSetOf<String>()
        collectChangedPaths(path = "", before = beforeValue, after = afterValue, depth = 0, out = paths)
        if (paths.isEmpty()) return "/"
        val shown = paths.take(5)
        return shown.joinToString("、") + if (paths.size > shown.size) " 等 " + paths.size + " 项" else ""
    }

    private fun collectChangedPaths(
        path: String,
        before: JsonValue?,
        after: JsonValue?,
        depth: Int,
        out: MutableSet<String>,
    ) {
        if (jsonValuesEqual(before, after)) return
        if (depth >= 3) {
            out += path.ifEmpty { "/" }
            return
        }
        if (before is JsonValue.Obj && after is JsonValue.Obj) {
            val keys = before.fields.keys + after.fields.keys
            keys.forEach { key ->
                collectChangedPaths(
                    path = path + "/" + escapeJsonPointer(key),
                    before = before.fields[key],
                    after = after.fields[key],
                    depth = depth + 1,
                    out = out,
                )
            }
            return
        }
        if (before is JsonValue.Arr && after is JsonValue.Arr) {
            out += path.ifEmpty { "/" }
            return
        }
        if (before is JsonValue.Obj && after == null || after is JsonValue.Obj && before == null) {
            out += path.ifEmpty { "/" }
            return
        }
        out += path.ifEmpty { "/" }
    }

    private fun jsonValuesEqual(left: JsonValue?, right: JsonValue?): Boolean {
        if (left == null || right == null) return left == right
        if (left::class != right::class) return false
        return Json.canonical(left) == Json.canonical(right)
    }

    private fun escapeJsonPointer(segment: String): String =
        segment.replace("~", "~0").replace("/", "~1")

    companion object {
        private const val PAGE_SIZE = 20
        private const val RECENT_CHANGE_LIMIT = 500
        private const val GRADE_MASK = "∗∗"
        private val STUDENT_ID_FIELDS = setOf("studentid", "studentno", "studentnumber", "studentschoolid", "学号")
        private const val SEARCH_DEBOUNCE_MS = 250L
        private const val SNAPSHOT_EXCERPT_CHARS = 360
        private val REVERT_SUPPORTED_TYPES = setOf(
            EntityType.COURSE,
            EntityType.GRADE_ATTEMPT,
            EntityType.EXAM,
            EntityType.PERSONAL_EVENT,
        )

        internal fun factory(
            runtime: GlobalSearchRuntime,
            clock: Clock = Clock.systemUTC(),
            initialInputs: GlobalSearchInputs = GlobalSearchInputs(),
            hideGradeScores: Boolean = false,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(GlobalSearchViewModel::class.java))
                return GlobalSearchViewModel(
                    campusSearch = runtime.campusSearch,
                    changeJournal = runtime.changeJournal,
                    scope = runtime.scope,
                    zone = runtime.zone,
                    knowledgeNavigationAvailable = runtime.knowledgeNavigationAvailable,
                    clock = clock,
                    backfillIndex = runtime.backfillIndex,
                    initialInputs = initialInputs,
                    hideGradeScores = hideGradeScores,
                ) as T
            }
        }
    }
}
