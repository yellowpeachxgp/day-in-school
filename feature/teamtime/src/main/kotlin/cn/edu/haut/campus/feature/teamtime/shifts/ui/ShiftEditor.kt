package cn.edu.haut.campus.feature.teamtime.shifts.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import cn.edu.haut.campus.core.community.ShiftAction
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftBoard
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftDraft
import cn.edu.haut.campus.feature.teamtime.shifts.ShiftPlan
import cn.edu.haut.campus.feature.teamtime.shifts.beijing
import cn.edu.haut.campus.feature.teamtime.shifts.label
import cn.edu.haut.campus.feature.teamtime.shifts.marks
import cn.edu.haut.campus.feature.teamtime.shifts.shiftLabel
import java.time.Instant
import java.time.LocalDate

@Composable
internal fun ShiftEditor(
    board: ShiftBoard,
    now: Instant,
    draft: ShiftDraft,
    edit: (ShiftDraft) -> Unit,
    confirm: () -> Unit,
    cancel: () -> Unit,
) {
    val option = draft.option
    val action = option.action
    val week = board.week
    val row = week?.records?.find { it.id == option.resource }
    val request = week?.requests?.find { it.id == option.resource }
    val slotId = option.reviewSlot ?: row?.slot ?: request?.slot ?: option.resource
    val slot = week?.slots?.find { it.id == slotId }
    val today = now.atZone(beijing).toLocalDate()
    val ready = remember(board, draft, now) { runCatching { draft.call(board, now) }.isSuccess }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = SpacingTokens.PageHorizontal),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
    ) {
        if (!action.organization) Header("${board.monday} 至 ${board.monday.plusDays(6)}")
        slot?.let { Text(it.caption(board.monday)) }
        row?.let { Text("${board.name(it.member)} · ${shiftLabel(it.status)} · 考勤${shiftLabel(it.mark)}") }
        request?.let {
            Text("${board.name(it.member)}申请${shiftLabel(it.kind)}")
            it.reason?.let { reason -> Text("申请说明　$reason") }
        }
        when (action) {
            ShiftAction.CONFIGURE -> {
                Text("新规则只影响之后发布的周表。请按校历选择值班日。")
                Days(draft.days) {
                    edit(draft.copy(days = if (it in draft.days) draft.days - it else draft.days + it))
                }
                ShiftField("开始时间（整点或半点）", draft.start, 5) { edit(draft.copy(start = it)) }
                ShiftField("结束时间（当天）", draft.end, 5) { edit(draft.copy(end = it)) }
                ShiftField("每人每周次数（1 至 7）", draft.limit, 1) { edit(draft.copy(limit = it)) }
                Choice("缺勤抵扣", draft.creditAbsence, "抵扣", "不抵扣") { edit(draft.copy(creditAbsence = it)) }
                Choice("请假抵扣", draft.creditLeave, "抵扣", "不抵扣") { edit(draft.copy(creditLeave = it)) }
                Choice("豁免抵扣", draft.creditExempt, "抵扣", "不抵扣") { edit(draft.copy(creditExempt = it)) }
                Choice("代班抵扣", draft.creditSubstitute, "抵扣", "不抵扣") { edit(draft.copy(creditSubstitute = it)) }
            }
            ShiftAction.TERM -> {
                People(board, draft.person) { edit(draft.copy(person = it)) }
                ActionRow {
                    listOf("MEMBER", "LEADER").forEach { role ->
                        Pill(shiftLabel(role), draft.role == role) { edit(draft.copy(role = role)) }
                    }
                }
                Text("任期包含首尾两天，日期格式为年-月-日。请核对本次入群身份。")
                ShiftField("开始日期", draft.from, 10) { edit(draft.copy(from = it)) }
                ShiftField("结束日期", draft.until, 10) { edit(draft.copy(until = it)) }
            }
            ShiftAction.END_TERM -> Text("结束${board.name(option.resource)}的任期后，其班次权限和未完成的申请将重新核对。")
            ShiftAction.PUBLISH -> {
                val rules = board.org.rules
                Text("周${rules.days.joinToString("、")}　${rules.start}–${rules.end}　${rules.location}")
                Text(rules.creditSummary())
                Text("每班正选 ${rules.capacity} 人，候补 ${rules.waiting} 人。只可发布未开始的班次。")
                Choice("排班方式", draft.custom, "逐班设置", "按规则发布") { edit(draft.copy(custom = it)) }
                if (!draft.custom) {
                    Leaders(board, today, rules.days, draft.person) { edit(draft.copy(person = it)) }
                } else {
                    draft.plans.forEachIndexed { index, plan ->
                        PlanEditor(board, today, plan, index, { replacement ->
                            edit(draft.copy(plans = draft.plans.toMutableList().also { it[index] = replacement }))
                        }, {
                            edit(draft.copy(plans = draft.plans.filterIndexed { i, _ -> index != i }))
                        })
                    }
                    CampusOutlinedButton("增加班次", {
                        val extra = ShiftPlan(
                            1, rules.start, rules.end, rules.location, rules.capacity.toString(), rules.waiting.toString(), "",
                        )
                        edit(draft.copy(plans = draft.plans + extra))
                    }, enabled = draft.plans.size < 21)
                }
            }
            ShiftAction.ASSIGN -> {
                Text("交接后，原部长失去本班权限，待审申请需要新部长核对。候补递补以交接后云端返回的名单为准。")
                Leaders(board, today, listOf(checkNotNull(slot).day), draft.person) { edit(draft.copy(person = it)) }
            }
            ShiftAction.EDIT -> Text("正选、候补容量分别不能低于当前人数。")
            ShiftAction.CANCEL_WEEK -> Text("停排会取消本周有效报名，整周不计任务。")
            ShiftAction.JOIN -> {
                Text("只为本人报名。名额按云端接收顺序分配，正选满员后可能进入候补。")
                if (slot != null && ("BUSY" in slot.conflicts || slot.id in board.localBusy.orEmpty())) {
                    Text("时间可能冲突，请确认仍要报名。")
                }
            }
            ShiftAction.WITHDRAW -> Text("退出将释放本人名额。部长在任时由云端按顺序递补，空缺时等待交接。")
            ShiftAction.LEAVE -> Text("请假获批前仍须值班。原因只供你和负责审核的部长核对。")
            ShiftAction.SWAP, ShiftAction.SUBSTITUTE -> {
                Text("先由对方回应，再由所涉班次的部长分别审核。通过前原排班不变。")
                People(board, draft.person, excludeMe = true) { edit(draft.copy(person = it)) }
                if (action == ShiftAction.SWAP) {
                    Header("对方已报名的目标班次")
                    checkNotNull(week).slots.filter { it.id != slotId && it.time(board.monday) > now }.forEach {
                        Pill(it.caption(board.monday), draft.targetSlot == it.id) { edit(draft.copy(targetSlot = it.id)) }
                    }
                }
            }
            ShiftAction.RESPOND -> Choice("是否愿意接手", draft.decision, "接受", "拒绝") { edit(draft.copy(decision = it)) }
            ShiftAction.WITHDRAW_REQUEST -> Text("撤回待审申请，不会退出原班次。")
            ShiftAction.REVIEW -> Choice("本班审核意见", draft.decision, "通过", "驳回") { edit(draft.copy(decision = it)) }
            ShiftAction.REPORT, ShiftAction.ATTENDANCE, ShiftAction.CORRECT -> {
                Text(when (action) {
                    ShiftAction.REPORT -> "本人申报仅供核对，不替代部长考勤。"
                    ShiftAction.ATTENDANCE -> "按现场情况手动登记或补录。不得代替本人申报。"
                    else -> "封账后更正将保留变更依据并重新计算统计。"
                })
                ActionRow {
                    val choices = if (action == ShiftAction.REPORT) marks.take(3) else marks
                    choices.forEach { mark ->
                        Pill(shiftLabel(mark), draft.mark == mark) { edit(draft.copy(mark = mark)) }
                    }
                }
            }
            ShiftAction.VERIFY -> Choice("核对考勤登记", draft.decision, "认可", "有异议") { edit(draft.copy(decision = it)) }
            ShiftAction.CLOSE -> {
                Text(checkNotNull(week).rules.creditSummary())
                Text("周结后只允许管理员更正他人考勤。待核对的记录不会自动算作缺勤。")
            }
        }
        if (action == ShiftAction.CONFIGURE || action == ShiftAction.EDIT) {
            ShiftField("地点", draft.location, 80) { edit(draft.copy(location = it)) }
            ShiftField("正选人数（1 至 100）", draft.capacity, 3) { edit(draft.copy(capacity = it)) }
            ShiftField("候补人数（0 至 200）", draft.waiting, 3) { edit(draft.copy(waiting = it)) }
        }
        if (action != ShiftAction.JOIN) {
            ShiftField("操作理由（必填，最多 200 字）", draft.reason, 200, "shift_reason") { edit(draft.copy(reason = it)) }
        }
        if (!ready) Text("请核对必填项、任期、日期和班次时间，完成后才能提交。")
        CampusPrimaryButton("确认" + action.label(), confirm, Modifier.fillMaxWidth().testTag("shift_confirm"), enabled = ready)
        CampusTextButton("取消", cancel)
    }
}

