package cn.edu.haut.campus.core.guide.android

import android.content.Context
import cn.edu.haut.campus.core.guide.GuidePackage
import cn.edu.haut.campus.core.guide.GuidePackageLoader
import cn.edu.haut.campus.core.guide.GuideSecurityException
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import cn.edu.haut.campus.core.packages.datapack.DisDatapackSignature
import java.time.LocalDate

/**
 * 宿主内置 HAUT 机会草稿包的唯一加载入口。
 *
 * artifact 与 detached signature 是两个独立资产；trust root 编译固定在宿主内，
 * 不从资产、目录响应或用户输入读取。数据内容仍是 W5-06 公开来源 UNVERIFIED 草稿，
 * 签名只证明宿主打包 artifact 的完整性与维护者签名链，不提升学校事实可信等级。
 */
object EmbeddedHautOpportunityPack {
    private const val ARTIFACT_ASSET = "opportunities/haut.opportunities.json"
    private const val SIGNATURE_ASSET = "opportunities/haut.opportunities.signature.json"

    /** 一次性签名私钥不入库；宿主只固定 raw Ed25519 public key。 */
    private const val HOST_PINNED_RAW_PUBLIC_KEY_BASE64 = "ARww/p3CLfNFZJ10JltpQyi0h1JidNy1IhotU2BI7vI="

    val hostTrustRoot: DataPackTrustRoot get() = DataPackTrustRoot(listOf(HOST_PINNED_RAW_PUBLIC_KEY_BASE64))

    fun load(context: Context, today: LocalDate = LocalDate.now()): GuidePackage {
        val appContext = context.applicationContext
        val artifactBytes = readAsset(appContext, ARTIFACT_ASSET)
        val signatureText = readAsset(appContext, SIGNATURE_ASSET).toString(Charsets.UTF_8)
        val detached = try {
            DisDatapackSignature.parseDetached(Json.parse(signatureText))
        } catch (error: IllegalArgumentException) {
            throw GuideSecurityException("嵌入式机会数据包 detached signature 不是合法白名单 JSON")
        }
        val verified = try {
            DisDatapackLoader.verify(artifactBytes, detached, hostTrustRoot)
        } catch (error: IllegalArgumentException) {
            throw GuideSecurityException("嵌入式机会数据包 exact-byte/schema 复核失败：" + error.message)
        }
        return GuidePackageLoader.loadVerified(
            verified = verified,
            expectedTrustRoot = hostTrustRoot,
            today = today
        )
    }

    private fun readAsset(context: Context, name: String): ByteArray = try {
        context.assets.open(name).use { it.readBytes() }
    } catch (error: java.io.IOException) {
        throw GuideSecurityException("嵌入式机会数据包资产缺失或不可读：" + name)
    }
}
