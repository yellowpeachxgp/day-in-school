package cn.edu.haut.campus.feature.importer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import cn.edu.haut.campus.core.database.CampusRepository

/**
 * 导入器包根公开兼容入口（签名与 `:app` 调用 100% 保持兼容）：
 * 状态与平台副作用由同包 [ImporterRoute] 承载，纯 UI 已拆至 `feature/importer/ui/`。
 */
@Composable
fun ImporterScreen(
    repository: CampusRepository,
    onNavigateToTimetable: () -> Unit = {},
    onBack: () -> Unit
) {
    // 切档时一并释放旧文件选择器、差异预览、网页及其异步回调。
    key(repository.profileId, repository.sessionGeneration) {
        ImporterRoute(
            repository = repository,
            onNavigateToTimetable = onNavigateToTimetable,
            onBack = onBack
        )
    }
}
