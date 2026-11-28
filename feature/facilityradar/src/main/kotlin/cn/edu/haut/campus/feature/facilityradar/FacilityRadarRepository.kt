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
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Digests
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/** 状态查询结果显式区分「云端返回的未知」与「云端未返回/未登记导致客户端不可核验」。 */
data class FacilityStatusQueryResult(
    val statuses: List<FacilityPlaceStatus>,
    val unverifiablePlaceRefs: Set<String> = emptySet(),
)

/** 设施雷达应用边界。UI 不接触 CommunityClient、契约 JSON、文件路径或账号令牌。 */
interface FacilityRadarRepository {
    val scope: SchoolAccountScope
    val zone: ZoneId

    suspend fun catalogEntries(): List<FacilityCatalogEntry>
    suspend fun queryStatuses(placeRefs: List<String>): CommunityResult<FacilityStatusQueryResult>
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

    suspend fun subscribe(
        placeRef: String,
        metrics: Set<FacilityStatusMetric>,
        idempotencyKey: String,
    ): CommunityResult<FacilityStatusSubscription>
    suspend fun unsubscribe(subscriptionId: String): CommunityResult<Unit>
    suspend fun flagReport(reportId: String, reason: String, detail: String?): CommunityResult<Unit>

    suspend fun favorites(): Set<String>
    suspend fun writeFavorites(favorites: Set<String>)
    suspend fun timers(): List<FacilityTimer>
    suspend fun writeTimers(timers: List<FacilityTimer>)
}

private data class FacilityContractPage<T>(
    val items: List<T>,
    val nextCursor: String?,
    val provenance: DataProvenance,
    val staleness: Staleness,
    val cachedAtEpochMillis: Long?,
    val cacheFallbackReason: cn.edu.haut.campus.core.community.CommunityCacheFallbackReason?,
)

