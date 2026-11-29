package cn.edu.haut.campus.feature.knowledge

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.textextract.ocr.PaddleOcrConfig
import java.io.File
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CourseMaterialImportTest {
    @Test
    fun selectedDocumentUsesItsActualBytesAndTheCurrentCourseAndProfile() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val bytes = "初等变换不改变矩阵的秩。".toByteArray(Charsets.UTF_8)
        val file = File.createTempFile("cis-knowledge-note", ".txt", context.cacheDir)
        try {
            file.writeBytes(bytes)
            val provider = FixtureDocumentProvider(file)
            provider.attachInfo(context, ProviderInfo().apply { authority = "course.example" })
            ShadowContentResolver.registerProviderInternal("course.example", provider)
            val scope = SchoolAccountScope(
                schoolId = SchoolId("haut"),
                accountId = AccountId("account-test"),
                profileId = ProfileId("profile-test")
            )
            val course = CourseAssociation("course-test", "线性代数", teachingWeek = 7)

            val request = readCourseMaterialDocument(
                context.contentResolver, Uri.parse("content://course.example/selected"), scope, course,
                maxPhotoPixels = PaddleOcrConfig().maxInputPixels,
                permit = fixturePermit()
            )

            assertEquals(scope, request.scope)
            assertEquals(course, request.course)
            assertEquals("课堂笔记.txt", request.fileName)
            assertEquals(CourseMaterialKind.NOTE, request.kind)
            assertArrayEquals(bytes, request.contentBytes)
        } finally {
            file.delete()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun photoImportAcceptsExactOcrBudgetAndRejectsTheNextWidth() = runBlocking {
        val limit = PaddleOcrConfig().maxInputPixels
        assertEquals(12_000_000L, limit)
        val accepted = readPhoto(width = 4000, maxPhotoPixels = limit)
        assertEquals(CourseMaterialKind.PHOTO, accepted.kind)
        assertTrue(accepted.contentBytes.isNotEmpty())

        val rejected = runCatching { readPhoto(width = 4001, maxPhotoPixels = limit) }.exceptionOrNull()
        assertTrue(rejected is CoursePhotoTooLarge)
        assertEquals(limit, (rejected as CoursePhotoTooLarge).maxPixels)
    }

    private suspend fun readPhoto(width: Int, maxPhotoPixels: Long): ArchiveMaterialRequest {
        val context = RuntimeEnvironment.getApplication()
        val file = File.createTempFile("cis-knowledge-photo", ".png", context.cacheDir)
        try {
            val image = Bitmap.createBitmap(width, 3000, Bitmap.Config.RGB_565)
            try {
                file.outputStream().use { output -> assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output)) }
            } finally {
                image.recycle()
            }
            val authority = "photo-$width.example"
            val provider = FixtureDocumentProvider(file, mimeType = "image/png", displayName = "课堂照片.png")
            provider.attachInfo(context, ProviderInfo().apply { this.authority = authority })
            ShadowContentResolver.registerProviderInternal(authority, provider)
            return readCourseMaterialDocument(
                context.contentResolver,
                Uri.parse("content://$authority/selected"),
                SchoolAccountScope(
                    schoolId = SchoolId("haut"), accountId = AccountId("account-test"), profileId = ProfileId("profile-test")
                ),
                CourseAssociation("course-test", "线性代数", teachingWeek = 7),
                maxPhotoPixels,
                fixturePermit()
            )
        } finally {
            file.delete()
        }
    }

    private suspend fun fixturePermit(): CourseMaterialImportPermit {
        val session = object : KnowledgeQaSession {
            override val validity = flowOf(true)
            override fun isCurrent() = true
            override suspend fun <T> whileCurrent(block: suspend () -> T): T = block()
            override fun submitImportStep(cancel: () -> Unit, admit: () -> Unit): DisposableHandle {
                admit()
                return DisposableHandle {}
            }
        }
        return CourseMaterialImportPermit(session, currentCoroutineContext().job)
    }

    private class FixtureDocumentProvider(
        private val file: File,
        private val mimeType: String = "text/plain",
        private val displayName: String = "课堂笔记.txt"
    ) : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri) = mimeType

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(displayName)) }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    }
}
