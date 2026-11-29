package cn.edu.haut.campus.core.campusservices

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class CampusCloudReadResponse(
    val status: Int,
    val headers: Map<String, String>,
    val bytes: ByteArray
)

/** 使用既有 Cloud HTTPS/主机策略，只向固定 origin 发出有界 GET，禁止跟随重定向。 */
suspend fun readCampusCloudBytes(
    baseUrl: String,
    pathAndQuery: String,
    accessToken: String,
    accept: String,
    maxBytes: Int
): CampusCloudReadResponse {
    require(pathAndQuery.startsWith("/api/v1/") && '#' !in pathAndQuery && '\\' !in pathAndQuery)
    require(maxBytes in 1..16 * 1024 * 1024)
    val base = URI(baseUrl)
    if (base.rawQuery != null || base.rawFragment != null || base.rawUserInfo != null) {
        throw SecurityException("云端地址不符合 HTTPS 读请求策略")
    }
    val url = CampusCloudOidcHelper.validateAllowedCloudUrl(baseUrl.trimEnd('/') + pathAndQuery)
    return withTimeoutOrNull(45_000) {
        withContext(Dispatchers.IO) {
            val context = currentCoroutineContext()
            val connection = (url.openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", accept)
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Authorization", "Bearer " + accessToken)
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) throw IOException("云端 GET 不接受重定向")
                val headers = connection.headerFields.entries.mapNotNull { (name, values) ->
                    name?.let { key -> values?.singleOrNull()?.let { key to it } }
                }.toMap()
                val encoding = connection.getHeaderField("Content-Encoding")
                if (encoding != null && !encoding.equals("identity", ignoreCase = true)) {
                    throw IOException("云端 GET 返回了不支持的内容编码")
                }
                val limit = if (status == 200) maxBytes else 64 * 1024
                val length = connection.contentLengthLong
                if (length > limit) throw IOException("云端 GET 响应超过读取上限")
                val stream = if (status >= 400) connection.errorStream else connection.inputStream
                val bytes = stream?.use { input ->
                    readBoundedCloudResponse(input, limit) { context.ensureActive() }
                } ?: ByteArray(0)
                context.ensureActive()
                CampusCloudReadResponse(status, headers, bytes)
            } finally {
                connection.disconnect()
            }
        }
    } ?: throw IOException("云端 GET 超时")
}

internal fun readBoundedCloudResponse(input: InputStream, limit: Int, checkActive: () -> Unit): ByteArray {
    val output = ByteArrayOutputStream(minOf(limit, 8192))
    val buffer = ByteArray(8192)
    while (true) {
        checkActive()
        val count = input.read(buffer, 0, minOf(buffer.size, limit - output.size() + 1))
        if (count < 0) return output.toByteArray()
        if (output.size() + count > limit) throw IOException("云端 GET 响应超过读取上限")
        output.write(buffer, 0, count)
    }
}
