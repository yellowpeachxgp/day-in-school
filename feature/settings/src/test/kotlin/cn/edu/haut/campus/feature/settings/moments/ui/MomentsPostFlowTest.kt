package cn.edu.haut.campus.feature.settings.moments.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper.MomentsContactRequestDto
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper.MomentsContactRequestsListResult
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.moments.preview.CampusMomentsPreviewFixtures
import cn.edu.haut.campus.feature.settings.moments.state.CampusMomentsUiAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MomentsPostFlowTest {
    @get:Rule val compose = createComposeRule()
    private val fixtures = CampusMomentsPreviewFixtures

    private fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun loginReturnsToTheUnsubmittedDraftAndChangingAccountsDiscardsIt() {
        var binding by mutableStateOf(fixtures.richContent.cloudBinding)
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CampusMomentsScreenContent(
                    state = fixtures.richContent.copy(cloudBinding = binding),
                    actions = fixtures.previewActions,
                    onLogin = { binding = fixtures.viewerBinding },
                    onBack = {}
                )
            }
        }
        click("发布")
        compose.onNode(hasSetTextAction() and hasText("物品名称 *")).performScrollTo().performTextInput("蓝色雨伞")
        compose.onNodeWithText("登录后继续").performClick()
        compose.onNodeWithText("蓝色雨伞").assertExists()
        compose.onNodeWithText("发布寻物 / 招领").assertExists()
        compose.runOnIdle { binding = fixtures.viewerBinding.copy(cloudUserId = "another") }
        compose.onNodeWithText("蓝色雨伞").assertDoesNotExist()
        compose.onNodeWithText("发布寻物 / 招领").assertDoesNotExist()
    }

    private class FakeActions(
        var response: MomentsContactRequestsListResult
    ) : CampusMomentsUiAction by CampusMomentsPreviewFixtures.previewActions {
        val calls = mutableListOf<List<String>>()
        var viewer = CampusMomentsPreviewFixtures.viewerBinding.cloudUserId

        override suspend fun currentCloudUserId() = viewer
        override suspend fun fetchMomentsContactRequestsResult(postId: String) = response
        override suspend fun handleMomentsContactRequestAction(
            postId: String,
            requestId: String,
            action: String,
            replyMessage: String?,
            reason: String?,
            clientMessageId: String?
        ): Result<MomentsContactRequestDto> {
            calls.add(listOf(postId, requestId, action, reason.orEmpty(), replyMessage.orEmpty()))
            return Result.success(response.requests.single { it.id == requestId })
        }

        override suspend fun toggleMomentsPostResolved(postId: String, expectedResolved: Boolean): Result<Boolean> {
            calls.add(listOf(postId, expectedResolved.toString()))
            return Result.success(true)
        }

        override suspend fun deleteMomentsPost(postId: String): Result<Boolean> {
            calls.add(listOf(postId, "删除"))
            return Result.success(true)
        }
    }

    private fun showDetail(actions: FakeActions, resolved: Boolean = false) {
        val post = fixtures.ownerPost.copy(
            status = if (resolved) "RESOLVED" else "OPEN",
            matchedClues = fixtures.ownerPost.matchedClues.map { it.copy(contact = "其他帖的受限联系方式") }
        )
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                MomentsPostDetailHost(
                    post = post,
                    posts = listOf(post),
                    viewerId = fixtures.viewerBinding.cloudUserId,
                    actions = actions,
                    onLogin = {},
                    onOpenPost = {},
                    onFeedback = {}
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun failedReadHidesCachedOwnerContactAndManagementUntilRetryVerifiesOwner() {
        val actions = FakeActions(MomentsContactRequestsListResult())
        showDetail(actions)
        compose.onNodeWithText("删除帖子").assertDoesNotExist()
        compose.onNodeWithText(fixtures.ownerPost.contact).assertDoesNotExist()
        compose.onNodeWithText("共享联系方式").assertDoesNotExist()
        compose.onNodeWithText("其他帖的受限联系方式", substring = true).assertDoesNotExist()
        actions.response = MomentsContactRequestsListResult(isOwner = true, loaded = true)
        click("重新核对权限")
        compose.onNodeWithText("删除帖子").assertExists()
        compose.onNodeWithText(fixtures.ownerPost.contact).assertExists()
    }

    @Test
    fun disputeSelectsOnlyTheChosenApplicationWithoutSendingAPublicCommentOrReply() {
        val actions = FakeActions(
            MomentsContactRequestsListResult(isOwner = true, requests = fixtures.competingRequests, loaded = true)
        )
        showDetail(actions)
        compose.onAllNodesWithText("举报这条认领申请")[1].performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("举报说明（最多 160 字）")).performTextInput("两人认领同一物品")
        compose.onNodeWithText("提交举报").performClick()
        compose.runOnIdle {
            assertEquals(
                listOf(fixtures.ownerPost.id, fixtures.competingRequests[1].id, "REPORT", "两人认领同一物品", ""),
                actions.calls.single()
            )
        }
        compose.onNodeWithText("已提交举报，尚无处理结果").assertExists()
    }

    @Test
    fun finishingNeedsConfirmationAndCannotRunUnderAnotherAccount() {
        val actions = FakeActions(MomentsContactRequestsListResult(isOwner = true, loaded = true))
        showDetail(actions)
        click("交接完成，完结帖子")
        compose.runOnIdle {
            assertTrue(actions.calls.isEmpty())
            actions.viewer = "another"
        }
        compose.onNodeWithText("确认完结").performClick()
        compose.runOnIdle { assertTrue(actions.calls.isEmpty()) }
        compose.onNodeWithText("账号已变化，请关闭并重新打开帖子").assertExists()
    }

    @Test
    fun finishedPostDoesNotAcceptNewCluesAndDeletionCanBeCancelled() {
        val actions = FakeActions(MomentsContactRequestsListResult(isOwner = true, loaded = true))
        showDetail(actions, resolved = true)
        compose.onNodeWithText("发表公开留言").assertDoesNotExist()
        compose.onNodeWithText("提交私密联系申请").assertDoesNotExist()
        click("重新开启")
        compose.onNodeWithText("确认重开").performClick()
        click("删除帖子")
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(listOf(fixtures.ownerPost.id, "true"), actions.calls.single()) }
        click("删除帖子")
        compose.onNodeWithText("确认删除").performClick()
        compose.runOnIdle { assertEquals(listOf(fixtures.ownerPost.id, "删除"), actions.calls.last()) }
    }
}
