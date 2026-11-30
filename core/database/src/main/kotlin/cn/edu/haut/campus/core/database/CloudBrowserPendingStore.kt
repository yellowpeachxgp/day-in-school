package cn.edu.haut.campus.core.database

import android.content.Context
import android.util.AtomicFile
import cn.edu.haut.campus.core.campusservices.CloudTokenSecureVault
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/** 单条短期授权待办。归属摘要用于定位档案密钥，完整归属和兑换数据只存在于密文。 */
class CloudBrowserPendingStore(context: Context) {
    class Pending(
        val transactionId: String,
        val verifier: String,
        val expiresAtEpochMillis: Long,
        val owner: CloudLoginScope
    )

    private class Envelope(val scope: String?, val sealed: String)

    private class Fragment(val file: File, val ownerScope: String, val legacy: Boolean = false)

    private val app = context.applicationContext
    private val directory = app.noBackupFilesDir
    private val slot = AtomicFile(File(directory, "cloud_browser_pending.v1"))
    private val revocation = AtomicFile(File(directory, "cloud_browser_pending.revoked.v1"))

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
        writeAtomically(slot, encoded)
    }

    fun restore(nowEpochMillis: Long): Pending? = synchronized(storageLock) {
        val envelope = try {
            readEnvelope()
        } catch (_: IOException) {
            return@synchronized null
        } ?: return@synchronized null
        val cancelled = try {
            revocationFingerprint() == fingerprint(envelope)
        } catch (_: IOException) {
            return@synchronized null
        }
        val pending = decode(envelope)
        if (!cancelled && pending != null && pending.expiresAtEpochMillis > nowEpochMillis) return@synchronized pending
        // 已撤销待办在恢复时可补清理，失败也不会再开放兑换。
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
        val fingerprint = fingerprint(envelope)
        val recorded = try {
            val existing = revocationFingerprint()
            if (claiming) {
                if (existing == fingerprint) return@synchronized false
            } else if (existing != fingerprint) {
                // 先持久记录撤销意图，再尝试删除旧密文或撤销密钥。
                writeAtomically(revocation, fingerprint)
            }
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
        recorded && remove(envelope, current)
    }

    /** 擦除须实际回收密文及密钥。登记留到两者都成功以后，失败可重试。 */
    internal fun wipeProfile(profileId: String) {
        synchronized(storageLock) {
            val scope = scope(profileId)
            val marker = registration(scope)
            val legacyMarker = registration("legacy.$scope")
            // 原样核对所有片段。擦除不能用 AtomicFile.openRead 自动处置另一档的 .new 或备份。
            val fragments = atomicFiles(slot).filter(File::exists).map(::readFragment)
            val owned = fragments.filter { it.ownerScope == scope }
            if (owned.any { it.legacy }) register(legacyMarker)
            if (owned.any { !it.legacy } && !marker.exists()) register(marker)
            if (owned.isNotEmpty()) {
                val removed = if (owned.size == fragments.size) deleteFiles()
                else owned.all { it.file.delete() || !it.file.exists() }
                if (!removed) throw IOException("无法清理当前档案的浏览器登录待办")
            }
            if (marker.exists()) removeRegisteredKey(scope, marker)
            if (legacyMarker.exists()) {
                if (fragments.any { it.legacy && it.ownerScope != scope }) {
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
        val removed = atomicFiles(slot).none(File::exists)
        if (removed) runCatching { revocation.delete() }
        removed
    }.getOrDefault(false)

    private fun atomicFiles(file: AtomicFile): List<File> {
        val base = file.baseFile
        return listOf(base, File(base.path + ".new"), File(base.path + ".bak"))
    }

    private fun readFragment(file: File): Fragment {
        val raw = file.inputStream().use(::readContents)
        val header = raw.substringBefore(':')
        // 截断密文的完整归属头也能定位密钥及清理片段。
        if (header.matches(SCOPE_FORMAT)) return Fragment(file, header)
        if (raw.startsWith(CloudTokenSecureVault.SEALED_PREFIX)) {
            val owner = decode(Envelope(null, raw))?.owner
            if (owner != null) return Fragment(file, scope(owner.profileId), legacy = true)
        }
        throw IOException("无法确认浏览器登录待办片段归属")
    }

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

    private fun fingerprint(envelope: Envelope) = cloudUnlinkDigest(
        "cloud_browser_revocation", envelope.scope, envelope.sealed
    )

    private fun revocationFingerprint(): String? = read(revocation)?.also {
        if (!it.matches(SCOPE_FORMAT)) throw IOException("浏览器撤销记录无效")
    }

    private fun writeAtomically(file: AtomicFile, value: String) {
        val output = file.startWrite()
        try {
            output.write(value.toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (failure: Exception) {
            file.failWrite(output)
            throw failure
        }
        if (read(file) != value) throw IOException("未能提交浏览器登录存储")
    }

    private fun read(file: AtomicFile = slot): String? = try {
        file.openRead().use(::readContents)
    } catch (failure: FileNotFoundException) {
        val base = file.baseFile
        if (base.exists() || File(base.path + ".bak").exists()) throw failure
        null
    }

    private fun readContents(input: InputStream): String {
        val bytes = ByteArray(MAX_SIZE + 1)
        var used = 0
        while (used < bytes.size) {
            val count = input.read(bytes, used, bytes.size - used)
            if (count < 0) break
            used += count
        }
        if (used > MAX_SIZE) throw IOException("浏览器登录待办无效")
        return bytes.decodeToString(endIndex = used)
    }

    private companion object {
        const val MAX_SIZE = 8192
        const val KEY_ALIAS = "cn.edu.haut.campus.cloud.browser.pending.v1"
        val SCOPE_FORMAT = Regex("[a-f0-9]{64}")
        val storageLock = Any()
    }
}
