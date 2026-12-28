package cn.edu.haut.campus.feature.settings.parcel.ui

import android.annotation.SuppressLint
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.campusservices.OfficialServiceRoutePolicy
import cn.edu.haut.campus.core.campusservices.ParcelHubEngine
import cn.edu.haut.campus.core.campusservices.XiaomiPassportClient
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val XIAOMI_COOKIE_HOSTS = listOf(
    "https://account.xiaomi.com",
    "https://sts.api.miui.com",
    "https://api.assistant.miui.com",
    "https://i.mi.com",
    "https://hd.minimobile.com"
)

private fun clearXiaomiDomainCookies() {
    // 仅清理小米域 Cookie，避免连带登出学校 CAS/wslib 共享会话
    val cm = CookieManager.getInstance()
    XIAOMI_COOKIE_HOSTS.forEach { host ->
        cm.getCookie(host)?.split(";")?.forEach { pair ->
            val name = pair.substringBefore("=").trim()
            if (name.isNotEmpty()) {
                cm.setCookie(host, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT")
            }
        }
    }
    cm.flush()
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun XiaomiLoginWebViewDialog(
    onDismiss: () -> Unit,
    onLoginSuccess: (token: String, cUserId: String, accountId: String, detectedPhones: List<String>) -> Unit
) {
    if (!ParcelHubEngine.xiaomiSyncAvailable) return
    val scope = rememberCoroutineScope()
    val reducedMotion = XPeachTheme.reducedMotion
    var statusText by remember {
        mutableStateOf("正在加载小米官方登录页…\n支持直接在页面内输入【手机号 + 短信验证码/密码】登录，或使用手机小米账号扫码登录。")
    }
    var loginUrl by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var lastUrl by remember { mutableStateOf("") }
    var phoneFromUrl by remember { mutableStateOf("") }

    suspend fun checkAndCompleteLoginIfReady(explicitTrigger: Boolean = false) {
        if (working) return
        val accountCookies = CookieManager.getInstance().getCookie("https://account.xiaomi.com").orEmpty()
        val stsCookies = CookieManager.getInstance().getCookie("https://api.assistant.miui.com").orEmpty()
        val hasPassToken = accountCookies.contains("passToken=")
        val hasServiceToken = stsCookies.contains("serviceToken=") || stsCookies.contains("assistant_serviceToken=")
        if (!hasPassToken && !hasServiceToken) {
            if (explicitTrigger) {
                statusText = "尚未检测到完成登录的 Cookie，请先在下方网页完成手机号验证码或密码登录。"
            }
            return
        }
        working = true
        statusText = "检测到小米登录态，正在签发小米智能助理令牌并探测绑定手机号…"
        withContext(Dispatchers.IO) {
            runCatching {
                val map = XiaomiPassportClient.parseCookies(accountCookies)
                val stsMap = XiaomiPassportClient.parseCookies(stsCookies)
                val passToken = map["passToken"]
                val userId = map["userId"] ?: stsMap["userId"]
                var cUserId = map["cUserId"] ?: stsMap["cUserId"]
                var token = stsMap["assistant_serviceToken"] ?: stsMap["serviceToken"]
                var finalAccountId = userId.orEmpty()

                if (token.isNullOrBlank()) {
                    val minted = XiaomiPassportClient.mint(map, finalAccountId)
                    token = minted.token
                    cUserId = minted.cUserId
                    finalAccountId = minted.accountId
                } else if (cUserId.isNullOrBlank() && !passToken.isNullOrBlank() && finalAccountId.isNotBlank()) {
                    runCatching {
                        val minted = XiaomiPassportClient.mint(map, finalAccountId)
                        if (cUserId.isNullOrBlank()) cUserId = minted.cUserId
                    }
                }
                if (finalAccountId.isBlank()) {
                    finalAccountId = cUserId.orEmpty()
                }
                val phones = XiaomiPassportClient.autoDetectPhones(
                    phoneFromUrl = phoneFromUrl,
                    lastUrl = lastUrl,
                    passToken = passToken,
                    userId = finalAccountId,
                    cUserId = cUserId
                )
                Triple(token!!, cUserId.orEmpty(), finalAccountId) to phones
            }.onSuccess { (triple, phones) ->
                withContext(Dispatchers.Main) {
                    onLoginSuccess(triple.first, triple.second, triple.third, phones)
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    statusText = "令牌签发失败：${err.message}\n请继续完成网页安全验证或重试。"
                    working = false
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { XiaomiPassportClient.getLoginUrl() }
                .onSuccess { loc ->
                    withContext(Dispatchers.Main) {
                        loginUrl = loc
                        statusText = "请在下方页面输入【手机号 + 验证码/密码】登录小米账号（登录完成后会自动识别并跳转）："
                    }
                }
                .onFailure { err ->
                    withContext(Dispatchers.Main) {
                        loginUrl = "https://account.xiaomi.com/pass/serviceLogin?sid=assistant"
                        statusText = "已打开备用登录入口（${err.message}）"
                    }
                }
        }
    }

    LaunchedEffect(loginUrl) {
        if (loginUrl == null) return@LaunchedEffect
        while (isActive) {
            delay(1800L)
            checkAndCompleteLoginIfReady(explicitTrigger = false)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        XPeachGlassSurface(
            modifier = Modifier
                .fillMaxSize()
                .padding(SpacingTokens.SectionGap),
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.dialogSurfaceColor
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.CardPadding, vertical = SpacingTokens.Regular),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Column(modifier = Modifier.padding(end = SpacingTokens.Md)) {
                        Text(
                            text = "登录小米账号（支持手机号验证码/密码）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        FilledTonalButton(
                            onClick = { scope.launch { checkAndCompleteLoginIfReady(explicitTrigger = true) } },
                            enabled = !working,
                            modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                        ) {
                            Text("我已登录")
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.defaultMinSize(
                                minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                minHeight = TouchTargetTokens.ActionButtonMinHeight
                            )
                        ) {
                            Text(stringResource(R.string.settings_sec_action_close))
                        }
                    }
                }
                XPeachInsetDivider(verticalPadding = SpacingTokens.None)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val targetUrl = loginUrl
                    if (targetUrl == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (reducedMotion) {
                                CircularProgressIndicator(
                                    progress = { MotionTokens.ReducedMotionStaticLoadingProgress }
                                )
                            } else {
                                CircularProgressIndicator()
                            }
                        }
                    } else {
                        var webViewInstance by remember { mutableStateOf<WebView?>(null) }
                        DisposableEffect(Unit) {
                            onDispose {
                                runCatching { clearXiaomiDomainCookies() }
                                webViewInstance?.apply {
                                    stopLoading()
                                    clearHistory()
                                    clearCache(true)
                                    destroy()
                                }
                            }
                        }
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    clearXiaomiDomainCookies()
                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, false)

                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    @Suppress("DEPRECATION")
                                    settings.allowFileAccessFromFileURLs = false
                                    @Suppress("DEPRECATION")
                                    settings.allowUniversalAccessFromFileURLs = false
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.setSupportMultipleWindows(false)
                                    settings.javaScriptCanOpenWindowsAutomatically = false
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.userAgentString = XiaomiPassportClient.DESKTOP_UA

                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: android.webkit.WebResourceRequest?
                                        ): Boolean {
                                            val reqUrl = request?.url?.toString().orEmpty()
                                            return !OfficialServiceRoutePolicy.isAllowedXiaomiWebUrl(reqUrl)
                                        }

                                        override fun onReceivedSslError(
                                            view: WebView?,
                                            handler: android.webkit.SslErrorHandler?,
                                            error: android.net.http.SslError?
                                        ) {
                                            handler?.cancel()
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            val currentUrl = url.orEmpty()
                                            if (!OfficialServiceRoutePolicy.isAllowedXiaomiWebUrl(currentUrl)) {
                                                return
                                            }
                                            lastUrl = currentUrl
                                            XiaomiPassportClient.extractPhoneFromUrl(currentUrl)?.let {
                                                phoneFromUrl = it
                                            }
                                            if (!working && (
                                                    currentUrl.contains("fe/service/account") ||
                                                        currentUrl.contains("passInfo=login-end") ||
                                                        currentUrl.startsWith("https://api.assistant.miui.com/sts")
                                                )
                                            ) {
                                                scope.launch {
                                                    checkAndCompleteLoginIfReady(explicitTrigger = false)
                                                }
                                            }
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onCreateWindow(
                                            view: WebView?,
                                            isDialog: Boolean,
                                            isUserGesture: Boolean,
                                            resultMsg: Message?
                                        ): Boolean = false

                                        override fun onJsAlert(
                                            view: WebView?,
                                            url: String?,
                                            message: String?,
                                            result: JsResult?
                                        ): Boolean {
                                            result?.confirm()
                                            return true
                                        }
                                    }
                                    if (OfficialServiceRoutePolicy.isAllowedXiaomiWebUrl(targetUrl)) {
                                        loadUrl(targetUrl)
                                    }
                                    webViewInstance = this
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
