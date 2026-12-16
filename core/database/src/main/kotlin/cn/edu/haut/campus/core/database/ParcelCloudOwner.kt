package cn.edu.haut.campus.core.database

import java.security.MessageDigest
import org.json.JSONObject

/** 归属随运单来源保存。不把存量运单推定为新登录账号的数据。 */
private const val OWNER = "parcel_cloud_owner_v1"

private fun parcelOwnerTag(account: String?): String? {
    val id = account?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return MessageDigest.getInstance("SHA-256").digest("parcel-owner:$id".toByteArray())
        .joinToString("") { "%02x".format(it) }
}

internal fun ParcelItemEntity.parcelOwner(): String? =
    runCatching { JSONObject(fieldProvenanceJson).opt(OWNER) as? String }.getOrNull()

internal fun ParcelItemEntity.belongsToParcelAccount(account: String): Boolean =
    parcelOwnerTag(account)?.let { it == parcelOwner() } == true

internal fun JSONObject.withParcelOwner(previous: ParcelItemEntity?, account: String?): String {
    val tag = if (previous == null) parcelOwnerTag(account) else previous.parcelOwner()
    if (tag != null) put(OWNER, tag)
    return toString()
}

/** 本机来源归档案所有。旧云端记录没有可靠归属时，不向任一新绑定身份展示。 */
internal fun ParcelItemEntity.visibleToParcelAccount(account: String?): Boolean {
    val data = runCatching { JSONObject(fieldProvenanceJson) }.getOrNull() ?: return false
    if (data.has(OWNER)) return belongsToParcelAccount(account.orEmpty())
    return data.optString("provider_id") != "parcel.cloud-sync" && !sourcesJson.contains("parcel.cloud-sync")
}
