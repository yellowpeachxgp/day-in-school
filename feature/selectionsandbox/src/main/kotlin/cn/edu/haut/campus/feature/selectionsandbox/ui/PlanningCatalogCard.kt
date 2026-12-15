package cn.edu.haut.campus.feature.selectionsandbox.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.OpenLocalTableButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.selectionsandbox.LocalSandboxCandidates
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiAction
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState

@Composable
internal fun PlanningCatalogCard(state: CourseSandboxUiState, onAction: (CourseSandboxUiAction) -> Unit) {
    val catalog = state.catalog ?: return
    val constraints = state.constraints
    val editor = state.localCandidates
    val enabled = !state.working && editor?.hasChanges != true
    var query by remember(state.termLabel) { mutableStateOf("") }
    var form by remember(state.termLabel) { mutableStateOf<List<String>?>(null) }
    var message by remember(state.termLabel, editor?.appliedText) { mutableStateOf("") }
    var showGaps by remember { mutableStateOf(false) }
    fun start(name: String = "", code: String = "") {
        form = LocalSandboxCandidates.headings.indices.map { when (it) { 0 -> name; 7 -> code; else -> "" } }
        message = ""
    }
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text("从毕业缺口选课", style = MaterialTheme.typography.titleMedium)
            Text(catalog.requirements)
            if (catalog.pending.isNotEmpty()) {
                CampusTextButton(if (showGaps) "收起缺口" else "查看可补课程（" + catalog.pending.size + "）",
                    onClick = { showGaps = !showGaps })
                if (showGaps) catalog.pending.forEach { pending ->
                    Text(pending.name + " · " + pending.evidence)
                    if (pending.matches.isEmpty() && editor != null) {
                        CampusTextButton("补录「" + pending.name + "」教学班",
                            onClick = { start(pending.name, pending.code) }, enabled = !state.working)
                    }
                    pending.matches.forEach { id ->
                        val choice = catalog.courses.first { it.id == id }
                        CampusTextButton((if (id in constraints.required) "取消必选 " else "加入必选 ") + choice.name,
                            onClick = { onAction(CourseSandboxUiAction.ToggleRequired(id)) }, enabled = enabled)
                    }
                }
            }
            Text(catalog.source, style = MaterialTheme.typography.titleSmall)
            catalog.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (editor != null) {
                Text("文件首行依次包含课程名、教学班、学分、星期、起节、止节、周次，可另加课程号、教室、容量、已选、先修课。导入后先核对再保存。")
                OpenLocalTableButton { raw ->
                    try {
                        val imported = LocalSandboxCandidates.fromSheet(raw)
                        onAction(CourseSandboxUiAction.LocalCandidatesChanged(imported))
                        message = "已读入 " + imported.lines().size + " 行，保存后替换本学期的本地目录"
                    } catch (e: IllegalArgumentException) {
                        message = e.message ?: "表格格式不正确"
                    }
                }
                CampusTextButton(if (form == null) "手填教学班" else "关闭手填", onClick = {
                    if (form == null) start() else form = null
                })
                form?.let { values ->
                    Text("前七项必填。相同课程号、同一个班的不同时间分别添加。先修课用分号分隔。")
                    LocalSandboxCandidates.headings.forEachIndexed { index, label ->
                        OutlinedTextField(values[index], { input ->
                            form = values.toMutableList().apply { this[index] = input }
                        }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
                    }
                    CampusTextButton("添加课次到待保存目录", onClick = {
                        try {
                            require(values.take(7).all { it.isNotBlank() }) { "请补齐前七项" }
                            val line = LocalSandboxCandidates.format(values)
                            val updated = listOf(editor.text.trimEnd(), line).filter { it.isNotEmpty() }.joinToString("\n")
                            require(updated.length <= LocalSandboxCandidates.MAX_LENGTH) { "候选目录已达上限" }
                            onAction(CourseSandboxUiAction.LocalCandidatesChanged(updated))
                            form = null
                            message = "课次已添加，请在下方保存后求解"
                        } catch (e: IllegalArgumentException) {
                            message = e.message.orEmpty()
                        }
                    }, enabled = !state.working)
                }
                if (message.isNotBlank() && (editor.hasChanges || !message.startsWith("已读入"))) Text(message)
                if (editor.hasChanges) CampusTextButton("撤销未保存的目录修改", onClick = {
                    onAction(CourseSandboxUiAction.LocalCandidatesChanged(editor.appliedText))
                    message = ""
                })
            }
            if (catalog.draft.isNotEmpty()) {
                Text("当前选课草稿 · " + catalog.draft.joinToString("、"))
                CampusTextButton(if (constraints.useDraft) "本次放开草稿锁定" else "重新锁定草稿",
                    onClick = { onAction(CourseSandboxUiAction.ToggleDraft) }, enabled = enabled)
            }
            if (catalog.courses.isNotEmpty()) {
                Text("必选是硬条件。其他课程参与组合，优先显示能补缺口的课程。")
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                    label = { Text("查找课名、课程号或教学班") }, singleLine = true)
                val visible = catalog.courses.filter { course ->
                    course.name.contains(query, true) || course.detail.contains(query, true) ||
                        course.classes.any { it.summary.contains(query, true) }
                }
                if (visible.isEmpty()) Text("没有匹配的教学班，请修改关键词")
                visible.forEach { course ->
                    key(course.id) {
                        Text(course.name + " · " + course.detail, style = MaterialTheme.typography.titleSmall)
                        CampusTextButton(if (course.id in constraints.required) "已必选，点击放宽" else "设为必选",
                            onClick = { onAction(CourseSandboxUiAction.ToggleRequired(course.id)) }, enabled = enabled)
                        course.classes.forEach { section ->
                            Text(section.summary)
                            if (!section.full) {
                                val blocked = (course.id to section.id) in constraints.manualFull
                                CampusTextButton(if (blocked) "恢复本班参与计算" else "本次标记满员，寻找替补",
                                    onClick = { onAction(CourseSandboxUiAction.ToggleFull(course.id, section.id)) },
                                    enabled = enabled)
                            }
                        }
                    }
                }
                Text("通勤按校内步行路网估算，另留 10 分钟。无法定位时请核对地点后决定是否允许未知通勤。")
                CampusTextButton(if (constraints.keepFridayAfternoonFree) "已留空周五下午，点击放宽" else "周五 12 至 18 时必须留空",
                    onClick = { onAction(CourseSandboxUiAction.ToggleFriday) }, enabled = enabled)
                CampusTextButton(if (constraints.preferLunchBreak) "已优先保留午餐时间，点击取消" else "尽量避开午餐时段（11:45 至 13:30）",
                    onClick = { onAction(CourseSandboxUiAction.ToggleLunch) }, enabled = enabled)
                if (constraints.manualFull.isNotEmpty()) {
                    Text("本次排除 " + constraints.manualFull.size + " 个班。可用下方已保存方案重算，尽量保留其他班次。")
                }
            }
        }
    }
}
