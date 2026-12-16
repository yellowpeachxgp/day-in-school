package cn.edu.haut.campus.feature.knowledge.state

/** 课程空间一次性导航/平台事件；不作为渲染状态保存。 */
sealed interface CourseSpaceUiEffect {
    data class OpenMaterial(
        val materialId: String,
        val pageIndex: Int? = null,
        val lineIndex: Int? = null,
        val revision: Long? = null,
        val searchText: String? = null,
        val partIndex: Int? = null
    ) : CourseSpaceUiEffect
    data class ExportCoursePackage(val courseId: String) : CourseSpaceUiEffect
    data class Complete(val taskId: String, val blockId: String?) : CourseSpaceUiEffect
    data class Reschedule(val taskId: String) : CourseSpaceUiEffect
    data object RequestFilePermission : CourseSpaceUiEffect
    data object NavigateToLogin : CourseSpaceUiEffect
}
