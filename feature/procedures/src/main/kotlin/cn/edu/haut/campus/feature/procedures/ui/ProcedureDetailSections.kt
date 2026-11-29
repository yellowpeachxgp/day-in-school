package cn.edu.haut.campus.feature.procedures.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.guide.GuideStepStatus
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackContactKind
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackKind
import cn.edu.haut.campus.feature.procedures.state.ProcedureItemUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureMaterialUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureQuestionUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureScheduleDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureStepUi
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun ProcedureDetail(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (item.definitionChanged) {
            ProcedureWarning(
                title = "流程定义已变化，旧进度已冻结",
                body = "为避免把旧答案、材料勾选或提醒套用到新 artifact，请先人工核对来源，再确认重新开始。"
            )
        }
        ProcedureFactSection(item)
        ProcedureBranchSection(item, busy, onAction)
        ProcedureMaterialsSection(item, busy, onAction)
        ProcedureStepsSection(item, busy, onAction)
        ProcedureContactsAndPlaceSection(item, onAction)
        ProcedureSourcesSection(item, onAction)
        ProcedureFeedbackAndDangerSection(item, busy, onAction)
    }
}

@Composable
private fun ProcedureFactSection(item: ProcedureItemUi) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("事项信息", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        item.officeHours?.let {
            Text("办公时间（来源原文）：" + it, style = MaterialTheme.typography.bodySmall)
        } ?: Text(
            "公开来源未给出可引用的办公时间；应用不会编造。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            "办理条件与适用范围以下来源为准；当前条目为 " + verificationLabel(item.verificationLevel) + " 草稿。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (item.freshness == DataPackFreshness.REVIEW_DUE) {
            ProcedureWarning(
                title = "来源已超过复核截止日期",
                body = "该条目必须重新核验后才能视为有效；在此之前所有材料、地点和联系方式都只作历史线索。"
            )
        } else {
            Text(
                "来源链接未做实时可访问性检测；若发现失效，请使用底部反馈草稿标记。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProcedureBranchSection(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("条件分支", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (item.questions.isEmpty()) {
            Text("该事项没有声明分支问题，按顺序步骤执行。", style = MaterialTheme.typography.bodySmall)
        } else {
            if (!item.tracked) {
                Text(
                    "加入个人清单后才能保存回答；未回答时路径会在分支处停止，不会猜测后续步骤。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item.questions.forEach { question ->
                QuestionCard(question, item.id, item.tracked && !item.definitionChanged, busy) { action ->
                    onAction(action)
                }
            }
        }
    }
}

@Composable
private fun QuestionCard(
    question: ProcedureQuestionUi,
    itemId: String,
    interactive: Boolean,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(question.question, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        val answeredLabel = question.options.firstOrNull { it.value == question.answeredValue }?.label
        if (answeredLabel != null) {
            Text("已回答：" + answeredLabel, style = MaterialTheme.typography.bodySmall)
            TextButton(
                enabled = interactive && !busy,
                onClick = {
                    onAction(ProceduresUiAction.ClearAnswerFrom(itemId, question.id))
                }
            ) { Text("重新回答") }
        }
        if (question.actionable) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                question.options.forEach { option ->
                    Button(
                        enabled = interactive && !busy,
                        onClick = {
                            onAction(ProceduresUiAction.Answer(itemId, question.id, option.value))
                        }
                    ) { Text(option.label) }
                }
            }
        } else if (answeredLabel == null) {
            Text(
                if (interactive) "按流程触发顺序到达后可回答。" else "加入个人清单后可回答。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProcedureMaterialsSection(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            "个人材料清单 " + item.completedRequiredMaterialCount + "/" + item.requiredMaterialCount,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        if (item.materials.isEmpty()) {
            Text("公开来源未列出材料；应用不会编造材料要求。", style = MaterialTheme.typography.bodySmall)
        } else {
            item.materials.forEach { material ->
                MaterialRow(
                    material = material,
                    itemId = item.id,
                    zone = item.zone,
                    enabled = item.tracked && !item.definitionChanged && !busy && !material.awaitingBranch,
                    onAction = onAction
                )
            }
        }
    }
}

@Composable
private fun MaterialRow(
    material: ProcedureMaterialUi,
    itemId: String,
    zone: ZoneId,
    enabled: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    var editing by remember(itemId, material.index, material.userNote) { mutableStateOf(false) }
    var draft by remember(itemId, material.index, material.userNote) { mutableStateOf(material.userNote.orEmpty()) }
    Row(verticalAlignment = Alignment.Top) {
        Checkbox(
            checked = material.completed,
            enabled = enabled,
            onCheckedChange = { checked ->
                onAction(ProceduresUiAction.SetMaterialCompleted(itemId, material.index, checked))
            }
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val requirement = when {
                material.awaitingBranch -> "按分支确认"
                material.required -> "必需"
                else -> "可选"
            }
            Text(material.name + "（" + requirement + "）", style = MaterialTheme.typography.bodyMedium)
            val evidence = buildList {
                material.validDays?.let { add("来源写明有效期 " + it + " 天") }
                material.sourceNote?.let(::add)
                material.completedAt?.let { add("已于 " + INSTANT_DISPLAY.withZone(zone).format(it) + " 勾选") }
            }.joinToString(" · ")
            if (evidence.isNotEmpty()) {
                Text(evidence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            material.userNote?.let {
                Text("我的备注：" + it, style = MaterialTheme.typography.bodySmall)
            }
            if (editing) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("材料备注（仅本机个人进度）") }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        enabled = enabled,
                        onClick = {
                            onAction(ProceduresUiAction.SetMaterialNote(itemId, material.index, draft))
                            editing = false
                        }
                    ) { Text("保存备注") }
                    TextButton(onClick = {
                        draft = material.userNote.orEmpty()
                        editing = false
                    }) { Text("取消") }
                }
            } else if (enabled) {
                TextButton(onClick = {
                    draft = material.userNote.orEmpty()
                    editing = true
                }) { Text(if (material.userNote == null) "添加备注" else "修改备注") }
            }
        }
    }
}

