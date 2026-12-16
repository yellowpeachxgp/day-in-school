package cn.edu.haut.campus.feature.importer

import android.annotation.SuppressLint
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import cn.edu.haut.campus.core.academic.HautAcademicEndpoints
import cn.edu.haut.campus.core.campusservices.OfficialServiceRoutePolicy
import cn.edu.haut.campus.core.campusservices.SafeWebNavigationPolicy
import cn.edu.haut.campus.core.campusservices.SchoolWebSessionManager
import cn.edu.haut.campus.core.database.WebAcademicSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * 生产环境受控校方教务 WebView 宿主，保留既有域名拦截、子资源校验与 SSL fail-closed 安全策略。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ImporterHardenedSchoolWebView(
    modifier: Modifier,
    onWebViewReady: (WebView) -> Unit
) {
    AndroidView(
        factory = { ctx ->
            val teachingFixScript = runCatching {
                ctx.assets.open("teaching-layout.js").bufferedReader().use { it.readText() }
            }.getOrNull()
            WebView(ctx).apply {
                SchoolWebSessionManager.configureHardenedSchoolWebView(this)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = SafeWebNavigationPolicy.shouldBlockNavigation(request, view)

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? = SafeWebNavigationPolicy.interceptSubresourceIfBlocked(
                        request = request,
                        allowCatalogCovers = false
                    )

                    override fun onReceivedSslError(
                        view: WebView?,
                        handler: SslErrorHandler?,
                        error: SslError?
                    ) {
                        SafeWebNavigationPolicy.cancelOnSslError(handler, error)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (!teachingFixScript.isNullOrBlank() &&
                            OfficialServiceRoutePolicy.isAllowedMainFrameUrl(url.orEmpty())
                        ) {
                            view?.evaluateJavascript(teachingFixScript, null)
                        }
                        SchoolWebSessionManager.persistCookiesAsync()
                    }
                }
                loadUrl(HautAcademicEndpoints.CAS_SSO_ENTRY_URL)
                onWebViewReady(this)
            }
        },
        modifier = modifier
    )
}

/** 一次脚本只取一页。学期和页码由本地校验，路径只取固定教务端点。 */
internal fun buildWebAcademicExtractJs(
    selectedXnm: String,
    selectedXqm: String,
    query: WebAcademicQuery,
    page: Int
): String {
    require(selectedXnm.matches(Regex("[0-9]{4}")) && selectedXqm in setOf("3", "12", "1", "2"))
    require(page in 1..100)
    val term = if (query.allTerms) "xnm=&xqm=" else "xnm=$selectedXnm&xqm=$selectedXqm"
    val body = when (query) {
        WebAcademicQuery.TIMETABLE -> "$term&kzlx=ck&xsdm="
        WebAcademicQuery.CALENDAR -> term
        else -> "$term&_search=false&queryModel.showCount=${query.size}&queryModel.currentPage=$page" +
            "&queryModel.sortName=&queryModel.sortOrder=asc&time=0"
    }
    return """
        (function() {
            if (location.origin !== '${HautAcademicEndpoints.BASE_URL}') return null;
            try {
                var xhr = new XMLHttpRequest();
                xhr.open('POST', '${query.path}', false);
                xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded;charset=UTF-8');
                xhr.send('$body');
                return xhr.status === 200 ? xhr.responseText : null;
            } catch (e) {
                return null;
            }
        })();
    """.trimIndent()
}

internal suspend fun WebView.readAcademicSnapshot(year: String, semester: String): WebAcademicSnapshot? {
    val initialUrl = url?.takeIf { it.startsWith(HautAcademicEndpoints.BASE_URL + "/") } ?: return null
    val snapshot = withContext(Dispatchers.Default) {
        readWebAcademicSnapshot(HautAcademicEndpoints.toTermId(year, semester)) { query, page ->
            val js = buildWebAcademicExtractJs(year, semester, query, page)
            val encoded = withContext(Dispatchers.Main.immediate) pageRequest@{
                if (url != initialUrl) return@pageRequest null
                withTimeoutOrNull(20_000L) {
                    suspendCancellableCoroutine<String?> { continuation ->
                        evaluateJavascript(js) { value ->
                            if (continuation.isActive) continuation.resume(value)
                        }
                    }
                }
            }
            encoded?.let { JSONTokener(it).nextValue() as? String }
        }
    }
    return snapshot.takeIf { url == initialUrl }
}
