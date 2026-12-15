package cn.edu.haut.campus.feature.facilityradar

import android.content.Context
import cn.edu.haut.campus.core.campusgraph.DisDatapackCampusGraphDecoder
import cn.edu.haut.campus.core.campusgraph.FacilityNode
import cn.edu.haut.campus.core.campusgraph.IndoorGraphDatapackDecoder
import cn.edu.haut.campus.core.campusgraph.IndoorRouteGraph
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.createContentPackCatalog
import cn.edu.haut.campus.core.facility.FacilityCatalogEntry
import cn.edu.haut.campus.core.facility.FacilityCatalogProjector
import cn.edu.haut.campus.core.facility.FacilityDirectory
import cn.edu.haut.campus.core.facility.FacilityIndoorAccess
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 与设置页读取同一份宿主发行者清单，不能从包或云响应补充信任。 */
private fun publisherTrust(context: Context, school: SchoolId): DataPackTrustRoot? = runCatching {
    val limit = 16 * 1024
    val bytes = ByteArray(limit + 1)
    var size = 0
    context.assets.open("content-packs/trusted-publishers.json").use { stream ->
        while (size < bytes.size) {
            val count = stream.read(bytes, size, bytes.size - size)
            if (count <= 0) break
            size += count
        }
    }
    if (size !in 1..limit) return null
    val root = Json.parse(bytes.decodeToString(0, size, throwOnInvalidSequence = true), limit) as? JsonValue.Obj ?: return null
    val publishers = root.arr(school.value)?.takeIf { it.size in 1..8 } ?: return null
    DataPackTrustRoot(publishers.map { it.stringOrNull()?.takeIf { key -> key.length in 40..128 } ?: return null })
}.getOrNull()

/** 每次刷新重新读取已安装版本。退休包不再投影，离线或到期版本只供本地参考。 */
internal class FacilityCatalogSource(
    private val context: Context,
    private val session: ActiveSession,
    private val sessions: AccountSessionCoordinator
) {
    private val school = session.school.id
    private val graph by lazy {
        if (school == LegacyCampusGraphMigration.HAUT_SCHOOL_ID) LegacyCampusGraphMigration.migrateHautLegacySnapshot()
        else null
    }
    private val baseline by lazy { graph?.let(FacilityDirectory::hautBaseline).orEmpty() }

    /** 使用地图模块随应用打包的同一份室内图，只有用户请求路线才读取。 */
    suspend fun indoor(): IndoorRouteGraph? = withContext(Dispatchers.IO) {
        if (school != LegacyCampusGraphMigration.HAUT_SCHOOL_ID) return@withContext null
        runCatching {
            context.assets.open("datapacks/haut.indoor.b-t5.json").use { input ->
                val pack = DisDatapackLoader.decode(input.readBytes()).pack
                require(pack.schoolId == school.value)
                IndoorGraphDatapackDecoder.decode(pack).takeIf { it.buildingRef == FacilityIndoorAccess.PILOT_BUILDING }
            }
        }.getOrNull()
    }

    suspend fun load(): List<FacilityCatalogEntry> = withContext(Dispatchers.IO) {
        val local = baseline
        val root = publisherTrust(context, school) ?: return@withContext local
        val catalog = sessions.createContentPackCatalog(session, root)
        val installed = try {
            catalog.refresh().installed
        } catch (_: CatalogException) {
            return@withContext local
        }
        val projector = FacilityCatalogProjector()
        val decoder = DisDatapackCampusGraphDecoder()
        val today = LocalDate.now(session.repository.timeZone)
        val rows = installed.filter { !it.retired && it.publisherTrusted }.flatMap { record ->
            try {
                val content = catalog.readInstalled(record.packId)
                if (content.pack.schoolId != school.value || content.pack.kind != DisDatapackKind.FACILITY_CATALOG ||
                    content.pack.version != record.version.value) return@flatMap emptyList()
                val warning = when {
                    content.reviewDue -> "目录已过复核期，仅供参考"
                    content.stale || record.stale -> "暂时无法确认目录版本，仅供参考"
                    else -> null
                }
                decoder.decode(content.pack).filterIsInstance<FacilityNode>().map { node ->
                    val entry = projector.projectFacility(graph, node, today)
                    entry.copy(
                        catalogWarning = warning ?: entry.catalogWarning,
                        locationLabel = if (entry.buildingName == null) "校区 ${entry.campusId} · 详细位置待核实"
                            else entry.locationLabel
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: CatalogException) {
                emptyList()
            } catch (_: IllegalArgumentException) {
                emptyList()
            }
        }
        local + rows
    }
}
