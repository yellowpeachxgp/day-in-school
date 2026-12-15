package cn.edu.haut.campus.core.packages.v2

import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.PackageError
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.crypto.Ed25519
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import java.util.Base64
import java.util.UUID

/** 仅暴露审核所需的信息。目录签发者和插件发布者使用不同的信任清单。 */
data class ExtensionPublisherInfo(
    val publisherId: String,
    val schoolId: String,
    val issuerId: String,
    val version: Int,
    val fingerprint: String,
    val pluginIds: List<String>,
    val revoked: Boolean
)

data class ExtensionPublisherSnapshot(
    val records: List<ExtensionPublisherInfo>,
    val unreadable: Boolean
)

class ExtensionPublisherReview internal constructor(
    val previous: ExtensionPublisherInfo?,
    val candidate: ExtensionPublisherInfo,
    internal val document: JsonValue.Obj,
    internal val owner: ExtensionPluginInstaller,
    internal val revision: Long
)

internal class PublisherRecord(
    val info: ExtensionPublisherInfo,
    val key: ByteArray,
    val document: JsonValue.Obj,
    val grantId: String?
) {
    fun permits(pluginId: String): Boolean =
        !info.revoked && grantId != null && pluginId in info.pluginIds

    fun persist(grant: String?): JsonValue.Obj = JsonValue.Obj(
        mapOf("document" to document, "grant" to (grant?.let { JsonValue.Str(it) } ?: JsonValue.Null))
    )
}

/**
 * 每个文件是一条由宿主目录签发者离线签名的记录。包内可选公钥不参与信任决定。
 * 授权标识只在同一公钥且范围未收窄时延续，撤销或换钥后旧安装的权限不能复活。
 */
