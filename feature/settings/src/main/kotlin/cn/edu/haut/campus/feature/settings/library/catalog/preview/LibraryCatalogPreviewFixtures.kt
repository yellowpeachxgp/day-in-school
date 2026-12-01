package cn.edu.haut.campus.feature.settings.library.catalog.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.campusservices.CatalogBook
import cn.edu.haut.campus.core.campusservices.CatalogBookDetail
import cn.edu.haut.campus.core.campusservices.CatalogHolding
import cn.edu.haut.campus.core.campusservices.LibrarySearchField
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.library.catalog.state.LibraryCatalogUiState
import cn.edu.haut.campus.feature.settings.library.catalog.ui.LibraryCatalogScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object LibraryCatalogPreviewFixtures {
    val loading = LibraryCatalogUiState(matrix = SettingsUiMatrix.Loading)
    val empty = LibraryCatalogUiState(matrix = SettingsUiMatrix.Empty)
    val content = LibraryCatalogUiState(matrix = SettingsUiMatrix.Content)
    val partial = LibraryCatalogUiState(matrix = SettingsUiMatrix.Partial)
    val stale = LibraryCatalogUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = LibraryCatalogUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = LibraryCatalogUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = LibraryCatalogUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = LibraryCatalogUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = LibraryCatalogUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = LibraryCatalogUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, LibraryCatalogUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to content,
        "partial" to partial,
        "stale" to stale,
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to offline,
        "unsupported" to unsupported
    )

    val sampleBooks: List<CatalogBook> = listOf(
        CatalogBook(
            index = 1,
            title = "数据结构与算法分析（示例版）",
            bibliography = "示例编著 · 高校教学出版社 · 2025",
            summary = "覆盖线性表、树、图与常用排序检索算法的系统讲义与习题解析。",
            resources = "可借 3 / 馆藏 5 册",
            coverUrl = "",
            bibId = "preview-bib-01",
            callNo = "TP311.12 / S101",
            availableCount = 3,
            totalCount = 5
        ),
        CatalogBook(
            index = 2,
            title = "操作系统原理与并发设计",
            bibliography = "示例教研组 · 计算机学科出版社 · 2024",
            summary = "重点讲解进程调度、内存管理、文件系统及锁机制实验案例。",
            resources = "可借 1 / 馆藏 4 册",
            coverUrl = "",
            bibId = "preview-bib-02",
            callNo = "TP316 / C204",
            availableCount = 1,
            totalCount = 4
        )
    )

    val sampleDetail: CatalogBookDetail = CatalogBookDetail(
        title = "数据结构与算法分析（示例版）",
        coverUrl = "",
        bibliography = "示例编著 · 高校教学出版社 · 2025 · ISBN 978-7-0000-0001-0",
        description = "本示例书目用于展示馆藏详情、索书号复制与多校区纸本单册分布。",
        callNo = "TP311.12 / S101",
        holdings = listOf(
            CatalogHolding(
                location = "莲花街馆 · 三层理工借阅室",
                lines = listOf("索书号 TP311.12 / S101", "条码 DEMO-001"),
                status = "可借",
                shelf = "A区 06排 03架 2层"
            ),
            CatalogHolding(
                location = "嵩山路馆 · 二层综合书库",
                lines = listOf("索书号 TP311.12 / S101", "条码 DEMO-002"),
                status = "已借出（应还 2026-04-12）",
                shelf = "B区 02排 01架 4层"
            )
        )
    )

    val richContent: LibraryCatalogUiState = LibraryCatalogUiState(
        matrix = SettingsUiMatrix.Content,
        keywordInput = "数据结构",
        selectedField = LibrarySearchField.ALL,
        hotKeywords = listOf("数据结构", "高等数学", "线性代数", "操作系统", "考研英语"),
        hotBooks = sampleBooks,
        isHomeLoading = false,
        hasSearched = true,
        activeQuery = "数据结构",
        totalCount = 18,
        hasMorePages = true,
        resultBooks = sampleBooks
    )

    val richDetail: LibraryCatalogUiState = richContent.copy(
        selectedBook = sampleBooks.first(),
        activeBookDetail = sampleDetail,
        isDetailLoading = false
    )

    val stageNMatrix: Map<String, LibraryCatalogUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to richContent,
        "partial" to richContent.copy(matrix = SettingsUiMatrix.Partial),
        "stale" to richContent.copy(matrix = SettingsUiMatrix.Stale),
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to richContent.copy(matrix = SettingsUiMatrix.Offline),
        "unsupported" to unsupported
    )
}

@Preview(name = "Catalog Content Light", showBackground = true)
@Composable
private fun LibraryCatalogContentLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        LibraryCatalogScreenContent(state = LibraryCatalogPreviewFixtures.richContent, onBack = {})
    }
}

@Preview(name = "Catalog Content Dark", showBackground = true)
@Composable
private fun LibraryCatalogContentDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        LibraryCatalogScreenContent(state = LibraryCatalogPreviewFixtures.richContent, onBack = {})
    }
}

@Preview(name = "Catalog Content 200%", showBackground = true)
@Composable
private fun LibraryCatalogContentFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        LibraryCatalogScreenContent(state = LibraryCatalogPreviewFixtures.richContent, onBack = {})
    }
}
