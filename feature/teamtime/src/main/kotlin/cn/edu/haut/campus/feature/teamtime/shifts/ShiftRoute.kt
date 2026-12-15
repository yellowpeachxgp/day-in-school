package cn.edu.haut.campus.feature.teamtime.shifts

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.haut.campus.core.community.GroupMembershipPort
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.timeline.BusyBlock
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeGroupUi
import cn.edu.haut.campus.feature.teamtime.shifts.ui.ShiftScreen
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ExportTarget(val group: String, val me: String, val monday: LocalDate, val version: Int)

@Composable
internal fun ShiftRoute(
    active: ActiveSession,
    group: TeamTimeGroupUi,
    membership: GroupMembershipPort,
    busyBlocks: suspend (TimeWindow) -> List<BusyBlock>,
    back: () -> Unit,
    login: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val controller = remember {
        var api: ShiftGateway? = null
        ShiftController(scope, {
            api ?: createShiftGateway(active, membership, group.id, busyBlocks).also { api = it }
        })
    }
    val state by controller.state.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    var now by remember { mutableStateOf(Instant.now()) }
    var target by remember { mutableStateOf<ExportTarget?>(null) }
    var destination by remember { mutableStateOf<Uri?>(null) }
    var exportError by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) target = null
        destination = uri
    }
    // 文件选择器可能使页面进入后台，回到前台后重新核对身份和封账版本，文件名不包含个人信息。
    LaunchedEffect(destination, state.board, state.failure) {
        val uri = destination ?: return@LaunchedEffect
        val expected = target ?: return@LaunchedEffect
        val board = state.board
        if (board == null && state.failure == null) return@LaunchedEffect
        destination = null
        target = null
        if (board == null || !board.org.manager || board.week?.status != "CLOSED" || uri.scheme != "content" ||
            expected != ExportTarget(board.org.group, board.me, board.monday, board.week.version)
        ) {
            exportError = true
            return@LaunchedEffect
        }
        controller.export(board) { json ->
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(json) }
            }
        }
    }
    LaunchedEffect(controller, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val repository = active.repository
            val wipe = repository.profileDataWiper.wipeState.value.generation
            val identity = try {
                repository.cloudIdentityRepository.snapshotCloudIdentitySession()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                controller.hide()
                back()
                return@repeatOnLifecycle
            }
            launch {
                repository.profileDataWiper.wipeState.collect {
                    if (!it.allowsAccess || it.generation != wipe) {
                        controller.hide()
                        back()
                    }
                }
            }
            launch {
                try {
                    repository.cloudIdentityRepository.cloudIdentityBindingFlow.collect {
                        if (repository.cloudIdentityRepository.snapshotCloudIdentitySession() != identity) {
                            controller.hide()
                            back()
                        }
                    }
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    controller.hide()
                    back()
                }
            }
            try {
                now = Instant.now()
                controller.refresh()
                while (true) {
                    delay(30_000)
                    now = Instant.now()
                    controller.recheck()
                }
            } finally {
                controller.hide()
            }
        }
    }
    ShiftScreen(
        group.name, state, now, back, login, controller::refresh, controller::submit, controller::retryOriginal,
        exportError = exportError,
        export = { board ->
            val week = board.week
            if (board.org.manager && week?.status == "CLOSED" && target == null) {
                exportError = false
                target = ExportTarget(board.org.group, board.me, board.monday, week.version)
                runCatching { picker.launch("值班周结-${board.monday}.json") }.onFailure {
                    target = null
                    exportError = true
                }
            }
        },
    )
}
