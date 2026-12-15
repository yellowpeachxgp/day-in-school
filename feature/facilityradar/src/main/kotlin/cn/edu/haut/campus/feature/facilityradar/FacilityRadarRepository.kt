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
import cn.edu.haut.campus.core.facility.FacilityDirectory
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityObservationState
import cn.edu.haut.campus.core.facility.FacilityPlaceReport
import cn.edu.haut.campus.core.facility.FacilityPlaceStatus
import cn.edu.haut.campus.core.facility.FacilityPlaceStatusContract
import cn.edu.haut.campus.core.facility.FacilityRecoveryJournal
import cn.edu.haut.campus.core.facility.FacilityReportKind
import cn.edu.haut.campus.core.facility.FacilityStatusMetric
import cn.edu.haut.campus.core.facility.FacilityStatusSubscription
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Digests
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** 状态查询结果显式区分「云端返回的未知」与「云端未返回/未登记导致客户端不可核验」。 */
data class FacilityStatusQueryResult(
    val statuses: List<FacilityPlaceStatus>,
    val unverifiablePlaceRefs: Set<String> = emptySet(),
)

/** 设施雷达应用边界。UI 不接触 CommunityClient、契约 JSON、文件路径或账号令牌。 */
interface FacilityRadarRepository {
    val scope: SchoolAccountScope
    val zone: ZoneId

