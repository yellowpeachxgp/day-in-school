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
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private val materialKinds = mapOf(
    "application/pdf" to CourseMaterialKind.PDF,
    "image/jpeg" to CourseMaterialKind.PHOTO,
    "image/png" to CourseMaterialKind.PHOTO,
    "image/webp" to CourseMaterialKind.PHOTO,
    "text/plain" to CourseMaterialKind.NOTE,
    "text/markdown" to CourseMaterialKind.NOTE,
    "text/x-markdown" to CourseMaterialKind.NOTE
)

internal val courseMaterialMimeTypes = materialKinds.keys.toList()

internal class CoursePhotoTooLarge(val maxPixels: Long) : IllegalArgumentException("照片超过端侧 OCR 像素上限")

/** 只读取用户本次挑选的文档，归档到当前会话后无需保留 URI 授权。 */
internal suspend fun readCourseMaterialDocument(
    resolver: ContentResolver,
    uri: Uri,
    scope: SchoolAccountScope,
    course: CourseAssociation,
    maxPhotoPixels: Long
): ArchiveMaterialRequest = withContext(Dispatchers.IO) {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT) { "请选择系统文件选择器提供的文档" }
    val mimeType = resolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    val kind = requireNotNull(materialKinds[mimeType]) { "不支持此课程资料格式" }
    val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
    }
    val fileName = displayName.orEmpty().substringAfterLast('/').substringAfterLast('\\')
        .filterNot(Char::isISOControl).trim().take(256).ifBlank { "课程资料" }
    val title = fileName.substringBeforeLast('.').ifBlank { fileName }
    val bytes = requireNotNull(resolver.openInputStream(uri)) { "无法读取所选文档" }.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count == -1) break
            require(count > 0 && output.size() + count <= ArchiveMaterialRequest.MAX_CONTENT_BYTES) {
                "课程资料超过归档大小上限"
            }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
    try {
        when (kind) {
            CourseMaterialKind.NOTE -> Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes))
            CourseMaterialKind.PHOTO -> {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val pixels = bounds.outWidth.toLong() * bounds.outHeight
                require(bounds.outWidth > 0 && bounds.outHeight > 0) { "照片无法识别" }
                if (pixels > maxPhotoPixels) throw CoursePhotoTooLarge(maxPhotoPixels)
            }
            else -> Unit
        }
        ArchiveMaterialRequest(scope, course, kind, title, null, fileName, mimeType, bytes)
    } finally {
        bytes.fill(0)
    }
}
