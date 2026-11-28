package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import cn.edu.haut.campus.core.packages.datapack.DisDatapack
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import cn.edu.haut.campus.core.packages.datapack.VerifiedDataPack
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * 把 W5-01 已验签数据包转换为 guide 可执行目录。
 *
 * 本对象故意不提供 unsigned/overrideTrust 入口：调用方不能把仅 decode 的包当作可执行包。
 * VerifiedDataPack 是 Kotlin 类型边界但不是充分证明；其内 trust-root 只是证据，权威来源是
 * 调用方独立传入的宿主 pinned expectedTrustRoot。这里用 expectedTrustRoot 重新执行
 * artifact/payload/Ed25519 验签链，防止自签包+自选 root 形成循环证明。
 * guide 只解释固定字段，不反射、不 eval、不加载代码。
 */
object GuidePackageLoader {

    fun loadVerified(
        verified: VerifiedDataPack,
        expectedTrustRoot: DataPackTrustRoot,
        today: LocalDate
    ): GuidePackage {
        verifyTrustBoundary(verified, expectedTrustRoot)
        val pack = verified.pack
        if (pack.kind != DisDatapackKind.PROCEDURE_GUIDE && pack.kind != DisDatapackKind.OPPORTUNITY_CATALOG) {
            throw GuideDefinitionException("guide 不支持数据包 kind：" + pack.kind.wireId)
        }
        val duplicatedItems = pack.items.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        if (duplicatedItems.isNotEmpty()) {
            throw GuideDefinitionException("guide 数据包条目 ID 重复：" + duplicatedItems.joinToString())
        }
        when (pack.kind) {
            DisDatapackKind.PROCEDURE_GUIDE -> pack.items.forEach { item ->
                validateProcedure(pack, item as DisDatapackItem.ProcedureGuide)
            }
            DisDatapackKind.OPPORTUNITY_CATALOG -> pack.items.forEach { item ->
                validateOpportunity(item as DisDatapackItem.OpportunityCatalog)
            }
            else -> Unit
        }
        return GuidePackage(
            packId = pack.packId,
            schoolId = pack.schoolId,
            kind = pack.kind,
            version = pack.version,
            artifactSha256 = verified.decoded.artifactSha256,
            payloadSha256 = verified.signatureVerification.payloadSha256,
            signerFingerprint = verified.signatureVerification.publicKeyFingerprint,
            freshness = DisDatapackLoader.freshness(pack, today),
            verificationLevel = pack.verificationLevel,
            sources = pack.sources,
            items = pack.items,
            itemMetadata = pack.items.associate { item -> item.id to metadataFor(pack, item, today) }
        )
    }

    private fun verifyTrustBoundary(verified: VerifiedDataPack, expectedTrustRoot: DataPackTrustRoot) {
        // VerifiedDataPack 内的 trustRoot 只是“原验签使用了什么”的证据，绝不是权威来源。
        // 权威来源只能是调用方独立传入的宿主 pinned expectedTrustRoot；二者指纹集合必须完全一致，
        // 否则自签恶意包可以携带攻击者自选 root 形成循环证明。复查验签也只使用 expectedTrustRoot。
        if (verified.trustRoot.fingerprints != expectedTrustRoot.fingerprints) {
            throw GuideSecurityException("datapack trust-root 证据与宿主固定信任根不一致")
        }
        val reverified = try {
            DisDatapackLoader.verify(
                artifactBytes = verified.decoded.canonicalBytes,
                detachedSignature = verified.signatureVerification.signature,
                trustRoot = expectedTrustRoot
            )
        } catch (error: PackageException) {
            throw GuideSecurityException(
                "datapack 签名/trust-root 复查失败：" + (error.runtimeValidationCode ?: error.error.name)
            )
        } catch (error: IllegalArgumentException) {
            throw GuideSecurityException("datapack canonical bytes 不能通过 W5-01 schema/exact-byte 复核：" + error.message)
        }
        if (verified.decoded != reverified.decoded) {
            throw GuideSecurityException("datapack typed pack/canonical bytes/artifact 摘要链不一致")
        }
        if (verified.signatureVerification != reverified.signatureVerification) {
            throw GuideSecurityException("datapack detached signature 与真实验签结果不一致")
        }
    }

