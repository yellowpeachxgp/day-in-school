package cn.edu.haut.campus.feature.search.preview

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.feature.search.state.DeletedSearchHistoryUi
import cn.edu.haut.campus.feature.search.state.EntityHistoryDrawerUi
import cn.edu.haut.campus.feature.search.state.EntityHistoryEntryUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchHitUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiState
import cn.edu.haut.campus.feature.search.state.SearchHitDestination
import cn.edu.haut.campus.feature.search.state.SearchTypeFilter
import cn.edu.haut.campus.feature.search.ui.DeletedSearchHistoryContent
import cn.edu.haut.campus.feature.search.ui.EntityHistoryDrawerContent
import cn.edu.haut.campus.feature.search.ui.GlobalSearchScreen

/** W1-03b 全局搜索骨架 UI 状态夹具；覆盖阶段 S 完整 11 态矩阵，全部为合成数据。 */
object GlobalSearchPreviewFixtures {
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct-preview"),
        profileId = ProfileId("prof-preview"),
        campusId = CampusId("lianhuajie"),
    )

    private fun hit(
        id: String,
        type: EntityType,
        title: String,
        typeLabel: String,
        snippet: String,
        destination: SearchHitDestination,
        canNavigate: Boolean,
        locationLabel: String,
        pageIndex: Int? = null,
    ): GlobalSearchHitUi = GlobalSearchHitUi(
        key = type.name + ":" + id,
        ref = EntityRef(type, id, scope),
        title = title,
        typeLabel = typeLabel,
        channelLabel = if (type == EntityType.COURSE_MATERIAL_PAGE) "正文命中" else "标题命中",
        snippet = snippet,
        termLabel = "2025-2026-1",
        timeLabel = when (destination) {
            SearchHitDestination.TIMETABLE -> "索引更新 2026-01-10 09:00"
            SearchHitDestination.GRADES -> "记录 2026-01-10 09:00"
            SearchHitDestination.TODAY -> "开始 2026-01-10 09:00"
            SearchHitDestination.KNOWLEDGE -> "更新 2026-01-10 09:00"
            SearchHitDestination.NONE -> "记录 2026-01-10 09:00"
        },
        locationLabel = locationLabel,
        deeplink = "dayinschool://preview/" + id,
        destination = destination,
        canNavigate = canNavigate,
        navigationHint = if (canNavigate) "跳转后可按返回键回到搜索" else "资料查看器尚未接入，可查看资料历史",
        pageIndex = pageIndex,
    )

    val courseHit = hit(
        id = "course-preview-1",
        type = EntityType.COURSE,
        title = "高等数学A（一）",
        typeLabel = "课程",
        snippet = "张老师 · 5.0 学分",
        destination = SearchHitDestination.TIMETABLE,
        canNavigate = true,
        locationLabel = "课程表",
    )
    val examHit = hit(
        id = "exam-preview-1",
        type = EntityType.EXAM,
        title = "数据结构",
        typeLabel = "考试",
        snippet = "期末考试 · 莲花街校区 学生宿舍F01 W111",
        destination = SearchHitDestination.GRADES,
        canNavigate = true,
        locationLabel = "考试安排",
    )
    val materialPageHit = hit(
        id = "material-preview-1/page-2-part-0",
        type = EntityType.COURSE_MATERIAL_PAGE,
        title = "离散数学第 3 章课件",
        typeLabel = "资料页",
        snippet = "……命题逻辑、谓词逻辑与推理规则……",
        destination = SearchHitDestination.KNOWLEDGE,
        canNavigate = false,
        locationLabel = "第 3 页 · 资料正文",
        pageIndex = 2,
    )
    val materialMetadataHit = hit(
        id = "material-preview-2",
        type = EntityType.COURSE_MATERIAL,
        title = "离散数学复习资料",
        typeLabel = "资料",
        snippet = "课程原始讲义与课堂笔记",
        destination = SearchHitDestination.KNOWLEDGE,
        canNavigate = false,
        locationLabel = "资料元数据",
    )
    val materialWithoutPageHit = hit(
        id = "material-preview-3/page-unknown-part-0",
        type = EntityType.COURSE_MATERIAL_PAGE,
        title = "线性代数讲义",
        typeLabel = "资料页",
        snippet = "特征值与矩阵对角化",
        destination = SearchHitDestination.KNOWLEDGE,
        canNavigate = false,
        locationLabel = "页码未知 · 不定位",
    ).copy(deeplink = null, navigationHint = "缺少有效页码，可查看资料历史")
    val eventHit = hit(
        id = "personal-event-preview-1",
        type = EntityType.PERSONAL_EVENT,
        title = "作业截止：离散数学课件",
        typeLabel = "日程",
        snippet = "周五 23:59 截止",
        destination = SearchHitDestination.TODAY,
        canNavigate = true,
        locationLabel = "个人时间流",
    )

    private val content = GlobalSearchUiState(
        status = GlobalSearchStatus.CONTENT,
        query = "离散",
        typeFilter = SearchTypeFilter.ALL,
        results = listOf(courseHit, materialPageHit, examHit, eventHit),
        totalCount = 4,
        nextOffset = null,
    )

    val states: Map<GlobalSearchStatus, GlobalSearchUiState> = linkedMapOf(
        GlobalSearchStatus.LOADING to content.copy(status = GlobalSearchStatus.LOADING, results = emptyList(), searching = true),
        GlobalSearchStatus.EMPTY to content.copy(status = GlobalSearchStatus.EMPTY, query = "", results = emptyList(), totalCount = 0),
        GlobalSearchStatus.CONTENT to content,
        GlobalSearchStatus.PARTIAL to content.copy(status = GlobalSearchStatus.PARTIAL, errorMessage = "Vault journal 未装配：历史抽屉不可用（预览）"),
        GlobalSearchStatus.STALE to content.copy(status = GlobalSearchStatus.STALE, notice = "索引可能不是最新（预览）"),
        GlobalSearchStatus.ERROR_RETRYABLE to content.copy(status = GlobalSearchStatus.ERROR_RETRYABLE, results = emptyList(), errorMessage = "本机索引暂时不可用（预览）"),
        GlobalSearchStatus.ERROR_TERMINAL to content.copy(status = GlobalSearchStatus.ERROR_TERMINAL, results = emptyList(), errorMessage = "查询不符合 Vault 约束（预览）"),
        GlobalSearchStatus.NEEDS_PERMISSION to content.copy(status = GlobalSearchStatus.NEEDS_PERMISSION, results = emptyList(), errorMessage = "需要本机文件授权后才能读取资料原文（预览）"),
        GlobalSearchStatus.NEEDS_LOGIN to content.copy(status = GlobalSearchStatus.NEEDS_LOGIN, results = emptyList(), errorMessage = "需要先选择学校身份与 Profile（预览）"),
        GlobalSearchStatus.OFFLINE to content.copy(status = GlobalSearchStatus.OFFLINE, notice = "离线也可搜索本机索引（预览）"),
        GlobalSearchStatus.UNSUPPORTED to content.copy(status = GlobalSearchStatus.UNSUPPORTED, results = emptyList(), errorMessage = "Vault FTS 尚未装配（预览）"),
    )

    val historyDrawer = EntityHistoryDrawerUi(
        hit = materialPageHit,
        loading = false,
        entries = listOf(
            EntityHistoryEntryUi(
                changeId = 41,
                opLabel = "创建",
                actorLabel = "用户",
                actorDetail = "knowledge-material-archive",
                timeLabel = "2026-01-08 18:30",
                changedSummary = "/format、/document",
                beforeExcerpt = null,
                afterExcerpt = """{"format":"course-material/v1","title":"离散数学第 3 章课件"}""",
                reverted = false,
                canRevert = false,
            ),
            EntityHistoryEntryUi(
                changeId = 42,
                opLabel = "修改",
                actorLabel = "同步",
                actorDetail = null,
                timeLabel = "2026-01-09 08:10",
                changedSummary = "/row/rawRoom",
                beforeExcerpt = """{"rawRoom":"W110"}""",
                afterExcerpt = """{"rawRoom":"W111"}""",
                reverted = false,
                canRevert = true,
            ),
        ),
    )

    fun stateFor(status: GlobalSearchStatus): GlobalSearchUiState = states.getValue(status)

    val materialMetadata = materialResult("复习资料", materialMetadataHit)
    val materialPage = materialResult("谓词逻辑", materialPageHit)
    val materialWithoutPage = materialResult("特征值", materialWithoutPageHit)

    private fun materialResult(query: String, hit: GlobalSearchHitUi): GlobalSearchUiState =
        content.copy(query = query, typeFilter = SearchTypeFilter.MATERIAL, results = listOf(hit), totalCount = 1)

    // --- 阶段 N 增量夹具（只增不删，全部为合成数据） ---
    val deletedHistoryState = DeletedSearchHistoryUi(
        loading = false,
        entries = listOf(
            courseHit.copy(
                key = "COURSE:course-deleted-preview-1",
                ref = EntityRef(EntityType.COURSE, "course-deleted-preview-1", scope),
                title = "编译原理选修（合成示例）",
                timeLabel = "2026-01-12 16:40",
            ),
            eventHit.copy(
                key = "PERSONAL_EVENT:event-deleted-preview-1",
                ref = EntityRef(EntityType.PERSONAL_EVENT, "event-deleted-preview-1", scope),
                title = "实验报告提交提醒（合成示例）",
                timeLabel = "2026-01-11 20:15",
            ),
        ),
    )

    val deletedHistoryEmptyState = DeletedSearchHistoryUi(loading = false, entries = emptyList())
    val deletedHistoryLoadingState = DeletedSearchHistoryUi(loading = true)
}

