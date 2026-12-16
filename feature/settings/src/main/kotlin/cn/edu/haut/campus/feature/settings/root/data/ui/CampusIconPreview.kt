package cn.edu.haut.campus.feature.settings.root.data.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.widget.ImageView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import cn.edu.haut.campus.core.designsystem.LauncherIconAliasReconciler
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens

private fun Context.iconComponent(alternate: Boolean) = ComponentName(
    packageName, if (alternate) LauncherIconAliasReconciler.ANIME_ALIAS_CLASS_NAME
    else LauncherIconAliasReconciler.DEFAULT_ALIAS_CLASS_NAME
)

/** 两个入口并存或均不可用时不能确认切换成功。默认值取自清单的启用方向。 */
internal fun confirmedIconSelection(defaultState: Int, alternateState: Int): Boolean? {
    fun enabled(state: Int, default: Boolean) = when (state) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> default
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        else -> false
    }
    val standard = enabled(defaultState, true)
    val alternate = enabled(alternateState, false)
    return alternate.takeIf { standard != alternate }
}

internal fun Context.readIconSelection() = confirmedIconSelection(
    packageManager.getComponentEnabledSetting(iconComponent(false)),
    packageManager.getComponentEnabledSetting(iconComponent(true))
)

/** 直接读本应用别名的图标，不复制素材，不启动别名。 */
@Composable
internal fun CampusIconPreview(alternate: Boolean) {
    val context = LocalContext.current
    val icon = remember(context, alternate) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getActivityInfo(
                context.iconComponent(alternate), PackageManager.MATCH_DISABLED_COMPONENTS
            ).loadIcon(context.packageManager)
        }.getOrNull()
    }
    val label = if (alternate) "可选图标" else "标准图标"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
        if (icon != null) AndroidView(
            factory = { ImageView(it) },
            update = { it.setImageDrawable(icon) },
            modifier = Modifier.size(TouchTargetTokens.MinInteractive)
        )
        Text(if (icon == null) "$label · 暂无预览" else label)
    }
}
