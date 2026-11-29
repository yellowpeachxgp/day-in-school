package cn.edu.haut.campus.core.community

import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Instant

enum class GroupMemberRole(val label: String) {
    OWNER("群主"),
    ADMIN("管理员"),
    MEMBER("成员");

    val canManage: Boolean get() = this != MEMBER
}

/** 只用于当前已打开的管理界面，不向 UI 暴露云账号标识或共享级别。 */
data class GroupMemberInfo(
    val memberId: String,
    val label: String,
    val role: GroupMemberRole,
    val isSelf: Boolean,
) {
    override fun toString(): String = "群成员（" + role.label + "）"
}

data class GroupMemberRoster(val members: List<GroupMemberInfo>) {
    val ownRole: GroupMemberRole? get() = members.singleOrNull { it.isSelf }?.role
    val canInvite: Boolean get() = ownRole?.canManage == true

    fun rolesFor(member: GroupMemberInfo): List<GroupMemberRole> {
        if (!canInvite || member.isSelf || member.role == GroupMemberRole.OWNER) return emptyList()
        return GroupMemberRole.entries.filter { role ->
            role != member.role && (role != GroupMemberRole.OWNER || ownRole == GroupMemberRole.OWNER)
        }
    }

    fun canRemove(member: GroupMemberInfo): Boolean =
        !member.isSelf && canInvite && member.role != GroupMemberRole.OWNER
}

data class GroupInviteReceipt(val code: String, val expiresAt: Instant, val maxUses: Int) {
    override fun toString(): String = "群组邀请（有效期至 " + expiresAt + "，限 " + maxUses + " 次）"
}

data class JoinedGroupSummary(val id: String, val name: String, val type: String)

interface GroupMembershipPort {
    suspend fun roster(groupId: String): CommunityResult<GroupMemberRoster>
    suspend fun invite(groupId: String, expiresAt: Instant, maxUses: Int, key: String): CommunityResult<GroupInviteReceipt>
    suspend fun join(code: String, key: String): CommunityResult<String>
    suspend fun joinedGroup(groupId: String): CommunityResult<JoinedGroupSummary>
    suspend fun changeRole(groupId: String, memberId: String, role: GroupMemberRole, key: String): CommunityResult<Unit>
    suspend fun remove(groupId: String, memberId: String, key: String): CommunityResult<Unit>
}

internal class CommunityGroupMembership(
    private val client: CommunityClient,
    private val schoolId: String,
    private val selfId: String,
    private val isCurrent: suspend () -> Boolean,
) : GroupMembershipPort {
    override suspend fun roster(groupId: String): CommunityResult<GroupMemberRoster> = typed {
        var cursor: String? = null
        val seen = mutableSetOf<String>()
        val members = mutableListOf<GroupMemberInfo>()
        do {
            val page = client.listGroupMembers(groupId, cursor = cursor, limit = 100)
            if (page !is CommunityResult.Success) return@typed page.failure()
            val rows = requireNotNull(page.value.data?.asArrOrNull).items
            for (row in rows) {
                val member = requireNotNull(row.asObjOrNull)
                requireMemberScope(member, groupId)
                members += GroupMemberInfo(
                    memberId = requireUuid(member.field("member_id"), "member_id"),
                    label = member.str("display_name")?.takeIf { it.isNotBlank() } ?: "群成员",
                    role = GroupMemberRole.valueOf(member.field("role")),
                    isSelf = member.str("cloud_user_id") == selfId,
                )
            }
            cursor = page.value.meta.str("next_cursor")
            require(cursor == null || seen.add(cursor)) { "成员列表游标重复" }
            if (cursor == null) {
                val roster = GroupMemberRoster(members.distinctBy { it.memberId })
                require(roster.ownRole != null) { "当前成员关系不可核验" }
                return@typed page.withValue(roster)
            }
        } while (isCurrent())
        CommunityResult.AuthenticationRequired
    }

    override suspend fun invite(groupId: String, expiresAt: Instant, maxUses: Int, key: String) = typed {
        client.createGroupInvite(groupId, CreateGroupInviteRequest(expiresAt.toString(), maxUses), key)
            .mapData { data ->
                require(data.str("group_id") == groupId && data.str("school_id") == schoolId)
                GroupInviteReceipt(
                    code = requireGroupInviteCode(data.field("code")),
                    expiresAt = Instant.parse(data.field("expires_at")),
                    maxUses = requireNotNull(data.obj("max_uses")?.intOrNull()),
                )
            }
    }

    override suspend fun join(code: String, key: String): CommunityResult<String> = typed {
        val normalized = try {
            requireGroupInviteCode(code.trim())
        } catch (_: IllegalArgumentException) {
            return@typed groupFailure("GROUP_INVITE_INVALID", "请输入有效的邀请码")
        }
        client.acceptGroupInvite(normalized, key).mapData { member ->
            val groupId = requireUuid(member.field("group_id"), "group_id")
            requireMemberScope(member, groupId)
            require(member.str("cloud_user_id") == selfId)
            groupId
        }
    }

    override suspend fun joinedGroup(groupId: String) = typed {
        client.getGroup(groupId).mapData { group ->
            require(group.str("group_id") == groupId && group.str("school_id") == schoolId && group.str("status") == "ACTIVE")
            JoinedGroupSummary(groupId, group.field("name"), group.field("type"))
        }
    }

    override suspend fun changeRole(groupId: String, memberId: String, role: GroupMemberRole, key: String) = typed {
        client.updateGroupMember(groupId, memberId, UpdateGroupMemberRequest(role = role.name), key).mapData { member ->
            requireMemberScope(member, groupId)
            require(member.str("member_id") == memberId && member.str("role") == role.name)
        }
    }

    override suspend fun remove(groupId: String, memberId: String, key: String) = typed {
        client.removeGroupMember(groupId, memberId, key).mapData { ack ->
            require(ack.str("group_id") == groupId && ack.str("member_id") == memberId && ack.obj("ended")?.boolOrNull() == true)
        }
    }

    private fun requireMemberScope(member: JsonValue.Obj, groupId: String) {
        require(member.str("group_id") == groupId && member.str("school_id") == schoolId && member.str("status") == "ACTIVE")
    }

    private suspend fun <T> typed(block: suspend () -> CommunityResult<T>): CommunityResult<T> {
        if (!isCurrent()) return CommunityResult.AuthenticationRequired
        val result = try {
            block()
        } catch (_: IllegalArgumentException) {
            groupFailure("GROUP_RESPONSE_INVALID", "无法核验群组响应，请刷新后重试")
        } catch (_: java.time.format.DateTimeParseException) {
            groupFailure("GROUP_RESPONSE_INVALID", "无法核验群组响应，请刷新后重试")
        }
        return if (isCurrent()) result else CommunityResult.AuthenticationRequired
    }
}

