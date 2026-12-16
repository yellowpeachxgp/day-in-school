package cn.edu.haut.campus.core.guide.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URI
import java.net.URISyntaxException

/** 仅在用户点击后调用。启动成功只表示系统接手了网址，不能据此判断页面有效或报名成功。 */
object GuideWebActions {
    fun open(context: Context, url: String): Boolean {
        val parsed = try {
            URI(url)
        } catch (_: URISyntaxException) {
            return false
        }
        if (parsed.scheme !in setOf("https", "http") || parsed.host.isNullOrBlank() ||
            parsed.rawUserInfo != null || parsed.port !in -1..65535
        ) return false
        val uri = Uri.parse(url)
        if (uri.host != parsed.host) return false
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    fun copy(context: Context, label: String, text: String): Boolean {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        } catch (_: RuntimeException) {
            false
        }
    }
}
