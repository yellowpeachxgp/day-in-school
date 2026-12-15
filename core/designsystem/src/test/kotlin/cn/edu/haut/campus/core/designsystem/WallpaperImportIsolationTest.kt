package cn.edu.haut.campus.core.designsystem

import android.graphics.Bitmap
import android.net.Uri
import cn.edu.haut.campus.core.designsystem.theme.WallpaperThemeEngine
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotEquals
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
    fun importsDoNotSweepOtherProfilesOrExposeDeletedImagesFromMemory() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val source = File.createTempFile("synthetic", ".png", context.cacheDir)
        val copies = mutableListOf<File>()
        try {
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(0xFF56789A.toInt())
            source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            repeat(2) {
                val imported = WallpaperThemeEngine.importWallpaperAndExtractPalette(context, Uri.fromFile(source))
                    .getOrThrow()
                copies.add(File(imported.localFilePath))
            }
            assertNotEquals(copies.first(), copies.last())
            assertTrue(copies.all { it.isFile && it.name.matches(Regex("""custom_theme_wallpaper_[0-9]+\.jpg""")) })
            val path = copies.last().absolutePath
            assertNotNull(WallpaperThemeEngine.getCachedBitmap(path))
            assertTrue(copies.last().delete())
            assertNull(WallpaperThemeEngine.getCachedBitmap(path))
            assertNull(WallpaperThemeEngine.loadOrDecodeBitmap(path))
            assertTrue(copies.first().isFile)
            assertTrue(source.isFile)
        } finally {
            copies.forEach { it.delete() }
            source.delete()
        }
    }
}
