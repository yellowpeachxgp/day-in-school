package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.feature.knowledge.StudyCourse
import cn.edu.haut.campus.feature.knowledge.StudyExam
import cn.edu.haut.campus.feature.knowledge.state.CourseMaterialCardUi
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

internal enum class StudyAction(val label: String) {
    FILE("导入资料"), NOTE("写笔记"), ASSIGNMENT("记作业"), REVIEW("新建复习"),
    PLAN("安排一周"), COMPLETE("记录复习"), EXPORT("导出资料包"), RESTORE("迁入资料包")
}

internal data class StudyForm(
    val action: StudyAction,
    val week: String,
    val title: String = "",
    val text: String = "",
    val due: String = "",
    val start: String = "",
    val minutes: String = "60",
    val from: String = "18:00",
    val until: String = "22:00",
    val slides: Boolean = false,
    val taskId: String? = null,
    val blockId: String? = null,
    val materialId: String? = null,
    val mastery: String = "80",
    val exam: StudyExam? = null,
    val exportIds: Set<String>? = null,
    val exportWarning: String? = null
) {
    val valid: Boolean get() = when (action) {
        StudyAction.FILE -> validWeek
        StudyAction.NOTE -> validWeek && title.isNotBlank() && text.isNotBlank()
        StudyAction.ASSIGNMENT -> validWeek && title.isNotBlank() && dateTime(due) != null
        StudyAction.REVIEW -> validWeek && title.isNotBlank() && (minutes.toIntOrNull() ?: 0) in 1..1440 &&
            (due.isBlank() || dateTime(due) != null) && (start.isBlank() || dateTime(start) != null)
        StudyAction.PLAN -> runCatching { LocalTime.parse(until) > LocalTime.parse(from) }.getOrDefault(false)
        StudyAction.COMPLETE -> (mastery.toIntOrNull() ?: -1) in 0..100
        StudyAction.EXPORT -> exportIds == null || exportIds.isNotEmpty()
        StudyAction.RESTORE -> true
    }
    private val validWeek get() = (week.toIntOrNull() ?: 0) in 1..60
    fun dateTime(value: String): LocalDateTime? =
        runCatching { LocalDateTime.parse(value.trim().replace(' ', 'T')) }.getOrNull()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudyControls(course: StudyCourse, busy: Boolean, notice: String?, onSelect: (StudyAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
        Text(course.label, style = MaterialTheme.typography.bodySmall)
        if (busy) Text("正在处理，请稍候…")
        notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            listOf(StudyAction.FILE, StudyAction.NOTE, StudyAction.ASSIGNMENT, StudyAction.REVIEW,
                StudyAction.PLAN, StudyAction.RESTORE).forEach { action ->
                CampusTextButton(label = action.label, enabled = !busy, onClick = { onSelect(action) })
            }
        }
    }
}

