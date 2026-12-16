package cn.edu.haut.campus.feature.knowledge

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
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
import cn.edu.haut.campus.core.knowledge.KnowledgePassage
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.knowledge.KnowledgeTextLine
import cn.edu.haut.campus.core.knowledge.isPdfOriginal
import cn.edu.haut.campus.core.knowledge.locateKnowledgePassages
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private data class OriginalPage(
    val material: CourseMaterial,
    val count: Int,
    val image: ImageBitmap?,
    val lines: List<KnowledgeTextLine>,
    val passages: List<KnowledgePassage>,
    val initialMatch: Int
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
    searchPartIndex: Int? = null,
    allowCourseLink: Boolean = onConfirm == null && searchText != null,
    onBack: () -> Unit
) = key(AccountSessionState.Ready(activeSession), materialId, pageIndex, lineIndex, revision, courseId, termId,
    excerpt, searchText, searchPartIndex) {
    val context = LocalContext.current.applicationContext
    val repository = activeSession.repository
    val session = remember {
        AccountKnowledgeQaSession(AccountSessionCoordinator.getInstance(context), repository.currentAccountScope, activeSession)
    }
    val valid by session.validity.collectAsStateWithLifecycle(initialValue = session.isCurrent())
    val wipe by repository.profileDataWiper.wipeState.collectAsStateWithLifecycle()
    val start = remember { wipe }
    val reader = remember(repository) {
        KnowledgeRuntimeFactory.createMaterialReader(repository.currentAccountDatabase, repository.currentAccountScope)
    }
    val firstPage = pageIndex ?: 0
    var position by remember { mutableStateOf(firstPage) }
    var checked by remember { mutableStateOf(0) }
    var pinnedRevision by remember { mutableStateOf(revision) }
    var course by remember { mutableStateOf<CourseMaterial?>(null) }
    var reload by remember { mutableStateOf(0) }
    val selectedByPage = remember { mutableStateMapOf<Int, Int>() }
    val canRead = valid && start.allowsAccess && wipe == start
    val query = searchText?.takeIf { pageIndex != null && it.isNotBlank() }
    key(position, canRead, reload) {
        var current by remember { mutableStateOf<OriginalPage?>(null) }
        var unavailable by remember { mutableStateOf(false) }
        val openedPage = position
        val anchor = lineIndex.takeIf { openedPage == firstPage }
        val quote = excerpt.takeIf { openedPage == firstPage }
        val part = searchPartIndex.takeIf { openedPage == firstPage }
        LaunchedEffect(reader, openedPage) {
            if (!canRead) return@LaunchedEffect
            try {
                val loaded = withContext(Dispatchers.IO) {
                    reader.readOriginal(materialId, openedPage, courseId, termId, pinnedRevision, anchor, quote) { material, lines, bytes ->
                        if (query != null || quote != null) {
                            require(material.extraction?.confirmationState == ExtractionConfirmationState.USER_CONFIRMED)
                        }
                        // 课程搜索提供的首行决定起点，仍允许核对同一块的其余命中。引文始终只看原行。
                        val passages = locateKnowledgePassages(lines, query, part, anchor.takeIf { query == null }, quote)
                        val initialMatch = if (anchor == null) 0 else {
                            passages.flatMap { it.rows }.indexOfFirst { lines[it].lineIndex == anchor }.also { require(it >= 0) }
                        }
                        if (openedPage == firstPage && query != null) require(passages.isNotEmpty())
                        val text = material.mimeType.startsWith("text/")
                        val pdf = !text && material.isPdfOriginal
                        val slides = material.kind == CourseMaterialKind.SLIDES && material.extraction == null
                        val count = if (pdf) inspectLocalCoursePdfPageCount(context, bytes) else 1
                        require(openedPage in 0 until count)
                        if (pdf) require((material.extraction?.pageCount ?: 0) <= count)
                        val image = if (text || slides) null else {
                            renderCourseMaterialOriginalPage(context, bytes, pdf, openedPage).asImageBitmap()
                        }
                        OriginalPage(material, count, image, lines, passages, initialMatch)
                    }
                }
                if (session.isCurrent() && repository.profileDataWiper.wipeState.value == start && loaded != null) {
                    pinnedRevision = loaded.material.revision
                    current = loaded
                } else unavailable = true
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
                    !canRead -> Text("当前档案已切换或清除，请返回重新检索。")
                    unavailable -> Text("无法定位原文。资料可能已删除、已更新，或原件无法读取。请返回重新检索。")
                    page == null -> Text("正在读取本机原件…")
                    else -> {
                        val owner = page.material.course
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                            Text(listOfNotNull(owner.courseName, owner.termId ?: "本地课程", owner.courseCode,
                                "课程标识 " + owner.courseId.takeLast(8), "第 ${owner.teachingWeek} 周")
                                .joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                            if (page.material.extraction?.confirmationState == ExtractionConfirmationState.UNCONFIRMED) {
                                Text("识别文字尚未核对，请以原件为准。")
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                                if (page.count > 1) {
                                    CampusTextButton(label = "上一页", enabled = position > 0, onClick = { position-- })
                                    Text("${position + 1} / ${page.count}", modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically))
                                    CampusTextButton(label = "下一页", enabled = position + 1 < page.count, onClick = { position++ })
                                }
                                if (position != firstPage && pageIndex != null) {
                                    CampusTextButton(label = "回到出处", onClick = { position = firstPage })
                                }
                                if (allowCourseLink) {
                                    CampusTextButton(label = "查看所属课程", onClick = { course = page.material })
                                }
                            }
                            if (page.material.kind == CourseMaterialKind.SLIDES && page.material.extraction == null) {
                                Text("已归档 ${page.material.fileName}。当前无法预览此格式，可从课程空间导出原件，或另存为 PDF 后重新导入以便检索正文。")
                            } else {
                                OriginalPassages(
                                    page.lines, page.passages, openedPage, page.image,
                                    initialMatch = selectedByPage[openedPage] ?: page.initialMatch,
                                    onMatchChanged = { selectedByPage[openedPage] = it }
                                )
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
    val selected = course
    if (selected != null && canRead) {
        val closeCourse = {
            course = null
            reload++
            Unit
        }
        Dialog(onDismissRequest = closeCourse, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize()) {
                CourseSpaceRoute(activeSession, selected.course.courseId, selected.course.termId, onBack = closeCourse)
            }
        }
    }
}

@Composable
internal fun OriginalPassages(
    lines: List<KnowledgeTextLine>,
    passages: List<KnowledgePassage>,
    pageIndex: Int,
    image: ImageBitmap?,
    initialMatch: Int = 0,
    onMatchChanged: (Int) -> Unit = {}
) {
    // 跨行证据可一处一处核对，各行独立显示，不生成拼接后的引文。
    val targets = remember(passages) { passages.flatMap { it.rows } }
    var selected by remember(targets) { mutableStateOf(initialMatch.takeIf { it in targets.indices } ?: 0) }
    val imageRows = if (image == null) 0 else 1
    val first = targets.getOrNull(selected)?.plus(imageRows) ?: 0
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = first)
    val jobs = rememberCoroutineScope()
    val row = targets.getOrNull(selected)
    if (row != null) {
        val passage = passages.first { row in it.rows }
        val label = listOfNotNull(
            "第 ${pageIndex + 1} 页",
            passage.paragraph?.let { "第 $it 段" },
            "第 ${lines[row].lineIndex + 1} 行",
            if (targets.size > 1) "第 ${selected + 1} / ${targets.size} 处" else null
        ).joinToString(" · ")
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        fun goTo(index: Int) {
            if (index !in targets.indices) return
            selected = index
            onMatchChanged(index)
            jobs.launch { scroll.scrollToItem(targets[index] + imageRows) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            if (targets.size > 1) {
                CampusTextButton(label = "上一处", enabled = selected > 0, onClick = { goTo(selected - 1) })
                CampusTextButton(label = "下一处", enabled = selected < targets.lastIndex, onClick = { goTo(selected + 1) })
            }
            if (image != null) {
                CampusTextButton(label = "查看页图", onClick = { jobs.launch { scroll.scrollToItem(0) } })
            }
            CampusTextButton(label = "定位文字", onClick = { goTo(selected) })
        }
    }
    LazyColumn(
        state = scroll,
        modifier = Modifier.fillMaxWidth().heightIn(max = TouchTargetTokens.StateCardMaxWidth),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
    ) {
        if (image != null) item {
            Image(image, "第 ${pageIndex + 1} 页原件", modifier = Modifier.fillMaxWidth())
        }
        itemsIndexed(lines) { index, line ->
            val highlight = index == row
            val color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
            SelectionContainer {
                Text(
                    "第 ${line.lineIndex + 1} 行  ${line.text}",
                    modifier = Modifier.fillMaxWidth().background(color).padding(SpacingTokens.Sm),
                    color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        if (image == null && lines.isEmpty()) item { Text("此页没有可显示的文字。") }
    }
}
