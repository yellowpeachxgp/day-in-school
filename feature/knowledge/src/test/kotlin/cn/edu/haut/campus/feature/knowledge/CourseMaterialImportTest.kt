package cn.edu.haut.campus.feature.knowledge

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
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
            val provider = NoteDocumentProvider(file)
            provider.attachInfo(context, ProviderInfo().apply { authority = "course.example" })
            ShadowContentResolver.registerProviderInternal("course.example", provider)
            val scope = SchoolAccountScope(
                schoolId = SchoolId("haut"),
                accountId = AccountId("account-test"),
                profileId = ProfileId("profile-test")
            )
            val course = CourseAssociation("course-test", "线性代数", teachingWeek = 7)

            val request = readCourseMaterialDocument(
                context.contentResolver, Uri.parse("content://course.example/selected"), scope, course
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

    private class NoteDocumentProvider(private val file: File) : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri) = "text/plain"

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf("课堂笔记.txt")) }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    }
}
