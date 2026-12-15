package cn.edu.haut.campus.core.packages.catalog

import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.install.HostEnvironment
import cn.edu.haut.campus.core.packages.install.PackageInstaller
import cn.edu.haut.campus.core.packages.permission.PackageGrantRegistry
import cn.edu.haut.campus.core.packages.store.InMemoryPackageStore

/** 每次提交整个小型离线目录。写入失败时必须保留旧版本，宿主负责提供原子替换。 */
interface SchoolCatalogStorage {
    fun read(): String?
    fun replace(text: String)
}

data class InstalledSchool(
    val current: SchoolProfileArchive,
    val previous: SchoolProfileArchive? = null,
    val enabled: Boolean = true
) {
    val id get() = current.school.id
}

class ReviewedSchool internal constructor(
    val candidate: SchoolProfileArchive,
    internal val prior: InstalledSchool?
)

/** 目录只接收无网络权限的学校资料包。预览使用隔离安装器，确认时重验原始文档。 */
class SignedSchoolCatalog(
    private val storage: SchoolCatalogStorage,
    private val keys: PublisherKeyRegistry,
    private val host: HostEnvironment,
    private val reservedSchools: Set<SchoolId>
) {
    private var rows: Map<SchoolId, InstalledSchool> = restore(storage.read())

    @Synchronized
    fun installed(): List<InstalledSchool> = rows.values.toList()

    @Synchronized
    fun preview(bytes: ByteArray): ReviewedSchool {
        require(bytes.size in 1..SchoolProfileArchive.MAX_BYTES)
        val doc = checkNotNull(Json.parse(bytes.decodeToString(throwOnInvalidSequence = true)).asObjOrNull)
        val candidate = verified(doc)
        val prior = rows[candidate.school.id]
        check(rows.values.none { it.id != candidate.school.id && it.current.packageId == candidate.packageId })
        if (prior != null) checkUpgrade(prior.current, candidate)
        return ReviewedSchool(candidate, prior)
    }

    @Synchronized
    fun confirm(review: ReviewedSchool) {
        val candidate = verified(review.candidate.document)
        val prior = rows[candidate.school.id]
        check(prior === review.prior) { "学校包版本已变化，请重新核对" }
        if (prior != null) checkUpgrade(prior.current, candidate)
        commit(InstalledSchool(candidate, prior?.current, prior?.enabled ?: true))
    }

    @Synchronized
    fun setEnabled(shown: InstalledSchool, enabled: Boolean) {
        check(rows[shown.id] === shown)
        if (shown.enabled == enabled) return
        commit(shown.copy(enabled = enabled))
    }

    @Synchronized
    fun rollback(shown: InstalledSchool) {
        check(rows[shown.id] === shown)
        val previous = checkNotNull(shown.previous) { "没有可回退的学校版本" }
        // 回退也从原签名包重新构建能力。停用状态不因版本切换而改变。
        commit(InstalledSchool(verified(previous.document), enabled = shown.enabled))
    }

    private fun verified(document: JsonValue.Obj): SchoolProfileArchive {
        val installer = PackageInstaller(InMemoryPackageStore(), PackageGrantRegistry(), keys)
        val archive = SchoolProfileArchive.install(document, host, installer)
        require(archive.school.id !in reservedSchools) { "离线学校包不可替换内置学校" }
        return archive
    }

    private fun checkUpgrade(old: SchoolProfileArchive, next: SchoolProfileArchive) {
        require(old.packageId == next.packageId && old.publisher == next.publisher && old.school.id == next.school.id)
        require(next.version > old.version) { "请使用更新版本，回退请从已安装目录操作" }
        val primary = checkNotNull(old.school.primaryCampus)
        require(next.school.primaryCampus?.id == primary.id && next.school.primaryCampus?.timeZone == primary.timeZone) {
            "不能通过升级改变已有身份的主校区或时区"
        }
    }

    private fun restore(text: String?): Map<SchoolId, InstalledSchool> {
        if (text == null) return emptyMap()
        val records = checkNotNull(Json.parse(text, MAX_CATALOG_BYTES).asArrOrNull).items
        require(records.size <= MAX_SCHOOLS)
        val verifiedRows = records.map { record ->
            val current = verified(checkNotNull(record.obj("current")?.asObjOrNull))
            val previous = record.obj("previous")?.let { verified(checkNotNull(it.asObjOrNull)) }
            if (previous != null) checkUpgrade(previous, current)
            InstalledSchool(current, previous, checkNotNull(record.obj("enabled")?.boolOrNull()))
        }
        require(verifiedRows.map { it.current.packageId }.distinct().size == verifiedRows.size)
        return verifiedRows.associateBy { it.id }.also { require(it.size == verifiedRows.size) }
    }

    private fun commit(changed: InstalledSchool) {
        val next = rows + (changed.id to changed)
        require(next.size <= MAX_SCHOOLS)
        require(next.values.map { it.current.packageId }.distinct().size == next.size)
        val text = Json.canonical(JsonValue.Arr(next.values.map { item ->
            JsonValue.Obj(buildMap {
                put("current", item.current.document)
                item.previous?.let { put("previous", it.document) }
                put("enabled", JsonValue.Bool(item.enabled))
            })
        }))
        require(text.toByteArray().size <= MAX_CATALOG_BYTES)
        storage.replace(text)
        rows = next
    }

    companion object {
        const val MAX_CATALOG_BYTES = 4 * 1024 * 1024
        private const val MAX_SCHOOLS = 32
    }
}
