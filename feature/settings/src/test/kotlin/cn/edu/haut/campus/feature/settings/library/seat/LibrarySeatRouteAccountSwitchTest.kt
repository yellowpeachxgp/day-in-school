package cn.edu.haut.campus.feature.settings.library.seat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.LibraryRegionSeatsSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionOutcome
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionType
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingRecord
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingStatus
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatRefreshSource
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.LibrarySeatUserInfo
import cn.edu.haut.campus.core.campusservices.LibraryStudyRegionItem
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.LibraryDelegationResult
import cn.edu.haut.campus.core.database.LibraryDelegationState
import cn.edu.haut.campus.core.database.LibrarySeatCloudScope
import cn.edu.haut.campus.core.database.LibrarySeatPagePlans
import cn.edu.haut.campus.feature.settings.library.seat.state.BookingSubmissionIdentity
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanScope
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanSnapshot
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiAction
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiState
import cn.edu.haut.campus.feature.settings.library.seat.ui.LibrarySeatDialogContent
import cn.edu.haut.campus.feature.settings.library.seat.ui.LocalLibrarySeatDialogHost
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w480dp-h960dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibrarySeatRouteAccountSwitchTest {
    @get:Rule
    val compose = createComposeRule()

    private val streamScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun closeStreams() = streamScope.cancel()

    @Test
    fun successfulLoginWaitsForMatchingPreferencesAndPlans() = verifySwitch(loginSucceeds = true)

    @Test
    fun failedLoginKeepsPreviousPlansHiddenUntilBindingAndPlansAgree() = verifySwitch(loginSucceeds = false)

    private fun verifySwitch(loginSucceeds: Boolean) {
        val firstA = owner("甲", "甲初次绑定")
        val b = owner("乙", "乙绑定")
        val verifiedB = b.copy(credentialAccountId = "乙重新验证")
        val returnA = firstA.copy(credentialAccountId = "甲再次绑定")
        val planA = historyPlan(firstA, "2041-05-08", "甲侧座位", "甲侧旧诊断")
        val planB = historyPlan(b, "2041-06-09", "乙侧座位", "乙侧预约诊断")
        val identity = MutableStateFlow(firstA)
        val preferences = MutableStateFlow(preferencesFor(firstA))
        val cloud = MutableStateFlow(LibrarySeatCloudScope(firstA.profileId, 0L, null))
        val plans = MutableStateFlow(snapshot(firstA, cloud.value, planA))
        val actions = SeatActions(firstA)
        showRoute(identity, preferences, cloud, plans, actions)

        assertPlanShown(planA)
        startBinding("换账号", b)
        assertPlanHidden(planA)
        compose.runOnIdle {
            assertEquals(b.studentNo, actions.requestedStudent)
            actions.finishBinding(b, loginSucceeds)
        }
        if (loginSucceeds) {
            compose.onNodeWithText("登录图书馆选座账号").assertDoesNotExist()
        } else {
            compose.onNodeWithText("保存并登录").assertIsEnabled()
            compose.onNodeWithText("取消").performClick()
        }
        assertPlanHidden(planA)
        assertPlanHidden(planB)
        compose.onAllNodesWithText(SeatActions.HISTORY_TITLE, substring = true).assertCountEquals(0)

        if (loginSucceeds) {
            identity.value = b
            assertPlanHidden(planA)
            preferences.value = preferencesFor(b)
            assertPlanHidden(planA)
            assertPlanHidden(planB)
            plans.value = snapshot(b, cloud.value, planB)
        } else {
            plans.value = snapshot(b, cloud.value, planB)
            assertPlanHidden(planA)
            assertPlanHidden(planB)
            preferences.value = preferencesFor(b)
            assertPlanHidden(planB)
            identity.value = b
            compose.onNodeWithText("乙侧登录失败").assertIsDisplayed()
            // 即使偏好、候选归属与计划都对齐，错误凭据也未获得校方授权读取。
            assertPlanHidden(planA)
            assertPlanHidden(planB)
            compose.onAllNodesWithText("预约记录", substring = true).assertCountEquals(0)

            startBinding("重新绑定", verifiedB)
            compose.runOnIdle { actions.finishBinding(verifiedB, succeeds = true) }
            assertPlanHidden(planB)
            identity.value = verifiedB
            assertPlanHidden(planB)
            plans.value = snapshot(verifiedB, cloud.value, planB)
        }
        assertPlanShown(planB)
        assertPlanHidden(planA)
        startBinding("换账号", returnA)
        compose.runOnIdle { actions.finishBinding(returnA, succeeds = true) }
        assertPlanHidden(planB)

        identity.value = returnA
        preferences.value = preferencesFor(returnA)
        // 同一个学号此前的快照也不能冒充本次绑定读取的结果。
        plans.value = snapshot(firstA, cloud.value, planA)
        assertPlanHidden(planA)
        assertPlanHidden(planB)
        plans.value = snapshot(returnA, cloud.value, planA)
        assertPlanShown(planA)
        assertPlanHidden(planB)
        compose.onNodeWithText("预约记录 (1)").performClick()
        compose.onNodeWithText("合成记录区 · ${SeatActions.HISTORY_TITLE}号座").assertIsDisplayed()
        assertTrue(actions.overviewReads.contains(returnA))
    }

    @Test
    fun cloudSwitchAndLogoutRequireMatchingPlanAndSessionGenerationInBothOrders() {
        val school = owner("甲", "甲绑定")
        val cloudA = cloud(school, "合成云甲", 1L)
        val cloudB = cloud(school, "合成云乙", 2L)
        val cloudBRelogin = cloud(school, "合成云乙", 3L)
        val signedOut = LibrarySeatCloudScope(school.profileId, 4L, null)
        val planA = historyPlan(school, "2041-05-08", "云甲座位", "云甲旧诊断").copy(
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            ownerCloudUserId = cloudA.session?.cloudUserId
        )
        val planB = planA.copy(
            id = "合成云计划乙", ownerCloudUserId = cloudB.session?.cloudUserId,
            targetLocalDate = "2041-06-09", preferredSeatLabel = "云乙座位", lastDiagnosticMessage = "云乙旧诊断"
        )
        val reloginPlanB = planB.copy(lastDiagnosticMessage = "云乙当前诊断")
        val localPlan = historyPlan(school, "2041-08-09", "本地座位", "本地提醒诊断")
        val cloudSession = MutableStateFlow(cloudA)
        val publishedGeneration = MutableStateFlow<Long?>(cloudA.generation)
        val plans = MutableStateFlow(snapshot(school, cloudA, planA))
        showRoute(
            MutableStateFlow(school), MutableStateFlow(preferencesFor(school)), cloudSession, plans, SeatActions(school),
            publishedGeneration
        )
        assertPlanShown(planA)

        // 当前世代已经提交，候选身份和先前读出的计划还停在旧世代。
        publishedGeneration.value = cloudB.generation
        plans.value = snapshot(school, cloudA, planA.copy(lastDiagnosticMessage = "云甲迟到诊断"))
        assertPlanHidden(planA)
        compose.onNodeWithText("云甲迟到诊断").assertDoesNotExist()
        cloudSession.value = cloudB
        assertPlanHidden(planA)
        assertPlanHidden(planB)
        plans.value = snapshot(school, cloudB, planB)
        assertPlanShown(planB)
        assertPlanHidden(planA)

        plans.value = snapshot(school, cloudBRelogin, reloginPlanB)
        assertPlanHidden(planB)
        assertPlanHidden(reloginPlanB)
        cloudSession.value = cloudBRelogin
        assertPlanHidden(reloginPlanB)
        publishedGeneration.value = cloudBRelogin.generation
        assertPlanShown(reloginPlanB)
        compose.onNodeWithText("云乙旧诊断").assertDoesNotExist()

        publishedGeneration.value = signedOut.generation
        assertPlanHidden(reloginPlanB)
        cloudSession.value = signedOut
        plans.value = snapshot(school, signedOut, localPlan)
        assertPlanShown(localPlan)
        assertPlanHidden(planA)
        assertPlanHidden(planB)
    }

    @Test
    fun firstOverviewFailureIsNotAnEmptyBookingAndAnotherReadCanRecover() {
        val actions = showBooking(failOverview = true)
        compose.onNodeWithText("预约核实失败，当前状态待查").assertIsDisplayed()
        compose.onNodeWithText("预约记录").performClick()
        compose.onAllNodesWithText("预约核实失败，当前状态待查").assertCountEquals(2)
        compose.onAllNodesWithText("未查到", substring = true).assertCountEquals(0)
        compose.onNodeWithText("关闭").performClick()
        compose.runOnIdle { actions.failOverview = false }
        compose.onNodeWithText("预约记录").performClick()
        compose.onAllNodesWithText("预约核实失败", substring = true).assertCountEquals(0)
        compose.onNodeWithText("合成记录区 · ${SeatActions.HISTORY_TITLE}号座").assertIsDisplayed()
    }

    @Test
    fun failedReadKeepsThePreviousSuccessTimeAndRecords() {
        val actions = showBooking()
        compose.onNodeWithText("本次未查到有效预约").assertIsDisplayed()
        compose.runOnIdle { actions.failOverview = true }
        compose.onNodeWithText("预约记录 (1)").performClick()
        compose.onAllNodesWithText("预约核实失败，上次核实时间 2024-01-01 08:00:00").assertCountEquals(2)
        compose.onAllNodesWithText("未查到", substring = true).assertCountEquals(0)
        compose.onNodeWithText("合成记录区 · ${SeatActions.HISTORY_TITLE}号座").assertIsDisplayed()
    }

    @Test
    fun stopShowsProgressThenReportsAnUnsentRequestWithoutSuccessFallback() {
        val actions = showBooking(cloudStatus = "EXECUTING")
        compose.onNodeWithText("停止委托").performScrollTo().performClick()
        compose.onNodeWithText("正在核实任务状态…").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("停止委托").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, actions.stopCalls)
            actions.stopReply.complete(LibraryDelegationResult(LibraryDelegationState.NOT_SENT))
        }
        compose.onNodeWithText("停止请求未发出，请核对当前账号和任务状态").assertIsDisplayed()
        compose.onAllNodesWithText("委托已停止", substring = true).assertCountEquals(0)
    }

    @Test
    fun unknownCloudTaskOnlyUsesVerificationAndNeverReplaysTheStopQueue() {
        val actions = showBooking(failOverview = true, cloudStatus = "DELEGATION_STOPPED_RESULT_UNKNOWN")
        compose.onNodeWithText("刷新核实状态").performScrollTo().performClick()
        compose.onNodeWithText("委托结果待查，请核实云端任务和学校记录，请勿重复提交").assertIsDisplayed()
        compose.onNodeWithText("预约核实失败，当前状态待查").assertIsDisplayed()
        compose.onAllNodesWithText("待执行 1").assertCountEquals(0)
        compose.runOnIdle {
            assertEquals(1, actions.verifyCalls)
            assertEquals(0, actions.stopCalls)
            assertEquals(0, actions.syncCalls)
            assertTrue(actions.overviewReads.size >= 2)
        }
    }

    private fun showBooking(failOverview: Boolean = false, cloudStatus: String? = null): SeatActions {
        val owner = owner("甲", "甲已核验")
        val cloud = MutableStateFlow(
            if (cloudStatus == null) LibrarySeatCloudScope(owner.profileId, 0L, null)
            else cloud(owner, "合成云账号", 2L)
        )
        val history = historyPlan(owner, "2041-05-08", "甲侧座位", "合成计划")
        val plan = if (cloudStatus == null) history else history.copy(
            status = cloudStatus, fireStatus = cloudStatus, executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            cloudJobId = "fixture-job", ownerCloudUserId = "合成云账号"
        )
        val actions = SeatActions(owner).also { it.failOverview = failOverview }
        showRoute(
            MutableStateFlow(owner), MutableStateFlow(preferencesFor(owner)), cloud,
            MutableStateFlow(snapshot(owner, cloud.value, plan)), actions
        )
        return actions
    }

    private fun showRoute(
        identity: MutableStateFlow<LibrarySeatSessionOwner>,
        preferences: MutableStateFlow<AppPreferencesState>,
        cloud: MutableStateFlow<LibrarySeatCloudScope>,
        plans: MutableStateFlow<LibrarySeatPlanSnapshot>,
        actions: SeatActions,
        publishedCloudGeneration: StateFlow<Long?>? = null
    ) {
        val initial = LibrarySeatUiState(planScope = LibrarySeatPlanScope(identity.value, cloud.value), planSnapshot = plans.value)
        val pageState = combine(identity, preferences, cloud, plans) { owner, prefs, session, snapshot ->
            LibrarySeatUiState(planScope = LibrarySeatPlanScope.from(owner, prefs, session), planSnapshot = snapshot)
        }.stateIn(streamScope, SharingStarted.Eagerly, initial)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLibrarySeatDialogHost provides { content -> InlineDialog(content) }) {
                    LibrarySeatRoute(
                        states = pageState, actions = actions, onBack = {},
                        publishedCloudGeneration = publishedCloudGeneration
                    )
                }
            }
        }
    }

    // Robolectric 原生 Dialog 窗口的空闲探测会挂起。用同一窗口呈现页面实际表单和按钮。
    @Composable
    private fun InlineDialog(content: LibrarySeatDialogContent) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                content.title()
                content.text()
                content.confirmButton()
                content.dismissButton()
            }
        }
    }

    private fun startBinding(button: String, owner: LibrarySeatSessionOwner) {
        compose.onNodeWithText(button).performClick()
        compose.onNode(hasSetTextAction() and hasText("学号")).performTextReplacement(owner.studentNo)
        compose.onNode(hasSetTextAction() and hasText("统一身份认证密码")).performTextReplacement("合成输入")
        compose.onNodeWithText("保存并登录").performClick()
    }

    private fun assertPlanShown(plan: LibraryBookingPlanEntity) {
        val texts = listOf(
            "${plan.targetLocalDate} ${plan.targetLocalTime} · ${plan.preferredAreaName}",
            checkNotNull(plan.lastDiagnosticMessage)
        )
        for (text in texts) {
            compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("已选座位：${plan.preferredSeatLabel}", substring = true).performScrollTo().assertIsDisplayed()
    }

    private fun assertPlanHidden(plan: LibraryBookingPlanEntity) {
        for (marker in listOf(plan.targetLocalDate, plan.preferredSeatLabel, checkNotNull(plan.lastDiagnosticMessage))) {
            compose.onAllNodesWithText(marker, substring = true, useUnmergedTree = true).assertCountEquals(0)
        }
    }

    private fun owner(student: String, binding: String) =
        LibrarySeatSessionOwner("合成档案", "合成学校", binding, student, 4L)

    private fun preferencesFor(owner: LibrarySeatSessionOwner) =
        AppPreferencesState(savedStudentId = owner.studentNo, hasSavedCredentials = true)

    private fun cloud(owner: LibrarySeatSessionOwner, user: String, generation: Long) = LibrarySeatCloudScope(
        owner.profileId, generation,
        CampusRepository.CloudIdentitySessionSnapshot(owner.profileId, user, generation, "", "$user-合成主体")
    )

    private fun snapshot(owner: LibrarySeatSessionOwner, cloud: LibrarySeatCloudScope, plan: LibraryBookingPlanEntity) =
        LibrarySeatPlanSnapshot(
            LibrarySeatPlanScope(owner, cloud),
            LibrarySeatPagePlans(listOf(plan), cloud.session?.let { session ->
                CloudIdentityBindingEntity(
                    profileId = session.profileId, cloudUserId = session.cloudUserId, ssoIssuer = "",
                    ssoSubject = session.ssoSubject, displayName = "合成用户", peachBalanceMicropeach = 0,
                    linkedAtEpochMillis = 0, updatedAtEpochMillis = 0
                )
            })
        )

    private fun historyPlan(owner: LibrarySeatSessionOwner, date: String, seat: String, message: String) =
        LibraryBookingPlanEntity(
            id = owner.studentNo,
            schoolId = owner.schoolId,
            executionMode = BookingExecutionMode.MANUAL_REMINDER.wireName,
            targetLocalDate = date,
            targetLocalTime = "07:00",
            timezoneId = "Asia/Shanghai",
            precheckAtEpochMillis = 0,
            finalCheckAtEpochMillis = 0,
            fireAtEpochMillis = 0,
            precheckStatus = "PENDING",
            finalCheckStatus = "PENDING",
            fireStatus = "CANCELLED",
            preferredAreaName = "合成阅览区",
            preferredSeatLabel = seat,
            allowAlternativeSeat = false,
            cloudJobId = null,
            externalBookingId = null,
            evidenceSha256 = null,
            priceMicropeach = 0,
            paymentState = "NOT_REQUIRED",
            status = "CANCELLED",
            stateVersion = 2,
            generation = 1,
            lastDiagnosticMessage = message,
            createdAtEpochMillis = 0,
            updatedAtEpochMillis = 0,
            ownerStudentId = owner.studentNo
        )

    private class SeatActions(initialOwner: LibrarySeatSessionOwner) : LibrarySeatUiAction {
        private var owner = initialOwner
        private var session: LibrarySeatSessionState = authenticated(initialOwner)
        private var reply = CompletableDeferred<LibrarySeatSessionState>()
        var requestedStudent: String? = null
            private set
        var stopCalls = 0
        var verifyCalls = 0
        var syncCalls = 0
        val stopReply = CompletableDeferred<LibraryDelegationResult>()
        var failOverview = false
        val overviewReads = mutableListOf<LibrarySeatSessionOwner>()

        fun finishBinding(owner: LibrarySeatSessionOwner, succeeds: Boolean) {
            assertEquals(owner.studentNo, requestedStudent)
            this.owner = owner
            session = if (succeeds) authenticated(owner) else LibrarySeatSessionState.AuthError("乙侧登录失败")
            assertTrue(reply.complete(session))
            reply = CompletableDeferred()
        }

        override suspend fun saveLibrarySeatCredentialsAndLogin(studentId: String, passwordPlain: String): LibrarySeatSessionState {
            requestedStudent = studentId
            return reply.await()
        }

        override suspend fun ensureLibrarySeatSession(forceRefresh: Boolean) = session

        override suspend fun fetchLibrarySeatOverview(owner: LibrarySeatSessionOwner): Result<LibrarySeatOverviewSnapshot> {
            assertEquals(this.owner, owner)
            overviewReads += owner
            if (failOverview) return Result.failure(java.net.SocketTimeoutException("合成超时"))
            val record = LibrarySeatBookingRecord(
                1, 1, HISTORY_TITLE, "合成记录区", 1,
                "2040-01-01 07:00", "2040-01-01 09:00", LibrarySeatBookingStatus.SIGNED_OUT
            )
            val history = if (owner.studentNo == "甲") listOf(record) else emptyList()
            return Result.success(LibrarySeatOverviewSnapshot(null, emptyList(), history, fetchedAtEpochMs = 1_704_067_200_000L))
        }

        override suspend fun snapshotBookingSubmissionIdentity() =
            BookingSubmissionIdentity(owner.profileId, "", owner.sessionGeneration, "", owner.studentNo)

        override suspend fun loadLibraryPlanningRegions(date: String, refresh: Boolean): Result<List<LibraryStudyRegionItem>> =
            Result.success(emptyList())

        override suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> {
            syncCalls++
            return Result.failure(IllegalStateException("合成离线环境"))
        }

        override suspend fun clearLibrarySeatSession(): Unit = unexpected()
        override suspend fun executeLibrarySeatAction(action: LibrarySeatActionType, bookingId: Long?): Result<LibrarySeatActionOutcome> =
            unexpected()
        override suspend fun createDualEngineBookingPlan(
            executionMode: BookingExecutionMode, targetDate: LocalDate, targetTimeText: String,
            preferredAreaName: String, preferredSeatLabel: String, allowAlternativeSeat: Boolean,
            repeatDays: Int, acceptedPriceMicropeach: Long?, nowEpochMillis: Long, expectedIdentity: BookingSubmissionIdentity?
        ): Result<LibraryBookingPlanEntity> = unexpected()
        override suspend fun loadLibraryPlanningSeats(region: LibraryStudyRegionItem, date: String, refresh: Boolean): Result<LibraryRegionSeatsSnapshot> =
            unexpected()
        override suspend fun advanceBookingPlanStage(
            planId: String, stage: TripleScheduleStage, nowEpochMillis: Long,
            expectedCloud: LibrarySeatCloudScope?, expectedPlanGeneration: Int?
        ): Result<LibraryBookingPlanEntity> = unexpected()
        override suspend fun executeCloudBookingPlanNow(planId: String, nowEpochMillis: Long): Result<LibraryBookingPlanEntity> =
            unexpected()
        override suspend fun stopBookingDelegation(plan: LibraryBookingPlanEntity, scope: LibrarySeatPlanScope): LibraryDelegationResult {
            stopCalls++
            return stopReply.await()
        }

        override suspend fun verifyBookingDelegation(plan: LibraryBookingPlanEntity, scope: LibrarySeatPlanScope): LibraryDelegationResult {
            verifyCalls++
            return LibraryDelegationResult(LibraryDelegationState.RESULT_UNKNOWN)
        }
        override suspend fun cancelActiveLibrarySeatBooking(planId: String?, bookingId: String?): Result<String> = unexpected()
        override suspend fun rescheduleActiveLocalBookingPlans(): Unit = unexpected()
        override suspend fun reconfirmAndRestoreCloudBookingPlans(): Result<CloudSyncSnapshotResult> = unexpected()
        override suspend fun refreshXpeachWalletBalance(): Double? = unexpected()

        private fun unexpected(): Nothing = error("合成页面触发了意外操作")

        companion object {
            const val HISTORY_TITLE = "甲侧学校预约历史"

            private fun authenticated(owner: LibrarySeatSessionOwner) = LibrarySeatSessionState.Authenticated(
                LibrarySeatSessionSnapshot(
                    owner.credentialAccountId.reversed(), null, null,
                    LibrarySeatUserInfo(owner.studentNo, "合成读者", "", "", ""),
                    0L, LibrarySeatRefreshSource.BACKGROUND_PASSWORD_LOGIN, owner
                )
            )
        }
    }
}