    private fun metadataFor(pack: DisDatapack, item: DisDatapackItem, today: LocalDate): GuideItemMetadata {
        val provenanceOverride = item.provenance
        val verifiedAt = LocalDate.parse(provenanceOverride?.verifiedAt ?: pack.verifiedAt)
        val reviewBy = LocalDate.parse(provenanceOverride?.reviewBy ?: pack.reviewBy)
        if (reviewBy.isBefore(verifiedAt)) {
            throw GuideDefinitionException("guide 条目 reviewBy 早于 verifiedAt：" + item.id)
        }
        return GuideItemMetadata(
            sources = provenanceOverride?.sources ?: pack.sources,
            verifiedAt = verifiedAt,
            reviewBy = reviewBy,
            verificationLevel = provenanceOverride?.verificationLevel ?: pack.verificationLevel,
            freshness = if (today.isAfter(reviewBy)) DataPackFreshness.REVIEW_DUE else DataPackFreshness.CURRENT
        )
    }

    private fun validateProcedure(pack: DisDatapack, item: DisDatapackItem.ProcedureGuide) {
        requireStableTokens(item.steps.map { it.id }, "流程步骤 ID", item.id)
        requireStableTokens(item.questions.map { it.id }, "流程问题 ID", item.id)
        requireUnique(item.steps.map { it.id }, "流程步骤 ID", item.id)
        requireUnique(item.questions.map { it.id }, "流程问题 ID", item.id)
        requireUnique(item.materials.map { it.name }, "流程材料名称", item.id)
        if (item.dependsOn.isNotEmpty()) {
            throw GuideDefinitionException("procedure-guide dependsOn 语义尚未由契约明确，拒绝静默执行：" + item.id)
        }
        val stepIndex = item.steps.mapIndexed { index, step -> step.id to index }.toMap()
        item.questions.forEach { question ->
            requireUnique(question.options.map { it.value }, "问题选项值", item.id + "/" + question.id)
            question.options.forEach { option ->
                val target = option.nextStepId ?: return@forEach
                if (target !in stepIndex) {
                    throw GuideDefinitionException(
                        "流程分支目标不存在：" + item.id + "/" + question.id + " -> " + target
                    )
                }
            }
        }
        val schoolId = SchoolId(pack.schoolId)
        item.placeRef?.let { GuidePlaceRefs.parse(it, schoolId, "流程 placeRef") }
        item.steps.forEach { step ->
            step.placeRef?.let { GuidePlaceRefs.parse(it, schoolId, "流程步骤 placeRef") }
        }
    }

    private fun validateOpportunity(item: DisDatapackItem.OpportunityCatalog) {
        requireStableTokens(item.requirements.map { it.id }, "资格要求 ID", item.id)
        requireUnique(item.requirements.map { it.id }, "资格要求 ID", item.id)
        requireUnique(item.materials.map { it.name }, "机会材料名称", item.id)
        item.deadlineAt?.let { raw ->
            try {
                OffsetDateTime.parse(raw)
            } catch (error: DateTimeParseException) {
                throw GuideDefinitionException("机会 deadlineAt 不是合法 ISO date-time：" + item.id)
            }
        }
    }

    private fun requireUnique(values: List<String>, label: String, owner: String) {
        if (values.distinct().size != values.size) {
            throw GuideDefinitionException(label + "重复：" + owner)
        }
    }

    private fun requireStableTokens(values: List<String>, label: String, owner: String) {
        values.forEach { value ->
            val valid = value.isNotBlank() && value.length <= 120 &&
                value.none { it.isISOControl() || it.isWhitespace() } &&
                value.all { it.isLetterOrDigit() || it in "_-./:" }
            if (!valid) {
                throw GuideDefinitionException(label + "含空白、控制字符或非法字符：" + owner)
            }
        }
    }
}
