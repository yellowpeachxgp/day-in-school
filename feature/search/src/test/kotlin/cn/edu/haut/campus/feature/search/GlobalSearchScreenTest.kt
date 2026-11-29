package cn.edu.haut.campus.feature.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.input.ImeAction
import cn.edu.haut.campus.feature.search.preview.GlobalSearchPreviewFixtures
import cn.edu.haut.campus.feature.search.preview.GlobalSearchPreviewHarness
import cn.edu.haut.campus.feature.search.state.DeletedSearchHistoryUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchHitUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.SearchHitDestination
import cn.edu.haut.campus.feature.search.state.SearchTypeFilter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GlobalSearchScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun searchInputAndMaterialFilterDispatchActions() {
        val actions = mutableListOf<GlobalSearchUiAction>()
        compose.setContent {
            GlobalSearchPreviewHarness(GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.EMPTY)) {
                actions += it
            }
        }

        val field = compose.onNode(hasImeAction(ImeAction.Search))
        field.performTextReplacement("高数")
        field.performImeAction()
        val material = SearchTypeFilter.MATERIAL
        compose.onNodeWithText(material.label).performScrollTo().performClick()

        assertEquals(
            listOf(
                GlobalSearchUiAction.QueryChanged("高数"),
                GlobalSearchUiAction.SearchSubmitted,
                GlobalSearchUiAction.TypeFilterSelected(material)
            ),
            actions
        )
    }

    @Test
    fun loadMoreRemainsUsableAfterFiveHundredRowsAndDisappearsAtTheEnd() {
        val firstRows = (1..500).map(::courseResult)
        var uiState by mutableStateOf(
            GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT).copy(
                results = firstRows,
                totalCount = 501,
                nextOffset = 500,
            )
        )
        val actions = mutableListOf<GlobalSearchUiAction>()
        compose.setContent {
            GlobalSearchPreviewHarness(uiState) {
                actions += it
                if (it == GlobalSearchUiAction.LoadMoreClicked) uiState = uiState.copy(loadingMore = true)
            }
        }

        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToKey("load-more")
        compose.onNodeWithText("加载更多").assertIsDisplayed().performClick()
        compose.onNodeWithText("正在加载…").assertIsNotEnabled()

        val last = courseResult(501)
        compose.runOnIdle {
            assertEquals(listOf(GlobalSearchUiAction.LoadMoreClicked), actions)
            uiState = uiState.copy(results = firstRows + last, nextOffset = null, loadingMore = false)
        }
        list.performScrollToKey(last.key)
        compose.onNodeWithText(last.title, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("加载更多").assertDoesNotExist()
        list.performScrollToKey("result-count")
        compose.onNodeWithText("结果 501 / 501").assertIsDisplayed()
    }

    @Test
    fun missingPageShowsSnippetAndHistoryWithoutEnablingNavigation() {
        val actions = mutableListOf<GlobalSearchUiAction>()
        val hit = GlobalSearchPreviewFixtures.materialWithoutPageHit
        compose.setContent {
            GlobalSearchPreviewHarness(GlobalSearchPreviewFixtures.materialWithoutPage) { actions += it }
        }

        compose.onNode(hasScrollToIndexAction()).performScrollToKey(hit.key)
        compose.onNodeWithText(hit.locationLabel, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(hit.snippet, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(SearchHitDestination.KNOWLEDGE.label).assertIsNotEnabled()
        compose.onNodeWithText("历史").performClick()

        assertEquals(listOf(GlobalSearchUiAction.ResultHistoryClicked(hit)), actions)
    }

    @Test
    fun emptySearchCanOpenADeletedEntityFromHistoryEntry() {
        val deleted = courseResult(1).copy(title = "已删除的合成课程")
        var state by mutableStateOf(
            GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.EMPTY).copy(canBrowseDeleted = true)
        )
        val actions = mutableListOf<GlobalSearchUiAction>()
        compose.setContent {
            GlobalSearchPreviewHarness(state) { action ->
                actions += action
                if (action == GlobalSearchUiAction.ShowDeletedHistory) {
                    state = state.copy(deletedHistory = DeletedSearchHistoryUi(loading = false, entries = listOf(deleted)))
                }
            }
        }

        compose.onNodeWithContentDescription("最近删除").performClick()
        compose.onNodeWithText(deleted.title).assertIsDisplayed().performClick()
        assertEquals(
            listOf(GlobalSearchUiAction.ShowDeletedHistory, GlobalSearchUiAction.DeletedHistoryClicked(deleted.ref)),
            actions,
        )
    }

    private fun courseResult(number: Int): GlobalSearchHitUi {
        val fixture = GlobalSearchPreviewFixtures.courseHit
        val id = "course-preview-$number"
        return fixture.copy(key = "COURSE:$id", ref = fixture.ref.copy(id = id), title = "课程 $number")
    }
}
