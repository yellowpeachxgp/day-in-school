package cn.edu.haut.campus.feature.facilityradar

import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityEnvelope
import cn.edu.haut.campus.core.community.CommunityError
import cn.edu.haut.campus.core.community.CommunityErrorKind
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.CreatePlaceReportFlagRequest
import cn.edu.haut.campus.core.community.CreatePlaceStatusReportRequest
import cn.edu.haut.campus.core.community.CreatePlaceStatusSubscriptionRequest
import cn.edu.haut.campus.core.community.PlaceStatusSubscriptionTargetInput
import cn.edu.haut.campus.core.community.createPlaceStatusReport
import cn.edu.haut.campus.core.community.createPlaceStatusSubscription
import cn.edu.haut.campus.core.community.deletePlaceStatusSubscription
import cn.edu.haut.campus.core.community.flagPlaceStatusReport
import cn.edu.haut.campus.core.community.listPlaceStatusReports
import cn.edu.haut.campus.core.community.listPlaceStatusSubscriptions
import cn.edu.haut.campus.core.community.queryPlaceStatus
import cn.edu.haut.campus.core.facility.FacilityCatalogEntry
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityObservationState
import cn.edu.haut.campus.core.facility.FacilityPlaceReport
import cn.edu.haut.campus.core.facility.FacilityPlaceStatus
import cn.edu.haut.campus.core.facility.FacilityPlaceStatusContract
import cn.edu.haut.campus.core.facility.FacilityReportKind
import cn.edu.haut.campus.core.facility.FacilityStatusMetric
import cn.edu.haut.campus.core.facility.FacilityStatusSubscription
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.facility.FacilityTimerKind
import cn.edu.haut.campus.core.facility.FacilityTimerStatus
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/** 设施雷达应用边界。UI 不接触 CommunityClient、契约 JSON、文件路径或账号令牌。 */
interface FacilityRadarRepository {
    val scope: SchoolAccountScope
    val zone: ZoneId

    suspend fun catalogEntries(): List<FacilityCatalogEntry>
    suspend fun queryStatuses(placeRefs: List<String>): CommunityResult<List<FacilityPlaceStatus>>
    suspend fun listReports(placeRef: String): CommunityResult<List<FacilityPlaceReport>>
    suspend fun listSubscriptions(): CommunityResult<List<FacilityStatusSubscription>>
    suspend fun submitReport(
        placeRef: String,
        metric: FacilityStatusMetric,
        state: FacilityObservationState,
        observedAt: Instant,
        correctsReportId: String?,
        note: String?,
    ): CommunityResult<FacilityPlaceReport>

    suspend fun subscribe(placeRef: String, metrics: Set<FacilityStatusMetric>): CommunityResult<FacilityStatusSubscription>
    suspend fun unsubscribe(subscriptionId: String): CommunityResult<Unit>
    suspend fun flagReport(reportId: String, reason: String, detail: String?): CommunityResult<Unit>

    suspend fun favorites(): Set<String>
    suspend fun writeFavorites(favorites: Set<String>)
    suspend fun timers(): List<FacilityTimer>
    suspend fun writeTimers(timers: List<FacilityTimer>)
}

