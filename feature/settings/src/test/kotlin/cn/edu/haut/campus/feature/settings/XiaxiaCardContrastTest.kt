package cn.edu.haut.campus.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.theme.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.theme.WallpaperThemeEngine
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.XiaxiaSkin
import cn.edu.haut.campus.feature.settings.root.theme.XiaxiaSavedFeedback
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-320dpi")
class XiaxiaCardContrastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun lightWallpaperCards() = checkCards(dark = false)
    @Test fun darkWallpaperCards() = checkCards(dark = true)

    private fun checkCards(dark: Boolean) {
        // 使用同一张均匀灰图，卡片外的同一行就是它下方未经投影污染的壁纸底色。
        val file = File.createTempFile("wallpaper", ".png", RuntimeEnvironment.getApplication().cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.GRAY)
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            assertNotNull(runBlocking { WallpaperThemeEngine.loadOrDecodeBitmap(file.absolutePath) })
            var skin by mutableStateOf(XiaxiaSkin.BASE)
            var ink = Color.Unspecified
            var surface = Color.Unspecified
            var accent = Color.Unspecified
            lateinit var view: View
            compose.setContent {
                view = LocalView.current
                HautCampusTheme(
                    darkTheme = dark, customWallpaperPath = file.absolutePath,
                    wallpaperBlurDp = 0f, wallpaperCardAlpha = .18f, userReducedMotion = true,
                    xiaxia = XiaxiaMix(skin)
                ) {
                    assertTrue(XPeachTheme.hasActiveBackdrop && !XPeachTheme.isLiquidGlass)
                    ink = MaterialTheme.colorScheme.onSurface
                    surface = MaterialTheme.colorScheme.surface
                    accent = XPeachTheme.primaryAccentCardColor
                    SettingsRootScaffold(
                        showSystemSettingsMenu = true, hasExternalBack = false,
                        activeSchoolName = "示例学校", activeProfileLabel = "示例档案",
                        versionText = "测试版", teachingWeek = null, feedbackText = XiaxiaSavedFeedback,
                        onNavigateBack = {}, onOpenSystemSettings = {}, onNavigateToImporter = {},
                        onShowImportHistory = {}, onDismissFeedback = {}, profileHomeContent = {},
                        systemSettingsContent = {
                            XPeachCard(Modifier.fillMaxWidth().testTag("plain_card")) { Text("卡片正文") }
                        }
                    )
                }
            }
            val failures = mutableListOf<String>()
            for (style in listOf(XiaxiaSkin.BASE, XiaxiaSkin.GEOMETRY, XiaxiaSkin.BRUTAL, XiaxiaSkin.PIXEL)) {
                compose.runOnIdle { skin = style }
                // 直接画出 Compose 宿主，避免 JVM 测试等待系统窗口的异步截屏。
                val pixels = compose.runOnIdle {
                    val frame = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                    view.draw(Canvas(frame))
                    frame.asImageBitmap().toPixelMap()
                }
                assertEquals(.18f, surface.alpha, .005f)
                assertEquals(.18f * 1.02f, accent.alpha, .005f)
                fun checkCard(tag: String, text: String, color: Color) {
                    val bounds = compose.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    val body = compose.onNodeWithText(text).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    val y = body.center.y.toInt()
                    val backdrop = pixels[1, y]
                    // 在首字左侧紧贴文字取底色，避开抗锯齿笔画、边框和顶部装饰。
                    val background = pixels[body.left.toInt() - 2, y]
                    val outside = pixels[bounds.right.toInt() + 1, y]
                    val first = ink.luminance() + .05f
                    val second = background.luminance() + .05f
                    val ratio = maxOf(first, second) / minOf(first, second)
                    if (ratio < 4.5f || !background.near(color.compositeOver(backdrop))) {
                        failures += "$style $tag 正文对比度 $ratio 或底色不符"
                    }
                    if (style != XiaxiaSkin.BASE && !outside.near(ink)) {
                        failures += "$style $tag 缺少轮廓外投影"
                    }
                }
                checkCard("plain_card", "卡片正文", surface)
                checkCard("settings_root_feedback_card", XiaxiaSavedFeedback, accent)
            }
            assertTrue(failures.joinToString(), failures.isEmpty())
        } finally {
            file.delete()
            WallpaperThemeEngine.getCachedBitmap(file.absolutePath)
        }
    }

    private fun Color.near(other: Color): Boolean =
        abs(red - other.red) < .015f && abs(green - other.green) < .015f &&
            abs(blue - other.blue) < .015f && abs(alpha - other.alpha) < .015f
}
