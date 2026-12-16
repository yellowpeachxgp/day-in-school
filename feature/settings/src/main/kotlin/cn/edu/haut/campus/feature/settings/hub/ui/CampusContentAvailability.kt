package cn.edu.haut.campus.feature.settings.hub.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.haut.campus.core.model.CampusCommunityCloudCatalog
import cn.edu.haut.campus.core.model.CampusContentAvailability
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.visibleAt
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val campusTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT).withZone(HAUT_ZONE_ID)

internal fun CampusContentAvailability.displayPeriod(): String = listOfNotNull(
    campusName.takeIf { it.isNotBlank() },
    validFromEpochMillis?.let { "生效 " + campusTime.format(Instant.ofEpochMilli(it)) },
    validUntilEpochMillis?.let { "截止 " + campusTime.format(Instant.ofEpochMilli(it)) },
    if (validFromEpochMillis != null || validUntilEpochMillis != null) "北京时间" else null
).joinToString(" · ")

@Composable
internal fun CampusContentPeriod(window: CampusContentAvailability) {
    val text = remember(window) { window.displayPeriod() }
    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.labelSmall)
}

/** 深度休眠时协程可能尚未恢复，前台首帧也要按当前时钟排除过期内容。 */
@Composable
internal fun currentCampusCatalog(catalog: CampusCommunityCloudCatalog): CampusCommunityCloudCatalog {
    val owner = LocalLifecycleOwner.current
    var resumedAt by remember(catalog) { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(owner, catalog) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumedAt = System.currentTimeMillis()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return remember(catalog, resumedAt) { catalog.visibleAt(resumedAt) }
}
