package cn.edu.haut.campus.feature.settings.contentpack.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.ContentPackCatalogSnapshot
import cn.edu.haut.campus.core.database.InstalledContentPack
import cn.edu.haut.campus.core.database.InstalledContentPackContent
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.DisDatapack
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.ProcedureStep
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogPage
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogSummary
import cn.edu.haut.campus.core.packages.manifest.PackageVersion
import cn.edu.haut.campus.feature.settings.contentpack.ContentPackCatalogScreen
import java.time.LocalDate

/**
 * 阶段 N 内容包目录 10 态 + UCR-003 不可用态 + 签名详情预览夹具（不改动原 ContentPackCatalogPreviews.kt）。
 */
object ContentPackCatalogPreviewFixtures {
    private val reviewUntil: LocalDate = LocalDate.of(2026, 11, 30)

    val sampleInstalled = InstalledContentPack(
        packId = "haut.procedures",
        version = PackageVersion("1.0.0"),
        title = "校园办事与证明指南",
        reviewBy = reviewUntil,
        reviewDue = false,
        stale = false,
        retired = false,
        publisherTrusted = true,
        provenance = DataProvenance(
            providerId = "cloud-content-catalog",
            schoolId = SchoolId("haut"),
            accountId = AccountId("preview-account"),
            sourceSystem = "dis-datapack/v1",
            trust = VerificationLevel.UNVERIFIED
        )
    )

    val onlineSnapshot = ContentPackCatalogSnapshot(
        installed = listOf(sampleInstalled),
        directory = DataPackCatalogPage(
            entries = listOf(
                DataPackCatalogSummary(
                    packId = sampleInstalled.packId,
                    kind = DisDatapackKind.PROCEDURE_GUIDE,
                    title = sampleInstalled.title,
                    latestVersion = PackageVersion("1.1.0"),
                    reviewBy = reviewUntil
                ),
                DataPackCatalogSummary(
                    packId = "haut.facilities",
                    kind = DisDatapackKind.FACILITY_CATALOG,
                    title = "校园设施目录",
                    latestVersion = PackageVersion("1.0.0"),
                    reviewBy = reviewUntil
                )
            ),
            nextCursor = null
        ),
        failure = null
    )

    /** UCR-003：旧版云端未开启内容包目录接口的优雅降级态。 */
    val unsupportedSnapshot = ContentPackCatalogSnapshot(
        installed = emptyList(),
        directory = null,
        failure = CatalogFailure.UNSUPPORTED
    )

    val signedContent = InstalledContentPackContent(
        pack = DisDatapack(
            packId = "haut.procedures",
            schoolId = "haut",
            kind = DisDatapackKind.PROCEDURE_GUIDE,
            version = "1.0.0",
            sources = listOf(
                DataPackSource(
                    url = "https://docs.campus.example/procedures",
                    title = "校内公开办事流程整理",
                    retrievedAt = "2026-10-15"
                )
            ),
            verifiedAt = "2026-10-15",
            reviewBy = "2026-11-30",
            maintainers = listOf("campus-preview-maintainer"),
            verificationLevel = VerificationLevel.UNVERIFIED,
            items = listOf(
                DisDatapackItem.ProcedureGuide(
                    id = "proc-student-card",
                    title = "校园卡补办流程",
                    summary = "适用于校园卡遗失后的挂失与窗口补卡",
                    steps = listOf(
                        ProcedureStep(
                            id = "step-1",
                            title = "先挂失校园卡",
                            instruction = "通过校内自助终端或服务大厅办理挂失"
                        )
                    )
                )
            )
        ),
        provenance = sampleInstalled.provenance,
        stale = false,
        reviewDue = false
    )

    val stageNViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在加载内容包目录",
            description = "正在核对本机已安装数据包与云端可信目录",
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        ),
        "empty" to CampusViewState.Empty(
            title = "当前学校暂无可用内容包",
            description = "配置可信发行者公钥或等待校内公开数据包发布后可在此安装",
            primaryAction = CampusStateAction("刷新", onClick = {})
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "部分内容包来源未核验",
            description = "已展示本机已安装数据包，云端部分条目暂缺复核信息",
            provenanceKind = ProvenanceBadgeKind.UNVERIFIED,
            primaryAction = CampusStateAction("刷新", onClick = {})
        ),
        "stale" to CampusViewState.Stale(
            title = "内容包目录快照较旧",
            description = "建议联网刷新核对最新复核日期与版本状态",
            lastUpdatedText = "2026-11-30",
            primaryAction = CampusStateAction("立即刷新", onClick = {})
        ),
        "error_retryable" to CampusViewState.Error(
            title = CatalogFailure.UNAVAILABLE.messageZh,
            description = "网络超时，本机已安装数据包未受影响",
            retryable = true,
            primaryAction = CampusStateAction("重试", onClick = {})
        ),
        "error_terminal" to CampusViewState.Error(
            title = CatalogFailure.UNTRUSTED_PUBLISHER.messageZh,
            description = "未配置该发行者 Ed25519 公钥，出于安全策略已拒绝安装",
            retryable = false
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "需要本地存储访问权限",
            description = "授予当前档案存储权限后可校验并缓存离线内容包",
            primaryAction = CampusStateAction("前往授权", onClick = {})
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = CatalogFailure.AUTH_REQUIRED.messageZh,
            description = "登录当前档案对应的云账号后可同步并校验签名内容包",
            primaryAction = CampusStateAction("前往登录", onClick = {})
        ),
        "offline" to CampusViewState.Offline(
            title = CatalogFailure.UNAVAILABLE.messageZh,
            description = "当前离线，以下为本机已安装并通过验签的内容包",
            hasCachedContent = true,
            primaryAction = CampusStateAction("重试", onClick = {})
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = CatalogFailure.UNSUPPORTED.messageZh,
            description = "当前云端尚未开启内容包目录接口，本地已保存功能与课表不受影响。",
            capabilityState = CapabilityState.UNSUPPORTED,
            primaryAction = CampusStateAction("刷新", onClick = {})
        )
    )
}

@Preview(showBackground = true, name = "内容包-UCR003云端未启用浅色")
@Composable
private fun ContentPackUnsupportedLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        ContentPackCatalogScreen(
            model = ContentPackCatalogPreviewFixtures.unsupportedSnapshot,
            content = null,
            busy = false,
            notice = null,
            installsEnabled = true,
            onBack = {},
            onRefresh = {},
            onNext = {},
            onInstall = {},
            onOpen = {}
        )
    }
}

@Preview(showBackground = true, name = "内容包-签名详情深色")
@Composable
private fun ContentPackSignedDetailDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        ContentPackCatalogScreen(
            model = ContentPackCatalogPreviewFixtures.onlineSnapshot,
            content = ContentPackCatalogPreviewFixtures.signedContent,
            busy = false,
            notice = null,
            installsEnabled = true,
            onBack = {},
            onRefresh = {},
            onNext = {},
            onInstall = {},
            onOpen = {}
        )
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "内容包-云目录200%字号")
@Composable
private fun ContentPackCatalogFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        ContentPackCatalogScreen(
            model = ContentPackCatalogPreviewFixtures.onlineSnapshot,
            content = null,
            busy = false,
            notice = null,
            installsEnabled = true,
            onBack = {},
            onRefresh = {},
            onNext = {},
            onInstall = {},
            onOpen = {}
        )
    }
}
