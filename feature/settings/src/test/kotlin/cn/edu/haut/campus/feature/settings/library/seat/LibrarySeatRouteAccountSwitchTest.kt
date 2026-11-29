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
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.LibrarySeatPagePlans
import cn.edu.haut.campus.feature.settings.library.seat.state.BookingSubmissionIdentity
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatLoginResult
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
        val returnA = firstA.copy(credentialAccountId = "甲再次绑定")
        val planA = historyPlan(firstA, "2041-05-08", "甲侧座位", "甲侧旧诊断")
        val planB = historyPlan(b, "2041-06-09", "乙侧座位", "乙侧预约诊断")
        val identity = MutableStateFlow(firstA)
        val preferences = MutableStateFlow(preferencesFor(firstA))
        val plans = MutableStateFlow(snapshot(firstA, planA))
        val initial = LibrarySeatUiState(planScope = LibrarySeatPlanScope(firstA), planSnapshot = plans.value)
        val pageState = combine(identity, preferences, plans) { owner, prefs, snapshot ->
            LibrarySeatUiState(planScope = LibrarySeatPlanScope.from(owner, prefs), planSnapshot = snapshot)
        }.stateIn(streamScope, SharingStarted.Eagerly, initial)
        val actions = SeatActions(firstA)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLibrarySeatDialogHost provides { content -> InlineDialog(content) }) {
                    LibrarySeatRoute(states = pageState, actions = actions, onBack = {})
                }
            }
        }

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
            plans.value = snapshot(b, planB)
        } else {
            plans.value = snapshot(b, planB)
            assertPlanHidden(planA)
            assertPlanHidden(planB)
            preferences.value = preferencesFor(b)
            assertPlanHidden(planB)
            identity.value = b
        }
        assertPlanShown(planB)
        assertPlanHidden(planA)
        if (!loginSucceeds) compose.onNodeWithText("乙侧登录失败").assertIsDisplayed()
        val changeButton = if (loginSucceeds) "换账号" else "改密码"
        startBinding(changeButton, returnA)
        compose.runOnIdle { actions.finishBinding(returnA, succeeds = true) }
        assertPlanHidden(planB)

        identity.value = returnA
        preferences.value = preferencesFor(returnA)
        // 同一个学号此前的快照也不能冒充本次绑定读取的结果。
        plans.value = snapshot(firstA, planA)
        assertPlanHidden(planA)
        assertPlanHidden(planB)
        plans.value = snapshot(returnA, planA)
        assertPlanShown(planA)
        assertPlanHidden(planB)
        compose.onNodeWithText("预约记录 (1)").performClick()
        compose.onNodeWithText("合成记录区 · ${SeatActions.HISTORY_TITLE}号座").assertIsDisplayed()
        assertTrue(actions.overviewReads.contains(returnA))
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
            "到点提醒 · 已选座位：${plan.preferredSeatLabel}",
            checkNotNull(plan.lastDiagnosticMessage)
        )
        for (text in texts) {
            compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        }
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

    private fun snapshot(owner: LibrarySeatSessionOwner, plan: LibraryBookingPlanEntity) =
        LibrarySeatPlanSnapshot(LibrarySeatPlanScope(owner), LibrarySeatPagePlans(listOf(plan), null))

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
        private var reply = CompletableDeferred<LibrarySeatLoginResult>()
        var requestedStudent: String? = null
            private set
        val overviewReads = mutableListOf<LibrarySeatSessionOwner>()

        fun finishBinding(owner: LibrarySeatSessionOwner, succeeds: Boolean) {
            assertEquals(owner.studentNo, requestedStudent)
            this.owner = owner
            session = if (succeeds) authenticated(owner) else LibrarySeatSessionState.AuthError("乙侧登录失败")
            assertTrue(reply.complete(LibrarySeatLoginResult(owner, session)))
            reply = CompletableDeferred()
        }

        override suspend fun saveLibrarySeatCredentialsAndLogin(studentId: String, passwordPlain: String): LibrarySeatLoginResult {
            requestedStudent = studentId
            return reply.await()
        }

        override suspend fun ensureLibrarySeatSession(forceRefresh: Boolean) = session

        override suspend fun fetchLibrarySeatOverview(owner: LibrarySeatSessionOwner): Result<LibrarySeatOverviewSnapshot> {
            assertEquals(this.owner, owner)
            overviewReads += owner
            val record = LibrarySeatBookingRecord(
                1, 1, HISTORY_TITLE, "合成记录区", 1,
                "2040-01-01 07:00", "2040-01-01 09:00", LibrarySeatBookingStatus.SIGNED_OUT
            )
            val history = if (owner.studentNo == "甲") listOf(record) else emptyList()
            return Result.success(LibrarySeatOverviewSnapshot(null, emptyList(), history))
        }

        override suspend fun snapshotBookingSubmissionIdentity() =
            BookingSubmissionIdentity(owner.profileId, "", owner.sessionGeneration, "", owner.studentNo)

        override suspend fun loadLibraryPlanningRegions(date: String, refresh: Boolean): Result<List<LibraryStudyRegionItem>> =
            Result.success(emptyList())

        override suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> =
            Result.failure(IllegalStateException("合成离线环境"))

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
        override suspend fun advanceBookingPlanStage(planId: String, stage: TripleScheduleStage, nowEpochMillis: Long): Result<LibraryBookingPlanEntity> =
            unexpected()
        override suspend fun executeCloudBookingPlanNow(planId: String, nowEpochMillis: Long): Result<LibraryBookingPlanEntity> =
            unexpected()
        override suspend fun stopInFlightOrQueuedDelegation(planId: String): LibraryBookingPlanEntity? = unexpected()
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
