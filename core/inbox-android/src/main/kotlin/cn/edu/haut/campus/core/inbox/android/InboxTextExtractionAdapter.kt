package cn.edu.haut.campus.core.inbox.android

import android.content.Context
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.ExtractedTextLine
import cn.edu.haut.campus.core.inbox.InboxLineBounds
import cn.edu.haut.campus.core.inbox.TextExtractor
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.StoredBlobRef
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextCoordinateSpace
import cn.edu.haut.campus.core.textextract.TextExtractErrorKind
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.core.textextract.TextExtractionContext
import cn.edu.haut.campus.core.textextract.TextExtractionException
import cn.edu.haut.campus.core.textextract.android.AndroidTextExtractors
import cn.edu.haut.campus.core.textextract.android.decodeArgbImage
import cn.edu.haut.campus.core.vault.VaultBlobStore

/**
 * W2-04 OCR/PDF 抽取路径与收件箱解析内核之间的适配器。
 * 从 blob_store 读原件字节，按类型选择图片识别或 PDF 逐页抽取；
 * 不支持的类型显式失败，不静默降级、不联网。
 */
class InboxTextExtractionAdapter(
    private val blobStore: VaultBlobStore,
    private val scope: SchoolAccountScope,
    private val engineProvider: () -> TextExtractPort
) : TextExtractor {

    @Volatile
    private var cachedEngine: TextExtractPort? = null

    /** 引擎数 MB 且首次加载昂贵；只在第一次真实抽取时创建，失败即 fail-closed 不缓存。 */
    private fun engine(): TextExtractPort {
        cachedEngine?.let { return it }
        return synchronized(this) {
            cachedEngine ?: engineProvider().also { cachedEngine = it }
        }
    }

    override suspend fun extract(blob: StoredBlobRef): ExtractedText {
        require(blob.scope == scope) { "只能抽取本 scope 的收件箱原件" }
        val stored = blobStore.get(blob.blobId, scope)
            ?: throw TextExtractionException(TextExtractErrorKind.INVALID_INPUT, "原件 blob 不存在或不在本 scope")
        return extractBytes(stored.content(), blob.mimeType, blob.sha256)
    }

    /** 分享切号时可在原件提交前取消，抽取结果仍带同一内容摘要。 */
    internal suspend fun extractBytes(bytes: ByteArray, mimeType: String, hash: String = Digests.sha256Hex(bytes)): ExtractedText {
        val extractionContext = TextExtractionContext(scope = scope, sourceRecordId = hash)
        val engine = engine()
        val result = when {
            mimeType == "application/pdf" -> engine.extractPdf(
                PdfExtractionRequest(pdfBytes = bytes, context = extractionContext)
            )
            mimeType.startsWith("image/") -> engine.extractImage(
                ImageExtractionRequest(
                    image = bytes.decodeArgbImage(),
                    context = extractionContext,
                    sourceHashSha256 = hash
                )
            )
            else -> throw TextExtractionException(
                TextExtractErrorKind.INVALID_INPUT,
                "不支持的原件类型"
            )
        }
        return toInboxExtractedText(result)
    }

    companion object {
        @Volatile
        private var sharedEngine: TextExtractPort? = null

        /** 进程级 OCR/PDF 引擎；模型数 MB 且 ONNX 会话不可并行，懒加载单例复用。hash 失配 fail-closed。 */
        fun sharedEngine(context: Context): TextExtractPort {
            sharedEngine?.let { return it }
            return synchronized(this) {
                sharedEngine ?: AndroidTextExtractors.create(context.applicationContext).also { sharedEngine = it }
            }
        }

        /** 仅测试与进程退出清理使用；生产路径不主动关闭共享引擎。 */
        fun resetSharedEngineForTest() {
            synchronized(this) {
                sharedEngine?.close()
                sharedEngine = null
            }
        }

        /** 把 W2-04 抽取结果转成纯 JVM 解析输入；行字符区间按换行连接重算，与 plainText 严格一致。 */
        fun toInboxExtractedText(result: cn.edu.haut.campus.core.textextract.ExtractedText): ExtractedText {
            val rows = ArrayList<ExtractedTextLine>()
            val builder = StringBuilder()
            result.lines.forEachIndexed { index, line ->
                if (index > 0) builder.append('\n')
                val start = builder.length
                builder.append(line.text)
                rows += ExtractedTextLine(
                    lineIndex = index,
                    pageIndex = line.pageIndex,
                    startOffset = start,
                    endOffset = builder.length,
                    text = line.text,
                    bounds = line.box.let { box ->
                        val image = line.coordinateSpace == TextCoordinateSpace.IMAGE_PIXEL_TOP_LEFT
                        val width = if (image) result.metadata.sourceWidth ?: return@let null else 1f
                        val height = if (image) result.metadata.sourceHeight ?: return@let null else 1f
                        if (width <= 0f || height <= 0f) return@let null
                        InboxLineBounds(box.minX / width, box.minY / height, box.maxX / width, box.maxY / height)
                    }
                )
            }
            if (rows.isEmpty()) {
                return ExtractedText.fromPlainText("")
            }
            return ExtractedText(plainText = builder.toString(), lines = rows)
        }
    }
}
