package cn.edu.haut.campus.core.community

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GroupMembershipPortTest {
    @get:Rule val files = TemporaryFolder()

    @Test
    fun twoProfilesInviteJoinManageAndLeaveThroughTypedPorts() = runTest {
        for (type in listOf("study", "dorm")) {
            val directory = files.newFolder(type)
            val inviter = communityTestCacheIdentity()
            val joiner = communityTestCacheIdentity("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb")
            var signedIn = inviter
            val owner = member(inviter.cloudUserId, ownerId, "OWNER", "合成群主")
            val guest = member(joiner.cloudUserId, guestId, "MEMBER", "合成成员")
            val admin = guest.replace("\"MEMBER\"", "\"ADMIN\"")
            val newOwner = guest.replace("\"MEMBER\"", "\"OWNER\"")
            val inviterTransport = RecordingCommunityTransport(
                response("[$owner,$guest]"),
                response("""{"group_id":"$groupId","school_id":"haut","code":"$inviteCode","expires_at":"$expiry","max_uses":2}""", 201),
                response(admin),
                response(newOwner),
                response("""{"group_id":"$groupId","member_id":"$ownerId","ended":true,"sharing_level":"NONE"}"""),
            )
            val joinerTransport = RecordingCommunityTransport(
                response("[]"),
                response(guest, 201),
                response("""{"group_id":"$groupId","school_id":"haut","name":"合成群组","type":"$type","status":"ACTIVE"}"""),
                response("[$owner,$guest]"),
                response("[]"),
                networkFailure(),
                networkFailure(),
            )
            val scope = communityTestScope()
            val inviterClient = CommunityClientFactory.createFileBacked(
                directory, "https://cloud.example.test", scope,
                { CommunitySessionSnapshot("synthetic-owner", signedIn) },
                CommunityFeatureGate.ENABLED, inviterTransport,
            ).client
            val joinerClient = CommunityClientFactory.createFileBacked(
                directory, "https://cloud.example.test",
                scope.copy(accountId = AccountId("joiner"), profileId = ProfileId("joiner")),
                { CommunitySessionSnapshot("synthetic-joiner", joiner) },
                CommunityFeatureGate.ENABLED, joinerTransport,
            ).client
            val ownerPort = inviterClient.groupMembership(inviter) { signedIn == inviter }
            val memberPort = joinerClient.groupMembership(joiner) { true }
            val roster = ownerPort.roster(groupId).value()
            assertEquals(GroupMemberRole.OWNER, roster.ownRole)
            assertTrue(roster.canInvite)
            assertTrue(GroupMemberRole.OWNER in roster.rolesFor(roster.members.single { !it.isSelf }))

            assertEquals(2, ownerPort.invite(groupId, expiry, 2, "group-test-001").value().maxUses)
            assertTrue(joinerClient.listGroups("haut") is CommunityResult.Success)
            assertEquals(groupId, memberPort.join(inviteCode, "group-test-002").value())
            assertEquals(type, memberPort.joinedGroup(groupId).value().type)
            assertFalse(memberPort.roster(groupId).value().canInvite)
            assertTrue(ownerPort.changeRole(groupId, guestId, GroupMemberRole.ADMIN, "group-test-003") is CommunityResult.Success)
            assertTrue(ownerPort.changeRole(groupId, guestId, GroupMemberRole.OWNER, "group-test-004") is CommunityResult.Success)
            assertTrue(joinerClient.listGroups("haut") is CommunityResult.Success)
            assertTrue(ownerPort.remove(groupId, ownerId, "group-test-005") is CommunityResult.Success)

            // 离组只影响发起者的/Profile，另一个合成身份仍可读取其群组元数据快照。
            val memberOffline = joinerClient.listGroups("haut") as CommunityResult.Success
            assertEquals(Staleness.STALE, memberOffline.staleness)
            assertTrue(memberPort.roster(groupId) is CommunityResult.Failure)
            assertTrue(directory.walkTopDown().filter { it.isFile }.none { file ->
                val stored = file.readText()
                stored.contains("合成成员") || stored.contains(inviteCode)
            })

            signedIn = joiner
            assertEquals(CommunityResult.AuthenticationRequired, ownerPort.remove(groupId, ownerId, "group-test-006"))
            assertEquals(5, inviterTransport.requests.size)
            val invitePayload = Json.parse(requireNotNull(inviterTransport.requests[1].body)).asObjOrNull!!
            assertEquals(expiry.toString(), invitePayload.str("expires_at"))
            assertEquals(2, invitePayload.obj("max_uses")?.intOrNull())
            assertEquals(setOf("role"), Json.parse(inviterTransport.requests[3].body!!).asObjOrNull!!.fields.keys)
            assertTrue(inviterTransport.requests.last().url.endsWith("/members/$ownerId"))
        }
    }

    @Test
    fun draftsUseCloudExpiryLimitsAndSchoolErrorsWithoutDisplayingRawPayload() = runTest {
        val identity = communityTestCacheIdentity()
        val transport = RecordingCommunityTransport(
            jsonResponse(errorBody("GROUP_INVITE_EXPIRED", false), 410),
            jsonResponse(errorBody("GROUP_INVITE_EXHAUSTED", false), 409),
            jsonResponse(errorBody("SCHOOL_SCOPE_MISMATCH", false), 403),
            jsonResponse(errorBody("GROUP_LAST_OWNER_REQUIRED", false), 409),
        )
        val port = CommunityClient(
            "https://cloud.example.test", communityTestScope(),
            { CommunitySessionSnapshot("synthetic-session", identity) },
            CommunityFeatureGate.ENABLED, transport = transport,
        ).groupMembership(identity) { true }
        assertTrue(groupMembershipMessage(port.join(inviteCode, "group-test-101")).contains("已过期"))
        assertTrue(groupMembershipMessage(port.join(inviteCode, "group-test-102")).contains("次数上限"))
        assertTrue(groupMembershipMessage(port.join(inviteCode, "group-test-103")).contains("同一学校"))
        assertTrue(groupMembershipMessage(port.remove(groupId, ownerId, "group-test-104")).contains("先转让"))
        assertEquals(4, transport.requests.size)
    }

    @Test
    fun managementRosterFindsSelfAfterFirstPageAndRejectsForeignSchool() = runTest {
        val identity = communityTestCacheIdentity()
        val other = communityTestCacheIdentity("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb")
        val first = member(other.cloudUserId, guestId, "MEMBER", "合成成员")
        val self = member(identity.cloudUserId, ownerId, "OWNER", "合成群主")
        val next = successBody("[$first]").replace("\"api_version\":\"v1\"", "\"api_version\":\"v1\",\"next_cursor\":\"next-page\"")
        val transport = RecordingCommunityTransport(
            jsonResponse(next),
            response("[$self]"),
            response("[$self]".replace("\"haut\"", "\"foreign-school\"")),
        )
        val port = CommunityClient(
            "https://cloud.example.test", communityTestScope(),
            { CommunitySessionSnapshot("synthetic-session", identity) },
            CommunityFeatureGate.ENABLED, transport = transport,
        ).groupMembership(identity) { true }
        assertEquals(GroupMemberRole.OWNER, port.roster(groupId).value().ownRole)
        assertTrue(transport.requests[1].url.contains("cursor=next-page"))
        assertTrue(port.roster(groupId) is CommunityResult.Failure)
    }

    private fun member(userId: String, id: String, role: String, label: String): String =
        """{"group_id":"$groupId","school_id":"haut","member_id":"$id","role":"$role","cloud_user_id":"$userId","display_name":"$label","status":"ACTIVE"}"""

    private fun response(body: String, status: Int = 200) = jsonResponse(successBody(body), status)

    private fun <T> CommunityResult<T>.value(): T = (this as CommunityResult.Success).value

    private companion object {
        const val groupId = "11111111-1111-4111-8111-111111111111"
        const val ownerId = "22222222-2222-4222-8222-222222222222"
        const val guestId = "33333333-3333-4333-8333-333333333333"
        const val inviteCode = "Synthetic_84g9xQ"
        val expiry: Instant = Instant.parse("2027-01-01T12:00:00Z")
    }
}
