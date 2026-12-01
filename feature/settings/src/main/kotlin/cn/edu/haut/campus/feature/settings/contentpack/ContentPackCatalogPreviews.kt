package cn.edu.haut.campus.feature.settings.contentpack

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.ContentPackCatalogSnapshot
import cn.edu.haut.campus.core.database.InstalledContentPack
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogPage
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogSummary
import cn.edu.haut.campus.core.packages.manifest.PackageVersion
import java.time.LocalDate

private val until = LocalDate.of(2026, 11, 30)
private val sample = InstalledContentPack(
    packId = "study.procedures",
    version = PackageVersion("1.0.0"),
    title = "办事指南",
    reviewBy = until,
    reviewDue = false,
    stale = false,
    retired = false,
    publisherTrusted = true,
    provenance = DataProvenance("cloud-content-catalog", SchoolId("study"), AccountId("sample"), "dis-datapack/v1",
        trust = VerificationLevel.UNVERIFIED)
)

@Preview(showBackground = true, name = "加载与登录")
@Composable
private fun CatalogLoadingPreview() = PreviewCatalog(busy = true)

@Preview(showBackground = true, name = "需要云账号")
@Composable
private fun CatalogAuthRequiredPreview() = PreviewCatalog(notice = CatalogFailure.AUTH_REQUIRED)

@Preview(showBackground = true, name = "云目录与可更新版本")
@Composable
private fun CatalogOnlinePreview() = PreviewCatalog(
    model = ContentPackCatalogSnapshot(listOf(sample), DataPackCatalogPage(listOf(
        DataPackCatalogSummary(sample.packId, DisDatapackKind.PROCEDURE_GUIDE, sample.title, PackageVersion("1.1.0"), until)
    ), null), null),
    installsEnabled = true
)

@Preview(showBackground = true, name = "离线陈旧与已下架")
@Composable
private fun CatalogOfflinePreview() = PreviewCatalog(
    model = ContentPackCatalogSnapshot(
        listOf(
            sample.copy(stale = true, reviewDue = true),
            sample.copy(packId = "study.facilities", title = "设施目录", retired = true)
        ),
        null,
        CatalogFailure.UNAVAILABLE
    )
)

@Preview(showBackground = true, name = "未配置发行者与空目录")
@Composable
private fun CatalogEmptyPreview() = PreviewCatalog(
    model = ContentPackCatalogSnapshot(emptyList(), DataPackCatalogPage(emptyList(), null), null)
)

@Preview(showBackground = true, name = "云端未启用内容包目录")
@Composable
private fun CatalogUnsupportedPreview() = PreviewCatalog(
    model = ContentPackCatalogSnapshot(emptyList(), null, CatalogFailure.UNSUPPORTED)
)

@Composable
private fun PreviewCatalog(
    model: ContentPackCatalogSnapshot? = null,
    busy: Boolean = false,
    notice: CatalogFailure? = null,
    installsEnabled: Boolean = false
) {
    MaterialTheme {
        ContentPackCatalogScreen(
            model, null, busy, notice, installsEnabled,
            onBack = {}, onRefresh = {}, onNext = {}, onInstall = {}, onOpen = {}
        )
    }
}
