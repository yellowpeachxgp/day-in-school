package cn.edu.haut.campus.feature.settings.root.academic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.model.CalendarOverride
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.ReminderGlobalConfig
import cn.edu.haut.campus.core.reminder.ReconcileReport
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.feature.settings.root.academic.state.SettingsAcademicUiAction
import cn.edu.haut.campus.feature.settings.root.academic.state.SettingsAcademicUiState
import cn.edu.haut.campus.feature.settings.state.SettingsPreferencesReader
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 学期/小组件/提醒分区状态 holder；不承担设置整页或一级主页聚合。 */
class SettingsAcademicViewModel(
    private val repository: CampusRepository,
    private val reminderCoordinator: ReminderCoordinator
) : ViewModel(), SettingsAcademicUiAction {
    private val mutableUiState = MutableStateFlow(SettingsAcademicUiState(matrix = SettingsUiMatrix.Loading))
    val uiState: StateFlow<SettingsAcademicUiState> = mutableUiState.asStateFlow()

    internal val preferences = SettingsPreferencesReader(repository, viewModelScope) { matrix, prefs ->
        mutableUiState.update { it.copy(matrix = matrix, prefs = prefs ?: AppPreferencesState()) }
    }

    init {
        viewModelScope.launch { repository.termRepository.termsFlow.collectLatest { v -> mutableUiState.update { it.copy(terms = v) } } }
        viewModelScope.launch { repository.termRepository.currentTermFlow.collectLatest { v -> mutableUiState.update { it.copy(currentTerm = v) } } }
        viewModelScope.launch { repository.timetableRepository.rulesFlow.collectLatest { v -> mutableUiState.update { it.copy(rules = v) } } }
        viewModelScope.launch {
            repository.termRepository.periodTimesFlow.collectLatest { v ->
                // 旧设置页只编辑默认参考作息；W0-04 的日期方案由课表页专用编辑器管理，避免同一节次重复显示。
                mutableUiState.update { it.copy(periodTimes = v.filter { period -> period.schemeId == null }) }
            }
        }
        viewModelScope.launch { repository.termRepository.calendarOverridesFlow.collectLatest { v -> mutableUiState.update { it.copy(calendarOverrides = v) } } }
        viewModelScope.launch { repository.campusServicesRepository.activeReminderTasksFlow.collectLatest { v -> mutableUiState.update { it.copy(activeReminderTasks = v) } } }
    }

    override suspend fun selectCurrentTerm(termId: String) = repository.termRepository.selectCurrentTerm(termId)
    override suspend fun deleteCalendarOverride(overrideId: String) = repository.termRepository.deleteCalendarOverride(overrideId)
    override suspend fun saveCalendarOverride(override: CalendarOverride) = repository.termRepository.saveCalendarOverride(override)
    override suspend fun updatePeriodTime(periodTime: PeriodTime) = repository.termRepository.updatePeriodTime(periodTime)
    override suspend fun updateAllWidgetDefaults(compact: Boolean?, privacyMode: Boolean?) =
        repository.campusServicesRepository.updateAllWidgetDefaults(compact, privacyMode)
    override suspend fun updateReminderGlobalConfig(transform: (ReminderGlobalConfig) -> ReminderGlobalConfig) =
        repository.campusServicesRepository.updateReminderGlobalConfig(transform)
    override suspend fun reconcileNow(reason: String, forceRescheduleAlarms: Boolean, now: Instant): ReconcileReport =
        reminderCoordinator.reconcileNow(reason, forceRescheduleAlarms, now)
    override suspend fun triggerTestReminder(): Boolean = reminderCoordinator.triggerTestReminder()

    companion object {
        fun factory(
            repository: CampusRepository,
            reminderCoordinator: ReminderCoordinator
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsAcademicViewModel(repository, reminderCoordinator) }
        }
    }
}
