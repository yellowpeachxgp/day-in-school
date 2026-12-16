package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpportunityArchiveTest {
    private val scope = GuideTestFixtures.scope
    private val item = GuideTestFixtures.opportunity()
    private val pack = GuideTestFixtures.guidePackage(DisDatapackKind.OPPORTUNITY_CATALOG, listOf(item))
    private val updated = pack.copy(artifactSha256 = "b".repeat(64))
    private val store = InMemoryGuideProgressStore()
    private val tracker = OpportunityProgressTracker(store, Clock.fixed(Instant.parse("2026-11-28T04:00:00Z"), ZoneOffset.UTC))

    @Test
    fun sameRequirementIdsKeepOnlyPersonalEvidenceInReadOnlyHistory() = runTest {
        tracker.track(scope, pack, item.id)
        tracker.recordFact(scope, pack, item.id, "mentor", RequirementSatisfaction.SATISFIED,
            RequirementFactSource.USER_ATTESTATION, "旧版合成证书")
        tracker.recordFact(scope, pack, item.id, "enrolled", RequirementSatisfaction.SATISFIED,
            RequirementFactSource.COMPUTED, "仅旧版计算结果")
        tracker.confirmMaterial(scope, pack, item.id, 0, MaterialRevision("旧版材料", null))
        val old = tracker.setOverride(scope, pack, item.id, EligibilityState.ELIGIBLE, "旧版修正依据").snapshot

        tracker.reconfirm(scope, updated, item.id, old.revision)
        val current = requireNotNull(tracker.load(scope, updated, item.id))
        assertEquals(EligibilityState.NEEDS_VERIFICATION, current.assessment.effectiveState)
        assertEquals(listOf("enrolled", "mentor"), current.assessment.missingRequirementIds)
        assertTrue(current.snapshot.facts.isEmpty())
        assertNull(current.snapshot.eligibilityOverride)
        assertTrue(current.snapshot.personal!!.versions.isEmpty())
        assertTrue(current.materials.none { it.effectivelyCompleted })

        val entry = current.snapshot.archives.single()
        val history = entry.description(ZoneOffset.UTC)
        assertTrue("旧版合成证书" in history && "旧版修正依据" in history && "旧版材料" in history)
        assertFalse("仅旧版计算结果" in entry.encode())
        assertEquals(entry, OpportunityArchive.decode(entry.encode()))
        assertFalse("旧版合成证书" in GuideProgressCodec.encodeOpportunityProgress(current.snapshot))
        assertFalse(entry.belongsTo(old))
        assertTrue(runCatching { current.snapshot.copy(scope = scope.copy(profileId = ProfileId("another"))) }.isFailure)
        assertTrue(runCatching { current.snapshot.copy(itemId = "another") }.isFailure)
        assertTrue(runCatching { OpportunityArchive.decode(entry.encode().replace("旧版合成证书", "改写依据")) }.isFailure)
    }

    @Test
    fun legacyEvidenceRemainsReadableWhenRequirementIsRemoved() = runTest {
        tracker.track(scope, pack, item.id)
        val old = tracker.recordFact(scope, pack, item.id, "mentor", RequirementSatisfaction.UNKNOWN,
            RequirementFactSource.USER_ATTESTATION, "待核对的合成证书").snapshot
        val legacy = GuideProgressCodec.decodeOpportunityProgress(GuideProgressCodec.encodeOpportunityProgress(old))
        assertNull(legacy.personal)
        store.saveOpportunityProgress(legacy)
        val changed = updated.copy(items = listOf(item.copy(requirements = item.requirements.take(1))))
        tracker.reconfirm(scope, changed, item.id, legacy.revision)
        val current = requireNotNull(tracker.load(scope, changed, item.id))
        val recovered = OpportunityArchive.decode(current.snapshot.archives.single().encode())
        assertTrue("待核对的合成证书" in recovered.description(ZoneOffset.UTC))
        assertTrue(current.snapshot.facts.isEmpty())
        assertEquals(EligibilityState.NEEDS_VERIFICATION, current.assessment.effectiveState)
    }

    @Test
    fun repeatedChangesPreserveIndependentVersionsAndRejectStaleConfirmation() = runTest {
        val start = tracker.track(scope, pack, item.id).snapshot
        val first = tracker.recordFact(scope, pack, item.id, "mentor", RequirementSatisfaction.SATISFIED,
            RequirementFactSource.USER_ATTESTATION, "第一份证书").snapshot
        val stale = runCatching { tracker.reconfirm(scope, updated, item.id, start.revision) }
        assertTrue(stale.exceptionOrNull() is GuideOperationException)
        assertEquals(first, tracker.load(scope, pack, item.id)?.snapshot)
        tracker.reconfirm(scope, updated, item.id, first.revision)
        val second = tracker.recordFact(scope, updated, item.id, "mentor", RequirementSatisfaction.NOT_SATISFIED,
            RequirementFactSource.USER_ATTESTATION, "第二份证书").snapshot
        val latest = updated.copy(version = "2026.12.2")
        tracker.reconfirm(scope, latest, item.id, second.revision)
        val state = requireNotNull(tracker.load(scope, latest, item.id))
        val history = state.snapshot.archives
        assertEquals(listOf(first.revision, second.revision), history.map { it.revision })
        assertTrue("第一份证书" in history.first().description(ZoneOffset.UTC))
        assertTrue("第二份证书" in history.last().description(ZoneOffset.UTC))
        assertFalse("第一份证书" in history.last().encode())
        assertTrue(state.snapshot.facts.isEmpty())
        assertEquals(EligibilityState.NEEDS_VERIFICATION, state.assessment.effectiveState)
    }
}
