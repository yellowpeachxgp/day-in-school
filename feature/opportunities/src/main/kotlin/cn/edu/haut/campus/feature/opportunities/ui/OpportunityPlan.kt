package cn.edu.haut.campus.feature.opportunities.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.opportunities.R
import cn.edu.haut.campus.feature.opportunities.state.EditorMode
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiAction
import cn.edu.haut.campus.feature.opportunities.state.OpportunityEditor
import cn.edu.haut.campus.feature.opportunities.state.OpportunityItemUi
import cn.edu.haut.campus.feature.opportunities.state.OpportunityMaterialUi
import cn.edu.haut.campus.feature.opportunities.state.formatTime
import java.time.OffsetDateTime

@Composable
internal fun OpportunityPlan(item: OpportunityItemUi, busy: Boolean, onAction: (OpportunitiesUiAction) -> Unit) {
    Text(stringResource(R.string.cis_opportunities_personal_hint), style = MaterialTheme.typography.bodySmall)
    item.tasks.sortedBy { it.at }.forEach { task ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                modifier = Modifier.semantics { contentDescription = task.title },
                checked = task.completed,
                enabled = !busy,
                onCheckedChange = { onAction(OpportunitiesUiAction.ToggleTask(item, task.id)) }
            )
            Column(Modifier.weight(1f)) {
                Text(task.title)
                if (task.at != null) Text(item.formatTime(task.at), style = MaterialTheme.typography.bodySmall)
                if (task.note.isNotBlank()) Text(task.note, style = MaterialTheme.typography.bodySmall)
            }
            CampusTextButton(
                label = stringResource(R.string.cis_opportunities_edit_step),
                enabled = !busy,
                onClick = { onAction(OpportunitiesUiAction.Edit(OpportunityEditor(item, EditorMode.TASK, task))) }
            )
        }
    }
    OpportunitiesAdaptiveActions { modifier ->
        CampusOutlinedButton(
            label = stringResource(R.string.cis_opportunities_add_step),
            enabled = !busy,
            onClick = { onAction(OpportunitiesUiAction.Edit(OpportunityEditor(item, EditorMode.TASK))) },
            modifier = modifier.testTag("opportunity_add_task")
        )
        CampusOutlinedButton(
            label = stringResource(R.string.cis_opportunities_plan),
            enabled = !busy,
            onClick = {
                val deadline = item.deadlineAt?.let { OffsetDateTime.parse(it).toInstant() }
                onAction(OpportunitiesUiAction.Edit(OpportunityEditor(item, EditorMode.PLAN, dateTime = item.formatTime(deadline))))
            },
            modifier = modifier.testTag("opportunity_plan")
        )
    }
}

@Composable
internal fun MaterialVersionActions(
    item: OpportunityItemUi,
    material: OpportunityMaterialUi,
    busy: Boolean,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    var showLibrary by remember(item.id, material.index) { mutableStateOf(false) }
    material.version?.let { Text(stringResource(R.string.cis_opportunities_my_version, it)) }
    OpportunitiesAdaptiveActions { modifier ->
        CampusTextButton(
            label = stringResource(R.string.cis_opportunities_record_version),
            enabled = !busy,
            modifier = modifier.testTag("opportunity_version_${material.index}"),
            onClick = {
                onAction(OpportunitiesUiAction.Edit(OpportunityEditor(item, EditorMode.MATERIAL, material = material)))
            }
        )
        if (material.reusable.isNotEmpty()) {
            CampusTextButton(
                label = stringResource(if (showLibrary) R.string.cis_opportunities_hide_versions
                    else R.string.cis_opportunities_choose_version),
                modifier = modifier,
                onClick = { showLibrary = !showLibrary }
            )
        }
        if (showLibrary) material.reusable.forEach { source ->
            CampusOutlinedButton(
                label = stringResource(R.string.cis_opportunities_reuse, source.name, source.version.version),
                enabled = !busy,
                modifier = modifier,
                onClick = {
                    onAction(OpportunitiesUiAction.Edit(OpportunityEditor(item, EditorMode.REUSE, material = material, reuse = source)))
                }
            )
        }
    }
}

