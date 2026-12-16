package cn.edu.haut.campus.feature.degree.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import cn.edu.haut.campus.core.designsystem.components.OpenLocalTableButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.plan.PlanningSheets
import cn.edu.haut.campus.core.plan.TrainingPlan
import cn.edu.haut.campus.core.plan.TrainingPlanCodec
import cn.edu.haut.campus.feature.degree.state.DegreeUiAction
import cn.edu.haut.campus.feature.degree.state.DegreeUiState

@Composable
internal fun ImportDialog(state: DegreeUiState, onAction: (DegreeUiAction) -> Unit) {
    var text by remember { mutableStateOf(state.importText) }
    var major by remember { mutableStateOf("") }
    var cohort by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("") }
    var hand by remember { mutableStateOf(false) }
    var fields by remember { mutableStateOf(PlanningSheets.headings.map { "" }) }
    var columns by remember { mutableStateOf<List<Int>?>(null) }
    var preview by remember { mutableStateOf<TrainingPlan?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val legacy = text.trimStart().startsWith("{")
    val table = remember(text) { runCatching { PlanningSheets.rows(text) } }
    fun replaceText(value: String) {
        text = value
        columns = null
        preview = null
        error = null
    }
    fun checkPlan() {
        try {
            require(!hand || fields.all { it.isBlank() }) { "请先将填写的课程添加到表格" }
            preview = if (legacy) {
                TrainingPlanCodec.fromJson(text.trim())
            } else {
                val rows = table.getOrThrow()
                val mapping = columns ?: PlanningSheets.mapping(rows.first())
                PlanningSheets.preview(rows, mapping, major, cohort, version)
            }
            error = null
        } catch (e: IllegalArgumentException) {
            error = e.message ?: "无法识别表格，请核对列名和内容"
            preview = null
        }
    }
    XPeachAlertDialog(
        onDismissRequest = { if (!state.busy) onAction(DegreeUiAction.CloseImportDialog) },
        title = { Text("导入培养方案") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                Text("按要求组填写最低学分，同一组多门课只计算一次。首行是列名，每行一门课。")
                if (!legacy) {
                    PlanField("专业", major) { major = it; preview = null }
                    PlanField("入学年份", cohort) { cohort = it; preview = null }
                    PlanField("方案版本", version) { version = it; preview = null }
                }
                OpenLocalTableButton { replaceText(it); hand = false }
                CampusTextButton(label = if (hand) "收起手填" else "手填课程", onClick = {
                    hand = !hand
                    preview = null
                })
                if (hand) {
                    Text("类别可填必修、选修、实践、通识。开课季填春季、秋季或春秋。先修课用分号分隔，替代或原课程可填「课程号:课程名」。")
                    PlanningSheets.headings.forEachIndexed { i, name ->
                        PlanField(name + if (i in listOf(0, 1, 2, 4)) "（必填）" else "", fields[i]) { newValue ->
                            fields = fields.toMutableList().also { it[i] = newValue }
                            preview = null
                        }
                    }
                    CampusTextButton("添加到表格", onClick = {
                        val header = PlanningSheets.headings.joinToString(",")
                        if (text.isNotBlank() && text.lineSequence().first() != header) {
                            error = "手填需要使用默认列序，请先单独导入原表格"
                        } else {
                            replaceText(text.ifBlank { header }.trimEnd() + "\n" + fields.joinToString(",") { PlanningSheets.quoted(it) })
                            fields = fields.map { "" }
                        }
                    })
                }
                OutlinedTextField(
                    value = text, onValueChange = ::replaceText, modifier = Modifier.fillMaxWidth(),
                    label = { Text("粘贴或修改表格，也可粘贴旧版方案") }, minLines = 3, maxLines = 7,
                    placeholder = { Text(PlanningSheets.headings.joinToString(",")) }
                )
                val header = table.getOrNull()?.firstOrNull()
                if (header != null && !legacy) {
                    val mapped = columns ?: PlanningSheets.mapping(header)
                    Text("核对对应列，点击切换。课程号和教学安排等可不选。")
                    PlanningSheets.headings.forEachIndexed { i, name ->
                        val position = mapped[i]
                        CampusTextButton(
                            label = name + "  →  " + (header.getOrNull(position)?.let { "第 " + (position + 1) + " 列 " + it.take(22) } ?: "未选"),
                            onClick = {
                                columns = mapped.toMutableList().also { it[i] = if (position == header.lastIndex) -1 else position + 1 }
                                preview = null
                            }
                        )
                    }
                }
                preview?.let { plan ->
                    Text("核对后再保存 · " + plan.title + " · " + plan.version, style = MaterialTheme.typography.titleMedium)
                    plan.allGroups().forEach { group ->
                        Text(group.title + " · " + group.kind.label + " · 需 " + group.requiredCredits.toPlainString() +
                            " 学分\n" + group.courses.joinToString("、") { it.name })
                    }
                    Text("替代 " + plan.substitutions.size + " 条，改名 " + plan.renames.size + " 条。首次导入会激活，已有方案需手动切换。")
                }
                (error ?: state.importError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = if (state.busy) "正在保存" else if (preview == null) "预览核对" else "确认导入",
                onClick = {
                    val checked = preview
                    if (checked == null) checkPlan() else {
                        onAction(DegreeUiAction.ImportTextChanged(TrainingPlanCodec.toCanonicalText(checked)))
                        onAction(DegreeUiAction.SubmitImport)
                    }
                }, enabled = !state.busy
            )
        },
        dismissButton = { CampusTextButton("取消", onClick = { if (!state.busy) onAction(DegreeUiAction.CloseImportDialog) }) }
    )
}

@Composable
private fun PlanField(label: String, value: String, update: (String) -> Unit) {
    OutlinedTextField(value, update, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
}
