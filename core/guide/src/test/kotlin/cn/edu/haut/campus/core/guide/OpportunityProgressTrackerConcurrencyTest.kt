package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 并发写回归：不同字段的 read-modify-write 不得互相覆盖。 */
class OpportunityProgressTrackerConcurrencyTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC)
    private val item = GuideTestFixtures.opportunity()
    private val pack = GuideTestFixtures.guidePackage(DisDatapackKind.OPPORTUNITY_CATALOG, listOf(item))

    @Test
    fun concurrentFactAndMaterialWritesAreSerializedWithoutLostUpdate() = runTest {
        val backing = InMemoryGuideProgressStore()
        val store = SlowOpportunitySaveStore(backing)
        val tracker = OpportunityProgressTracker(store, clock)
        tracker.track(GuideTestFixtures.scope, pack, item.id)

        val factWrite = async(start = CoroutineStart.UNDISPATCHED) {
            tracker.recordFact(
                GuideTestFixtures.scope,
                pack,
                item.id,
                "enrolled",
                RequirementSatisfaction.SATISFIED,
                RequirementFactSource.COMPUTED
            )
        }
        val materialWrite = async(start = CoroutineStart.UNDISPATCHED) {
            tracker.setMaterialCompleted(GuideTestFixtures.scope, pack, item.id, 0, true)
        }
        factWrite.await()
        materialWrite.await()

        val saved = backing.loadOpportunityProgress(GuideTestFixtures.scope, pack.packId, item.id)!!
        assertTrue(saved.facts.containsKey("enrolled"))
        assertTrue(saved.completedMaterials.containsKey(0))
        assertEquals(3L, saved.revision)
    }

    private class SlowOpportunitySaveStore(
        private val delegate: InMemoryGuideProgressStore
    ) : GuideProgressStore by delegate {
        override suspend fun saveOpportunityProgress(snapshot: OpportunityProgressSnapshot) {
            delay(25)
            delegate.saveOpportunityProgress(snapshot)
        }
    }
}