@Composable
internal fun OpportunityEditorDialog(draft: OpportunityEditor, busy: Boolean, onAction: (OpportunitiesUiAction) -> Unit) {
    val title = when (draft.mode) {
        EditorMode.EVIDENCE -> R.string.cis_opportunities_evidence
        EditorMode.TASK -> R.string.cis_opportunities_task_title
        EditorMode.PLAN -> R.string.cis_opportunities_plan
        EditorMode.DELETE -> R.string.cis_opportunities_delete
        EditorMode.MATERIAL -> R.string.cis_opportunities_record_version
        EditorMode.REUSE -> R.string.cis_opportunities_confirm_reuse
        EditorMode.RECONFIRM -> R.string.cis_opportunities_reconfirm
    }
    fun edit(value: OpportunityEditor?) {
        if (!busy) onAction(OpportunitiesUiAction.Edit(value))
    }
    XPeachAlertDialog(
        onDismissRequest = { edit(null) },
        title = { Text(stringResource(title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(draft.item.title)
                draft.material?.let { Text(it.name) }
                when (draft.mode) {
                    EditorMode.EVIDENCE -> {
                        Text(draft.requirement?.text.orEmpty())
                        Text(stringResource(R.string.cis_opportunities_evidence_hint))
                        OutlinedTextField(
                            value = draft.note,
                            onValueChange = { edit(draft.copy(note = it.take(500))) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.cis_opportunities_evidence)) }
                        )
                    }
                    EditorMode.RECONFIRM -> Text(stringResource(R.string.cis_opportunities_reconfirm_hint))
                    EditorMode.DELETE -> Text(stringResource(R.string.cis_opportunities_delete_hint, draft.title))
                    EditorMode.REUSE -> draft.reuse?.let { source ->
                        Text(stringResource(R.string.cis_opportunities_reuse_hint, source.title, source.version.version, source.name))
                        Text(source.expiresAt?.let {
                            stringResource(R.string.cis_opportunities_material_expires_at_format, draft.item.formatTime(it))
                        } ?: stringResource(R.string.cis_opportunities_expiry_unknown))
                    }
                    else -> {
                        if (draft.mode == EditorMode.PLAN) {
                            Text(stringResource(R.string.cis_opportunities_plan_hint))
                            OutlinedTextField(
                                value = draft.interval,
                                onValueChange = { edit(draft.copy(interval = it.take(3))) },
                                label = { Text(stringResource(R.string.cis_opportunities_interval)) },
                                singleLine = true
                            )
                        } else {
                            val material = draft.mode == EditorMode.MATERIAL
                            OutlinedTextField(
                                value = draft.title,
                                onValueChange = { edit(draft.copy(title = it.take(if (material) 80 else 100))) },
                                modifier = Modifier.fillMaxWidth().testTag("opportunity_editor_title"),
                                label = {
                                    Text(stringResource(if (material) R.string.cis_opportunities_version
                                        else R.string.cis_opportunities_step_name))
                                },
                                singleLine = true
                            )
                        }
                        if (draft.mode == EditorMode.TASK) {
                            Text(stringResource(R.string.cis_opportunities_step_hint))
                            OutlinedTextField(
                                value = draft.note,
                                onValueChange = { edit(draft.copy(note = it.take(500))) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.cis_opportunities_task_note)) }
                            )
                        }
                        val timeLabel = when (draft.mode) {
                            EditorMode.PLAN -> R.string.cis_opportunities_plan_target
                            EditorMode.MATERIAL -> R.string.cis_opportunities_valid_until
                            else -> R.string.cis_opportunities_task_time
                        }
                        OutlinedTextField(
                            value = draft.dateTime,
                            onValueChange = { edit(draft.copy(dateTime = it.take(20))) },
                            modifier = Modifier.fillMaxWidth().testTag("opportunity_editor_time"),
                            label = { Text(stringResource(timeLabel)) },
                            singleLine = true
                        )
                        Text(stringResource(R.string.cis_opportunities_time_format, draft.item.zone.id),
                            style = MaterialTheme.typography.bodySmall)
                        if (draft.mode == EditorMode.PLAN) {
                            draft.previewPlan().forEach { (name, at) -> Text(draft.item.formatTime(at) + " · " + name) }
                        }
                        if (draft.task != null) {
                            CampusTextButton(
                                label = stringResource(R.string.cis_opportunities_delete),
                                onClick = { edit(draft.copy(mode = EditorMode.DELETE)) }
                            )
                        }
                    }
                }
                draft.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(if (draft.mode == EditorMode.DELETE) R.string.cis_opportunities_delete
                    else R.string.cis_opportunities_save),
                onClick = { onAction(OpportunitiesUiAction.SaveEditor) },
                enabled = !busy,
                modifier = Modifier.testTag("opportunity_save_editor")
            )
        },
        dismissButton = {
            CampusTextButton(label = stringResource(R.string.cis_opportunities_action_cancel), onClick = { edit(null) })
        }
    )
}
