package cn.edu.haut.campus.feature.search.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType

/** 阶段 S 统一 11 态矩阵。全局搜索是本地优先能力，登录/权限/离线态在运行期通常不出现，但仍由 fixtures 固定。 */
enum class GlobalSearchStatus {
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
    UNSUPPORTED,
}

enum class SearchTypeFilter(val label: String, val types: Set<EntityType>) {
    ALL("全部", emptySet()),
    COURSE("课程", setOf(EntityType.COURSE)),
    EXAM("考试", setOf(EntityType.EXAM)),
    GRADE("成绩", setOf(EntityType.GRADE_ATTEMPT)),
    PERSONAL_EVENT("日程", setOf(EntityType.PERSONAL_EVENT)),
    MATERIAL("资料", setOf(EntityType.COURSE_MATERIAL, EntityType.COURSE_MATERIAL_PAGE)),
}

enum class SearchTimeFilter(val label: String) {
    ALL("全部时间"),
    LAST_7_DAYS("近 7 天"),
    LAST_30_DAYS("近 30 天"),
    UPCOMING("未来"),
}

enum class SearchHitDestination(val label: String) {
    TIMETABLE("打开课表"),
    GRADES("打开学业"),
    TODAY("打开今天"),
    KNOWLEDGE("查看资料"),
    NONE("无跳转"),
}

@Immutable
data class GlobalSearchHitUi(
    val key: String,
    val ref: EntityRef,
    val title: String,
    val typeLabel: String,
    val channelLabel: String,
    val snippet: String,
    val termLabel: String?,
    val timeLabel: String?,
    val locationLabel: String,
    val deeplink: String?,
    val destination: SearchHitDestination,
    val canNavigate: Boolean,
    val navigationHint: String,
    val pageIndex: Int?,
    val searchGeneration: Long = 0,
    val materialCourseId: String? = null,
    val materialRevision: Long? = null,
    val partIndex: Int? = null,
)

@Immutable
data class EntityHistoryEntryUi(
    val changeId: Long,
    val opLabel: String,
    val actorLabel: String,
    val actorDetail: String?,
    val timeLabel: String,
    val changedSummary: String,
    val beforeExcerpt: String?,
    val afterExcerpt: String?,
    val reverted: Boolean,
    val canRevert: Boolean,
)

/** 对话框凭证按实例领取，同一变更重新打开确认时也会生成新的凭证。 */
@Immutable
class RevertConfirmation internal constructor(val changeId: Long, val drawerGeneration: Long)

@Immutable
data class EntityHistoryDrawerUi(
    val hit: GlobalSearchHitUi,
    val loading: Boolean = true,
    val entries: List<EntityHistoryEntryUi> = emptyList(),
    val errorMessage: String? = null,
    val pendingRevert: RevertConfirmation? = null,
    val reverting: Boolean = false,
    val generation: Long = 0,
)

@Immutable
data class DeletedSearchHistoryUi(
    val loading: Boolean = true,
    val entries: List<GlobalSearchHitUi> = emptyList(),
    val errorMessage: String? = null,
)

@Immutable
data class GlobalSearchInputs(
    val query: String = "",
    val typeFilter: SearchTypeFilter = SearchTypeFilter.ALL,
    val termInput: String = "",
    val timeFilter: SearchTimeFilter = SearchTimeFilter.ALL,
)

@Immutable
data class GlobalSearchUiState(
    val status: GlobalSearchStatus,
    val query: String = "",
    val typeFilter: SearchTypeFilter = SearchTypeFilter.ALL,
    val termInput: String = "",
    val timeFilter: SearchTimeFilter = SearchTimeFilter.ALL,
    val results: List<GlobalSearchHitUi> = emptyList(),
    val totalCount: Int = 0,
    val nextOffset: Int? = null,
    val searching: Boolean = false,
    val loadingMore: Boolean = false,
    val history: EntityHistoryDrawerUi? = null,
    val errorMessage: String? = null,
    val notice: String? = null,
    val canBrowseDeleted: Boolean = false,
    val deletedHistory: DeletedSearchHistoryUi? = null,
    val hideGradeScores: Boolean = false,
    val searchGeneration: Long = 0,
) {
    fun inputs(): GlobalSearchInputs = GlobalSearchInputs(query, typeFilter, termInput, timeFilter)
}