internal class ExtensionPublisherDirectory(
    private val store: ExtensionPluginFileStore,
    private val builtIns: PublisherKeyRegistry,
    private val issuers: PublisherKeyRegistry?
) {
    val configured: Boolean get() = issuers != null

    // 单条损坏不应阻止用户撤销其他仍有效的发布者。验签和版本比较始终按标识重读原件。
    fun list(school: String): ExtensionPublisherSnapshot {
        val documents = store.publisherDocuments(school)
        val valid = documents.mapNotNull { document ->
            document?.let { runCatching { read(it, school).info }.getOrNull() }
        }
        return ExtensionPublisherSnapshot(valid.sortedBy { it.publisherId }, valid.size != documents.size)
    }

    fun find(school: String, id: String): PublisherRecord? =
        store.publisherDocument(school, id)?.let {
            read(it, school).also { record -> checkTrust(record.info.publisherId == id) }
        }

    private fun read(stored: JsonValue.Obj, school: String): PublisherRecord {
        val document = stored.obj("document") as? JsonValue.Obj ?: rejectTrust()
        val grant = when (val value = stored.obj("grant")) {
            JsonValue.Null -> null
            is JsonValue.Str -> value.value.also { checkTrust(it.length == 36) }
            else -> rejectTrust()
        }
        return verify(document, school, grant, stored = true)
    }

    fun review(owner: ExtensionPluginInstaller, school: String, bytes: ByteArray): ExtensionPublisherReview {
        if (bytes.size > MAX_DOCUMENT_BYTES) throw PackageException(PackageError.SIZE_LIMIT_EXCEEDED, "目录记录过大")
        val document = Json.parse(bytes.decodeToString(throwOnInvalidSequence = true), MAX_DOCUMENT_BYTES)
            .asObjOrNull ?: rejectTrust()
        val next = verify(document, school, null).info
        val old = find(school, next.publisherId)?.info
        if (old != null && next.version <= old.version) {
            throw PackageException(PackageError.PACKAGE_ID_MISMATCH, "目录版本必须递增")
        }
        return ExtensionPublisherReview(old, next, document, owner, owner.revision.value)
    }

    fun approve(owner: ExtensionPluginInstaller, school: String, review: ExtensionPublisherReview) {
        checkTrust(review.owner === owner && review.revision == owner.revision.value)
        val next = verify(review.document, school, null)
        val old = find(school, next.info.publisherId)
        checkTrust(review.previous == old?.info && review.candidate == next.info)
        checkTrust(old == null || next.info.version > old.info.version)
        val grant = when {
            next.info.revoked -> null
            old != null && !old.info.revoked && old.info.fingerprint == next.info.fingerprint &&
                next.info.pluginIds.containsAll(old.info.pluginIds) -> old.grantId
            else -> UUID.randomUUID().toString()
        }
        store.savePublisherDocument(school, next.info.publisherId, next.persist(grant))
    }

    fun revoke(school: String, reviewed: ExtensionPublisherInfo) {
        val record = find(school, reviewed.publisherId) ?: rejectTrust()
        checkTrust(record.info == reviewed && !reviewed.revoked)
        store.savePublisherDocument(school, reviewed.publisherId, record.persist(null))
    }

    private fun verify(document: JsonValue.Obj, school: String, grant: String?, stored: Boolean = false): PublisherRecord {
        checkTrust(document.fields.keys == FIELDS && document.str("format") == FORMAT)
        val issuerId = document.str("issuer_id") ?: rejectTrust()
        val authorities = issuers ?: rejectTrust()
        val issuer = authorities.keyFor(issuerId) ?: rejectTrust()
        val signature = Base64.getDecoder().decode(document.str("signature_base64") ?: rejectTrust())
        val unsigned = document.copy(fields = document.fields - "signature_base64")
        val payload = (FORMAT + "\n" + Json.canonical(unsigned)).toByteArray()
        checkTrust(Ed25519.verify(issuer, payload, signature))
        if (school.isBlank() || document.str("school_id") != school) {
            throw PackageException(PackageError.TARGET_MISMATCH, "目录与当前学校不匹配")
        }
        val id = document.str("publisher_id") ?: rejectTrust()
        checkTrust(ID.matches(id) && builtIns.keyFor(id) == null && authorities.keyFor(id) == null)
        val key = ExtensionPublicKeyCodec.spkiBase64ToRaw(document.str("public_key_spki_base64") ?: rejectTrust())
        checkTrust(listOf(builtIns, authorities).none { keys ->
            keys.publishers.any { key.contentEquals(keys.keyFor(it)) }
        })
        val plugins = document.arr("plugin_ids")?.map { it.stringOrNull() ?: rejectTrust() } ?: rejectTrust()
        checkTrust(plugins.size in 1..32 && plugins.distinct().size == plugins.size)
        checkTrust(plugins.all { it.length in 5..120 && PLUGIN.matches(it) })
        val version = (document.obj("version") as? JsonValue.Num)?.literal?.toIntOrNull() ?: rejectTrust()
        checkTrust(version > 0)
        val status = document.str("status")
        checkTrust(status == "ACTIVE" || status == "REVOKED")
        val revoked = status == "REVOKED" || (stored && grant == null)
        val info = ExtensionPublisherInfo(id, school, issuerId, version, Digests.sha256Hex(key), plugins.sorted(), revoked)
        return PublisherRecord(info, key, document, grant)
    }

    private fun checkTrust(condition: Boolean) {
        if (!condition) rejectTrust()
    }

    private fun rejectTrust(): Nothing =
        throw PackageException(PackageError.SIGNATURE_UNTRUSTED_PUBLISHER, "发布者目录未通过验证")

    companion object {
        const val MAX_DOCUMENT_BYTES = 16 * 1024
        private const val FORMAT = "dis-extension-publisher/v1"
        private val ID = Regex("[A-Za-z0-9][A-Za-z0-9_.-]{2,63}")
        private val PLUGIN = Regex("[a-z0-9]+(\\.[a-z0-9-]+)+")
        private val FIELDS = setOf(
            "format", "issuer_id", "publisher_id", "school_id", "version", "plugin_ids",
            "public_key_spki_base64", "status", "signature_base64"
        )
    }
}
