package cn.edu.haut.campus.feature.knowledge

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.knowledge.CoursePackageExport
import cn.edu.haut.campus.core.knowledge.CoursePackageImport
import cn.edu.haut.campus.core.knowledge.CoursePackageLimitException
import cn.edu.haut.campus.core.knowledge.CourseStudyGuide
import cn.edu.haut.campus.core.knowledge.StudyPoint
import cn.edu.haut.campus.feature.knowledge.ui.StudyGuideDialog
import cn.edu.haut.campus.core.knowledge.KnowledgeRepository
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceUiEffect
import cn.edu.haut.campus.feature.knowledge.ui.CourseSpaceScreen as CourseSpaceUiScreen
import cn.edu.haut.campus.feature.knowledge.ui.LocalCourseDialog
import cn.edu.haut.campus.feature.knowledge.ui.StudyAction
import cn.edu.haut.campus.feature.knowledge.ui.StudyControls
import cn.edu.haut.campus.feature.knowledge.ui.StudyDialog
import cn.edu.haut.campus.feature.knowledge.ui.StudyForm
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CourseSpaceViewModelFactory(
    private val repositoryFactory: () -> KnowledgeRepository,
    private val scope: SchoolAccountScope,
    private val courseId: String,
    private val courseName: String,
    private val termLabel: String,
    private val termId: String? = null,
    private val zone: ZoneId = java.time.ZoneOffset.UTC
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CourseSpaceViewModel::class.java))
        return CourseSpaceViewModel(
            repositoryFactory = repositoryFactory,
            scope = scope,
            courseId = courseId,
            courseName = courseName,
            termLabel = termLabel,
            termId = termId,
            zone = zone
        ) as T
    }
}

