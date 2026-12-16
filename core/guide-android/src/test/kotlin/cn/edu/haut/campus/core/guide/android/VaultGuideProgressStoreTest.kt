package cn.edu.haut.campus.core.guide.android

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.GuidePersonalRecord
import cn.edu.haut.campus.core.guide.OpportunityTask
import cn.edu.haut.campus.core.guide.MaterialRevision
import cn.edu.haut.campus.core.guide.GuidePersistenceException
import cn.edu.haut.campus.core.guide.GuideProgressCodec
import cn.edu.haut.campus.core.guide.ManualEligibilityOverride
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.OpportunityProgressSnapshot
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class VaultGuideProgressStoreTest {

    @Test
    fun opportunityProgressRoundTripKeepsNewestRevisionAndCleansStaleBlob() = runTest {
        val database = inMemoryDatabase()
        try {
            val store = VaultGuideProgressStore.forDatabase(database)
            val first = snapshot(revision = 1)
            val second = first.copy(
                applicationStatus = OpportunityApplicationStatus.SUBMITTED,
                updatedAt = Instant.parse("2026-11-28T12:30:00Z"),
                revision = 2
            )

            store.saveOpportunityProgress(first)
            store.saveOpportunityProgress(second)
            val loaded = store.loadOpportunityProgress(scope(), first.packId, first.itemId)

            assertEquals(second, loaded)
            assertEquals(1, database.vaultDao().countBlobStore())
        } finally {
            database.close()
        }
    }

    @Test
    fun observeAndDeleteRemainInsideSchoolAccountProfileScope() = runTest {
        val database = inMemoryDatabase()
        try {
            val store = VaultGuideProgressStore.forDatabase(database)
            val own = snapshot(revision = 1)
            val other = snapshot(revision = 1, profileId = "other-profile", accountId = "other-account")
            store.saveOpportunityProgress(own)
            store.saveOpportunityProgress(other)

            assertEquals(listOf(own), store.observeOpportunityProgress(scope()).first())
            assertEquals(2, database.vaultDao().countBlobStore())

            store.deleteOpportunityProgress(scope(), own.packId, own.itemId)
            assertNull(store.loadOpportunityProgress(scope(), own.packId, own.itemId))
            assertEquals(other, store.loadOpportunityProgress(scope("other-profile", "other-account"), other.packId, other.itemId))
            assertEquals(1, database.vaultDao().countBlobStore())
        } finally {
            database.close()
        }
    }

    @Test
    fun staleCrashResidueCannotResurrectClearedOverrideInObserve() = runTest {
        val database = inMemoryDatabase()
        try {
            val store = VaultGuideProgressStore.forDatabase(database)
            val withOverride = snapshot(revision = 1).copy(
                eligibilityOverride = ManualEligibilityOverride(
                    EligibilityState.ELIGIBLE,
                    "旧的学院确认",
                    Instant.parse("2026-11-28T12:10:00Z")
                )
            )
            val cleared = withOverride.copy(
                eligibilityOverride = null,
                updatedAt = Instant.parse("2026-11-28T12:30:00Z"),
                revision = 2
            )
            store.saveOpportunityProgress(withOverride)
            store.saveOpportunityProgress(cleared)

            // 模拟「写新 blob 成功、清理旧 blob 前崩溃」留下的旧 revision 残留。
            val ownerId = VaultGuideProgressStore.ownerId(
                "opportunity",
                scope(),
                withOverride.packId,
                withOverride.itemId
            )
            val owner = EntityRef(EntityType.OPPORTUNITY, ownerId, scope())
            VaultBlobStore(database).put(
                GuideProgressCodec.encodeOpportunityProgress(withOverride).toByteArray(Charsets.UTF_8),
                VaultGuideProgressStore.MIME_TYPE,
                scope(),
                owner
            )
            assertEquals(2, database.vaultDao().countBlobStore())

            val observed = store.observeOpportunityProgress(scope()).first()

            assertEquals(listOf(cleared), observed)
            assertNull(observed.single().eligibilityOverride)
        } finally {
            database.close()
        }
    }

    @Test
    fun staleRevisionWriteIsRejectedInsteadOfOverwritingNewerProgress() = runTest {
        val database = inMemoryDatabase()
        try {
            val store = VaultGuideProgressStore.forDatabase(database)
            store.saveOpportunityProgress(snapshot(revision = 1))

            assertFailsWithSuspend<GuidePersistenceException> {
                store.saveOpportunityProgress(
                    snapshot(revision = 1).copy(updatedAt = Instant.parse("2026-11-28T12:31:00Z"))
                )
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun personalPlanFollowsBaseRevisionScopeAndDeletion() = runTest {
        val database = inMemoryDatabase()
        try {
            val store = VaultGuideProgressStore.forDatabase(database)
            val first = snapshot(1).copy(personal = GuidePersonalRecord(
                title = "示例计划", materialNames = listOf("申请表"), stepNames = emptyMap(), fingerprints = emptyMap(),
                tasks = listOf(OpportunityTask("demo", "登记报名", Instant.parse("2026-12-20T01:00:00Z"), "模拟凭证")),
                versions = mapOf(0 to MaterialRevision("第二版", null))
            ))
            store.saveOpportunityProgress(first)
            val next = first.copy(revision = 2, applicationStatus = OpportunityApplicationStatus.SUBMITTED)
            store.saveOpportunityProgress(next)
            assertEquals(2, database.vaultDao().countBlobStore())
            assertEquals(next, store.loadOpportunityProgress(scope(), first.packId, first.itemId))
            assertEquals(emptyList<OpportunityProgressSnapshot>(), store.observeOpportunityProgress(scope("other")).first())
            store.deleteOpportunityProgress(scope(), first.packId, first.itemId)
            assertEquals(0, database.vaultDao().countBlobStore())
        } finally {
            database.close()
        }
    }

    private fun inMemoryDatabase(): HautDatabase = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(),
        HautDatabase::class.java
    ).build()

    private fun scope(profileId: String = "profile-guide-test", accountId: String = "account-guide-test") = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId(accountId),
        profileId = ProfileId(profileId)
    )

    private fun snapshot(revision: Long, profileId: String = "profile-guide-test", accountId: String = "account-guide-test") =
        OpportunityProgressSnapshot(
            scope = scope(profileId, accountId),
            packId = "haut.opportunities",
            itemId = "demo-opportunity",
            packVersion = "2026.11.28",
            artifactSha256 = "a".repeat(64),
            applicationStatus = OpportunityApplicationStatus.TRACKING,
            createdAt = Instant.parse("2026-11-28T12:00:00Z"),
            updatedAt = Instant.parse("2026-11-28T12:00:00Z"),
            revision = revision
        )

    private suspend inline fun <reified T : Throwable> assertFailsWithSuspend(block: suspend () -> Unit): T {
        try {
            block()
        } catch (error: Throwable) {
            if (error is T) return error
            throw error
        }
        fail("预期抛出 " + T::class.simpleName)
        throw AssertionError("unreachable")
    }
}
