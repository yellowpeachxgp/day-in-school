package cn.edu.haut.campus.feature.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.core.inbox.android.StudyBoard
import cn.edu.haut.campus.core.reminder.ReminderPermissions
import cn.edu.haut.campus.feature.inbox.ui.StudyAction
import cn.edu.haut.campus.feature.inbox.ui.StudyScreen
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 此页仅在收件箱已取得当前档案访问权时存在。原文和未确认的编辑不保存到实例状态。 */
@Composable
internal fun StudyRoute(runtime: InboxRuntime, generation: Long, initialText: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var board by remember { mutableStateOf<StudyBoard?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var editor by remember { mutableStateOf(initialText.takeIf { it.isNotBlank() }) }
    var now by remember { mutableStateOf(Instant.now()) }
    val service = runtime.study

    fun dispatch(action: StudyAction) {
        if (busy || !runtime.isCurrent(generation)) return
        if (action == StudyAction.Settings) {
            runCatching { context.startActivity(ReminderPermissions.buildNotificationSettingsIntent(context)) }
                .onFailure { message = R.string.study_settings_failed }
            return
        }
        busy = true
        message = null
        scope.launch {
            try {
                when (action) {
                    is StudyAction.Confirm -> {
                        service.confirm(generation, action.expected, action.text)
                        editor = null
                    }
                    is StudyAction.Remove -> service.remove(generation, action.expected, action.revision)
                    is StudyAction.Clear -> service.unsubscribe(generation, action.expected)
                    is StudyAction.Remind -> service.setReminder(generation, action.revision, action.minutes)
                    StudyAction.Refresh, StudyAction.Settings -> Unit
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                // 清理队列失败时数据事务可能已提交，不把异常宣称为全部未写入。
                message = R.string.study_change_failed
            }
            try {
                board = service.read(generation)
                now = Instant.now()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                board = null
                message = R.string.study_load_failed
            } finally {
                busy = false
            }
        }
    }

    val owner = LocalLifecycleOwner.current
    LaunchedEffect(runtime, generation, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            dispatch(StudyAction.Refresh)
            while (true) {
                delay(30_000)
                now = Instant.now()
                if (editor == null && board?.scheduled?.isNotEmpty() == true && message == null) {
                    dispatch(StudyAction.Refresh)
                }
            }
        }
    }
    StudyScreen(
        board = board,
        busy = busy,
        message = message,
        zone = runtime.zone(),
        now = now,
        editor = editor,
        onEdit = { editor = it },
        preview = service::preview,
        onAction = ::dispatch,
        onBack = onBack
    )
}
