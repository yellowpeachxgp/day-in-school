package cn.edu.haut.campus.core.database

import android.content.Context
import android.util.AtomicFile
import cn.edu.haut.campus.core.campusservices.CloudTokenSecureVault
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** 单条短期授权待办。归属摘要用于定位档案密钥，完整归属和兑换数据只存在于密文。 */
class CloudBrowserPendingStore(context: Context) {
    class Pending(
        val transactionId: String,
        val verifier: String,
        val expiresAtEpochMillis: Long,
        val owner: CloudLoginScope
    )

    private class Envelope(val scope: String?, val sealed: String)

    private val app = context.applicationContext
    private val directory = app.noBackupFilesDir
    private val slot = AtomicFile(File(directory, "cloud_browser_pending.v1"))

    private fun scope(profileId: String) = cloudUnlinkDigest("cloud_browser_pending", profileId)

    private fun vault(scope: String?) = CloudTokenSecureVault(
        app, prefsName = "haut_cloud_browser_vault",
        keyAlias = if (scope == null) KEY_ALIAS else "$KEY_ALIAS.$scope"
    )

    private fun registration(scope: String) = File(directory, "cloud_browser_key.$scope")
    private fun register(marker: File) {
        if (!marker.createNewFile() && !marker.isFile) throw IOException("无法登记浏览器授权密钥")
    }

    fun save(pending: Pending) = synchronized(storageLock) {
        val owner = pending.owner
        val scope = scope(owner.profileId)
        val payload = JSONObject()
            .put("txn", pending.transactionId)
            .put("verifier", pending.verifier)
            .put("expires", pending.expiresAtEpochMillis)
            .put("profile", owner.profileId)
            .put("profile_gen", owner.profileGeneration)
            .put("cloud_gen", owner.cloudGeneration)
            .put("recovery", owner.recoveryStamp)
        // 密钥生成或待办写入中断时，擦除仍能找到该档案的密钥。
        register(registration(scope))
        val encoded = "$scope:${vault(scope).seal(payload.toString())}"
        check(encoded.length <= MAX_SIZE) { "浏览器登录待办过长" }
        val output = slot.startWrite()
        try {
            output.write(encoded.toByteArray(Charsets.UTF_8))
            slot.finishWrite(output)
        } catch (failure: Exception) {
            slot.failWrite(output)
            throw failure
        }
        if (read() != encoded) throw IOException("未能保存浏览器登录待办")
    }

    fun restore(nowEpochMillis: Long): Pending? = synchronized(storageLock) {
        val envelope = try {
            readEnvelope()
        } catch (_: IOException) {
            return@synchronized null
        } ?: return@synchronized null
        val pending = decode(envelope)
        if (pending != null && pending.expiresAtEpochMillis > nowEpochMillis) return@synchronized pending
        remove(envelope, pending)
        null
    }

    fun discard(expected: Pending): Boolean = clear(expected, claiming = false)

    fun claim(expected: Pending): Boolean = clear(expected, claiming = true)

    private fun clear(expected: Pending, claiming: Boolean): Boolean = synchronized(storageLock) {
        val envelope = try {
            readEnvelope()
        } catch (_: IOException) {
            return@synchronized false
        } ?: return@synchronized !claiming && deleteFiles()
        if (envelope.scope != null && envelope.scope != scope(expected.owner.profileId)) return@synchronized !claiming
        val current = decode(envelope) ?: return@synchronized false
        if (current.transactionId != expected.transactionId || current.owner != expected.owner) return@synchronized !claiming
        remove(envelope, current)
    }

