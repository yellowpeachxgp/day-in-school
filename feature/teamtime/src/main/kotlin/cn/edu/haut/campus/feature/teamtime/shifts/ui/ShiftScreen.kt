package cn.edu.haut.campus.feature.teamtime.shifts.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.community.ShiftAction
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.teamtime.shifts.Audit
import cn.edu.haut.campus.feature.teamtime.shifts.Registration
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftBoard
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftRules
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftDraft
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftFailure
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftOption
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftRequest
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftState
import cn.edu.haut.campus.feature.teamtime.shifts.Slot
import cn.edu.haut.campus.feature.teamtime.shifts.Totals
import cn.edu.haut.campus.feature.teamtime.shifts.beijing
import cn.edu.haut.campus.feature.teamtime.shifts.label
import cn.edu.haut.campus.feature.teamtime.shifts.monday
import cn.edu.haut.campus.feature.teamtime.shifts.shiftLabel
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun ShiftEntry(name: String, enabled: Boolean, open: () -> Unit) {
    CampusPrimaryButton(
        label = "服务社值班", onClick = open, enabled = enabled,
        contentDescription = "打开${name}的服务社值班",
        modifier = Modifier.fillMaxWidth().testTag("shift_entry"),
    )
}

@Composable
internal fun ShiftScreen(
    name: String,
    state: ShiftState,
    now: Instant,
    back: () -> Unit,
    login: () -> Unit,
    load: (LocalDate) -> Unit,
    submit: (ShiftDraft, ShiftBoard) -> Unit,
    retry: () -> Unit,
    exportError: Boolean,
    export: (ShiftBoard) -> Unit,
) {
    val board = state.board
    var draft by remember(board) { mutableStateOf<ShiftDraft?>(null) }
    val leave: () -> Unit = { if (draft != null) draft = null else back() }
    BackHandler(onBack = leave)
    Surface(modifier = Modifier.fillMaxSize(), color = XPeachTheme.pageContainerBackground) {
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            XPeachTopBar(
                title = draft?.option?.action?.label() ?: "服务社值班",
                subtitle = "$name · 北京时间",
                navigationIcon = {
                    XPeachIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回", onClick = leave)
                },
                actions = {
                    if (draft == null && !state.working) {
                        XPeachIconButton(Icons.Rounded.Refresh, "刷新值班记录", onClick = { load(state.monday) })
                    }
                },
            )
            val form = draft
            if (form != null && board != null) {
                ShiftEditor(board, now, form, { draft = it }, { submit(form, board) }, leave)
            } else {
                ShiftContents(state, now, load, login, retry, exportError, export) { option ->
                    if (board != null && !state.unresolved) draft = ShiftDraft.open(board, option)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShiftContents(
    state: ShiftState,
    now: Instant,
    load: (LocalDate) -> Unit,
    login: () -> Unit,
    retry: () -> Unit,
    exportError: Boolean,
    export: (ShiftBoard) -> Unit,
    select: (ShiftOption) -> Unit,
) {
    val board = state.board
    val week = board?.week
    val monday = state.monday
    val tabs = if (board?.org?.manager == true) listOf("班次", "申请", "周结", "管理") else listOf("班次", "申请", "周结")
    var tab by remember(monday, tabs) { mutableStateOf(0) }
    val options = remember(board, now, state.unresolved) {
        if (state.unresolved) emptyList() else board?.options(now).orEmpty()
    }
    key(tab, monday) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = SpacingTokens.PageHorizontal).testTag("shifts_body"),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
        ) {
            item {
                Header("$monday 至 ${monday.plusDays(6)}")
                if (!state.working && !state.unresolved) {
                    ActionRow {
                        CampusTextButton("上周", { load(monday.minusWeeks(1)) }, enabled = monday.minusWeeks(1).year >= 2000)
                        CampusTextButton("本周", { load(now.monday()) })
                        CampusTextButton("下周", { load(monday.plusWeeks(1)) }, enabled = monday.plusWeeks(1).year <= 2099)
                    }
                }
                state.message?.let { Text(it) }
                if (exportError) Text("文件未写入，请核对当前权限和周结版本后重新选择。")
                if (state.working) Text("正在核对群身份与排班…")
                if (state.unresolved && !state.working) {
                    Text("有一次提交尚未确认。请先核对当前记录，原请求只在本次页面会话保留。")
                    CampusPrimaryButton("用原请求核实", retry, Modifier.testTag("shift_retry_original"))
                }
                state.failure?.let { failure ->
                    Text(when (failure) {
                        ShiftFailure.LOGIN -> "请登录校园云后重新进入本社团。"
                        ShiftFailure.DENIED -> "没有当前社团或任期权限，请联系群管理员核对。"
                        ShiftFailure.UNAVAILABLE -> "当前服务还未提供此排班，或所选记录已不可用。"
                        ShiftFailure.CHANGED -> "记录已变更，请重新核对周次和版本。"
                        ShiftFailure.OFFLINE -> "无法连接校园云，暂不显示旧名单。"
                        ShiftFailure.INVALID -> "排班信息不完整或提交内容有误，请重新核对。"
                        ShiftFailure.UNKNOWN -> "提交结果未知，暂不能再次发起新操作。"
                        ShiftFailure.RETRY -> "暂时无法完成操作，请重读本周记录。"
                    })
                    if (failure == ShiftFailure.LOGIN) CampusPrimaryButton("登录校园云", login)
                    else CampusOutlinedButton("重新读取", { load(monday) })
                }
                if (board != null) {
                    val rules = week?.rules ?: board.org.rules
                    Text((week?.let { shiftLabel(it.status) } ?: "未发布") +
                        " · 每人每周 ${rules.limit} 次 · 规则第 ${week?.ruleVersion ?: board.org.ruleVersion} 版")
                    val terms = board.org.terms.singleOrNull { it.member == board.me }
                    Text(listOfNotNull(
                        "群管理员".takeIf { board.org.manager },
                        terms?.let { "${shiftLabel(it.role)} · ${it.from} 至 ${it.until}" + if (it.ended) "（已结束）" else "" },
                    ).joinToString(" · ").ifBlank { "请联系管理员登记任期" })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        tabs.forEachIndexed { index, label ->
                            XPeachFilterPill(label = label, selected = index == tab, compact = true, onClick = { tab = index })
                        }
                    }
                }
            }
            if (board == null) return@LazyColumn
            if (tab == 3 && board.org.manager) {
                item { OrganizationCard(board, options, select) }
            } else if (week == null) {
                item {
                    Text(if (board.org.ruleVersion == 0) "管理员先设置规则和成员任期，再发布班次。" else "这周还没有发布值班表。")
                    Actions(options.filter { it.action == ShiftAction.PUBLISH }, select)
                }
            } else when (tab) {
                0 -> {
                    item {
                        Text("本人申报与部长考勤分开记录。只在本机对照个人安排，不会代为签到。")
                        if (board.localBusy == null) Text("本机忙闲暂不可用，请自行核对时间。")
                        if (week.status == "CANCELLED") Text("本周已停排，不计值班任务。")
                    }
                    items(week.slots, key = { it.id }) { slot ->
                        SlotCard(board, slot, now, options, select)
                    }
                }
                1 -> {
                    if (week.requests.isEmpty()) item { Text("没有你可查看的申请。") }
                    items(week.requests, key = { it.id }) { req -> RequestCard(board, req, options, select) }
                }
                2 -> {
                    item {
                        val rules = week.rules
                        Header("第 ${week.version} 版 · ${shiftLabel(week.status)}")
                        Text("实到含迟到。尚未核对的登记不自动计为缺勤。")
                        Text(rules.creditSummary())
                        Actions(options.filter { it.action == ShiftAction.CLOSE }, select)
                        if (board.org.manager && week.status == "CLOSED" && !state.unresolved) {
                            Text("只导出群、周、版本、成员编号、计数和登记编号。请妥善保管。")
                            CampusOutlinedButton("保存最小周结统计", { export(board) }, Modifier.testTag("shift_export"))
                        }
                        if (week.totals.isEmpty()) Text("暂无可见的周统计。")
                    }
                    items(week.totals) { row -> TotalCard(board, row) }
                    item { Header("变更依据") }
                    if (week.history.isEmpty()) item { Text("暂无可见变更。") }
                    items(week.history.asReversed()) { event -> AuditRow(board, event) }
                }
                else -> Unit
            }
        }
    }
}

