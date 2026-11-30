package cn.edu.haut.campus.feature.settings.contentpack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.database.ContentPackCatalogSnapshot
import cn.edu.haut.campus.core.database.InstalledContentPack
import cn.edu.haut.campus.core.database.InstalledContentPackContent
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContentPackCatalogScreen(
    model: ContentPackCatalogSnapshot?,
    content: InstalledContentPackContent?,
    busy: Boolean,
    notice: CatalogFailure?,
    installsEnabled: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onNext: () -> Unit,
    onInstall: (DataPackCatalogSummary) -> Unit,
    onOpen: (InstalledContentPack) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (content == null) "内容包" else "签名内容") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                actions = {
                    if (content == null) TextButton(onClick = onRefresh, enabled = !busy) { Text("刷新") }
                }
            )
        }
    ) { insets ->
        LazyColumn(
            modifier = Modifier.padding(insets),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            val error = notice ?: model?.failure
            if (error != null) item { Text(error.messageZh, color = MaterialTheme.colorScheme.error) }

            if (content != null) {
                item {
                    Text(content.pack.packId + "  " + content.pack.version)
                    Text(evidenceLabel(content.provenance.trust))
                    Text("复核截至 " + content.pack.reviewBy)
                    if (content.stale) Text("目录状态可能陈旧")
                    if (content.reviewDue) Text("待核验")
                }
                items(content.pack.items, key = { it.id }) { entry ->
                    Text(entry.title, style = MaterialTheme.typography.titleMedium)
                    entry.summary?.let { Text(it) }
                }
                item {
                    Text("来源", style = MaterialTheme.typography.titleMedium)
                    content.pack.sources.forEach { Text(it.title + " · " + it.retrievedAt) }
                }
            } else if (model != null) {
                item { Text("已安装", style = MaterialTheme.typography.titleLarge) }
                if (model.installed.isEmpty()) item { Text("暂无已安装内容包") }
                items(model.installed, key = { "installed:" + it.packId }) { installed ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(installed.title, style = MaterialTheme.typography.titleMedium)
                            Text(installed.version.value + " · " + evidenceLabel(installed.provenance.trust))
                            val labels = buildList {
                                if (installed.retired) add("已下架")
                                if (installed.stale) add("目录状态可能陈旧")
                                if (installed.reviewDue) add("待核验")
                                if (!installed.publisherTrusted) add("发行者公钥不可用")
                            }
                            if (labels.isNotEmpty()) Text(labels.joinToString(" · "))
                        }
                        if (!installed.retired && installed.publisherTrusted) {
                            OutlinedButton(enabled = !busy, onClick = { onOpen(installed) }) { Text("查看") }
                        }
                    }
                }
                val directory = model.directory
                if (directory != null) {
                    item { Text("云目录", style = MaterialTheme.typography.titleLarge) }
                    if (!installsEnabled) item { Text("配置可信发行者公钥后可以安装") }
                    if (directory.entries.isEmpty()) item { Text("当前学校暂无可用内容包") }
                    items(directory.entries, key = { "catalog:" + it.packId }) { entry ->
                        val installed = model.installed.firstOrNull { it.packId == entry.packId }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                                Text(entry.latestVersion.value + " · 复核截至 " + entry.reviewBy)
                            }
                            if (installed == null || entry.latestVersion > installed.version) {
                                Button(
                                    enabled = !busy && installsEnabled,
                                    onClick = { onInstall(entry) },
                                    modifier = Modifier.testTag("content-pack-install:" + entry.packId)
                                ) { Text(if (installed == null) "安装" else "更新") }
                            }
                        }
                    }
                    if (directory.nextCursor != null) item {
                        OutlinedButton(onClick = onNext, enabled = !busy) { Text("加载更多") }
                    }
                }
            }
        }
    }
}

private fun evidenceLabel(level: VerificationLevel): String =
    if (level == VerificationLevel.UNVERIFIED) "内容未核验" else "内容证据 " + level.name
