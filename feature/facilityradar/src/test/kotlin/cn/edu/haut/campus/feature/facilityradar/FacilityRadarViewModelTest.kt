package cn.edu.haut.campus.feature.facilityradar

import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunityHttpRequest
import cn.edu.haut.campus.core.community.CommunityHttpResponse
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.community.CommunityTransport
import cn.edu.haut.campus.core.facility.FacilityFavoritesStore
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityTimerStore
import cn.edu.haut.campus.core.facility.FacilityCatalogEntry
import cn.edu.haut.campus.core.facility.FacilityEffectiveState
import cn.edu.haut.campus.core.facility.FacilityObservationState
import cn.edu.haut.campus.core.facility.FacilityPlaceReport
import cn.edu.haut.campus.core.facility.FacilityPlaceStatus
import cn.edu.haut.campus.core.facility.FacilityReportKind
import cn.edu.haut.campus.core.facility.FacilityStatusDivergence
import cn.edu.haut.campus.core.facility.FacilityStatusFreshness
import cn.edu.haut.campus.core.facility.FacilityStatusMetric
import cn.edu.haut.campus.core.facility.FacilityStatusProvenanceKind
import cn.edu.haut.campus.core.facility.FacilityStatusSubscription
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.facility.FacilityTimerKind
import cn.edu.haut.campus.core.facility.FacilityUnknownReason
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.GeoPoint
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiAction
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FacilityRadarViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val zone: ZoneId = ZoneOffset.UTC
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("acct-facility-test"), ProfileId("prof-facility-test"), CampusId("lianhuajie"))
    private val clock: Clock = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC)

    @Before fun setMainDispatcher() { Dispatchers.setMain(dispatcher) }
    @After fun resetMainDispatcher() { Dispatchers.resetMain() }

    @Test
    fun initialListPreservesContestedStatesAndNeverCollapsesThemToConsensus() = runTest {
        val fake = FakeFacilityRadarRepository()
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = clock, enableExpiryProjection = false)
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(FacilityRadarStatus.CONTENT, state.status)
        assertEquals(2, state.entries.size)
        val contested = state.entries.single { it.placeRef == "haut/lianhuajie/facility/study-a" }
        assertTrue(contested.primaryContested)
        assertTrue(contested.statuses.single().divergenceLabel?.contains("空闲") == true)
        assertTrue(contested.statuses.single().divergenceLabel?.contains("拥挤") == true)
        assertTrue(contested.statuses.single().divergenceLabel?.contains("云端快照计数") == true)
        assertTrue(contested.statuses.single().divergenceLabel?.contains("非当前精确值") == true)
        assertTrue(contested.statuses.single().reportCountLabel.contains("云端快照计数"))
        assertTrue(contested.statuses.single().reportCountLabel.contains("非当前精确值"))
        assertTrue(contested.statuses.single().provenanceLabel.contains("非官方实时"))
    }

    @Test
    fun ttlExpiredCloudSnapshotProjectsUnknownLocally() = runTest {
        val fake = FakeFacilityRadarRepository().apply { expireWasherStatus = true }
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = clock, enableExpiryProjection = false)
        advanceUntilIdle()
        val washer = viewModel.uiState.value.entries.single { it.placeRef == "haut/lianhuajie/facility/washer-a" }

        assertTrue(washer.primaryUnknown)
        assertTrue(washer.primaryStatusLabel.contains("未知"))
        assertTrue(washer.statuses.single().unknownReasonLabel?.contains("过期") == true)
    }

    @Test
    fun correctionSubmissionIsExplicitAndAppendOnly() = runTest {
        val fake = FakeFacilityRadarRepository()
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = clock, enableExpiryProjection = false)
        advanceUntilIdle()
        viewModel.dispatch(FacilityRadarUiAction.CorrectionStarted("report-original"))
        viewModel.dispatch(FacilityRadarUiAction.ReportMetricSelected("OPERATION"))
        viewModel.dispatch(FacilityRadarUiAction.ReportStateSelected("OUT_OF_SERVICE"))
        viewModel.dispatch(FacilityRadarUiAction.ReportNoteChanged("更正：机器仍停用"))
        viewModel.dispatch(FacilityRadarUiAction.SubmitReportClicked)
        advanceUntilIdle()

        assertEquals("report-original", fake.lastCorrectsReportId)
        assertEquals("haut/lianhuajie/facility/washer-a", fake.lastReportPlaceRef)
        assertEquals(FacilityObservationState.OUT_OF_SERVICE, fake.lastReportState)
        assertTrue(viewModel.uiState.value.notice?.contains("纠错已追加") == true)
    }

    @Test
    fun favoriteAndManualTimerPersistThroughRepositoryStore() = runTest {
        val fake = FakeFacilityRadarRepository()
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = clock, enableExpiryProjection = false)
        advanceUntilIdle()
        viewModel.dispatch(FacilityRadarUiAction.FavoriteToggled("haut/lianhuajie/facility/washer-a"))
        advanceUntilIdle()
        viewModel.dispatch(FacilityRadarUiAction.StartTimerClicked)
        assertTrue(fake.timerList.isEmpty())
        viewModel.dispatch(FacilityRadarUiAction.SaveTimerClicked)
        advanceUntilIdle()

        assertTrue(fake.favoriteSet.contains("haut/lianhuajie/facility/washer-a"))
        assertEquals(1, fake.timerList.size)
        assertTrue(viewModel.uiState.value.timers.single().label.contains("手动计时"))
        assertFalse(viewModel.uiState.value.timers.single().label.contains("设备真实剩余"))
    }

    @Test
    fun subscribeAndFlagAreExplicitUserActions() = runTest {
        val fake = FakeFacilityRadarRepository()
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = clock, enableExpiryProjection = false)
        advanceUntilIdle()

        viewModel.dispatch(FacilityRadarUiAction.SubscribeClicked)
        advanceUntilIdle()
        assertEquals("haut/lianhuajie/facility/washer-a", fake.lastSubscribePlaceRef)
        assertEquals(FacilityStatusMetric.entries.toSet(), fake.lastSubscribeMetrics)
        assertTrue(viewModel.uiState.value.detail?.subscriptionId == "subscription-test")

        viewModel.dispatch(FacilityRadarUiAction.FlagReportClicked("report-original"))
        advanceUntilIdle()
        assertEquals("report-original", fake.lastFlaggedReportId)
        assertEquals("INCORRECT", fake.lastFlagReason)
    }

    @Test
    fun unverifiableCloudCoverageIsNotRenderedAsNoRecentReports() = runTest {
        val fake = FakeFacilityRadarRepository().apply { markStudyUnverifiable = true }
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = clock, enableExpiryProjection = false)
        advanceUntilIdle()
        val study = viewModel.uiState.value.entries.single { it.placeRef == "haut/lianhuajie/facility/study-a" }

        assertTrue(study.cloudUnverifiable)
        assertTrue(study.primaryStatusLabel.contains("云端未返回/未登记"))
        assertFalse(study.primaryStatusLabel.contains("无近期上报"))
    }

    @Test
    fun uncertainReportRetryKeepsObservationAndSelectionChangesCancelQueuedWrites() = runTest {
        val mutableClock = MutableClock(clock.instant(), zone)
        val fake = FakeFacilityRadarRepository().apply { failNextReport = true }
        val vm = FacilityRadarViewModel({ fake }, mutableClock, false)
        advanceUntilIdle()
        vm.dispatch(FacilityRadarUiAction.ReportStateSelected("OUT_OF_SERVICE"))
        vm.dispatch(FacilityRadarUiAction.ReportNoteChanged("卡纸"))
        vm.dispatch(FacilityRadarUiAction.SubmitReportClicked)
        advanceUntilIdle()
        mutableClock.now = mutableClock.now.plusSeconds(30)
        vm.dispatch(FacilityRadarUiAction.SubmitReportClicked)
        advanceUntilIdle()
        assertEquals(listOf(clock.instant(), clock.instant()), fake.observations)
        vm.dispatch(FacilityRadarUiAction.SubmitReportClicked)
        vm.dispatch(FacilityRadarUiAction.FacilitySelected("haut/lianhuajie/facility/study-a"))
        advanceUntilIdle()
        assertEquals(2, fake.observations.size)
    }

    @Test
    fun missingPlaceCannotBeWrittenEvenByDispatchingActionsDirectly() = runTest {
        val fake = FakeFacilityRadarRepository().apply { markStudyUnverifiable = true }
        val vm = FacilityRadarViewModel({ fake }, clock, false)
        advanceUntilIdle()
        vm.dispatch(FacilityRadarUiAction.FacilitySelected("haut/lianhuajie/facility/study-a"))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.writesEnabled)
        vm.dispatch(FacilityRadarUiAction.SubscribeClicked)
        advanceUntilIdle()
        vm.dispatch(FacilityRadarUiAction.SubmitReportClicked)
        advanceUntilIdle()
        assertTrue(fake.subscribeKeys.isEmpty())
        assertEquals(null, fake.lastReportPlaceRef)
        vm.dispatch(FacilityRadarUiAction.FavoriteToggled("haut/lianhuajie/facility/study-a"))
        advanceUntilIdle()
        assertTrue("haut/lianhuajie/facility/study-a" in fake.favoriteSet)
    }

    @Test
    fun verifiedAndFavoriteFiltersUseTheSameDirectoryAsTheMap() = runTest {
        val fake = FakeFacilityRadarRepository().apply { markStudyUnverifiable = true }
        val vm = FacilityRadarViewModel({ fake }, clock, false)
        advanceUntilIdle()
        vm.dispatch(FacilityRadarUiAction.VerifiedOnlyToggled)
        val ref = vm.uiState.value.entries.single().placeRef
        assertTrue(ref.endsWith("washer-a"))
        vm.dispatch(FacilityRadarUiAction.FavoriteToggled(ref))
        advanceUntilIdle()
        vm.dispatch(FacilityRadarUiAction.VerifiedOnlyToggled)
        vm.dispatch(FacilityRadarUiAction.FavoritesOnlyToggled)
        vm.dispatch(FacilityRadarUiAction.ViewModeSelected(cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarViewMode.MAP))
        assertEquals(ref, vm.uiState.value.entries.single().placeRef)
    }

    @Test
    fun offlineKeepsOnlyCurrentSessionSummaryAndCannotSubmitOrSubscribe() = runTest {
        val fake = FakeFacilityRadarRepository()
        val vm = FacilityRadarViewModel({ fake }, clock, false)
        advanceUntilIdle()
        fake.offline = true
        vm.dispatch(FacilityRadarUiAction.RetryClicked)
        advanceUntilIdle()
        assertEquals(FacilityRadarStatus.OFFLINE, vm.uiState.value.status)
        assertTrue(vm.uiState.value.notice.orEmpty().contains("上次联网核对"))
        assertTrue(vm.uiState.value.entries.first().statuses.isNotEmpty())
        assertFalse(vm.uiState.value.writesEnabled)
        assertTrue(vm.uiState.value.detail?.reports.orEmpty().isEmpty())
        fake.authenticationRequired = true
        vm.dispatch(FacilityRadarUiAction.RetryClicked)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.entries.all { it.statuses.isEmpty() })
    }

    @Test
    fun correctionKeepsItsOriginalMetricAndCannotFollowASelectionChange() = runTest {
        val fake = FakeFacilityRadarRepository()
        val vm = FacilityRadarViewModel({ fake }, clock, false)
        advanceUntilIdle()
        vm.dispatch(FacilityRadarUiAction.ReportMetricSelected("ACCESS"))
        vm.dispatch(FacilityRadarUiAction.CorrectionStarted("report-original"))
        vm.dispatch(FacilityRadarUiAction.ReportMetricSelected("SAFETY"))
        assertEquals("OPERATION", vm.uiState.value.reportMetric)
        vm.dispatch(FacilityRadarUiAction.ReportNoteChanged("只属于原设施"))
        vm.dispatch(FacilityRadarUiAction.FacilitySelected("haut/lianhuajie/facility/study-a"))
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.detail?.correctionTargetReportId)
        assertTrue(vm.uiState.value.reportNote.isEmpty())
        vm.dispatch(FacilityRadarUiAction.CorrectionStarted("report-original"))
        assertEquals(null, vm.uiState.value.detail?.correctionTargetReportId)
    }

    @Test
    fun subscriptionRetryReusesKeyButCancelAndResubscribeUsesNewLogicalKey() = runTest {
        val fake = FakeFacilityRadarRepository().apply { failNextSubscribe = true }
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = clock, enableExpiryProjection = false)
        advanceUntilIdle()

        viewModel.dispatch(FacilityRadarUiAction.SubscribeClicked)
        advanceUntilIdle()
        viewModel.dispatch(FacilityRadarUiAction.SubscribeClicked)
        advanceUntilIdle()
        assertEquals(2, fake.subscribeKeys.size)
        assertEquals(fake.subscribeKeys[0], fake.subscribeKeys[1])
        assertEquals(fake.committedSubscriptionIdByKey[fake.subscribeKeys[0]], fake.successfulSubscriptionIds.single())

        viewModel.dispatch(FacilityRadarUiAction.UnsubscribeClicked)
        advanceUntilIdle()
        viewModel.dispatch(FacilityRadarUiAction.SubscribeClicked)
        advanceUntilIdle()
        assertEquals(3, fake.subscribeKeys.size)
        assertTrue(fake.subscribeKeys[2] != fake.subscribeKeys[1])
        assertEquals(2, fake.successfulSubscriptionIds.size)
        assertTrue(fake.successfulSubscriptionIds[0] != fake.successfulSubscriptionIds[1])
    }

    @Test
    fun pageAutomaticallyProjectsContestedExpiryThenUnknown() = runTest {
        val mutableClock = MutableClock(Instant.parse("2026-11-28T12:00:00Z"), zone)
        val fake = FakeFacilityRadarRepository()
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = mutableClock, enableExpiryProjection = true)
        runCurrent()
        val studyRef = "haut/lianhuajie/facility/study-a"
        assertTrue(viewModel.uiState.value.entries.single { it.placeRef == studyRef }.primaryContested)

        mutableClock.now = Instant.parse("2026-11-28T12:06:00Z")
        advanceTimeBy(5 * 60_000L + 1L)
        runCurrent()
        val afterQuietExpired = viewModel.uiState.value.entries.single { it.placeRef == studyRef }
        assertFalse(afterQuietExpired.primaryContested)
        assertTrue(afterQuietExpired.primaryStatusLabel.contains("拥挤"))

        mutableClock.now = Instant.parse("2026-11-28T12:11:00Z")
        advanceTimeBy(5 * 60_000L)
        runCurrent()
        val afterAllExpired = viewModel.uiState.value.entries.single { it.placeRef == studyRef }
        assertTrue(afterAllExpired.primaryUnknown)
        assertTrue(afterAllExpired.primaryStatusLabel.contains("未知"))

        // 让其他 metric 的未来到期任务也全部耗尽，避免 ViewModelScope 延迟 job 挂在 runTest 尾部。
        mutableClock.now = Instant.parse("2026-11-30T00:00:00Z")
        advanceUntilIdle()
    }

    @Test
    fun authenticationRequiredMapsToNeedsLogin() = runTest {
        val fake = FakeFacilityRadarRepository().apply { authenticationRequired = true }
        val viewModel = FacilityRadarViewModel(repositoryFactory = { fake }, clock = clock, enableExpiryProjection = false)
        advanceUntilIdle()
        assertEquals(FacilityRadarStatus.NEEDS_LOGIN, viewModel.uiState.value.status)
    }

    @Test
    fun legacyCloud404RouteNotFoundAnd501RenderChineseUnsupportedState() = runTest {
        val responses = listOf(
            CommunityHttpResponse(
                404,
                """{"ok":false,"code":"NOT_FOUND","request_id":"req-legacy-place","error":{"code":"NOT_FOUND","message":"Route not found: GET /api/v1/places/status"}}""",
            ),
            CommunityHttpResponse(
                501,
                """{"ok":false,"code":"FEATURE_NOT_ENABLED","request_id":"req-501-place","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}""",
            ),
        )
        val sampleCatalog = FakeFacilityRadarRepository().catalogEntries()
        val memoryStores = FacilityLocalStores(
            favorites = object : FacilityFavoritesStore {
                override suspend fun read(): Set<String> = emptySet()
                override suspend fun write(favorites: Set<String>) = Unit
            },
            timers = object : FacilityTimerStore {
                override suspend fun read(): List<FacilityTimer> = emptyList()
                override suspend fun write(timers: List<FacilityTimer>) = Unit
            },
        )
        for (response in responses) {
            val client = CommunityClient(
                baseUrl = "https://cloud.example.test",
                scope = scope,
                sessionSnapshotProvider = { CommunitySessionSnapshot("synthetic-token", null) },
                featureGate = CommunityFeatureGate.ENABLED,
                transport = object : CommunityTransport {
                    override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse = response
                },
                clock = clock,
            )
            val repository = CommunityFacilityRadarRepository(
                client = client,
                catalog = sampleCatalog,
                localStores = memoryStores,
                scope = scope,
                zone = zone,
                timerSync = { FacilityTimerSnapshot(emptyList(), FacilityReminderAvailability.READY) },
            )
            val viewModel = FacilityRadarViewModel(repositoryFactory = { repository }, clock = clock, enableExpiryProjection = false)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(FacilityRadarStatus.UNSUPPORTED, state.status)
            assertEquals("设施状态能力未开启", state.errorMessage)
            assertFalse(state.errorMessage.orEmpty().contains("Route not found"))
        }
    }

    private class MutableClock(var now: Instant, private val zoneId: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zoneId
        override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
        override fun instant(): Instant = now
    }

    private inner class FakeFacilityRadarRepository : FacilityRadarRepository {
        override val scope: SchoolAccountScope = this@FacilityRadarViewModelTest.scope
        override val zone: ZoneId = this@FacilityRadarViewModelTest.zone
        var offline = false
        var authenticationRequired = false
        var expireWasherStatus = false
        var markStudyUnverifiable = false
        val observations = mutableListOf<Instant>()
        var failNextReport = false
        var failNextSubscribe = false
        var lastCorrectsReportId: String? = null
        var lastReportPlaceRef: String? = null
        var lastReportState: FacilityObservationState? = null
        var favoriteSet = emptySet<String>()
        var timerList = emptyList<FacilityTimer>()
        var lastSubscribePlaceRef: String? = null
        var lastSubscribeMetrics: Set<FacilityStatusMetric> = emptySet()
        val subscribeKeys = mutableListOf<String>()
        val successfulSubscriptionIds = mutableListOf<String>()
        val committedSubscriptionIdByKey = mutableMapOf<String, String>()
        private val subscriptionsByIdempotencyKey = mutableMapOf<String, FacilityStatusSubscription>()
        private var subscriptionSequence = 0
        var lastFlaggedReportId: String? = null
        var lastFlagReason: String? = null
        private val graphProvenance = LegacyCampusGraphMigration.migrateHautLegacySnapshot().facilities().first().provenance
        private val entries = listOf(
            entry("haut/lianhuajie/facility/washer-a", "洗衣房 A", "washer", 34.830, 113.540),
            entry("haut/lianhuajie/facility/study-a", "自习空间 A", "study", 34.831, 113.541),
        )
        private val originalReport = FacilityPlaceReport(
            reportId = "report-original", placeRef = "haut/lianhuajie/facility/washer-a", schoolId = "haut", campusId = "lianhuajie", placeType = "facility",
            metric = FacilityStatusMetric.OPERATION, state = FacilityObservationState.WORKING,
            observedAt = Instant.parse("2026-11-28T10:00:00Z"), reportedAt = Instant.parse("2026-11-28T10:01:00Z"), expiresAt = Instant.parse("2026-11-29T10:00:00Z"),
            ttlSeconds = 86400, reportKind = FacilityReportKind.OBSERVATION, correctsReportId = null, correctedByReportIds = emptyList(), reporterAlias = "校园同学A", isOwnReport = false,
            note = null, moderationState = cn.edu.haut.campus.core.facility.FacilityModerationState.VISIBLE, aggregationEligible = true,
        )

        private fun entry(ref: String, name: String, type: String, lat: Double, lng: Double) = FacilityCatalogEntry(
            placeRef = ref, name = name, typeKey = type, typeLabel = if (type == "washer") "洗衣机" else "学习空间", campusId = "lianhuajie", campusName = "莲花街校区",
            buildingName = "测试楼", floorLabel = "1F", roomName = null, locationLabel = "莲花街校区 · 测试楼", location = GeoPoint(lat, lng), openingHours = null,
            capabilities = if (type == "washer") setOf("laundry") else emptySet(), priceLabel = null, paymentLabel = null, instructions = null, catalogItemCount = 0, provenance = graphProvenance,
        )

        override suspend fun catalogEntries(): List<FacilityCatalogEntry> = entries
        override suspend fun queryStatuses(placeRefs: List<String>): CommunityResult<FacilityStatusQueryResult> {
            if (authenticationRequired) return CommunityResult.AuthenticationRequired
            if (offline) return CommunityResult.Failure(cn.edu.haut.campus.core.community.CommunityError(
                kind = cn.edu.haut.campus.core.community.CommunityErrorKind.NETWORK,
                code = "NETWORK_UNAVAILABLE", message = "离线", retryable = true
            ))
            val visible = listOf(status("haut/lianhuajie/facility/washer-a", if (expireWasherStatus) expiredOperation() else operationWorking()), status("haut/lianhuajie/facility/study-a", contestedOccupancy()))
            return success(FacilityStatusQueryResult(
                statuses = if (markStudyUnverifiable) visible.filter { it.placeRef != "haut/lianhuajie/facility/study-a" } else visible,
                unverifiablePlaceRefs = if (markStudyUnverifiable) setOf("haut/lianhuajie/facility/study-a") else emptySet(),
            ))
        }
        override suspend fun listReports(placeRef: String): CommunityResult<List<FacilityPlaceReport>> = success(if (placeRef.endsWith("washer-a")) listOf(originalReport) else emptyList())
        override suspend fun listSubscriptions(): CommunityResult<List<FacilityStatusSubscription>> = success(emptyList())
        override suspend fun submitReport(placeRef: String, metric: FacilityStatusMetric, state: FacilityObservationState, observedAt: Instant, correctsReportId: String?, note: String?): CommunityResult<FacilityPlaceReport> {
            observations += observedAt
            if (failNextReport) {
                failNextReport = false
                return CommunityResult.Failure(cn.edu.haut.campus.core.community.CommunityError(
                    cn.edu.haut.campus.core.community.CommunityErrorKind.NETWORK, "NETWORK_UNAVAILABLE", "结果待核对", retryable = true
                ))
            }
            lastReportPlaceRef = placeRef; lastReportState = state; lastCorrectsReportId = correctsReportId
            return success(originalReport.copy(reportId = "report-new", state = state, reportKind = if (correctsReportId == null) FacilityReportKind.OBSERVATION else FacilityReportKind.CORRECTION, correctsReportId = correctsReportId, note = note))
        }
        override suspend fun subscribe(placeRef: String, metrics: Set<FacilityStatusMetric>, idempotencyKey: String): CommunityResult<FacilityStatusSubscription> {
            lastSubscribePlaceRef = placeRef; lastSubscribeMetrics = metrics; subscribeKeys += idempotencyKey
            val subscription = subscriptionsByIdempotencyKey.getOrPut(idempotencyKey) {
                subscriptionSequence += 1
                val suffix = if (subscriptionSequence == 1) "" else "-" + subscriptionSequence
                val id = "subscription-test" + suffix
                committedSubscriptionIdByKey[idempotencyKey] = id
                FacilityStatusSubscription(id, "haut", placeRef, metrics, "IN_APP_NOTIFICATION", "ACTIVE", clock.instant(), clock.instant(), null)
            }
            if (failNextSubscribe) {
                failNextSubscribe = false
                // 服务端已提交但响应丢失的 replay 形态：同键重试必须拿回同一条订阅。
                return CommunityResult.Failure(cn.edu.haut.campus.core.community.CommunityError(cn.edu.haut.campus.core.community.CommunityErrorKind.NETWORK, "NETWORK_UNAVAILABLE", "网络失败，结果未知", retryable = true))
            }
            successfulSubscriptionIds += subscription.subscriptionId
            return success(subscription)
        }
        override suspend fun unsubscribe(subscriptionId: String): CommunityResult<Unit> = success(Unit)
        override suspend fun flagReport(reportId: String, reason: String, detail: String?): CommunityResult<Unit> {
            lastFlaggedReportId = reportId; lastFlagReason = reason
            return success(Unit)
        }
        override suspend fun favorites(): Set<String> = favoriteSet
        override suspend fun writeFavorites(favorites: Set<String>) { favoriteSet = favorites }
        override suspend fun syncTimers(edit: ((List<FacilityTimer>) -> List<FacilityTimer>)?): FacilityTimerSnapshot {
            timerList = edit?.invoke(timerList) ?: timerList
            return FacilityTimerSnapshot(timerList, FacilityReminderAvailability.READY)
        }

        private fun <T> success(value: T): CommunityResult.Success<T> = CommunityResult.Success(
            value = value,
            provenance = DataProvenance("test", scope.schoolId, scope.accountId, "fake", null, null, SnapshotCompleteness.COMPLETE, VerificationLevel.SOURCE_CONFIRMED, 1, null),
            staleness = Staleness.FRESH,
        )
        private fun status(placeRef: String, template: FacilityPlaceStatus): FacilityPlaceStatus = template.copy(placeRef = placeRef)
        private fun operationWorking(): FacilityPlaceStatus = baseStatus(FacilityEffectiveState.WORKING, emptyList(), null, Instant.parse("2026-11-29T10:00:00Z"))
        private fun expiredOperation(): FacilityPlaceStatus = baseStatus(FacilityEffectiveState.WORKING, emptyList(), null, Instant.parse("2026-11-28T11:00:00Z"))
        private fun contestedOccupancy(): FacilityPlaceStatus = baseStatus(
            FacilityEffectiveState.CONTESTED,
            listOf(
                FacilityStatusDivergence(FacilityObservationState.QUIET, 1, 1, Instant.parse("2026-11-28T11:35:00Z")),
                FacilityStatusDivergence(FacilityObservationState.CROWDED, 2, 2, Instant.parse("2026-11-28T11:40:00Z")),
            ),
            null,
            Instant.parse("2026-11-28T12:20:00Z"),
            metric = FacilityStatusMetric.OCCUPANCY,
        )
        private fun baseStatus(
            effective: FacilityEffectiveState,
            divergent: List<FacilityStatusDivergence>,
            unknown: FacilityUnknownReason?,
            expiresAt: Instant?,
            metric: FacilityStatusMetric = FacilityStatusMetric.OPERATION,
        ) = FacilityPlaceStatus(
            placeRef = "haut/lianhuajie/facility/washer-a", schoolId = "haut", campusId = "lianhuajie", placeType = "facility", metric = metric,
            effectiveState = effective, divergentStates = divergent, activeReportCount = if (divergent.isEmpty()) 1 else 3, reporterCount = if (divergent.isEmpty()) 1 else 3,
            latestReportedAt = Instant.parse("2026-11-28T11:00:00Z"), expiresAt = expiresAt, ttlSeconds = metric.ttlSeconds, aggregationRevision = 1,
            aggregationAlgorithm = "LATEST_PER_REPORTER_ANY_DIVERGENCE_CONTESTED_V1", unknownReason = unknown,
            provenanceKind = FacilityStatusProvenanceKind.USER_REPORTED, provenanceFreshness = FacilityStatusFreshness.FRESH, provenanceSourceCount = 1, provenanceLatestReportedAt = Instant.parse("2026-11-28T11:00:00Z"),
        )
    }
}