@Composable
private fun ShiftField(label: String, value: String, limit: Int, tag: String = "", change: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { if (it.length <= limit) change(it) },
        label = { Text(label) }, singleLine = true,
        modifier = Modifier.fillMaxWidth().then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag)),
    )
}

@Composable
private fun Pill(label: String, selected: Boolean, click: () -> Unit) {
    XPeachFilterPill(label = label, selected = selected, compact = true, onClick = click)
}

@Composable
private fun Choice(label: String, value: Boolean?, yes: String, no: String, change: (Boolean) -> Unit) {
    Text(label)
    ActionRow {
        Pill(yes, value == true) { change(true) }
        Pill(no, value == false) { change(false) }
    }
}

@Composable
private fun People(board: ShiftBoard, selected: String, excludeMe: Boolean = false, choose: (String) -> Unit) {
    Header("选择群成员")
    ActionRow {
        board.roster.members.filterNot { excludeMe && it.isSelf }.forEach {
            Pill(board.name(it.memberId) + " · " + it.memberId.takeLast(4), selected == it.memberId) { choose(it.memberId) }
        }
    }
}

@Composable
private fun Leaders(
    board: ShiftBoard,
    today: LocalDate,
    days: List<Int>,
    selected: String,
    choose: (String) -> Unit,
) {
    val leaders = board.org.terms.filter { term ->
        term.role == "LEADER" && term.covers(today) && days.all { term.covers(board.monday.plusDays(it - 1L)) } &&
            board.roster.members.any { it.memberId == term.member }
    }
    Header("当班部长")
    if (leaders.isEmpty()) Text("没有可覆盖所选日期的部长，请先到管理页核对任期。")
    ActionRow {
        leaders.forEach { term ->
            Pill(board.name(term.member) + " · " + term.member.takeLast(4), selected == term.member) { choose(term.member) }
        }
    }
}

