package cn.edu.haut.campus.core.database

import android.content.Context
import android.util.AtomicFile
import cn.edu.haut.campus.core.campusservices.CloudTokenSecureVault
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** 短期授权待办按档案分区，同一档案的原子写残片也留在该分区。 */
class CloudBrowserPendingStore(context: Context, private val profileId: String) {
    class Pending(
        val transactionId: String,
        val verifier: String,
        val expiresAtEpochMillis: Long,
        val owner: CloudLoginScope
    )

    private val app = context.applicationContext
    private val directory = File(
        File(app.noBackupFilesDir, "cloud_browser_pending"),
        isolatedAccountStoragePartition(profileId).preferencesName
    )
    private val slot = AtomicFile(File(directory, "pending.v1"))
    private val revocation = AtomicFile(File(directory, "revoked.v1"))
    private val vault by lazy {
        val scope = cloudUnlinkDigest("cloud_browser_pending", profileId)
        CloudTokenSecureVault(app, prefsName = "haut_cloud_browser_vault", keyAlias = "$KEY_ALIAS.$scope")
    }

    fun save(pending: Pending) = synchronized(storageLock) {
        val owner = pending.owner
        require(owner.profileId == profileId) { "浏览器待办档案不匹配" }
        // 创建分区先于生成密钥。中断后可直接定位密钥登记及所有原子文件片段。
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("无法登记浏览器授权密钥")
        val payload = JSONObject()
            .put("txn", pending.transactionId)
            .put("verifier", pending.verifier)
            .put("expires", pending.expiresAtEpochMillis)
            .put("profile", owner.profileId)
            .put("profile_gen", owner.profileGeneration)
            .put("cloud_gen", owner.cloudGeneration)
            .put("recovery", owner.recoveryStamp)
        val sealed = vault.seal(payload.toString())
        check(sealed.length <= MAX_SIZE) { "浏览器登录待办过长" }
        writeAtomically(slot, sealed)
    }

    fun restore(nowEpochMillis: Long): Pending? = synchronized(storageLock) {
        val sealed = try {
            read(slot)
        } catch (_: IOException) {
            return@synchronized null
        } ?: return@synchronized null
        val cancelled = try {
            revocationFingerprint() == fingerprint(sealed)
        } catch (_: IOException) {
            return@synchronized null
        }
        val pending = if (cancelled) null else decode(sealed)
        if (pending != null && pending.expiresAtEpochMillis > nowEpochMillis) return@synchronized pending
        // 已撤销待办在恢复时可补清理，失败也不会再开放兑换。
        removePending()
        null
    }

    fun discard(expected: Pending): Boolean = clear(expected, claiming = false)

    fun claim(expected: Pending): Boolean = clear(expected, claiming = true)

    private fun clear(expected: Pending, claiming: Boolean): Boolean = synchronized(storageLock) {
        if (expected.owner.profileId != profileId) return@synchronized false
        val sealed = try {
            read(slot)
        } catch (_: IOException) {
            return@synchronized false
        } ?: return@synchronized !claiming && deletePending()
        val current = decode(sealed) ?: return@synchronized false
        if (current.transactionId != expected.transactionId || current.owner != expected.owner) return@synchronized !claiming
        val fingerprint = fingerprint(sealed)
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
        recorded && removePending()
    }

    /** 整个分区都属于目标档案。清理成功后才移除密钥登记的目录，失败可重试。 */
    internal fun wipe() = synchronized(storageLock) {
        if (!directory.exists()) return@synchronized
        if (!deleteAtomicFiles(slot) || !deleteAtomicFiles(revocation)) {
            throw IOException("无法清理当前档案的浏览器登录待办")
        }
        if (!vault.deleteSealingKey() || (!directory.delete() && directory.exists())) {
            throw IOException("无法回收当前档案的浏览器授权密钥")
        }
    }

    private fun removePending(): Boolean = deletePending() || vault.deleteSealingKey()

    private fun deletePending(): Boolean {
        val removed = deleteAtomicFiles(slot)
        if (removed) deleteAtomicFiles(revocation)
        return removed
    }

    private fun deleteAtomicFiles(file: AtomicFile): Boolean = runCatching {
        file.delete()
        val base = file.baseFile
        !base.exists() && !File(base.path + ".new").exists() && !File(base.path + ".bak").exists()
    }.getOrDefault(false)

    private fun decode(sealed: String): Pending? = runCatching {
        val payload = JSONObject(vault.unseal(sealed))
        val pending = Pending(
            transactionId = payload.getString("txn"),
            verifier = payload.getString("verifier"),
            expiresAtEpochMillis = payload.getLong("expires"),
            owner = CloudLoginScope(
                payload.getString("profile"), payload.getLong("profile_gen"), payload.getLong("cloud_gen"),
                payload.optString("recovery").takeIf { it.isNotEmpty() }
            )
        )
        require(pending.owner.profileId == profileId && pending.transactionId.isNotBlank() && pending.verifier.isNotBlank())
        pending
    }.getOrNull()

    private fun fingerprint(sealed: String) = cloudUnlinkDigest("cloud_browser_revocation", sealed)

    private fun revocationFingerprint(): String? = read(revocation)?.also {
        if (!it.matches(FINGERPRINT_FORMAT)) throw IOException("浏览器撤销记录无效")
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

    private fun read(file: AtomicFile): String? = try {
        file.openRead().use { input ->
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
        val base = file.baseFile
        if (base.exists() || File(base.path + ".bak").exists()) throw failure
        null
    }

    private companion object {
        const val MAX_SIZE = 8192
        const val KEY_ALIAS = "cn.edu.haut.campus.cloud.browser.pending.v1"
        val FINGERPRINT_FORMAT = Regex("[a-f0-9]{64}")
        val storageLock = Any()
    }
}
