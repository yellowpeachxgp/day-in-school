package cn.edu.haut.campus.feature.search.state

sealed interface GlobalSearchUiEffect {
    data object NavigateBack : GlobalSearchUiEffect
    sealed interface ResultNavigation : GlobalSearchUiEffect {
        val searchGeneration: Long
    }
    data class NavigateToTimetable(val courseId: String, override val searchGeneration: Long,
                                   val termId: String? = null, val isCourse: Boolean = true) : ResultNavigation
    data class NavigateToGrades(override val searchGeneration: Long) : ResultNavigation
    data class NavigateToToday(override val searchGeneration: Long) : ResultNavigation
    data class NavigateToKnowledge(
        val materialId: String,
        val pageIndex: Int?,
        override val searchGeneration: Long,
        val termId: String? = null,
        val courseId: String? = null,
        val materialRevision: Long? = null,
        val partIndex: Int? = null,
    ) : ResultNavigation
}