@Composable
internal fun GlobalSearchPreviewHarness(
    state: GlobalSearchUiState,
    onAction: (GlobalSearchUiAction) -> Unit = {},
) {
    HautCampusTheme(
        darkTheme = false,
        themeMode = "LIGHT",
        uiDesignStyleKey = "FLUTTER_M3",
        dynamicColor = false,
        themePaletteKey = "HAUT_BLUE",
    ) {
        GlobalSearchScreen(state = state, onAction = onAction)
    }
}

@Composable
internal fun GlobalSearchStageNPreviewHarness(
    state: GlobalSearchUiState,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    onAction: (GlobalSearchUiAction) -> Unit = {},
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
        uiDesignStyleKey = uiDesignStyleKey,
    ) {
        GlobalSearchScreen(state = state, onAction = onAction)
    }
}

@Composable
internal fun EntityHistoryDrawerStageNPreviewHarness(
    drawer: EntityHistoryDrawerUi = GlobalSearchPreviewFixtures.historyDrawer,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    onAction: (GlobalSearchUiAction) -> Unit = {},
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = XPeachTheme.dialogSurfaceColor,
        ) {
            EntityHistoryDrawerContent(drawer = drawer, onAction = onAction)
        }
    }
}

@Composable
internal fun DeletedHistoryStageNPreviewHarness(
    history: DeletedSearchHistoryUi = GlobalSearchPreviewFixtures.deletedHistoryState,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    onAction: (GlobalSearchUiAction) -> Unit = {},
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = XPeachTheme.dialogSurfaceColor,
        ) {
            DeletedSearchHistoryContent(history = history, onAction = onAction)
        }
    }
}

