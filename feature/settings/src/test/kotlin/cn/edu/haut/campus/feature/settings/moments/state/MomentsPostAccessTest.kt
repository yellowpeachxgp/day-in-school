package cn.edu.haut.campus.feature.settings.moments.state

import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper.MomentsContactRequestDto
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper.MomentsContactRequestsListResult
import cn.edu.haut.campus.core.model.MomentsPostItem
import cn.edu.haut.campus.core.model.MomentsPostType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentsPostAccessTest {
    private val post = MomentsPostItem(
        id = "item", type = MomentsPostType.LOST, title = "寻钥匙", category = "钥匙",
        location = "图书馆", description = "", contact = "受限内容", contactVisibility = "ON_REQUEST",
        isOwner = true, canManage = true, viewerRole = "OWNER", pendingContactRequestsCount = 1
    )

    @Test
    fun sameOwnerSeesPendingThenFinishedAcrossDevices() {
        assertTrue(MomentsPostFilter.OWN.accepts(post))
        assertTrue(MomentsPostFilter.PENDING.accepts(post))
        val closed = post.copy(status = "RESOLVED")
        assertFalse(MomentsPostFilter.PENDING.accepts(closed))
        assertTrue(MomentsPostFilter.FINISHED.accepts(closed))
        val owner = MomentsContactRequestsListResult(isOwner = true, canManage = true, loaded = true)
        val detail = momentsPostAccess(closed, true, owner)
        assertTrue(detail.managePost)
        assertTrue(detail.manageRequests)
        assertFalse(detail.canWrite)
    }

    @Test
    fun adminIsNotOwnerAndCannotApproveAnotherOwnersRequests() {
        val other = post.copy(isOwner = false, viewerRole = "ADMIN")
        assertFalse(MomentsPostFilter.OWN.accepts(other))
        assertFalse(MomentsPostFilter.PENDING.accepts(other))
        val access = momentsPostAccess(other, true, MomentsContactRequestsListResult(loaded = true))
        assertTrue(access.managePost)
        assertFalse(access.manageRequests)
        assertFalse(access.post.canViewerReadRealContact)
    }

    @Test
    fun staleOwnerAndTokenCannotGrantAccessOnDenialOrLogout() {
        val stale = post.copy(isLegacyUnowned = true, canClaimLegacy = true)
        val denied = momentsPostAccess(stale, true, MomentsContactRequestsListResult())
        val guest = momentsPostAccess(stale, false, MomentsContactRequestsListResult(isOwner = true, loaded = true))
        for (view in listOf(denied, guest)) {
            assertFalse(view.managePost)
            assertFalse(view.manageRequests)
            assertFalse(view.post.canClaimLegacy)
            assertFalse(view.post.canViewerReadRealContact)
        }
        assertFalse(denied.canWrite)
        assertTrue(guest.canWrite)
    }

    @Test
    fun onlyApprovedApplicantCanSeeCurrentContactAndBlockingRevokesIt() {
        val applicant = post.copy(isOwner = false, canManage = false, viewerRole = "AUTHENTICATED", hasMyContactRequest = true)
        val pending = MomentsContactRequestDto(
            id = "request", postId = post.id, senderUserId = "", senderName = "申请人", message = "核对特征",
            contactInfo = "", status = "PENDING", replyMessage = null, initiatorContact = "只对获批人可见", createdAt = ""
        )
        fun access(status: String) = momentsPostAccess(
            applicant, true, MomentsContactRequestsListResult(requests = listOf(pending.copy(status = status)), loaded = true)
        )
        assertTrue(MomentsPostFilter.SENT.accepts(applicant))
        assertFalse(access("PENDING").post.canViewerReadRealContact)
        assertFalse(access("REJECTED").post.canViewerReadRealContact)
        assertTrue(access("APPROVED").post.canViewerReadRealContact)
        assertFalse(access("APPROVED").managePost)
        assertFalse(access("BLOCKED").post.canViewerReadRealContact)
        assertFalse(access("BLOCKED").canWrite)
    }

    @Test
    fun legacyClaimRequiresServerEligibilityAndVerifiedLegacyPost() {
        val legacy = post.copy(
            isOwner = false, canManage = false, viewerRole = "AUTHENTICATED", isLegacyUnowned = true, canClaimLegacy = true
        )
        val scope = MomentsContactRequestsListResult(isLegacyUnowned = true, loaded = true)
        assertTrue(MomentsPostFilter.LEGACY.accepts(legacy))
        assertFalse(MomentsPostFilter.OWN.accepts(legacy))
        assertTrue(momentsPostAccess(legacy, true, scope).post.canClaimLegacy)
        assertFalse(momentsPostAccess(legacy.copy(canClaimLegacy = false), true, scope).post.canClaimLegacy)
        assertFalse(momentsPostAccess(legacy, true, scope.copy(isLegacyUnowned = false)).post.canClaimLegacy)
        assertFalse(momentsPostAccess(legacy, true, scope.copy(canManage = true)).post.canClaimLegacy)
    }
}
