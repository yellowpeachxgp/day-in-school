package cn.edu.haut.campus.feature.settings.library.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.campusservices.CatalogBook
import cn.edu.haut.campus.core.campusservices.LibraryHomeOverview
import cn.edu.haut.campus.core.campusservices.LibrarySearchPageResult
import cn.edu.haut.campus.core.campusservices.CatalogBookDetail
import cn.edu.haut.campus.core.campusservices.HautLibraryOpacClient
import cn.edu.haut.campus.core.campusservices.LibrarySearchField
import cn.edu.haut.campus.feature.settings.library.catalog.state.LibraryCatalogUiAction
import cn.edu.haut.campus.feature.settings.library.catalog.state.LibraryCatalogUiEffect
import cn.edu.haut.campus.feature.settings.library.catalog.state.LibraryCatalogUiState
import cn.edu.haut.campus.feature.settings.state.resetTransientForExit
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 馆藏检索状态 holder：网络请求、分页与详情快照更新都离开 Composable。 */
class LibraryCatalogViewModel(
    private val fetchHome: suspend () -> LibraryHomeOverview = { HautLibraryOpacClient.fetchHomeOverview() },
    private val fetchPage: suspend (String, LibrarySearchField, Int, Long) -> Result<LibrarySearchPageResult> =
        { query, field, page, generation -> HautLibraryOpacClient.searchBooks(query, field, page, 20, generation) },
    private val fetchDetail: suspend (CatalogBook) -> Result<CatalogBookDetail> =
        { book -> HautLibraryOpacClient.fetchBookDetail(book) }
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(LibraryCatalogUiState())
    val uiState: StateFlow<LibraryCatalogUiState> = mutableUiState.asStateFlow()

    private val mutableEffects = MutableSharedFlow<LibraryCatalogUiEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<LibraryCatalogUiEffect> = mutableEffects.asSharedFlow()

    private var homeJob: Job? = null
    private var searchVersion = 0L
    private var detailVersion = 0L
    private var searchJob: Job? = null
    private var detailJob: Job? = null

    init {
        loadHomeOverview()
    }

    fun onAction(action: LibraryCatalogUiAction) {
        when (action) {
            is LibraryCatalogUiAction.UpdateKeyword -> if (uiState.value.keywordInput != action.value) {
                clearResults()
                mutableUiState.update { it.copy(keywordInput = action.value) }
            }
            is LibraryCatalogUiAction.SetSelectedField -> if (uiState.value.selectedField != action.field) {
                clearResults()
                mutableUiState.update { it.copy(selectedField = action.field) }
            }
            is LibraryCatalogUiAction.SetOfficialWebMode -> mutableUiState.update { it.copy(showOfficialWebMode = action.enabled) }
            is LibraryCatalogUiAction.ExecuteSearch -> executeSearch(action.query, action.field, action.page)
            is LibraryCatalogUiAction.OpenBookDetail -> openBookDetail(action)
            LibraryCatalogUiAction.CloseBookDetail -> closeDetail()
            LibraryCatalogUiAction.CloseSearchResults -> clearResults()
            LibraryCatalogUiAction.ClearKeyword -> {
                clearResults()
                mutableUiState.update { it.copy(keywordInput = "") }
            }
            is LibraryCatalogUiAction.CopyCallNo -> viewModelScope.launch {
                mutableEffects.emit(LibraryCatalogUiEffect.CopyCallNo(action.callNo))
            }
        }
    }

    private fun closeDetail() {
        detailVersion++
        detailJob?.cancel()
        mutableUiState.update {
            it.copy(selectedBook = null, activeBookDetail = null, detailError = null, isDetailLoading = false)
        }
    }

    private fun clearResults() {
        searchVersion++
        searchJob?.cancel()
        closeDetail()
        mutableUiState.update {
            it.copy(hasSearched = false, activeQuery = "", searchError = null, pageError = null,
                resultBooks = emptyList(), currentPage = 1, totalCount = 0, hasMorePages = false,
                isSearching = false, isLoadingMore = false)
        }
    }

    private fun loadHomeOverview() {
        homeJob = viewModelScope.launch {
            mutableUiState.update { it.copy(isHomeLoading = true) }
            val overview = fetchHome()
            mutableUiState.update {
                it.copy(
                    hotKeywords = if (overview.hotKeywords.isNotEmpty()) overview.hotKeywords else it.hotKeywords,
                    hotBooks = overview.hotBooks,
                    suggestedKeywords = overview.suggestedKeywords,
                    hotBooksUnavailable = overview.hotBooksUnavailable,
                    isHomeLoading = false
                )
            }
        }
    }

    private fun executeSearch(query: String, field: LibrarySearchField, page: Int) {
        val clean = query.trim()
        if (clean.isEmpty() || page < 1) return
        val previous = uiState.value
        if (page == 1) {
            clearResults()
            mutableUiState.update {
                it.copy(keywordInput = clean, selectedField = field, hasSearched = true,
                    activeQuery = clean, isSearching = true)
            }
        } else {
            if (!previous.hasMorePages || previous.isLoadingMore || previous.isSearching ||
                previous.activeQuery != clean || previous.selectedField != field ||
                page != previous.currentPage + 1 || previous.selectedBook != null
            ) return
            mutableUiState.update { it.copy(isLoadingMore = true, pageError = null) }
        }
        val version = searchVersion
        searchJob = viewModelScope.launch {
            val response = fetchPage(clean, field, page, version)
            if (version != searchVersion) return@launch
            val result = response.getOrNull()?.takeIf {
                it.page == page && (page == 1 || (it.keyword == clean && it.field == field))
            }
            val combined = result?.let {
                (if (page == 1) it.books else previous.resultBooks + it.books).distinctBy { book ->
                    book.bibId.ifBlank { listOf(book.isbn, book.title, book.bibliography, book.callNo).joinToString("|") }
                }
            }
            if (result == null || combined == null ||
                (page > 1 && result.hasMore && combined.size == previous.resultBooks.size)
            ) {
                val reason = when (response.exceptionOrNull()) {
                    is java.net.SocketTimeoutException -> "馆藏查询超时"
                    is java.io.IOException -> "暂时无法连接图书馆"
                    else -> "未取得有效馆藏结果"
                }
                mutableUiState.update {
                    if (page == 1) it.copy(isSearching = false, searchError = "$reason，请重试或打开学校网站。")
                    else it.copy(isLoadingMore = false, pageError = "$reason，已保留前几页，请重新加载下一页。")
                }
                return@launch
            }
            mutableUiState.update {
                it.copy(isSearching = false, isLoadingMore = false, selectedField = result.field,
                    activeQuery = result.keyword, currentPage = result.page, totalCount = result.totalCount,
                    hasMorePages = result.hasMore, resultBooks = combined)
            }
        }
    }

    private fun openBookDetail(action: LibraryCatalogUiAction.OpenBookDetail) {
        closeDetail()
        val version = detailVersion
        val book = action.book
        mutableUiState.update {
            it.copy(
                selectedBook = book,
                activeBookDetail = CatalogBookDetail(
                    title = book.title,
                    coverUrl = book.coverUrl,
                    bibliography = book.bibliography,
                    description = book.summary,
                    holdings = book.inlineHoldings,
                    callNo = book.callNo
                )
            )
        }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            mutableUiState.update { it.copy(isDetailLoading = true) }
            val result = if (book.bibId.isBlank()) {
                Result.failure(IllegalStateException("缺少书目标识"))
            } else fetchDetail(book)
            if (version != detailVersion) return@launch
            result.onSuccess { detail ->
                mutableUiState.update { state ->
                    val resolvedCallNo = detail.callNo.ifBlank { book.callNo }
                    state.copy(
                        activeBookDetail = detail,
                        selectedBook = state.selectedBook?.let { current ->
                            current.copy(
                                callNo = resolvedCallNo,
                                availableCount = if (detail.holdings.isNotEmpty()) detail.availableHoldingsCount else current.availableCount,
                                totalCount = if (detail.holdings.isNotEmpty()) detail.totalHoldingsCount else current.totalCount,
                                inlineHoldings = detail.holdings.ifEmpty { current.inlineHoldings }
                            )
                        }
                    )
                }
            }
            mutableUiState.update {
                it.copy(isDetailLoading = false, detailError = if (result.isFailure)
                    "馆藏明细未能更新，当前仅显示检索时的书目信息。请稍后重试。" else null)
            }
        }
    }

    /** 恢复拆分前 remember/rememberSaveable 草稿、检索结果与详情随页面退出重置的生命周期。 */
    fun resetTransientStateOnExit() {
        homeJob?.cancel()
        clearResults()
        searchJob = null
        detailJob = null
        mutableUiState.update { it.resetTransientForExit() }
    }

    override fun onCleared() {
        searchJob?.cancel()
        detailJob?.cancel()
        super.onCleared()
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = viewModelFactory {
            initializer { LibraryCatalogViewModel() }
        }
    }
}
