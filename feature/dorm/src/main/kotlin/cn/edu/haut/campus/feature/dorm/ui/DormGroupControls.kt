package cn.edu.haut.campus.feature.dorm.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.GroupInviteReceipt
import cn.edu.haut.campus.core.community.GroupMemberInfo
import cn.edu.haut.campus.core.community.GroupMemberRole
import cn.edu.haut.campus.core.community.GroupMemberRoster
import cn.edu.haut.campus.core.community.GroupMembershipPort
import cn.edu.haut.campus.core.community.groupMembershipMessage
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.dorm.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DormGroupControls(
    port: GroupMembershipPort,
    groupId: String?,
    enabled: Boolean,
    onJoined: (String) -> Unit,
    onLeft: (String) -> Unit,
    onRosterChanged: (String, GroupMemberRoster?) -> Unit,
    inviteZone: ZoneId = ZoneId.systemDefault(),
    onLoginRequired: () -> Unit = {},
) {
    key(port, groupId) {
        GroupControlContent(port, groupId, enabled, onJoined, onLeft, onRosterChanged, inviteZone, onLoginRequired)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupControlContent(
    port: GroupMembershipPort,
    groupId: String?,
    enabled: Boolean,
    onJoined: (String) -> Unit,
    onLeft: (String) -> Unit,
    onRosterChanged: (String, GroupMemberRoster?) -> Unit,
    inviteZone: ZoneId,
    onLoginRequired: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var panel by remember { mutableStateOf<GroupPanel?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var roster by remember { mutableStateOf<GroupMemberRoster?>(null) }
    var receipt by remember { mutableStateOf<GroupInviteReceipt?>(null) }
    var change by remember { mutableStateOf<MemberChange?>(null) }
    var code by remember { mutableStateOf("") }
    var joinedId by remember { mutableStateOf<String?>(null) }
    var joinKey by remember { mutableStateOf(newGroupRequestKey()) }
    var hours by remember { mutableStateOf(24L) }
    var uses by remember { mutableStateOf("1") }
    var pendingInvite by remember { mutableStateOf<PendingInvite?>(null) }

    val errorUnconfirmed = stringResource(R.string.cis_dorm_group_error_unconfirmed)
    val joinedUnverifiedType = stringResource(R.string.cis_dorm_group_joined_unverified_type)

    fun close() {
        panel = null
        roster = null
        receipt = null
        change = null
        code = ""
        joinedId = null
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
                message = errorUnconfirmed
            } finally {
                working = false
            }
        }
    }

    fun showFailure(result: CommunityResult<*>) {
        if (result == CommunityResult.AuthenticationRequired) {
            close()
            onLoginRequired()
        } else if (result is CommunityResult.Failure && result.error.statusCode in setOf(403, 404)) {
            roster = null
            receipt = null
            change = null
        }
        message = groupMembershipMessage(result)
    }

    suspend fun verifyJoined(id: String) {
        when (val group = port.joinedGroup(id)) {
            is CommunityResult.Success -> {
                close()
                if (group.value.type == "dorm") onJoined(group.value.id)
                else message = "已加入「" + group.value.name + "」，请到组队找时间查看"
            }
            CommunityResult.AuthenticationRequired -> showFailure(group)
            else -> message = joinedUnverifiedType
        }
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
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                ) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_dorm_group_action_join_by_code),
                        enabled = enabled && !working,
                        onClick = {
                            message = null
                            panel = GroupPanel.JOIN
                        },
                    )
                    if (groupId != null) {
                        CampusOutlinedButton(
                            label = stringResource(R.string.cis_dorm_group_action_members_and_invite),
                            enabled = enabled && !working,
                            onClick = {
                                panel = GroupPanel.MEMBERS
                                submit { loadMembers(groupId) }
                            },
                        )
                    }
                }
                XPeachFeedbackBanner(message = message, tone = XPeachFeedbackTone.INFO)
            }
        }
        GroupPanel.JOIN -> GroupControlCard(stringResource(R.string.cis_dorm_group_action_join_by_code)) {
            Text(
                text = stringResource(R.string.cis_dorm_group_join_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = code,
                onValueChange = {
                    code = it
                    joinKey = newGroupRequestKey()
                    message = null
                },
                label = { Text(stringResource(R.string.cis_dorm_group_invite_code_label)) },
                enabled = !working && joinedId == null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            XPeachFeedbackBanner(message = message, tone = XPeachFeedbackTone.DANGER)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                CampusTextButton(
                    label = stringResource(R.string.cis_dorm_group_action_cancel),
                    enabled = !working,
                    onClick = ::close,
                )
                CampusPrimaryButton(
                    label = if (joinedId != null) "重新核对已加入的群组" else stringResource(
                        if (working) R.string.cis_dorm_group_action_joining else R.string.cis_dorm_group_action_join,
                    ),
                    enabled = enabled && !working && (code.isNotBlank() || joinedId != null),
                    onClick = {
                        submit {
                            val accepted = joinedId
                            if (accepted != null) {
                                verifyJoined(accepted)
                                return@submit
                            }
                            when (val joined = port.join(code.trim(), joinKey)) {
                                is CommunityResult.Success -> {
                                    code = ""
                                    joinedId = joined.value
                                    verifyJoined(joined.value)
                                }
                                else -> showFailure(joined)
                            }
                        }
                    },
                )
            }
        }
        GroupPanel.MEMBERS -> if (groupId != null) {
            val pending = change
            GroupControlCard(
                title = stringResource(R.string.cis_dorm_group_action_members_and_invite),
                bringIntoViewKey = pending,
            ) {
                val members = roster
                if (pending != null) {
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = XPeachTheme.warnContainer,
                        borderColor = XPeachTheme.onWarnContainer,
                    ) {
                        Text(
                            text = pending.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = XPeachTheme.onWarnContainer,
                        )
                    }
                } else if (members != null) {
                    MemberRoster(members, receipt, !working && enabled, inviteZone) { member, role ->
                        change = MemberChange(member, role, newGroupRequestKey())
                        message = null
                    }
                    if (members.canInvite) {
                        Text(
                            text = stringResource(R.string.cis_dorm_group_validity_label),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        ) {
                            listOf(1L, 24L, 168L).forEach { duration ->
                                XPeachFilterPill(
                                    label = if (duration == 168L) {
                                        stringResource(R.string.cis_dorm_group_validity_7d)
                                    } else {
                                        stringResource(R.string.cis_dorm_group_validity_hours, duration.toInt())
                                    },
                                    selected = hours == duration,
                                    compact = true,
                                    onClick = {
                                        if (!working) {
                                            hours = duration
                                            pendingInvite = null
                                        }
                                    },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = uses,
                            onValueChange = {
                                uses = it
                                pendingInvite = null
                            },
                            label = { Text(stringResource(R.string.cis_dorm_group_max_uses_label)) },
                            enabled = !working,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val maxUses = uses.trim().toIntOrNull()?.takeIf { it in 1..1000 }
                        CampusPrimaryButton(
                            label = stringResource(R.string.cis_dorm_group_action_generate_invite),
                            enabled = enabled && !working && maxUses != null,
                            onClick = {
                                val count = maxUses ?: return@CampusPrimaryButton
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
                            },
                        )
                    }
                } else if (!working) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_dorm_group_action_reload_members),
                        enabled = enabled,
                        onClick = { submit { loadMembers(groupId) } },
                    )
                }
                if (working) {
                    Text(
                        text = stringResource(R.string.cis_dorm_group_working),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                XPeachFeedbackBanner(message = message, tone = XPeachFeedbackTone.DANGER)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                ) {
                    if (pending == null) {
                        CampusTextButton(
                            label = stringResource(R.string.cis_dorm_group_action_done),
                            enabled = !working,
                            onClick = ::close,
                        )
                    } else {
                        CampusTextButton(
                            label = stringResource(R.string.cis_dorm_group_action_cancel),
                            enabled = !working,
                            onClick = {
                                change = null
                                message = null
                            },
                        )
                        CampusPrimaryButton(
                            label = stringResource(R.string.cis_dorm_group_action_confirm),
                            enabled = enabled && !working,
                            onClick = {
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
                            },
                        )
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
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
            .testTag("group-panel"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
        ) {
            XPeachSectionHeader(title = title)
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberRoster(
    roster: GroupMemberRoster,
    receipt: GroupInviteReceipt?,
    enabled: Boolean,
    inviteZone: ZoneId,
    onChange: (GroupMemberInfo, GroupMemberRole?) -> Unit,
) {
    Text(
        text = stringResource(R.string.cis_dorm_group_roster_online_only),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    receipt?.let { invite ->
        val expires = DateTimeFormatter.ofPattern("MM-dd HH:mm z").withZone(inviteZone).format(invite.expiresAt)
        XPeachWell(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Text(
                    text = stringResource(R.string.cis_dorm_group_invite_code_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = XPeachTheme.readablePrimary,
                )
                SelectionContainer {
                    Text(
                        text = invite.code,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = stringResource(R.string.cis_dorm_group_invite_expiry, expires, invite.maxUses),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
    roster.members.forEach { member ->
        XPeachWell(
            modifier = Modifier.fillMaxWidth(),
            containerColor = XPeachTheme.elevatedWellColor,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Text(
                    text = member.label + " · " + member.role.label +
                        if (member.isSelf) stringResource(R.string.cis_dorm_group_self_suffix) else "",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                ) {
                    roster.rolesFor(member).forEach { role ->
                        CampusTextButton(
                            label = if (role == GroupMemberRole.OWNER) {
                                stringResource(R.string.cis_dorm_group_action_transfer_owner)
                            } else {
                                stringResource(R.string.cis_dorm_group_action_set_role, role.label)
                            },
                            enabled = enabled,
                            onClick = { onChange(member, role) },
                        )
                    }
                    if (member.isSelf || roster.canRemove(member)) {
                        CampusTextButton(
                            label = stringResource(
                                if (member.isSelf) R.string.cis_dorm_group_action_leave
                                else R.string.cis_dorm_group_action_remove_member,
                            ),
                            enabled = enabled,
                            onClick = { onChange(member, null) },
                        )
                    }
                }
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
