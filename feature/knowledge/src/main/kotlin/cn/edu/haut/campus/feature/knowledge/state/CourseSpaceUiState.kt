package cn.edu.haut.campus.feature.knowledge.state

import androidx.compose.runtime.Immutable

/** 阶段 S 统一 11 态矩阵。 */
enum class CourseSpaceStatus {
    LOADING,
    EMPTY,
    CONTENT,
    PARTIAL,
    STALE,
    ERROR_RETRYABLE,
    ERROR_TERMINAL,
    NEEDS_PERMISSION,
    NEEDS_LOGIN,
    OFFLINE,
    UNSUPPORTED
}

@Immutable
data class CourseMaterialCardUi(
    val id: String,
    val title: String,
    val kindLabel: String,
    val teachingWeek: Int,
    val fileLabel: String,
    val extractionLabel: String,
    val extractionNeedsConfirmation: Boolean,
    val updatedLabel: String
)

@Immutable
data class CourseSearchHitUi(
    val id: String,
    val materialId: String,
    val title: String,
    val snippet: String,
    val locationLabel: String,
    val needsConfirmation: Boolean,
    val pageIndex: Int? = null,
    val lineIndex: Int? = null,
    val revision: Long? = null,
    val partIndex: Int? = null
)

@Immutable
data class CourseReviewTaskUi(
    val id: String,
    val title: String,
    val stateLabel: String,
    val dueLabel: String,
    val estimatedLabel: String,
    val pending: Boolean = false,
    val blocks: List<CourseBlockUi> = emptyList(),
    val mastery: Int = 0,
    val materialId: String? = null,
    val detail: String? = null,
    val pageIndex: Int? = null,
    val lineIndex: Int? = null
)

@Immutable
data class CourseBlockUi(val id: String, val label: String, val canComplete: Boolean)

@Immutable
data class CourseDeadlineUi(
    val id: String,
    val title: String,
    val dueLabel: String,
    val inTimeline: Boolean
)

/** 课程空间不可变渲染快照；只包含展示字段，ui/ 不接触 Repository 或数据库类型。 */
@Immutable
data class CourseSpaceUiState(
    val status: CourseSpaceStatus,
    val courseName: String,
    val termLabel: String,
    val selectedWeek: Int?,
    val availableWeeks: List<Int>,
    val query: String,
    val materials: List<CourseMaterialCardUi> = emptyList(),
    val searchHits: List<CourseSearchHitUi> = emptyList(),
    val deadlines: List<CourseDeadlineUi> = emptyList(),
    val reviewTasks: List<CourseReviewTaskUi> = emptyList(),
    val errorMessage: String? = null,
    val notice: String? = null,
    val exportEnabled: Boolean = true
)

/** 只从当前可见结果恢复定位参数。复习卡与资料卡不能误用搜索框中的文字。 */
internal fun CourseSpaceUiState.searchTarget(id: String): CourseSpaceUiEffect.OpenMaterial? {
    val hit = searchHits.singleOrNull { it.id == id } ?: return null
    if (query.isBlank()) return null
    return CourseSpaceUiEffect.OpenMaterial(
        materialId = hit.materialId,
        pageIndex = hit.pageIndex,
        lineIndex = hit.lineIndex,
        revision = hit.revision,
        searchText = query.takeIf { hit.pageIndex != null },
        partIndex = hit.partIndex
    )
}
