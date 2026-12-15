package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.campusgraph.IndoorGraphDatapackDecoder
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import java.io.File
import java.nio.file.Files
import java.time.ZoneOffset
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FacilityRadarModelsTest {
    private val baseStatus = FacilityPlaceStatus(
        placeRef = "haut/lianhuajie/facility/washer-1",
        schoolId = "haut",
        campusId = "lianhuajie",
        placeType = "facility",
        metric = FacilityStatusMetric.OPERATION,
        effectiveState = FacilityEffectiveState.WORKING,
        divergentStates = emptyList(),
        activeReportCount = 2,
        reporterCount = 2,
        latestReportedAt = Instant.parse("2026-11-28T10:00:00Z"),
        expiresAt = Instant.parse("2026-11-29T10:00:00Z"),
        ttlSeconds = FacilityStatusMetric.OPERATION.ttlSeconds,
        aggregationRevision = 7L,
        aggregationAlgorithm = "LATEST_PER_REPORTER_ANY_DIVERGENCE_CONTESTED_V1",
        unknownReason = null,
        provenanceKind = FacilityStatusProvenanceKind.USER_REPORTED,
        provenanceFreshness = FacilityStatusFreshness.FRESH,
        provenanceSourceCount = 2,
        provenanceLatestReportedAt = Instant.parse("2026-11-28T10:00:00Z"),
    )

    @Test
    fun ttlExpiryProjectsCurrentTruthToUnknownWithoutForgingNewAggregation() {
        val expired = baseStatus.projectedAt(Instant.parse("2026-11-29T10:00:00Z"))
        assertEquals(FacilityEffectiveState.UNKNOWN, expired.effectiveState)
        assertEquals(FacilityUnknownReason.ALL_EXPIRED, expired.unknownReason)
        assertEquals(FacilityStatusFreshness.UNKNOWN, expired.provenanceFreshness)
        assertEquals(0, expired.activeReportCount)
        assertEquals(0, expired.reporterCount)
        assertTrue(expired.divergentStates.isEmpty())
        assertEquals(7L, expired.aggregationRevision)
        assertFalse(expired.officialRealtimeStatus)
    }

    @Test
    fun contestedMustKeepAtLeastTwoSimultaneousStates() {
        assertThrows(IllegalArgumentException::class.java) {
            baseStatus.copy(
                effectiveState = FacilityEffectiveState.CONTESTED,
                divergentStates = listOf(
                    FacilityStatusDivergence(FacilityObservationState.WORKING, 1, 1, Instant.parse("2026-11-28T09:00:00Z")),
                ),
            )
        }
        val contested = baseStatus.copy(
            metric = FacilityStatusMetric.OCCUPANCY,
            ttlSeconds = FacilityStatusMetric.OCCUPANCY.ttlSeconds,
            effectiveState = FacilityEffectiveState.CONTESTED,
            divergentStates = listOf(
                FacilityStatusDivergence(FacilityObservationState.QUIET, 1, 1, Instant.parse("2026-11-28T09:00:00Z")),
                FacilityStatusDivergence(FacilityObservationState.CROWDED, 2, 2, Instant.parse("2026-11-28T09:10:00Z")),
            ),
        )
        assertEquals(2, contested.divergentStates.size)
    }

    @Test
    fun contestedProjectionUsesEachDivergenceOwnTtl() {
        val contested = baseStatus.copy(
            metric = FacilityStatusMetric.OCCUPANCY,
            ttlSeconds = FacilityStatusMetric.OCCUPANCY.ttlSeconds,
            effectiveState = FacilityEffectiveState.CONTESTED,
            divergentStates = listOf(
                FacilityStatusDivergence(FacilityObservationState.QUIET, 1, 1, Instant.parse("2026-11-28T09:00:00Z")),
                FacilityStatusDivergence(FacilityObservationState.CROWDED, 2, 2, Instant.parse("2026-11-28T10:00:00Z")),
            ),
            activeReportCount = 3,
            reporterCount = 3,
            expiresAt = Instant.parse("2026-11-28T10:30:00Z"),
        )
        val afterQuietExpired = contested.projectedAt(Instant.parse("2026-11-28T09:30:00Z"))
        assertEquals(FacilityEffectiveState.CROWDED, afterQuietExpired.effectiveState)
        assertTrue(afterQuietExpired.divergentStates.isEmpty())
        // 计数不得被客户端重算成“当前精确值”；只能作为云端聚合快照峰值保留并由 UI 显式标注。
        assertEquals(3, afterQuietExpired.activeReportCount)
        assertEquals(3, afterQuietExpired.reporterCount)
        assertEquals(Instant.parse("2026-11-28T10:30:00Z"), afterQuietExpired.expiresAt)

        val allExpired = contested.projectedAt(Instant.parse("2026-11-28T10:30:00Z"))
        assertEquals(FacilityEffectiveState.UNKNOWN, allExpired.effectiveState)
        assertEquals(FacilityUnknownReason.ALL_EXPIRED, allExpired.unknownReason)
    }

    @Test
    fun unknownWithoutExplicitReasonFailsClosed() {
        assertThrows(IllegalArgumentException::class.java) {
            baseStatus.copy(effectiveState = FacilityEffectiveState.UNKNOWN, unknownReason = null)
        }
    }

    @Test
    fun officialRealtimeClaimIsImpossibleInV1() {
        assertThrows(IllegalArgumentException::class.java) {
            baseStatus.copy(officialRealtimeStatus = true)
        }
    }

    @Test
    fun correctionMustAppendLinkAndObservationMustNotRewriteHistory() {
        val correction = FacilityPlaceReport(
            reportId = "3fa85f64-5717-4562-b3fc-2c963f66afa6",
            placeRef = "haut/lianhuajie/facility/washer-1",
            schoolId = "haut",
            campusId = "lianhuajie",
            placeType = "facility",
            metric = FacilityStatusMetric.OPERATION,
            state = FacilityObservationState.OUT_OF_SERVICE,
            observedAt = Instant.parse("2026-11-28T11:00:00Z"),
            reportedAt = Instant.parse("2026-11-28T11:01:00Z"),
            expiresAt = Instant.parse("2026-11-29T11:00:00Z"),
            ttlSeconds = FacilityStatusMetric.OPERATION.ttlSeconds,
            reportKind = FacilityReportKind.CORRECTION,
            correctsReportId = "0f7b8b5c-6de9-4f5d-a94f-f27dff5d1111",
            correctedByReportIds = emptyList(),
            reporterAlias = "校园同学A",
            isOwnReport = true,
            note = "机器显示故障",
            moderationState = FacilityModerationState.VISIBLE,
            aggregationEligible = true,
        )
        assertEquals("0f7b8b5c-6de9-4f5d-a94f-f27dff5d1111", correction.correctsReportId)
        assertThrows(IllegalArgumentException::class.java) {
            correction.copy(reportKind = FacilityReportKind.OBSERVATION)
        }
        assertThrows(IllegalArgumentException::class.java) {
            correction.copy(correctsReportId = null)
        }
    }

    @Test
    fun freshRepairIsClaimedOnceAcrossRestartAndNeverCrossesCloudUsersOrSubscriptions() = runTest {
        val root = Files.createTempDirectory("facility-recovery").toFile()
        val scope = SchoolAccountScope(SchoolId("haut"), AccountId("local"), ProfileId("profile"), CampusId("lianhuajie"))
        val now = Instant.parse("2026-11-28T11:00:00Z")
        val subscription = FacilityStatusSubscription(
            "sub", "haut", baseStatus.placeRef, setOf(FacilityStatusMetric.OPERATION), "IN_APP_NOTIFICATION",
            "ACTIVE", now.minusSeconds(300), now.minusSeconds(300), null
        )
        fun journal(identity: String = "first") = FacilityRecoveryJournal(root, scope, identity)
        val fault = baseStatus.copy(effectiveState = FacilityEffectiveState.OUT_OF_SERVICE)
        val restored = baseStatus.copy(aggregationRevision = 8L, latestReportedAt = now)
        val subscriptions = listOf(subscription, subscription.copy(subscriptionId = "other"))
        try {
            assertTrue(journal().reconcile(subscriptions, listOf(fault), now).isEmpty())
            assertTrue(journal("second").reconcile(subscriptions, listOf(restored), now).isEmpty())
            assertEquals(setOf(fault.placeRef), journal().reconcile(subscriptions, listOf(restored), now))
            assertTrue(journal().reconcile(subscriptions, listOf(fault), now).isEmpty())
            assertTrue(journal().reconcile(subscriptions, listOf(restored), now).isEmpty())
            assertTrue(journal().reconcile(subscriptions, listOf(fault.copy(aggregationRevision = 9)), now).isEmpty())
            assertTrue(journal().reconcile(emptyList(), emptyList(), now).isEmpty())
            assertTrue(journal().reconcile(subscriptions, listOf(restored.copy(aggregationRevision = 10)), now).isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun closedPilotEntranceReplansToOtherEntranceAndExpiryRestoresTheRoute() {
        val path = "feature/map/src/main/assets/datapacks/haut.indoor.b-t5.json"
        val bytes = listOf(File(path), File("../../$path")).first { it.isFile }.readBytes()
        val graph = IndoorGraphDatapackDecoder.decode(DisDatapackLoader.decode(bytes).pack)
        val directory = FacilityDirectory(
            LegacyCampusGraphMigration.HAUT_SCHOOL_ID,
            FacilityDirectory.hautBaseline(LegacyCampusGraphMigration.migrateHautLegacySnapshot())
        )
        val now = Instant.parse("2026-12-15T12:00:00Z")
        val normal = requireNotNull(FacilityIndoorAccess.plan(graph, directory, "5126", emptyList(), now, ZoneOffset.UTC))
        val closed = baseStatus.copy(
            placeRef = directory.canonical(requireNotNull(normal.startNode.placeRef)),
            placeType = "entrance", metric = FacilityStatusMetric.ACCESS,
            ttlSeconds = FacilityStatusMetric.ACCESS.ttlSeconds, effectiveState = FacilityEffectiveState.CLOSED,
            latestReportedAt = now, expiresAt = now.plusSeconds(7200)
        )
        val alternative = requireNotNull(FacilityIndoorAccess.plan(graph, directory, "5126", listOf(closed), now, ZoneOffset.UTC))
        assertFalse(normal.startNode.id in alternative.nodeIds)
        val reopened = FacilityIndoorAccess.plan(graph, directory, "5126", listOf(closed), now.plusSeconds(7200), ZoneOffset.UTC)
        assertEquals(normal.startNode.id, reopened?.startNode?.id)
        val both = listOf(closed, closed.copy(placeRef = directory.canonical(requireNotNull(alternative.startNode.placeRef))))
        assertEquals(null, FacilityIndoorAccess.plan(graph, directory, "5126", both, now, ZoneOffset.UTC))
        assertEquals(null, FacilityIndoorAccess.plan(graph, directory, "5126", emptyList(), now.plusSeconds(31536000), ZoneOffset.UTC))
    }

    @Test
    fun absentExpiryStaleEvidenceAndConflictingMetricsFailClosed() {
        val now = Instant.parse("2026-11-28T11:00:00Z")
        assertEquals(FacilityEffectiveState.UNKNOWN, baseStatus.copy(expiresAt = null).projectedAt(now).effectiveState)
        assertEquals(FacilityEffectiveState.UNKNOWN,
            baseStatus.copy(provenanceFreshness = FacilityStatusFreshness.STALE).projectedAt(now).effectiveState)
        assertThrows(IllegalArgumentException::class.java) {
            baseStatus.copy(effectiveState = FacilityEffectiveState.OPEN)
        }
    }

    @Test
    fun manualTimerIsNeverDevicePredictionAndDueOnlyWhenActive() {
        val timer = FacilityTimer(
            timerId = "timer-1",
            placeRef = "haut/lianhuajie/facility/washer-1",
            facilityName = "洗衣房 1 号机",
            kind = FacilityTimerKind.WASHING,
            durationMinutes = 35,
            startedAtEpochMs = 1_000L,
            dueAtEpochMs = 2_101_000L,
            status = FacilityTimerStatus.ACTIVE,
        )
        assertTrue(timer.isDue(2_101_000L))
        assertFalse(timer.copy(status = FacilityTimerStatus.COMPLETED).isDue(2_101_000L))
        assertThrows(IllegalArgumentException::class.java) { timer.copy(durationMinutes = 0) }
    }
}
