package cn.edu.haut.campus.feature.inbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.inbox.StudyBucket
import cn.edu.haut.campus.core.inbox.StudyTask
import cn.edu.haut.campus.core.inbox.StudyTextSource
import cn.edu.haut.campus.core.inbox.android.StudyBoard
import cn.edu.haut.campus.core.inbox.android.StudyRecord
import cn.edu.haut.campus.feature.inbox.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

internal sealed interface StudyAction {
    data object Refresh : StudyAction
    data object Settings : StudyAction
    data class Confirm(val expected: List<StudyRecord>, val text: String) : StudyAction
    data class Remove(val expected: List<StudyRecord>, val revision: UUID) : StudyAction
    data class Clear(val expected: List<StudyRecord>) : StudyAction
    data class Remind(val revision: UUID, val minutes: Int?) : StudyAction
}

private val timestamp = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
private fun Instant.display(zone: ZoneId): String = timestamp.format(atZone(zone))

private fun StudyTask.toEditor(zone: ZoneId): String = buildString {
    appendLine("课程：$course")
    if (assignment != null) appendLine("作业：$assignment")
    appendLine("状态：${status.label}")
    if (assignment == null) appendLine("进度：" + (progress?.let { "$it%" } ?: ""))
    append("截止：" + deadline?.display(zone).orEmpty())
}