@Composable
private fun StudyField(label: String, value: String, multiline: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(
        value, onValueChange = { change(it.take(if (multiline) 8192 else 128)) },
        label = { Text(label) }, singleLine = !multiline, modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun StudyDialog(
    initial: StudyForm,
    course: StudyCourse,
    materials: List<CourseMaterialCardUi>,
    onDismiss: () -> Unit,
    onConfirm: (StudyForm) -> Unit
) {
    var form by remember(initial) { mutableStateOf(initial) }
    val action = form.action
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(action.label) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(course.association.courseName + " · " + course.label, style = MaterialTheme.typography.bodySmall)
                if (action in listOf(StudyAction.FILE, StudyAction.NOTE, StudyAction.ASSIGNMENT, StudyAction.REVIEW)) {
                    StudyField("教学周（1 至 60）", form.week) { form = form.copy(week = it) }
                }
                if (action in listOf(StudyAction.NOTE, StudyAction.ASSIGNMENT, StudyAction.REVIEW)) {
                    StudyField("标题", form.title) { form = form.copy(title = it) }
                }
                when (action) {
                    StudyAction.FILE -> {
                        Text("选择 PDF、照片、纯文本或演示文稿，单份不超过 16 MiB。识别结果核对后才参与检索。PPT 和 PPTX 只归档原件并检索标题。")
                        XPeachFilterPill(label = "作为课件归档", selected = form.slides, onClick = { form = form.copy(slides = !form.slides) })
                    }
                    StudyAction.NOTE, StudyAction.ASSIGNMENT -> {
                        StudyField(if (action == StudyAction.NOTE) "正文" else "作业要求（可选）", form.text, true) {
                            form = form.copy(text = it)
                        }
                        if (action == StudyAction.ASSIGNMENT) {
                            Text("按校区时间填写，例如 2027-03-15 20:00。保存后加入日程。")
                            StudyField("作业截止时间", form.due) { form = form.copy(due = it) }
                        }
                    }
                    StudyAction.REVIEW -> {
                        StudyField("预计总分钟数", form.minutes) { form = form.copy(minutes = it) }
                        Text("按校区时间填写，例如 2027-03-15 20:00。留空可稍后自动安排。")
                        StudyField("手动开始时间（可选）", form.start) { form = form.copy(start = it) }
                        StudyField("截止时间（可选）", form.due) { form = form.copy(due = it) }
                        if (materials.isNotEmpty()) Text("关联资料（可选）")
                        materials.forEach { item ->
                            XPeachFilterPill(label = "第 ${item.teachingWeek} 周 · ${item.title}",
                                selected = form.materialId == item.id, onClick = {
                                    form = form.copy(materialId = item.id.takeUnless { it == form.materialId })
                                })
                        }
                    }
                    StudyAction.PLAN -> {
                        Text(if (form.taskId == null) "安排本课全部待做任务，包括未显示的教学周。" else "只调整选中的任务。")
                        Text("未来七天内避开课表、考试和个人日程。替换未来时段，保留已完成和漏做记录。")
                        StudyField("每天可用时间从", form.from) { form = form.copy(from = it) }
                        StudyField("到（同一天）", form.until) { form = form.copy(until = it) }
                        if (course.ambiguous) Text("存在同名教学班，请核对考试归属。")
                        if (course.exams.isEmpty()) Text("未找到可关联的未来考试，按任务截止和可用时间安排。")
                        else {
                            XPeachFilterPill(label = "不关联考试", selected = form.exam == null, onClick = { form = form.copy(exam = null) })
                            course.exams.forEach { exam ->
                                XPeachFilterPill(label = exam.label, selected = form.exam == exam, onClick = { form = form.copy(exam = exam) })
                            }
                        }
                    }
                    StudyAction.COMPLETE -> {
                        Text(if (form.blockId == null) "完成整项后将移除未开始的复习时段。" else "完成这次复习，下次重排会参考新的掌握度。")
                        StudyField("掌握度（0 至 100）", form.mastery) { form = form.copy(mastery = it) }
                    }
                    StudyAction.EXPORT -> {
                        Text("导出原件、识别文字、作业和档案标识，不含复习记录。资料包未加密，请保存在可信位置。")
                        Text("每包最多 250 份，原件和识别内容合计不超过 48 MiB，清单不超过 1 MiB。")
                        form.exportWarning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        val ids = form.exportIds
                        XPeachFilterPill(label = "本课本学期全部资料", selected = ids == null,
                            onClick = { form = form.copy(exportIds = null, exportWarning = null) })
                        XPeachFilterPill(label = "分批选择", selected = ids != null,
                            onClick = { form = form.copy(exportIds = ids.orEmpty(), exportWarning = null) })
                        if (ids != null) {
                            Text("从当前教学周筛选结果中选择，已选 ${ids.size} 份。每批请保存为不同文件。")
                            if (materials.isEmpty()) Text("当前筛选没有资料，请返回切换教学周。")
                            materials.forEach { item ->
                                XPeachFilterPill(
                                    label = "第 ${item.teachingWeek} 周 · ${item.title} · ${item.fileLabel}",
                                    selected = item.id in ids,
                                    onClick = {
                                        val selected = if (item.id in ids) ids - item.id else ids + item.id
                                        form = form.copy(exportIds = selected, exportWarning = null)
                                    }
                                )
                            }
                        }
                    }
                    StudyAction.RESTORE -> Text("请仅选择可信的课程资料包。每包最多 250 份，原件和识别内容合计不超过 48 MiB，清单不超过 1 MiB。下一步核对来源后再迁入。")
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(label = when (action) {
                StudyAction.FILE, StudyAction.RESTORE -> "选择文件"
                StudyAction.EXPORT -> "核对大小并选择保存位置"
                StudyAction.PLAN -> "确认安排"
                else -> "保存"
            }, enabled = form.valid, onClick = { onConfirm(form) })
        },
        dismissButton = { CampusTextButton(label = "取消", onClick = onDismiss) }
    )
}

@Composable
internal fun LocalCourseDialog(onDismiss: () -> Unit, onCreate: (StudyCourse) -> Unit) {
    var name by remember { mutableStateOf("") }
    var term by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建本地课程") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                Text("可直接写笔记或迁入资料包。首次保存资料或任务后，课程会出现在本机列表里。")
                StudyField("课程名", name) { name = it }
                StudyField("学期（可选）", term) { term = it }
                StudyField("课程代码（可选）", code) { code = it }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = "进入课程空间",
                enabled = name.isNotBlank() && (name + term + code).none(Char::isISOControl),
                onClick = {
                    val course = CourseAssociation(
                        "local-course-" + UUID.randomUUID(), name.trim(), code.trim().ifBlank { null },
                        term.trim().ifBlank { null }, teachingWeek = 1
                    )
                    val label = listOfNotNull(course.termId ?: "本地课程", course.courseCode,
                        "课程标识 " + course.courseId.takeLast(8)).joinToString(" · ")
                    onCreate(StudyCourse(course, label, emptyList(), false))
                }
            )
        },
        dismissButton = { CampusTextButton(label = "取消", onClick = onDismiss) }
    )
}
