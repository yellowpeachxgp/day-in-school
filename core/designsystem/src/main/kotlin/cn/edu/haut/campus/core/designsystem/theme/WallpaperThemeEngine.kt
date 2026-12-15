package cn.edu.haut.campus.core.designsystem.theme

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class WallpaperImportResult(
    val localFilePath: String,
    val primarySeedArgb: Long,
    val extractedSwatches: List<Long>,
    val statusMessage: String = "已应用背景图"
)

/**
 * 自定义背景图导入、系统桌面背景同步、内存缓存与多簇 HSV 智能取色引擎：
 * - 支持一键同步 Android 系统桌面壁纸 (`WallpaperManager`) 或提取系统桌面主题色 (`WallpaperColors` + Material You)
 * - 当系统处于动态壁纸或受 Android 13+ 沙箱限制无法直接读取像素时，基于系统桌面真实色彩自动合成高分辨率液态流光壁纸
 * - 通过 18 色相桶加权聚类提取最具代表性的 5 款主题色，赋色给按钮、菜单、导航栏与毛玻璃卡片模板
 */
object WallpaperThemeEngine {

    private val bitmapMemoryCache = ConcurrentHashMap<String, ImageBitmap>()

    fun getCachedBitmap(path: String): ImageBitmap? {
        val cached = bitmapMemoryCache[path] ?: return null
        if (File(path).isFile) return cached
        // 擦除后的旧路径不能再从进程缓存取回图片。
        bitmapMemoryCache.remove(path, cached)
        return null
    }