private data class FacilityCollectedPage<T>(
    val items: List<T>,
    val provenance: DataProvenance,
    val staleness: Staleness,
    val cachedAtEpochMillis: Long?,
    val cacheFallbackReason: cn.edu.haut.campus.core.community.CommunityCacheFallbackReason?,
)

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

    override suspend fun queryStatuses(placeRefs: List<String>): CommunityResult<FacilityStatusQueryResult> {
        if (placeRefs.isEmpty()) return emptyQuerySuccess()
        val all = mutableListOf<FacilityPlaceStatus>()
        var first: FacilityCollectedPage<FacilityPlaceStatus>? = null
        for (chunk in placeRefs.distinct().chunked(100)) {
            when (val collected = collectPages { cursor ->
                client.queryPlaceStatus(
                    schoolId = scope.schoolId.value,
                    placeRefs = chunk,
                    placeTypes = listOf("facility"),
                    metrics = FacilityStatusMetric.entries.map { it.wireName },
                    includeExpired = false,
                    cursor = cursor,
                    limit = 100,
                ).mapEnvelopePage(FacilityPlaceStatusContract::parseStatusViews)
            }) {
                is CommunityResult.Success -> {
                    all += collected.value.items
                    if (first == null) first = collected.value
                }
                is CommunityResult.Failure -> {
                    if (collected.error.code == "PLACE_NOT_FOUND") return queryStatusesByCampusBBox(placeRefs, collected)
                    return CommunityResult.Failure(collected.error)
                }
                is CommunityResult.Disabled -> return CommunityResult.Disabled(collected.feature, collected.reason)
                CommunityResult.AuthenticationRequired -> return CommunityResult.AuthenticationRequired
                CommunityResult.NotEnabled -> return CommunityResult.NotEnabled
            }
        }
        val template = first ?: return emptyQuerySuccess()
        return CommunityResult.Success(
            FacilityStatusQueryResult(statuses = all.distinctBy { it.placeRef + "|" + it.metric.wireName }),
            template.provenance,
            template.staleness,
            template.cachedAtEpochMillis,
            template.cacheFallbackReason,
        )
    }

    /** 云端图谱残缺时用静态设施坐标 bbox 回退；bbox 不返回无上报空行，因此缺失必须显式标为不可核验。 */
    private suspend fun queryStatusesByCampusBBox(
        placeRefs: List<String>,
        originalFailure: CommunityResult.Failure,
    ): CommunityResult<FacilityStatusQueryResult> {
        val wanted = placeRefs.toSet()
        val points = catalog.filter { it.placeRef in wanted }.mapNotNull { it.location }
        if (points.isEmpty()) return originalFailure
        val pad = 0.0005
        val bbox = listOf(
            points.minOf { it.latitude } - pad,
            points.minOf { it.longitude } - pad,
            points.maxOf { it.latitude } + pad,
            points.maxOf { it.longitude } + pad,
        ).joinToString(",") { String.format(Locale.US, "%.6f", it) }
        return when (val collected = collectPages { cursor ->
            client.queryPlaceStatus(
                schoolId = scope.schoolId.value,
                bbox = bbox,
                placeTypes = listOf("facility"),
                metrics = FacilityStatusMetric.entries.map { it.wireName },
                includeExpired = false,
                cursor = cursor,
                limit = 100,
            ).mapEnvelopePage(FacilityPlaceStatusContract::parseStatusViews)
        }) {
            is CommunityResult.Success -> {
                val visible = collected.value.items.filter { it.placeRef in wanted }.distinctBy { it.placeRef + "|" + it.metric.wireName }
                CommunityResult.Success(
                    FacilityStatusQueryResult(
                        statuses = visible,
                        unverifiablePlaceRefs = wanted - visible.map { it.placeRef }.toSet(),
                    ),
                    collected.value.provenance,
                    collected.value.staleness,
                    collected.value.cachedAtEpochMillis,
                    collected.value.cacheFallbackReason,
                )
            }
            is CommunityResult.Failure -> collected
            is CommunityResult.Disabled -> collected
            CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
            CommunityResult.NotEnabled -> CommunityResult.NotEnabled
        }
    }

    override suspend fun listReports(placeRef: String): CommunityResult<List<FacilityPlaceReport>> =
        when (val collected = collectPages { cursor ->
            client.listPlaceStatusReports(placeRef = placeRef, includeExpired = true, cursor = cursor, limit = 100)
                .mapEnvelopePage(FacilityPlaceStatusContract::parseReports)
        }) {
            is CommunityResult.Success -> CommunityResult.Success(
                collected.value.items,
                collected.value.provenance,
                collected.value.staleness,
                collected.value.cachedAtEpochMillis,
                collected.value.cacheFallbackReason,
            )
            is CommunityResult.Failure -> collected
            is CommunityResult.Disabled -> collected
            CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
            CommunityResult.NotEnabled -> CommunityResult.NotEnabled
        }

    override suspend fun listSubscriptions(): CommunityResult<List<FacilityStatusSubscription>> =
        when (val collected = collectPages { cursor ->
            client.listPlaceStatusSubscriptions(schoolId = scope.schoolId.value, status = "ACTIVE", cursor = cursor, limit = 100)
                .mapEnvelopePage(FacilityPlaceStatusContract::parseSubscriptions)
        }) {
            is CommunityResult.Success -> CommunityResult.Success(
                collected.value.items,
                collected.value.provenance,
                collected.value.staleness,
                collected.value.cachedAtEpochMillis,
                collected.value.cacheFallbackReason,
            )
            is CommunityResult.Failure -> collected
            is CommunityResult.Disabled -> collected
            CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
            CommunityResult.NotEnabled -> CommunityResult.NotEnabled
        }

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

    override suspend fun subscribe(
        placeRef: String,
        metrics: Set<FacilityStatusMetric>,
        idempotencyKey: String,
    ): CommunityResult<FacilityStatusSubscription> {
        require(idempotencyKey.length in 8..128) { "订阅幂等键长度必须在 8..128" }
        return client.createPlaceStatusSubscription(
            request = CreatePlaceStatusSubscriptionRequest(
                schoolId = scope.schoolId.value,
                target = PlaceStatusSubscriptionTargetInput(type = "PLACE", placeRef = placeRef, placeTypes = listOf("facility")),
                metrics = metrics.sortedBy { it.wireName }.map { it.wireName },
            ),
            idempotencyKey = idempotencyKey,
        ).mapEnvelopeData(FacilityPlaceStatusContract::parseSubscription)
    }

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

    private suspend fun <T> collectPages(
        fetch: suspend (String?) -> CommunityResult<FacilityContractPage<T>>,
    ): CommunityResult<FacilityCollectedPage<T>> {
        val all = mutableListOf<T>()
        val seenCursors = mutableSetOf<String>()
        var cursor: String? = null
        var first: FacilityContractPage<T>? = null
        while (true) {
            when (val page = fetch(cursor)) {
                is CommunityResult.Success -> {
                    if (first == null) first = page.value
                    all += page.value.items
                    val next = page.value.nextCursor?.takeIf { it.isNotBlank() } ?: break
                    if (!seenCursors.add(next)) {
                        return CommunityResult.Failure(contractError("契约分页游标重复，已停止防止死循环"))
                    }
                    cursor = next
                }
                is CommunityResult.Failure -> return CommunityResult.Failure(page.error)
                is CommunityResult.Disabled -> return CommunityResult.Disabled(page.feature, page.reason)
                CommunityResult.AuthenticationRequired -> return CommunityResult.AuthenticationRequired
                CommunityResult.NotEnabled -> return CommunityResult.NotEnabled
            }
        }
        val template = first ?: return CommunityResult.Failure(contractError("契约分页缺少首页"))
        return CommunityResult.Success(
            FacilityCollectedPage(
                items = all,
                provenance = template.provenance,
                staleness = template.staleness,
                cachedAtEpochMillis = template.cachedAtEpochMillis,
                cacheFallbackReason = template.cacheFallbackReason,
            ),
            template.provenance,
            template.staleness,
            template.cachedAtEpochMillis,
            template.cacheFallbackReason,
        )
    }

    private fun stableIdempotencyKey(kind: String, vararg parts: String): String {
        val fingerprint = listOf(scope.schoolId.value, scope.accountId.value, scope.profileId.value, kind, *parts).joinToString("")
        return idempotencyKeyFactory(fingerprint)
    }

    private fun emptyQuerySuccess(): CommunityResult.Success<FacilityStatusQueryResult> = CommunityResult.Success(
        FacilityStatusQueryResult(emptyList()),
        provenance = emptyLocalProvenance(),
        staleness = Staleness.FRESH,
    )

    private fun emptyLocalProvenance() = DataProvenance(
        providerId = "local.facility-radar",
        schoolId = scope.schoolId,
        accountId = scope.accountId,
        sourceSystem = "empty-local-result",
        completeness = SnapshotCompleteness.COMPLETE,
        trust = VerificationLevel.SOURCE_CONFIRMED,
        schemaVersion = 1,
    )
}

