package cn.edu.haut.campus.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.XPeachEmptyState
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.knowledge.KnowledgeMaterialPreview
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface MaterialLoadState {
    data object Loading : MaterialLoadState
    data object Unavailable : MaterialLoadState
    data class Ready(val preview: KnowledgeMaterialPreview) : MaterialLoadState
}

/** 资料目标只由已发现的搜索项生成，打开后留在同一账号和搜索会话内。 */
@Composable
internal fun SearchMaterialRoute(
    target: GlobalSearchUiEffect.NavigateToKnowledge,
    read: suspend (String, Int?) -> KnowledgeMaterialPreview?,
    onBack: () -> Unit,
) {
    val state by produceState<MaterialLoadState>(MaterialLoadState.Loading, target) {
        value = try {
            val preview = withContext(Dispatchers.IO) { read(target.materialId, target.pageIndex) }
            if (preview == null || preview.material.id != target.materialId || preview.pageIndex != target.pageIndex) {
                MaterialLoadState.Unavailable
            } else {
                MaterialLoadState.Ready(preview)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            MaterialLoadState.Unavailable
        }
    }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        XPeachTopBar(
            title = "课程资料",
            navigationIcon = {
                XPeachIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回搜索", onClick = onBack)
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val content = state) {
                MaterialLoadState.Loading -> item { CircularProgressIndicator() }
                MaterialLoadState.Unavailable -> item {
                    XPeachEmptyState(title = "资料不可用", subtitle = "请返回搜索并刷新结果。")
                }
                is MaterialLoadState.Ready -> {
                    val preview = content.preview
                    val material = preview.material
                    item { Text(material.title, style = MaterialTheme.typography.titleLarge) }
                    item {
                        Text(listOfNotNull(material.course.courseName, material.course.termId, "第 " + material.course.teachingWeek + " 周").joinToString(" · "))
                    }
                    item { Text(material.fileName, style = MaterialTheme.typography.bodyMedium) }
                    material.note?.takeIf(String::isNotBlank)?.let { note ->
                        item { Text(note, style = MaterialTheme.typography.bodyMedium) }
                    }
                    val pageIndex = preview.pageIndex
                    if (pageIndex != null) {
                        item { Text("第 " + (pageIndex.toLong() + 1) + " 页正文", style = MaterialTheme.typography.titleMedium) }
                        if (preview.pageLines.isEmpty()) {
                            item { Text("本机归档暂无此页正文。", style = MaterialTheme.typography.bodyMedium) }
                        } else {
                            items(preview.pageLines) { line ->
                                SelectionContainer { Text(line, style = MaterialTheme.typography.bodyLarge) }
                            }
                        }
                    }
                }
            }
        }
    }
}
