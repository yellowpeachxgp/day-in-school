package cn.edu.haut.campus.core.database

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

data class CloudLoginScope(
    val profileId: String,
    val profileGeneration: Long,
    val cloudGeneration: Long,
    internal val recoveryStamp: String? = null
) {
    override fun toString() = "CloudLoginScope(profileGeneration=$profileGeneration, cloudGeneration=$cloudGeneration)"
}

class CloudLoginSupersededException : IllegalStateException("云端账号或会话已变化，请在当前账号继续")

internal data class CloudIdentityChangeOwner(
    val profileSessionGeneration: Long,
    val cloud: LibrarySeatCloudScope,
    val issuer: String?,
    val bindingCommitted: Boolean,
    val accessToken: String,
    val persistedAccess: String
) {
    override fun toString(): String = "CloudIdentityChangeOwner(generation=${cloud.generation})"

    fun unlinkOwnerDigest(): String = cloudUnlinkDigest(
        cloud.profileId, cloud.generation, cloud.session?.cloudUserId, cloud.session?.ssoSubject,
        cloud.session?.apiBaseUrl, issuer, persistedAccess
    )
}

/** UI 仅持有本次确认的对象句柄。前置条件和令牌只在内存里存活。 */
class CloudUnlinkConfirmation internal constructor(
    internal val owner: CloudIdentityChangeOwner,
    internal val precondition: String
) {
    internal val submitted = AtomicBoolean()
}

enum class CloudUnlinkResult {
    COMPLETED,
    SESSION_CHANGED,
    AUTH_REQUIRED,
    NEEDS_CONFIRMATION,
    SESSION_STILL_ACTIVE,
    REJECTED,
    PENDING_VERIFICATION,
    ENDED_UNVERIFIED
}

internal enum class CloudUnlinkPhase { REQUESTED, ACKNOWLEDGED, ENDED_UNVERIFIED }

/** 写前日志只保存确认摘要及本地所有权。跨进程可核验，不能凭日志重放 POST。 */
internal data class CloudUnlinkAttempt(
    val generation: Long,
    val cloudUserId: String,
    val ownerDigest: String,
    val confirmationDigest: String,
    val phase: CloudUnlinkPhase
) {
    fun encode(): String = JSONObject().put("generation", generation).put("user", cloudUserId)
        .put("owner_digest", ownerDigest).put("confirmation_digest", confirmationDigest)
        .put("phase", phase.name).toString()

    companion object {
        fun decode(raw: String): CloudUnlinkAttempt {
            val record = JSONObject(raw)
            return CloudUnlinkAttempt(
                record.getLong("generation"), record.getString("user"), record.getString("owner_digest"),
                record.getString("confirmation_digest"), CloudUnlinkPhase.valueOf(record.getString("phase"))
            )
        }
    }
}

internal fun cloudUnlinkDigest(vararg parts: Any?): String = MessageDigest.getInstance("SHA-256")
    .digest(JSONArray(parts.toList()).toString().toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it) }
