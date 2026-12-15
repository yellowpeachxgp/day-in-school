package cn.edu.haut.campus.core.database

import android.content.Context
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val importedWallpaperName = Regex("""custom_theme_wallpaper_[0-9]+\.jpg""")

/** 仅删除当前偏好指向的应用导入副本。外部来源和其他档案的同目录文件不参与清除。 */
internal suspend fun deleteImportedWallpaper(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    val file = File(path)
    val directory = File(context.filesDir, "wallpapers")
    if (file.parentFile != directory || !importedWallpaperName.matches(file.name)) return
    withContext(Dispatchers.IO) {
        if (Files.isSymbolicLink(directory.toPath())) throw IOException("壁纸目录异常，请检查后重试清除")
        val target = file.toPath()
        // 不跟随链接，不递归。缺失表示上次删除已生效，可安全完成偏好提交。
        if (Files.isDirectory(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw IOException("壁纸文件异常，请检查后重试清除")
        }
        try {
            Files.deleteIfExists(target)
        } catch (_: IOException) {
            throw IOException("本机壁纸未能清除，请重试")
        }
    }
}
