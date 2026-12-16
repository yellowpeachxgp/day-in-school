package cn.edu.haut.campus.feature.settings.moments.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper.MomentsContactRequestsListResult
import cn.edu.haut.campus.core.model.MASKED_ON_REQUEST_MOMENTS_CONTACT
import cn.edu.haut.campus.core.model.MomentsPostItem
import cn.edu.haut.campus.core.model.PresetCampusMomentsCatalog
import cn.edu.haut.campus.feature.settings.moments.state.CampusMomentsUiAction
import cn.edu.haut.campus.feature.settings.moments.state.momentsPostAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 宿主按帖子与当前云账号重新创建，线索和核对草稿只保存在本次详情内。 */
@Composable
internal fun MomentsPostDetailHost(
    post: MomentsPostItem,
    posts: List<MomentsPostItem>,
    viewerId: String,
    actions: CampusMomentsUiAction,
    onLogin: () -> Unit,
    onOpenPost: (String?) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val signedIn = viewerId.isNotBlank()
    val matches = remember(post, posts) { PresetCampusMomentsCatalog.computeLocalMatches(post, posts) }
    var refresh by remember { mutableIntStateOf(0) }
    var requests by remember(refresh) { mutableStateOf(MomentsContactRequestsListResult()) }
    var loading by remember(refresh) { mutableStateOf(signedIn) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(refresh) {
        if (!signedIn) return@LaunchedEffect
        try {
            val result = actions.fetchMomentsContactRequestsResult(post.id)
            if (viewerId == actions.currentCloudUserId() && result.requests.all { it.postId == post.id }) {
                requests = result
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            requests = MomentsContactRequestsListResult()
        } finally {
            loading = false
        }
    }
    val access = momentsPostAccess(post, signedIn, requests)
    val visible = if (signedIn && requests.loaded) requests.requests else emptyList()

    fun submit(
        success: String,
        failure: String,
        reload: Boolean = false,
        close: Boolean = false,
        settled: (Boolean) -> Unit = {},
        work: suspend () -> Boolean
    ) {
        if (busy) {
            settled(false)
            return
        }
        busy = true
        feedback = null
        scope.launch {
            try {
                if (viewerId != actions.currentCloudUserId()) {
                    feedback = "账号已变化，请关闭并重新打开帖子"
                    settled(false)
                    return@launch
                }
                val ok = work()
                if (viewerId != actions.currentCloudUserId()) return@launch
                settled(ok)
                feedback = if (ok) success else failure
                if (ok && close) {
                    onOpenPost(null)
                    onFeedback(success)
                } else if (reload) {
                    refresh++
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                settled(false)
                feedback = failure
            } finally {
                busy = false
            }
        }
    }

    MomentsPostDetailDialog(
        post = access.post,
        matchedClues = matches,
        contactRequests = visible,
        isMine = access.manageRequests,
        canManagePost = access.managePost,
        canWrite = access.canWrite,
        blocked = access.blocked,
        loading = loading,
        loadFailed = signedIn && !loading && !requests.loaded,
        busy = busy,
        feedback = feedback,
        viewerCloudUserId = viewerId,
        onLogin = onLogin,
        onRetry = { refresh++ },
        onDismiss = { if (!busy) onOpenPost(null) },
        onCopyContact = {
            if (it.isNotBlank() && it != MASKED_ON_REQUEST_MOMENTS_CONTACT) {
                copyTextToClipboard(context, "联系方式", it)
                feedback = "已复制"
            }
        },
        onJumpToCluePost = { if (!busy) onOpenPost(it) },
        onSubmitContactRequest = { message, contact, messageId, settled ->
            submit("已向发起人提交核对说明", "未确认提交，请检查登录状态和申请记录", reload = true, settled = settled) {
                signedIn && access.canWrite && !access.manageRequests &&
                    actions.submitMomentsContactRequest(post.id, message, contact, messageId).getOrNull()?.postId == post.id
            }
        },
        onHandleContactRequestAction = { requestId, action, reply, messageId, settled ->
            val success = when (action) {
                "APPROVE" -> "已同意向这位申请人共享联系方式"
                "REPLY" -> "已补充本帖线索"
                "REJECT" -> "已拒绝本次申请"
                "BLOCK" -> "已屏蔽该申请人并撤销本帖联系授权"
                else -> "已处理申请"
            }
            submit(success, "未确认操作，请刷新核对线索与权限", reload = true, settled = settled) {
                val request = visible.firstOrNull { it.id == requestId }
                val allowed = when (action) {
                    "BLOCK" -> access.manageRequests && request?.status != "BLOCKED"
                    "REPLY" -> access.canWrite && (request?.status == "PENDING" || request?.status == "APPROVED")
                    "REJECT", "APPROVE" -> access.manageRequests && access.canWrite && request?.status == "PENDING"
                    else -> false
                }
                request != null && allowed && actions.handleMomentsContactRequestAction(
                    post.id, requestId, action, replyMessage = reply, clientMessageId = messageId
                ).getOrNull()?.id == requestId
            }
        },
        onClaimLegacyOwnership = { proof ->
            submit("已核对原归属，可在我的发布中管理", "未确认归属，请检查原云账号或认领码，也可提交举报", reload = true) {
                access.post.canClaimLegacy && actions.claimLegacyMomentsPostOwnership(post.id, proof).getOrNull()?.isOwner == true
            }
        },
        onSubmitComment = { content, hint, messageId, settled ->
            submit("已发表公开线索", "公开留言提交失败，请检查网络和权限", settled = settled) {
                access.canWrite && actions.addMomentsComment(post.id, content, hint, messageId).getOrNull()?.id == post.id
            }
        },
        onReport = { requestId, reason ->
            submit("已提交举报，尚无处理结果", "未确认举报提交，请检查网络或权限") {
                if (requestId == null) {
                    actions.reportMomentsPost(post.id, reason).getOrNull() == true
                } else {
                    visible.any { it.id == requestId } && actions.handleMomentsContactRequestAction(
                        post.id, requestId, "REPORT", reason = reason
                    ).getOrNull()?.id == requestId
                }
            }
        },
        onToggleResolved = {
            submit(
                if (post.isResolved) "帖子已重新开启" else "帖子已完结",
                "未确认状态变更，请刷新核对归属和状态",
                close = true
            ) {
                access.managePost && actions.toggleMomentsPostResolved(post.id, post.isResolved).getOrNull() == true
            }
        },
        onDelete = {
            submit("帖子已删除", "未确认删除，请刷新核对归属和结果", close = true) {
                access.managePost && actions.deleteMomentsPost(post.id).getOrNull() == true
            }
        }
    )
}
