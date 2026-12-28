package cn.edu.haut.campus.feature.settings.parcel.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.campusservices.ParcelHubEngine
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import org.json.JSONArray

@Composable
internal fun ParcelSourceSection(onAdd: () -> Unit) {
    val sources = ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX.values
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text("本机录入", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        sources.filter { it.allowClientImport }.forEach {
            Text(it.displayName + " · " + it.description, style = MaterialTheme.typography.bodyMedium)
        }
        OutlinedButton(onClick = onAdd, modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)) {
            Text("填写或粘贴取件通知")
        }
    }
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text("平台查询", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        if (ParcelHubEngine.syncProviders.isEmpty()) Text("暂无可自动查询的快递平台")
        Text("校园云用于本人设备间的记录同步，不能代替各平台的查询许可。", style = MaterialTheme.typography.bodySmall)
    }
    sources.filterNot { it.allowClientImport }.forEach { source ->
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Text(source.displayName + " · " + source.authorityStatus.label, style = MaterialTheme.typography.titleSmall)
            Text(source.description, style = MaterialTheme.typography.bodySmall)
        }
    }
}

internal fun ParcelItemEntity.parcelSourceLabel(): String {
    val sources = runCatching { JSONArray(sourcesJson) }.getOrNull() ?: return "来源待核对"
    return (0 until sources.length()).mapNotNull { index ->
        when (val id = sources.optJSONObject(index)?.optString("provider_id") ?: sources.optString(index)) {
            "MANUAL", ParcelHubEngine.MANUAL -> "手动录入"
            "manual_sms_parser", ParcelHubEngine.NOTIFICATION -> "取件通知"
            "parcel.cloud-sync" -> "校园云记录"
            else -> ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX[id]?.let { it.displayName + "历史记录" }
        }
    }.distinct().joinToString("、").ifBlank { "来源待核对" }
}

internal fun ParcelItemEntity.parcelRecordSummary(): String? =
    estimatedDeliveryText.cleanNullableLiteral()?.takeUnless { it == ParcelHubEngine.LEGACY_ESTIMATE }