@Composable
private fun ProcedureStepsSection(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("个人步骤清单 " + item.completedCount + "/" + item.resolvedStepCount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (!item.pathComplete) {
            Text(
                "分支问题未答完，后续路径仍未知；下方只展示已确定步骤。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item.steps.forEach { step ->
            StepRow(step = step, item = item, busy = busy, onAction = onAction)
        }
        Text(
            "提醒只使用你显式登记的时间；数据包没有结构化 deadline 时不会自动伪造截止提醒。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StepRow(
    step: ProcedureStepUi,
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                when (step.status) {
                    GuideStepStatus.COMPLETED -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f)
                    GuideStepStatus.CURRENT -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    GuideStepStatus.UPCOMING -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                }
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(step.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            ProcedurePill(
                when (step.status) {
                    GuideStepStatus.COMPLETED -> "已完成"
                    GuideStepStatus.CURRENT -> "当前"
                    GuideStepStatus.UPCOMING -> "待办"
                },
                MaterialTheme.colorScheme.surface
            )
        }
        Text(step.instruction, style = MaterialTheme.typography.bodySmall)
        val meta = buildList {
            step.estimatedMinutes?.let { add("来源估计约 " + it + " 分钟") }
            step.mapTarget?.let { add("地点：" + it.label) }
            step.scheduledStartAt?.let {
                add("提醒 " + INSTANT_DISPLAY.withZone(item.zone).format(it) + (step.scheduledDurationMinutes?.let { minutes -> " · " + minutes + " 分钟" } ?: ""))
            }
        }.joinToString(" · ")
        if (meta.isNotEmpty()) {
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            step.mapTarget?.let { target ->
                TextButton(onClick = { onAction(ProceduresUiAction.OpenMap(target.placeRef)) }) { Text("地图") }
            }
            if (step.current && item.tracked && !item.definitionChanged) {
                TextButton(
                    enabled = !busy,
                    onClick = { onAction(ProceduresUiAction.CompleteCurrentStep(item.id, step.id)) }
                ) { Text("完成当前步骤") }
            }
            if (item.tracked && !item.definitionChanged) {
                TextButton(
                    enabled = !busy,
                    onClick = { onAction(ProceduresUiAction.OpenSchedule(item.id, step.id)) }
                ) { Text(if (step.scheduledStartAt == null) "登记提醒" else "改提醒") }
                if (step.scheduledStartAt != null) {
                    TextButton(
                        enabled = !busy,
                        onClick = { onAction(ProceduresUiAction.UnscheduleStep(item.id, step.id)) }
                    ) { Text("取消提醒") }
                }
            }
        }
    }
}

@Composable
private fun ProcedureContactsAndPlaceSection(
    item: ProcedureItemUi,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("办理地点与联系方式", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        item.itemMapTarget?.let { target ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(target.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onAction(ProceduresUiAction.OpenMap(target.placeRef)) }) { Text("打开地图") }
            }
        } ?: Text("公开来源未给出可映射的办理地点。", style = MaterialTheme.typography.bodySmall)
        if (item.contacts.isEmpty()) {
            Text("公开来源未列出联系方式。", style = MaterialTheme.typography.bodySmall)
        } else {
            item.contacts.forEach { contact ->
                Text(
                    contactKindLabel(contact.kind) + " · " + (contact.label?.let { it + "：" } ?: "") + contact.value,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun ProcedureSourcesSection(
    item: ProcedureItemUi,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("来源与版本", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "可信级别 " + verificationLabel(item.verificationLevel) +
                " · 核验 " + item.verifiedAt + " · 复核截止 " + item.reviewBy +
                " · 新鲜度 " + freshnessLabel(item.freshness) +
                " · 包版本 " + item.packVersion + " · artifact " + item.artifactSha256Short,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        item.sources.forEach { source ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAction(ProceduresUiAction.OpenSource(item.id, source.url)) }
            ) {
                Text(source.title + "（" + source.retrievedAt + " 获取）", style = MaterialTheme.typography.bodySmall)
                Text(source.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun ProcedureFeedbackAndDangerSection(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("反馈与进度管理", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onAction(ProceduresUiAction.OpenFeedback(item.id)) }) { Text("反馈数据问题") }
            if (item.tracked) {
                TextButton(
                    enabled = !busy,
                    onClick = { onAction(ProceduresUiAction.RequestRestart(item.id)) }
                ) { Text("重新开始") }
            }
        }
        Text(
            "反馈不会自动上传或创建 issue/PR；应用只生成带来源证据的纠错草稿，由你手动走贡献流程。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ProcedureScheduleDialog(
    draft: ProcedureScheduleDraft,
    onAction: (ProceduresUiAction) -> Unit
) {
    AlertDialog(
        onDismissRequest = { onAction(ProceduresUiAction.CloseSchedule) },
        title = { Text("登记步骤提醒") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(draft.stepTitle)
                Text(
                    "用于预约时间、提交期限或后续查询日期。只有这里显式登记的时间才会进入今天时间流。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draft.dateTimeInput,
                    onValueChange = { onAction(ProceduresUiAction.ScheduleDateTimeChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("时间（yyyy-MM-dd HH:mm）") },
                    placeholder = { Text("2026-12-01 14:30") }
                )
                OutlinedTextField(
                    value = draft.durationInput,
                    onValueChange = { onAction(ProceduresUiAction.ScheduleDurationChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("可选时长（分钟）") },
                    placeholder = { Text("留空使用数据包估计或不确定时间") }
                )
                draft.errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(ProceduresUiAction.SubmitSchedule) }) { Text("保存提醒") }
        },
        dismissButton = {
            TextButton(onClick = { onAction(ProceduresUiAction.CloseSchedule) }) { Text("取消") }
        }
    )
}

@Composable
internal fun ProcedureFeedbackDialog(
    draft: ProcedureFeedbackDraft,
    onAction: (ProceduresUiAction) -> Unit
) {
    AlertDialog(
        onDismissRequest = { onAction(ProceduresUiAction.CloseFeedback) },
        title = { Text("反馈数据问题") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(draft.itemTitle)
                Text(
                    "选择问题类型并写明观察。生成的草稿包含 artifact 与来源证据；不会自动上传。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProcedureFeedbackKind.entries.forEach { kind ->
                        FilterChip(
                            selected = draft.kind == kind,
                            onClick = { onAction(ProceduresUiAction.FeedbackKindSelected(kind)) },
                            label = { Text(kind.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.note,
                    onValueChange = { onAction(ProceduresUiAction.FeedbackNoteChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("你观察到的问题") },
                    placeholder = { Text("例如：窗口已搬到新的地点，电话无人接听，来源链接 404") }
                )
                draft.generatedText?.let { generated ->
                    Text("反馈草稿", style = MaterialTheme.typography.titleSmall)
                    SelectionContainer {
                        Text(
                            generated,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(8.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onAction(ProceduresUiAction.CopyFeedback) }) { Text("复制草稿") }
                        TextButton(onClick = { onAction(ProceduresUiAction.OpenContributionGuide) }) { Text("打开贡献指南") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(ProceduresUiAction.GenerateFeedback) }) { Text("生成草稿") }
        },
        dismissButton = {
            TextButton(onClick = { onAction(ProceduresUiAction.CloseFeedback) }) { Text("关闭") }
        }
    )
}

@Composable
internal fun ProcedureRestartDialog(
    onAction: (ProceduresUiAction) -> Unit
) {
    AlertDialog(
        onDismissRequest = { onAction(ProceduresUiAction.CancelRestart) },
        title = { Text("重新开始该事项？") },
        text = { Text("这会删除已保存的回答、步骤完成、材料勾选/备注与提醒，并创建空进度。该操作需要你的显式确认。") },
        confirmButton = {
            TextButton(onClick = { onAction(ProceduresUiAction.ConfirmRestart) }) { Text("确认重新开始") }
        },
        dismissButton = {
            TextButton(onClick = { onAction(ProceduresUiAction.CancelRestart) }) { Text("取消") }
        }
    )
}

@Composable
private fun ProcedureWarning(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.62f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
    }
}

@Composable
internal fun ProcedurePill(text: String, container: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(container)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

internal fun verificationLabel(level: VerificationLevel): String = when (level) {
    VerificationLevel.UNVERIFIED -> "未核验"
    VerificationLevel.SOURCE_CONFIRMED -> "来源已确认"
    VerificationLevel.MOCK_TESTED -> "模拟验证"
    VerificationLevel.DEVICE_TESTED -> "真机验证"
    VerificationLevel.SCHOOL_VERIFIED -> "学校验证"
    VerificationLevel.DISTRIBUTION_READY -> "可分发"
}

internal fun freshnessLabel(freshness: DataPackFreshness): String = when (freshness) {
    DataPackFreshness.CURRENT -> "复核期内"
    DataPackFreshness.REVIEW_DUE -> "待重新核验"
}

private fun contactKindLabel(kind: DataPackContactKind): String = when (kind) {
    DataPackContactKind.OFFICE -> "办公室"
    DataPackContactKind.PHONE -> "电话"
    DataPackContactKind.EMAIL -> "邮箱"
    DataPackContactKind.WEBSITE -> "网站"
}

private val INSTANT_DISPLAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
