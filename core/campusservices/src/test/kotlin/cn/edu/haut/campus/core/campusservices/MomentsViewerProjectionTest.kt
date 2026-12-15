package cn.edu.haut.campus.core.campusservices

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentsViewerProjectionTest {
    private val cloud = CampusCloudOidcHelper

    @Test
    fun emptyPostListStaysEmptyAfterLastDeletion() {
        val empty = requireNotNull(cloud.parseMomentsSnapshotJsonString("""{"posts":[]}"""))
        assertTrue(empty.posts.isEmpty())
        val stored = cloud.encodeMomentsSnapshotJsonString(empty)
        assertTrue(requireNotNull(cloud.parseMomentsSnapshotJsonString(stored)).posts.isEmpty())
    }

    @Test
    fun managementNeedsReceiptForSamePostAndRequestedState() {
        val deleted = JSONObject("""{"ok":true,"data":{"deleted_id":"a"}}""")
        val resolved = JSONObject("""{"ok":true,"data":{"id":"a","status":"RESOLVED"}}""")
        assertTrue(cloud.matchesMomentsReceipt(deleted, "a", "DELETE"))
        assertFalse(cloud.matchesMomentsReceipt(deleted, "b", "DELETE"))
        assertFalse(cloud.matchesMomentsReceipt(resolved, "a", "DELETE"))
        assertTrue(cloud.matchesMomentsReceipt(resolved, "a", "RESOLVE"))
        assertFalse(cloud.matchesMomentsReceipt(resolved, "a", "REOPEN"))
        assertFalse(cloud.matchesMomentsReceipt(resolved.put("ok", false), "a", "RESOLVE"))
    }

    @Test
    fun deniedAndWrongPostAreDistinctFromEmptyAndNeverReturnPrivateEvidence() {
        fun parse(body: String) = cloud.parseContactRequests("a", JSONObject(body))
        val empty = parse("""{"ok":true,"data":{"post_id":"a","requests":[]}}""")
        assertTrue(empty.loaded)
        assertTrue(empty.requests.isEmpty())
        assertFalse(parse("""{"ok":false,"code":"FORBIDDEN"}""").loaded)
        assertFalse(parse("""{"ok":true,"data":{"post_id":"b","requests":[]}}""").loaded)
        val wrong = parse(
            """{"ok":true,"data":{"post_id":"a","is_owner":true,"requests":[
                {"id":"item","post_id":"b","status":"PENDING","message":"另一帖的线索"}]}}"""
        )
        assertFalse(wrong.loaded)
        assertFalse(wrong.canManage)
        assertTrue(wrong.requests.isEmpty())
    }

    @Test
    fun postModerationDoesNotGrantManagementOfOtherOwnersClues() {
        val data = JSONObject("""{"post_id":"a","can_manage":true,"requests":[]}""")
        val root = JSONObject().put("ok", true).put("data", data)
        assertFalse(cloud.parseContactRequests("a", root).canManage)
        data.put("is_legacy_unowned", true)
        assertTrue(cloud.parseContactRequests("a", root).canManage)
        data.put("is_legacy_unowned", false).put("is_owner", true)
        assertTrue(cloud.parseContactRequests("a", root).isOwner)
    }

    @Test
    fun switchingViewersScrubsApprovedAndMatchedContacts() {
        val snap = requireNotNull(cloud.parseMomentsSnapshotJsonString(
            """{"posts":[{"id":"a","title":"钥匙","contact_visibility":"ON_REQUEST",
                "contact":"仅获批可见","has_my_contact_request":true,"my_contact_request_status":"APPROVED",
                "matched_clues":[{"id":"b","title":"钥匙","contact":"另一条线索"}]}]}"""
        ))
        val post = cloud.sanitizeMomentsSnapshotForViewerReset(snap).posts.single()
        assertFalse(post.canViewerReadRealContact)
        assertFalse(post.hasMyContactRequest)
        assertEquals("", post.matchedClues.single().contact)
    }
}
