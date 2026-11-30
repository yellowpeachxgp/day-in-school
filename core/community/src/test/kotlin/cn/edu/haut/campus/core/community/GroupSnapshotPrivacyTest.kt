package cn.edu.haut.campus.core.community

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GroupSnapshotPrivacyTest {
    @get:Rule val files = TemporaryFolder()

    @Test
    fun onlineListAndDetailKeepTheirContractWhileTwoProfilesPersistOnlyOfflineMetadata() = runTest {
        for (profile in listOf(owner, guest)) {
            val other = if (profile == owner) guest else owner
            val record = group(profile, other)
            val list = listResponse(record)
            val detail = successBody(record)
            val online = assembly(profile, jsonResponse(list), jsonResponse(detail), jsonResponse(successBody(members(other))))

            assertEquals(Json.parse(list), online.client.listGroups("haut").snapshot().value.raw)
            assertEquals(Json.parse(detail), online.client.getGroup(groupId).snapshot().value.raw)
            assertEquals(Json.parse(members(other)), online.client.listGroupMembers(groupId).snapshot().value.data)
            assertPrivacy(profile, expectedCount = 2)

            val offline = assembly(profile, networkFailure(), networkFailure(), networkFailure())
            assertOfflineGroup(offline.client.listGroups("haut"), profile, isList = true)
            assertOfflineGroup(offline.client.getGroup(groupId), profile, isList = false)
            assertTrue(offline.client.listGroupMembers(groupId) is CommunityResult.Failure)
        }
    }

    @Test
    fun firstOfflineReadAtomicallyProjectsBothLegacyPathsAndLeavesTheOtherProfileUntouched() = runTest {
        val memberFiles = writeLegacyPair(guest, owner)
        val ownerFiles = writeLegacyPair(owner, guest)
        val ownerBytes = ownerFiles.map { it.readText() }
        val interruptedWrite = memberFiles.first().resolveSibling("write-interrupted.tmp")
        interruptedWrite.writeText(memberFiles.first().readText())
        val memberClient = assembly(guest, networkFailure(), networkFailure()).client

        val cachedList = memberClient.listGroups("haut")
        assertOfflineGroup(cachedList, guest, isList = true)
        assertEquals(legacyTime, cachedList.snapshot().cachedAtEpochMillis)
        assertPrivacy(guest, expectedCount = 2)
        assertFalse(interruptedWrite.exists())
        assertEquals(ownerBytes, ownerFiles.map { it.readText() })
        assertOfflineGroup(memberClient.getGroup(groupId), guest, isList = false)

        val ownerClient = assembly(owner, networkFailure(), networkFailure()).client
        assertOfflineGroup(ownerClient.getGroup(groupId), owner, isList = false)
        assertOfflineGroup(ownerClient.listGroups("haut"), owner, isList = true)
        assertPrivacy(owner, expectedCount = 2)
    }

    @Test
    fun leavingClearsLegacySnapshotsAndWipingTheOtherProfileRetiresOldWriters() = runTest {
        writeLegacyPair(guest, owner)
        writeLegacyPair(owner, guest)
        val leaving = assembly(guest, jsonResponse(successBody(
            """{"group_id":"$groupId","member_id":"$memberId","ended":true,"sharing_level":"NONE"}""",
        )), networkFailure(), networkFailure())
        val other = assembly(owner, networkFailure(), networkFailure())

        assertTrue(leaving.client.groupMembership(guest.identity) { true }
            .remove(groupId, memberId, "group-leave-privacy") is CommunityResult.Success)
        assertPrivacy(guest, expectedCount = 0)
        assertTrue(leaving.client.listGroups("haut") is CommunityResult.Failure)
        assertTrue(leaving.client.getGroup(groupId) is CommunityResult.Failure)
        assertOfflineGroup(other.client.listGroups("haut"), owner, isList = true)
        assertPrivacy(owner, expectedCount = 2)

        other.cacheStore.wipe()
        assertFalse(root(owner).exists())
        other.cacheStore.write(listKey(owner), envelopeFromBody(listResponse(group(owner, guest))), legacyTime)
        assertFalse(root(owner).exists())
    }

    @Test
    fun failedLeaveAndWipeSealResidualLegacyFilesBeforeAnotherInstanceCanReadThem() = runTest {
        for (wipe in listOf(false, true)) {
            val profile = if (wipe) owner else guest
            val other = if (wipe) guest else owner
            writeLegacyPair(profile, other)
            val failingStore = FileCommunityCacheStore(
                rootDir = root(profile).toPath(),
                maxEntries = 128,
                maxBytes = 2L * 1024L * 1024L,
                maxEntryBytes = 512 * 1024,
                deleteTreeImpl = { throw IOException("合成档案擦除失败") },
                deleteResponseFileImpl = { throw IOException("合成群组文件删除失败") },
            )
            val transport = RecordingCommunityTransport()
            val client = CommunityClient(
                baseUrl, profile.scope, { profile.session() }, CommunityFeatureGate.ENABLED, failingStore, transport,
            )
            if (wipe) {
                assertTrue(runCatching { failingStore.wipe() }.exceptionOrNull() is IOException)
            } else {
                val result = client.groupMembership(profile.identity) { true }.remove(groupId, memberId, "group-leave-privacy")
                assertEquals("CACHE_INVALIDATION_FAILED", (result as CommunityResult.Failure).error.code)
                assertTrue(transport.requests.isEmpty())
            }
            assertPrivacy(profile, expectedCount = 2)
            assertTrue(root(profile).resolve(".invalidation-poisoned").exists())
            val reopened = assembly(profile, networkFailure(), networkFailure())
            assertTrue(reopened.client.listGroups("haut") is CommunityResult.Failure)
            assertTrue(reopened.client.getGroup(groupId) is CommunityResult.Failure)
        }
    }

    private fun assertOfflineGroup(result: CommunityResult<CommunityEnvelope>, profile: Profile, isList: Boolean) {
        val cached = result.snapshot()
        assertEquals(Staleness.STALE, cached.staleness)
        val data = cached.value.data
        val fields = requireNotNull(if (isList) data?.asArrOrNull?.items?.single()?.asObjOrNull else data?.asObjOrNull)
        assertEquals(setOf("group_id", "school_id", "name", "type", "status", "member_count", "my_role"), fields.fields.keys)
        assertEquals("合成协作组", fields.str("name"))
        assertEquals("study", fields.str("type"))
        assertEquals(profile.role, fields.str("my_role"))
        assertEquals(2, fields.obj("member_count")?.intOrNull())
        if (isList) assertEquals(groupId, cached.value.meta.str("next_cursor"))
    }

    private fun assertPrivacy(profile: Profile, expectedCount: Int) {
        val directory = root(profile).resolve("responses")
        val responses = directory.listFiles().orEmpty()
        assertEquals(expectedCount, responses.size)
        for (file in responses) {
            val text = file.readText()
            assertFalse("不应写入创建者、成员或邀请码字段", forbidden.any(text::contains))
            val persisted = Json.parse(text).asObjOrNull!!
            assertEquals(2, persisted.obj("schema_version")?.intOrNull())
        }
    }

    private fun writeLegacyPair(profile: Profile, other: Profile): List<File> {
        val data = group(profile, other)
        val directory = root(profile).resolve("responses").apply { mkdirs() }
        return listOf(listKey(profile) to listResponse(data), detailKey(profile) to successBody(data)).map { (key, raw) ->
            directory.resolve(key.storageId + ".json").apply {
                writeText(Json.canonical(jsonObjectOf(
                    "schema_version" to JsonValue.Num("1"),
                    "operation_id" to JsonValue.Str(key.operationId),
                    "path" to JsonValue.Str(key.resolvedPath),
                    "key_sha256" to JsonValue.Str(key.storageId),
                    "cached_at_epoch_ms" to JsonValue.Num(legacyTime.toString()),
                    "envelope" to Json.parse(raw),
                )))
            }
        }
    }

    private fun assembly(profile: Profile, vararg actions: CommunityTransportAction) =
        CommunityClientFactory.createFileBacked(
            files.root, baseUrl, profile.scope, { profile.session() },
            CommunityFeatureGate.ENABLED, RecordingCommunityTransport(*actions),
        )

    private fun root(profile: Profile) = CommunityCacheDirectories.rootForProfile(files.root, profile.scope.profileId.value)
    private fun listKey(profile: Profile) = communityListGroupsCacheKey(profile.identity)
    private fun detailKey(profile: Profile) = CommunityCacheKey(profile.identity, baseUrl, "getGroup", "/api/v1/groups/$groupId")

    private fun listResponse(record: String) = successBody("[$record]")
        .replace("\"api_version\":\"v1\"", "\"api_version\":\"v1\",\"next_cursor\":\"$groupId\",\"invite_code\":\"$inviteCode\"")

    private fun group(profile: Profile, other: Profile) =
        """{"group_id":"$groupId","school_id":"haut","name":"合成协作组","type":"study","status":"ACTIVE","member_count":2,"my_role":"${profile.role}","created_by":"${owner.identity.cloudUserId}","members":${members(other)},"invite":{"code":"$inviteCode"}}"""

    private fun members(profile: Profile) =
        """[{"member_id":"$memberId","group_id":"$groupId","school_id":"haut","cloud_user_id":"${profile.identity.cloudUserId}","display_name":"合成他人资料","role":"${profile.role}","sharing_level":"BUSY_ONLY","status":"ACTIVE"}]"""

    private fun CommunityResult<CommunityEnvelope>.snapshot() = this as CommunityResult.Success<CommunityEnvelope>

    private class Profile(label: String, cloudId: String, val role: String) {
        val identity = communityTestCacheIdentity(cloudId)
        val scope: SchoolAccountScope = communityTestScope().copy(accountId = AccountId(label), profileId = ProfileId(label))
        fun session() = CommunitySessionSnapshot("合成会话", identity)
    }

    private val owner = Profile("owner-profile", "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", "OWNER")
    private val guest = Profile("guest-profile", "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb", "MEMBER")
    private val forbidden = listOf(
        owner.identity.cloudUserId, guest.identity.cloudUserId, "created_by", "\"members\"", "\"member_id\"",
        "\"cloud_user_id\"", "合成他人资料", "sharing_level", "invite_code", inviteCode,
    )

    private companion object {
        const val baseUrl = "https://cloud.example.test"
        const val groupId = "cccccccc-cccc-4ccc-8ccc-cccccccccccc"
        const val memberId = "dddddddd-dddd-4ddd-8ddd-dddddddddddd"
        const val inviteCode = "SyntheticGroup84g9"
        const val legacyTime = 17L
    }
}
