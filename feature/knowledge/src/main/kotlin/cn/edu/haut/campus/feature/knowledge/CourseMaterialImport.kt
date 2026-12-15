package cn.edu.haut.campus.feature.knowledge

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.model.SchoolAccountScope
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

private val materialKinds = mapOf(
    "application/pdf" to CourseMaterialKind.PDF,
    "application/vnd.ms-powerpoint" to CourseMaterialKind.SLIDES,
    "application/vnd.openxmlformats-officedocument.presentationml.presentation" to CourseMaterialKind.SLIDES,
    "image/jpeg" to CourseMaterialKind.PHOTO,
    "image/png" to CourseMaterialKind.PHOTO,
    "image/webp" to CourseMaterialKind.PHOTO,
    "text/plain" to CourseMaterialKind.NOTE,
    "text/markdown" to CourseMaterialKind.NOTE,
    "text/x-markdown" to CourseMaterialKind.NOTE
)

internal val courseMaterialMimeTypes = materialKinds.keys.toList()

internal class CoursePhotoTooLarge(val maxPixels: Long) : IllegalArgumentException("照片超过端侧 OCR 像素上限")

/**
 * 同一个宿主许可贯穿导入。整次任务登记撤权，每一步再与撤权串行准入，耗时工作在锁外执行。
 */
internal class CourseMaterialImportPermit(
    private val session: KnowledgeQaSession,
    private val job: Job
) {
    fun register(): DisposableHandle =
        session.submitImportStep(cancel = { job.cancel() }, admit = { job.ensureActive() })
            ?: throw CancellationException("课程资料导入会话已失效")

    fun admit() {
        register().dispose()
        job.ensureActive()
    }

    fun ensureActive() = job.ensureActive()

    fun authorizeArchiveCommit(mark: () -> Unit) {
        val admitted = session.submitImportStep(cancel = {}, admit = {
            job.ensureActive()
            mark()
        }) ?: throw CancellationException("课程资料归档会话已失效")
        admitted.dispose()
    }

    fun publish(update: () -> Unit) {
        session.submitImportStep(cancel = {}, admit = { if (job.isActive) update() })?.dispose()
    }
}

/** 只读取用户本次挑选的文档，归档到当前会话后无需保留 URI 授权。 */
internal suspend fun readCourseMaterialDocument(
    resolver: ContentResolver,
    uri: Uri,
    scope: SchoolAccountScope,
    course: CourseAssociation,
    maxPhotoPixels: Long,
    permit: CourseMaterialImportPermit
): ArchiveMaterialRequest {
    val pending = AtomicReference<ArchiveMaterialRequest?>()
    try {
        runInterruptible(Dispatchers.IO) {
            require(uri.scheme == ContentResolver.SCHEME_CONTENT) { "请选择系统文件选择器提供的文档" }
            // 每次平台请求都在 IO 线程准入。锁内只登记，平台调用与读取在锁外。
            permit.admit()
            val mimeType = resolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val kind = requireNotNull(materialKinds[mimeType]) { "不支持此课程资料格式" }
            permit.admit()
            val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            }
            val fileName = displayName.orEmpty().substringAfterLast('/').substringAfterLast('\\')
                .filterNot(Char::isISOControl).trim().take(256).ifBlank { "课程资料" }
            val title = fileName.substringBeforeLast('.').ifBlank { fileName }
            permit.admit()
            requireNotNull(resolver.openInputStream(uri)) { "无法读取所选文档" }.use { input ->
                val bytes = input.readCourseMaterialBytes(permit)
                try {
                    permit.ensureActive()
                    validateCourseMaterialBytes(kind, bytes, maxPhotoPixels)
                    permit.ensureActive()
                    pending.set(ArchiveMaterialRequest(scope, course, kind, title, null, fileName, mimeType, bytes))
                } finally {
                    bytes.fill(0)
                }
            }
        }
        return checkNotNull(pending.getAndSet(null))
    } finally {
        // IO 完成后若回切前取消，调用方尚未拥有请求副本，由读档方清零。
        pending.getAndSet(null)?.contentBytes?.fill(0)
    }
}

private fun InputStream.readCourseMaterialBytes(permit: CourseMaterialImportPermit): ByteArray =
    WipingDocumentBuffer().use { output ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        try {
            while (true) {
                permit.ensureActive()
                val count = read(buffer)
                if (count == -1) break
                require(count > 0 && output.size() + count <= ArchiveMaterialRequest.MAX_CONTENT_BYTES) {
                    "课程资料超过归档大小上限"
                }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } finally {
            buffer.fill(0)
        }
    }

internal fun validatePackageDocument(request: ArchiveMaterialRequest, maxPixels: Long) {
    val kind = requireNotNull(materialKinds[request.mimeType])
    require(request.kind == kind || request.kind == CourseMaterialKind.SLIDES ||
        (request.kind == CourseMaterialKind.ASSIGNMENT && kind == CourseMaterialKind.NOTE))
    validateCourseMaterialBytes(kind, request.contentBytes, maxPixels)
}

private fun validateCourseMaterialBytes(kind: CourseMaterialKind, bytes: ByteArray, maxPhotoPixels: Long) {
    when (kind) {
        CourseMaterialKind.NOTE -> {
            val text = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes))
            if (text.hasArray()) text.array().fill(0.toChar())
        }
        CourseMaterialKind.PHOTO -> {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val pixels = bounds.outWidth.toLong() * bounds.outHeight
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "照片无法识别" }
            if (pixels > maxPhotoPixels) throw CoursePhotoTooLarge(maxPhotoPixels)
        }
        else -> Unit
    }
}

private class WipingDocumentBuffer : ByteArrayOutputStream(DEFAULT_BUFFER_SIZE) {
    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        val previous = buf
        try {
            super.write(bytes, offset, length)
        } finally {
            if (buf !== previous) previous.fill(0)
        }
    }

    override fun close() {
        buf.fill(0)
        reset()
    }
}
