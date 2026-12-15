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