@Preview(name = "资料正文（页码未知）", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun GlobalSearchUnknownMaterialPagePreview() {
    GlobalSearchPreviewHarness(GlobalSearchPreviewFixtures.materialWithoutPage)
}

@Preview(name = "全局搜索 Content", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun GlobalSearchContentPreview() {
    GlobalSearchPreviewHarness(GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT))
}

@Preview(name = "全局搜索 Empty", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun GlobalSearchEmptyPreview() {
    GlobalSearchPreviewHarness(GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.EMPTY))
}

@Preview(name = "全局搜索 NeedsLogin", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun GlobalSearchNeedsLoginPreview() {
    GlobalSearchPreviewHarness(GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.NEEDS_LOGIN))
}

@Preview(name = "实体变更历史抽屉", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun EntityHistoryDrawerPreview() {
    GlobalSearchPreviewHarness(
        GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT).copy(
            history = GlobalSearchPreviewFixtures.historyDrawer,
        ),
    )
}

@Preview(name = "全局搜索 Content 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun GlobalSearchContentDarkPreview() {
    GlobalSearchStageNPreviewHarness(
        state = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT),
        darkTheme = true,
    )
}

@Preview(name = "全局搜索 Content 200% 字号", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun GlobalSearchContentFont200Preview() {
    GlobalSearchStageNPreviewHarness(
        state = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT),
        fontScale = 2.0f,
    )
}

@Preview(name = "实体变更历史抽屉 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun EntityHistoryDrawerDarkPreview() {
    EntityHistoryDrawerStageNPreviewHarness(darkTheme = true)
}

@Preview(name = "实体变更历史抽屉 200% 字号", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun EntityHistoryDrawerFont200Preview() {
    EntityHistoryDrawerStageNPreviewHarness(fontScale = 2.0f)
}

@Preview(name = "最近删除抽屉 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun DeletedHistoryDarkPreview() {
    DeletedHistoryStageNPreviewHarness(darkTheme = true)
}
