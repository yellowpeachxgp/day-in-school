package cn.edu.haut.campus.feature.search.state

sealed interface GlobalSearchUiEffect {
    data object NavigateBack : GlobalSearchUiEffect
    data class NavigateToTimetable(val courseId: String) : GlobalSearchUiEffect
    data object NavigateToGrades : GlobalSearchUiEffect
    data object NavigateToToday : GlobalSearchUiEffect
    data class NavigateToKnowledge(val materialId: String, val pageIndex: Int?) : GlobalSearchUiEffect
}
