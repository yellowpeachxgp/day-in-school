package cn.edu.haut.campus.core.database

import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.util.Base64

internal const val fixtureCloudFamily = "b044bce0-91a3-4ad9-b24d-d31aa010108a"
internal val fixtureLogoutPrecondition = "a".repeat(64)
internal const val fixtureCloudUnlinkPath = "/api/v1/auth/logout-all"
internal const val fixtureCloudUnlinkPreviewPath = "/api/v1/me?include_logout_all_precondition=true"

internal fun syntheticCloudBearer(cloudUserId: String, revision: String = "initial"): String {
    val encoder = Base64.getUrlEncoder().withoutPadding()
    val header = encoder.encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
    val claims = JSONObject().put("sub", cloudUserId).put("jti", revision).put("exp", 4102444800L)
        .put("family_id", fixtureCloudFamily)
    return "ctseal1:$header.${encoder.encodeToString(claims.toString().toByteArray())}.synthetic"
}

internal fun fixtureUnlinkPreview(binding: CloudIdentityBindingEntity, precondition: String = fixtureLogoutPrecondition): String =
    JSONObject().put("ok", true).put("code", "PROFILE_OK").put("data", JSONObject()
        .put("cloud_user_id", binding.cloudUserId).put("sso_issuer", binding.ssoIssuer).put("sso_subject", binding.ssoSubject)
        .put("logout_all_precondition", precondition)).toString()

internal fun fixtureUnlinkAck(cloudUserId: String): String =
    JSONObject().put("ok", true).put("code", "LOGGED_OUT_ALL")
        .put("data", JSONObject().put("cloud_user_id", cloudUserId).put("unlinked_xpeach", true)).toString()

/** 旧回归只需确定的退场回执。其它测试传输与在途闩锁保持原语义。 */
internal suspend fun CampusRepository.confirmCloudUnlinkForTest(
    throughExistingUnlinkTransport: Boolean = false
): CloudUnlinkResult {
    val binding = checkNotNull(cloudIdentityRepository.cloudIdentityBindingFlow.first())
    val original = cloudHttpTransportForTest
    val fixture: CloudHttpTransportForTest = { method, url, body, bearer, headers ->
        when {
            method == "GET" && url.endsWith(fixtureCloudUnlinkPreviewPath) -> fixtureUnlinkPreview(binding)
            method == "POST" && url.endsWith(fixtureCloudUnlinkPath) -> {
                val packet = JSONObject(body.orEmpty())
                check(packet.opt("unlink_xpeach") == true && packet.optString("logout_all_precondition") == fixtureLogoutPrecondition)
                val raw = if (throughExistingUnlinkTransport) checkNotNull(original)(method, url, body, bearer, headers)
                else """{"ok":true}"""
                if (JSONObject(raw).opt("ok") == true) fixtureUnlinkAck(binding.cloudUserId) else raw
            }
            else -> original?.invoke(method, url, body, bearer, headers) ?: """{"ok":false}"""
        }
    }
    cloudHttpTransportForTest = fixture
    return try {
        val confirmation = cloudIdentityRepository.prepareCloudUnlink(binding.cloudUserId)
        cloudIdentityRepository.unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation)
    } finally {
        if (cloudHttpTransportForTest === fixture) cloudHttpTransportForTest = original
    }
}
