package cn.edu.haut.campus.feature.selectionsandbox.state

/** 选课沙盘全部用户意图；UI 不得直接触碰 Repository、Solver 或导航。 */
sealed interface CourseSandboxUiAction {
    data object BackClicked : CourseSandboxUiAction
    data object RetryClicked : CourseSandboxUiAction
    data object RefreshClicked : CourseSandboxUiAction
    data object SolveClicked : CourseSandboxUiAction
    data class RecalculateSaved(val scenarioId: String) : CourseSandboxUiAction
    data class ToggleRequired(val offeringId: String) : CourseSandboxUiAction
    data class ToggleFull(val offeringId: String, val teachingClassId: String) : CourseSandboxUiAction
    data object ToggleFriday : CourseSandboxUiAction
    data object ToggleLunch : CourseSandboxUiAction
    data object ToggleDraft : CourseSandboxUiAction
    data class LocalCandidatesChanged(val value: String) : CourseSandboxUiAction
    data object SaveLocalCandidatesClicked : CourseSandboxUiAction
    data class CreditMinimumChanged(val value: String) : CourseSandboxUiAction
    data class CreditMaximumChanged(val value: String) : CourseSandboxUiAction
    data object ToggleExcludeFullClasses : CourseSandboxUiAction
    data object ToggleAllowUnknownCapacity : CourseSandboxUiAction
    data object ToggleExcludeFirstSection : CourseSandboxUiAction
    data object ToggleAllowUnknownTravel : CourseSandboxUiAction
    data object TogglePreferDegreeRequirements : CourseSandboxUiAction
    data class MaxSectionsPerDayChanged(val value: Int) : CourseSandboxUiAction
    data class MaxSolutionsSelected(val value: Int) : CourseSandboxUiAction
    data class SaveGeneratedPlanClicked(val index: Int) : CourseSandboxUiAction
    data class ScenarioCompareToggled(val scenarioId: String) : CourseSandboxUiAction
    data class ExportScenarioClicked(val scenarioId: String) : CourseSandboxUiAction
    data class DeleteScenarioClicked(val scenarioId: String) : CourseSandboxUiAction
    data object DismissNotice : CourseSandboxUiAction
}