/** W4-05 contract client + W1-07 Campus Graph 投影 + Profile 私有文件存储的生产适配器。 */
class CommunityFacilityRadarRepository(
    private val client: CommunityClient,
    private val catalog: List<FacilityCatalogEntry>,
    private val localStores: FacilityLocalStores,
    override val scope: SchoolAccountScope,
    override val zone: ZoneId,
    private val clock: Clock = Clock.systemUTC(),
    private val idempotencyKeyFactory: (String) -> String = { fingerprint -> "fr-" + Digests.sha256Hex(fingerprint).take(40) },
) : FacilityRadarRepository {
    override suspend fun catalogEntries(): List<FacilityCatalogEntry> = catalog

    override suspend fun queryStatuses(placeRefs: List<String>): CommunityResult<List<FacilityPlaceStatus>> {
        if (placeRefs.isEmpty()) return CommunityResult.Success(emptyList(), provenance = emptyLocalProvenance(), staleness = cn.edu.haut.campus.core.model.Staleness.FRESH)
        val all = mutableListOf<FacilityPlaceStatus>()
        var firstSuccess: CommunityResult.Success<List<FacilityPlaceStatus>>? = null
        for (chunk in placeRefs.distinct().chunked(100)) {
            when (val result = client.queryPlaceStatus(
                schoolId = scope.schoolId.value,
                placeRefs = chunk,
                placeTypes = listOf("facility"),
                metrics = FacilityStatusMetric.entries.map { it.wireName },
                includeExpired = false,
                limit = 100,
            ).mapEnvelopeData(FacilityPlaceStatusContract::parseStatusViews)) {
                is CommunityResult.Success -> {
                    all += result.value
                    if (firstSuccess == null) firstSuccess = result
                }
                is CommunityResult.Failure -> {
                    if (result.error.code == "PLACE_NOT_FOUND") {
                        return queryStatusesByCampusBBox(placeRefs, result)
                    }
                    return CommunityResult.Failure(result.error)
                }
                is CommunityResult.Disabled -> return CommunityResult.Disabled(result.feature, result.reason)
                CommunityResult.AuthenticationRequired -> return CommunityResult.AuthenticationRequired
                CommunityResult.NotEnabled -> return CommunityResult.NotEnabled
            }
        }
        val template = firstSuccess ?: return CommunityResult.Success(emptyList(), provenance = emptyLocalProvenance(), staleness = cn.edu.haut.campus.core.model.Staleness.FRESH)
        return CommunityResult.Success(all.toList(), template.provenance, template.staleness, template.cachedAtEpochMillis, template.cacheFallbackReason)
    }

    /**
     * 云端 Campus Graph 可能只登记了 Android 快照的一部分。显式 place_refs 遇 PLACE_NOT_FOUND 时，
     * 用设施静态坐标生成的校园范围 bbox 重新查询并过滤回本目录；这不是用户定位追踪，也不能把未登记设施伪造成 UNKNOWN 云端事实。
     */
    private suspend fun queryStatusesByCampusBBox(
        placeRefs: List<String>,
        originalFailure: CommunityResult.Failure,
    ): CommunityResult<List<FacilityPlaceStatus>> {
        val wanted = placeRefs.toSet()
        val points = catalog.filter { it.placeRef in wanted }.mapNotNull { it.location }
        if (points.isEmpty()) return originalFailure
        val pad = 0.0005
        val minLat = points.minOf { it.latitude } - pad
        val maxLat = points.maxOf { it.latitude } + pad
        val minLng = points.minOf { it.longitude } - pad
        val maxLng = points.maxOf { it.longitude } + pad
        val bbox = listOf(minLat, minLng, maxLat, maxLng).joinToString(",") { String.format(Locale.US, "%.6f", it) }
        return when (val result = client.queryPlaceStatus(
            schoolId = scope.schoolId.value,
            bbox = bbox,
            placeTypes = listOf("facility"),
            metrics = FacilityStatusMetric.entries.map { it.wireName },
            includeExpired = false,
            limit = 100,
        ).mapEnvelopeData(FacilityPlaceStatusContract::parseStatusViews)) {
            is CommunityResult.Success -> CommunityResult.Success(
                value = result.value.filter { it.placeRef in wanted },
                provenance = result.provenance,
                staleness = result.staleness,
                cachedAtEpochMillis = result.cachedAtEpochMillis,
                cacheFallbackReason = result.cacheFallbackReason,
            )
            is CommunityResult.Failure -> result
            is CommunityResult.Disabled -> result
            CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
            CommunityResult.NotEnabled -> CommunityResult.NotEnabled
        }
    }

    override suspend fun listReports(placeRef: String): CommunityResult<List<FacilityPlaceReport>> =
        client.listPlaceStatusReports(placeRef = placeRef, includeExpired = true, limit = 100)
            .mapEnvelopeData(FacilityPlaceStatusContract::parseReports)

    override suspend fun listSubscriptions(): CommunityResult<List<FacilityStatusSubscription>> =
        client.listPlaceStatusSubscriptions(schoolId = scope.schoolId.value, status = "ACTIVE", limit = 100)
            .mapEnvelopeData(FacilityPlaceStatusContract::parseSubscriptions)

    override suspend fun submitReport(
        placeRef: String,
        metric: FacilityStatusMetric,
        state: FacilityObservationState,
        observedAt: Instant,
        correctsReportId: String?,
        note: String?,
    ): CommunityResult<FacilityPlaceReport> {
        require(state.metric == metric) { "状态与 metric 不匹配" }
        val kind = if (correctsReportId == null) FacilityReportKind.OBSERVATION else FacilityReportKind.CORRECTION
        return client.createPlaceStatusReport(
            placeRef = placeRef,
            request = CreatePlaceStatusReportRequest(
                metric = metric.wireName,
                state = state.wireName,
                observedAt = observedAt.toString(),
                reportKind = kind.wireName,
                correctsReportId = correctsReportId,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
            ),
            idempotencyKey = stableIdempotencyKey("report", placeRef, metric.wireName, state.wireName, observedAt.toString(), correctsReportId.orEmpty(), note.orEmpty()),
        ).mapEnvelopeData(FacilityPlaceStatusContract::parseReport)
    }

    override suspend fun subscribe(placeRef: String, metrics: Set<FacilityStatusMetric>): CommunityResult<FacilityStatusSubscription> =
        client.createPlaceStatusSubscription(
            request = CreatePlaceStatusSubscriptionRequest(
                schoolId = scope.schoolId.value,
                target = PlaceStatusSubscriptionTargetInput(type = "PLACE", placeRef = placeRef, placeTypes = listOf("facility")),
                metrics = metrics.sortedBy { it.wireName }.map { it.wireName },
            ),
            idempotencyKey = stableIdempotencyKey("subscribe", placeRef, metrics.joinToString(",") { it.wireName }),
        ).mapEnvelopeData(FacilityPlaceStatusContract::parseSubscription)

    override suspend fun unsubscribe(subscriptionId: String): CommunityResult<Unit> =
        client.deletePlaceStatusSubscription(
            subscriptionId = subscriptionId,
            idempotencyKey = stableIdempotencyKey("unsubscribe", subscriptionId),
        ).mapEnvelopeData { _ -> Unit }

    override suspend fun flagReport(reportId: String, reason: String, detail: String?): CommunityResult<Unit> =
        client.flagPlaceStatusReport(
            reportId = reportId,
            request = CreatePlaceReportFlagRequest(reason = reason, detail = detail),
            idempotencyKey = stableIdempotencyKey("flag", reportId, reason, detail.orEmpty()),
        ).mapEnvelopeData { _ -> Unit }

    override suspend fun favorites(): Set<String> = localStores.favorites.read()
    override suspend fun writeFavorites(favorites: Set<String>) = localStores.favorites.write(favorites)
    override suspend fun timers(): List<FacilityTimer> = localStores.timers.read()
    override suspend fun writeTimers(timers: List<FacilityTimer>) = localStores.timers.write(timers)

    suspend fun startTimer(placeRef: String, facilityName: String, kind: FacilityTimerKind, durationMinutes: Int): List<FacilityTimer> {
        val now = clock.millis()
        val timer = FacilityTimer(
            timerId = UUID.randomUUID().toString(),
            placeRef = placeRef,
            facilityName = facilityName,
            kind = kind,
            durationMinutes = durationMinutes,
            startedAtEpochMs = now,
            dueAtEpochMs = now + durationMinutes * 60_000L,
            status = FacilityTimerStatus.ACTIVE,
        )
        val updated = (timers().filter { it.status == FacilityTimerStatus.ACTIVE } + timer).takeLast(100)
        writeTimers(updated)
        return updated
    }

    private fun stableIdempotencyKey(kind: String, vararg parts: String): String {
        val fingerprint = listOf(scope.schoolId.value, scope.accountId.value, scope.profileId.value, kind, *parts).joinToString("")
        return idempotencyKeyFactory(fingerprint)
    }

    private fun emptyLocalProvenance() = cn.edu.haut.campus.core.model.DataProvenance(
        providerId = "local.facility-radar",
        schoolId = scope.schoolId,
        accountId = scope.accountId,
        sourceSystem = "empty-local-result",
        completeness = cn.edu.haut.campus.core.model.SnapshotCompleteness.COMPLETE,
        trust = cn.edu.haut.campus.core.model.VerificationLevel.SOURCE_CONFIRMED,
        schemaVersion = 1,
    )
}

internal inline fun <T> CommunityResult<CommunityEnvelope>.mapEnvelopeData(
    crossinline parser: (CommunityEnvelope) -> T,
): CommunityResult<T> = when (this) {
    is CommunityResult.Success -> try {
        CommunityResult.Success(
            value = parser(value),
            provenance = provenance,
            staleness = staleness,
            cachedAtEpochMillis = cachedAtEpochMillis,
            cacheFallbackReason = cacheFallbackReason,
        )
    } catch (error: Exception) {
        CommunityResult.Failure(
            CommunityError(
                kind = CommunityErrorKind.CONTRACT,
                code = "CONTRACT_RESPONSE_INVALID",
                message = "校园云响应字段不符合设施雷达契约：" + (error.message ?: error::class.simpleName),
                retryable = false,
            ),
        )
    }
    is CommunityResult.Failure -> CommunityResult.Failure(error)
    is CommunityResult.Disabled -> CommunityResult.Disabled(feature, reason)
    CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
    CommunityResult.NotEnabled -> CommunityResult.NotEnabled
}