/** 课程卡传入课程和学期。省略课程时展示本档案课表与本地归档，歧义必须由用户选择。 */
@Composable
fun CourseSpaceRoute(
    activeSession: ActiveSession,
    courseId: String? = null,
    termId: String? = null,
    onBack: () -> Unit
) = key(AccountSessionState.Ready(activeSession), courseId, termId) {
    val context = LocalContext.current.applicationContext
    val runtime = remember { CourseStudyRuntime(context, activeSession) }
    DisposableEffect(runtime) { onDispose { runtime.close() } }
    val session = remember {
        AccountKnowledgeQaSession(AccountSessionCoordinator.getInstance(context), runtime.scope, activeSession)
    }
    val valid by session.validity.collectAsStateWithLifecycle(initialValue = session.isCurrent())
    var list by remember { mutableStateOf<List<StudyCourse>?>(null) }
    var selected by remember { mutableStateOf<StudyCourse?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(attempt, valid) {
        if (!valid) return@LaunchedEffect
        failed = false
        try {
            val choices = withContext(Dispatchers.IO) { runtime.catalog() }.filter {
                (courseId == null || it.association.courseId == courseId) &&
                    (termId == null || it.association.termId == termId)
            }
            list = choices
            if (courseId != null) selected = choices.singleOrNull()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val back: () -> Unit = {
        if (selected != null && (courseId == null || list.orEmpty().size > 1)) {
            selected = null
            list = null
            attempt++
        } else onBack()
    }
    BackHandler(onBack = back)
    val course = selected
    if (valid && course != null) {
        key(course) { StudyDetail(activeSession, runtime, session, course, back) }
    } else {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(SpacingTokens.PageHorizontal),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            CampusTextButton(label = "返回", onClick = onBack)
            Text("课程空间", style = MaterialTheme.typography.headlineSmall)
            if (valid && courseId == null && list != null) {
                CampusTextButton(label = "新建本地课程", onClick = { creating = true })
                if (creating) LocalCourseDialog(onDismiss = { creating = false }) {
                    creating = false
                    selected = it
                }
            }
            when {
                !valid -> Text("当前档案已切换，请返回重新打开课程。")
                failed -> CampusTextButton(label = "课程读取失败，点此重试", onClick = { attempt++ })
                list == null -> Text("正在读取本机课程…")
                list.orEmpty().isEmpty() -> Text(if (courseId == null) {
                    "导入课表后可选择教学班。也可以直接新建本地课程，无需开启问答。"
                } else "本档案中找不到对应学期的课程，请返回核对。")
                else -> list.orEmpty().forEach { item ->
                    XPeachCard(onClick = { selected = item }) {
                        Column {
                            Text(item.association.courseName, style = MaterialTheme.typography.titleMedium)
                            Text(item.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyDetail(
    active: ActiveSession,
    runtime: CourseStudyRuntime,
    session: KnowledgeQaSession,
    course: StudyCourse,
    onBack: () -> Unit
) {
    val association = course.association
    val scope = runtime.scope
    val sessionGeneration = active.generation
    val courseId = association.courseId
    val sessionKey = courseSpaceSessionKey(scope.profileId.value, sessionGeneration, courseId) + ":" + association.termId
    val viewModelStoreOwner = rememberCourseSpaceViewModelStoreOwner(sessionKey)
    val factory = remember {
        CourseSpaceViewModelFactory(runtime::open, scope, courseId, association.courseName, course.label,
            association.termId, runtime.zone)
    }
    val viewModel: CourseSpaceViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = sessionKey,
        factory = factory
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val jobs = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    val commands = remember(viewModel) { CourseStudyOperations(runtime, viewModel.repository, course, resolver) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var form by remember { mutableStateOf<StudyForm?>(null) }
    var picker by remember { mutableStateOf<StudyForm?>(null) }
    var pendingExport by remember(viewModel) { mutableStateOf<CoursePackageExport?>(null) }
    var original by remember { mutableStateOf<CourseSpaceUiEffect.OpenMaterial?>(null) }
    val guide = remember(viewModel) { CourseStudyGuide(viewModel.repository, scope, association) }
    var points by remember { mutableStateOf<List<StudyPoint>?>(null) }
    var pointSource by remember { mutableStateOf<StudyPoint?>(null) }
    var bundle by remember { mutableStateOf<CoursePackageImport?>(null) }
    DisposableEffect(viewModel) { onDispose { bundle?.close() } }

    fun runOperation(failure: String, block: suspend (CourseMaterialImportPermit) -> String) {
        if (busy || !session.isCurrent()) return
        busy = true
        notice = null
        jobs.launch {
            val permit = CourseMaterialImportPermit(session, currentCoroutineContext().job)
            val registration = permit.register()
            try {
                val message = withContext(Dispatchers.IO) { block(permit) }
                permit.publish { notice = message }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: CoursePhotoTooLarge) {
                notice = "照片像素过高，请缩小后再导入。"
            } catch (_: Exception) {
                notice = failure
            } finally {
                registration.dispose()
                busy = false
                if (session.isCurrent()) viewModel.refresh()
            }
        }
    }

    fun submit(input: StudyForm, uri: Uri? = null) {
        val failure = when (input.action) {
            StudyAction.FILE -> "导入失败，请检查格式、大小及读取权限。"
            StudyAction.RESTORE -> "资料包不完整、超出限制或版本不兼容，未迁入。"
            StudyAction.PLAN -> "未能完成排程，请检查考试是否变化，刷新后核对已保存的时段。"
            StudyAction.REVIEW -> "未添加复习。请核对开始、截止时间及日程冲突。"
            else -> "操作未完成，请核对当前记录后重试。"
        }
        runOperation(failure) { permit ->
            if (input.action == StudyAction.RESTORE) {
                val loaded = commands.readPackage(requireNotNull(uri), permit)
                var accepted = false
                try {
                    withContext(Dispatchers.Main) { permit.publish { bundle = loaded; accepted = true } }
                } finally {
                    if (!accepted) loaded.close()
                }
                "资料包已读取，请核对内容。"
            } else commands.submit(input, permit, uri)
        }
    }

    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val input = picker
        picker = null
        if (input != null && uri != null) submit(input, uri)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val plan = pendingExport
        pendingExport = null
        if (plan != null && uri != null) {
            runOperation("导出未完成，请核对资料和存储空间，删除未写完的副本后重试。") { permit ->
                commands.export(plan, uri, permit)
            }
        } else notice = "已取消导出。"
    }

    fun draft(action: StudyAction) = StudyForm(
        action, (viewModel.uiState.value.selectedWeek ?: association.teachingWeek).toString(),
        exam = course.exams.singleOrNull()?.takeUnless { course.ambiguous }
    )
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (busy || !session.isCurrent()) return@collect
            when (effect) {
                is CourseSpaceUiEffect.OpenMaterial -> original = effect
                is CourseSpaceUiEffect.ExportCoursePackage -> form = draft(StudyAction.EXPORT)
                CourseSpaceUiEffect.RequestFilePermission -> form = draft(StudyAction.FILE)
                CourseSpaceUiEffect.NavigateToLogin -> onBack()
                is CourseSpaceUiEffect.Complete -> form = draft(StudyAction.COMPLETE).copy(taskId = effect.taskId, blockId = effect.blockId)
                is CourseSpaceUiEffect.Reschedule -> form = draft(StudyAction.PLAN).copy(taskId = effect.taskId)
            }
        }
    }

    CourseSpaceUiScreen(
        state = state.copy(exportEnabled = state.exportEnabled && !busy),
        onAction = viewModel::onAction,
        onBack = onBack
    ) {
        StudyControls(course, busy || picker != null, notice) { action -> form = draft(action) }
        CampusTextButton(label = "知识关系与自测", enabled = !busy, onClick = {
            val week = state.selectedWeek
            runOperation("暂时无法整理知识点，请重新读取课程资料。") { permit ->
                val items = guide.points(week)
                withContext(Dispatchers.Main) { permit.publish { points = items } }
                "从当前教学周筛选结果整理了 ${items.size} 道题。"
            }
        })
    }
    points?.let { entries ->
        StudyGuideDialog(
            points = entries, busy = busy, notice = notice, onDismiss = { points = null },
            onOpen = { pointSource = it },
            onSchedule = {
                points = null
                form = draft(StudyAction.PLAN).copy(taskId = it)
            },
            onAnswer = { point, answer ->
                runOperation("资料或答题记录已变动，请返回重新打开自测。") { permit ->
                    permit.admit()
                    val task = guide.record(point, answer)
                    withContext(Dispatchers.Main) {
                        permit.publish {
                            points = points?.map { item ->
                                if (item.taskId != task.id) item else item.copy(progress = task.quiz, mastery = task.masteryPercent)
                            }
                        }
                    }
                    "已记录本次自测，复习时段可按掌握度重新安排。"
                }
            }
        )
    }
    pointSource?.let { point ->
        CourseOriginalRoute(active, point.source.id, point.line.pageIndex, point.line.lineIndex, courseId,
            association.termId, point.source.revision, point.line.text.trim(), onBack = { pointSource = null })
    }
    original?.let { hit ->
        CourseOriginalRoute(
            active, hit.materialId, hit.pageIndex, hit.lineIndex, courseId, association.termId,
            revision = hit.revision, searchText = hit.searchText, searchPartIndex = hit.partIndex,
            onConfirm = { material ->
                original = null
                runOperation("原件已变化或无法确认，请重新核对。") { permit ->
                    require(material.course.courseId == courseId && material.course.termId == association.termId)
                    permit.admit()
                    viewModel.repository.setExtractionConfirmed(scope, material.id, true, expectedMaterial = material)
                    "已确认本机原件，识别文字可用于检索和问答。"
                }
            }, onBack = { original = null }
        )
    }
    form?.let { initial ->
        StudyDialog(initial, course, state.materials, onDismiss = { form = null }) { input ->
            form = null
            try {
                when (input.action) {
                    StudyAction.FILE -> { picker = input; choose.launch(courseMaterialMimeTypes.toTypedArray()) }
                    StudyAction.EXPORT -> runOperation("无法核对所选资料，请刷新课程后重试。") { permit ->
                        val plan = try {
                            commands.prepareExport(input.exportIds, permit)
                        } catch (limit: CoursePackageLimitException) {
                            withContext(Dispatchers.Main) {
                                permit.publish { form = input.copy(exportWarning = limit.message) }
                            }
                            return@runOperation "资料包超限，未创建文件。"
                        }
                        withContext(Dispatchers.Main) {
                            permit.admit()
                            pendingExport = plan
                            try {
                                export.launch("课程资料.zip")
                                "请为本次资料包选择保存位置。"
                            } catch (_: ActivityNotFoundException) {
                                pendingExport = null
                                "此设备无法打开文件选择器。"
                            }
                        }
                    }
                    StudyAction.RESTORE -> { picker = input; choose.launch(arrayOf("application/zip", "application/x-zip-compressed")) }
                    else -> submit(input)
                }
            } catch (_: ActivityNotFoundException) {
                picker = null
                notice = "此设备无法打开文件选择器。"
            }
        }
    }
    bundle?.let { loaded ->
        val cancel = { bundle = null; loaded.close(); notice = "已取消迁入。" }
        XPeachAlertDialog(
            onDismissRequest = cancel,
            title = { Text("确认迁入 ${loaded.documents.size} 份资料") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("来源 · ${loaded.sourceCourse.courseName} · ${loaded.sourceCourse.termId ?: "本地课程"}")
                    Text("目标 · ${association.courseName} · ${course.label}")
                    Text("重复原件将跳过。作业截止会加入本档案日程，识别文字需重新核对。")
                    loaded.documents.forEach { Text("第 ${it.course.teachingWeek} 周 · ${it.title}") }
                }
            },
            confirmButton = {
                CampusTextButton(label = "确认迁入", enabled = !busy, onClick = {
                    bundle = null
                    runOperation("迁入中断，部分资料可能已保存。请核对后重新选择资料包。") { permit ->
                        loaded.use { commands.restore(it, permit) }
                    }
                })
            },
            dismissButton = { CampusTextButton(label = "取消", onClick = cancel) }
        )
    }
}
