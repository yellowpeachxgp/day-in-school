package cn.edu.haut.campus.feature.settings.plugin

import cn.edu.haut.campus.core.packages.PackageError
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.v2.ExtensionArchiveReview
import cn.edu.haut.campus.core.packages.v2.ExtensionPublisherInfo
import cn.edu.haut.campus.core.packages.v2.ExtensionPublisherReview
import cn.edu.haut.campus.feature.settings.plugin.state.PluginReviewUi

private const val REVOKE_IMPACT = "当前账号在本校使用的相关插件会立即停用，旧授权、待审升级和回滚将失效。卸载可清理本机数据。"

internal fun ExtensionPublisherInfo.description(): List<String> = listOf(
    "发布者　$publisherId",
    "学校　$schoolId",
    "目录签发者　$issuerId · 第 $version 版",
    "公钥指纹（SHA-256）\n$fingerprint",
    "限定插件\n" + pluginIds.joinToString("\n")
)

internal fun ExtensionPublisherReview.summary(): PluginReviewUi {
    val old = previous
    val next = candidate
    val title = when {
        next.revoked -> "审核目录撤销记录"
        old == null -> "审核独立发布者"
        old.revoked -> "重新审核发布者"
        else -> "审核发布者更新"
    }
    val details = buildList {
        add("宿主已验证目录签名。请通过独立渠道核对发布者和完整指纹。")
        addAll(next.description())
        if (old != null) {
            add("原目录第 ${old.version} 版" + if (old.revoked) "（已撤销）" else "")
            if (old.issuerId != next.issuerId) add("原目录签发者　${old.issuerId}")
            if (old.fingerprint != next.fingerprint) add("已换钥，原指纹\n${old.fingerprint}")
            val added = next.pluginIds - old.pluginIds.toSet()
            val removed = old.pluginIds - next.pluginIds.toSet()
            if (added.isNotEmpty()) add("新增范围　" + added.joinToString("、"))
            if (removed.isNotEmpty()) add("移除范围　" + removed.joinToString("、"))
            if (!next.revoked && (old.fingerprint != next.fingerprint || removed.isNotEmpty())) {
                add("换钥或缩小范围会停用该发布者的旧安装。需要重新导入并审核签名插件包。")
            }
        }
        add(if (next.revoked) REVOKE_IMPACT else "此操作只接受目录记录。插件安装与权限需要另行确认。")
    }
    return PluginReviewUi(title, details, if (next.revoked) "应用撤销" else "确认接入")
}

internal fun ExtensionPublisherInfo.revocationSummary(): PluginReviewUi = PluginReviewUi(
    "撤销发布者信任",
    description() + listOf(REVOKE_IMPACT, "重新接入需要更高版本的签名目录和新的授权确认。"),
    "确认撤销"
)

internal fun ExtensionArchiveReview.summary(): PluginReviewUi {
    val signer = checkNotNull(publisher)
    val prior = currentVersion
    return PluginReviewUi(
        if (prior == null) "审核插件安装" else "审核插件更新",
        buildList {
            add("发布者　${signer.publisherId} · 目录第 ${signer.version} 版")
            add("学校　$schoolId")
            add("插件　${manifest.pluginId}")
            add(if (prior == null) "版本　${manifest.version}" else "版本　$prior → ${manifest.version}")
            add("声明权限　" + manifest.permissions.sorted().joinToString("、").ifEmpty { "无" })
            add("允许访问的来源　" + manifest.allowedOrigins.sorted().joinToString("、").ifEmpty { "无" })
            add("公钥指纹（SHA-256）\n${signer.fingerprint}")
            add("签名清单摘要（SHA-256）\n$manifestDigest")
            add(
                if (requiresAuthorization) "确认后将授予以上权限并启用插件。"
                else "如果更新需要新增或恢复权限，仍须单独复核。"
            )
        },
        if (requiresAuthorization) "授权并安装" else "确认导入"
    )
}

internal fun importFailure(error: Exception, publisher: Boolean): String {
    val code = (error as? PackageException)?.error
    if (publisher) return when (code) {
        PackageError.SIZE_LIMIT_EXCEEDED -> "目录文件超过 16 KiB，请选择单条签名记录"
        PackageError.TARGET_MISMATCH -> "目录与当前学校不匹配"
        PackageError.PACKAGE_ID_MISMATCH -> "请选择更高版本的签名目录"
        PackageError.SIGNATURE_UNTRUSTED_PUBLISHER, PackageError.SIGNATURE_INVALID ->
            "目录签名、发布者或授权状态未通过验证，请重新核对"
        else -> "目录读取或保存失败，请检查文件后重试"
    }
    return when (code) {
        PackageError.SIGNATURE_MISSING, PackageError.SIGNATURE_INVALID,
        PackageError.SIGNATURE_UNTRUSTED_PUBLISHER -> "插件签名未通过验证"
        PackageError.SIZE_LIMIT_EXCEEDED -> "插件包超过大小限制"
        PackageError.PACKAGE_ID_MISMATCH -> "插件包与已保存版本的签名内容不一致"
        PackageError.PERMISSION_REAUTHORIZATION_REQUIRED -> "发布者或插件已变化，请重新导入并核对"
        PackageError.ROLLBACK_UNAVAILABLE -> "请从插件管理页回滚到已审核的上一版本"
        null -> "无法读取或保存插件包，请重试"
        else -> "无法导入插件包，请检查包格式或重试"
    }
}
