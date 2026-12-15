package cn.edu.haut.campus.core.database

import android.content.Context
import cn.edu.haut.campus.core.model.json.Digests
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardOpenOption
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val SWAP_PREFIX = "wallpaper-swap-v1:"
private const val JPEG_PREFIX = "data:image/jpeg;base64,"
private val legacyName = Regex("""custom_theme_wallpaper_[0-9]+\.jpg""")
private val ownedName = Regex("""wallpaper_([0-9a-f]{64})_[0-9a-f]{32}\.jpg""")

private fun wallpaperOwner(path: String?): String? = path?.let {
    ownedName.matchEntire(File(it).name)?.groupValues?.get(1)
}

/**
 * 复用档案自己的壁纸偏好作交接记录，擦除入口即使先于主题页面启动也能找到两份文件。
 * 写图前保留旧图并登记新图待清；新图与配色提交时交换两者。恢复只需清理待清一侧。
 */
internal class WallpaperSwap(val visible: String?, val discard: String) {
    init {
        val oldOwner = wallpaperOwner(visible)
        val newOwner = wallpaperOwner(discard)
        if (discard.isBlank() || visible == discard || (oldOwner != null && newOwner != null && oldOwner != newOwner)) {
            throw IOException("壁纸交接记录与档案不符")
        }
    }

    fun requireOwner(profileId: String) {
        val owner = Digests.sha256Hex(profileId)
        if (listOfNotNull(wallpaperOwner(visible), wallpaperOwner(discard)).any { it != owner }) {
            throw IOException("无法核实壁纸所属档案")
        }
    }

    fun encode(): String = SWAP_PREFIX + JSONObject()
        .put("visible", visible.orEmpty())
        .put("discard", discard)
        .toString()

    companion object {
        fun isPending(value: String?): Boolean = value?.startsWith(SWAP_PREFIX) == true

        fun read(value: String?): WallpaperSwap? {
            if (value == null || !isPending(value)) return null
            val json = JSONObject(value.removePrefix(SWAP_PREFIX))
            return WallpaperSwap(json.getString("visible").ifBlank { null }, json.getString("discard"))
        }
    }
}

internal fun visibleWallpaper(value: String?): String? {
    val swap = WallpaperSwap.read(value) ?: return value?.takeIf { it.isNotBlank() }
    return swap.visible
}

internal fun newWallpaperTarget(context: Context, profileId: String): File {
    val owner = Digests.sha256Hex(profileId)
    val id = UUID.randomUUID().toString().replace("-", "")
    return File(File(context.filesDir, "wallpapers"), "wallpaper_${owner}_$id.jpg")
}

/** 只接受取色引擎的内存结果。调用方传来的任意路径都不能被登记为可删除的导入副本。 */
internal fun decodeWallpaperImport(value: String): ByteArray {
    require(value.startsWith(JPEG_PREFIX)) { "请重新选取背景图片" }
    val bytes = Base64.getDecoder().decode(value.substring(JPEG_PREFIX.length))
    require(bytes.size >= 4 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() &&
        bytes[bytes.lastIndex - 1] == 0xff.toByte() && bytes.last() == 0xd9.toByte()
    ) { "壁纸图片不完整" }
    return bytes
}

internal suspend fun writeRegisteredWallpaper(file: File, jpeg: ByteArray) = withContext(Dispatchers.IO) {
    val directory = checkNotNull(file.parentFile)
    if (Files.isSymbolicLink(directory.toPath())) throw IOException("壁纸目录异常")
    Files.createDirectories(directory.toPath())
    // 仅创建登记的新文件，禁止覆盖已有文件或跟随终点链接。
    FileChannel.open(file.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { channel ->
        val bytes = ByteBuffer.wrap(jpeg)
        while (bytes.hasRemaining()) channel.write(bytes)
        channel.force(true)
    }
}

internal suspend fun deleteImportedWallpaper(context: Context, path: String?) {
    val swap = WallpaperSwap.read(path)
    if (swap == null) {
        deleteWallpaperCopy(context, path)
    } else {
        deleteWallpaperCopy(context, swap.discard)
        deleteWallpaperCopy(context, swap.visible)
    }
}

/** 只处理本档案偏好登记的确切文件，旧版共享目录里没有归属证据的文件一律不扫。 */
internal suspend fun deleteWallpaperCopy(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    val file = File(path)
    val directory = File(context.filesDir, "wallpapers")
    if (file.parentFile != directory || !(legacyName.matches(file.name) || ownedName.matches(file.name))) return
    withContext(Dispatchers.IO) {
        val target = file.toPath()
        if (Files.isSymbolicLink(directory.toPath()) || Files.isSymbolicLink(target) ||
            Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)
        ) throw IOException("壁纸文件异常，请检查后重试清除")
        try {
            Files.deleteIfExists(target)
        } catch (_: IOException) {
            throw IOException("本机壁纸未能清除，请重试")
        }
    }
}
