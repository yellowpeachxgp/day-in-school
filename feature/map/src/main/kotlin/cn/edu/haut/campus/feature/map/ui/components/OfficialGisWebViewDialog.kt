package cn.edu.haut.campus.feature.map.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.location.HautOfficialGisClient
import cn.edu.haut.campus.feature.map.R

/**
 * 河南工业大学官方 GIS 网页端内嵌全屏浏览弹窗。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun OfficialGisWebViewDialog(
    onDismiss: () -> Unit,
    onOpenExternalBrowser: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = XPeachTheme.dialogSurfaceColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                XPeachTopBar(
                    title = stringResource(R.string.cis_map_web_gis_title),
                    subtitle = stringResource(R.string.cis_map_web_gis_subtitle),
                    navigationIcon = {
                        XPeachIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cis_map_action_back),
                            onClick = onDismiss
                        )
                    },
                    actions = {
                        XPeachFilterPill(
                            label = stringResource(R.string.cis_map_action_open_browser),
                            selected = false,
                            onClick = onOpenExternalBrowser
                        )
                    }
                )
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.setGeolocationEnabled(true)
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.setSupportZoom(false)
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            webChromeClient = object : WebChromeClient() {
                                override fun onGeolocationPermissionsShowPrompt(
                                    origin: String?,
                                    callback: GeolocationPermissions.Callback?
                                ) {
                                    val allowed = origin?.let {
                                        val host = runCatching { Uri.parse(it).host }
                                            .getOrNull()
                                            ?.lowercase()
                                        host == "haut.edu.cn" || host?.endsWith(".haut.edu.cn") == true
                                    } == true
                                    callback?.invoke(origin, allowed, false)
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val host = request?.url?.host?.lowercase().orEmpty()
                                    return !(host == "haut.edu.cn" || host.endsWith(".haut.edu.cn"))
                                }
                            }
                            loadUrl(HautOfficialGisClient.OFFICIAL_GIS_WEB_URL)
                        }
                    }
                )
            }
        }
    }
}
