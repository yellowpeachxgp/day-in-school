package cn.edu.haut.campus.core.campusservices

import org.json.JSONObject
import java.util.Base64

enum class CloudLogoutOutcome {
    CONFIRMED,
    AUTH_REQUIRED,
    CONFLICT,
    REJECTED,
    UNKNOWN
}

class CloudLogoutException(val outcome: CloudLogoutOutcome) : IllegalStateException(
    when (outcome) {
        CloudLogoutOutcome.AUTH_REQUIRED -> "云端会话已失效，请重新登录"
        CloudLogoutOutcome.CONFLICT -> "云端授权状态已变化，请重新确认"
        CloudLogoutOutcome.REJECTED -> "云端未提供可用的解绑前置条件"
        else -> "无法确认云端状态，请联网后核验"
    }
)

internal class CloudLogoutHttpResponse(val status: Int?, val body: String)

/** 受保护退出只发送带前置条件的请求。确认值与响应体均不进入日志。 */
class CloudLogoutClient internal constructor(
    cloudBaseUrl: String,
    private val transport: (String, String, String?, String, Map<String, String>) -> CloudLogoutHttpResponse
) {
    private val base = cloudBaseUrl.trimEnd('/')

    fun logoutDevice(bearer: String, cloudUserId: String): CloudLogoutOutcome {
        val claims = runCatching {
            JSONObject(String(Base64.getUrlDecoder().decode(bearer.split(".")[1]), Charsets.UTF_8))
        }.getOrNull() ?: return CloudLogoutOutcome.AUTH_REQUIRED
        val family = claims.optString("family_id").takeIf { familyIdPattern.matches(it) }
        if (family == null || claims.optString("sub") != cloudUserId) return CloudLogoutOutcome.AUTH_REQUIRED
        val body = JSONObject().put("expected_family_id", family)
        return post("/api/v1/auth/logout", body, bearer, "LOGGED_OUT") {
            it.optString("family_id").equals(family, ignoreCase = true) && it.opt("revoked") == true
        }
    }

    fun readUnlinkPrecondition(bearer: String, cloudUserId: String, issuer: String, subject: String): String {
        val (outcome, data) = call("GET", "/api/v1/me?include_logout_all_precondition=true", null, bearer, "PROFILE_OK")
        if (outcome != CloudLogoutOutcome.CONFIRMED) throw CloudLogoutException(outcome)
        if (data == null || data.optString("cloud_user_id") != cloudUserId || data.optString("sso_issuer") != issuer ||
            data.optString("sso_subject") != subject
        ) throw CloudLogoutException(CloudLogoutOutcome.CONFLICT)
        return data.optString("logout_all_precondition").takeIf { preconditionPattern.matches(it) }
            ?: throw CloudLogoutException(CloudLogoutOutcome.REJECTED)
    }

    fun unlinkAll(bearer: String, cloudUserId: String, precondition: String): CloudLogoutOutcome {
        if (!preconditionPattern.matches(precondition)) return CloudLogoutOutcome.REJECTED
        val body = JSONObject().put("unlink_xpeach", true).put("logout_all_precondition", precondition)
        return post("/api/v1/auth/logout-all", body, bearer, "LOGGED_OUT_ALL") {
            it.optString("cloud_user_id") == cloudUserId && it.opt("unlinked_xpeach") == true
        }
    }

    private fun post(
        path: String, body: JSONObject, bearer: String, successCode: String, acknowledges: (JSONObject) -> Boolean
    ): CloudLogoutOutcome {
        val (outcome, data) = call("POST", path, body.toString(), bearer, successCode)
        if (outcome != CloudLogoutOutcome.CONFIRMED) return outcome
        return if (data != null && acknowledges(data)) outcome else CloudLogoutOutcome.UNKNOWN
    }

    private fun call(
        method: String, path: String, body: String?, bearer: String, successCode: String
    ): Pair<CloudLogoutOutcome, JSONObject?> {
        val response = runCatching { transport(method, base + path, body, bearer, mapOf("Cache-Control" to "no-store")) }
            .getOrNull() ?: return CloudLogoutOutcome.UNKNOWN to null
        val root = runCatching { JSONObject(response.body) }.getOrNull()
        val errorCode = root?.optJSONObject("error")?.optString("code")
        val outcome = when {
            response.status != null && response.status >= 500 -> CloudLogoutOutcome.UNKNOWN
            response.status == 401 || (response.status == null && errorCode == "CLOUD_AUTH_REQUIRED") ->
                CloudLogoutOutcome.AUTH_REQUIRED
            response.status == 409 || (response.status == null && errorCode == "CONFLICT") ->
                CloudLogoutOutcome.CONFLICT
            (response.status != null && response.status in 400..499) || errorCode == "BAD_REQUEST" ->
                CloudLogoutOutcome.REJECTED
            (response.status == null || response.status == 200) &&
                root != null && root.opt("ok") == true && root.optString("code") == successCode ->
                CloudLogoutOutcome.CONFIRMED
            else -> CloudLogoutOutcome.UNKNOWN
        }
        return outcome to root?.optJSONObject("data")
    }

    private companion object {
        val familyIdPattern = Regex("^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$", RegexOption.IGNORE_CASE)
        val preconditionPattern = Regex("^[0-9a-f]{64}$")
    }
}
