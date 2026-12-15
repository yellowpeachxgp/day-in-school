package cn.edu.haut.campus.feature.settings.library.seat

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.LibraryRegionSeatsSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionOutcome
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionType
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.LibraryStudyRegionItem
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.LibraryDelegationResult
import cn.edu.haut.campus.core.database.LibrarySeatCloudScope
import cn.edu.haut.campus.feature.settings.library.seat.state.BookingSubmissionIdentity
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanScope
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanSnapshot
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiAction
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiState
import cn.edu.haut.campus.feature.settings.library.seat.state.verifiedSchoolOwner
import cn.edu.haut.campus.feature.settings.state.ProfileSessionScopedViewModel
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** 图书馆选座状态 holder：聚合偏好/计划/云身份，并委托全部既有座位动作。 */
class LibrarySeatViewModel(
    private val repository: CampusRepository,
    sessionStates: StateFlow<AccountSessionState>
) : ProfileSessionScopedViewModel(repository, sessionStates), LibrarySeatUiAction {
    private val mutableUiState = MutableStateFlow(LibrarySeatUiState())
    val uiState: StateFlow<LibrarySeatUiState> = mutableUiState.asStateFlow()
    val publishedCloudGeneration = repository.libraryBookingPlanRepository.publishedLibrarySeatCloudGeneration

    init {
        val seats = repository.librarySeatRepository
        val plans = repository.libraryBookingPlanRepository
        val scopes = combine(
            seats.sessionOwners,
            repository.campusServicesRepository.preferencesFlow,
            plans.librarySeatPageCloudScopes
        ) { owner, prefs, cloud -> LibrarySeatPlanScope.from(owner, prefs, cloud) }.distinctUntilChanged()
        val scopesWithConfirmation = combine(scopes, seats.confirmedSessionOwners) { scope, confirmed ->
            scope to (scope != null && (scope.schoolOwner == null || scope.schoolOwner == confirmed))
        }.distinctUntilChanged()
        var publication: Job? = null
        launchSessionCollect(scopesWithConfirmation) { (scope, schoolConfirmed) ->
            publication?.cancel()
            mutableUiState.value = LibrarySeatUiState(planScope = scope)
            publication = if (scope != null && schoolConfirmed) launchSessionJob {
                plans.librarySeatPagePlanChanges.collectLatest {
                    plans.publishLibrarySeatPagePlans(scope.schoolOwner, scope.cloud) { snapshot ->
                        if (isActive && isSessionValidForEmission()) {
                            mutableUiState.value = LibrarySeatUiState(
                                planScope = scope,
                                planSnapshot = snapshot?.let { LibrarySeatPlanSnapshot(scope, it) }
                            )
                        }
                    }
                }
            } else null
        }
    }

    override suspend fun clearLibrarySeatSession() = repository.librarySeatRepository.clearLibrarySeatSession()
    override suspend fun fetchLibrarySeatOverview(owner: LibrarySeatSessionOwner): Result<LibrarySeatOverviewSnapshot> =
        repository.librarySeatRepository.fetchLibrarySeatOverview(owner)
    override suspend fun ensureLibrarySeatSession(forceRefresh: Boolean): LibrarySeatSessionState = repository.librarySeatRepository.ensureLibrarySeatSession(forceRefresh)
    override suspend fun executeLibrarySeatAction(action: LibrarySeatActionType, bookingId: Long?): Result<LibrarySeatActionOutcome> =
        repository.librarySeatRepository.executeLibrarySeatAction(action, bookingId)
    override suspend fun saveLibrarySeatCredentialsAndLogin(studentId: String, passwordPlain: String): LibrarySeatSessionState {
        val seats = repository.librarySeatRepository
        val session = seats.saveLibrarySeatCredentialsAndLogin(studentId, passwordPlain)
        if (session !is LibrarySeatSessionState.Authenticated) return session
        val owner = session.verifiedSchoolOwner()
        if (owner == null || owner.studentNo != studentId.trim() ||
            owner.profileId != repository.profileId || owner.schoolId != repository.schoolId ||
            owner.sessionGeneration != repository.sessionGeneration ||
            owner != seats.sessionOwners.first() || owner != seats.confirmedSessionOwners.value ||
            !isSessionValidForEmission()
        ) return LibrarySeatSessionState.AuthError("学校账号已切换，请重新核验")
        return session
    }
    override suspend fun snapshotBookingSubmissionIdentity(): BookingSubmissionIdentity = repository.libraryBookingPlanRepository.snapshotBookingSubmissionIdentity()
    override suspend fun createDualEngineBookingPlan(
        executionMode: BookingExecutionMode,
        targetDate: LocalDate,
        targetTimeText: String,
        preferredAreaName: String,
        preferredSeatLabel: String,
        allowAlternativeSeat: Boolean,
        repeatDays: Int,
        acceptedPriceMicropeach: Long?,
        nowEpochMillis: Long,
        expectedIdentity: BookingSubmissionIdentity?
    ): Result<LibraryBookingPlanEntity> = repository.libraryBookingPlanRepository.createDualEngineBookingPlan(
        executionMode, targetDate, targetTimeText, preferredAreaName, preferredSeatLabel,
        allowAlternativeSeat, repeatDays, acceptedPriceMicropeach, nowEpochMillis, expectedIdentity
    )
    override suspend fun loadLibraryPlanningRegions(date: String, refresh: Boolean): Result<List<LibraryStudyRegionItem>> =
        repository.librarySeatRepository.loadLibraryPlanningRegions(date, refresh)
    override suspend fun loadLibraryPlanningSeats(region: LibraryStudyRegionItem, date: String, refresh: Boolean): Result<LibraryRegionSeatsSnapshot> =
        repository.librarySeatRepository.loadLibraryPlanningSeats(region, date, refresh)
    override suspend fun advanceBookingPlanStage(
        planId: String,
        stage: TripleScheduleStage,
        nowEpochMillis: Long,
        expectedCloud: LibrarySeatCloudScope?,
        expectedPlanGeneration: Int?
    ): Result<LibraryBookingPlanEntity> =
        repository.libraryBookingExecutionEngine.advanceBookingPlanStage(planId, stage, nowEpochMillis, expectedCloud, expectedPlanGeneration)
    override suspend fun executeCloudBookingPlanNow(planId: String, nowEpochMillis: Long): Result<LibraryBookingPlanEntity> =
        repository.libraryBookingExecutionEngine.executeCloudBookingPlanNow(planId, nowEpochMillis)
    override suspend fun stopBookingDelegation(plan: LibraryBookingPlanEntity, scope: LibrarySeatPlanScope): LibraryDelegationResult =
        repository.libraryBookingExecutionEngine.stopBookingDelegation(plan, scope.cloud, scope.schoolOwner)
    override suspend fun verifyBookingDelegation(plan: LibraryBookingPlanEntity, scope: LibrarySeatPlanScope): LibraryDelegationResult =
        repository.libraryBookingExecutionEngine.verifyBookingDelegation(plan, scope.cloud, scope.schoolOwner)
    override suspend fun cancelActiveLibrarySeatBooking(planId: String?, bookingId: String?): Result<String> =
        repository.libraryBookingPlanRepository.cancelActiveLibrarySeatBooking(planId, bookingId)
    override suspend fun rescheduleActiveLocalBookingPlans() = repository.libraryBookingExecutionEngine.rescheduleActiveLocalBookingPlans()
    override suspend fun reconfirmAndRestoreCloudBookingPlans(): Result<CloudSyncSnapshotResult> = repository.syncOrchestrator.reconfirmAndRestoreCloudBookingPlans()
    override suspend fun refreshXpeachWalletBalance(): Double? = repository.cloudIdentityRepository.refreshXpeachWalletBalance()
    override suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> = repository.syncOrchestrator.syncWithCampusCloud()

    override fun resetStateForInvalidSession() {
        mutableUiState.value = LibrarySeatUiState()
    }

    companion object {
        fun factory(
            repository: CampusRepository,
            sessionStates: StateFlow<AccountSessionState>
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { LibrarySeatViewModel(repository, sessionStates) }
        }
    }
}
