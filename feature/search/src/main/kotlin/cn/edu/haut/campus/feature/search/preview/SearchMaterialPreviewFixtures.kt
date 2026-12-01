package cn.edu.haut.campus.feature.search.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.vault.KnowledgeArchiveCodec
import cn.edu.haut.campus.core.vault.VaultCourseMaterialPreview
import cn.edu.haut.campus.feature.search.SearchMaterialScreen

/** 课程资料详情页 10 态预览夹具（全部为合成数据，不改动任何业务状态层）。 */
object SearchMaterialPreviewFixtures {
    private val previewScope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct-preview"),
        profileId = ProfileId("prof-preview"),
        campusId = CampusId("lianhuajie"),
    )

    val sampleMaterialPreview = VaultCourseMaterialPreview(
        material = KnowledgeArchiveCodec.MaterialHeader(
            id = "material-preview-1",
            scope = previewScope,
            courseId = "course-discrete-preview",
            courseName = "离散数学（合成示例）",
            courseCode = "CS-PREVIEW-201",
            termId = "2025-2026-1",
            teachingWeek = 6,
            title = "离散数学第 3 章课件：命题逻辑与推理规则",
            note = "期中复盘重点：掌握蕴含等价式、主析取范式与归结推理边界。",
            fileName = "discrete-math-ch03-preview.pdf",
            extractionBlobId = "blob-preview-03",
        ),
        pageIndex = 2,
        pageLines = listOf(
            "3.1 命题公式的等价演算：p → q ⇔ ¬p ∨ q，可用于简化条件推理。",
            "3.2 自然推理系统：从前提集合出发，利用分离规则与拒取式推导结论。",
            "3.3 课堂练习（合成示例）：核对命题变元赋值表，区分重言式与可满足式。",
        ),
    )

    val stageNViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在读取课程资料…",
            description = "正在从本机 Vault 归档读取资料元数据与正文",
            progress = MotionTokens.ReducedMotionStaticLoadingProgress,
        ),
        "empty" to CampusViewState.Empty(
            title = "资料不可用",
            description = "请返回搜索并刷新结果，或核对当前账号下的课程资料归档。",
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "仅展示已抽取的部分页正文",
            description = "部分扫描页尚未完成本机 OCR 抽取，以下正文可供检索复核。",
            provenanceKind = ProvenanceBadgeKind.DERIVED,
        ),
        "stale" to CampusViewState.Stale(
            title = "资料索引缓存较旧",
            description = "源归档文件最近发生更新，请返回搜索刷新后再核对页码。",
            lastUpdatedText = "2026-01-10 09:00",
        ),
        "error_retryable" to CampusViewState.Error(
            title = "读取课程资料暂时失败",
            description = "本机归档读取被中断，请稍后重试。",
            retryable = true,
        ),
        "error_terminal" to CampusViewState.Error(
            title = "资料归档格式损坏",
            description = "归档信封校验未通过，请重新导入课程资料。",
            retryable = false,
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "需要本机文件访问权限",
            description = "授予文档读取权限后才能打开外部归档附件。",
            permissionSummary = "仅读取当前账号已登记的课程资料文件",
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = "需要先确认学校账号身份",
            description = "课程资料归档按学校账号与 Profile 严格隔离。",
        ),
        "offline" to CampusViewState.Offline(
            title = "当前离线 · 展示本机归档正文",
            description = "无需网络连接即可阅读已保存在本机 Vault 的课程资料。",
            hasCachedContent = true,
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = "当前环境暂不支持该资料格式",
            description = "该资料类型尚未装配本地正文解析器，请通过原归档查看。",
            capabilityState = CapabilityState.UNSUPPORTED,
        ),
    )
}

@Composable
internal fun SearchMaterialStageNPreviewHarness(
    preview: VaultCourseMaterialPreview? = SearchMaterialPreviewFixtures.sampleMaterialPreview,
    viewState: CampusViewState = CampusViewState.Content,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    onBack: () -> Unit = {},
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
    ) {
        SearchMaterialScreen(
            preview = preview,
            viewState = viewState,
            onBack = onBack,
        )
    }
}

@Preview(name = "课程资料详情 Content 浅色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun SearchMaterialContentLightPreview() {
    SearchMaterialStageNPreviewHarness()
}

@Preview(name = "课程资料详情 Content 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun SearchMaterialContentDarkPreview() {
    SearchMaterialStageNPreviewHarness(darkTheme = true)
}

@Preview(name = "课程资料详情 200% 字号", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun SearchMaterialContentFont200Preview() {
    SearchMaterialStageNPreviewHarness(fontScale = 2.0f)
}

@Preview(name = "课程资料详情 Unsupported", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun SearchMaterialUnsupportedPreview() {
    SearchMaterialStageNPreviewHarness(
        viewState = SearchMaterialPreviewFixtures.stageNViewStates.getValue("unsupported"),
    )
}
