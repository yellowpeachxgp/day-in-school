package cn.edu.haut.campus.feature.selectionsandbox.state

data class CatalogClassUi(val id: String, val summary: String, val full: Boolean)

data class CatalogCourseUi(
    val id: String,
    val name: String,
    val detail: String,
    val classes: List<CatalogClassUi>,
    val matchesGap: Boolean
)

data class PendingCourseUi(
    val name: String, val code: String, val group: String, val evidence: String, val matches: List<String>
)

data class PlanningCatalogUi(
    val source: String, val requirements: String, val courses: List<CatalogCourseUi>,
    val pending: List<PendingCourseUi>, val warnings: List<String>, val draft: List<String>
)
