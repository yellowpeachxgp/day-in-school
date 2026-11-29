package cn.edu.haut.campus.feature.teamtime.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.GroupInviteReceipt
import cn.edu.haut.campus.core.community.GroupMemberInfo
import cn.edu.haut.campus.core.community.GroupMemberRole
import cn.edu.haut.campus.core.community.GroupMemberRoster
import cn.edu.haut.campus.core.community.GroupMembershipPort
import cn.edu.haut.campus.core.community.groupMembershipMessage
import cn.edu.haut.campus.feature.teamtime.teamTimeGroupTypes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun TeamTimeGroupControls(
    port: GroupMembershipPort,
    groupId: String?,
    enabled: Boolean,
    onJoined: (String) -> Unit,
    onLeft: (String) -> Unit,
    onRosterChanged: (String, GroupMemberRoster?) -> Unit,
) {
    key(port, groupId) {
        GroupControlContent(port, groupId, enabled, onJoined, onLeft, onRosterChanged)
    }
}

@Composable
private fun GroupControlContent(
    port: GroupMembershipPort,
    groupId: String?,
    enabled: Boolean,
    onJoined: (String) -> Unit,
    onLeft: (String) -> Unit,
    onRosterChanged: (String, GroupMemberRoster?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var panel by remember { mutableStateOf<GroupPanel?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var roster by remember { mutableStateOf<GroupMemberRoster?>(null) }
    var receipt by remember { mutableStateOf<GroupInviteReceipt?>(null) }
    var change by remember { mutableStateOf<MemberChange?>(null) }
    var code by remember { mutableStateOf("") }
    var joinKey by remember { mutableStateOf(newGroupRequestKey()) }
    var hours by remember { mutableStateOf(24L) }
    var uses by remember { mutableStateOf("1") }
    var pendingInvite by remember { mutableStateOf<PendingInvite?>(null) }

    fun close() {
        panel = null
        roster = null
        receipt = null
        change = null
        code = ""
        joinKey = newGroupRequestKey()
        pendingInvite = null
    }

    fun submit(block: suspend () -> Unit) {
        if (working || !enabled) return
        working = true
        message = null
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "群组操作未能确认，请重试"
            } finally {
                working = false
            }
        }
    }

    fun showFailure(result: CommunityResult<*>) {
        if (result == CommunityResult.AuthenticationRequired) {
            close()
        } else if (result is CommunityResult.Failure && result.error.statusCode in setOf(403, 404)) {
            roster = null
            receipt = null
            change = null
        }
        message = groupMembershipMessage(result)
    }

    suspend fun loadMembers(id: String) {
        when (val result = port.roster(id)) {
            is CommunityResult.Success -> roster = result.value
            else -> {
                roster = null
                showFailure(result)
            }
        }
    }

    when (panel) {
        null -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = enabled && !working, onClick = {
                    message = null
                    panel = GroupPanel.JOIN
                }) { Text("邀请码加入") }
                if (groupId != null) {
                    TextButton(enabled = enabled && !working, onClick = {
                        panel = GroupPanel.MEMBERS
                        submit { loadMembers(groupId) }
                    }) { Text("成员与邀请") }
                }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        GroupPanel.JOIN -> GroupControlCard("邀请码加入") {
            Text("加入当前校园身份所属学校的群组。加入后按群组类型查看。")
            OutlinedTextField(
                value = code,
                onValueChange = {
                    code = it
                    joinKey = newGroupRequestKey()
                    message = null
                },
                label = { Text("邀请码") },
                enabled = !working,
                singleLine = true,
            )
            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !working, onClick = ::close) { Text("取消") }
                TextButton(enabled = enabled && !working && code.isNotBlank(), onClick = {
                    submit {
                        when (val joined = port.join(code.trim(), joinKey)) {
                            is CommunityResult.Success -> {
                                close()
                                when (val group = port.joinedGroup(joined.value)) {
                                    is CommunityResult.Success -> {
                                        if (group.value.type in teamTimeGroupTypes) {
                                            onJoined(group.value.id)
                                        } else {
                                            message = "已加入「" + group.value.name + "」，请到宿舍协作查看"
                                        }
                                    }
                                    CommunityResult.AuthenticationRequired -> message = groupMembershipMessage(group)
                                    else -> message = "已加入群组，暂未核实群组类型，请刷新查看"
                                }
                            }
                            else -> showFailure(joined)
                        }
                    }
                }) { Text(if (working) "正在加入…" else "加入") }
            }
        }
        GroupPanel.MEMBERS -> if (groupId != null) {
            val pending = change
            GroupControlCard("成员与邀请", bringIntoViewKey = pending) {
                val members = roster
                if (pending != null) {
                    Text(pending.label)
                } else if (members != null) {
                    MemberRoster(members, receipt, !working && enabled) { member, role ->
                        change = MemberChange(member, role, newGroupRequestKey())
                        message = null
                    }
                    if (members.canInvite) {
                        Text("有效期")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1L, 24L, 168L).forEach { duration ->
                                FilterChip(
                                    selected = hours == duration,
                                    onClick = {
                                        hours = duration
                                        pendingInvite = null
                                    },
                                    label = { Text(if (duration == 168L) "7 天" else "${duration} 小时") },
                                    enabled = !working,
                                )
                            }
                        }
                        OutlinedTextField(
                            value = uses,
                            onValueChange = {
                                uses = it
                                pendingInvite = null
                            },
                            label = { Text("可使用次数（1–1000）") },
                            enabled = !working,
                            singleLine = true,
                        )
                        val maxUses = uses.trim().toIntOrNull()?.takeIf { it in 1..1000 }
                        TextButton(enabled = enabled && !working && maxUses != null, onClick = {
                            val count = maxUses ?: return@TextButton
                            submit {
                                val request = pendingInvite ?: PendingInvite(
                                    Instant.now().plus(hours, ChronoUnit.HOURS), count, newGroupRequestKey(),
                                ).also { pendingInvite = it }
                                when (val result = port.invite(groupId, request.expiresAt, request.maxUses, request.key)) {
                                    is CommunityResult.Success -> {
                                        pendingInvite = null
                                        receipt = result.value
                                    }
                                    else -> showFailure(result)
                                }
                            }
                        }) { Text("生成邀请码") }
                    }
                } else if (!working) {
                    TextButton(enabled = enabled, onClick = { submit { loadMembers(groupId) } }) { Text("重新加载成员") }
                }
                if (working) Text("正在处理…")
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pending == null) {
                        TextButton(enabled = !working, onClick = ::close) { Text("完成") }
                    } else {
                        TextButton(enabled = !working, onClick = {
                            change = null
                            message = null
                        }) { Text("取消") }
                        TextButton(enabled = enabled && !working, onClick = {
                            submit {
                                val role = pending.role
                                val result = if (role == null) {
                                    port.remove(groupId, pending.member.memberId, pending.key)
                                } else {
                                    port.changeRole(groupId, pending.member.memberId, role, pending.key)
                                }
                                if (result is CommunityResult.Success) {
                                    if (pending.member.isSelf) {
                                        close()
                                        onLeft(groupId)
                                    } else {
                                        change = null
                                        roster = null
                                        receipt = null
                                        loadMembers(groupId)
                                        onRosterChanged(groupId, roster)
                                    }
                                } else {
                                    showFailure(result)
                                }
                            }
                        }) { Text("确认") }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun GroupControlCard(
    title: String,
    bringIntoViewKey: MemberChange? = null,
    content: @Composable () -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(bringIntoViewKey) {
        if (bringIntoViewKey != null) requester.bringIntoView()
    }
    Card(Modifier.fillMaxWidth().bringIntoViewRequester(requester).testTag("group-panel")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun MemberRoster(
    roster: GroupMemberRoster,
    receipt: GroupInviteReceipt?,
    enabled: Boolean,
    onChange: (GroupMemberInfo, GroupMemberRole?) -> Unit,
) {
    Text("成员资料仅在线可用", style = MaterialTheme.typography.bodySmall)
    receipt?.let { invite ->
        val expires = DateTimeFormatter.ofPattern("MM-dd HH:mm z").withZone(ZoneId.systemDefault()).format(invite.expiresAt)
        Text("邀请码")
        SelectionContainer { Text(invite.code) }
        Text("有效期至 " + expires + "，最多使用 " + invite.maxUses + " 次")
    }
    roster.members.forEach { member ->
        Text(member.label + " · " + member.role.label + if (member.isSelf) "（我）" else "")
        roster.rolesFor(member).forEach { role ->
            TextButton(enabled = enabled, onClick = { onChange(member, role) }) {
                Text(if (role == GroupMemberRole.OWNER) "转让群主" else "设为" + role.label)
            }
        }
        if (member.isSelf || roster.canRemove(member)) {
            TextButton(enabled = enabled, onClick = { onChange(member, null) }) {
                Text(if (member.isSelf) "退出群组" else "移除成员")
            }
        }
    }
}

private enum class GroupPanel { JOIN, MEMBERS }

private data class PendingInvite(val expiresAt: Instant, val maxUses: Int, val key: String)

private data class MemberChange(val member: GroupMemberInfo, val role: GroupMemberRole?, val key: String) {
    val label: String get() = when {
        member.isSelf -> "确认退出当前群组？退出后本组的协作内容将关闭。"
        role == GroupMemberRole.OWNER -> "确认转让群主？转让后你的角色将变为成员。"
        role != null -> "确认将「" + member.label + "」设为" + role.label + "？"
        else -> "确认移除「" + member.label + "」？"
    }
}

private fun newGroupRequestKey(): String = "group-" + UUID.randomUUID()