internal fun ShiftRules.creditSummary(): String =
    "抵扣规则　缺勤${credit(absenceCredit)} · 请假${credit(leaveCredit)} · " +
        "豁免${credit(exemptCredit)} · 代班${credit(substituteCredit)}"

private fun credit(value: Boolean) = if (value) "可抵" else "不抵"
internal fun Slot.caption(monday: LocalDate) = "${date(monday)}　$start–$end · $location"

@Composable
internal fun Header(text: String) {
    Text(text, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActionRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
    ) { content() }
}

@Composable
private fun Actions(options: List<ShiftOption>, select: (ShiftOption) -> Unit) {
    if (options.isEmpty()) return
    ActionRow {
        options.forEach { option ->
            CampusOutlinedButton(option.action.label(), { select(option) }, Modifier.testTag("shift_${option.action.name}"))
        }
    }
}

@Composable
private fun SlotCard(board: ShiftBoard, slot: Slot, now: Instant, options: List<ShiftOption>, select: (ShiftOption) -> Unit) {
    val week = checkNotNull(board.week)
    XPeachCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Header(slot.caption(board.monday))
            val upcoming = week.status == "OPEN" && slot.time(board.monday) > now
            val awaitingLeader = upcoming && !board.leaderOnDuty(slot, now.atZone(beijing).toLocalDate())
            val leader = if (awaitingLeader) "待交接" else board.name(slot.leader)
            Text("正选 ${slot.enrolled}/${slot.capacity}　候补 ${slot.waiting}/${slot.waitCapacity}　部长 $leader")
            if (awaitingLeader) {
                Text("部长待交接，暂停报名和候补递补。")
            } else if (upcoming && slot.waiting > 0 && slot.enrolled < slot.capacity) {
                Text("正选有空位，等待云端按候补顺序递补。")
            }
            if (slot.date(board.monday) == now.atZone(beijing).toLocalDate() && slot.today.isNotEmpty()) {
                Text("今日在班　" + slot.today.joinToString("、") { board.name(it) })
            }
            if (slot.id in board.localBusy.orEmpty()) Text("与本机个人安排冲突，请先核对。")
            if (upcoming && !awaitingLeader) slot.conflicts.forEach {
                Text(when (it) {
                    "BUSY" -> "与已共享的本人忙闲冲突，请核对时间。"
                    "NOT_SHARED" -> "未共享忙闲，不影响报名资格。"
                    "LIMIT" -> "本周正选和候补已达到上限。"
                    "OVERLAP" -> "与你已报名的班次重叠。"
                    "OUTSIDE_TERM" -> "班次日期不在本人任期内。"
                    else -> "有未识别的限制，请重新核对。"
                })
            }
            if (options.any { it.resource == slot.id && it.action == ShiftAction.JOIN } && slot.enrolled >= slot.capacity) Text("正选已满，新报名进入候补。")
            if (slot.enrolled >= slot.capacity && slot.waiting >= slot.waitCapacity) Text("本班正选与候补已满。")
            Actions(options.filter { it.resource == slot.id }, select)
            week.records.filter { it.slot == slot.id }.forEach { row ->
                RegistrationRow(board, row, options.filter { it.resource == row.id }, select)
            }
        }
    }
}

