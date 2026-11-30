package cn.edu.haut.campus.core.community

import cn.edu.haut.campus.core.model.json.JsonValue

/** 群组离线投影。显式构造持久化字段，在线响应不经过这里。 */
internal data class CommunityOfflineGroupSnapshot(
    val data: JsonValue,
    val nextCursor: String?,
) {
    fun envelope(operationId: String): CommunityEnvelope {
        // 离线时不持有原始请求追踪字段。沿用领域读取所需的成功封装。
        val code = if (operationId == CommunityOperation.LIST_GROUPS.operationId) "GROUPS_LISTED" else "GROUP_OK"
        val requestId = "community-cache"
        val meta = JsonValue.Obj(buildMap {
            put("api_version", JsonValue.Str("v1"))
            put("request_id", JsonValue.Str(requestId))
            nextCursor?.let { put("next_cursor", JsonValue.Str(it)) }
        })
        val raw = JsonValue.Obj(mapOf(
            "ok" to JsonValue.Bool(true),
            "code" to JsonValue.Str(code),
            "request_id" to JsonValue.Str(requestId),
            "meta" to meta,
            "data" to data,
        ))
        return CommunityEnvelope(true, code, requestId, data, meta, raw)
    }
}

internal fun projectOfflineGroupSnapshot(
    operationId: String,
    path: String,
    data: JsonValue?,
    nextCursor: String?,
): CommunityOfflineGroupSnapshot? {
    return when (operationId) {
        CommunityOperation.LIST_GROUPS.operationId -> {
            if (path != "/api/v1/groups") return null
            val groups = data?.asArrOrNull?.items?.map { projectGroup(it) ?: return null } ?: return null
            // 服务端列表游标等于本页最后一个群组 ID。任意其他元数据均不进入文件。
            val cursor = nextCursor?.takeIf { it == groups.lastOrNull()?.str("group_id") }
            CommunityOfflineGroupSnapshot(JsonValue.Arr(groups), cursor)
        }
        CommunityOperation.GET_GROUP.operationId -> {
            val group = projectGroup(data) ?: return null
            if (path != "/api/v1/groups/" + group.str("group_id")) return null
            CommunityOfflineGroupSnapshot(group, null)
        }
        else -> null
    }
}

private fun projectGroup(value: JsonValue?): JsonValue.Obj? {
    val group = value?.asObjOrNull ?: return null
    val groupId = group.str("group_id")?.takeIf(groupIdPattern::matches) ?: return null
    val schoolId = group.str("school_id")?.takeIf { it.isNotBlank() } ?: return null
    val type = group.str("type")?.takeIf { it in offlineGroupTypes } ?: return null
    val name = group.str("name")?.takeIf { it.isNotBlank() } ?: return null
    val status = group.str("status")?.takeIf { it == "ACTIVE" || it == "ARCHIVED" } ?: return null
    val memberCount = group.obj("member_count")?.intOrNull()?.takeIf { it >= 0 } ?: return null
    val myRole = group.str("my_role")?.takeIf { it in offlineGroupRoles } ?: return null
    return JsonValue.Obj(mapOf(
        "group_id" to JsonValue.Str(groupId),
        "school_id" to JsonValue.Str(schoolId),
        "type" to JsonValue.Str(type),
        "name" to JsonValue.Str(name),
        "status" to JsonValue.Str(status),
        "member_count" to JsonValue.Num(memberCount.toString()),
        "my_role" to JsonValue.Str(myRole),
    ))
}

private val groupIdPattern = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
private val offlineGroupTypes = setOf("study", "dorm", "club", "project")
private val offlineGroupRoles = GroupMemberRole.entries.map { it.name }.toSet()