    fun hasSystemWallpaperPermission(context: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun requiredWallpaperPermissionName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    suspend fun loadOrDecodeBitmap(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
        getCachedBitmap(path)?.let { return@withContext it }
        runCatching {
            val file = File(path)
            if (!file.exists()) return@runCatching null
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
            val imageBitmap = bmp.asImageBitmap()
            bitmapMemoryCache[path] = imageBitmap
            imageBitmap
        }.getOrNull()
    }

    suspend fun importWallpaperAndExtractPalette(
        context: Context,
        sourceUri: Uri
    ): Result<WallpaperImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth.coerceAtLeast(1)
            val rawH = boundsOpts.outHeight.coerceAtLeast(1)
            var sampleSize = 1
            val maxEdge = maxOf(rawW, rawH)
            while (maxEdge / sampleSize > 1600) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decodedBitmap = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: throw IllegalStateException("无法读取所选图片内容")

            saveBitmapAndBuildResult(
                context = context,
                bitmap = decodedBitmap,
                extraSwatches = emptyList(),
                statusMessage = "已应用相册背景"
            )
        }
    }

    /**
     * 一键获取用户的系统桌面壁纸并提取桌面主题色。
     */
    suspend fun syncSystemDesktopWallpaper(
        context: Context
    ): Result<WallpaperImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            val systemColors = extractSystemDesktopSwatchesInternal(context, wm)
            val directBitmap = tryReadSystemWallpaperBitmap(wm)

            if (directBitmap != null && directBitmap.width >= 32 && directBitmap.height >= 32) {
                val scaled = downscaleBitmapIfNeeded(directBitmap, maxEdgeLimit = 1600)
                saveBitmapAndBuildResult(
                    context = context,
                    bitmap = scaled,
                    extraSwatches = systemColors,
                    statusMessage = "已同步系统壁纸"
                )
            } else {
                val synthesized = renderSystemDesktopLiquidMeshBitmap(
                    swatches = systemColors,
                    width = 1080,
                    height = 2160
                )
                saveBitmapAndBuildResult(
                    context = context,
                    bitmap = synthesized,
                    extraSwatches = systemColors,
                    statusMessage = "已根据系统壁纸生成背景"
                )
            }
        }
    }

    /**
     * 仅提取系统桌面主题色（不覆盖当前自定义壁纸图片，返回最多 5 款桌面色彩）。
     */
    suspend fun extractSystemDesktopColorsOnly(
        context: Context
    ): Result<List<Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            val directBitmap = tryReadSystemWallpaperBitmap(wm)
            val osColors = extractSystemDesktopSwatchesInternal(context, wm)
            val bitmapColors = if (directBitmap != null && directBitmap.width >= 32) {
                extractPaletteSwatchesFromBitmap(directBitmap)
            } else {
                emptyList()
            }
            mergeDistinctSwatches(osColors + bitmapColors).ifEmpty {
                ColorTokens.PaletteSeeds.DefaultSystemFallbackSwatches
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryReadSystemWallpaperBitmap(wm: WallpaperManager): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            for (flag in intArrayOf(WallpaperManager.FLAG_SYSTEM, WallpaperManager.FLAG_LOCK)) {
                val pfd = runCatching { wm.getWallpaperFile(flag) }.getOrNull()
                if (pfd != null) {
                    val decoded = runCatching {
                        pfd.use { descriptor ->
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFileDescriptor(descriptor.fileDescriptor, null, bounds)
                            var sample = 1
                            val maxEdge = maxOf(bounds.outWidth.coerceAtLeast(1), bounds.outHeight.coerceAtLeast(1))
                            while (maxEdge / sample > 1600) {
                                sample *= 2
                            }
                            val opts = BitmapFactory.Options().apply {
                                inSampleSize = sample
                                inPreferredConfig = Bitmap.Config.ARGB_8888
                            }
                            BitmapFactory.decodeFileDescriptor(descriptor.fileDescriptor, null, opts)
                        }
                    }.getOrNull()
                    if (decoded != null) return decoded
                }
            }
        }
        val drawableCandidates = listOf(
            runCatching { wm.peekDrawable() }.getOrNull(),
            runCatching { wm.drawable }.getOrNull(),
            runCatching { wm.fastDrawable }.getOrNull()
        )
        for (d in drawableCandidates) {
            if (d != null) {
                val bmp = runCatching { drawableToBitmap(d) }.getOrNull()
                if (bmp != null && bmp.width >= 32 && bmp.height >= 32) {
                    return bmp
                }
            }
        }
        return null
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val w = drawable.intrinsicWidth.coerceIn(360, 1440)
        val h = drawable.intrinsicHeight.coerceIn(640, 2560)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun downscaleBitmapIfNeeded(source: Bitmap, maxEdgeLimit: Int): Bitmap {
        val maxEdge = maxOf(source.width, source.height)
        if (maxEdge <= maxEdgeLimit) return source
        val ratio = maxEdgeLimit.toFloat() / maxEdge.toFloat()
        val targetW = (source.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    @SuppressLint("MissingPermission")
    private fun extractSystemDesktopSwatchesInternal(
        context: Context,
        wm: WallpaperManager
    ): List<Long> {
        val rawCandidates = mutableListOf<Long>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            for (flag in intArrayOf(WallpaperManager.FLAG_SYSTEM, WallpaperManager.FLAG_LOCK)) {
                val wc = runCatching { wm.getWallpaperColors(flag) }.getOrNull()
                if (wc != null) {
                    rawCandidates.add(0xFF000000L or (wc.primaryColor.toArgb().toLong() and 0xFFFFFFL))
                    wc.secondaryColor?.let {
                        rawCandidates.add(0xFF000000L or (it.toArgb().toLong() and 0xFFFFFFL))
                    }
                    wc.tertiaryColor?.let {
                        rawCandidates.add(0xFF000000L or (it.toArgb().toLong() and 0xFFFFFFL))
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sysResIds = intArrayOf(
                android.R.color.system_accent1_500,
                android.R.color.system_accent2_500,
                android.R.color.system_accent3_500,
                android.R.color.system_accent1_600,
                android.R.color.system_accent3_600
            )
            for (resId in sysResIds) {
                runCatching {
                    val c = ContextCompat.getColor(context, resId)
                    rawCandidates.add(0xFF000000L or (c.toLong() and 0xFFFFFFL))
                }
            }
        }
        return mergeDistinctSwatches(rawCandidates).ifEmpty {
            ColorTokens.PaletteSeeds.DefaultSystemFallbackSwatches
        }
    }

    private fun mergeDistinctSwatches(candidates: List<Long>): List<Long> {
        val result = mutableListOf<Long>()
        val hsvA = FloatArray(3)
        val hsvB = FloatArray(3)
        for (raw in candidates) {
            android.graphics.Color.colorToHSV(raw.toInt(), hsvA)
            val normSat = hsvA[1].coerceIn(0.32f, 0.88f)
            val normVal = hsvA[2].coerceIn(0.45f, 0.88f)
            val normalizedInt = android.graphics.Color.HSVToColor(floatArrayOf(hsvA[0], normSat, normVal))
            val normalizedLong = 0xFF000000L or (normalizedInt.toLong() and 0xFFFFFFL)
            val isDuplicate = result.any { existing ->
                android.graphics.Color.colorToHSV(existing.toInt(), hsvB)
                val hueDiff = abs(hsvA[0] - hsvB[0])
                val circularDiff = minOf(hueDiff, 360f - hueDiff)
                circularDiff < 20f && abs(hsvA[1] - hsvB[1]) < 0.22f
            }
            if (!isDuplicate) {
                result.add(normalizedLong)
                if (result.size >= 5) break
            }
        }
        return result
    }

    private fun renderSystemDesktopLiquidMeshBitmap(
        swatches: List<Long>,
        width: Int,
        height: Int
    ): Bitmap {
        val fallbacks = ColorTokens.PaletteSeeds.MeshFallbackSwatches
        val c0 = (swatches.getOrElse(0) { fallbacks[0] }).toInt()
        val c1 = (swatches.getOrElse(1) { fallbacks[1] }).toInt()
        val c2 = (swatches.getOrElse(2) { fallbacks[2] }).toInt()
        val c3 = (swatches.getOrElse(3) { fallbacks[3] }).toInt()
        val c4 = (swatches.getOrElse(4) { fallbacks[4] }).toInt()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                intArrayOf(c0, c1, c2),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), basePaint)

        fun drawOrb(cx: Float, cy: Float, radius: Float, colorInt: Int, alphaInt: Int) {
            val r = (colorInt shr 16) and 0xFF
            val g = (colorInt shr 8) and 0xFF
            val b = colorInt and 0xFF
            val centerColor = (alphaInt shl 24) or (r shl 16) or (g shl 8) or b
            val edgeColor = (0x00 shl 24) or (r shl 16) or (g shl 8) or b
            val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    intArrayOf(centerColor, edgeColor),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, radius, orbPaint)
        }

        drawOrb(width * 0.18f, height * 0.20f, width * 0.78f, c4, 210)
        drawOrb(width * 0.85f, height * 0.28f, width * 0.72f, c3, 195)
        drawOrb(width * 0.25f, height * 0.74f, width * 0.82f, c2, 185)
        drawOrb(width * 0.80f, height * 0.82f, width * 0.75f, c0, 200)
        return bitmap
    }

    private fun saveBitmapAndBuildResult(
        context: Context,
        bitmap: Bitmap,
        extraSwatches: List<Long>,
        statusMessage: String
    ): WallpaperImportResult {
        val wallpapersDir = File(context.filesDir, "wallpapers").apply { mkdirs() }
        // 同一目录可以同时存放多个档案的壁纸。替换旧图由持有旧路径的档案负责。
        check(!java.nio.file.Files.isSymbolicLink(wallpapersDir.toPath())) { "壁纸目录异常" }
        val targetFile = File.createTempFile("custom_theme_wallpaper_", ".jpg", wallpapersDir)
        try {
            FileOutputStream(targetFile).use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) { "壁纸写入失败" }
                out.flush()
            }
        } catch (failure: Throwable) {
            targetFile.delete()
            throw failure
        }

        bitmapMemoryCache.clear()
        bitmapMemoryCache[targetFile.absolutePath] = bitmap.asImageBitmap()

        val bitmapSwatches = extractPaletteSwatchesFromBitmap(bitmap)
        val mergedSwatches = mergeDistinctSwatches(extraSwatches + bitmapSwatches).ifEmpty { bitmapSwatches }
        val primarySeed = mergedSwatches.firstOrNull() ?: ColorTokens.FallbackAccentSeedArgb

        return WallpaperImportResult(
            localFilePath = targetFile.absolutePath,
            primarySeedArgb = primarySeed,
            extractedSwatches = mergedSwatches,
            statusMessage = statusMessage
        )
    }

    /**
     * 基于 18 色相桶与饱和度/明度视觉显著性权重的智能取色算法。
     */
    fun extractPaletteSwatchesFromBitmap(bitmap: Bitmap): List<Long> {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return listOf(ColorTokens.HautBlueSeedArgb)

        val stepX = (w / 48).coerceAtLeast(1)
        val stepY = (h / 48).coerceAtLeast(1)

        val bucketCount = 18
        val bucketWeight = FloatArray(bucketCount)
        val bucketHueSum = FloatArray(bucketCount)
        val bucketSatSum = FloatArray(bucketCount)
        val bucketValSum = FloatArray(bucketCount)

        val hsv = FloatArray(3)
        var x = 0
        while (x < w) {
            var y = 0
            while (y < h) {
                val pixel = bitmap.getPixel(x, y)
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha >= 128) {
                    android.graphics.Color.colorToHSV(pixel, hsv)
                    val hue = hsv[0]
                    val sat = hsv[1]
                    val value = hsv[2]
                    if (sat >= 0.12f && value in 0.16f..0.96f) {
                        val idx = ((hue / 20f).toInt()).coerceIn(0, bucketCount - 1)
                        val vibrancyWeight = (sat * 1.5f + 0.15f) * (1.05f - abs(value - 0.62f))
                        bucketWeight[idx] += vibrancyWeight
                        bucketHueSum[idx] += hue * vibrancyWeight
                        bucketSatSum[idx] += sat * vibrancyWeight
                        bucketValSum[idx] += value * vibrancyWeight
                    }
                }
                y += stepY
            }
            x += stepX
        }

        val rankedBuckets = (0 until bucketCount)
            .filter { bucketWeight[it] > 0.1f }
            .sortedByDescending { bucketWeight[it] }

        val extracted = mutableListOf<Long>()
        val chosenHues = mutableListOf<Float>()

        for (idx in rankedBuckets) {
            val weight = bucketWeight[idx]
            val avgHue = (bucketHueSum[idx] / weight).coerceIn(0f, 360f)
            val avgSat = (bucketSatSum[idx] / weight).coerceIn(0.45f, 0.85f)
            val avgVal = (bucketValSum[idx] / weight).coerceIn(0.52f, 0.82f)

            val tooClose = chosenHues.any { existingHue ->
                val diff = abs(existingHue - avgHue)
                minOf(diff, 360f - diff) < 28f
            }
            if (!tooClose) {
                chosenHues.add(avgHue)
                val colorInt = android.graphics.Color.HSVToColor(floatArrayOf(avgHue, avgSat, avgVal))
                val argbLong = 0xFF000000L or (colorInt.toLong() and 0xFFFFFFL)
                extracted.add(argbLong)
                if (extracted.size >= 5) break
            }
        }

        if (extracted.isEmpty()) {
            extracted.addAll(ColorTokens.PaletteSeeds.DefaultBitmapFallbackSwatches)
        }
        return extracted
    }
}
