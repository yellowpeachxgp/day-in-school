package cn.edu.haut.campus.core.database

import androidx.room.Room
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class BookingDispatchExclusiveClaimDaoTest {
    private lateinit var database: HautDatabase
    private lateinit var dao: CloudAndParcelDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            HautDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()
        dao = database.cloudAndParcelDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `first claim atomically acquires exclusive ownership and blocks second caller while allowing same-attempt retry`() = runBlocking {
        val planId = "plan_exclusive_claim_01"
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = planId,
                schoolId = "haut",
                executionMode = "LOCAL_ASSISTED",
                targetLocalDate = "2026-11-11",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "ARMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "05桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 0L,
                paymentState = "NOT_REQUIRED",
                status = "FINAL_CHECK_OK",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = null,
                createdAtEpochMillis = 500L,
                updatedAtEpochMillis = 2_000L
            )
        )

        // 1. Alarm caller claims first -> succeeds (1)
        val alarmClaim = dao.claimBookingPlanForDispatch(
            planId = planId,
            expectedExecutionMode = "LOCAL_ASSISTED",
            expectedGeneration = 1, expectedFireAtEpochMillis = 3_000L,
            attemptId = "att_alarm_001",
            nowEpochMillis = 3_001L
        )
        assertEquals(1, alarmClaim)

        // 2. Concurrent UI caller attempts to claim the same plan & generation -> MUST fail (0)
        val uiDuplicateClaim = dao.claimBookingPlanForDispatch(
            planId = planId,
            expectedExecutionMode = "LOCAL_ASSISTED",
            expectedGeneration = 1, expectedFireAtEpochMillis = 3_000L,
            attemptId = "att_ui_002",
            nowEpochMillis = 3_002L
        )
        assertEquals(0, uiDuplicateClaim)

        // Even repeating first-time claim with the same attemptId MUST fail (0) once EXECUTING
        val repeatInitialClaim = dao.claimBookingPlanForDispatch(
            planId = planId,
            expectedExecutionMode = "LOCAL_ASSISTED",
            expectedGeneration = 1, expectedFireAtEpochMillis = 3_000L,
            attemptId = "att_alarm_001",
            nowEpochMillis = 3_003L
        )
        assertEquals(0, repeatInitialClaim)

        // 3. Retry / candidate wave check only succeeds for the winning attemptId ("att_alarm_001")
        assertEquals(
            0,
            dao.retryBookingPlanDispatchForAttempt(
                planId = planId,
                expectedExecutionMode = "LOCAL_ASSISTED",
                expectedGeneration = 1, expectedFireAtEpochMillis = 3_000L,
                attemptId = "att_ui_002",
                nowEpochMillis = 3_004L
            )
        )
        assertEquals(
            1,
            dao.retryBookingPlanDispatchForAttempt(
                planId = planId,
                expectedExecutionMode = "LOCAL_ASSISTED",
                expectedGeneration = 1, expectedFireAtEpochMillis = 3_000L,
                attemptId = "att_alarm_001",
                nowEpochMillis = 3_005L
            )
        )
        assertEquals(
            1,
            dao.isBookingPlanOwnedByAttempt(
                planId = planId,
                expectedExecutionMode = "LOCAL_ASSISTED",
                expectedGeneration = 1, expectedFireAtEpochMillis = 3_000L,
                attemptId = "att_alarm_001"
            )
        )
        assertEquals(
            0,
            dao.isBookingPlanOwnedByAttempt(
                planId = planId,
                expectedExecutionMode = "LOCAL_ASSISTED",
                expectedGeneration = 1, expectedFireAtEpochMillis = 3_000L,
                attemptId = "att_ui_002"
            )
        )

        // 4. Queued cancel SQL refuses to overwrite an already-claimed DISPATCH_INTENT:<attemptId> row as CANCELLED
        val queuedCancelWhileExecuting = dao.cancelQueuedBookingPlanAtomically(
            planId = planId,
            diagnosticMessage = "不应直接标为未派发取消",
            nowEpochMillis = 3_006L
        )
        assertEquals(0, queuedCancelWhileExecuting)

        // 5. Once cancelled mid-flight (generation incremented + DELEGATION_STOPPED_RESULT_UNKNOWN), winning attempt can no longer retry
        val current = dao.getLibraryBookingPlanById(planId)!!
        dao.upsertLibraryBookingPlan(
            current.copy(
                status = "DELEGATION_STOPPED_RESULT_UNKNOWN",
                fireStatus = "DELEGATION_STOPPED_RESULT_UNKNOWN",
                generation = current.generation + 1,
                stateVersion = current.stateVersion + 1
            )
        )
        assertEquals(
            0,
            dao.retryBookingPlanDispatchForAttempt(
                planId = planId,
                expectedExecutionMode = "LOCAL_ASSISTED",
                expectedGeneration = 1, expectedFireAtEpochMillis = 3_000L,
                attemptId = "att_alarm_001",
                nowEpochMillis = 3_007L
            )
        )
    }

    @Test
    fun `logout and account switch scrub unlocked ON_REQUEST contacts so offline guest and account B cannot read or copy them`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dataStoreFile = java.io.File.createTempFile("moments_logout_switch_", ".preferences_pb")
        dataStoreFile.deleteOnExit()
        val testDataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined),
            produceFile = { dataStoreFile }
        )
        val storage = isolatedAccountStoragePartition("test-moments-isolation-profile")
        val profileEntity = AccountProfileEntity(
            id = "test-moments-isolation-profile",
            accountId = "acct-moments-01",
            schoolId = "haut",
            schoolName = "河南工业大学",
            province = "河南省",
            city = "郑州市",
            campusId = "lianhuajie",
            campusName = "莲花街校区",
            timeZoneId = "Asia/Shanghai",
            label = "测试档案",
            isLegacy = false,
            databaseName = storage.databaseName,
            preferencesName = storage.preferencesName,
            createdAtEpochMs = 1_000L
        )
        val repo = CampusRepository(
            appContext = context,
            database = database,
            preferences = testDataStore,
            accountProfile = profileEntity
        ).also { it.activateSession(1L) }

        val unlockedSnapshotForAccountA = """
            {
              "updated_at": "2026-11-10T01:30:00Z",
              "posts": [
                {
                  "id": "mp_on_request_secret",
                  "type": "LOST",
                  "title": "遗失校园一卡通",
                  "category": "证件",
                  "campus": "莲花街校区",
                  "location": "31号楼",
                  "description": "蓝色卡套",
                  "contact": "微信: secret_wx_for_account_A",
                  "contact_visibility": "ON_REQUEST",
                  "has_protected_contact": false,
                  "is_owner": true,
                  "can_manage": true,
                  "viewer_role": "OWNER",
                  "comments": [
                    {
                      "id": "mc_priv_1",
                      "author_name": "旧版私密留言",
                      "content": "【私密联系发起人】13900009999",
                      "contact_hint": "13900009999"
                    }
                  ]
                },
                {
                  "id": "mp_public_open",
                  "type": "FOUND",
                  "title": "招领雨伞",
                  "category": "水杯雨伞",
                  "campus": "莲花街校区",
                  "location": "二楼大厅",
                  "description": "灰色折叠伞",
                  "contact": "QQ: 66778899",
                  "contact_visibility": "PUBLIC",
                  "has_protected_contact": false,
                  "is_owner": false,
                  "can_manage": false,
                  "viewer_role": "AUTHENTICATED",
                  "comments": []
                }
              ]
            }
        """.trimIndent()

        // 1. Account A logs in and caches Moments snapshot with unlocked ON_REQUEST contact
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_A",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_A",
                displayName = "User A",
                peachBalanceMicropeach = 0L,
                holdSupported = false,
                accessToken = "ctseal1:token_user_A",
                refreshToken = "ctseal1:refresh_user_A",
                linkedAtEpochMillis = 2_000L
            )
        )
        val rawMomentsKey = androidx.datastore.preferences.core.stringPreferencesKey("cloud_moments_snapshot_json_v1")
        val rawMyPostIdsKey = androidx.datastore.preferences.core.stringPreferencesKey("moments_my_post_ids_v1")
        testDataStore.updateData { prefs ->
            prefs.toMutablePreferences().apply {
                this[rawMomentsKey] = unlockedSnapshotForAccountA
                this[rawMyPostIdsKey] = "mp_on_request_secret"
            }
        }

        val stateForA = repo.campusServicesRepository.preferencesFlow.first().campusMomentsSnapshot
        val secretPostForA = stateForA.posts.first { it.id == "mp_on_request_secret" }
        assertEquals("微信: secret_wx_for_account_A", secretPostForA.contact)
        org.junit.Assert.assertTrue(secretPostForA.canViewerReadRealContact)
        org.junit.Assert.assertTrue(secretPostForA.isOwner)

        // 2. Account A logs out -> offline guest opens Moments: restricted contact & owner role MUST be scrubbed!
        repo.cloudIdentityRepository.unlinkXpeachCloudAccountAndRevokeCloudPlans()
        val guestStateOffline = repo.campusServicesRepository.preferencesFlow.first().campusMomentsSnapshot
        val secretPostForGuest = guestStateOffline.posts.first { it.id == "mp_on_request_secret" }
        val publicPostForGuest = guestStateOffline.posts.first { it.id == "mp_public_open" }

        assertEquals("需发起联系/认领申请后查看", secretPostForGuest.contact)
        org.junit.Assert.assertFalse(secretPostForGuest.canViewerReadRealContact)
        org.junit.Assert.assertFalse(secretPostForGuest.isOwner)
        org.junit.Assert.assertFalse(secretPostForGuest.canManage)
        org.junit.Assert.assertTrue(guestStateOffline.myPostIds.isEmpty())
        assertEquals("QQ: 66778899", publicPostForGuest.contact)
        org.junit.Assert.assertTrue(publicPostForGuest.canViewerReadRealContact)

        val storedJsonAfterLogout = testDataStore.data.first()[rawMomentsKey].orEmpty()
        org.junit.Assert.assertFalse(storedJsonAfterLogout.contains("secret_wx_for_account_A"))
        org.junit.Assert.assertFalse(storedJsonAfterLogout.contains("13900009999"))

        // 3. Account A logs back in, caches unlocked contact again, then switches directly to Account B while offline!
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_A",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_A",
                displayName = "User A",
                peachBalanceMicropeach = 0L,
                holdSupported = false,
                accessToken = "ctseal1:token_user_A",
                refreshToken = "ctseal1:refresh_user_A",
                linkedAtEpochMillis = 3_000L
            )
        )
        testDataStore.updateData { prefs ->
            prefs.toMutablePreferences().apply {
                this[rawMomentsKey] = unlockedSnapshotForAccountA
                this[rawMyPostIdsKey] = "mp_on_request_secret"
            }
        }

        // Switch directly to Account B (no logout in between, offline!)
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_B",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_B",
                displayName = "User B",
                peachBalanceMicropeach = 0L,
                holdSupported = false,
                accessToken = "ctseal1:token_user_B",
                refreshToken = "ctseal1:refresh_user_B",
                linkedAtEpochMillis = 4_000L
            )
        )

        val stateForBOffline = repo.campusServicesRepository.preferencesFlow.first().campusMomentsSnapshot
        val secretPostForB = stateForBOffline.posts.first { it.id == "mp_on_request_secret" }
        assertEquals("需发起联系/认领申请后查看", secretPostForB.contact)
        org.junit.Assert.assertFalse(secretPostForB.canViewerReadRealContact)
        org.junit.Assert.assertFalse(secretPostForB.isOwner)
        org.junit.Assert.assertFalse(secretPostForB.canManage)
        org.junit.Assert.assertTrue(stateForBOffline.myPostIds.isEmpty())

        val storedJsonAfterSwitchToB = testDataStore.data.first()[rawMomentsKey].orEmpty()
        org.junit.Assert.assertFalse(storedJsonAfterSwitchToB.contains("secret_wx_for_account_A"))

        // 4. Unlink cloud account MUST preserve DELEGATION_STOPPED_SCHOOL_CONFIRMED & RESULT_UNKNOWN (never overwrite to CANCELLED!),
        //    MANUAL_REMINDER fires as REMINDER_SENT (never CONFIRMED), and wipeAllPersonalData clears Moments cache completely!
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_cloud_stopped_confirmed",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-15",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "05桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = "job_real_uuid_01",
                externalBookingId = "88776655",
                evidenceSha256 = "sha256_proof",
                priceMicropeach = 10_000L,
                paymentState = "HELD_PENDING_REVIEW",
                status = "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                stateVersion = 3,
                generation = 1,
                lastDiagnosticMessage = "委托已停但学校已约成功",
                createdAtEpochMillis = 500L,
                updatedAtEpochMillis = 3_000L,
                repeatDays = 1,
                remainingDays = 0
            )
        )
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_manual_reminder_01",
                schoolId = "haut",
                executionMode = "MANUAL_REMINDER",
                targetLocalDate = "2026-11-16",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1794781800000L,
                finalCheckAtEpochMillis = 1794783300000L,
                fireAtEpochMillis = 1794783600000L,
                precheckStatus = "ARMED",
                finalCheckStatus = "ARMED",
                fireStatus = "ARMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "01桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 0L,
                paymentState = "NOT_REQUIRED",
                status = "ARMED",
                stateVersion = 1,
                generation = 1,
                lastDiagnosticMessage = null,
                createdAtEpochMillis = 500L,
                updatedAtEpochMillis = 500L
            )
        )

        repo.cloudIdentityRepository.unlinkXpeachCloudAccountAndRevokeCloudPlans()
        val stoppedAfterUnlink = dao.getLibraryBookingPlanById("plan_cloud_stopped_confirmed")!!
        assertEquals("DELEGATION_STOPPED_SCHOOL_CONFIRMED", stoppedAfterUnlink.status)
        assertEquals("88776655", stoppedAfterUnlink.externalBookingId)

        // Same-day duplicate booking on 2026-11-15 is STILL blocked after unlink!
        val dupSameDay = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 15),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "02桌 B座"
        )
        org.junit.Assert.assertTrue(dupSameDay.isFailure)

        // MANUAL_REMINDER fires as REMINDER_SENT, NOT CONFIRMED!
        val firedReminder = repo.libraryBookingExecutionEngine.advanceBookingPlanStageAt(
            planId = "plan_manual_reminder_01",
            stage = cn.edu.haut.campus.core.campusservices.TripleScheduleStage.FIRE, nowEpochMillis = 1794783600000L
        ).getOrThrow()
        assertEquals("REMINDER_SENT", firedReminder.status)

        // Wipe removes all Moments snapshot & personal keys from DataStore
        repo.profileDataWiper.wipeAllPersonalData()
        org.junit.Assert.assertEquals(null, testDataStore.data.first()[rawMomentsKey])
    }

    @Test
    fun `upgraded user on 2025-2026-2 rolls over to 2026-2027-1 and single-day cancel after edit replaces override cleanly`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dataStoreFile = java.io.File.createTempFile("haut_term_rollover_", ".preferences_pb")
        dataStoreFile.deleteOnExit()
        val testDataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined),
            produceFile = { dataStoreFile }
        )
        val campusDao = database.campusDao()
        campusDao.upsertBuildings(HautMockSeedData.lianhuajieBuildings.map { it.toEntity() })
        campusDao.upsertBuildingAliases(HautMockSeedData.defaultBuildingAliases.map { it.toEntity() })
        campusDao.upsertPeriodTimes(HautMockSeedData.defaultPeriodTimes.map { it.toEntity() })
        campusDao.upsertTerms(
            listOf(
                cn.edu.haut.campus.core.model.Term(
                    id = "2025-2026-2",
                    academicYear = "2025-2026",
                    termNumber = 2,
                    startDate = java.time.LocalDate.of(2026, 3, 2),
                    weekCount = 20,
                    timeTableId = HautMockSeedData.DEFAULT_TIMETABLE_ID,
                    current = true
                ).toEntity()
            )
        )
        val savedXnmKey = androidx.datastore.preferences.core.stringPreferencesKey("saved_jw_sync_xnm")
        val savedXqmKey = androidx.datastore.preferences.core.stringPreferencesKey("saved_jw_sync_xqm")
        testDataStore.updateData { prefs ->
            prefs.toMutablePreferences().apply {
                this[savedXnmKey] = "2025"
                this[savedXqmKey] = "12"
            }
        }

        val storage = isolatedAccountStoragePartition("prof_rollover_01")
        val repo = CampusRepository(
            appContext = context,
            database = database,
            preferences = testDataStore,
            accountProfile = AccountProfileEntity(
                id = "prof_rollover_01",
                accountId = "acct_rollover_01",
                schoolId = "haut",
                schoolName = "河南工业大学",
                province = "河南省",
                city = "郑州市",
                campusId = "lianhuajie",
                campusName = "莲花街校区",
                timeZoneId = "Asia/Shanghai",
                label = "测试升级账号",
                isLegacy = false,
                databaseName = storage.databaseName,
                preferencesName = storage.preferencesName,
                createdAtEpochMs = 1_000L
            )
        )
        repo.activateSession(1L)
        repo.termRepository.ensureSeasonalTermRolloverIfNeeded(today = java.time.LocalDate.of(2026, 10, 15))

        assertEquals("2026-2027-1", campusDao.getCurrentTerm()?.id)
        assertEquals("2026", testDataStore.data.first()[savedXnmKey])
        assertEquals("3", testDataStore.data.first()[savedXqmKey])

        // Verify single-day edit -> single-day cancel deduplicates override and resolves buildingId
        val activeTerm = campusDao.getCurrentTerm()!!.toDomain()
        val course = cn.edu.haut.campus.core.model.Course(
            id = "c_test_01",
            name = "数据结构",
            teacher = "张老师",
            colorArgb = 0xFF053968,
            source = cn.edu.haut.campus.core.model.CourseSource.MANUAL,
            userModified = true
        )
        val rule1 = cn.edu.haut.campus.core.model.CourseScheduleRule(
            id = "r_test_1_2",
            courseId = course.id,
            termId = activeTerm.id,
            weekday = java.time.DayOfWeek.MONDAY,
            startPeriod = 1,
            endPeriod = 2,
            weeks = setOf(1, 2, 3),
            rawRoom = "莲4号教学楼101",
            buildingId = "b_t4"
        )
        val rule2 = rule1.copy(id = "r_test_3_4", startPeriod = 3, endPeriod = 4)
        campusDao.upsertCourse(course.toEntity())
        campusDao.upsertRules(listOf(rule1.toEntity(), rule2.toEntity()))

        val monday = java.time.LocalDate.of(2026, 9, 7)
        // 1) Single-day room modification resolves buildingId ("莲5号202" -> "b_t5")
        repo.timetableRepository.saveOccurrenceOverride(
            cn.edu.haut.campus.core.model.OccurrenceOverride(
                id = "ov_mod_${monday}_r_test_1_2",
                termId = activeTerm.id,
                courseId = course.id,
                courseRuleId = rule1.id,
                date = monday,
                startPeriod = 1,
                endPeriod = 2,
                room = "5号教学楼202",
                canceled = false,
                reason = "单次调课"
            )
        )
        val afterEdit = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = monday,
            term = activeTerm,
            courses = listOf(course),
            rules = listOf(rule1),
            periodTimes = HautMockSeedData.defaultPeriodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() },
            buildings = HautMockSeedData.lianhuajieBuildings
        )
        assertEquals(1, afterEdit.size)
        assertEquals("b_t5", afterEdit.single().buildingId)

        // 2) Cancel after edit replaces ov_mod_... cleanly so Loop 2 does NOT resurrect it!
        repo.timetableRepository.cancelClassOccurrenceOnDate(
            occ = afterEdit.single(),
            termId = activeTerm.id,
            reason = "单次停课"
        )
        val afterCancel = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = monday,
            term = activeTerm,
            courses = listOf(course),
            rules = listOf(rule1),
            periodTimes = HautMockSeedData.defaultPeriodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() },
            buildings = HautMockSeedData.lianhuajieBuildings
        )
        assertEquals(0, afterCancel.size)

        // 3) Merged 1-4节 occurrence cancels BOTH r_test_1_2 and r_test_3_4 in one action
        val nextMonday = java.time.LocalDate.of(2026, 9, 14)
        val mergedBeforeCancel = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = nextMonday,
            term = activeTerm,
            courses = listOf(course),
            rules = listOf(rule1, rule2),
            periodTimes = HautMockSeedData.defaultPeriodTimes
        )
        assertEquals(1, mergedBeforeCancel.size)
        assertEquals(listOf("r_test_1_2", "r_test_3_4"), mergedBeforeCancel.single().mergedRuleIds)

        repo.timetableRepository.cancelClassOccurrenceOnDate(
            occ = mergedBeforeCancel.single(),
            termId = activeTerm.id,
            reason = "连堂停课"
        )
        val mergedAfterCancel = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = nextMonday,
            term = activeTerm,
            courses = listOf(course),
            rules = listOf(rule1, rule2),
            periodTimes = HautMockSeedData.defaultPeriodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        )
        assertEquals(0, mergedAfterCancel.size)
    }

    @Test
    fun accountSwitchIsolation_localToCloudHandoff_andInFlightStop() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dataStoreFile = java.io.File.createTempFile("booking_handoff_isolation_", ".preferences_pb")
        dataStoreFile.deleteOnExit()
        val testDataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined),
            produceFile = { dataStoreFile }
        )
        val storage = isolatedAccountStoragePartition("prof_handoff_isolation_01")
        val repo = CampusRepository(
            appContext = context,
            database = database,
            preferences = testDataStore,
            accountProfile = AccountProfileEntity(
                id = "prof_handoff_isolation_01",
                accountId = "acct_handoff_01",
                schoolId = "haut",
                schoolName = "河南工业大学",
                province = "河南省",
                city = "郑州市",
                campusId = "lianhuajie",
                campusName = "莲花街校区",
                timeZoneId = "Asia/Shanghai",
                label = "交接与换号隔离测试",
                isLegacy = false,
                databaseName = storage.databaseName,
                preferencesName = storage.preferencesName,
                createdAtEpochMs = 1_000L
            )
        )
        repo.activateSession(1L)

        // Build non-expired synthetic JWTs for user_A and user_B so resolveValidCloudAccessToken accepts them offline
        fun fakeJwt(sub: String): String {
            val header = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
            val payload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"sub":"$sub","exp":4102444800}""".toByteArray())
            return "ctseal1:$header.$payload.sig"
        }
        val jwtA = fakeJwt("cloud_user_A")
        val jwtB = fakeJwt("cloud_user_B")

        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_A",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_A",
                displayName = "User A",
                peachBalanceMicropeach = 50_000L,
                holdSupported = false,
                accessToken = jwtA,
                refreshToken = "ctseal1:ref_A",
                linkedAtEpochMillis = 1_000L
            )
        )

        // --- Item #4: User A has CONFIRMED, RESULT_UNKNOWN, and EXECUTING plans; switching to User B MUST NOT delete User A's records or evidence! ---
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_userA_confirmed",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-21",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "CONFIRMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "01桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = "job_A_conf",
                externalBookingId = "bk_A_990011",
                evidenceSha256 = "sha_A_990011",
                priceMicropeach = 10_000L,
                paymentState = "PAID",
                status = "CONFIRMED",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = "A已确认",
                createdAtEpochMillis = 500L,
                updatedAtEpochMillis = 1_000L,
                repeatDays = 1,
                remainingDays = 0,
                ownerCloudUserId = "cloud_user_A",
                ownerStudentId = "20240001"
            )
        )
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_userA_executing",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-22",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "DISPATCH_INTENT:att_A1",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "02桌 B座",
                allowAlternativeSeat = true,
                cloudJobId = "job_A_exec",
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 10_000L,
                paymentState = "DEBIT_PENDING",
                status = "EXECUTING",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = "A执行中",
                createdAtEpochMillis = 500L,
                updatedAtEpochMillis = 1_000L,
                repeatDays = 2,
                remainingDays = 2,
                ownerCloudUserId = "cloud_user_A",
                ownerStudentId = "20240001"
            )
        )

        // Switch directly from User A to User B!
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_B",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_B",
                displayName = "User B",
                peachBalanceMicropeach = 50_000L,
                holdSupported = false,
                accessToken = jwtB,
                refreshToken = "ctseal1:ref_B",
                linkedAtEpochMillis = 2_000L
            )
        )

        // User B's active UI flow does NOT see User A's plans:
        val visibleForB = repo.libraryBookingPlanRepository.libraryBookingPlansFlow.first()
        org.junit.Assert.assertTrue(visibleForB.none { it.id.startsWith("plan_userA_") })

        // Audit snapshot retains 100% of User A's plans & evidence (EXECUTING transitioned to DELEGATION_STOPPED_RESULT_UNKNOWN, CONFIRMED untouched):
        val auditAll = repo.libraryBookingPlanRepository.getAllLibraryBookingPlansForAuditSnapshot()
        val preservedAConf = auditAll.single { it.id == "plan_userA_confirmed" }
        assertEquals("CONFIRMED", preservedAConf.status)
        assertEquals("bk_A_990011", preservedAConf.externalBookingId)
        assertEquals("sha_A_990011", preservedAConf.evidenceSha256)
        assertEquals("cloud_user_A", preservedAConf.ownerCloudUserId)

        val preservedAExec = auditAll.single { it.id == "plan_userA_executing" }
        assertEquals("DELEGATION_STOPPED_RESULT_UNKNOWN", preservedAExec.status)
        assertEquals("cloud_user_A", preservedAExec.ownerCloudUserId)

        // Restart recovery (rescheduleActiveLocalBookingPlans) preserves both records intact:
        repo.libraryBookingExecutionEngine.rescheduleActiveLocalBookingPlans()
        assertEquals("bk_A_990011", dao.getLibraryBookingPlanById("plan_userA_confirmed")?.externalBookingId)
        assertEquals("DELEGATION_STOPPED_RESULT_UNKNOWN", dao.getLibraryBookingPlanById("plan_userA_executing")?.status)

        // --- Item #5: Local -> Cloud handoff order, failure closure & compensation ---
        val nowCreateMs = java.time.ZonedDateTime.of(2026, 11, 24, 21, 0, 0, 0, java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
        val targetDate25 = java.time.LocalDate.of(2026, 11, 25)

        // 5a: Local in-flight blocks any reservation-flow HTTP; unrelated login bootstrap sync noise is not counted.
        var cloudHttpCalls = 0
        repo.cloudHttpTransportForTest = { _, url, _, _, _ ->
            if (!url.endsWith("/api/v1/sync/snapshot") && !url.endsWith("/api/v1/auth/refresh")) cloudHttpCalls += 1
            throw IllegalStateException("Should not call cloud when local is already dispatched")
        }
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_local_inflight_25",
                schoolId = "haut",
                executionMode = "LOCAL_DEVICE",
                targetLocalDate = "2026-11-25",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = nowCreateMs + 10_000L,
                finalCheckAtEpochMillis = nowCreateMs + 20_000L,
                fireAtEpochMillis = nowCreateMs + 30_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "DISPATCH_INTENT:att_local_25",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "03桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 0L,
                paymentState = "NOT_REQUIRED",
                status = "EXECUTING",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = "本机派发中",
                createdAtEpochMillis = nowCreateMs,
                updatedAtEpochMillis = nowCreateMs
            )
        )
        val blockedByLocalInFlight = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.CLOUD_HOSTED,
            targetDate = targetDate25,
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "03桌 A座",
            nowEpochMillis = nowCreateMs
        )
        org.junit.Assert.assertTrue(blockedByLocalInFlight.isFailure)
        assertEquals(0, cloudHttpCalls)

        // 5b: Queued local plan on 2026-11-26 -> Cloud POST /reservation-plans succeeds on server BUT response drops (timeout), and follow-up snapshot also fails ->
        //     MUST keep local plan CANCELLED and record Cloud RESULT_UNKNOWN (NEVER leaving both local and cloud active!)
        val targetDate26 = java.time.LocalDate.of(2026, 11, 26)
        val localQueued26 = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = targetDate26,
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "06桌 A座",
            nowEpochMillis = nowCreateMs
        ).getOrThrow()
        assertEquals("ARMED", localQueued26.status)

        var localStatusObservedDuringCloudPost = ""
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                // legacy 云端无报价端点：明确 404 → legacy expected-price 路径（读端点不受断网影响，
                // 仍按可达处理以保证流程到达 reservation-plans POST 处再断）
                method == "GET" && url.endsWith("/api/v1/reservation-quote") ->
                    """{"ok":false,"error":{"code":"NOT_FOUND","message":"no such route"}}"""
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"con_B_01","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_B_01"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{"status":"DELEGATED_ACTIVE"}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") -> {
                    // Verify local plan was ALREADY stopped BEFORE Cloud POST /reservation-plans was invoked!
                    localStatusObservedDuringCloudPost =
                        kotlinx.coroutines.runBlocking { dao.getLibraryBookingPlanById(localQueued26.id)?.status.orEmpty() }
                    throw java.net.SocketTimeoutException("Read timed out after server accepted plan")
                }
                else -> throw java.net.SocketTimeoutException("Still offline during reconciliation")
            }
        }
        val lostRespSwitch = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.CLOUD_HOSTED,
            targetDate = targetDate26,
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "06桌 A座",
            nowEpochMillis = nowCreateMs + 1_000L
        )
        org.junit.Assert.assertTrue(lostRespSwitch.isFailure)
        assertEquals("CANCELLED", localStatusObservedDuringCloudPost)
        assertEquals("CANCELLED", dao.getLibraryBookingPlanById(localQueued26.id)?.status)
        val plansOn26 = repo.libraryBookingPlanRepository.libraryBookingPlansFlow.first().filter { it.targetLocalDate == "2026-11-26" }
        val unknownCloud26 = plansOn26.single { it.executionMode == "CLOUD_HOSTED" }
        assertEquals("RESULT_UNKNOWN", unknownCloud26.status)

        // 5c: Queued local plan on 2026-11-27 -> Cloud explicitly rejects with 400 BAD_REQUEST before persisting -> safely compensates & restores local ARMED plan!
        val targetDate27 = java.time.LocalDate.of(2026, 11, 27)
        val localQueued27 = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = targetDate27,
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "08桌 B座",
            nowEpochMillis = nowCreateMs
        ).getOrThrow()
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                // legacy 云端无报价端点：明确 404 → legacy expected-price 路径
                method == "GET" && url.endsWith("/api/v1/reservation-quote") ->
                    """{"ok":false,"error":{"code":"NOT_FOUND","message":"no such route"}}"""
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"con_B_01","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_B_01"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{"status":"DELEGATED_ACTIVE"}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") ->
                    """{"ok":false,"error":{"code":"BAD_REQUEST","message":"invalid slot"}}"""
                else -> """{"ok":true,"data":{}}"""
            }
        }
        val explicitRejectSwitch = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.CLOUD_HOSTED,
            targetDate = targetDate27,
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "08桌 B座",
            nowEpochMillis = nowCreateMs + 2_000L
        )
        org.junit.Assert.assertTrue(explicitRejectSwitch.isFailure)
        assertEquals("ARMED", dao.getLibraryBookingPlanById(localQueued27.id)?.status)

        // --- Item #6: Stopping an EXECUTING plan stops future retries/rollover (DELEGATION_STOPPED_RESULT_UNKNOWN) and NEVER fakes SCHOOL_CANCELLED ---
        val stoppedExec = repo.libraryBookingExecutionEngine.stopInFlightOrQueuedDelegation("plan_local_inflight_25")
        assertEquals("DELEGATION_STOPPED_RESULT_UNKNOWN", stoppedExec?.status)
        assertEquals(0, stoppedExec?.remainingDays)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun mergedCourseEdit_coversAllMergedRuleIds_andUpgradedPeriodTimesBackfill11To12() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dataStoreFile = java.io.File.createTempFile("merged_edit_periods_", ".preferences_pb")
        dataStoreFile.deleteOnExit()
        val testDataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined),
            produceFile = { dataStoreFile }
        )
        val storage = isolatedAccountStoragePartition("prof_merged_periods_01")
        val repo = CampusRepository(
            appContext = context,
            database = database,
            preferences = testDataStore,
            accountProfile = AccountProfileEntity(
                id = "prof_merged_periods_01",
                accountId = "acct_merged_01",
                schoolId = "haut",
                schoolName = "河南工业大学",
                province = "河南省",
                city = "郑州市",
                campusId = "lianhuajie",
                campusName = "莲花街校区",
                timeZoneId = "Asia/Shanghai",
                label = "连堂编辑与11-12节补齐测试",
                isLegacy = false,
                databaseName = storage.databaseName,
                preferencesName = storage.preferencesName,
                createdAtEpochMs = 1_000L
            )
        )
        repo.activateSession(1L)

        val campusDao = database.campusDao()
        // Simulate upgraded user whose DB only had periods 1..10 (with a customized p1 start time 08:25 that must NOT be overwritten!)
        val legacyTenPeriods = HautMockSeedData.defaultPeriodTimes
            .filter { it.periodNo <= 10 }
            .map { if (it.periodNo == 1) it.copy(startLocalTime = java.time.LocalTime.of(8, 25)) else it }
        campusDao.upsertPeriodTimes(legacyTenPeriods.map { it.toEntity() })
        campusDao.upsertBuildings(HautMockSeedData.lianhuajieBuildings.map { it.toEntity() })
        campusDao.upsertBuildingAliases(HautMockSeedData.defaultBuildingAliases.map { it.toEntity() })
        val term = cn.edu.haut.campus.core.model.Term(
            id = "2026-2027-1",
            academicYear = "2026-2027",
            termNumber = 1,
            startDate = java.time.LocalDate.of(2026, 8, 31),
            weekCount = 20,
            timeTableId = HautMockSeedData.DEFAULT_TIMETABLE_ID,
            current = true
        )
        campusDao.upsertTerms(listOf(term.toEntity()))

        // Item #10: Backfill periods 11 & 12 without overwriting customized period 1!
        repo.termRepository.ensureExtendedPeriodTimes11To12IfNeeded()
        val upgradedPeriods = campusDao.observePeriodTimes().first().map { it.toDomain() }.associateBy { it.periodNo }
        assertEquals(12, upgradedPeriods.size)
        assertEquals(java.time.LocalTime.of(8, 25), upgradedPeriods[1]?.startLocalTime)
        assertEquals(java.time.LocalTime.of(21, 15), upgradedPeriods[11]?.startLocalTime)
        assertEquals(java.time.LocalTime.of(22, 50), upgradedPeriods[12]?.endLocalTime)

        // Item #9: Merged 1-4节 course (r_m1: 1-2节 + r_m2: 3-4节)
        val course = cn.edu.haut.campus.core.model.Course(
            id = "c_merged_lab",
            name = "计算机组成实验",
            teacher = "刘老师",
            colorArgb = 0xFF053968,
            source = cn.edu.haut.campus.core.model.CourseSource.OFFICIAL_JW
        )
        val r1 = cn.edu.haut.campus.core.model.CourseScheduleRule(
            id = "r_m1",
            courseId = course.id,
            termId = term.id,
            weekday = java.time.DayOfWeek.TUESDAY,
            startPeriod = 1,
            endPeriod = 2,
            weeks = (1..16).toSet(),
            rawRoom = "4号教学楼4102",
            buildingId = "b_t4"
        )
        val r2 = r1.copy(id = "r_m2", startPeriod = 3, endPeriod = 4)
        campusDao.upsertCourse(course.toEntity())
        campusDao.upsertRules(listOf(r1.toEntity(), r2.toEntity()))

        val tuesdayW2 = java.time.LocalDate.of(2026, 9, 8)
        val tuesdayW3 = java.time.LocalDate.of(2026, 9, 15)
        val allPeriods = upgradedPeriods.values.toList()

        // 9a: Single-day edit of merged 1-4节 on W2 to 5-8节 @ 5号教学楼5201 -> MUST NOT leave r_m2 (3-4节) overlapping on W2, while W3 stays 1-4节!
        val initialW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = tuesdayW2,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = allPeriods
        ).single()
        assertEquals(listOf("r_m1", "r_m2"), initialW2.mergedRuleIds)

        repo.timetableRepository.saveSingleDayOccurrenceEdit(
            occ = initialW2,
            termId = term.id,
            newStartPeriod = 5,
            newEndPeriod = 8,
            newRoom = "5号教学楼5201"
        )
        val editedW2List = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = tuesdayW2,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = allPeriods,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        )
        assertEquals("Must have ONLY 5-8节 on W2 with zero residual 3-4节 overlap", 1, editedW2List.size)
        assertEquals(5, editedW2List.single().startPeriod)
        assertEquals(8, editedW2List.single().endPeriod)
        assertEquals("5号教学楼5201", editedW2List.single().rawRoom)

        // Internal MERGED_INTO suppression must NOT pollute resolveCanceledOccurrencesForDate while editedW2 is active!
        val fakeCanceledDuringActiveEdit = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveCanceledOccurrencesForDate(
            date = tuesdayW2,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = allPeriods,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        )
        assertEquals(0, fakeCanceledDuringActiveEdit.size)

        // 9b: Canceling the single-day edited 5-8节 occurrence cancels BOTH r_m1 and r_m2, and restoring brings back full 1-4节!
        repo.timetableRepository.cancelClassOccurrenceOnDate(editedW2List.single(), term.id, "临时停课")
        val afterCancelW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = tuesdayW2,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = allPeriods,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        )
        assertEquals(0, afterCancelW2.size)
        val canceledListW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveCanceledOccurrencesForDate(
            date = tuesdayW2,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = allPeriods,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        )
        assertEquals(1, canceledListW2.size)
        assertEquals(listOf("r_m1", "r_m2"), canceledListW2.single().mergedRuleIds)

        restoreSelectionFromState(campusDao, repo, term.id, 
            date = tuesdayW2,
            ruleId = canceledListW2.single().ruleId,
            overrideId = canceledListW2.single().overrideId,
            mergedRuleIds = canceledListW2.single().mergedRuleIds
        )
        val restoredW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = tuesdayW2,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = allPeriods,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        )
        assertEquals(1, restoredW2.size)
        assertEquals(1, restoredW2.single().startPeriod)
        assertEquals(4, restoredW2.single().endPeriod)

        // 9c: Full-semester edit of merged 1-4节 to 11-12节 @ 3号教学楼3201 removes residual r_m2 and schedules cleanly at 21:15–22:50!
        repo.timetableRepository.saveUserMergedCourseRuleEdit(
            course = course,
            primaryRule = r1.copy(startPeriod = 11, endPeriod = 12, rawRoom = "3号教学楼3201"),
            mergedRuleIds = restoredW2.single().mergedRuleIds
        )
        val remainingRules = campusDao.getRulesSnapshot().map { it.toDomain() }
        assertEquals(1, remainingRules.size)
        val afterFullEditW3 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = tuesdayW3,
            term = term,
            courses = listOf(course),
            rules = remainingRules,
            periodTimes = allPeriods
        )
        assertEquals(1, afterFullEditW3.size)
        assertEquals(11, afterFullEditW3.single().startPeriod)
        assertEquals(12, afterFullEditW3.single().endPeriod)
        assertEquals(java.time.LocalTime.of(21, 15), afterFullEditW3.single().startTime)
        assertEquals(java.time.LocalTime.of(22, 50), afterFullEditW3.single().endTime)
    }

    private fun buildInMemoryTestRepo(profileSeed: String): CampusRepository {
        val context = RuntimeEnvironment.getApplication()
        val dataStoreFile = java.io.File.createTempFile("booking_test_${profileSeed}_", ".preferences_pb")
        dataStoreFile.deleteOnExit()
        val testDataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined
            ),
            produceFile = { dataStoreFile }
        )
        val keysMap = java.util.concurrent.ConcurrentHashMap<String, javax.crypto.SecretKey>()
        val storageMap = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
        val vault = AcademicCredentialVault(
            keys = object : AcademicCredentialKeyProvider {
                override fun existing(scope: AcademicCredentialScope) = keysMap[scope.storageKey]
                override fun getOrCreate(scope: AcademicCredentialScope) = keysMap.getOrPut(scope.storageKey) {
                    val kg = javax.crypto.KeyGenerator.getInstance("AES")
                    kg.init(256)
                    kg.generateKey()
                }
                override fun delete(scope: AcademicCredentialScope) { keysMap.remove(scope.storageKey) }
            },
            storage = object : AcademicCredentialStorage {
                override fun read(scope: AcademicCredentialScope) = storageMap[scope.storageKey]
                override fun write(scope: AcademicCredentialScope, envelope: ByteArray) { storageMap[scope.storageKey] = envelope }
                override fun delete(scope: AcademicCredentialScope) { storageMap.remove(scope.storageKey) }
            }
        )
        val storage = isolatedAccountStoragePartition("prof_$profileSeed")
        return CampusRepository(
            appContext = context,
            database = database,
            preferences = testDataStore,
            accountProfile = AccountProfileEntity(
                id = "prof_$profileSeed",
                accountId = "acct_$profileSeed",
                schoolId = "haut",
                schoolName = "河南工业大学",
                province = "河南省",
                city = "郑州市",
                campusId = "lianhuajie",
                campusName = "莲花街校区",
                timeZoneId = "Asia/Shanghai",
                label = "测试身份_$profileSeed",
                isLegacy = false,
                databaseName = storage.databaseName,
                preferencesName = storage.preferencesName,
                createdAtEpochMs = 1_000L
            ),
            academicCredentialVaultOverride = vault
        ).also { it.activateSession(1L) }
    }

    private fun testCloudJwt(sub: String): String {
        val header = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"$sub","exp":4102444800}""".toByteArray())
        return "ctseal1:$header.$payload.sig"
    }

    @Test
    fun syncAndReconfirmIsolateAccountsAndNullOwners() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("sync_reconfirm_iso")
        val jwtA = testCloudJwt("cloud_user_A")
        val jwtB = testCloudJwt("cloud_user_B")

        // Seed unattributed null-owner legacy row + Account A rows before switching to Account B
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_null_owner_legacy",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-26",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "CONFIRMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "09桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = "job_legacy_null_01",
                externalBookingId = "bk_legacy_null_01",
                evidenceSha256 = "sha_legacy_null_01",
                priceMicropeach = 10_000L,
                paymentState = "PAID",
                status = "CONFIRMED",
                stateVersion = 1,
                generation = 1,
                lastDiagnosticMessage = "旧版无归属记录",
                createdAtEpochMillis = 500L,
                updatedAtEpochMillis = 500L,
                ownerCloudUserId = null,
                ownerStudentId = null
            )
        )
        // Logged-out view sees preserved confirmed evidence locally, and unattributed flow captures null-owner row
        org.junit.Assert.assertTrue(
            repo.libraryBookingPlanRepository.libraryBookingPlansFlow.first().any { it.id == "plan_null_owner_legacy" }
        )
        org.junit.Assert.assertTrue(
            repo.libraryBookingPlanRepository.unattributedLegacyBookingPlansFlow.first().any { it.id == "plan_null_owner_legacy" }
        )

        // Login Account A (20240001) and seed A's plans (CONFIRMED, NEEDS_RECONFIRMATION, CANCELLED)
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "pw_A", "2026", "3")
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_A",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_A",
                displayName = "User A",
                peachBalanceMicropeach = 50_000L,
                holdSupported = false,
                accessToken = jwtA,
                refreshToken = "ctseal1:ref_A",
                linkedAtEpochMillis = 1_000L
            )
        )
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_A_confirmed",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-26",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "CONFIRMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "01桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = "job_A_conf_1",
                externalBookingId = "bk_A_conf_1",
                evidenceSha256 = "sha_A_conf_1",
                priceMicropeach = 10_000L,
                paymentState = "PAID",
                status = "CONFIRMED",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = "A已确认",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
                ownerCloudUserId = "cloud_user_A",
                ownerStudentId = "20240001"
            )
        )
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_A_reconfirm",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-27",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "ARMED",
                finalCheckStatus = "ARMED",
                fireStatus = "ARMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "02桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = "job_A_reconf_1",
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 10_000L,
                paymentState = "DEBIT_PENDING",
                status = "NEEDS_RECONFIRMATION",
                stateVersion = 3,
                generation = 1,
                lastDiagnosticMessage = "A待重新确认",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
                ownerCloudUserId = "cloud_user_A",
                ownerStudentId = "20240001"
            )
        )
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_A_cancelled",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-28",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "ARMED",
                finalCheckStatus = "ARMED",
                fireStatus = "CANCELLED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "03桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = "job_A_cancelled_1",
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 10_000L,
                paymentState = "DEBIT_PENDING",
                status = "CANCELLED",
                stateVersion = 2,
                generation = 2,
                lastDiagnosticMessage = "A已取消",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
                ownerCloudUserId = "cloud_user_A",
                ownerStudentId = "20240001"
            )
        )

        // Switch A -> B (cloud_user_B + student 20240002)
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240002", "pw_B", "2026", "3")
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_B",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_B",
                displayName = "User B",
                peachBalanceMicropeach = 50_000L,
                holdSupported = false,
                accessToken = jwtB,
                refreshToken = "ctseal1:ref_B",
                linkedAtEpochMillis = 2_000L
            )
        )
        // Null-owner legacy row & Account A's rows MUST be invisible to ordinary Account B UI!
        val visibleForBInitial = repo.libraryBookingPlanRepository.libraryBookingPlansFlow.first()
        org.junit.Assert.assertTrue(visibleForBInitial.none { it.id == "plan_null_owner_legacy" })
        org.junit.Assert.assertTrue(visibleForBInitial.none { it.id.startsWith("plan_A_") })

        // Also verify an unsynced NEEDS_RECONFIRMATION row owned by Account A in DB is NOT touched or armed when B reconfirms!
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_A_unsynced_reconfirm",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-29",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "ARMED",
                finalCheckStatus = "ARMED",
                fireStatus = "ARMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "04桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 10_000L,
                paymentState = "DEBIT_PENDING",
                status = "NEEDS_RECONFIRMATION",
                stateVersion = 1,
                generation = 1,
                lastDiagnosticMessage = "A本地待重新确认",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
                ownerCloudUserId = "cloud_user_A",
                ownerStudentId = "20240001"
            )
        )

        // Add Account B's own NEEDS_RECONFIRMATION plan
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_B_reconfirm",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-26",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "ARMED",
                finalCheckStatus = "ARMED",
                fireStatus = "ARMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "08桌 B座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 10_000L,
                paymentState = "DEBIT_PENDING",
                status = "NEEDS_RECONFIRMATION",
                stateVersion = 1,
                generation = 1,
                lastDiagnosticMessage = "B待确认",
                createdAtEpochMillis = 2_000L,
                updatedAtEpochMillis = 2_000L,
                ownerCloudUserId = "cloud_user_B",
                ownerStudentId = "20240002"
            )
        )

        var lastSyncPostBody = ""
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"con_B_v2","auth_version":2}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_B_v2"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{"status":"DELEGATED_ACTIVE"}}"""
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") ->
                    """{"ok":true,"data":{"auth_version":2,"user":{"cloud_user_id":"cloud_user_B"},"consents":[{"id":"con_B_v2","school_id":"haut","auth_version":2}],"school_bindings":[{"id":"bind_B_v2","school_id":"haut","student_no":"20240002","consent_id":"con_B_v2","auth_version":2}]}}"""
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") -> {
                    lastSyncPostBody = body.orEmpty()
                    """
                    {
                      "ok": true,
                      "data": {
                        "auth_version": 2,
                        "user": { "cloud_user_id": "cloud_user_B", "display_name": "User B" },
                        "wallet": { "peach_balance": 5.0 },
                        "consents": [{ "id": "con_B_v2", "school_id": "haut", "auth_version": 2 }],
                        "school_bindings": [{ "id": "bind_B_v2", "school_id": "haut", "student_no": "20240002", "consent_id": "con_B_v2", "auth_version": 2 }],
                        "reservation_plans": [],
                        "reservation_jobs": [
                          { "id": "job_B_remote_26", "plan_id": "plan_B_reconfirm", "booking_local_date": "2026-11-26", "target_local_time": "07:00:00", "state": "ARMED", "display_status": "ARMED", "user_intent_state": "ACTIVE", "external_execution_state": "NOT_DISPATCHED", "school_cancellation_state": "NOT_REQUESTED", "candidate_seats": ["08桌 B座"] }
                        ],
                        "orders": [],
                        "parcels": []
                      }
                    }
                    """.trimIndent()
                }
                else -> """{"ok":true,"data":{}}"""
            }
        }

        // Reconfirm ONLY B -> must NOT send A's plans/cancellations, must NOT arm A's NEEDS_RECONFIRMATION row, and must NOT merge into plan_null_owner_legacy!
        val reconfRes = repo.syncOrchestrator.reconfirmAndRestoreCloudBookingPlans()
        org.junit.Assert.assertTrue("B reconfirm should succeed: ${reconfRes.exceptionOrNull()}", reconfRes.isSuccess)
        org.junit.Assert.assertFalse("Must NOT send A's cancelled job", lastSyncPostBody.contains("job_A_cancelled_1"))
        org.junit.Assert.assertFalse("Must NOT send A's plan", lastSyncPostBody.contains("plan_A_reconfirm"))
        org.junit.Assert.assertFalse("Must NOT send A's unsynced reconfirm plan", lastSyncPostBody.contains("plan_A_unsynced_reconfirm"))
        org.junit.Assert.assertTrue("Must send B's reconfirmed plan", lastSyncPostBody.contains("plan_B_reconfirm"))
        assertEquals("ARMED", dao.getLibraryBookingPlanById("plan_B_reconfirm")?.status)
        assertEquals("DELEGATION_STOPPED_RESULT_UNKNOWN", dao.getLibraryBookingPlanById("plan_A_reconfirm")?.status)
        assertEquals("NEEDS_RECONFIRMATION", dao.getLibraryBookingPlanById("plan_A_unsynced_reconfirm")?.status)
        assertEquals("cloud_user_A", dao.getLibraryBookingPlanById("plan_A_unsynced_reconfirm")?.ownerCloudUserId)
        assertEquals(null, dao.getLibraryBookingPlanById("plan_null_owner_legacy")?.ownerCloudUserId)
        assertEquals("bk_legacy_null_01", dao.getLibraryBookingPlanById("plan_null_owner_legacy")?.externalBookingId)

        // Mid-sync account switch (B -> A during POST /api/v1/sync/snapshot): must abort and NOT write B's snapshot onto A!
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            if (method == "POST" && url.endsWith("/api/v1/sync/snapshot")) {
                kotlinx.coroutines.runBlocking {
                    repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "pw_A", "2026", "3")
                    repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
                        cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                            cloudUserId = "cloud_user_A",
                            ssoIssuer = "https://auth.yellowpeachxgp.com",
                            ssoSubject = "sub_A",
                            displayName = "User A",
                            peachBalanceMicropeach = 50_000L,
                            holdSupported = false,
                            accessToken = jwtA,
                            refreshToken = "ctseal1:ref_A",
                            linkedAtEpochMillis = 3_000L
                        )
                    )
                }
                """{"ok":true,"data":{"auth_version":2,"user":{"cloud_user_id":"cloud_user_B"},"wallet":{"peach_balance":99.0},"reservation_jobs":[{"id":"job_B_late","plan_id":"p_B_late","booking_local_date":"2026-11-30","state":"ARMED"}]}}"""
            } else {
                """{"ok":true,"data":{"auth_version":2,"user":{"cloud_user_id":"cloud_user_B"}}}"""
            }
        }
        val midSwitchSync = repo.syncOrchestrator.syncWithCampusCloud()
        org.junit.Assert.assertTrue("Mid-sync switch must reject stale write", midSwitchSync.isFailure)
        org.junit.Assert.assertTrue(
            dao.getLibraryBookingPlansSnapshot().none { it.cloudJobId == "job_B_late" }
        )

        // Verify A -> B -> A: Account A sees its own preserved CONFIRMED & NEEDS_RECONFIRMATION rows intact and never sees B's rows!
        val visibleBackOnA = repo.libraryBookingPlanRepository.libraryBookingPlansFlow.first()
        org.junit.Assert.assertTrue(visibleBackOnA.any { it.id == "plan_A_confirmed" && it.externalBookingId == "bk_A_conf_1" })
        org.junit.Assert.assertTrue(visibleBackOnA.any { it.id == "plan_A_unsynced_reconfirm" && it.status == "NEEDS_RECONFIRMATION" })
        org.junit.Assert.assertTrue(visibleBackOnA.none { it.id == "plan_B_reconfirm" })
    }

    @Test
    fun stopDelegationRaceWithFireNeverCallsLiveSeatCancel() = runBlocking {
        val repo = buildInMemoryTestRepo("stop_race_zero_cancel")
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "合成夹具", "2026", "1")
        var liveSeatCancelCount = 0
        repo.liveSeatCancelObserverForTest = { _, _ ->
            liveSeatCancelCount += 1
        }
        // UI saw plan in EXECUTING and user clicked "停止委托", but right before click handler runs, FIRE succeeded -> CONFIRMED!
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_race_stop_conf",
                schoolId = "haut",
                executionMode = "LOCAL_ASSISTED",
                targetLocalDate = "2026-11-26",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "CONFIRMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "05桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = "bk_race_991122",
                evidenceSha256 = "sha_race_991122",
                priceMicropeach = 0L,
                paymentState = "NOT_REQUIRED",
                status = "CONFIRMED",
                stateVersion = 3,
                generation = 1,
                lastDiagnosticMessage = "刚刚抢座成功",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 2_500L,
                repeatDays = 3,
                remainingDays = 2,
                ownerStudentId = "20240001"
            )
        )

        val stopped = repo.libraryBookingExecutionEngine.stopInFlightOrQueuedDelegation("plan_race_stop_conf")
        assertEquals("Zero live seat cancel calls allowed on stop-delegation!", 0, liveSeatCancelCount)
        assertEquals("DELEGATION_STOPPED_SCHOOL_CONFIRMED", stopped?.status)
        assertEquals(0, stopped?.remainingDays)
        assertEquals("bk_race_991122", stopped?.externalBookingId)

        // Even calling legacy cancelDualEngineBookingPlan MUST NEVER call cancelActiveLibrarySeatBooking!
        repo.libraryBookingExecutionEngine.cancelDualEngineBookingPlan("plan_race_stop_conf")
        assertEquals(0, liveSeatCancelCount)
        assertEquals("DELEGATION_STOPPED_SCHOOL_CONFIRMED", dao.getLibraryBookingPlanById("plan_race_stop_conf")?.status)
    }

    @Test
    fun engineSwitchCoordinatesStaleFailedChildWithActiveParent() = runBlocking {
        val repo = buildInMemoryTestRepo("switch_stale_failed_parent")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "pw_A", "2026", "3")
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_A",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_A",
                displayName = "User A",
                peachBalanceMicropeach = 50_000L,
                holdSupported = false,
                accessToken = jwtA,
                refreshToken = "ctseal1:ref_A",
                linkedAtEpochMillis = 1_000L
            )
        )

        // Day-1 child job (2026-11-25) is FAILED locally (remainingDays=0), while parent plan repeatDays=3 covers 2026-11-26 and has rolled-over child job on Cloud!
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_multi_day1_failed",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-25",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "FAILED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "05桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = "job_day1_failed",
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 10_000L,
                paymentState = "DEBIT_PENDING",
                status = "FAILED",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = "首日未抢到",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 2_000L,
                repeatDays = 3,
                remainingDays = 0,
                ownerCloudUserId = "cloud_user_A",
                ownerStudentId = "20240001"
            )
        )

        // 5a: Cloud parent plan has rolled-over Day-2 child job in EXECUTING/RESULT_UNKNOWN -> MUST NOT skip coordination and MUST block local plan creation!
        var coordinationInvoked = false
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            coordinationInvoked = true
            when {
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") ->
                    """
                    {
                      "ok": true,
                      "data": {
                        "reservation_plans": [
                          { "id": "plan_cloud_parent_1", "enabled": true, "user_intent_state": "ACTIVE", "target_local_date": "2026-11-26" }
                        ],
                        "reservation_jobs": [
                          { "id": "job_day1_failed", "plan_id": "plan_cloud_parent_1", "booking_local_date": "2026-11-25", "state": "FAILED", "external_execution_state": "SCHOOL_REJECTED" },
                          { "id": "job_day2_inflight", "plan_id": "plan_cloud_parent_1", "booking_local_date": "2026-11-26", "state": "RESULT_UNKNOWN", "external_execution_state": "RESULT_UNKNOWN" }
                        ]
                      }
                    }
                    """.trimIndent()
                method == "DELETE" && url.endsWith("/reservation-plans/plan_cloud_parent_1") ->
                    """{"ok":true,"data":{"plan_id":"plan_cloud_parent_1","enabled":false}}"""
                else -> """{"ok":false,"error":{"code":"JOB_ALREADY_TERMINAL","message":"terminal"}}"""
            }
        }

        val nowMs = java.time.ZonedDateTime.of(2026, 11, 25, 22, 0, 0, 0, java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
        val blockedCreate = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 26),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            nowEpochMillis = nowMs
        )
        org.junit.Assert.assertTrue("Coordination MUST have been called despite local FAILED status", coordinationInvoked)
        org.junit.Assert.assertTrue("Must block local creation when rolled-over child is RESULT_UNKNOWN", blockedCreate.isFailure)
        org.junit.Assert.assertTrue(
            dao.getLibraryBookingPlansSnapshot().none {
                it.executionMode != "CLOUD_HOSTED" && it.targetLocalDate == "2026-11-26"
            }
        )

        // 5b: Cloud disables parent plan (enabled=false) and cancels queued Day-2 child -> safe to create local plan!
        var parentStopped = false
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "DELETE" && url.endsWith("/reservation-plans/plan_cloud_parent_1") -> {
                    parentStopped = true
                    """{"ok":true,"data":{"plan_id":"plan_cloud_parent_1","enabled":false}}"""
                }
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") -> {
                    val en = !parentStopped
                    val d2State = if (parentStopped) "CANCELLED" else "ARMED"
                    """
                    {
                      "ok": true,
                      "data": {
                        "reservation_plans": [
                          { "id": "plan_cloud_parent_1", "enabled": $en, "user_intent_state": "${if (en) "ACTIVE" else "STOP_REQUESTED"}", "target_local_date": "2026-11-26" }
                        ],
                        "reservation_jobs": [
                          { "id": "job_day1_failed", "plan_id": "plan_cloud_parent_1", "booking_local_date": "2026-11-25", "state": "FAILED", "external_execution_state": "SCHOOL_REJECTED" },
                          { "id": "job_day2_queued", "plan_id": "plan_cloud_parent_1", "booking_local_date": "2026-11-26", "state": "$d2State", "external_execution_state": "NOT_DISPATCHED" }
                        ]
                      }
                    }
                    """.trimIndent()
                }
                else -> """{"ok":true,"data":{"id":"job_day2_queued","state":"CANCELLED"}}"""
            }
        }
        val allowedCreate = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 26),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            nowEpochMillis = nowMs
        )
        org.junit.Assert.assertTrue("Should succeed after Cloud parent & Day-2 child stopped: ${allowedCreate.exceptionOrNull()}", allowedCreate.isSuccess)
    }

    @Test
    fun conditionalRestoreNeverOverwritesCancelEditOrAccountSwitch() = runBlocking {
        val repo = buildInMemoryTestRepo("cas_restore_handoff")
        val jwtA = testCloudJwt("cloud_user_A")
        val jwtB = testCloudJwt("cloud_user_B")
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "pw_A", "2026", "3")
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_A",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_A",
                displayName = "User A",
                peachBalanceMicropeach = 50_000L,
                holdSupported = false,
                accessToken = jwtA,
                refreshToken = "ctseal1:ref_A",
                linkedAtEpochMillis = 1_000L
            )
        )
        val nowMs = java.time.ZonedDateTime.of(2026, 11, 25, 22, 0, 0, 0, java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()

        // 6a: User edits/cancels local plan WHILE Cloud creation is pending, then Cloud rejects pre-persist -> user's new decision MUST NOT be overwritten!
        val local27 = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 27),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "01桌 A座",
            nowEpochMillis = nowMs
        ).getOrThrow()

        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            if (method == "GET" && url.endsWith("/api/v1/reservation-quote")) {
                // legacy 云端无报价端点：明确 404 → 走 expected-price 路径继续（必须到达 consents 才能复现"在途取消"）
                """{"ok":false,"error":{"code":"NOT_FOUND","message":"no such route"}}"""
            } else if (method == "POST" && url.endsWith("/api/v1/me/consents")) {
                // Simulate user explicitly cancelling/modifying the plan while Cloud request is in flight!
                kotlinx.coroutines.runBlocking {
                    val cur = dao.getLibraryBookingPlanById(local27.id)!!
                    dao.upsertLibraryBookingPlan(
                        cur.copy(
                            status = "CANCELLED",
                            preferredSeatLabel = "用户手动取消不恢复",
                            stateVersion = cur.stateVersion + 1,
                            generation = cur.generation + 1,
                            lastDiagnosticMessage = "用户主动取消，禁止补偿恢复"
                        )
                    )
                }
                """{"ok":false,"error":{"code":"FORBIDDEN","message":"委托已拒绝"}}"""
            } else {
                """{"ok":false,"error":{"code":"FORBIDDEN","message":"拒绝"}}"""
            }
        }
        val rejected27 = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.CLOUD_HOSTED,
            targetDate = java.time.LocalDate.of(2026, 11, 27),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "01桌 A座",
            nowEpochMillis = nowMs + 1_000L
        )
        org.junit.Assert.assertTrue(rejected27.isFailure)
        val after27 = dao.getLibraryBookingPlanById(local27.id)!!
        assertEquals("CANCELLED", after27.status)
        assertEquals("用户主动取消，禁止补偿恢复", after27.lastDiagnosticMessage)

        // 6b: User switches account A -> B WHILE Cloud request is pending, then Cloud times out & reconciles SAFE_TO_SWITCH_STOPPED -> MUST NOT restore A's plan under B!
        val local28 = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 28),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "02桌 A座",
            nowEpochMillis = nowMs
        ).getOrThrow()

        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                // legacy 云端无报价端点：明确 404 → legacy expected-price 路径
                method == "GET" && url.endsWith("/api/v1/reservation-quote") ->
                    """{"ok":false,"error":{"code":"NOT_FOUND","message":"no such route"}}"""
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"con_A_28","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_A_28"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{"status":"DELEGATED_ACTIVE"}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") -> {
                    // User switches A -> B while waiting for Cloud response!
                    kotlinx.coroutines.runBlocking {
                        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240002", "pw_B", "2026", "3")
                        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
                            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                                cloudUserId = "cloud_user_B",
                                ssoIssuer = "https://auth.yellowpeachxgp.com",
                                ssoSubject = "sub_B",
                                displayName = "User B",
                                peachBalanceMicropeach = 50_000L,
                                holdSupported = false,
                                accessToken = jwtB,
                                refreshToken = "ctseal1:ref_B",
                                linkedAtEpochMillis = nowMs + 2_000L
                            )
                        )
                    }
                    throw java.net.SocketTimeoutException("Timed out during POST /reservation-plans")
                }
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") ->
                    """{"ok":true,"data":{"reservation_plans":[],"reservation_jobs":[]}}"""
                method == "DELETE" && url.contains("/api/v1/reservation-plans/") ->
                    """{"ok":false,"error":{"code":"NOT_FOUND","message":"not found"}}"""
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"not found"}}"""
            }
        }
        val switchedMidCloud = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.CLOUD_HOSTED,
            targetDate = java.time.LocalDate.of(2026, 11, 28),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "02桌 A座",
            nowEpochMillis = nowMs + 1_500L
        )
        org.junit.Assert.assertTrue(switchedMidCloud.isFailure)
        val after28 = dao.getLibraryBookingPlanById(local28.id)!!
        assertEquals("Account A's paused local plan must remain CANCELLED after switching to B", "CANCELLED", after28.status)
    }

    @Test
    fun legacyFireRemindsCurrentStudentAndRejectsForeignCloudOwner() = runBlocking {
        val repo = buildInMemoryTestRepo("fire_conflict_scope")
        val nowMs = java.time.ZonedDateTime.of(2026, 11, 29, 7, 0, 0, 0, java.time.ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()

        // Seed Account A (student 20240001) with CONFIRMED record on 2026-11-29
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_fire_A_confirmed",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-29",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "CONFIRMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "01桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = "job_fire_A_1",
                externalBookingId = "bk_fire_A_1",
                evidenceSha256 = "sha_fire_A_1",
                priceMicropeach = 10_000L,
                paymentState = "PAID",
                status = "CONFIRMED",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = "A已成功锁定",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
                ownerCloudUserId = "cloud_user_A",
                ownerStudentId = "20240001"
            )
        )

        // 学号 B 的遗留本机预约只发手动提醒，学号 A 的确认证据保留。
        // 保存过的派发模式作为历史证据保留，通知成功只改变本机提醒阶段。
        // B 的提醒结果不得包含任何学校预约编号或外部证据。
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240002", "pw_B", "2026", "3")
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_fire_B_local",
                schoolId = "haut",
                executionMode = "LOCAL_ASSISTED",
                targetLocalDate = "2026-11-29",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = nowMs - 1_800_000L,
                finalCheckAtEpochMillis = nowMs - 300_000L,
                fireAtEpochMillis = nowMs,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "ARMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "02桌 B座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 0L,
                paymentState = "NOT_REQUIRED",
                status = "FINAL_CHECK_OK",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = null,
                createdAtEpochMillis = 2_000L,
                updatedAtEpochMillis = 2_000L,
                ownerCloudUserId = null,
                ownerStudentId = "20240002"
            )
        )
        val fireResB = repo.libraryBookingExecutionEngine.advanceBookingPlanStageAt(
            planId = "plan_fire_B_local",
            stage = cn.edu.haut.campus.core.campusservices.TripleScheduleStage.FIRE,
            nowEpochMillis = nowMs
        ).getOrThrow()
        assertEquals("REMINDER_SENT", fireResB.status)
        assertEquals("REMINDER_SENT", fireResB.fireStatus)
        assertEquals("LOCAL_ASSISTED", fireResB.executionMode)
        assertEquals("20240002", fireResB.ownerStudentId)
        org.junit.Assert.assertNull(fireResB.externalBookingId)
        org.junit.Assert.assertNull(fireResB.evidenceSha256)
        assertEquals("CONFIRMED", dao.getLibraryBookingPlanById("plan_fire_A_confirmed")?.status)
        assertEquals("bk_fire_A_1", dao.getLibraryBookingPlanById("plan_fire_A_confirmed")?.externalBookingId)

        // 同一学号也必须匹配旧计划绑定的云端身份。
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "pw_A", "2026", "3")
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_fire_same_stu_cross_cloud",
                schoolId = "haut",
                executionMode = "LOCAL_ASSISTED",
                targetLocalDate = "2026-11-29",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = nowMs - 1_800_000L,
                finalCheckAtEpochMillis = nowMs - 300_000L,
                fireAtEpochMillis = nowMs,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "ARMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "03桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 0L,
                paymentState = "NOT_REQUIRED",
                status = "FINAL_CHECK_OK",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = null,
                createdAtEpochMillis = 3_000L,
                updatedAtEpochMillis = 3_000L,
                ownerCloudUserId = "cloud_user_B",
                ownerStudentId = "20240001"
            )
        )
        val fireResSameStu = repo.libraryBookingExecutionEngine.advanceBookingPlanStageAt(
            planId = "plan_fire_same_stu_cross_cloud",
            stage = cn.edu.haut.campus.core.campusservices.TripleScheduleStage.FIRE,
            nowEpochMillis = nowMs
        )
        org.junit.Assert.assertTrue(fireResSameStu.isFailure)
        assertEquals("FINAL_CHECK_OK", dao.getLibraryBookingPlanById("plan_fire_same_stu_cross_cloud")?.status)
        assertEquals("ARMED", dao.getLibraryBookingPlanById("plan_fire_same_stu_cross_cloud")?.fireStatus)
        assertEquals(1, dao.getLibraryBookingPlanById("plan_fire_same_stu_cross_cloud")?.generation)
    }

    @Test
    fun allDiningCanteensMatchMapSeedBuildingCoordinates() {
        val allMapBuildings = (HautMockSeedData.lianhuajieBuildings +
            cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.HAUT_SONGSHANLU_BUILDINGS)
            .associateBy { it.id }

        for (canteen in cn.edu.haut.campus.core.domain.CampusDiningRecommender.CANTEENS) {
            val mapBuilding = org.junit.Assert.assertNotNull(
                "Missing map Building for canteen ${canteen.buildingId}",
                allMapBuildings[canteen.buildingId]
            ).let { allMapBuildings.getValue(canteen.buildingId) }
            assertEquals(
                "Latitude mismatch on ${canteen.buildingId}",
                mapBuilding.latitude,
                canteen.latitude,
                0.0
            )
            assertEquals(
                "Longitude mismatch on ${canteen.buildingId}",
                mapBuilding.longitude,
                canteen.longitude,
                0.0
            )
        }
    }

    @Test
    fun sameCloudAccountStudentSwitchPreservesImmutableJobStudentOwner() = runBlocking {
        // P1 #2 exact scenario:
        // Same Profile & same Cloud account C ("cloud_user_C"), school student switches A ("20240001") -> B ("20240002") -> A ("20240001").
        // Sync returns:
        // 1) A's existing cloud job ("job_C_stuA_01") whose derived candidatePlanId matches A's local row id;
        // 2) A historical unmapped job ("job_C_unknown_legacy") with no verifiable student_no/binding;
        // 3) Same-date ("2026-11-30") distinct jobs for A and B ("job_C_sameDate_A", "job_C_sameDate_B").
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("same_cloud_stu_switch_p1")
        val jwtC = testCloudJwt("cloud_user_C")

        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "pw_A", "2026", "3")
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_C",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_C",
                displayName = "Shared Cloud C",
                peachBalanceMicropeach = 50_000L,
                holdSupported = false,
                accessToken = jwtC,
                refreshToken = "ctseal1:ref_C",
                linkedAtEpochMillis = 1_000L
            )
        )

        val jobIdA = "job_C_stuA_01"
        val derivedIdForJobA = "plan_${jobIdA.replace("-", "").take(14)}"
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = derivedIdForJobA,
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-28",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "PRECHECK_OK",
                finalCheckStatus = "FINAL_CHECK_OK",
                fireStatus = "CONFIRMED",
                preferredAreaName = "五层中区",
                preferredSeatLabel = "01桌 A座",
                allowAlternativeSeat = true,
                cloudJobId = jobIdA,
                externalBookingId = "bk_C_A_01",
                evidenceSha256 = "sha_C_A_01",
                priceMicropeach = 10_000L,
                paymentState = "PAID",
                status = "CONFIRMED",
                stateVersion = 2,
                generation = 1,
                lastDiagnosticMessage = "A在同云账号C下的已确认预约",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
                ownerCloudUserId = "cloud_user_C",
                ownerStudentId = "20240001"
            )
        )

        // Switch school student A -> B while keeping Cloud account C unchanged!
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240002", "pw_B", "2026", "3")

        // Seed B's own unsynced plan on 2026-11-30 so we also test same-date A vs B coexistence
        dao.upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan_C_stuB_sameDate_local",
                schoolId = "haut",
                executionMode = "CLOUD_HOSTED",
                targetLocalDate = "2026-11-30",
                targetLocalTime = "07:00:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1_000L,
                finalCheckAtEpochMillis = 2_000L,
                fireAtEpochMillis = 3_000L,
                precheckStatus = "ARMED",
                finalCheckStatus = "ARMED",
                fireStatus = "ARMED",
                preferredAreaName = "四层南区",
                preferredSeatLabel = "08桌 B座",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 10_000L,
                paymentState = "DEBIT_PENDING",
                status = "ARMED",
                stateVersion = 1,
                generation = 1,
                lastDiagnosticMessage = "B同日计划",
                createdAtEpochMillis = 2_000L,
                updatedAtEpochMillis = 2_000L,
                ownerCloudUserId = "cloud_user_C",
                ownerStudentId = "20240002"
            )
        )

        repo.cloudHttpTransportForTest = { _, _, _, _, _ ->
            """
            {
              "ok": true,
              "data": {
                "auth_version": 2,
                "user": { "cloud_user_id": "cloud_user_C", "display_name": "Shared Cloud C" },
                "wallet": { "peach_balance": 5.0 },
                "consents": [{ "id": "con_C_2", "school_id": "haut", "auth_version": 2 }],
                "school_bindings": [
                  { "id": "bind_C_B", "school_id": "haut", "student_no": "20240002", "consent_id": "con_C_2", "auth_version": 2 }
                ],
                "reservation_plans": [],
                "reservation_jobs": [
                  {
                    "id": "$jobIdA",
                    "plan_id": "rplan_A_01",
                    "booking_local_date": "2026-11-28",
                    "target_local_time": "07:00:00",
                    "state": "CONFIRMED",
                    "display_status": "SCHOOL_CONFIRMED",
                    "user_intent_state": "ACTIVE",
                    "external_execution_state": "SCHOOL_CONFIRMED",
                    "school_cancellation_state": "NOT_REQUESTED",
                    "candidate_seats": ["01桌 A座"],
                    "school_reservation": {
                      "external_booking_id": "bk_C_A_01",
                      "seat_alias": "01桌 A座",
                      "region_alias": "五层中区",
                      "evidence_sha256": "sha_C_A_01",
                      "official_status": "CONFIRMED"
                    }
                  },
                  {
                    "id": "job_C_unknown_legacy",
                    "plan_id": "rplan_legacy_unmapped",
                    "booking_local_date": "2026-11-29",
                    "target_local_time": "07:00:00",
                    "state": "ARMED",
                    "display_status": "ARMED",
                    "user_intent_state": "ACTIVE",
                    "external_execution_state": "NOT_DISPATCHED",
                    "school_cancellation_state": "NOT_REQUESTED",
                    "candidate_seats": ["02桌 A座"]
                  },
                  {
                    "id": "job_C_sameDate_A",
                    "plan_id": "rplan_sameDate_A",
                    "school_binding_id": "bind_C_A_revoked",
                    "student_no": "20240001",
                    "booking_local_date": "2026-11-30",
                    "target_local_time": "07:00:00",
                    "state": "CONFIRMED",
                    "display_status": "SCHOOL_CONFIRMED",
                    "user_intent_state": "ACTIVE",
                    "external_execution_state": "SCHOOL_CONFIRMED",
                    "school_cancellation_state": "NOT_REQUESTED",
                    "candidate_seats": ["03桌 A座"],
                    "school_reservation": {
                      "external_booking_id": "bk_sameDate_A",
                      "seat_alias": "03桌 A座",
                      "region_alias": "五层中区",
                      "evidence_sha256": "sha_sameDate_A",
                      "official_status": "CONFIRMED"
                    }
                  },
                  {
                    "id": "job_C_sameDate_B",
                    "plan_id": "rplan_sameDate_B",
                    "school_binding_id": "bind_C_B",
                    "booking_local_date": "2026-11-30",
                    "target_local_time": "07:00:00",
                    "state": "ARMED",
                    "display_status": "ARMED",
                    "user_intent_state": "ACTIVE",
                    "external_execution_state": "NOT_DISPATCHED",
                    "school_cancellation_state": "NOT_REQUESTED",
                    "candidate_seats": ["08桌 B座"]
                  }
                ],
                "orders": [],
                "parcels": []
              }
            }
            """.trimIndent()
        }

        val syncRes = repo.syncOrchestrator.syncWithCampusCloud()
        org.junit.Assert.assertTrue("Sync on C+B should succeed: ${syncRes.exceptionOrNull()}", syncRes.isSuccess)

        // 1) A's existing row MUST keep ownerStudentId = "20240001" (NEVER re-attributed to "20240002"!)
        val rowJobA = dao.getLibraryBookingPlanById(derivedIdForJobA)!!
        assertEquals("20240001", rowJobA.ownerStudentId)
        assertEquals("bk_C_A_01", rowJobA.externalBookingId)

        // 2) Historical job without verifiable student_no/binding MUST stay isolated (ownerStudentId = null, invisible to B!)
        val allRows = dao.getLibraryBookingPlansSnapshot()
        val unknownLegacyRow = allRows.single { it.cloudJobId == "job_C_unknown_legacy" }
        assertEquals(null, unknownLegacyRow.ownerStudentId)

        // 3) Same-date ("2026-11-30") A and B jobs MUST NOT clobber each other!
        val sameDateRowA = allRows.single { it.cloudJobId == "job_C_sameDate_A" }
        val sameDateRowB = allRows.single { it.cloudJobId == "job_C_sameDate_B" }
        assertEquals("20240001", sameDateRowA.ownerStudentId)
        assertEquals("20240002", sameDateRowB.ownerStudentId)
        assertEquals("plan_C_stuB_sameDate_local", sameDateRowB.id)

        val visibleWhileB = repo.libraryBookingPlanRepository.libraryBookingPlansFlow.first()
        org.junit.Assert.assertTrue(visibleWhileB.none { it.cloudJobId == jobIdA })
        org.junit.Assert.assertTrue(visibleWhileB.none { it.cloudJobId == "job_C_unknown_legacy" })
        org.junit.Assert.assertTrue(visibleWhileB.none { it.cloudJobId == "job_C_sameDate_A" })
        org.junit.Assert.assertTrue(visibleWhileB.any { it.cloudJobId == "job_C_sameDate_B" })

        // 4) Switch back B -> A on same Cloud account C: A sees its preserved jobs ("job_C_stuA_01" & "job_C_sameDate_A") intact!
        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "pw_A", "2026", "3")
        val visibleBackOnA = repo.libraryBookingPlanRepository.libraryBookingPlansFlow.first()
        org.junit.Assert.assertTrue(visibleBackOnA.any { it.cloudJobId == jobIdA && it.externalBookingId == "bk_C_A_01" })
        org.junit.Assert.assertTrue(visibleBackOnA.any { it.cloudJobId == "job_C_sameDate_A" && it.externalBookingId == "bk_sameDate_A" })
        org.junit.Assert.assertTrue(visibleBackOnA.none { it.cloudJobId == "job_C_sameDate_B" })
    }

    @Test
    fun mergedRuleEditShortenWeeksChangeDayPartialOverlapAndSingleDayChain() = runBlocking {
        val repo = buildInMemoryTestRepo("merged_rule_regressions_5_6")
        val campusDao = database.campusDao()
        val term = HautMockSeedData.defaultTerms.first { it.id == "2026-2027-1" }
        val periodTimes = HautMockSeedData.defaultPeriodTimes
        campusDao.upsertTerms(listOf(term.toEntity()))
        campusDao.upsertPeriodTimes(periodTimes.map { it.toEntity() })
        campusDao.upsertBuildings(HautMockSeedData.lianhuajieBuildings.map { it.toEntity() })
        campusDao.upsertBuildingAliases(HautMockSeedData.defaultBuildingAliases.map { it.toEntity() })

        // --- Item #9 check: F01 in HautMockSeedData must NOT be EXACT_VERIFIED (zone-level approximate only) ---
        val f01Res = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.resolve(
            rawRoom = "莲花街校区 学生宿舍F01 W111",
            buildings = HautMockSeedData.lianhuajieBuildings,
            aliases = HautMockSeedData.defaultBuildingAliases
        )
        assertEquals(
            "F01 alias pointing to generic E/F zone must NOT claim EXACT_VERIFIED",
            cn.edu.haut.campus.core.model.BuildingMatchStatus.FUZZY_NEEDS_CONFIRMATION,
            f01Res.status
        )
        assertEquals("b_dorm_ef", f01Res.building?.id)

        // --- Item #5a: Shortening weeks on merged [r1(1-2, W1..16), r2(3-4, W1..16)] to W1..8 must NOT leave r2 in W9! ---
        val c1 = cn.edu.haut.campus.core.model.Course(
            id = "c_short",
            name = "编译原理实验",
            teacher = "王老师",
            colorArgb = 0xFF2563EB,
            source = cn.edu.haut.campus.core.model.CourseSource.OFFICIAL_JW
        )
        val r1 = cn.edu.haut.campus.core.model.CourseScheduleRule(
            id = "r_s1",
            courseId = c1.id,
            termId = term.id,
            weekday = java.time.DayOfWeek.TUESDAY,
            startPeriod = 1,
            endPeriod = 2,
            weeks = (1..16).toSet(),
            rawRoom = "4号教学楼4102",
            buildingId = "b_t4"
        )
        val r2 = r1.copy(id = "r_s2", startPeriod = 3, endPeriod = 4)
        campusDao.upsertCourse(c1.toEntity())
        campusDao.upsertRules(listOf(r1.toEntity(), r2.toEntity()))

        val w2Tue = java.time.LocalDate.of(2026, 9, 8) // Week 2 Tue
        val w9Tue = java.time.LocalDate.of(2026, 10, 27) // Week 9 Tue
        val mergedW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w2Tue,
            term = term,
            courses = listOf(c1),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes
        ).single()
        assertEquals(listOf("r_s1", "r_s2"), mergedW2.mergedRuleIds)

        repo.timetableRepository.saveUserMergedCourseRuleEdit(
            course = c1,
            primaryRule = r1.copy(startPeriod = 1, endPeriod = 4, weeks = (1..8).toSet()),
            mergedRuleIds = mergedW2.mergedRuleIds
        )
        val w9AfterShorten = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w9Tue,
            term = term,
            courses = listOf(c1),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes
        )
        assertEquals("Week 9 must have ZERO residual r_s2 3-4节 after shortening merged rule to W1..8!", 0, w9AfterShorten.size)

        // --- Item #5b & #5c: Partial overlap [r_p1(W1..12), r_p2(W5..16)] + unrelated r_other(Fri W1..16), moving merged rule to Thursday W1..8 ---
        val c2 = c1.copy(id = "c_partial", name = "算法设计与分析")
        val rp1 = r1.copy(id = "r_p1", courseId = c2.id, weeks = (1..12).toSet())
        val rp2 = r1.copy(id = "r_p2", courseId = c2.id, startPeriod = 3, endPeriod = 4, weeks = (5..16).toSet())
        val rOther = r1.copy(id = "r_other_fri", courseId = c2.id, weekday = java.time.DayOfWeek.FRIDAY, startPeriod = 5, endPeriod = 6, weeks = (1..16).toSet())
        campusDao.upsertCourse(c2.toEntity())
        campusDao.upsertRules(listOf(rp1.toEntity(), rp2.toEntity(), rOther.toEntity()))

        val w6Tue = java.time.LocalDate.of(2026, 10, 6) // Week 6 Tue (both rp1 and rp2 active -> merged!)
        val w10Tue = java.time.LocalDate.of(2026, 11, 3) // Week 10 Tue (was in rp1..12 merged scope -> must be removed!)
        val w14Tue = java.time.LocalDate.of(2026, 12, 1) // Week 14 Tue (standalone rp2 outside rp1's W1..12 -> must be preserved!)
        val w6Thu = java.time.LocalDate.of(2026, 10, 8) // Week 6 Thu (new weekday!)
        val w6Fri = java.time.LocalDate.of(2026, 10, 9) // Week 6 Fri (unrelated rule!)

        val mergedW6 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w6Tue,
            term = term,
            courses = listOf(c2),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes
        ).single()
        assertEquals(listOf("r_p1", "r_p2"), mergedW6.mergedRuleIds)

        repo.timetableRepository.saveUserMergedCourseRuleEdit(
            course = c2,
            primaryRule = rp1.copy(weekday = java.time.DayOfWeek.THURSDAY, startPeriod = 1, endPeriod = 4, weeks = (1..8).toSet()),
            mergedRuleIds = mergedW6.mergedRuleIds
        )
        val rulesAfterPartial = campusDao.getRulesSnapshot().map { it.toDomain() }
        assertEquals(0, cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(w10Tue, term, listOf(c2), rulesAfterPartial, periodTimes).size)
        val w14Preserved = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(w14Tue, term, listOf(c2), rulesAfterPartial, periodTimes).single()
        assertEquals(3, w14Preserved.startPeriod)
        assertEquals(4, w14Preserved.endPeriod)
        val w6ThuMoved = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(w6Thu, term, listOf(c2), rulesAfterPartial, periodTimes).single()
        assertEquals(1, w6ThuMoved.startPeriod)
        assertEquals(4, w6ThuMoved.endPeriod)
        assertEquals(1, cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(w6Fri, term, listOf(c2), rulesAfterPartial, periodTimes).size)

        // --- Item #6: Single-day edit on merged [r_c1, r_c2] -> preserves mergedRuleIds -> subsequent full-semester edit & delete cover BOTH rules! ---
        val c3 = c1.copy(id = "c_chain", name = "计算机体系结构")
        val rc1 = r1.copy(id = "r_c1", courseId = c3.id, weeks = (1..16).toSet())
        val rc2 = r1.copy(id = "r_c2", courseId = c3.id, startPeriod = 3, endPeriod = 4, weeks = (1..16).toSet())
        campusDao.upsertCourse(c3.toEntity())
        campusDao.upsertRules(listOf(rc1.toEntity(), rc2.toEntity()))

        val w3Tue = java.time.LocalDate.of(2026, 9, 15)
        val initialChainW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            w2Tue, term, listOf(c3), campusDao.getRulesSnapshot().map { it.toDomain() }, periodTimes
        ).single()
        assertEquals(listOf("r_c1", "r_c2"), initialChainW2.mergedRuleIds)

        // Step 1: Single-day edit W2 to 5-8节
        repo.timetableRepository.saveSingleDayOccurrenceEdit(initialChainW2, term.id, 5, 8, "5号教学楼5201")
        val afterSingleEditW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            w2Tue,
            term,
            listOf(c3),
            campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals(
            "Single-day edited occurrence MUST retain absorbed mergedRuleIds [r_c1, r_c2]!",
            listOf("r_c1", "r_c2"),
            afterSingleEditW2.mergedRuleIds
        )

        // Step 2: Re-edit single-day W2 to 7-8节 -> still retains [r_c1, r_c2]!
        repo.timetableRepository.saveSingleDayOccurrenceEdit(afterSingleEditW2, term.id, 7, 8, "5号教学楼5202")
        val afterSecondSingleEditW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            w2Tue,
            term,
            listOf(c3),
            campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals(listOf("r_c1", "r_c2"), afterSecondSingleEditW2.mergedRuleIds)

        // Step 3: From that single-day-edited W2 occurrence, user performs FULL-SEMESTER edit to 11-12节 -> W3 MUST ONLY have 11-12节 (zero old r_c2 3-4节)!
        repo.timetableRepository.saveUserMergedCourseRuleEdit(
            course = c3,
            primaryRule = rc1.copy(startPeriod = 11, endPeriod = 12, rawRoom = "3号教学楼3201"),
            mergedRuleIds = afterSecondSingleEditW2.mergedRuleIds
        )
        val w3AfterFullFromSingle = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            w3Tue,
            term,
            listOf(c3),
            campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        )
        assertEquals("W3 must NOT have leftover r_c2 3-4节!", 1, w3AfterFullFromSingle.size)
        assertEquals(11, w3AfterFullFromSingle.single().startPeriod)
        assertEquals(12, w3AfterFullFromSingle.single().endPeriod)

        // Step 4: Also verify single-day edit -> deleteCourseScheduleRules deletes BOTH rules!
        val c4 = c1.copy(id = "c_del_chain", name = "编译实验删除链")
        val rd1 = r1.copy(id = "r_d1", courseId = c4.id, weeks = (1..16).toSet())
        val rd2 = r1.copy(id = "r_d2", courseId = c4.id, startPeriod = 3, endPeriod = 4, weeks = (1..16).toSet())
        campusDao.upsertCourse(c4.toEntity())
        campusDao.upsertRules(listOf(rd1.toEntity(), rd2.toEntity()))
        val initDelW2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            w2Tue, term, listOf(c4), campusDao.getRulesSnapshot().map { it.toDomain() }, periodTimes
        ).single()
        repo.timetableRepository.saveSingleDayOccurrenceEdit(initDelW2, term.id, 5, 8, "5号教学楼5201")
        val singleEditedForDel = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            w2Tue,
            term,
            listOf(c4),
            campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        repo.timetableRepository.deleteCourseScheduleRules(singleEditedForDel.mergedRuleIds)
        assertEquals(
            0,
            campusDao.getRulesSnapshot().count { it.courseId == c4.id }
        )
    }

    @Test
    fun sameStudentSameDayMultipleCloudJobsClaimOneToOneAndKeepHistory() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()

        // Test BOTH orders: Order A = [CANCELLED, ARMED], Order B = [ARMED, CANCELLED], PLUS multiple unbound local rows on the same date + idempotent re-sync!
        for ((orderIdx, reverseOrder) in listOf(false, true).withIndex()) {
            dao.getLibraryBookingPlansSnapshot().forEach { dao.deleteLibraryBookingPlan(it.id) }
            // 下一个合成 Profile 使用空绑定分区，不能继承上一轮 Profile 的云身份行。
            dao.clearCloudIdentityBinding()
            val repo = buildInMemoryTestRepo("multi_job_1to1_$orderIdx")
            repo.cloudHttpTransportForTest = { _, _, _, _, _ -> """{"ok":false}""" }
            val jwt = testCloudJwt("cloud_user_same")
            repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240001", "pw_A", "2026", "3")
            repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
                cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                    cloudUserId = "cloud_user_same",
                    ssoIssuer = "https://auth.yellowpeachxgp.com",
                    ssoSubject = "sub_same",
                    displayName = "Same Student User",
                    peachBalanceMicropeach = 50_000L,
                    holdSupported = false,
                    accessToken = jwt,
                    refreshToken = "ctseal1:ref_same",
                    linkedAtEpochMillis = 1_000L
                )
            )

            // 1) Seed single local_pending (cloudJobId = null, ARMED) on 2026-11-28 + two unbound local rows on 2026-11-29!
            dao.upsertLibraryBookingPlan(
                LibraryBookingPlanEntity(
                    id = "local_pending_28",
                    schoolId = "haut",
                    executionMode = "CLOUD_HOSTED",
                    targetLocalDate = "2026-11-28",
                    targetLocalTime = "07:00:00",
                    timezoneId = "Asia/Shanghai",
                    precheckAtEpochMillis = 1_000L,
                    finalCheckAtEpochMillis = 2_000L,
                    fireAtEpochMillis = 3_000L,
                    precheckStatus = "ARMED",
                    finalCheckStatus = "ARMED",
                    fireStatus = "ARMED",
                    preferredAreaName = "五层中区",
                    preferredSeatLabel = "05桌 A座",
                    allowAlternativeSeat = true,
                    cloudJobId = null,
                    externalBookingId = null,
                    evidenceSha256 = null,
                    priceMicropeach = 10_000L,
                    paymentState = "DEBIT_PENDING",
                    status = "ARMED",
                    stateVersion = 1,
                    generation = 1,
                    lastDiagnosticMessage = "待绑定云任务",
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                    ownerCloudUserId = "cloud_user_same",
                    ownerStudentId = "20240001"
                )
            )
            dao.upsertLibraryBookingPlan(
                LibraryBookingPlanEntity(
                    id = "local_pending_29_first",
                    schoolId = "haut",
                    executionMode = "CLOUD_HOSTED",
                    targetLocalDate = "2026-11-29",
                    targetLocalTime = "07:00:00",
                    timezoneId = "Asia/Shanghai",
                    precheckAtEpochMillis = 1_000L,
                    finalCheckAtEpochMillis = 2_000L,
                    fireAtEpochMillis = 3_000L,
                    precheckStatus = "ARMED",
                    finalCheckStatus = "ARMED",
                    fireStatus = "ARMED",
                    preferredAreaName = "四层南区",
                    preferredSeatLabel = "01桌 A座",
                    allowAlternativeSeat = true,
                    cloudJobId = null,
                    externalBookingId = null,
                    evidenceSha256 = null,
                    priceMicropeach = 10_000L,
                    paymentState = "DEBIT_PENDING",
                    status = "ARMED",
                    stateVersion = 1,
                    generation = 1,
                    lastDiagnosticMessage = "待绑定29-1",
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                    ownerCloudUserId = "cloud_user_same",
                    ownerStudentId = "20240001"
                )
            )
            dao.upsertLibraryBookingPlan(
                LibraryBookingPlanEntity(
                    id = "local_pending_29_second",
                    schoolId = "haut",
                    executionMode = "CLOUD_HOSTED",
                    targetLocalDate = "2026-11-29",
                    targetLocalTime = "08:30:00",
                    timezoneId = "Asia/Shanghai",
                    precheckAtEpochMillis = 1_000L,
                    finalCheckAtEpochMillis = 2_000L,
                    fireAtEpochMillis = 3_000L,
                    precheckStatus = "ARMED",
                    finalCheckStatus = "ARMED",
                    fireStatus = "ARMED",
                    preferredAreaName = "五层中区",
                    preferredSeatLabel = "09桌 B座",
                    allowAlternativeSeat = true,
                    cloudJobId = null,
                    externalBookingId = null,
                    evidenceSha256 = null,
                    priceMicropeach = 10_000L,
                    paymentState = "DEBIT_PENDING",
                    status = "ARMED",
                    stateVersion = 1,
                    generation = 1,
                    lastDiagnosticMessage = "待绑定29-2",
                    createdAtEpochMillis = 1_100L,
                    updatedAtEpochMillis = 1_100L,
                    ownerCloudUserId = "cloud_user_same",
                    ownerStudentId = "20240001"
                )
            )

            val jobOldCancelledJson = """
                {
                  "id": "job_28_old_cancelled",
                  "plan_id": "rplan_28_old",
                  "school_binding_id": "bind_same_1",
                  "student_no": "20240001",
                  "booking_local_date": "2026-11-28",
                  "target_local_time": "07:00:00",
                  "state": "CANCELLED",
                  "display_status": "DELEGATION_STOPPED",
                  "user_intent_state": "STOP_REQUESTED",
                  "external_execution_state": "NOT_DISPATCHED",
                  "school_cancellation_state": "NOT_REQUESTED",
                  "candidate_seats": ["01桌 A座"]
                }
            """.trimIndent()
            val jobNewArmedJson = """
                {
                  "id": "job_28_new_armed",
                  "plan_id": "rplan_28_new",
                  "school_binding_id": "bind_same_1",
                  "student_no": "20240001",
                  "booking_local_date": "2026-11-28",
                  "target_local_time": "07:00:00",
                  "state": "ARMED",
                  "display_status": "ARMED",
                  "user_intent_state": "ACTIVE",
                  "external_execution_state": "NOT_DISPATCHED",
                  "school_cancellation_state": "NOT_REQUESTED",
                  "candidate_seats": ["05桌 A座"]
                }
            """.trimIndent()
            val job29FirstJson = """
                {
                  "id": "job_29_active_one",
                  "plan_id": "rplan_29_one",
                  "school_binding_id": "bind_same_1",
                  "student_no": "20240001",
                  "booking_local_date": "2026-11-29",
                  "target_local_time": "07:00:00",
                  "area_name": "四层南区",
                  "state": "ARMED",
                  "display_status": "ARMED",
                  "user_intent_state": "ACTIVE",
                  "external_execution_state": "NOT_DISPATCHED",
                  "school_cancellation_state": "NOT_REQUESTED",
                  "candidate_seats": ["01桌 A座"]
                }
            """.trimIndent()
            val job29SecondJson = """
                {
                  "id": "job_29_active_two",
                  "plan_id": "rplan_29_two",
                  "school_binding_id": "bind_same_1",
                  "student_no": "20240001",
                  "booking_local_date": "2026-11-29",
                  "target_local_time": "08:30:00",
                  "area_name": "五层中区",
                  "state": "FINAL_CHECK_OK",
                  "display_status": "FINAL_CHECK_OK",
                  "user_intent_state": "ACTIVE",
                  "external_execution_state": "NOT_DISPATCHED",
                  "school_cancellation_state": "NOT_REQUESTED",
                  "candidate_seats": ["09桌 B座"]
                }
            """.trimIndent()

            val ordered28 = if (reverseOrder) "$jobNewArmedJson,$jobOldCancelledJson" else "$jobOldCancelledJson,$jobNewArmedJson"
            val ordered29 = if (reverseOrder) "$job29SecondJson,$job29FirstJson" else "$job29FirstJson,$job29SecondJson"

            repo.cloudHttpTransportForTest = { _, _, _, _, _ ->
                """
                {
                  "ok": true,
                  "data": {
                    "auth_version": 1,
                    "user": { "cloud_user_id": "cloud_user_same", "display_name": "Same Student User" },
                    "wallet": { "peach_balance": 5.0 },
                    "consents": [{ "id": "con_same_1", "school_id": "haut", "auth_version": 1 }],
                    "school_bindings": [
                      { "id": "bind_same_1", "school_id": "haut", "student_no": "20240001", "consent_id": "con_same_1", "auth_version": 1 }
                    ],
                    "reservation_plans": [],
                    "reservation_jobs": [$ordered28,$ordered29],
                    "orders": [],
                    "parcels": []
                  }
                }
                """.trimIndent()
            }

            // First sync
            val sync1 = repo.syncOrchestrator.syncWithCampusCloud()
            org.junit.Assert.assertTrue("Sync 1 (reverse=$reverseOrder) failed: ${sync1.exceptionOrNull()}", sync1.isSuccess)

            val snapAfter1 = dao.getLibraryBookingPlansSnapshot()
            val rows28 = snapAfter1.filter { it.targetLocalDate == "2026-11-28" }
            assertEquals("Both old CANCELLED and new ARMED jobs on 2026-11-28 MUST coexist (reverse=$reverseOrder)", 2, rows28.size)
            val armed28 = rows28.single { it.cloudJobId == "job_28_new_armed" }
            val cancelled28 = rows28.single { it.cloudJobId == "job_28_old_cancelled" }
            assertEquals("ARMED", armed28.status)
            assertEquals("local_pending_28", armed28.id)
            assertEquals("CANCELLED", cancelled28.status)
            org.junit.Assert.assertNotEquals(armed28.id, cancelled28.id)

            val rows29 = snapAfter1.filter { it.targetLocalDate == "2026-11-29" }
            assertEquals("Two unbound local rows on 2026-11-29 must be claimed 1-to-1 (reverse=$reverseOrder)", 2, rows29.size)
            assertEquals("local_pending_29_first", rows29.single { it.cloudJobId == "job_29_active_one" }.id)
            assertEquals("local_pending_29_second", rows29.single { it.cloudJobId == "job_29_active_two" }.id)

            // Repeated sync idempotency: row IDs and total count remain identical!
            val idsAfter1 = snapAfter1.map { it.id to it.cloudJobId }.toSet()
            val sync2 = repo.syncOrchestrator.syncWithCampusCloud()
            org.junit.Assert.assertTrue(sync2.isSuccess)
            val snapAfter2 = dao.getLibraryBookingPlansSnapshot()
            assertEquals(idsAfter1, snapAfter2.map { it.id to it.cloudJobId }.toSet())
        }
    }

    @Test
    fun manualBuildingCorrectionKeepsDormApproximateAndCoversAllCampusBuildings() = runBlocking {
        val repo = buildInMemoryTestRepo("manual_building_correction_3")
        val campusDao = database.campusDao()
        val allBuildings = HautMockSeedData.lianhuajieBuildings +
            cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.HAUT_SONGSHANLU_BUILDINGS
        val allAliases = HautMockSeedData.defaultBuildingAliases +
            cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.HAUT_SONGSHANLU_ALIASES
        campusDao.upsertBuildings(allBuildings.map { it.toEntity() })
        campusDao.upsertBuildingAliases(allAliases.map { it.toEntity() })

        // 1) Dormitory zone ("b_dorm_ef") MUST remain FUZZY_NEEDS_CONFIRMATION even if confirmBuildingAliasForRoom is invoked!
        repo.timetableRepository.confirmBuildingAliasForRoom("莲花街校区 学生宿舍F01 W111", "b_dorm_ef")
        val afterDormConfirm = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.resolve(
            rawRoom = "莲花街校区 学生宿舍F01 W111",
            buildings = allBuildings,
            aliases = campusDao.getBuildingAliasesSnapshot().map { it.toDomain() },
            campusContext = "lianhuajie"
        )
        assertEquals(
            "Dormitory zone b_dorm_ef must NEVER become EXACT_VERIFIED building!",
            cn.edu.haut.campus.core.model.BuildingMatchStatus.FUZZY_NEEDS_CONFIRMATION,
            afterDormConfirm.status
        )

        // 2) Wrong fuzzy candidate ("A座204" -> suggests b_t2) exposes BOTH recommended shortlist AND full same-campus buildings (e.g. b_t9), excluding Songshanlu!
        val fuzzyBefore = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.resolve(
            rawRoom = "A座204",
            buildings = allBuildings,
            aliases = campusDao.getBuildingAliasesSnapshot().map { it.toDomain() },
            campusContext = "lianhuajie"
        )
        assertEquals(cn.edu.haut.campus.core.model.BuildingMatchStatus.FUZZY_NEEDS_CONFIRMATION, fuzzyBefore.status)
        org.junit.Assert.assertFalse(fuzzyBefore.candidateBuildings.any { it.id == "b_t9" })

        val fuzzyOptions = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.buildManualConfirmationOptions(
            resolution = fuzzyBefore,
            buildings = allBuildings,
            campusContext = "lianhuajie"
        )
        org.junit.Assert.assertTrue("Recommended shortlist must stay marked", "b_t2" in fuzzyOptions.recommendedIds)
        assertEquals("Recommended target must appear first", "b_t2", fuzzyOptions.orderedChoices.first().id)
        org.junit.Assert.assertTrue("Building b_t9 outside shortlist MUST be selectable", fuzzyOptions.orderedChoices.any { it.id == "b_t9" })
        org.junit.Assert.assertTrue("Building b_t38 outside shortlist MUST be selectable", fuzzyOptions.orderedChoices.any { it.id == "b_t38" })
        org.junit.Assert.assertTrue("Cross-campus Songshanlu buildings MUST NOT appear in Lianhuajie options", fuzzyOptions.orderedChoices.none { it.campusId == "songshanlu" })

        repo.timetableRepository.confirmBuildingAliasForRoom("A座204", "b_t9", "lianhuajie")
        val afterCorrectToT9 = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.resolve(
            rawRoom = "A座204",
            buildings = allBuildings,
            aliases = campusDao.getBuildingAliasesSnapshot().map { it.toDomain() },
            campusContext = "lianhuajie"
        )
        assertEquals(cn.edu.haut.campus.core.model.BuildingMatchStatus.EXACT_VERIFIED, afterCorrectToT9.status)
        assertEquals("b_t9", afterCorrectToT9.building?.id)

        // 3) Unknown classroom ("未知专教B302", UNRESOLVED) can also be corrected to b_t38 outside top-4, while cross-campus confirm to b_ss_t1 is blocked!
        val unresolvedBefore = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.resolve(
            rawRoom = "未知专教B302",
            buildings = allBuildings,
            aliases = campusDao.getBuildingAliasesSnapshot().map { it.toDomain() },
            campusContext = "lianhuajie"
        )
        assertEquals(cn.edu.haut.campus.core.model.BuildingMatchStatus.UNRESOLVED, unresolvedBefore.status)
        val unresolvedOptions = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.buildManualConfirmationOptions(
            resolution = unresolvedBefore,
            buildings = allBuildings,
            campusContext = "lianhuajie"
        )
        org.junit.Assert.assertTrue(unresolvedOptions.orderedChoices.any { it.id == "b_t38" })
        org.junit.Assert.assertTrue(unresolvedOptions.orderedChoices.none { it.id == "b_ss_t1" })

        // Cross-campus confirm attempt MUST be ignored
        repo.timetableRepository.confirmBuildingAliasForRoom("未知专教B302", "b_ss_t1", "lianhuajie")
        val afterBlockedCrossConfirm = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.resolve(
            rawRoom = "未知专教B302",
            buildings = allBuildings,
            aliases = campusDao.getBuildingAliasesSnapshot().map { it.toDomain() },
            campusContext = "lianhuajie"
        )
        assertEquals(cn.edu.haut.campus.core.model.BuildingMatchStatus.UNRESOLVED, afterBlockedCrossConfirm.status)

        // Valid same-campus confirm outside top-4 ("b_t38") succeeds!
        repo.timetableRepository.confirmBuildingAliasForRoom("未知专教B302", "b_t38", "lianhuajie")
        val afterValidUnresolvedConfirm = cn.edu.haut.campus.core.domain.ClassroomBuildingResolver.resolve(
            rawRoom = "未知专教B302",
            buildings = allBuildings,
            aliases = campusDao.getBuildingAliasesSnapshot().map { it.toDomain() },
            campusContext = "lianhuajie"
        )
        assertEquals(cn.edu.haut.campus.core.model.BuildingMatchStatus.EXACT_VERIFIED, afterValidUnresolvedConfirm.status)
        assertEquals("b_t38", afterValidUnresolvedConfirm.building?.id)
    }

    @Test
    fun historicalMergedIntoOnWeek6NeverDeletesUnselectedRuleBWhenEditingOrDeletingWeek2RuleA() = runBlocking {
        val repo = buildInMemoryTestRepo("scoped_merged_selection_p1")
        val campusDao = database.campusDao()
        val term = HautMockSeedData.defaultTerms.first { it.id == "2026-2027-1" } // starts Monday 2026-08-31
        val periodTimes = HautMockSeedData.defaultPeriodTimes
        campusDao.upsertTerms(listOf(term.toEntity()))
        campusDao.upsertPeriodTimes(periodTimes.map { it.toEntity() })
        campusDao.upsertBuildings(HautMockSeedData.lianhuajieBuildings.map { it.toEntity() })
        campusDao.upsertBuildingAliases(HautMockSeedData.defaultBuildingAliases.map { it.toEntity() })

        val course = cn.edu.haut.campus.core.model.Course(
            id = "c_ab_scope",
            name = "操作系统实验与理论",
            teacher = "李教授",
            colorArgb = 0xFF2563EB,
            source = cn.edu.haut.campus.core.model.CourseSource.OFFICIAL_JW
        )
        // A = Weeks 1..16, Tue 1-2节; B = Weeks 5..16, Tue 3-4节
        val ruleA = cn.edu.haut.campus.core.model.CourseScheduleRule(
            id = "rule_A_1_16",
            courseId = course.id,
            termId = term.id,
            weekday = java.time.DayOfWeek.TUESDAY,
            startPeriod = 1,
            endPeriod = 2,
            weeks = (1..16).toSet(),
            rawRoom = "4号教学楼4102",
            buildingId = "b_t4"
        )
        val ruleB = ruleA.copy(
            id = "rule_B_5_16",
            startPeriod = 3,
            endPeriod = 4,
            weeks = (5..16).toSet()
        )
        campusDao.upsertCourse(course.toEntity())
        campusDao.upsertRules(listOf(ruleA.toEntity(), ruleB.toEntity()))

        val w2Tue = java.time.LocalDate.of(2026, 9, 8)  // Week 2 Tue (only A runs!)
        val w6Tue = java.time.LocalDate.of(2026, 10, 6) // Week 6 Tue (A+B merged!)
        val w7Tue = java.time.LocalDate.of(2026, 10, 13) // Week 7 Tue (both A and B run)
        val w8Tue = java.time.LocalDate.of(2026, 10, 20) // Week 8 Tue (unrelated override on B)

        // Seed an unrelated single-day override on rule B on Week 8 so we assert unrelated overrides are never lost!
        repo.timetableRepository.saveOccurrenceOverride(
            cn.edu.haut.campus.core.model.OccurrenceOverride(
                id = "ov_unrelated_B_w8",
                termId = term.id,
                courseId = course.id,
                courseRuleId = ruleB.id,
                date = w8Tue,
                startPeriod = 3,
                endPeriod = 4,
                room = "5号教学楼5301",
                canceled = false,
                reason = "B第8周独立调教室"
            )
        )

        // Step 1: On Week 6, user performs single-day edit on the merged [A, B] card (creates MERGED_INTO:rule_A_1_16 on w6Tue)
        val w6Initial = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w6Tue,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals(listOf("rule_A_1_16", "rule_B_5_16"), w6Initial.mergedRuleIds)
        repo.timetableRepository.saveSingleDayOccurrenceEdit(w6Initial, term.id, 5, 8, "5号教学楼5201")

        // Same-day repeat edit on Week 6 card still preserves [A, B]
        val w6EditedOnce = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w6Tue,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals(listOf("rule_A_1_16", "rule_B_5_16"), w6EditedOnce.mergedRuleIds)
        repo.timetableRepository.saveSingleDayOccurrenceEdit(w6EditedOnce, term.id, 7, 8, "5号教学楼5202")

        // Step 2 (Path A — Edit only A from Week 2): Switch to Week 2, where card has ONLY A (mergedRuleIds = [rule_A_1_16]), and edit A's classroom full-semester!
        val w2Card = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w2Tue,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals(listOf("rule_A_1_16"), w2Card.mergedRuleIds)

        repo.timetableRepository.saveUserMergedCourseRuleEdit(
            course = course,
            primaryRule = ruleA.copy(rawRoom = "4号教学楼4205"),
            mergedRuleIds = w2Card.mergedRuleIds,
            contextDate = w2Tue
        )

        // Also verify master-rule edit (saveUserCourseEdit with contextDate = null) on ruleA preserves ruleB!
        repo.timetableRepository.saveUserCourseEdit(
            course = course,
            rule = ruleA.copy(rawRoom = "4号教学楼4205")
        )

        // Rule B (Weeks 5..16, 3-4节) AND B's unrelated Week 8 override MUST still exist intact!
        val bAfterWeek2Edit = campusDao.getRulesSnapshot().firstOrNull { it.id == "rule_B_5_16" }?.toDomain()
        org.junit.Assert.assertNotNull("Editing standalone A on Week 2 MUST NOT delete companion rule B!", bAfterWeek2Edit)
        assertEquals((5..16).toSet(), bAfterWeek2Edit!!.weeks)
        org.junit.Assert.assertNotNull(
            "Unrelated override on B (Week 8) must be preserved!",
            campusDao.getOccurrenceOverridesSnapshot().firstOrNull { it.id == "ov_unrelated_B_w8" }
        )
        val w7Occs = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w7Tue,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        )
        assertEquals("Week 7 must have A(1-2 @ 4205) and B(3-4 @ 4102)", 2, w7Occs.size)

        // Step 3 (Path B — Delete only A from Week 2): Deleting w2Card ([rule_A_1_16], contextDate = w2Tue) MUST delete ONLY A, preserving B (Weeks 5..16) and B's Week 8 override!
        repo.timetableRepository.deleteCourseScheduleRules(w2Card.mergedRuleIds, contextDate = w2Tue)
        org.junit.Assert.assertNull(campusDao.getRulesSnapshot().firstOrNull { it.id == "rule_A_1_16" })
        val bAfterWeek2Delete = campusDao.getRulesSnapshot().firstOrNull { it.id == "rule_B_5_16" }?.toDomain()
        org.junit.Assert.assertNotNull("Deleting standalone A on Week 2 MUST NOT delete companion rule B!", bAfterWeek2Delete)
        assertEquals((5..16).toSet(), bAfterWeek2Delete!!.weeks)
        org.junit.Assert.assertNotNull(
            "Unrelated override on B (Week 8) must still survive deleting A!",
            campusDao.getOccurrenceOverridesSnapshot().firstOrNull { it.id == "ov_unrelated_B_w8" }
        )
        // On Week 6, since A was deleted and dangling MERGED_INTO:A was cleaned up, B cleanly appears at 3-4节!
        val w6AfterDeleteA = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w6Tue,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals(3, w6AfterDeleteA.startPeriod)
        assertEquals(4, w6AfterDeleteA.endPeriod)

        // Step 4 (Path C — Continuing full-semester edit FROM the Week 6 edited merged card [A2(1..12), B2(5..16)]):
        // Re-seed A2(1..12, 4102) + B2(5..16, 4102) + unrelated B2 override on Week 15; single-day edit Week 6, then full-semester edit from Week 6 card!
        val ruleA2 = ruleA.copy(id = "rule_A2_1_12", weeks = (1..12).toSet(), rawRoom = "4号教学楼4102")
        val ruleB2 = ruleB.copy(id = "rule_B2_5_16", weeks = (5..16).toSet(), rawRoom = "4号教学楼4102")
        campusDao.deleteRuleById("rule_B_5_16")
        campusDao.deleteOccurrenceOverridesByRuleId("rule_B_5_16")
        campusDao.upsertRules(listOf(ruleA2.toEntity(), ruleB2.toEntity()))
        val w15Tue = java.time.LocalDate.of(2026, 12, 8) // Week 15 (standalone B2 outside A2's 1..12!)
        repo.timetableRepository.saveOccurrenceOverride(
            cn.edu.haut.campus.core.model.OccurrenceOverride(
                id = "ov_B2_w15",
                termId = term.id,
                courseId = course.id,
                courseRuleId = ruleB2.id,
                date = w15Tue,
                startPeriod = 3,
                endPeriod = 4,
                room = "6号教学楼6201",
                canceled = false,
                reason = "B2第15周独立改教室"
            )
        )
        val w6MergedA2B2 = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w6Tue,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals(listOf("rule_A2_1_12", "rule_B2_5_16"), w6MergedA2B2.mergedRuleIds)
        repo.timetableRepository.saveSingleDayOccurrenceEdit(w6MergedA2B2, term.id, 5, 8, "5号教学楼5201")

        val w6SingleEditedCard = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w6Tue,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals(listOf("rule_A2_1_12", "rule_B2_5_16"), w6SingleEditedCard.mergedRuleIds)

        // Continue full-semester edit FROM Week 6 card (shortening weeks to 1..8, 11-12节, contextDate = w6Tue):
        repo.timetableRepository.saveUserMergedCourseRuleEdit(
            course = course,
            primaryRule = ruleA2.copy(startPeriod = 11, endPeriod = 12, weeks = (1..8).toSet(), rawRoom = "3号教学楼3201"),
            mergedRuleIds = w6SingleEditedCard.mergedRuleIds,
            contextDate = w6Tue
        )
        // Week 10 (was in A2+B2 merged scope 5..12) has 0 classes; Week 15 (B2's independent weeks 13..16 + its ov_B2_w15 override!) survives intact!
        val w10Tue = java.time.LocalDate.of(2026, 11, 3)
        assertEquals(
            0,
            cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
                date = w10Tue,
                term = term,
                courses = listOf(course),
                rules = campusDao.getRulesSnapshot().map { it.toDomain() },
                periodTimes = periodTimes,
                occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
            ).size
        )
        val b2Remaining = campusDao.getRulesSnapshot().single { it.id == "rule_B2_5_16" }.toDomain()
        assertEquals((13..16).toSet(), b2Remaining.weeks)
        val w15Occ = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w15Tue,
            term = term,
            courses = listOf(course),
            rules = campusDao.getRulesSnapshot().map { it.toDomain() },
            periodTimes = periodTimes,
            occurrenceOverrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
        ).single()
        assertEquals("6号教学楼6201", w15Occ.rawRoom)

        // Step 5: Deleting FROM Week 6's single-day-edited merged card (contextDate = w6Tue) deletes BOTH merged members [A3, B3]!
        val ruleA3 = ruleA.copy(id = "rule_A3", weeks = (1..16).toSet(), rawRoom = "4号教学楼4102")
        val ruleB3 = ruleB.copy(id = "rule_B3", weeks = (5..16).toSet(), rawRoom = "4号教学楼4102")
        campusDao.upsertRules(listOf(ruleA3.toEntity(), ruleB3.toEntity()))
        val w6ForDel = cn.edu.haut.campus.core.domain.ScheduleEngine.resolveOccurrencesForDate(
            date = w6Tue,
            term = term,
            courses = listOf(course),
            rules = listOf(ruleA3, ruleB3),
            periodTimes = periodTimes
        ).single()
        repo.timetableRepository.saveSingleDayOccurrenceEdit(w6ForDel, term.id, 5, 8, "5号教学楼5201")
        // Even if only primary ID is passed alongside contextDate = w6Tue, w6Tue's absorbed companion rule_B3 IS included and deleted!
        repo.timetableRepository.deleteCourseScheduleRules(listOf("rule_A3"), contextDate = w6Tue)
        org.junit.Assert.assertNull(campusDao.getRulesSnapshot().firstOrNull { it.id == "rule_A3" })
        org.junit.Assert.assertNull(campusDao.getRulesSnapshot().firstOrNull { it.id == "rule_B3" })
    }

    @Test
    fun cloudHostedPlanAutoRefreshesLivePeachBalanceWhenCachedBalanceIsZero() = runBlocking {
        val repo = buildInMemoryTestRepo("auto_refresh_zero_cached_balance")
        val header = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"cloud_user_topup","exp":4102444800}""".toByteArray())
        val jwt = "ctseal1:$header.$payload.sig"

        repo.syncOrchestrator.saveAuthorizedSyncCredentials("20240088", "pw_88", "2026", "3")
        var walletQueried = 0
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "GET" && url.endsWith("/api/v1/reservation-quote") ->
                    // legacy 云端无报价端点：明确 404 → legacy expected-price 路径
                    """{"ok":false,"error":{"code":"NOT_FOUND","message":"no such route"}}"""
                method == "GET" && url.endsWith("/api/v1/me/wallet") -> {
                    walletQueried += 1
                    """{"ok":true,"data":{"peach_balance":6.5,"micropeach_balance":65000}}"""
                }
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"con_topup_1","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_topup_1"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{"status":"DELEGATED_ACTIVE"}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") ->
                    """{"ok":true,"data":{"plan_id":"plan_remote_1","job_id":"job_remote_topup_1","status":"ARMED"}}"""
                else -> """{"ok":true,"data":{}}"""
            }
        }

        // Initial local binding has cached balance = 0L (e.g. before user topped up on XPeach SSO)
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_topup",
                ssoIssuer = "https://sso.xpeach.codes",
                ssoSubject = "sub_topup",
                displayName = "Topup Student",
                peachBalanceMicropeach = 0L,
                holdSupported = false,
                accessToken = jwt,
                refreshToken = "ctseal1:ref_topup",
                linkedAtEpochMillis = 1_000L
            )
        )
        // Force cached Room balance back to 0L in case background sync ran
        val curBind = dao.getCloudIdentityBindingSnapshot()!!
        dao.upsertCloudIdentityBinding(curBind.copy(peachBalanceMicropeach = 0L))

        val nowCreateMs = java.time.ZonedDateTime.of(2026, 11, 14, 20, 0, 0, 0, java.time.ZoneId.of("Asia/Shanghai"))
            .toInstant().toEpochMilli()
        val created = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.CLOUD_HOSTED,
            targetDate = java.time.LocalDate.of(2026, 11, 15),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "01桌 B座",
            nowEpochMillis = nowCreateMs
        ).getOrThrow()

        org.junit.Assert.assertTrue("Must query live /api/v1/me/wallet when cached balance is 0", walletQueried >= 1)
        assertEquals("CLOUD_HOSTED", created.executionMode)
        assertEquals("job_remote_topup_1", created.cloudJobId)
        assertEquals(65_000L, dao.getCloudIdentityBindingSnapshot()?.peachBalanceMicropeach)
        repo.cloudHttpTransportForTest = null
    }

    // ---------- R3 §5：expected_price_micropeach 钉价 + 409 诚实再确认 ----------

    @Test
    fun cloudPlanPriceDrift409SurfacesReconfirmExceptionAndRestoresLocalPlan() = runBlocking {
        val repo = buildInMemoryTestRepo("price_drift_reconfirm")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = "cloud_user_A",
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_A",
                displayName = "User A",
                peachBalanceMicropeach = 50_000L,
                holdSupported = false,
                accessToken = jwtA,
                refreshToken = "ctseal1:ref_A",
                linkedAtEpochMillis = 1_000L
            )
        )
        val nowMs = java.time.ZonedDateTime.of(2026, 11, 25, 22, 0, 0, 0, java.time.ZoneId.of("Asia/Shanghai"))
            .toInstant().toEpochMilli()

        // 先存在一条同日本机排队计划：云端创建走"先原子停止本机→提交→失败补偿恢复"交接路径
        val localPlan = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 26),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            nowEpochMillis = nowMs
        ).getOrThrow()

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"consent_1","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_1"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") -> {
                    planBodies.add(body.orEmpty())
                    """{"ok":false,"error":{"code":"PRICE_DRIFT","message":"服务价格已调整","detail":{"expected_price_micropeach":10000,"current_price_micropeach":15000}}}"""
                }
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
            }
        }

        val driftCreate = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.CLOUD_HOSTED,
            targetDate = java.time.LocalDate.of(2026, 11, 26),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            nowEpochMillis = nowMs + 1_000L
        )

        // 409 价格漂移：必须抛专用再确认异常（诚实 UI 路径），绝不自动按新价重试
        org.junit.Assert.assertTrue(driftCreate.isFailure)
        val err = driftCreate.exceptionOrNull()
        org.junit.Assert.assertTrue(
            "价格漂移必须抛 CloudPlanPriceDriftException，实际: " + err,
            err is CloudPlanPriceDriftException
        )
        err as CloudPlanPriceDriftException
        assertEquals(10_000L, err.expectedPriceMicropeach)
        assertEquals(15_000L, err.currentPriceMicropeach)
        org.junit.Assert.assertTrue(err.message!!.contains("重新创建计划"))
        org.junit.Assert.assertTrue(err.message!!.contains("1.5"))

        // 请求体必须钉入创建时向用户展示的价格
        assertEquals(1, planBodies.size)
        assertEquals(10_000L, org.json.JSONObject(planBodies.single()).getLong("expected_price_micropeach"))

        // 被原子停止的本机排队计划必须按诚实补偿恢复，绝不双端并跑
        val restored = dao.getLibraryBookingPlanById(localPlan.id)!!
        org.junit.Assert.assertTrue(
            "local plan must be restored, got " + restored.status,
            restored.status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK")
        )
        repo.cloudHttpTransportForTest = null
    }

    // ---------- R4-Q2：用户确认价贯通（UI→Repo→payload）+ quote_id + 持久化成交价 ----------

    private fun saveTestCloudAccount(
        repo: CampusRepository,
        cloudUserId: String,
        refreshToken: String = "ctseal1:ref_$cloudUserId",
        balanceMicropeach: Long = 50_000L,
        accessToken: String? = null
    ) = runBlocking {
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
                cloudUserId = cloudUserId,
                ssoIssuer = "https://auth.yellowpeachxgp.com",
                ssoSubject = "sub_$cloudUserId",
                displayName = "User $cloudUserId",
                peachBalanceMicropeach = balanceMicropeach,
                holdSupported = false,
                accessToken = accessToken ?: testCloudJwt(cloudUserId),
                refreshToken = refreshToken,
                linkedAtEpochMillis = 1_000L
            )
        )
    }

    private fun expiredTestCloudJwt(sub: String): String {
        val header = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"$sub","exp":1}""".toByteArray())
        return "ctseal1:$header.$payload.sig"
    }

    private fun baseCloudCreateTransport(
        planBodies: java.util.concurrent.CopyOnWriteArrayList<String>,
        idemKeys: java.util.concurrent.CopyOnWriteArrayList<String>,
        onPlanPost: (attempt: Int) -> String
    ): (String, String, String?, String?, Map<String, String>) -> String {
        val postCount = java.util.concurrent.atomic.AtomicInteger(0)
        return { method, url, body, _, headers ->
            when {
                // legacy 云端：无 reservation-quote 端点，走仅 expected_price 钉价路径
                method == "GET" && url.endsWith("/api/v1/reservation-quote") ->
                    """{"ok":false,"error":{"code":"NOT_FOUND","message":"no route"}}"""
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"consent_1","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_1"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") -> {
                    planBodies.add(body.orEmpty())
                    idemKeys.add(headers["Idempotency-Key"].orEmpty())
                    onPlanPost(postCount.incrementAndGet())
                }
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
            }
        }
    }

    private val testNowMs: Long
        get() = java.time.ZonedDateTime.of(2026, 11, 25, 22, 0, 0, 0, java.time.ZoneId.of("Asia/Shanghai"))
            .toInstant().toEpochMilli()

    @Test
    fun `云端确定未提交时恢复原本机计划且不进入撤回原云计划的流程`() = runBlocking {
        val repo = buildInMemoryTestRepo("uncommitted_create")
        saveTestCloudAccount(repo, "cloud_user_A")
        val local = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 26), targetTimeText = "07:00:00",
            preferredAreaName = "五层中区", preferredSeatLabel = "05桌 A座", nowEpochMillis = testNowMs
        ).getOrThrow()
        val bodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val keys = java.util.concurrent.CopyOnWriteArrayList<String>()
        val transport = baseCloudCreateTransport(bodies, keys) {
            """{"ok":false,"error":{"code":"STORAGE_PERSISTENCE_FAILED","message":"计划未提交"}}"""
        }
        var reconciliationCalls = 0
        repo.cloudHttpTransportForTest = { method, url, body, token, headers ->
            // 提交前正常读取授权快照；这里只计提交失败后的补偿查询与撤回。
            if (bodies.isNotEmpty() && (url.contains("/sync/") || url.contains("stop-delegation"))) reconciliationCalls++
            transport(method, url, body, token, headers)
        }
        val result = createCloudPlan(repo, atMs = testNowMs + 1000L)
        org.junit.Assert.assertTrue(result.isFailure)
        val plans = repo.libraryBookingPlanRepository.getAllLibraryBookingPlansForAuditSnapshot()
        assertEquals(1, plans.size)
        org.junit.Assert.assertTrue(plans.single().status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK"))
        assertEquals(local.id, plans.single().id)
        assertEquals(0, reconciliationCalls)
        assertEquals(1, bodies.size)
    }

    private suspend fun createCloudPlan(
        repo: CampusRepository,
        acceptedPriceMicropeach: Long? = null,
        seat: String = "05桌 A座",
        atMs: Long
    ) = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
        executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.CLOUD_HOSTED,
        targetDate = java.time.LocalDate.of(2026, 11, 26),
        targetTimeText = "07:00:00",
        preferredAreaName = "五层中区",
        preferredSeatLabel = seat,
        acceptedPriceMicropeach = acceptedPriceMicropeach,
        nowEpochMillis = atMs,
        expectedIdentity = repo.libraryBookingPlanRepository.snapshotBookingSubmissionIdentity()
    )

    @Test
    fun cloudPlanPriceDriftConfirmCarriesAcceptedPriceAndPersistsExactlyOnePlan() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("price_confirm_loop")
        saveTestCloudAccount(repo, "cloud_user_A")

        // 先存在一条同日本机排队计划：云端创建走「先原子停止本机→提交→失败补偿恢复」交接路径
        val localPlan = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 26),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            nowEpochMillis = testNowMs
        ).getOrThrow()

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val idemKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        val postAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        repo.cloudHttpTransportForTest = baseCloudCreateTransport(planBodies, idemKeys) { attempt ->
            postAttempts.incrementAndGet()
            if (attempt == 1) {
                // 服务端 100→200：第一次 POST 以 409 PRICE_DRIFT 明确拒绝（provably pre-persist）
                """{"ok":false,"error":{"code":"PRICE_DRIFT","message":"服务价格已调整","detail":{"expected_price_micropeach":10000,"current_price_micropeach":20000}}}"""
            } else {
                """{"ok":true,"data":{"job_id":"job_p200","plan_id":"plan_p200","status":"ARMED"}}"""
            }
        }

        // 第一次创建：钉入展示常量价 10000 → 409 → CloudPlanPriceDriftException（云端无计划，本机补偿恢复）
        val driftCreate = createCloudPlan(repo, atMs = testNowMs + 1_000L)
        val err = driftCreate.exceptionOrNull()
        org.junit.Assert.assertTrue("必须抛 CloudPlanPriceDriftException，实际: $err", err is CloudPlanPriceDriftException)
        err as CloudPlanPriceDriftException
        assertEquals(10_000L, err.expectedPriceMicropeach)
        assertEquals(20_000L, err.currentPriceMicropeach)
        assertEquals(1, postAttempts.get())
        assertEquals(10_000L, org.json.JSONObject(planBodies[0]).getLong("expected_price_micropeach"))

        // 用户取消路径：本机排队计划已诚实恢复，且绝不自动重发（POST 计数保持 1）
        val restoredLocal = dao.getLibraryBookingPlanById(localPlan.id)!!
        org.junit.Assert.assertTrue(
            "cancel keeps original local plan, got " + restoredLocal.status,
            restoredLocal.status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK")
        )
        assertEquals("user CANCEL → no second POST", 1, postAttempts.get())
        org.junit.Assert.assertTrue(
            dao.getLibraryBookingPlansSnapshot().none {
                it.executionMode == "CLOUD_HOSTED" && it.targetLocalDate == "2026-11-26"
            }
        )

        // 用户明确接受新价 → 全新业务键第二次创建，POST 钉入确认价 20000
        val confirmed = createCloudPlan(
            repo,
            acceptedPriceMicropeach = err.currentPriceMicropeach,
            atMs = testNowMs + 2_000L
        ).getOrThrow()

        assertEquals(2, postAttempts.get())
        assertEquals(20_000L, org.json.JSONObject(planBodies[1]).getLong("expected_price_micropeach"))
        // 前次 409 已证明 pre-persist → 确认重发必须是全新业务键，且恰好产生一个计划
        org.junit.Assert.assertTrue(idemKeys[0].isNotBlank())
        org.junit.Assert.assertTrue(idemKeys[1].isNotBlank())
        org.junit.Assert.assertNotEquals("fresh business key per confirm attempt", idemKeys[0], idemKeys[1])
        assertEquals("job_p200", confirmed.cloudJobId)
        // 持久化的是用户确认的原成交价 20000，而非今日常量价
        assertEquals(20_000L, confirmed.priceMicropeach)
        val cloudRows = dao.getLibraryBookingPlansSnapshot().filter {
            it.executionMode == "CLOUD_HOSTED" && it.targetLocalDate == "2026-11-26" && it.status != "CANCELLED"
        }
        assertEquals("exactly ONE cloud plan row", 1, cloudRows.size)
        assertEquals(20_000L, cloudRows.single().priceMicropeach)
        // 本机排队计划已按云端交接让位（原子停止，绝不双引擎并跑）
        assertEquals("CANCELLED", dao.getLibraryBookingPlanById(localPlan.id)!!.status)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun cloudPlanSecondSubmitHittingAnotherDriftTriggersAnotherReconfirmRound() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("price_second_drift")
        saveTestCloudAccount(repo, "cloud_user_A")

        val localPlan = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2026, 11, 26),
            targetTimeText = "07:00:00",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            nowEpochMillis = testNowMs
        ).getOrThrow()

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val idemKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        val postAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        repo.cloudHttpTransportForTest = baseCloudCreateTransport(planBodies, idemKeys) { attempt ->
            postAttempts.incrementAndGet()
            // 每次提交都被服务端以更高的新价拒绝：100→200→250，绝不静默升级
            val newPrice = 15_000L + attempt * 5_000L
            """{"ok":false,"error":{"code":"PRICE_DRIFT","message":"价格又调整","detail":{"expected_price_micropeach":${10_000L + (attempt - 1) * 10_000L},"current_price_micropeach":$newPrice}}}"""
        }

        val err1 = createCloudPlan(repo, atMs = testNowMs + 1_000L).exceptionOrNull()
            as CloudPlanPriceDriftException
        assertEquals(10_000L, err1.expectedPriceMicropeach)
        assertEquals(20_000L, err1.currentPriceMicropeach)

        // 用户接受 20000 重发 → 服务端又调到 25000 → 又一发 409，又一轮诚实再确认（无静默升级）
        val err2 = createCloudPlan(
            repo,
            acceptedPriceMicropeach = err1.currentPriceMicropeach,
            atMs = testNowMs + 2_000L
        ).exceptionOrNull() as CloudPlanPriceDriftException
        assertEquals(20_000L, err2.expectedPriceMicropeach)
        assertEquals(25_000L, err2.currentPriceMicropeach)

        assertEquals(2, postAttempts.get())
        assertEquals(20_000L, org.json.JSONObject(planBodies[1]).getLong("expected_price_micropeach"))
        org.junit.Assert.assertTrue(
            "两轮均 pre-persist → 云端绝无任何计划落库",
            dao.getLibraryBookingPlansSnapshot().none { it.executionMode == "CLOUD_HOSTED" }
        )
        // 每轮失败都按诚实补偿恢复本机计划
        org.junit.Assert.assertTrue(
            dao.getLibraryBookingPlanById(localPlan.id)!!.status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK")
        )
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun cloudPlanTokenRefreshResubmitStillCarriesAcceptedPriceNotConstant() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("price_refresh_resubmit")
        // 种入已过期的访问令牌：首个令牌解析必须真实命中 /auth/refresh 换取新令牌
        saveTestCloudAccount(
            repo,
            "cloud_user_A",
            refreshToken = "ctseal1:ref_A",
            accessToken = expiredTestCloudJwt("cloud_user_A")
        )

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val idemKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        val postAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        val refreshCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val base = baseCloudCreateTransport(planBodies, idemKeys) { attempt ->
            postAttempts.incrementAndGet()
            if (attempt == 1) {
                // 第一次 POST：令牌过期被拒（pre-persist，可安全刷新重提交）
                """{"ok":false,"error":{"code":"CLOUD_AUTH_REQUIRED","message":"token expired"}}"""
            } else {
                """{"ok":true,"data":{"job_id":"job_refreshed","plan_id":"plan_refreshed"}}"""
            }
        }
        repo.cloudHttpTransportForTest = { method, url, body, token, headers ->
            if (method == "POST" && url.endsWith("/api/v1/auth/refresh")) {
                refreshCalls.incrementAndGet()
                """{"ok":true,"data":{"access_token":"${testCloudJwt("cloud_user_A")}","refresh_token":"ctseal1:ref_A2"}}"""
            } else {
                base(method, url, body, token, headers)
            }
        }

        // 用户已确认 20000 的创建：首次 POST 令牌过期 → 刷新后重提交必须仍钉入确认价而非回落常量价
        val created = createCloudPlan(
            repo,
            acceptedPriceMicropeach = 20_000L,
            atMs = testNowMs + 1_000L
        ).getOrThrow()

        assertEquals(2, postAttempts.get())
        org.junit.Assert.assertTrue("必须发生令牌刷新重提交", refreshCalls.get() >= 1)
        assertEquals(20_000L, org.json.JSONObject(planBodies[0]).getLong("expected_price_micropeach"))
        assertEquals(20_000L, org.json.JSONObject(planBodies[1]).getLong("expected_price_micropeach"))
        // 同一次业务尝试的重提交沿用同一幂等键（服务端幂等去重）
        assertEquals(idemKeys[0], idemKeys[1])
        // 同身份 refresh 重提必须完整保留计划参数（日期/座位/区域/次数）
        val firstBody = org.json.JSONObject(planBodies[0])
        val secondBody = org.json.JSONObject(planBodies[1])
        assertEquals(firstBody.getString("target_local_date"), secondBody.getString("target_local_date"))
        assertEquals(
            firstBody.getJSONArray("preferred_seat_ids").toString(),
            secondBody.getJSONArray("preferred_seat_ids").toString()
        )
        assertEquals(firstBody.getString("area_name"), secondBody.getString("area_name"))
        assertEquals(firstBody.getInt("repeat_days"), secondBody.getInt("repeat_days"))
        assertEquals("job_refreshed", created.cloudJobId)
        assertEquals(20_000L, created.priceMicropeach)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun cloudPlanQuoteOfferedAttachesQuoteIdAndQuoteDriftPreemptsPlanPost() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("price_quote_flow")
        saveTestCloudAccount(repo, "cloud_user_A")

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val idemKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        val postAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        val quotePrice = java.util.concurrent.atomic.AtomicLong(20_000L)
        repo.cloudHttpTransportForTest = { method, url, body, _, headers ->
            when {
                // cloud 338d501+：真实契约 reservation-quote envelope（PRICE_QUOTE 语义）
                method == "GET" && url.endsWith("/api/v1/reservation-quote") ->
                    """{"ok":true,"data":{"quote_id":"quote_srv_9","cloud_user_id":"cloud_user_A","amount_micropeach":${quotePrice.get()},"price_version":1,"unit":"MICROPEACH","issued_at":"2026-11-15T17:00:00Z","expires_at":"2027-01-01T00:00:00Z","quote_hash":"h_srv9"}}"""
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"consent_1","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_1"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") -> {
                    planBodies.add(body.orEmpty())
                    idemKeys.add(headers["Idempotency-Key"].orEmpty())
                    postAttempts.incrementAndGet()
                    """{"ok":true,"data":{"job_id":"job_quoted","plan_id":"plan_quoted"}}"""
                }
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
            }
        }

        // 服务端提供 quote 且与确认价一致 → 计划体携带 quote_id + expected_price
        val created = createCloudPlan(
            repo,
            acceptedPriceMicropeach = 20_000L,
            atMs = testNowMs + 1_000L
        ).getOrThrow()
        assertEquals(1, postAttempts.get())
        val sentBody = org.json.JSONObject(planBodies.single())
        assertEquals(20_000L, sentBody.getLong("expected_price_micropeach"))
        assertEquals("quote_srv_9", sentBody.getString("quote_id"))
        assertEquals(20_000L, created.priceMicropeach)

        // 报价再次变化（quote=25000 vs 用户上次确认 20000）→ 计划 POST 前即漂移再确认，POST 计数不变
        quotePrice.set(25_000L)
        val err = createCloudPlan(
            repo,
            acceptedPriceMicropeach = 20_000L,
            seat = "08桌 B座",
            atMs = testNowMs + 2_000L
        ).exceptionOrNull()
        org.junit.Assert.assertTrue(err is CloudPlanPriceDriftException)
        err as CloudPlanPriceDriftException
        assertEquals(20_000L, err.expectedPriceMicropeach)
        assertEquals(25_000L, err.currentPriceMicropeach)
        // 报价单短路的漂移必须带回完整新报价（quote_id），供 UI 如实再确认
        assertEquals("quote_srv_9", err.proposedQuote?.quoteId)
        assertEquals("quote 漂移必须短路在计划 POST 之前", 1, postAttempts.get())
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun cloudPlanAcceptedPriceDoesNotCarryOverAcrossIdentitiesAndRowKeepsOriginal() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("price_identity_iso")
        saveTestCloudAccount(repo, "cloud_user_A")

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val idemKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        repo.cloudHttpTransportForTest = baseCloudCreateTransport(planBodies, idemKeys) { _ ->
            """{"ok":true,"data":{"job_id":"job_iso","plan_id":"plan_iso"}}"""
        }

        // 身份 A：以确认价 20000 创建 → 行上持久化原成交价
        val createdA = createCloudPlan(
            repo,
            acceptedPriceMicropeach = 20_000L,
            atMs = testNowMs + 1_000L
        ).getOrThrow()
        assertEquals(20_000L, createdA.priceMicropeach)
        assertEquals("cloud_user_A", createdA.ownerCloudUserId)

        // A→B 换号：B 的全新创建绝不携带 A 的确认价残留，必须回退展示常量价 10000
        saveTestCloudAccount(repo, "cloud_user_B")
        val createdB = createCloudPlan(
            repo,
            seat = "09桌 C座",
            atMs = testNowMs + 2_000L
        ).getOrThrow()
        assertEquals("cloud_user_B", createdB.ownerCloudUserId)
        assertEquals(10_000L, createdB.priceMicropeach)
        assertEquals(2, planBodies.size)
        assertEquals(
            "B 的创建不得携带 A 的确认价（无跨身份残留）",
            10_000L,
            org.json.JSONObject(planBodies[1]).getLong("expected_price_micropeach")
        )
        // A 的持久化记录在全局/换号之后仍保留原成交价 20000
        assertEquals(20_000L, dao.getLibraryBookingPlanById(createdA.id)!!.priceMicropeach)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun cloudPlanRowKeepsAcceptedPriceThroughCloudSyncMerge() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("price_sync_merge")
        saveTestCloudAccount(repo, "cloud_user_A")

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val idemKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        repo.cloudHttpTransportForTest = baseCloudCreateTransport(planBodies, idemKeys) { _ ->
            """{"ok":true,"data":{"job_id":"job_keep_price","plan_id":"plan_keep_price"}}"""
        }

        // 以确认价 25000 创建 → 行上持久化 25000
        val created = createCloudPlan(
            repo,
            acceptedPriceMicropeach = 25_000L,
            atMs = testNowMs + 1_000L
        ).getOrThrow()
        assertEquals(25_000L, created.priceMicropeach)
        assertEquals("job_keep_price", created.cloudJobId)

        // 之后全局价回落：云端同步快照返回同 jobId + 订单现价 1.0 🍑（10000）
        // → 对账合并必须沿用本地原成交价 25000，绝不按今日全局价改写历史记录
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            when {
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") ->
                    """{"ok":true,"data":{"auth_version":1,"user":{"cloud_user_id":"cloud_user_A"},"consents":[{"id":"consent_1","school_id":"haut","auth_version":1}],"school_bindings":[{"id":"bind_1","school_id":"haut","student_no":"","consent_id":"consent_1","auth_version":1}]}}"""
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    """
                    {
                      "ok": true,
                      "data": {
                        "auth_version": 1,
                        "user": { "cloud_user_id": "cloud_user_A" },
                        "wallet": { "peach_balance": 5.0 },
                        "consents": [{ "id": "consent_1", "school_id": "haut", "auth_version": 1 }],
                        "school_bindings": [{ "id": "bind_1", "school_id": "haut", "student_no": "", "consent_id": "consent_1", "auth_version": 1 }],
                        "reservation_plans": [],
                        "reservation_jobs": [
                          { "id": "job_keep_price", "plan_id": "${created.id}", "booking_local_date": "2026-11-26", "target_local_time": "07:00:00", "state": "ARMED", "display_status": "ARMED", "user_intent_state": "ACTIVE", "external_execution_state": "NOT_DISPATCHED", "school_cancellation_state": "NOT_REQUESTED", "candidate_seats": ["05桌 A座"] }
                        ],
                        "orders": [
                          { "id": "order_1", "job_id": "job_keep_price", "price_peach": 1.0, "payment_state": "DEBIT_PENDING", "created_at": "2026-11-25T14:00:00Z" }
                        ],
                        "parcels": []
                      }
                    }
                    """.trimIndent()
                else -> """{"ok":true,"data":{}}"""
            }
        }

        val syncRes = repo.syncOrchestrator.syncWithCampusCloud()
        org.junit.Assert.assertTrue("sync must succeed: ${syncRes.exceptionOrNull()}", syncRes.isSuccess)
        val merged = dao.getLibraryBookingPlanById(created.id)!!
        assertEquals(
            "对账合并必须保留原成交价（25000），绝不按今日全局价/订单价覆盖",
            25_000L,
            merged.priceMicropeach
        )
        repo.cloudHttpTransportForTest = null
    }

    // ---------- R5-C：令牌刷新重提交身份复验（发起前/返回后/凭据写回前三点 + studentNo + 已验证 base） ----------

    @Test
    fun cloudPlanSubmitRetryNeverFiresRefreshAfterAccountSwitch() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("r5c_switch_retry")
        saveTestCloudAccount(
            repo,
            "cloud_user_A",
            refreshToken = "ctseal1:ref_A",
            accessToken = testCloudJwt("cloud_user_A")
        )

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val idemKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        val postAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        val refreshCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val base = baseCloudCreateTransport(planBodies, idemKeys) { attempt ->
            postAttempts.incrementAndGet()
            if (attempt == 1) {
                // 首次 POST：服务端 401（pre-persist）→ 触发令牌刷新重提路径
                """{"ok":false,"error":{"code":"CLOUD_AUTH_REQUIRED","message":"token expired"}}"""
            } else {
                """{"ok":true,"data":{"job_id":"job_should_never","plan_id":"plan_should_never"}}"""
            }
        }
        repo.cloudHttpTransportForTest = { method, url, body, token, headers ->
            if (method == "POST" && url.endsWith("/api/v1/auth/refresh")) {
                refreshCalls.incrementAndGet()
                """{"ok":true,"data":{"access_token":"${testCloudJwt("cloud_user_A")}","refresh_token":"ctseal1:ref_A2"}}"""
            } else {
                base(method, url, body, token, headers)
            }
        }

        // 首 POST 401 暂停 → 切号 A→B（refresh 发起前的确定性交错）→ 旧提交绝不得携新 token 重试
        repo.cloudSubmitRetryBarrierHookForTest = {
            saveTestCloudAccount(
                repo,
                "cloud_user_B",
                refreshToken = "ctseal1:ref_B",
                accessToken = testCloudJwt("cloud_user_B")
            )
        }

        val res = createCloudPlan(repo, atMs = testNowMs + 1_000L)
        org.junit.Assert.assertTrue(res.isFailure)
        assertEquals("旧提交不得携新 token 重试：绝无第二笔计划 POST", 1, postAttempts.get())
        assertEquals("切号后旧会话 refresh 绝不发起", 0, refreshCalls.get())
        org.junit.Assert.assertTrue(
            "切号后 A 的云计划绝不可落库",
            dao.getLibraryBookingPlansSnapshot().none {
                it.executionMode == "CLOUD_HOSTED" && it.ownerCloudUserId == "cloud_user_A" && it.status != "CANCELLED"
            }
        )
        repo.cloudSubmitRetryBarrierHookForTest = null
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun cloudPlanRefreshResultDroppedAndCacheUntouchedAfterBaseAba() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("r5c_base_aba")
        // 本例只交错计划提交的 refresh；登录自动同步另有实际入口回归覆盖。
        // 先排空仓库自己的后台任务，避免它抢占本例用于计划提交的网络闩锁。
        val backgroundScope = CampusRepository::class.java.getDeclaredField("repoScope").let {
            it.isAccessible = true
            it.get(repo) as kotlinx.coroutines.CoroutineScope
        }
        backgroundScope.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin()
        saveTestCloudAccount(
            repo,
            "cloud_user_A",
            refreshToken = "ctseal1:ref_A",
            accessToken = expiredTestCloudJwt("cloud_user_A")
        )
        // 已验证 base：快照必须沿用它发起 refresh（绝不回落默认网关）
        val verifiedBase = "https://mirror-r5a.example.com"
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = verifiedBase)
        )

        val refreshEntered = kotlinx.coroutines.CompletableDeferred<Unit>()
        val releaseRefresh = kotlinx.coroutines.CompletableDeferred<Unit>()
        val refreshUrls = java.util.concurrent.CopyOnWriteArrayList<String>()
        val refreshTokenBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val refreshCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val postAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        val base = baseCloudCreateTransport(planBodies, java.util.concurrent.CopyOnWriteArrayList()) { _ ->
            postAttempts.incrementAndGet()
            """{"ok":true,"data":{"job_id":"job_after_aba","plan_id":"plan_after_aba"}}"""
        }
        repo.cloudHttpTransportForTest = { method, url, body, token, headers ->
            if (method == "POST" && url.endsWith("/api/v1/auth/refresh")) {
                refreshUrls.add(url)
                refreshTokenBodies.add(org.json.JSONObject(body ?: "{}").optString("refresh_token"))
                if (refreshCalls.incrementAndGet() == 1) {
                    refreshEntered.complete(Unit)
                    kotlinx.coroutines.runBlocking {
                        kotlinx.coroutines.withTimeout(15_000) { releaseRefresh.await() }
                    }
                    """{"ok":true,"data":{"access_token":"${testCloudJwt("cloud_user_A")}","refresh_token":"ctseal1:ref_A2"}}"""
                } else {
                    """{"ok":true,"data":{"access_token":"${testCloudJwt("cloud_user_A")}","refresh_token":"ctseal1:ref_A3"}}"""
                }
            } else {
                base(method, url, body, token, headers)
            }
        }

        // refresh 网络往返期间 base A→B→A：世代推进两次，旧会话快照永久失效
        val submitJob = async(kotlinx.coroutines.Dispatchers.IO) {
            createCloudPlan(repo, atMs = testNowMs + 1_000L)
        }
        kotlinx.coroutines.withTimeout(10_000) { refreshEntered.await() }
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = "https://mirror-r5b.example.com")
        )
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = verifiedBase)
        )
        releaseRefresh.complete(Unit)
        val firstRes = kotlinx.coroutines.withTimeout(10_000) { submitJob.await() }

        org.junit.Assert.assertTrue("刷新期间身份已变更的旧提交必须失败", firstRes.isFailure)
        assertEquals("被丢弃的 refresh 结果绝不许触发重提交", 0, postAttempts.get())
        org.junit.Assert.assertTrue(
            "refresh 网络地址必须沿已验证 base",
            refreshUrls.isNotEmpty() && refreshUrls.all { it.startsWith(verifiedBase) }
        )

        // 新会话快照下的新提交：第二次 refresh 必须仍用原始 ref_A——
        // 证明上一轮 refresh 结果（ref_A2）已被丢弃、凭据绝无被旧会话污染
        val secondRes = createCloudPlan(repo, atMs = testNowMs + 2_000L)
        org.junit.Assert.assertTrue("新会话提交应成功: ${secondRes.exceptionOrNull()}", secondRes.isSuccess)
        assertEquals(2, refreshCalls.get())
        assertEquals("ctseal1:ref_A", refreshTokenBodies[0])
        assertEquals(
            "旧会话 refresh 结果绝不许写入当前凭据（ref_A2 不得出现在第二次 refresh 请求）",
            "ctseal1:ref_A",
            refreshTokenBodies[1]
        )
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `自动同步刷新登录必须使用已配置的云地址`() = runBlocking {
        val repo = buildInMemoryTestRepo("sync_refresh_configured_base")
        val expectedBase = "https://isolated-cloud.example.com"
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = expectedBase)
        )
        val refreshUrls = java.util.concurrent.CopyOnWriteArrayList<String>()
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/auth/refresh") -> {
                    refreshUrls += url
                    """{"ok":true,"data":{"access_token":"${testCloudJwt("cloud_user_A")}","refresh_token":"ctseal1:ref_A2"}}"""
                }
                url.endsWith("/api/v1/sync/snapshot") ->
                    """{"ok":true,"data":{"auth_version":1,"user":{"cloud_user_id":"cloud_user_A"},"wallet":{"peach_balance":5.0},"school_bindings":[],"consents":[],"reservation_plans":[],"reservation_jobs":[],"orders":[],"parcels":[]}}"""
                else -> """{"ok":true,"data":{}}"""
            }
        }
        saveTestCloudAccount(repo, "cloud_user_A", accessToken = expiredTestCloudJwt("cloud_user_A"))
        val result = repo.syncOrchestrator.syncWithCampusCloud()
        org.junit.Assert.assertTrue("隔离同步应成功：${result.exceptionOrNull()}", result.isSuccess)
        org.junit.Assert.assertTrue("必须实际触发登录刷新", refreshUrls.isNotEmpty())
        org.junit.Assert.assertTrue("不能把刷新凭据发往默认云地址：$refreshUrls",
            refreshUrls.all { it == "$expectedBase/api/v1/auth/refresh" })
    }

    @Test
    fun `同步请求期间换云地址后不得刷新并重发旧请求`() = runBlocking {
        val repo = buildInMemoryTestRepo("sync_retry_changed_base")
        val backgroundScope = CampusRepository::class.java.getDeclaredField("repoScope").let {
            it.isAccessible = true
            it.get(repo) as kotlinx.coroutines.CoroutineScope
        }
        backgroundScope.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin()
        val originalBase = "https://cloud-original.example.com"
        repo.campusServicesRepository.updateNetworkProxyConfig(cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = originalBase))
        saveTestCloudAccount(repo, "cloud_user_A")
        var syncPosts = 0
        var refreshCalls = 0
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                url.endsWith("/api/v1/auth/refresh") -> {
                    refreshCalls++
                    """{"ok":true,"data":{"access_token":"${testCloudJwt("cloud_user_A")}","refresh_token":"ctseal1:ref_A2"}}"""
                }
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") -> {
                    syncPosts++
                    runBlocking { repo.campusServicesRepository.updateNetworkProxyConfig(
                        cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = "https://cloud-next.example.com")) }
                    """{"ok":false,"error":{"code":"UNAUTHORIZED","message":"隔离测试会话过期"}}"""
                }
                else -> """{"ok":true,"data":{"auth_version":1,"user":{"cloud_user_id":"cloud_user_A"},"school_bindings":[],"consents":[]}}"""
            }
        }
        org.junit.Assert.assertTrue(repo.syncOrchestrator.syncWithCampusCloud().isFailure)
        assertEquals("换址后旧同步不得进入新会话的刷新", 0, refreshCalls)
        assertEquals("不能携新会话令牌重发旧地址请求", 1, syncPosts)
    }

    @Test
    fun cloudPlanAmbiguousResponseNeverResubmitsBeforeKeyReconcile() = runBlocking {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "cloud_auth_provenance").deleteRecursively()
        val repo = buildInMemoryTestRepo("r5c_ambiguous")
        saveTestCloudAccount(repo, "cloud_user_A")

        val planBodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val idemKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        val postAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        val deletedPlanKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
        repo.cloudHttpTransportForTest = { method, url, body, _, headers ->
            when {
                method == "POST" && url.endsWith("/api/v1/me/consents") ->
                    """{"ok":true,"data":{"id":"consent_1","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") ->
                    """{"ok":true,"data":{"id":"bind_1"}}"""
                method == "POST" && url.endsWith("/complete") ->
                    """{"ok":true,"data":{}}"""
                method == "POST" && url.endsWith("/api/v1/reservation-plans") -> {
                    postAttempts.incrementAndGet()
                    idemKeys.add(headers["Idempotency-Key"].orEmpty())
                    // 已发出但响应中断：结果未知 → ResponseAmbiguous（绝不双发同一业务键！）
                    throw java.io.IOException("connection reset mid-response")
                }
                method == "GET" && url.endsWith("/api/v1/sync/snapshot") ->
                    """{"ok":true,"data":{"reservation_plans":[],"reservation_jobs":[]}}"""
                method == "DELETE" && url.contains("/api/v1/reservation-plans/") -> {
                    deletedPlanKeys.add(url.substringAfterLast('/'))
                    """{"ok":false,"error":{"code":"NOT_FOUND","message":"no such plan"}}"""
                }
                else -> """{"ok":false,"error":{"code":"NOT_FOUND","message":"unexpected"}}"""
            }
        }

        val res = createCloudPlan(repo, atMs = testNowMs + 1_000L)
        org.junit.Assert.assertTrue(res.isFailure)
        assertEquals("已发未知响应绝不可双发：计划 POST 恰一次", 1, postAttempts.get())
        // 先按原业务键（idempotency key = planId）向云端权威核实，绝不盲发第二笔
        assertEquals(1, idemKeys.size)
        org.junit.Assert.assertTrue(
            "核实撤回必须携带原业务键",
            deletedPlanKeys.isNotEmpty() && deletedPlanKeys.all { it == idemKeys.single() }
        )
        repo.cloudHttpTransportForTest = null
    }
}
