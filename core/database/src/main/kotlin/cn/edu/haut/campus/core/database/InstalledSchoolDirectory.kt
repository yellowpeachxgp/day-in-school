package cn.edu.haut.campus.core.database

import android.content.Context
import android.util.AtomicFile
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.catalog.InstalledSchool
import cn.edu.haut.campus.core.packages.catalog.OverlaySchoolCatalog
import cn.edu.haut.campus.core.packages.catalog.ReviewedSchool
import cn.edu.haut.campus.core.packages.catalog.SchoolCatalogStorage
import cn.edu.haut.campus.core.packages.catalog.SignedSchoolCatalog
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.install.HostCompatibility
import cn.edu.haut.campus.core.packages.install.HostEnvironment
import java.io.File
import java.io.FileNotFoundException
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** 设备级公开学校资料，不保存或合并学生身份、课表、凭据和账号授权。 */
class SchoolDirectorySnapshot internal constructor(
    val installed: List<InstalledSchool> = emptyList(),
    val available: Boolean = false,
    val error: String? = null
) {
    private val catalog = OverlaySchoolCatalog(installed.filter { it.enabled }.map { it.current.entry })
    val directory = SchoolDirectory.builtIn(catalog.entries().map { it.school })

    internal fun resolve(schoolId: SchoolId, campusId: String?, zone: String): SchoolProfile? =
        catalog.find(schoolId)?.school?.takeIf {
            it.primaryCampus?.id?.value == campusId && it.primaryCampus?.timeZone?.id == zone
        }

    /** 禁用、资料缺失时仍保留离线身份，不沿用上次会话的服务声明。 */
    fun schoolFor(session: ActiveSession): SchoolProfile = session.repository.school
}

private class SchoolDirectoryFile(directory: File) : SchoolCatalogStorage {
    private val file = AtomicFile(File(directory, "installed-school-directory.json"))

    override fun read(): String? = try {
        file.openRead().use {
            require(file.baseFile.length() in 1L..SignedSchoolCatalog.MAX_CATALOG_BYTES.toLong())
            it.readBytes().decodeToString(throwOnInvalidSequence = true)
        }
    } catch (error: FileNotFoundException) {
        if (file.baseFile.exists()) throw error
        null
    }

    override fun replace(text: String) {
        val stream = file.startWrite()
        try {
            stream.write(text.toByteArray())
            stream.fd.sync()
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
        check(read() == text) { "学校目录尚未确认保存" }
    }
}

/** 与进程内的账号协调器共用一个只读目录快照。首次打开档案先验签，随后只在显式操作时更新。 */
object InstalledSchoolDirectory {
    private val mutableState = MutableStateFlow(SchoolDirectorySnapshot())
    val state = mutableState.asStateFlow()
    private var catalog: SignedSchoolCatalog? = null
    private var initialized = false

    @Synchronized
    internal fun prepare(context: Context) {
        if (!initialized) reload(context)
    }

    @Suppress("DEPRECATION")
    @Synchronized
    internal fun reload(context: Context) {
        initialized = true
        catalog = null
        try {
            // 公开校验材料只能来自宿主资源。合成发布者仅随 debug 资源交付，不能从待安装包导入。
            val source = try {
                context.assets.open("cis-schools/publishers.json").bufferedReader().use { it.readText() }
            } catch (_: FileNotFoundException) {
                mutableState.value = SchoolDirectorySnapshot()
                return
            }
            val issuers = checkNotNull(Json.parse(source).asObjOrNull).fields.mapValues {
                Base64.getDecoder().decode(checkNotNull(it.value.stringOrNull()))
            }
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionCode.coerceAtLeast(1)
            val loaded = SignedSchoolCatalog(
                SchoolDirectoryFile(context.noBackupFilesDir), PublisherKeyRegistry(issuers),
                HostEnvironment(HostCompatibility.CURRENT_HOST_API, version),
                SchoolDirectory.builtIn().schools.map { it.id }.toSet()
            )
            catalog = loaded
            publish(loaded)
        } catch (_: Exception) {
            mutableState.value = SchoolDirectorySnapshot(error = "学校包校验未通过，已保留离线身份并停止加载扩展资料。")
        }
    }

    private fun publish(loaded: SignedSchoolCatalog) {
        mutableState.value = SchoolDirectorySnapshot(loaded.installed(), available = true)
    }

    suspend fun preview(bytes: ByteArray): ReviewedSchool = withContext(Dispatchers.IO) {
        synchronized(this@InstalledSchoolDirectory) { checkNotNull(catalog).preview(bytes) }
    }

    suspend fun confirm(sessions: AccountSessionCoordinator, session: ActiveSession, review: ReviewedSchool) =
        update(sessions, session) { confirm(review) }

    suspend fun setEnabled(sessions: AccountSessionCoordinator, session: ActiveSession, row: InstalledSchool, enabled: Boolean) =
        update(sessions, session) { setEnabled(row, enabled) }

    suspend fun rollback(sessions: AccountSessionCoordinator, session: ActiveSession, row: InstalledSchool) =
        update(sessions, session) { rollback(row) }

    private suspend fun update(
        sessions: AccountSessionCoordinator,
        session: ActiveSession,
        change: SignedSchoolCatalog.() -> Unit
    ) = withContext(Dispatchers.IO) {
        checkNotNull(sessions.withActiveSession(session.profileId, session.generation) { active ->
            check(active === session)
            synchronized(this@InstalledSchoolDirectory) {
                val loaded = checkNotNull(catalog)
                loaded.change()
                publish(loaded)
            }
        }) { "当前身份已切换，请重新核对学校包" }
    }
}
