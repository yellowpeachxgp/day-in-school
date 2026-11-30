package cn.edu.haut.campus.core.database

import android.content.Context
import android.util.AtomicFile
import cn.edu.haut.campus.core.campusservices.CloudTokenSecureVault
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** 单条短期授权待办。只在本机无备份目录保存经 Keystore 密封的兑换数据和发起归属。 */
class CloudBrowserPendingStore(context: Context) {
    class Pending(
        val transactionId: String,
        val verifier: String,
        val expiresAtEpochMillis: Long,
        val owner: CloudLoginScope
    )

    private val slot = AtomicFile(File(context.noBackupFilesDir, "cloud_browser_pending.v1"))
    private val vault = CloudTokenSecureVault(
        context, prefsName = "haut_cloud_browser_vault", keyAlias = "cn.edu.haut.campus.cloud.browser.pending.v1"
    )

    fun save(pending: Pending) {
        val owner = pending.owner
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
        val output = slot.startWrite()
        try {
            output.write(sealed.toByteArray(Charsets.UTF_8))
            slot.finishWrite(output)
        } catch (failure: Exception) {
            slot.failWrite(output)
            throw failure
        }
        if (read() != sealed) throw IOException("未能保存浏览器登录待办")
    }

    fun restore(nowEpochMillis: Long): Pending? {
        val sealed = try {
            read()
        } catch (_: IOException) {
            clear()
            return null
        } ?: return null
        val pending = runCatching {
            val payload = JSONObject(vault.unseal(sealed))
            Pending(
                transactionId = payload.getString("txn"),
                verifier = payload.getString("verifier"),
                expiresAtEpochMillis = payload.getLong("expires"),
                owner = CloudLoginScope(
                    payload.getString("profile"),
                    payload.getLong("profile_gen"),
                    payload.getLong("cloud_gen"),
                    payload.optString("recovery").takeIf { it.isNotEmpty() }
                )
            )
        }.getOrNull()
        if (pending != null && pending.expiresAtEpochMillis > nowEpochMillis &&
            pending.transactionId.isNotBlank() && pending.verifier.isNotBlank() && pending.owner.profileId.isNotBlank()
        ) return pending
        clear()
        return null
    }

    /** 领取前撤掉落盘凭据；遇文件系统拒绝删除时，撤销这类待办专用的密封密钥。 */
    fun clear(): Boolean = runCatching {
        slot.delete()
        val base = slot.baseFile
        !base.exists() && !File(base.path + ".bak").exists() && !File(base.path + ".new").exists()
    }.getOrDefault(false) || vault.deleteSealingKey()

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
    } catch (_: FileNotFoundException) {
        null
    }

    private companion object {
        const val MAX_SIZE = 8192
    }
}
