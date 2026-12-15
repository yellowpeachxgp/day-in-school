package cn.edu.haut.campus.feature.settings.library.catalog

import cn.edu.haut.campus.core.campusservices.CatalogBook
import cn.edu.haut.campus.core.campusservices.CatalogBookDetail
import cn.edu.haut.campus.core.campusservices.LibraryHomeOverview
import cn.edu.haut.campus.core.campusservices.LibrarySearchField
import cn.edu.haut.campus.core.campusservices.LibrarySearchPageResult
import cn.edu.haut.campus.feature.settings.library.catalog.state.LibraryCatalogUiAction
import java.net.SocketTimeoutException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryCatalogPagingTest {
    @Before fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun book(id: String) = CatalogBook(1, id, "", "", "", "", bibId = id)
    private fun search(key: String, page: Int) =
        LibraryCatalogUiAction.ExecuteSearch(key, LibrarySearchField.ALL, page)

    @Test
    fun pagingPreservesPreviousRowsAndRetriesSamePageOnce() = runTest {
        val pages = mutableListOf<Int>()
        val vm = LibraryCatalogViewModel(
            fetchHome = { LibraryHomeOverview(emptyList(), emptyList()) },
            fetchPage = { key, field, page, _ ->
                pages += page
                if (page == 2 && pages.size == 2) Result.failure(SocketTimeoutException())
                else Result.success(LibrarySearchPageResult(key, field, page, 20, 2,
                    if (page == 1) listOf(book("甲")) else listOf(book("甲"), book("乙")), page == 1))
            }
        )
        vm.onAction(search("目录", 1))
        advanceUntilIdle()
        vm.onAction(search("错误词", 2))
        vm.onAction(search("目录", 2))
        vm.onAction(search("目录", 2))
        advanceUntilIdle()
        assertEquals(listOf(1, 2), pages)
        assertEquals(listOf(book("甲")), vm.uiState.value.resultBooks)
        assertTrue(vm.uiState.value.pageError.orEmpty().contains("超时"))
        vm.onAction(search("目录", 2))
        advanceUntilIdle()
        assertEquals(listOf(book("甲"), book("乙")), vm.uiState.value.resultBooks)
        assertFalse(vm.uiState.value.hasMorePages)
        assertNull(vm.uiState.value.pageError)
        vm.onAction(LibraryCatalogUiAction.SetSelectedField(LibrarySearchField.TITLE))
        assertTrue(vm.uiState.value.resultBooks.isEmpty())
    }

    @Test
    fun oldSearchAndClosedDetailNeverReappear() = runTest {
        val release = CompletableDeferred<Unit>()
        val vm = LibraryCatalogViewModel(
            fetchHome = { LibraryHomeOverview(emptyList(), emptyList()) },
            fetchPage = { key, field, page, _ ->
                if (key == "旧") withContext(NonCancellable) { release.await() }
                Result.success(LibrarySearchPageResult(key, field, page, 20, 1, listOf(book(key)), false))
            },
            fetchDetail = { item ->
                withContext(NonCancellable) { release.await() }
                Result.success(CatalogBookDetail(item.title, "", "", "", emptyList()))
            }
        )
        vm.onAction(search("旧", 1))
        runCurrent()
        vm.onAction(search("新", 1))
        runCurrent()
        vm.onAction(LibraryCatalogUiAction.OpenBookDetail(book("新")))
        runCurrent()
        vm.onAction(LibraryCatalogUiAction.CloseBookDetail)
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(book("新")), vm.uiState.value.resultBooks)
        assertNull(vm.uiState.value.activeBookDetail)
        assertFalse(vm.uiState.value.isDetailLoading)
    }
}
