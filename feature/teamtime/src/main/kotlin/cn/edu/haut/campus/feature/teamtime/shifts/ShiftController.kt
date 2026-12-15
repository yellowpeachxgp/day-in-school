package cn.edu.haut.campus.feature.teamtime.shifts

import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class ShiftState(
    val monday: LocalDate,
    val board: ShiftBoard? = null,
    val working: Boolean = false,
    val failure: ShiftFailure? = null,
    val message: String? = null,
    val unresolved: Boolean = false,
)

/** 单会话单群单写。未知回执保留原请求，只允许用户主动核实。页面销毁时不把原因写入磁盘。 */
internal class ShiftController(
    private val scope: CoroutineScope,
    private val source: suspend () -> ShiftGateway,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val mutable = MutableStateFlow(ShiftState(clock.instant().monday()))
    val state = mutable.asStateFlow()
    private var pending: ShiftCall? = null
    private var job: Job? = null
    private var sequence = 0L

    fun hide() {
        sequence++
        job?.cancel()
        mutable.value = ShiftState(state.value.monday, unresolved = pending != null)
    }

    fun refresh(monday: LocalDate = state.value.monday) {
        if (pending != null && monday != state.value.monday) return
        run(monday) { api -> read(api, monday) }
    }

    /** 前台定期核对领导任期和成员关系。相同快照保留未提交编辑，失权立即收起。 */
    fun recheck() {
        val shown = state.value.board ?: return
        if (mutable.value.working || job?.isActive == true) return
        val epoch = ++sequence
        job = scope.launch {
            try {
                val live = source().read(shown.monday)
                if (epoch != sequence) return@launch
                require(live.me == shown.me && live.org.group == shown.org.group)
                if (live != shown) mutable.value = state.value.copy(board = live, message = "排班已更新，请核对最新记录。")
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (epoch != sequence) return@launch
                val problem = (error as? ShiftException)?.failure ?: ShiftFailure.RETRY
                if (problem == ShiftFailure.LOGIN || problem == ShiftFailure.DENIED) pending = null
                mutable.value = ShiftState(shown.monday, failure = problem, unresolved = pending != null)
            }
        }
    }

    fun submit(draft: ShiftDraft, shown: ShiftBoard) {
        if (pending != null || shown != state.value.board) return
        val call = runCatching { draft.call(shown, clock.instant()) }.getOrNull() ?: return
        run(shown.monday) { api ->
            val live = api.read(shown.monday)
            currentCoroutineContext().ensureActive()
            if (live.org.me != shown.me || live.org.group != shown.org.group) throw ShiftException(ShiftFailure.DENIED)
            // 检查任期、角色、周版本和编辑时所见的成员、规则；快照有变化先重读，禁止静默套用新版本。
            if (live.org != shown.org || live.week != shown.week || live.roster != shown.roster ||
                call.option !in live.options(clock.instant())) {
                mutable.value = ShiftState(shown.monday, live, message = "名单、权限或班次已变化，请重新核对后操作。")
                return@run
            }
            pending = call
            send(api, shown.monday, call)
        }
    }

    fun retryOriginal() {
        val call = pending ?: return
        val monday = state.value.monday
        run(monday) { api ->
            val live = api.read(monday)
            currentCoroutineContext().ensureActive()
            if (live.me != call.me || live.org.group != call.group) throw ShiftException(ShiftFailure.DENIED)
            // 已提交的操作可能不再出现在可用按钮中。原键回放的权限由服务端再次核验。
            send(api, monday, call)
        }
    }

    fun export(shown: ShiftBoard, save: suspend (String) -> Unit) {
        if (pending != null || state.value.board != shown || !shown.org.manager || shown.week?.status != "CLOSED") return
        run(shown.monday) { api ->
            val live = api.read(shown.monday)
            check(live.me == shown.me && live.org.group == shown.org.group && live.org.manager)
            if (live.week != shown.week) throw ShiftException(ShiftFailure.CHANGED)
            val content = api.export(live)
            currentCoroutineContext().ensureActive()
            save(content)
            currentCoroutineContext().ensureActive()
            mutable.value = ShiftState(live.monday, live, message = "已保存本周最小统计。")
        }
    }

    private suspend fun send(api: ShiftGateway, monday: LocalDate, call: ShiftCall) {
        try {
            api.submit(call)
            currentCoroutineContext().ensureActive()
        } catch (error: ShiftException) {
            currentCoroutineContext().ensureActive()
            if (error.failure == ShiftFailure.UNKNOWN) {
                read(api, monday, "提交结果未确定，请核对当前记录后用原请求重试。")
                return
            }
            pending = null
            if (error.failure == ShiftFailure.CHANGED) {
                read(api, monday, "云端状态或版本冲突，已重新读取，请核对后再操作。")
                return
            }
            throw error
        }
        pending = null
        mutable.value = ShiftState(monday, working = true, message = "云端已确认，正在重读本周。")
        read(api, monday, "云端已确认本次操作。")
    }

    private suspend fun read(api: ShiftGateway, monday: LocalDate, message: String? = null) {
        val board = api.read(monday)
        currentCoroutineContext().ensureActive()
        if (pending?.let { it.me != board.me || it.group != board.org.group } == true) throw ShiftException(ShiftFailure.DENIED)
        mutable.value = ShiftState(monday, board, message = message, unresolved = pending != null)
    }

    private fun run(monday: LocalDate, block: suspend (ShiftGateway) -> Unit) {
        if (mutable.value.working) return
        val epoch = ++sequence
        job?.cancel()
        mutable.value = ShiftState(monday, working = true, unresolved = pending != null)
        job = scope.launch {
            try {
                block(source())
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (epoch != sequence) return@launch
                val problem = (error as? ShiftException)?.failure ?: if (pending != null) ShiftFailure.UNKNOWN else ShiftFailure.RETRY
                if (problem == ShiftFailure.DENIED || problem == ShiftFailure.LOGIN) pending = null
                mutable.value = ShiftState(
                    monday, failure = problem, unresolved = pending != null,
                    message = state.value.message?.let { "云端已确认本次操作，请重读最新状态。" },
                )
            }
        }
    }
}
