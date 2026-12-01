package cn.edu.haut.campus.core.packages.datapack.catalog

import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import cn.edu.haut.campus.core.packages.datapack.DetachedDataPackSignature
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import cn.edu.haut.campus.core.packages.datapack.VerifiedDataPack
import cn.edu.haut.campus.core.packages.manifest.PackageVersion
import java.time.LocalDate

const val MAX_CATALOG_ARTIFACT_BYTES = 16 * 1024 * 1024
internal const val MAX_CATALOG_JSON_BYTES = 1024 * 1024

internal val schoolIdPattern = Regex("^[a-z0-9][a-z0-9_-]{1,63}$")
internal val packIdPattern = Regex("^[a-z0-9][a-z0-9._-]{2,127}$")
internal val catalogDigestPattern = Regex("^[0-9a-f]{64}$")

enum class CatalogFailure(val messageZh: String) {
    AUTH_REQUIRED("请先登录此档案的云账号"),
    ACCESS_DENIED("当前身份无法访问此学校的内容目录"),
    SESSION_CHANGED("档案或云身份已变化，请重新打开内容包"),
    UNAVAILABLE("暂时无法读取云目录"),
    UNSUPPORTED("当前云端暂未启用内容包目录"),
    INVALID_RESPONSE("云目录返回的数据不符合内容包契约"),
    NOT_FOUND("该内容包版本暂不可见"),
    RETIRED("该内容包版本已下架"),
    UNTRUSTED_PUBLISHER("未配置此内容包发行者的可信公钥"),
    INVALID_ARTIFACT("内容包的摘要、签名或内容不一致"),
    VERSION_CONFLICT("该版本与已安装记录冲突，请选择更新的版本")
}

class CatalogException(val failure: CatalogFailure) : Exception(failure.messageZh)

internal fun invalidCatalog(): Nothing = throw CatalogException(CatalogFailure.INVALID_RESPONSE)

internal fun requirePackScope(school: SchoolId, packId: String) {
    if (!schoolIdPattern.matches(school.value) || !packIdPattern.matches(packId) ||
        packId.substringBefore('.') != school.value
    ) throw CatalogException(CatalogFailure.ACCESS_DENIED)
}

data class DataPackCatalogSummary(
    val packId: String,
    val kind: DisDatapackKind,
    val title: String,
    val latestVersion: PackageVersion,
    val reviewBy: LocalDate
)

data class DataPackCatalogPage(
    val entries: List<DataPackCatalogSummary>,
    val nextCursor: String?
)

data class DataPackCatalogVersion(
    val school: SchoolId,
    val packId: String,
    val kind: DisDatapackKind,
    val version: PackageVersion,
    val retired: Boolean,
    val artifactSha256: String,
    val artifactSizeBytes: Int,
    val signature: DetachedDataPackSignature,
    val verifiedAt: LocalDate,
    val reviewBy: LocalDate,
    val verificationLevel: VerificationLevel,
    val sources: List<DataPackSource>,
    val maintainers: List<String>
) {
    fun requireTrusted(root: DataPackTrustRoot?): DataPackTrustRoot =
        root?.takeIf { signature.publicKeyFingerprint in it.fingerprints }
            ?: throw CatalogException(CatalogFailure.UNTRUSTED_PUBLISHER)

    fun verifyArtifact(bytes: ByteArray, root: DataPackTrustRoot): VerifiedDataPack {
        if (bytes.size != artifactSizeBytes || Digests.sha256Hex(bytes) != artifactSha256) {
            throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
        }
        val verified = try {
            DisDatapackLoader.verify(bytes, signature, root)
        } catch (_: PackageException) {
            throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
        }
        val pack = verified.pack
        if (pack.packId != packId || pack.schoolId != school.value || pack.kind != kind ||
            pack.version != version.value || pack.verifiedAt != verifiedAt.toString() ||
            pack.reviewBy != reviewBy.toString() || pack.verificationLevel != verificationLevel ||
            pack.sources != sources || pack.maintainers != maintainers
        ) throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
        return verified
    }
}
