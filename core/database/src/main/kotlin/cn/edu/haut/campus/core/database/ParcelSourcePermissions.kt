package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.ParcelAuthorityStatus
import cn.edu.haut.campus.core.campusservices.ParcelHubEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// 旧版连接表只作为历史记录。保留原始行供用户移除，重新计算当前可用状态，绝不由旧状态恢复许可。
internal fun Flow<List<ParcelSourceConnectionEntity>>.withCurrentParcelPermissions() = map { connections ->
    connections.map { connection ->
        val id = when (connection.providerId) {
            "manual_sms_parser" -> ParcelHubEngine.NOTIFICATION
            else -> connection.providerId
        }
        val spec = ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX[id]
        val authority = spec?.authorityStatus ?: ParcelAuthorityStatus.DISABLED
        val available = spec?.allowClientImport == true || ParcelHubEngine.syncProviders.any { it.providerId == id }
        connection.copy(
            providerId = id,
            authorityStatus = authority.name,
            status = if (available || connection.status == "REVOKED") connection.status else "DISABLED"
        )
    }
}

internal fun ParcelItemEntity.localInputProvider(): String? {
    val metadata = runCatching { org.json.JSONObject(fieldProvenanceJson) }.getOrNull() ?: return null
    if (metadata.optLong("updated_at", -1L) != updatedAtEpochMillis) return null
    return metadata.optString("provider_id").takeIf {
        it == ParcelHubEngine.MANUAL || it == ParcelHubEngine.NOTIFICATION
    }
}

internal fun ParcelItemEntity.withLocalInputSources(previous: ParcelItemEntity?, source: String): ParcelItemEntity {
    val known = ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX
    val ids = linkedSetOf(source)
    val history = previous?.let { runCatching { org.json.JSONArray(it.sourcesJson) }.getOrNull() }
    if (history != null) {
        for (index in 0 until history.length()) {
            when (val id = history.optJSONObject(index)?.optString("provider_id") ?: history.optString(index)) {
                "MANUAL" -> ids.add(ParcelHubEngine.MANUAL)
                "manual_sms_parser" -> ids.add(ParcelHubEngine.NOTIFICATION)
                else -> if (id in known || id == "parcel.cloud-sync") ids.add(id)
            }
        }
    }
    val sources = org.json.JSONArray()
    for (id in ids) {
        val row = org.json.JSONObject().put("provider_id", id)
        known[id]?.let { row.put("priority", it.sourcePriority) }
        sources.put(row)
    }
    // 只继承来源标识，旧连接的账号、手机号和任意附加字段不随手动补全复制。
    return copy(sourcesJson = sources.toString())
}