@Composable
private fun RegistrationRow(board: ShiftBoard, row: Registration, options: List<ShiftOption>, select: (ShiftOption) -> Unit) {
    XPeachWell(Modifier.fillMaxWidth()) {
        Header("${board.name(row.member)} · ${shiftLabel(row.status)}" +
            (row.position?.let { " 第 $it 位" } ?: "") + (if (row.substitute) " · 代班" else ""))
        Text("登记尾号 ${row.id.takeLast(8)}")
        row.claim?.let { Text("本人申报　" + shiftLabel(it)) }
        row.reportReason?.let { Text("申报说明　$it") }
        Text("考勤登记　" + shiftLabel(row.mark))
        row.reason?.let { Text("登记依据　$it") }
        row.verification?.let { Text("本人核对　" + shiftLabel(it)) }
        row.verificationReason?.let { Text("核对说明　$it") }
        Actions(options, select)
    }
}

@Composable
private fun RequestCard(board: ShiftBoard, req: ShiftRequest, options: List<ShiftOption>, select: (ShiftOption) -> Unit) {
    val slots = checkNotNull(board.week).slots
    XPeachCard(Modifier.fillMaxWidth()) {
        val status = if (req.status == "PENDING") "等待部长审核" else shiftLabel(req.status)
        Header("${board.name(req.member)} · ${shiftLabel(req.kind)} · $status")
        for (slot in slots.filter { it.id in req.related }) {
            Text(slot.caption(board.monday) + if (slot.id in req.approved) " · 已审核" else "")
            Actions(options.filter { it.resource == req.id && it.reviewSlot == slot.id }, select)
        }
        req.partner?.let { Text("对方　" + board.name(it)) }
        req.reason?.let { Text("申请说明　$it") }
        Text("申请尾号 ${req.id.takeLast(8)}")
        Actions(options.filter { it.resource == req.id && it.reviewSlot == null }, select)
    }
}