private fun contractError(message: String) = CommunityError(
    kind = CommunityErrorKind.CONTRACT,
    code = "CONTRACT_RESPONSE_INVALID",
    message = "校园云设施雷达分页不符合契约：" + message,
    retryable = false,
)

internal inline fun <T> CommunityResult<CommunityEnvelope>.mapEnvelopePage(
    crossinline parser: (CommunityEnvelope) -> List<T>,
): CommunityResult<FacilityContractPage<T>> = when (this) {
    is CommunityResult.Success -> try {
        CommunityResult.Success(
            value = FacilityContractPage(
                items = parser(value),
                nextCursor = FacilityPlaceStatusContract.nextCursor(value),
                provenance = provenance,
                staleness = staleness,
                cachedAtEpochMillis = cachedAtEpochMillis,
                cacheFallbackReason = cacheFallbackReason,
            ),
            provenance = provenance,
            staleness = staleness,
            cachedAtEpochMillis = cachedAtEpochMillis,
            cacheFallbackReason = cacheFallbackReason,
        )
    } catch (error: Exception) {
        CommunityResult.Failure(contractError(error.message ?: error::class.simpleName.orEmpty()))
    }
    is CommunityResult.Failure -> CommunityResult.Failure(error)
    is CommunityResult.Disabled -> CommunityResult.Disabled(feature, reason)
    CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
    CommunityResult.NotEnabled -> CommunityResult.NotEnabled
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
        CommunityResult.Failure(contractError(error.message ?: error::class.simpleName.orEmpty()))
    }
    is CommunityResult.Failure -> CommunityResult.Failure(error)
    is CommunityResult.Disabled -> CommunityResult.Disabled(feature, reason)
    CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
    CommunityResult.NotEnabled -> CommunityResult.NotEnabled
}
