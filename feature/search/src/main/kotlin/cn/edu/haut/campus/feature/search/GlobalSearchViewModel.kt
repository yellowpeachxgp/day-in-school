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
import cn.edu.haut.campus.core.vault.SearchQuery
import cn.edu.haut.campus.feature.search.state.EntityHistoryDrawerUi
import cn.edu.haut.campus.feature.search.state.EntityHistoryEntryUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchHitUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiEffect
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiState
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
) : ViewModel() {
    private val mutableState = MutableStateFlow(GlobalSearchUiState(status = GlobalSearchStatus.EMPTY))
    val uiState = mutableState.asStateFlow()
    private val mutableEffects = MutableSharedFlow<GlobalSearchUiEffect>(extraBufferCapacity = 8)
    val effects = mutableEffects.asSharedFlow()

    private var searchJob: Job? = null
    private var activeQuery: SearchQuery? = null
    private var historyJob: Job? = null
    private var revertJob: Job? = null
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
                        notice = "Vault 索引回填失败：仍可搜索现有索引，但旧数据或未索引实体可能缺失",
                        errorMessage = error.message?.takeIf(String::isNotBlank) ?: error::class.simpleName,
                    )
                }
            }
            indexBackfillComplete.complete(Unit)
        }
    }

    fun dispatch(action: GlobalSearchUiAction) {
        when (action) {
            GlobalSearchUiAction.BackClicked -> emit(GlobalSearchUiEffect.NavigateBack)
            GlobalSearchUiAction.RetryClicked -> scheduleSearch(debounce = false)
            is GlobalSearchUiAction.QueryChanged -> {
                mutableState.update { it.copy(query = action.value.take(512), errorMessage = null) }
                scheduleSearch(debounce = true)
            }
            GlobalSearchUiAction.SearchSubmitted -> scheduleSearch(debounce = false)
            is GlobalSearchUiAction.TypeFilterSelected -> {
                mutableState.update { it.copy(typeFilter = action.filter, errorMessage = null) }
                if (mutableState.value.query.isNotBlank()) scheduleSearch(debounce = false)
            }
            is GlobalSearchUiAction.TermInputChanged -> {
                mutableState.update { it.copy(termInput = action.value.take(256), errorMessage = null) }
                if (mutableState.value.query.isNotBlank()) scheduleSearch(debounce = true)
            }
            is GlobalSearchUiAction.TimeFilterSelected -> {
                mutableState.update { it.copy(timeFilter = action.filter, errorMessage = null) }
                if (mutableState.value.query.isNotBlank()) scheduleSearch(debounce = false)
            }
            GlobalSearchUiAction.LoadMoreClicked -> loadMore()
            is GlobalSearchUiAction.ResultHistoryClicked -> openHistory(action.hit)
            is GlobalSearchUiAction.ResultLocateClicked -> locate(action.hit)
            GlobalSearchUiAction.HistoryDismissed -> closeHistory()
            is GlobalSearchUiAction.RevertRequested -> updateHistory {
                it.copy(pendingRevertChangeId = action.changeId, errorMessage = null)
            }
            GlobalSearchUiAction.RevertCancelled -> updateHistory { it.copy(pendingRevertChangeId = null) }
            GlobalSearchUiAction.RevertConfirmed -> revertPendingChange()
        }
    }

    private fun scheduleSearch(debounce: Boolean) {
        searchJob?.cancel()
        // 查询或筛选改变时立即作废旧游标，包括防抖等待期间。
        activeQuery = null
        mutableState.update { it.copy(nextOffset = null, loadingMore = false) }
        searchJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            performSearch()
        }
    }

    private fun loadMore() {
        val state = mutableState.value
        val offset = state.nextOffset ?: return
        val query = activeQuery ?: return
        if (state.loadingMore || state.searching) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { performSearch(query.copy(offset = offset)) }
    }

    private suspend fun performSearch(continuation: SearchQuery? = null) {
        val reset = continuation == null
        val state = mutableState.value
        val text = state.query.trim()
        if (text.isBlank()) {
            mutableState.update {
                it.copy(
                    status = GlobalSearchStatus.EMPTY,
                    results = emptyList(),
                    totalCount = 0,
                    nextOffset = null,
                    searching = false,
                    loadingMore = false,
                    errorMessage = null,
                )
            }
            return
        }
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
                queried to queried.hits.map { hit -> hit.toUi() }
            }
            currentCoroutineContext().ensureActive()
            activeQuery = query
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
                    results = merged,
                    totalCount = page.totalCount,
                    nextOffset = page.nextOffset,
                    searching = false,
                    loadingMore = false,
                    errorMessage = when {
                        changeJournal == null -> "Vault journal 未装配：可搜索，但不能查看或撤销变更历史"
                        indexBackfillDegraded -> "Vault 索引回填失败：结果可能缺失旧数据"
                        else -> null
                    },
                    notice = when {
                        changeJournal == null -> "搜索仍为本机 FTS 结果；历史抽屉不可用"
                        indexBackfillDegraded -> "搜索仍可使用现有 FTS 索引；索引回填失败已记录为降级状态"
                        else -> current.notice
                    },
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            mutableState.update {
                it.copy(
                    status = if (error is IllegalArgumentException) GlobalSearchStatus.ERROR_TERMINAL else GlobalSearchStatus.ERROR_RETRYABLE,
                    searching = false,
                    loadingMore = false,
                    errorMessage = "搜索失败：" + (error.message?.takeIf(String::isNotBlank) ?: error::class.simpleName),
                )
            }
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
        )
    }

    private fun locate(hit: GlobalSearchHitUi) {
        when (hit.destination) {
            SearchHitDestination.TIMETABLE -> emit(GlobalSearchUiEffect.NavigateToTimetable(hit.ref.id))
            SearchHitDestination.GRADES -> emit(GlobalSearchUiEffect.NavigateToGrades)
            SearchHitDestination.TODAY -> emit(GlobalSearchUiEffect.NavigateToToday)
            SearchHitDestination.KNOWLEDGE -> {
                if (hit.ref.type == EntityType.COURSE_MATERIAL_PAGE && hit.pageIndex == null) {
                    mutableState.update { it.copy(notice = hit.navigationHint) }
                } else if (knowledgeNavigationAvailable) {
                    emit(GlobalSearchUiEffect.NavigateToKnowledge(knowledgeMaterialId(hit), hit.pageIndex))
                } else {
                    mutableState.update {
                        it.copy(notice = "资料查看器尚未接入宿主导航；结果已标出资料与页码，变更历史仍可查看")
                    }
                }
            }
            SearchHitDestination.NONE -> mutableState.update {
                it.copy(notice = "该实体类型暂时没有宿主页面可跳转；可查看变更历史定位来源")
            }
        }
    }

    private fun openHistory(hit: GlobalSearchHitUi) {
        historyJob?.cancel()
        val journal = changeJournal
        if (journal == null) {
            mutableState.update {
                it.copy(
                    history = EntityHistoryDrawerUi(
                        hit = hit,
                        loading = false,
                        errorMessage = "Vault journal 未装配，无法读取实体变更历史",
                    )
                )
            }
            return
        }
        val historyRef = journalRefFor(hit)
        mutableState.update { it.copy(history = EntityHistoryDrawerUi(hit = hit)) }
        historyJob = viewModelScope.launch {
            try {
                journal.history(historyRef).collect { changes ->
                    val scopedChanges = changes.filter { it.ref.scope == scope }
                    val entries = withContext(workDispatcher) {
                        scopedChanges.map(::toHistoryEntry)
                    }
                    updateHistory(hitKey = hit.key) {
                        it.copy(
                            loading = false,
                            entries = entries,
                            errorMessage = if (scopedChanges.isEmpty()) "该实体还没有变更记录；同步或用户写入后会出现在这里" else null,
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateHistory(hitKey = hit.key) {
                    it.copy(
                        loading = false,
                        errorMessage = "变更历史读取失败：" + (error.message?.takeIf(String::isNotBlank) ?: error::class.simpleName),
                    )
                }
            }
        }
    }

    private fun closeHistory() {
        historyJob?.cancel()
        historyJob = null
        mutableState.update { it.copy(history = null) }
    }

    private fun revertPendingChange() {
        val history = mutableState.value.history ?: return
        val changeId = history.pendingRevertChangeId ?: return
        val journal = changeJournal ?: return
        if (history.reverting) return
        revertJob?.cancel()
        revertJob = viewModelScope.launch {
            updateHistory { it.copy(pendingRevertChangeId = null, reverting = true, errorMessage = null) }
            try {
                val result = journal.revert(changeId, Actor.USER)
                val message = when (result.status) {
                    RevertStatus.APPLIED -> "已按 journal before 快照撤销变更 #" + changeId + "；反向恢复记录已写入同一时间线"
                    RevertStatus.ALREADY_REVERTED -> "变更 #" + changeId + "此前已经撤销，未重复写入"
                }
                scheduleSearch(debounce = false)
                mutableState.update { current ->
                    current.copy(
                        notice = message,
                        history = current.history?.copy(reverting = false, errorMessage = null),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateHistory {
                    it.copy(
                        reverting = false,
                        errorMessage = "撤销失败：" + (error.message?.takeIf(String::isNotBlank) ?: error::class.simpleName),
                    )
                }
            }
        }
    }

    private fun SearchHit.toUi(): GlobalSearchHitUi {
        val document = document
        val hasBodyEvidence = channel == SearchHitChannel.BODY || SearchHitChannel.BODY in matchedChannels
        val pageIndex = document.facets["pageIndex"]?.toIntOrNull()
            ?.takeIf { document.type == EntityType.COURSE_MATERIAL_PAGE && hasBodyEvidence && it >= 0 }
        val destination = destinationFor(document.type)
        val hasValidPageLocation = document.type != EntityType.COURSE_MATERIAL_PAGE || pageIndex != null
        val canNavigate = when (destination) {
            SearchHitDestination.TIMETABLE,
            SearchHitDestination.GRADES,
            SearchHitDestination.TODAY -> true
            SearchHitDestination.KNOWLEDGE -> knowledgeNavigationAvailable && hasValidPageLocation
            SearchHitDestination.NONE -> false
        }
        val semanticTime = document.at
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
            snippet = snippet,
            termLabel = document.termId,
            timeLabel = when {
                semanticTime == null -> "索引更新 " + formatInstant(updatedAt)
                document.type == EntityType.PERSONAL_EVENT || document.type == EntityType.TIMELINE_EVENT -> "开始 " + formatInstant(semanticTime)
                document.type == EntityType.COURSE_MATERIAL || document.type == EntityType.COURSE_MATERIAL_PAGE -> "更新 " + formatInstant(semanticTime)
                else -> "记录 " + formatInstant(semanticTime)
            },
            locationLabel = locationLabel(document.type, pageIndex),
            deeplink = document.deeplink.takeIf { hasValidPageLocation },
            destination = destination,
            canNavigate = canNavigate,
            navigationHint = when {
                destination == SearchHitDestination.KNOWLEDGE && !hasValidPageLocation ->
                    "缺少有效页码，可查看资料历史"
                destination == SearchHitDestination.KNOWLEDGE && !knowledgeNavigationAvailable ->
                    "资料查看器尚未接入，可查看资料历史"
                destination == SearchHitDestination.NONE -> "该类型暂无可跳转页面"
                else -> "跳转后可按返回键回到搜索"
            },
            pageIndex = pageIndex,
        )
    }

    private fun toHistoryEntry(change: EntityChange): EntityHistoryEntryUi = EntityHistoryEntryUi(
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
        actorDetail = change.actorDetail,
        timeLabel = formatInstant(change.at),
        changedSummary = changedPathSummary(change.before, change.after),
        beforeExcerpt = snapshotExcerpt(change.before),
        afterExcerpt = snapshotExcerpt(change.after),
        reverted = change.revertedByChangeId != null,
        canRevert = change.revertedByChangeId == null && change.ref.type in REVERT_SUPPORTED_TYPES,
    )

    private fun updateHistory(hitKey: String? = null, transform: (EntityHistoryDrawerUi) -> EntityHistoryDrawerUi) {
        mutableState.update { state ->
            val history = state.history ?: return@update state
            if (hitKey != null && history.hit.key != hitKey) return@update state
            state.copy(history = transform(history))
        }
    }

    private fun emit(effect: GlobalSearchUiEffect) {
        viewModelScope.launch { mutableEffects.emit(effect) }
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
        EntityType.COURSE_MATERIAL -> "资料元数据"
        EntityType.COURSE -> "课程表"
        EntityType.EXAM -> "考试安排"
        EntityType.GRADE_ATTEMPT -> "成绩记录"
        EntityType.PERSONAL_EVENT,
        EntityType.TIMELINE_EVENT -> "个人时间流"
        else -> "Vault 实体"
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
            hit.ref.id.substringBefore("/page-", hit.ref.id)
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
                ) as T
            }
        }
    }
}
