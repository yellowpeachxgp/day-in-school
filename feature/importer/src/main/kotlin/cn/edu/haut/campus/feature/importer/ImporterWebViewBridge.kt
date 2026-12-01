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

internal fun buildWebAcademicExtractJs(selectedXnm: String, selectedXqm: String): String = """
    (function() {
        if (location.hostname !== 'jwglxt.haut.edu.cn') {
            return JSON.stringify({ error: 'NOT_ON_JWGLXT', host: location.hostname });
        }
        function postSync(path, body) {
            try {
                var xhr = new XMLHttpRequest();
                xhr.open('POST', path, false);
                xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded;charset=UTF-8');
                xhr.send(body);
                return xhr.responseText || '';
            } catch (e) {
                return '';
            }
        }
        var kb = postSync('${HautAcademicEndpoints.TIMETABLE_API_PATH}', 'xnm=$selectedXnm&xqm=$selectedXqm&kzlx=ck&xsdm=');
        var zc = postSync('${HautAcademicEndpoints.TERM_WEEKS_API_PATH}', 'xnm=$selectedXnm&xqm=$selectedXqm');
        var cj = postSync('${HautAcademicEndpoints.GRADES_API_PATH}', 'xnm=&xqm=&_search=false&queryModel.showCount=500&queryModel.currentPage=1&queryModel.sortName=&queryModel.sortOrder=asc&time=0');
        var ksTarget = postSync('${HautAcademicEndpoints.EXAMS_API_PATH}', 'xnm=$selectedXnm&xqm=$selectedXqm&_search=false&queryModel.showCount=200&queryModel.currentPage=1&queryModel.sortName=&queryModel.sortOrder=asc&time=0');
        var ks = postSync('${HautAcademicEndpoints.EXAMS_API_PATH}', 'xnm=&xqm=&_search=false&queryModel.showCount=200&queryModel.currentPage=1&queryModel.sortName=&queryModel.sortOrder=asc&time=0');
        return JSON.stringify({
            kb: kb,
            zc: zc,
            cj: cj,
            ksTarget: ksTarget,
            ks: ks
        });
    })();
""".trimIndent()