@Composable
private fun Days(selected: Set<Int>, choose: (Int) -> Unit) {
    ActionRow {
        (1..7).forEach { day ->
            Pill("周" + "一二三四五六日"[day - 1], day in selected) { choose(day) }
        }
    }
}

@Composable
private fun PlanEditor(
    board: ShiftBoard,
    today: LocalDate,
    plan: ShiftPlan,
    index: Int,
    edit: (ShiftPlan) -> Unit,
    remove: () -> Unit,
) {
    XPeachCard(Modifier.fillMaxWidth()) {
        Header("班次 ${index + 1}")
        Days(setOf(plan.day)) { edit(plan.copy(day = it)) }
        ShiftField("开始时间（整点或半点）", plan.start, 5) { edit(plan.copy(start = it)) }
        ShiftField("结束时间（当天）", plan.end, 5) { edit(plan.copy(end = it)) }
        ShiftField("地点", plan.location, 80) { edit(plan.copy(location = it)) }
        ShiftField("正选人数", plan.capacity, 3) { edit(plan.copy(capacity = it)) }
        ShiftField("候补人数", plan.waiting, 3) { edit(plan.copy(waiting = it)) }
        Leaders(board, today, listOf(plan.day), plan.leader) { edit(plan.copy(leader = it)) }
        CampusTextButton("移除此班次", remove)
    }
}
