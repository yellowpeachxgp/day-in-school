package cn.edu.haut.campus.core.designsystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import cn.edu.haut.campus.core.designsystem.theme.WallpaperThemeEngine
import java.io.File
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WallpaperImportIsolationTest {
    @Test
    fun abandoningImportBeforePreferenceRegistrationLeavesNoCopyOrCachedImage() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val directory = File(context.filesDir, "wallpapers").apply { mkdirs() }
        val source = File.createTempFile("synthetic", ".png", context.cacheDir)
        val other = File.createTempFile("custom_theme_wallpaper_", ".jpg", directory)
        try {
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(0xFF56789A.toInt())
            source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            source.copyTo(other, overwrite = true)
            val before = directory.list().orEmpty().toSet()
            val original = source.readBytes()
            assertNotNull(WallpaperThemeEngine.loadOrDecodeBitmap(other.absolutePath))
            repeat(2) {
                val draft = WallpaperThemeEngine.importWallpaperAndExtractPalette(context, Uri.fromFile(source))
                    .getOrThrow()
                val prefix = "data:image/jpeg;base64,"
                assertTrue(draft.localFilePath.startsWith(prefix))
                assertFalse(draft.toString().contains(draft.localFilePath))
                val jpeg = Base64.getDecoder().decode(draft.localFilePath.removePrefix(prefix))
                assertNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size))
                assertNull(WallpaperThemeEngine.getCachedBitmap(draft.localFilePath))
                assertEquals(before, directory.list().orEmpty().toSet())
            }
            assertTrue(original.contentEquals(source.readBytes()))
            assertTrue(original.contentEquals(other.readBytes()))
            assertNotNull(WallpaperThemeEngine.getCachedBitmap(other.absolutePath))
            assertTrue(other.delete())
            assertNull(WallpaperThemeEngine.getCachedBitmap(other.absolutePath))
            assertNull(WallpaperThemeEngine.loadOrDecodeBitmap(other.absolutePath))
        } finally {
            other.delete()
            source.delete()
        }
    }
}
