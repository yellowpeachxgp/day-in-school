package cn.edu.haut.campus.core.ai.android

import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiProviderException
import cn.edu.haut.campus.core.ai.AiTransport
import cn.edu.haut.campus.core.ai.AiTransportCall
import cn.edu.haut.campus.core.ai.AiTransportException
import cn.edu.haut.campus.core.ai.AiTransportFailureKind
import cn.edu.haut.campus.core.ai.AiTransportKey
import cn.edu.haut.campus.core.ai.AiTransportResponse
import cn.edu.haut.campus.core.ai.HttpUrlConnectionAiTransport
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import kotlinx.coroutines.CompletableDeferred
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Android BYOK 使用异步调用，配置锁只覆盖提交与撤权登记。 */
internal class OkHttpAiTransport(
    private val calls: Call.Factory = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()
) : AiTransport {
    private val legacy = HttpUrlConnectionAiTransport()

    override suspend fun postJson(url: String, bearerKey: CharArray, body: String): AiTransportResponse =
        legacy.postJson(url, bearerKey, body)

    override suspend fun postAuthorizedJson(url: String, body: String, key: AiTransportKey): AiTransportResponse {
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            throw AiTransportException(AiTransportFailureKind.INVALID_URL)
        }
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() || uri.rawUserInfo != null) {
            throw AiTransportException(AiTransportFailureKind.INVALID_URL)
        }
        val request = try {
            Request.Builder()
                .url(uri.toASCIIString())
                .header("Accept", "application/json")
                .header("User-Agent", "day-in-school-byok/1")
                .post(body.toRequestBody(JSON))
        } catch (_: IllegalArgumentException) {
            throw AiTransportException(AiTransportFailureKind.INVALID_URL)
        }

        return key.execute { chars ->
            val prepared = try {
                request.header("Authorization", "Bearer " + String(chars)).build()
            } catch (_: IllegalArgumentException) {
                throw AiProviderException(AiError.INVALID_CONFIGURATION, "AI 请求头非法")
            }
            ClientCall(calls.newCall(prepared))
        }
    }

    private class ClientCall(private val call: Call) : AiTransportCall {
        private val outcome = CompletableDeferred<AiTransportResponse>()
        private val cancelled = AtomicBoolean()

        override fun enqueue() {
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    outcome.completeExceptionally(transportFailure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if (outcome.isCompleted) return
                        try {
                            val source = response.body?.source()
                            val limit = AiTransportResponse.MAX_TRANSPORT_BODY_CHARS
                            if (source?.request(limit * 4L + 1) == true) {
                                throw AiTransportException(AiTransportFailureKind.RESPONSE_TOO_LARGE)
                            }
                            val text = source?.readUtf8().orEmpty()
                            if (text.length > limit) {
                                throw AiTransportException(AiTransportFailureKind.RESPONSE_TOO_LARGE)
                            }
                            outcome.complete(AiTransportResponse(response.code, text))
                        } catch (error: IOException) {
                            outcome.completeExceptionally(transportFailure(error))
                        }
                    }
                }
            })
        }

        override fun cancel() {
            if (!cancelled.compareAndSet(false, true)) return
            try {
                call.cancel()
            } finally {
                // 排队调用的客户端回调可能要等工作线程空闲；本地持有者可以立即清理。
                outcome.completeExceptionally(AiTransportException(AiTransportFailureKind.NETWORK))
            }
        }

        override suspend fun awaitResponse(): AiTransportResponse = outcome.await()
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()

        fun transportFailure(error: IOException): AiTransportException = when (error) {
            is AiTransportException -> error
            is SocketTimeoutException -> AiTransportException(AiTransportFailureKind.TIMEOUT, error)
            is SSLException -> AiTransportException(AiTransportFailureKind.TLS, error)
            else -> AiTransportException(AiTransportFailureKind.NETWORK, error)
        }
    }
}
