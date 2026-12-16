package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.knowledge.StudyPoint

private enum class GuideView(val label: String) {
    GRAPH("知识关系"), QUIZ("填空自测"), MISTAKES("错题"), WEAK("薄弱点")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudyGuideDialog(
    points: List<StudyPoint>,
    busy: Boolean,
    notice: String?,
    onDismiss: () -> Unit,
    onOpen: (StudyPoint) -> Unit,
    onAnswer: (StudyPoint, String) -> Unit,
    onSchedule: (String) -> Unit
) {
    var mode by remember { mutableStateOf(GuideView.GRAPH) }
    var focus by remember { mutableStateOf<String?>(null) }
    var questionId by remember { mutableStateOf<String?>(null) }
    var before by remember { mutableStateOf(0) }
    val question = points.find { it.taskId == questionId }
    val visible = remember(mode, focus, points) {
        when (mode) {
            GuideView.GRAPH -> points.filter { focus == null || it.concept == focus || it.prerequisite == focus }
            GuideView.QUIZ -> points
            GuideView.MISTAKES -> points.filter { (it.progress?.mistakes ?: 0) > 0 }
            GuideView.WEAK -> points.filter { (it.mastery ?: 100) < 60 }
        }
    }
    val quiz = mode == GuideView.QUIZ && points.isNotEmpty()
    fun ask(item: StudyPoint) {
        before = item.progress?.attempts ?: 0
        questionId = item.taskId
        mode = GuideView.QUIZ
    }
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("知识关系与自测") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    GuideView.entries.forEach { view ->
                        XPeachFilterPill(label = view.label, selected = view == mode, onClick = {
                            if (view == GuideView.QUIZ && points.isNotEmpty()) ask(points.first())
                            else mode = view
                            focus = null
                        })
                    }
                }
                if (busy) Text("正在保存…") else if (notice != null) Text(notice)
                key(mode, focus, questionId) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = TouchTargetTokens.StateCardMaxWidth),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        when {
                            points.isEmpty() -> item { Text("没有可出题的文字。请先写笔记或核对资料的识别结果，也可以切换教学周。") }
                            quiz && question != null -> item {
                                var answer by remember { mutableStateOf("") }
                                val progress = question.progress
                                val submitted = progress != null && progress.attempts > before
                                Text("按资料原文填空。提交后会将本题和掌握度记入复习计划。")
                                Text(question.prompt, style = MaterialTheme.typography.titleMedium)
                                if (submitted) {
                                    Text(if (progress?.lastCorrect == true) "回答正确" else "与原文不符，已加入错题。")
                                    Text("原文用词 · " + question.concept)
                                    Text("掌握度 ${question.mastery}%")
                                    CampusTextButton(label = "回看原文", onClick = { onOpen(question) })
                                    CampusTextButton(label = "按本次表现调整复习", onClick = { onSchedule(question.taskId) })
                                    CampusTextButton(label = "下一题", onClick = {
                                        answer = ""
                                        ask(points[(points.indexOf(question) + 1) % points.size])
                                    })
                                } else {
                                    OutlinedTextField(value = answer, onValueChange = { answer = it.take(128) },
                                        label = { Text("填入缺少的词") }, singleLine = true)
                                    CampusTextButton(label = "提交并记录", enabled = !busy && answer.isNotBlank(),
                                        onClick = { onAnswer(question, answer) })
                                }
                            }
                            visible.isEmpty() -> item { Text("暂无相关记录。完成自测后可回看错题和掌握度低于 60% 的知识点。") }
                            else -> {
                                item {
                                    Text("本机按已确认文字提取。箭头从先修知识指向后续知识，仅供复习参考，请核对原文。")
                                    if (focus != null) CampusTextButton(label = "查看全部关系", onClick = { focus = null })
                                }
                                items(visible) { point ->
                                    XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                        Column {
                                            FlowRow {
                                                point.prerequisite?.let { previous ->
                                                    CampusTextButton(label = "$previous →", onClick = { focus = previous })
                                                }
                                                CampusTextButton(label = point.concept, onClick = { focus = point.concept })
                                            }
                                            point.progress?.let {
                                                Text("答错 ${it.mistakes} / ${it.attempts} 次 · 掌握度 ${point.mastery}%")
                                            }
                                            Text(point.source.title, style = MaterialTheme.typography.bodySmall)
                                            FlowRow {
                                                CampusTextButton(label = "第 ${point.line.pageIndex + 1} 页 第 ${point.line.lineIndex + 1} 行",
                                                    onClick = { onOpen(point) })
                                                CampusTextButton(label = "自测", onClick = { ask(point) })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { CampusTextButton(label = "返回课程", onClick = onDismiss) }
    )
}
