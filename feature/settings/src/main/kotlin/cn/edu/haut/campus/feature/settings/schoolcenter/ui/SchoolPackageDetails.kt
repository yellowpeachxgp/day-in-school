package cn.edu.haut.campus.feature.settings.schoolcenter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.packages.catalog.SchoolProfileArchive
import cn.edu.haut.campus.core.protocol.GatewayCapability
import cn.edu.haut.campus.core.protocol.GatewayDescriptor

@Composable
internal fun SchoolPackageDetails(archive: SchoolProfileArchive, importHere: (() -> Unit)?) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text("离线学校包 " + archive.version.value + " · 未经学校核验", style = MaterialTheme.typography.titleMedium)
            Text("发布者 " + archive.publisher + " · " + archive.packageId, style = MaterialTheme.typography.bodySmall)
            archive.serviceGuide?.let { Text(it) }
            if (archive.landmarks.isNotEmpty()) {
                Text(checkNotNull(archive.school.primaryCampus).name + "示意图 · 仅供参考，不提供导航")
                val colors = MaterialTheme.colorScheme
                Box(
                    Modifier.fillMaxWidth().height(SpacingTokens.Xxxl * 7)
                        .background(colors.surfaceVariant).padding(SpacingTokens.Sm)
                ) {
                    archive.landmarks.forEachIndexed { index, point ->
                        Text(
                            (index + 1).toString(), color = colors.onPrimaryContainer,
                            modifier = Modifier.align(BiasAlignment(point.x / 50f - 1f, point.y / 50f - 1f))
                                .background(colors.primaryContainer, CircleShape)
                                .padding(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Xs)
                        )
                    }
                }
                archive.landmarks.forEachIndexed { i, point -> Text((i + 1).toString() + " · " + point.label) }
            }
            if (importHere == null) {
                Text("请先创建或切换到这所学校的离线身份，再导入课表。")
            } else {
                CampusPrimaryButton(label = "为当前身份导入离线课表", onClick = importHere)
            }
        }
    }
}

internal fun protocolSummary(descriptor: GatewayDescriptor): String {
    val capabilities = descriptor.readCapabilities.filterNot { it.writable }.joinToString("、") {
        when (it) {
            GatewayCapability.TERMS_READ -> "学期"
            GatewayCapability.TIMETABLE_READ -> "课表"
            GatewayCapability.GRADES_READ -> "成绩"
            GatewayCapability.EXAMS_READ -> "考试"
            GatewayCapability.CALENDAR_READ -> "校历"
            GatewayCapability.SELECTION_QUERY -> "选课查询"
            GatewayCapability.SELECTION_WRITE -> error("写入操作不能列在只读功能中")
        }
    }.ifBlank { "未声明读取能力" }
    return protocolLabel(descriptor.protocol) + " · " + capabilities +
        "\n来源为通用协议适配器 " + descriptor.id + " · 合成资料未核验"
}
