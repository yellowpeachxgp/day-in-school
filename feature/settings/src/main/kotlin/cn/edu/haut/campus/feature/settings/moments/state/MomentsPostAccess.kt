package cn.edu.haut.campus.feature.settings.moments.state

import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper.MomentsContactRequestsListResult
import cn.edu.haut.campus.core.model.MASKED_ON_REQUEST_MOMENTS_CONTACT
import cn.edu.haut.campus.core.model.MomentsPostItem

internal enum class MomentsPostFilter(val label: String) {
    ALL("全部帖子"), OWN("我的发布"), PENDING("待处理线索"), SENT("我的申请"), FINISHED("已完结"), LEGACY("旧帖帮助");

    fun accepts(post: MomentsPostItem): Boolean = when (this) {
        ALL -> true
        OWN -> post.isOwner
        PENDING -> post.isOwner && !post.isResolved && post.pendingContactRequestsCount > 0
        SENT -> post.hasMyContactRequest && !post.isOwner
        FINISHED -> post.isOwner && post.isResolved
        LEGACY -> post.isLegacyUnowned
    }
}

internal val MomentsPostItem.requestLabel: String
    get() = when (myContactRequestStatus) {
        "APPROVED" -> "已同意联系"
        "REJECTED" -> "申请已拒绝"
        "BLOCKED" -> "已停止联系"
        "PENDING" -> "待发起人核对"
        else -> "查看申请"
    }

/** 帖子管理与线索审批采用各自的云端授权，不能由本地收藏、学号或联系方式推断。 */
internal data class MomentsPostAccess(
    val post: MomentsPostItem,
    val managePost: Boolean,
    val manageRequests: Boolean,
    val blocked: Boolean,
    val canWrite: Boolean
)

internal fun momentsPostAccess(
    post: MomentsPostItem,
    signedIn: Boolean,
    requests: MomentsContactRequestsListResult
): MomentsPostAccess {
    val verified = signedIn && requests.loaded
    val owner = verified && requests.isOwner
    val legacyManager = verified && requests.isLegacyUnowned && requests.canManage
    val manager = owner || legacyManager
    val moderate = verified && post.canManage && post.viewerRole == "ADMIN"
    val blocked = !manager && (post.myContactRequestStatus == "BLOCKED" ||
        requests.requests.any { it.status == "BLOCKED" })
    val approvedContact = requests.requests.firstOrNull { it.status == "APPROVED" }?.initiatorContact
    val protectedContact = post.contactVisibility == "ON_REQUEST" || post.hasProtectedContact
    val contact = when {
        !protectedContact -> post.contact
        !verified || blocked -> MASKED_ON_REQUEST_MOMENTS_CONTACT
        manager -> post.contact
        !approvedContact.isNullOrBlank() -> approvedContact
        else -> MASKED_ON_REQUEST_MOMENTS_CONTACT
    }
    val visible = post.copy(
        contact = contact,
        hasProtectedContact = contact == MASKED_ON_REQUEST_MOMENTS_CONTACT,
        canClaimLegacy = verified && requests.isLegacyUnowned && post.canClaimLegacy && !manager
    )
    return MomentsPostAccess(
        post = visible,
        managePost = owner || legacyManager || moderate,
        manageRequests = manager,
        blocked = blocked,
        canWrite = post.status == "OPEN" && !blocked && (!signedIn || verified)
    )
}
