package cn.edu.haut.campus.feature.search.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachEmptyState
import cn.edu.haut.campus.feature.search.state.DeletedSearchHistoryUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction

@Composable
internal fun DeletedSearchHistoryContent(
    history: DeletedSearchHistoryUi,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("最近删除", style = MaterialTheme.typography.titleLarge) }
        val error = history.errorMessage
        when {
            history.loading -> item { CircularProgressIndicator() }
            error != null -> item { XPeachEmptyState(title = "无法读取删除记录", subtitle = error) }
            history.entries.isEmpty() -> item {
                XPeachEmptyState(title = "暂无可恢复的最近删除记录", subtitle = "删除课程、成绩、考试或日程后，可从这里查看历史。")
            }
            else -> items(history.entries, key = { it.key }) { entry ->
                XPeachCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onAction(GlobalSearchUiAction.DeletedHistoryClicked(entry.ref)) },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            listOfNotNull(entry.typeLabel, entry.timeLabel).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