@Composable
private fun TotalCard(board: ShiftBoard, row: Totals) {
    XPeachCard(Modifier.fillMaxWidth()) {
        Header("${board.name(row.member)}　已抵扣 ${row.credited}/${row.expected}")
        Text("应到 ${row.expected}　实到 ${row.present}　迟到 ${row.late}　请假 ${row.leave}")
        Text("缺勤 ${row.absent}　豁免 ${row.exempt}　待核对 ${row.pending}")
        row.records.forEach { id ->
            val record = board.week?.records?.find { it.id == id }
            val slot = board.week?.slots?.find { it.id == record?.slot }
            Text("登记尾号 ${id.takeLast(8)}　" + (slot?.caption(board.monday) ?: "历史登记"))
        }
    }
}

@Composable
private fun AuditRow(board: ShiftBoard, event: Audit) {
    XPeachWell(Modifier.fillMaxWidth()) {
        Text(DateTimeFormatter.ofPattern("MM-dd HH:mm").format(event.at.atZone(beijing)) +
            "　" + (event.actor?.let { board.name(it) } ?: "系统") + " · " + shiftLabel(event.action))
        Text("记录尾号 ${event.resource.takeLast(8)}　${event.before} → ${event.after}")
        event.reason?.let { Text("说明　$it") }
    }
}

@Composable
private fun OrganizationCard(board: ShiftBoard, options: List<ShiftOption>, select: (ShiftOption) -> Unit) {
    val org = board.org
    val rules = org.rules
    XPeachCard(Modifier.fillMaxWidth()) {
        Header("组织第 ${org.version} 版 · 规则第 ${org.ruleVersion} 版")
        Text("周${rules.days.joinToString("、")}　${rules.start}–${rules.end}　${rules.location}")
        Text("正选 ${rules.capacity}　候补 ${rules.waiting}　每人每周 ${rules.limit} 次")
        Text(rules.creditSummary())
        Text("新规则只用于以后发布的周表。整周停排须在首班开始前完成。")
        Actions(options.filter { it.action in setOf(ShiftAction.CONFIGURE, ShiftAction.TERM, ShiftAction.PUBLISH, ShiftAction.CANCEL_WEEK) }, select)
        Header("成员任期")
        org.terms.forEach { term ->
            Text("${board.name(term.member)} · ${shiftLabel(term.role)}　${term.from} 至 ${term.until}" + if (term.ended) " · 已结束" else "")
            Actions(options.filter { it.action == ShiftAction.END_TERM && it.resource == term.member }, select)
        }
    }
}