private fun groupFailure(code: String, message: String) =
    CommunityResult.Failure(CommunityError(CommunityErrorKind.CONTRACT, code, message))

private fun JsonValue.Obj.field(name: String): String = requireNotNull(str(name)?.takeIf { it.isNotBlank() })

private fun <T> CommunityResult<CommunityEnvelope>.mapData(transform: (JsonValue.Obj) -> T): CommunityResult<T> =
    when (this) {
        is CommunityResult.Success -> if (staleness == Staleness.FRESH) {
            withValue(transform(requireNotNull(value.data?.asObjOrNull)))
        } else {
            groupFailure("GROUP_REQUIRES_ONLINE", "当前需要在线核验群组")
        }
        else -> failure()
    }

private fun <T> CommunityResult.Success<CommunityEnvelope>.withValue(value: T) =
    CommunityResult.Success(value, provenance, staleness, cachedAtEpochMillis, cacheFallbackReason)

private fun CommunityResult<CommunityEnvelope>.failure(): CommunityResult<Nothing> = when (this) {
    is CommunityResult.Failure -> this
    is CommunityResult.Disabled -> this
    CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
    CommunityResult.NotEnabled -> CommunityResult.NotEnabled
    is CommunityResult.Success -> error("成功回执须投影为类型化结果")
}

/** 只显示已知错误的本地文案，服务端原始成员资料与邀请码不进入提示。 */
fun groupMembershipMessage(result: CommunityResult<*>): String = when (result) {
    CommunityResult.AuthenticationRequired -> "请重新进入页面并确认当前校园云登录"
    is CommunityResult.Failure -> when (result.error.code) {
        "GROUP_INVITE_INVALID" -> "邀请码无效或已撤销"
        "GROUP_INVITE_EXPIRED" -> "邀请码已过期，请向群主索取新的邀请码"
        "GROUP_INVITE_EXHAUSTED" -> "邀请码已达使用次数上限"
        "GROUP_ALREADY_MEMBER" -> "你已经是该群组的成员"
        "GROUP_LAST_OWNER_REQUIRED" -> "最后一位群主须先转让群主角色"
        "SCHOOL_SCOPE_MISMATCH", "CAMPUS_BINDING_REQUIRED" -> "请确认当前校园身份与群组属于同一学校"
        "GROUP_PERMISSION_DENIED" -> "当前成员角色无权执行此操作"
        "GROUP_NOT_FOUND", "GROUP_MEMBER_NOT_FOUND" -> "群组或成员关系已变化，请刷新"
        "GROUP_REQUIRES_ONLINE", "NETWORK_UNAVAILABLE" -> "请联网后重试，成员资料仅在线可用"
        "STORAGE_COMMIT_UNKNOWN" -> "请求结果待确认，可以重试本次操作"
        else -> "群组操作未能确认，请刷新或重试"
    }
    else -> "群组管理暂不可用"
}
