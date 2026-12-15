package cn.edu.haut.campus.feature.knowledge

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.knowledge.CourseMaterial
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.knowledge.KnowledgeTextLine
import cn.edu.haut.campus.core.knowledge.isPdfOriginal
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private data class OriginalPage(
    val material: CourseMaterial,
    val count: Int,
    val image: ImageBitmap?,
    val lines: List<KnowledgeTextLine>
)

/** 问答、课程空间和全局搜索共用同一读档路径。弹层关闭后调用页仍保留输入和滚动位置。 */
@Composable
fun CourseOriginalRoute(
    activeSession: ActiveSession,
    materialId: String,
    pageIndex: Int?,
    lineIndex: Int? = null,
    courseId: String? = null,
    termId: String? = null,
    revision: Long? = null,
    excerpt: String? = null,
    searchText: String? = null,
    onConfirm: ((CourseMaterial) -> Unit)? = null,
    onBack: () -> Unit
) = key(AccountSessionState.Ready(activeSession), materialId, pageIndex, lineIndex, revision, courseId, termId) {
    val context = LocalContext.current.applicationContext
    val repository = activeSession.repository
    val reader = remember(repository) {
        KnowledgeRuntimeFactory.createMaterialReader(repository.currentAccountDatabase, repository.currentAccountScope)
    }
    val firstPage = pageIndex ?: 0
    var position by remember { mutableStateOf(firstPage) }
    var checked by remember { mutableStateOf(0) }
    var pinnedRevision by remember { mutableStateOf(revision) }
    key(position) {
        var current by remember { mutableStateOf<OriginalPage?>(null) }
        var unavailable by remember { mutableStateOf(false) }
        val anchor = lineIndex.takeIf { position == firstPage }
        LaunchedEffect(reader, position) {
            try {
                current = withContext(Dispatchers.IO) {
                    reader.readOriginal(materialId, position, courseId, termId, pinnedRevision, anchor, excerpt) { material, lines, bytes ->
                        val text = material.mimeType.startsWith("text/")
                        val pdf = !text && material.isPdfOriginal
                        val slides = material.kind == CourseMaterialKind.SLIDES && material.extraction == null
                        val count = if (pdf) inspectLocalCoursePdfPageCount(context, bytes) else 1
                        require(position in 0 until count)
                        if (pdf) require((material.extraction?.pageCount ?: 0) <= count)
                        val image = if (text || slides) null else {
                            renderCourseMaterialOriginalPage(context, bytes, pdf, position).asImageBitmap()
                        }
                        OriginalPage(material, count, image, lines)
                    }
                }
                pinnedRevision = current?.material?.revision
                unavailable = current == null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                unavailable = true
            }
        }
        val page = current
        XPeachAlertDialog(
            onDismissRequest = onBack,
            title = { Text(page?.material?.title ?: "资料原件", maxLines = 2) },
            text = {
                when {
                    unavailable -> Text("无法定位原文。资料可能已删除、已更新，或原件无法读取。请返回重新检索。")
                    page == null -> Text("正在读取本机原件…")
                    page.material.kind == CourseMaterialKind.SLIDES && page.material.extraction == null -> {
                        Text("已归档 ${page.material.fileName}。当前无法预览此格式，可从课程空间导出原件，或另存为 PDF 后重新导入以便检索正文。")
                    }
                    else -> {
                        val course = page.material.course
                        val target = page.lines.firstOrNull {
                            if (anchor != null) it.lineIndex == anchor && (excerpt == null || it.text.trim().startsWith(excerpt))
                            else !searchText.isNullOrBlank() && it.text.contains(searchText, ignoreCase = true)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                            Text(listOfNotNull(course.courseName, course.termId, "第 ${course.teachingWeek} 周")
                                .joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                            if (page.material.extraction?.confirmationState == ExtractionConfirmationState.UNCONFIRMED) {
                                Text("识别文字尚未核对，请以原件为准。")
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                CampusTextButton(label = "上一页", enabled = position > 0, onClick = { position-- })
                                Text("${position + 1} / ${page.count}")
                                CampusTextButton(label = "下一页", enabled = position + 1 < page.count, onClick = { position++ })
                            }
                            val initial = if (target == null) 0 else page.lines.indexOf(target) + if (page.image != null) 1 else 0
                            val scroll = rememberLazyListState(initialFirstVisibleItemIndex = initial)
                            val jobs = rememberCoroutineScope()
                            if (page.image != null && target != null) {
                                Row {
                                    CampusTextButton(label = "查看页图", onClick = { jobs.launch { scroll.scrollToItem(0) } })
                                    CampusTextButton(label = "定位文字", onClick = { jobs.launch { scroll.scrollToItem(initial) } })
                                }
                            }
                            LazyColumn(
                                state = scroll,
                                modifier = Modifier.fillMaxWidth().heightIn(max = TouchTargetTokens.StateCardMaxWidth),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                if (page.image != null) item {
                                    Image(page.image, "第 ${position + 1} 页原件", modifier = Modifier.fillMaxWidth())
                                }
                                items(page.lines) { line ->
                                    val highlight = line === target
                                    val color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                    SelectionContainer {
                                        Text(
                                            "第 ${line.lineIndex + 1} 行  ${line.text}",
                                            modifier = Modifier.fillMaxWidth().background(color).padding(SpacingTokens.Sm),
                                            color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                if (page.image == null && page.lines.isEmpty()) item { Text("此页没有可显示的文字。") }
                            }
                        }
                    }
                }
            },
            dismissButton = { CampusTextButton(label = "返回", onClick = onBack) },
            confirmButton = {
                if (onConfirm != null && page != null && page.material.extraction?.confirmationState == ExtractionConfirmationState.UNCONFIRMED) {
                    if (checked == page.count) {
                        CampusTextButton(label = "确认全部识别文字", onClick = { onConfirm(page.material) })
                    } else {
                        CampusTextButton(label = "核对第 ${checked + 1} 页", onClick = {
                            if (position == checked) checked++
                            if (checked < page.count) position = checked
                        })
                    }
                }
            }
        )
    }
}