@Composable
internal fun StudyScreen(
    board: StudyBoard?,
    busy: Boolean,
    message: Int?,
    zone: ZoneId,
    now: Instant,
    editor: String?,
    onEdit: (String?) -> Unit,
    preview: (String) -> List<StudyTask>,
    onAction: (StudyAction) -> Unit,
    onBack: () -> Unit
) {
    val back: () -> Unit = { if (editor == null) onBack() else onEdit(null) }
    BackHandler(onBack = back)
    Surface(modifier = Modifier.fillMaxSize(), color = XPeachTheme.pageContainerBackground) {
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            XPeachTopBar(
                title = stringResource(if (editor == null) R.string.study_title else R.string.study_import),
                subtitle = stringResource(R.string.study_subtitle, zone.id),
                navigationIcon = {
                    InboxBackIconButton(stringResource(R.string.cis_inbox_nav_back), back, "study_back")
                }
            )
            if (busy || message != null) {
                Text(
                    text = stringResource(message ?: R.string.study_busy),
                    modifier = Modifier.padding(horizontal = SpacingTokens.PageHorizontal)
                )
            }
            if (board == null) {
                if (!busy) CampusOutlinedButton(stringResource(R.string.study_reload), { onAction(StudyAction.Refresh) })
            } else if (editor != null) {
                StudyEditor(editor, board, zone, now, busy, { onEdit(it) }, preview, onAction)
            } else {
                StudyList(board, zone, now, busy, { onEdit(it) }, onAction)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyList(
    board: StudyBoard,
    zone: ZoneId,
    now: Instant,
    busy: Boolean,
    onEdit: (String) -> Unit,
    onAction: (StudyAction) -> Unit
) {
    var removal by remember(board.records) { mutableStateOf<StudyAction?>(null) }
    removal?.let { action ->
        val clear = action is StudyAction.Clear
        XPeachAlertDialog(
            onDismissRequest = { removal = null },
            title = { Text(stringResource(if (clear) R.string.study_clear else R.string.study_remove)) },
            text = { Text(stringResource(if (clear) R.string.study_clear_prompt else R.string.study_remove_prompt)) },
            confirmButton = {
                CampusPrimaryButton(stringResource(R.string.study_delete_confirm), {
                    removal = null
                    onAction(action)
                })
            },
            dismissButton = { CampusTextButton(stringResource(R.string.study_cancel), { removal = null }) }
        )
    }
    val sorted = remember(board.records, now) {
        board.records.sortedWith(compareBy<StudyRecord> { it.task.bucket(now) }
            .thenBy { it.task.deadline ?: Instant.MAX }.thenBy { it.task.course })
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = SpacingTokens.PageHorizontal).testTag("study_list"),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        item {
            Text(stringResource(if (sorted.isEmpty()) R.string.study_empty else R.string.study_source))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                CampusPrimaryButton(
                    stringResource(R.string.study_import), { onEdit("") },
                    Modifier.testTag("study_import"), enabled = !busy
                )
                CampusTextButton(stringResource(R.string.study_reload), { onAction(StudyAction.Refresh) }, enabled = !busy)
            }
            if (sorted.isNotEmpty()) {
                Text(stringResource(R.string.study_count, sorted.count { it.task.bucket(now) == StudyBucket.TODO }, sorted.size))
                Text(stringResource(R.string.study_ordinary), style = MaterialTheme.typography.bodySmall)
            }
            if (!board.schedulerAvailable) Text(stringResource(R.string.study_queue_unavailable))
            if (!board.notificationsAllowed) {
                Text(stringResource(R.string.study_notifications_off))
                CampusOutlinedButton(stringResource(R.string.study_settings), { onAction(StudyAction.Settings) })
            }
        }
        items(sorted, key = { it.revision.toString() }) { row ->
            XPeachCard(Modifier.fillMaxWidth()) {
                StudySummary(row.task, zone, now)
                Text(stringResource(R.string.study_updated, row.confirmedAt.display(zone)), style = MaterialTheme.typography.bodySmall)
                val scheduled = board.scheduled[row.revision]
                if (scheduled != null && row.task.bucket(now) == StudyBucket.TODO) {
                    Text(stringResource(R.string.study_scheduled, scheduled))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    for (minutes in listOf(60, 10)) {
                        if (row.task.trigger(now, minutes) != null && scheduled != minutes) {
                            CampusOutlinedButton(
                                stringResource(R.string.study_remind, minutes),
                                { onAction(StudyAction.Remind(row.revision, minutes)) },
                                enabled = !busy && board.schedulerAvailable && board.notificationsAllowed
                            )
                        }
                    }
                    if (scheduled != null) {
                        CampusOutlinedButton(
                            stringResource(R.string.study_stop),
                            { onAction(StudyAction.Remind(row.revision, null)) }, enabled = !busy
                        )
                    }
                    CampusTextButton(
                        stringResource(R.string.study_edit), { onEdit(row.task.toEditor(zone)) }, enabled = !busy
                    )
                    CampusTextButton(
                        stringResource(R.string.study_remove),
                        { removal = StudyAction.Remove(board.records, row.revision) }, enabled = !busy
                    )
                }
            }
        }
        if (sorted.isNotEmpty()) item {
            CampusOutlinedButton(
                stringResource(R.string.study_clear), { removal = StudyAction.Clear(board.records) },
                enabled = !busy
            )
        }
    }
}

@Composable
private fun StudySummary(task: StudyTask, zone: ZoneId, now: Instant) {
    val bucket = task.bucket(now)
    val title = task.assignment?.let { stringResource(R.string.study_assignment, task.course, it) }
        ?: stringResource(R.string.study_course, task.course)
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    val label = when (bucket) {
        StudyBucket.TODO -> R.string.study_todo
        StudyBucket.UNKNOWN -> R.string.study_unknown
        StudyBucket.EXPIRED -> R.string.study_expired
        StudyBucket.FINISHED -> R.string.study_finished
    }
    Text(stringResource(label, task.effectiveStatus.label))
    if (task.assignment == null) {
        val percent = task.progress?.let { "$it%" } ?: stringResource(R.string.study_missing)
        Text(stringResource(R.string.study_progress, percent))
    }
    Text(stringResource(R.string.study_deadline, task.deadline?.display(zone) ?: stringResource(R.string.study_missing)))
    if (bucket == StudyBucket.TODO && task.deadline != null && task.trigger(now, 10) == null) {
        Text(stringResource(R.string.study_too_late))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyEditor(
    value: String,
    board: StudyBoard,
    zone: ZoneId,
    now: Instant,
    busy: Boolean,
    onEdit: (String) -> Unit,
    preview: (String) -> List<StudyTask>,
    onAction: (StudyAction) -> Unit
) {
    var items by remember(value, board.records) { mutableStateOf<List<StudyTask>?>(null) }
    val homework = stringResource(R.string.study_template_assignment)
    val course = stringResource(R.string.study_template_course)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = SpacingTokens.PageHorizontal),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        Text(stringResource(R.string.study_help, zone.id))
        if (value.isBlank()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                CampusOutlinedButton(stringResource(R.string.study_add_assignment), { onEdit(homework) })
                CampusOutlinedButton(stringResource(R.string.study_add_course), { onEdit(course) })
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onEdit,
            modifier = Modifier.fillMaxWidth().testTag("study_text"),
            label = { Text(stringResource(R.string.study_input_label)) },
            minLines = 4,
            maxLines = 9,
            enabled = !busy,
            isError = items?.isEmpty() == true || value.length > StudyTextSource.MAX_CHARS
        )
        if (value.length > StudyTextSource.MAX_CHARS) Text(stringResource(R.string.study_limit))
        CampusOutlinedButton(
            stringResource(R.string.study_preview),
            { items = runCatching { preview(value) }.getOrDefault(emptyList()) },
            Modifier.testTag("study_preview"),
            enabled = !busy && value.isNotBlank() && value.length <= StudyTextSource.MAX_CHARS
        )
        if (items?.isEmpty() == true) Text(stringResource(R.string.study_invalid))
        items?.takeIf { it.isNotEmpty() }?.let { tasks ->
            val previous = board.records.associateBy { it.task.key }
            for (task in tasks) {
                val old = previous[task.key]?.task
                XPeachCard(Modifier.fillMaxWidth()) {
                    if (old != null && old != task) {
                        Text(stringResource(R.string.study_old))
                        StudySummary(old, zone, now)
                        Text(stringResource(R.string.study_change))
                    } else {
                        Text(stringResource(if (old == null) R.string.study_new else R.string.study_same))
                    }
                    StudySummary(task, zone, now)
                }
            }
            if ((previous.keys + tasks.map { it.key }).size > 500) {
                Text(stringResource(R.string.study_full))
            } else {
                Text(stringResource(R.string.study_consent))
                CampusPrimaryButton(
                    stringResource(R.string.study_confirm),
                    { onAction(StudyAction.Confirm(board.records, value)) },
                    Modifier.testTag("study_confirm"), enabled = !busy
                )
            }
        }
    }
}
