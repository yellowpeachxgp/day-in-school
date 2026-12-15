package cn.edu.haut.campus.feature.settings.moments.state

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
}
