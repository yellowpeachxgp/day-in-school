package cn.edu.haut.campus.core.inbox

import java.security.MessageDigest

/**
 * 摄取层纯 JVM 决策：内容散列、条目状态归约、尺寸上限。
 * 去重链第一层是内容散列（完全相同原件绝不重复建条目）；
 * 第二层是 inbox_proposals 的 (item, parser, fingerprint) 唯一索引；
 * 第三层是应用时的指纹幂等收敛。
 */
object InboxIngestDecisions {
    /** 单条文本/字节原件上限与 Vault blob_store 保持一致。 */
    const val MAX_ORIGINAL_BYTES: Int = 16 * 1024 * 1024
    const val MAX_SHARED_TEXT_CHARS: Int = ExtractedText.MAX_TEXT_CHARS
    const val MAX_SHARED_STREAMS: Int = 9

    /** 域分离内容散列：文本原件与二进制原件永不跨类型碰撞。 */
    fun contentHashForText(text: String): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return digestWithDomain("inbox-text-v1", bytes)
    }

    fun contentHashForBytes(bytes: ByteArray, mimeType: String): String {
        return digestWithDomain("inbox-blob-v1:" + mimeType, bytes)
    }

    private fun digestWithDomain(domain: String, bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(domain.toByteArray(Charsets.UTF_8))
        digest.update(0)
        digest.update(bytes)
        return digest.digest().joinToString(separator = "") { "%02x".format(it) }
    }

    /**
     * 由候选状态归约条目稳定态：全部候选被忽略且无一应用 → IGNORED；
     * 至少一条已应用且其余不再 pending → APPLIED；其余保持 PENDING。
     * 解析失败/无候选不在这里判定，由摄取管线直接写 PARSE_FAILED 或 PENDING。
     */
    fun reduceItemStatus(proposalStatuses: List<InboxProposalStatus>, current: InboxItemStatus): InboxItemStatus {
        if (current == InboxItemStatus.PROCESSING || current == InboxItemStatus.PARSE_FAILED) return current
        if (proposalStatuses.isEmpty()) return current
        val pending = proposalStatuses.count { it == InboxProposalStatus.PENDING }
        val applied = proposalStatuses.count { it == InboxProposalStatus.APPLIED }
        return when {
            pending > 0 -> InboxItemStatus.PENDING
            applied > 0 -> InboxItemStatus.APPLIED
            else -> InboxItemStatus.IGNORED
        }
    }

    /** 分享文本预清洗：去掉 BOM 与零宽字符，裁剪到解析上限；不改动真实内容字符。 */
    fun sanitizeSharedText(raw: String): String {
        val stripped = raw.trimStart('\uFEFF', '\u200B', '\u200C', '\u200D')
        return stripped.take(MAX_SHARED_TEXT_CHARS)
    }
}