    suspend fun indoorGraph(): cn.edu.haut.campus.core.campusgraph.IndoorRouteGraph? = null
    suspend fun catalogEntries(): List<FacilityCatalogEntry>
    suspend fun queryStatuses(placeRefs: List<String>): CommunityResult<FacilityStatusQueryResult>
    suspend fun listReports(placeRef: String): CommunityResult<List<FacilityPlaceReport>>
    suspend fun listSubscriptions(): CommunityResult<List<FacilityStatusSubscription>>
    suspend fun recoveredPlaces(snapshots: List<FacilityPlaceStatus>, now: Instant): Set<String> = emptySet()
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
    suspend fun syncTimers(edit: ((List<FacilityTimer>) -> List<FacilityTimer>)? = null): FacilityTimerSnapshot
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
class CommunityFacilityRadarRepository internal constructor(
    private val client: CommunityClient,
    catalog: List<FacilityCatalogEntry>,
    private val localStores: FacilityLocalStores,
    override val scope: SchoolAccountScope,
    override val zone: ZoneId,
    private val timerSync: suspend (((List<FacilityTimer>) -> List<FacilityTimer>)?) -> FacilityTimerSnapshot,
    private val loadCatalog: (suspend () -> List<FacilityCatalogEntry>)? = null,
    private val loadIndoor: suspend () -> cn.edu.haut.campus.core.campusgraph.IndoorRouteGraph? = { null },
    private val recoveryJournal: FacilityRecoveryJournal? = null,
    private val identityCurrent: suspend () -> Boolean = { true },
    private val idempotencyKeyFactory: (String) -> String = { fingerprint -> "fr-" + Digests.sha256Hex(fingerprint).take(40) },
) : FacilityRadarRepository {
    private var directory = FacilityDirectory(scope.schoolId, catalog)
    private val catalog get() = directory.entries

    override suspend fun indoorGraph() = loadIndoor()

    override suspend fun catalogEntries(): List<FacilityCatalogEntry> {
        val rows = loadCatalog?.invoke() ?: return catalog
        check(identityCurrent()) { "账号已变化，请重新进入设施雷达" }
        queryRevision++
        verifiedRefs = emptySet()
        verifiedReports = emptyMap()
        subscriptionsConfirmed = false
        activeSubscriptions = emptyMap()
        directory = FacilityDirectory(scope.schoolId, rows)
        return catalog
    }

    private var verifiedRefs = emptySet<String>()
    private var verifiedReports = emptyMap<String, FacilityPlaceReport>()
    private var subscriptionsConfirmed = false
    private var activeSubscriptions = emptyMap<String, FacilityStatusSubscription>()
    private var queryRevision = 0L

    private fun unavailable() = CommunityResult.Failure(contractError("地点未在线核实或身份已变化，请刷新后再试"))

    override suspend fun queryStatuses(placeRefs: List<String>): CommunityResult<FacilityStatusQueryResult> {
        val revision = ++queryRevision
        val wanted = placeRefs.toSet()
        verifiedRefs = verifiedRefs - wanted
        verifiedReports = verifiedReports.filterValues { it.placeRef !in wanted }
        val rows = catalog.filter { it.placeRef in wanted && it.canQuery(scope.schoolId.value) }
        if (rows.isEmpty()) return emptyQuerySuccess(wanted)
        if (!identityCurrent()) return unavailable()
        val statuses = mutableListOf<FacilityPlaceStatus>()
        var metadata: CommunityResult.Success<FacilityCollectedPage<FacilityPlaceStatus>>? = null
        // 不能因一个未登记编号丢掉整个校园。内置对照和各校区分开查询，区域结果只接受精确交集。
        val groups = rows.groupBy { it.campusId to it.bootstrap }
        for (group in groups.values) {
            for (chunk in group.chunked(100)) {
                val collected = when (val exact = queryChunk(chunk, null)) {
                    is CommunityResult.Failure -> {
                        if (exact.error.code != "PLACE_NOT_FOUND") return exact
                        val bbox = boundingBox(chunk) ?: continue
                        if (chunk.size == 1) continue
                        queryChunk(chunk, bbox)
                    }
                    else -> exact
                }
                when (collected) {
                    is CommunityResult.Success -> {
                        val byRef = chunk.associateBy { it.placeRef }
                        for (status in collected.value.items) {
                            val row = byRef[status.placeRef] ?: continue
                            if (!row.matches(status.schoolId, status.campusId, status.placeType)) return unavailable()
                            statuses += status
                        }
                        if (metadata == null || collected.staleness == Staleness.STALE ||
                            (metadata.staleness == Staleness.FRESH && collected.staleness == Staleness.UNKNOWN)) metadata = collected
                    }
                    is CommunityResult.Failure -> return collected
                    is CommunityResult.Disabled -> return collected
                    CommunityResult.NotEnabled -> return CommunityResult.NotEnabled
                    CommunityResult.AuthenticationRequired -> return CommunityResult.AuthenticationRequired
                }
            }
        }
        if (revision != queryRevision || !identityCurrent()) return unavailable()
        val source = metadata ?: return emptyQuerySuccess(wanted)
        val unique = statuses.groupBy { it.placeRef to it.metric }.values.map { duplicates ->
            val latest = duplicates.maxOf { it.aggregationRevision }
            duplicates.filter { it.aggregationRevision == latest }.distinct().singleOrNull()
                ?: return CommunityResult.Failure(contractError("同一地点的同版聚合不一致，请重试"))
        }
        val matched = unique.mapTo(mutableSetOf()) { it.placeRef }
        if (source.staleness == Staleness.FRESH) verifiedRefs = verifiedRefs + matched
        return CommunityResult.Success(
            FacilityStatusQueryResult(unique, wanted - matched),
            source.provenance, source.staleness, source.cachedAtEpochMillis, source.cacheFallbackReason
        )
    }

    private suspend fun queryChunk(rows: List<FacilityCatalogEntry>, bbox: String?) = collectPages { cursor ->
        client.queryPlaceStatus(
            schoolId = scope.schoolId.value,
            placeRefs = if (bbox == null) rows.map { it.placeRef } else emptyList(),
            bbox = bbox,
            placeTypes = rows.map { it.placeType }.distinct(),
            metrics = FacilityStatusMetric.entries.map { it.wireName },
            includeExpired = bbox != null,
            cursor = cursor,
            limit = 100,
        ).mapEnvelopePage(FacilityPlaceStatusContract::parseStatusViews)
    }

    private fun boundingBox(rows: List<FacilityCatalogEntry>): String? {
        val points = rows.mapNotNull { it.location }
        if (points.isEmpty()) return null
        val pad = 0.0005
        return listOf(
            (points.minOf { it.latitude } - pad).coerceAtLeast(-90.0),
            (points.minOf { it.longitude } - pad).coerceAtLeast(-180.0),
            (points.maxOf { it.latitude } + pad).coerceAtMost(90.0),
            (points.maxOf { it.longitude } + pad).coerceAtMost(180.0),
        ).joinToString(",") { String.format(Locale.US, "%.6f", it) }
    }

    override suspend fun listReports(placeRef: String): CommunityResult<List<FacilityPlaceReport>> {
        val entry = catalog.singleOrNull { it.placeRef == placeRef } ?: return unavailable()
        if (placeRef !in verifiedRefs || !identityCurrent()) return unavailable()
        val revision = queryRevision
        val page = collectPages { cursor ->
            client.listPlaceStatusReports(placeRef = placeRef, includeExpired = true, cursor = cursor, limit = 100)
                .mapEnvelopePage(FacilityPlaceStatusContract::parseReports)
        }
        return page.checked { reports, fresh ->
            if (revision != queryRevision || reports.any {
                    it.placeRef != placeRef || !entry.matches(it.schoolId, it.campusId, it.placeType)
                }) return@checked false
            verifiedReports = verifiedReports.filterValues { it.placeRef != placeRef }
            if (fresh) verifiedReports = verifiedReports + reports.associateBy { it.reportId }
            true
        }
    }

    override suspend fun listSubscriptions(): CommunityResult<List<FacilityStatusSubscription>> {
        subscriptionsConfirmed = false
        activeSubscriptions = emptyMap()
        val revision = queryRevision
        val page = collectPages { cursor ->
            client.listPlaceStatusSubscriptions(schoolId = scope.schoolId.value, status = "ACTIVE", cursor = cursor, limit = 100)
                .mapEnvelopePage(FacilityPlaceStatusContract::parseSubscriptions)
        }
        return page.checked { subscriptions, fresh ->
            if (revision != queryRevision || subscriptions.any {
                    it.schoolId != scope.schoolId.value || it.placeRef?.substringBefore('/')?.let { id -> id != it.schoolId } == true
                }) return@checked false
            if (fresh) {
                subscriptionsConfirmed = true
                activeSubscriptions = subscriptions.filter { it.active }.associateBy { it.subscriptionId }
            }
            true
        }
    }

    private suspend fun <T> CommunityResult<FacilityCollectedPage<T>>.checked(
        accept: (List<T>, Boolean) -> Boolean
    ): CommunityResult<List<T>> = when (this) {
        is CommunityResult.Success -> if (identityCurrent() && accept(value.items, staleness == Staleness.FRESH)) {
            CommunityResult.Success(value.items, provenance, staleness, cachedAtEpochMillis, cacheFallbackReason)
        } else unavailable()
        is CommunityResult.Failure -> this
        is CommunityResult.Disabled -> this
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
        if (placeRef !in verifiedRefs || !identityCurrent()) return unavailable()
        if (correctsReportId != null) {
            val original = verifiedReports[correctsReportId] ?: return unavailable()
            if (original.placeRef != placeRef || original.metric != metric || !original.aggregationEligible ||
                original.isExpiredAt(observedAt) || original.correctedByReportIds.isNotEmpty()) return unavailable()
        }
        val kind = if (correctsReportId == null) FacilityReportKind.OBSERVATION else FacilityReportKind.CORRECTION
        val result = client.createPlaceStatusReport(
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
        if (result is CommunityResult.Success) {
            val receipt = result.value
            val entry = catalog.singleOrNull { it.placeRef == placeRef } ?: return unavailable()
            if (!identityCurrent() || receipt.placeRef != placeRef || receipt.metric != metric ||
                !entry.matches(receipt.schoolId, receipt.campusId, receipt.placeType) || receipt.state != state ||
                receipt.correctsReportId != correctsReportId) return unavailable()
            if (correctsReportId != null) verifiedReports = verifiedReports - correctsReportId
        }
        return result
    }

    override suspend fun subscribe(
        placeRef: String,
        metrics: Set<FacilityStatusMetric>,
        idempotencyKey: String,
    ): CommunityResult<FacilityStatusSubscription> {
        require(idempotencyKey.length in 8..128) { "订阅幂等键长度必须在 8..128" }
        val entry = catalog.singleOrNull { it.placeRef == placeRef } ?: return unavailable()
        if (!subscriptionsConfirmed || placeRef !in verifiedRefs || !identityCurrent() || metrics.isEmpty() ||
            activeSubscriptions.values.any { it.placeRef == placeRef && it.active }) return unavailable()
        val result = client.createPlaceStatusSubscription(
            request = CreatePlaceStatusSubscriptionRequest(
                schoolId = scope.schoolId.value,
                target = PlaceStatusSubscriptionTargetInput(type = "PLACE", placeRef = placeRef, placeTypes = listOf(entry.placeType)),
                metrics = metrics.sortedBy { it.wireName }.map { it.wireName },
            ),
            idempotencyKey = idempotencyKey,
        ).mapEnvelopeData(FacilityPlaceStatusContract::parseSubscription)
        if (result is CommunityResult.Success) {
            val receipt = result.value
            if (!identityCurrent() || !receipt.active || receipt.schoolId != scope.schoolId.value ||
                receipt.placeRef != placeRef || receipt.metrics != metrics) return unavailable()
            activeSubscriptions = activeSubscriptions + (receipt.subscriptionId to receipt)
        }
        return result
    }

    override suspend fun recoveredPlaces(snapshots: List<FacilityPlaceStatus>, now: Instant): Set<String> {
        val journal = recoveryJournal ?: return emptySet()
        if (!subscriptionsConfirmed || !identityCurrent()) return emptySet()
        val notices = journal.reconcile(
            activeSubscriptions.values.toList(), snapshots.filter { it.placeRef in verifiedRefs }, now
        )
        return if (identityCurrent()) notices else emptySet()
    }

    override suspend fun unsubscribe(subscriptionId: String): CommunityResult<Unit> {
        if (subscriptionId !in activeSubscriptions || !identityCurrent()) return unavailable()
        val result = client.deletePlaceStatusSubscription(
            subscriptionId = subscriptionId,
            idempotencyKey = stableIdempotencyKey("unsubscribe", subscriptionId),
        ).mapEnvelopeData { _ -> Unit }

        if (result is CommunityResult.Success) activeSubscriptions = activeSubscriptions - subscriptionId
        return result
    }

    override suspend fun flagReport(reportId: String, reason: String, detail: String?): CommunityResult<Unit> {
        val report = verifiedReports[reportId] ?: return unavailable()
        if (report.isOwnReport || report.placeRef !in verifiedRefs || !identityCurrent()) return unavailable()
        return client.flagPlaceStatusReport(
            reportId = reportId,
            request = CreatePlaceReportFlagRequest(reason = reason, detail = detail),
            idempotencyKey = stableIdempotencyKey("flag", reportId, reason, detail.orEmpty()),
        ).mapEnvelopeData { _ -> Unit }

    }

    override suspend fun favorites(): Set<String> = directory.favorites(localStores.favorites.read())
    override suspend fun writeFavorites(favorites: Set<String>) = localStores.favorites.write(favorites)
    override suspend fun syncTimers(edit: ((List<FacilityTimer>) -> List<FacilityTimer>)?): FacilityTimerSnapshot =
        timerSync { saved ->
            val migrated = saved.map(directory::timer)
            edit?.invoke(migrated) ?: migrated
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
                    if (first == null || page.staleness == Staleness.STALE ||
                        (first.staleness == Staleness.FRESH && page.staleness == Staleness.UNKNOWN)) first = page.value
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

    private fun emptyQuerySuccess(unverified: Set<String> = emptySet()): CommunityResult.Success<FacilityStatusQueryResult> = CommunityResult.Success(
        FacilityStatusQueryResult(emptyList(), unverified),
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

private inline fun <T> CommunityResult<CommunityEnvelope>.mapEnvelopePage(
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

private inline fun <T> CommunityResult<CommunityEnvelope>.mapEnvelopeData(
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
