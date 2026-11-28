package cn.edu.haut.campus.core.guide.android

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.OpportunityProgressSnapshot
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