    /** 擦除须实际回收密文及密钥。登记留到两者都成功以后，失败可重试。 */
    internal fun wipeProfile(profileId: String) {
        synchronized(storageLock) {
            val scope = scope(profileId)
            val marker = registration(scope)
            val legacyMarker = registration("legacy.$scope")
            val envelope = readEnvelope()
            val legacyOwner = envelope?.takeIf { it.scope == null }?.let {
                decode(it)?.owner?.profileId ?: throw IOException("无法确认旧浏览器登录待办归属")
            }
            val ownsLegacy = legacyOwner == profileId
            if (ownsLegacy) register(legacyMarker)
            if (envelope?.scope == scope && !marker.exists()) register(marker)
            if ((envelope?.scope == scope || ownsLegacy) && !deleteFiles()) {
                throw IOException("无法清理当前档案的浏览器登录待办")
            }
            if (marker.exists()) removeRegisteredKey(scope, marker)
            if (legacyMarker.exists()) {
                if (envelope != null && envelope.scope == null && !ownsLegacy) {
                    throw IOException("当前档案的旧浏览器授权密钥尚未回收")
                }
                removeRegisteredKey(null, legacyMarker)
            }
        }
    }

    private fun removeRegisteredKey(scope: String?, marker: File) {
        if (!vault(scope).deleteSealingKey() || (!marker.delete() && marker.exists())) {
            throw IOException("无法回收当前档案的浏览器授权密钥")
        }
    }

    private fun remove(envelope: Envelope, pending: Pending?): Boolean {
        if (envelope.scope == null && pending != null) {
            val marker = registration("legacy.${scope(pending.owner.profileId)}")
            if (runCatching { register(marker) }.isFailure) return false
        }
        return deleteFiles() || vault(envelope.scope).deleteSealingKey()
    }

    private fun deleteFiles(): Boolean = runCatching {
        slot.delete()
        val base = slot.baseFile
        !base.exists() && !File(base.path + ".bak").exists() && !File(base.path + ".new").exists()
    }.getOrDefault(false)

    private fun decode(envelope: Envelope): Pending? = runCatching {
        val payload = JSONObject(vault(envelope.scope).unseal(envelope.sealed))
        val pending = Pending(
            transactionId = payload.getString("txn"),
            verifier = payload.getString("verifier"),
            expiresAtEpochMillis = payload.getLong("expires"),
            owner = CloudLoginScope(
                payload.getString("profile"), payload.getLong("profile_gen"), payload.getLong("cloud_gen"),
                payload.optString("recovery").takeIf { it.isNotEmpty() }
            )
        )
        require(pending.transactionId.isNotBlank() && pending.verifier.isNotBlank() && pending.owner.profileId.isNotBlank())
        require(envelope.scope == null || envelope.scope == scope(pending.owner.profileId))
        pending
    }.getOrNull()

    private fun readEnvelope(): Envelope? {
        val raw = read() ?: return null
        if (raw.startsWith(CloudTokenSecureVault.SEALED_PREFIX)) return Envelope(null, raw)
        val scope = raw.substringBefore(':')
        val sealed = raw.substringAfter(':', "")
        if (!scope.matches(SCOPE_FORMAT) || !sealed.startsWith(CloudTokenSecureVault.SEALED_PREFIX)) {
            throw IOException("浏览器登录待办无效")
        }
        return Envelope(scope, sealed)
    }

    private fun read(): String? = try {
        slot.openRead().use { input ->
            val bytes = ByteArray(MAX_SIZE + 1)
            var used = 0
            while (used < bytes.size) {
                val count = input.read(bytes, used, bytes.size - used)
                if (count < 0) break
                used += count
            }
            if (used > MAX_SIZE) throw IOException("浏览器登录待办无效")
            bytes.decodeToString(endIndex = used)
        }
    } catch (failure: FileNotFoundException) {
        val base = slot.baseFile
        if (base.exists() || File(base.path + ".bak").exists()) throw failure
        null
    }

    private companion object {
        const val MAX_SIZE = 8192
        const val KEY_ALIAS = "cn.edu.haut.campus.cloud.browser.pending.v1"
        val SCOPE_FORMAT = Regex("[a-f0-9]{64}")
        val storageLock = Any()
    }
}
