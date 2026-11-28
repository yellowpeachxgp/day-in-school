package cn.edu.haut.campus.feature.procedures

import cn.edu.haut.campus.core.campusgraph.BuildingNode
import cn.edu.haut.campus.core.campusgraph.CampusGraphEntityType
import cn.edu.haut.campus.core.campusgraph.CampusGraphIds
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.PlaceRef
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.feature.procedures.state.ProcedureMapTargetUi

/**
 * 把 datapack 的 Campus Graph placeRef 转成主地图搜索目标。
 * 校区级引用只返回校区名和空查询；楼宇/房间/服务则沿 parent 找楼宇，
 * 绝不把未知 slug 伪造为精确房间或楼宇。
 */
object ProcedureMapTargetResolver {
    private val graph by lazy { LegacyCampusGraphMigration.migrateHautLegacySnapshot() }

    fun resolve(rawPlaceRef: String): ProcedureMapTargetUi {
        val segments = rawPlaceRef.split('/')
        if (segments.size != 4 || segments.any { it.isEmpty() }) {
            return ProcedureMapTargetUi(rawPlaceRef, "未解析地点", query = null, resolved = false)
        }
        val ref = try {
            PlaceRef(rawPlaceRef, SchoolId(segments[0]), CampusId(segments[1]))
        } catch (error: IllegalArgumentException) {
            return ProcedureMapTargetUi(rawPlaceRef, "未解析地点", query = null, resolved = false)
        }
        val entity = graph.entity(ref)
            ?: return ProcedureMapTargetUi(rawPlaceRef, "未收录地点（" + CampusGraphIds.slugOf(ref) + "）", query = null, resolved = false)
        return when (entity.type) {
            CampusGraphEntityType.CAMPUS -> ProcedureMapTargetUi(
                placeRef = rawPlaceRef,
                label = entity.name,
                query = null,
                resolved = true
            )
            CampusGraphEntityType.BUILDING -> {
                val building = entity as BuildingNode
                ProcedureMapTargetUi(
                    placeRef = rawPlaceRef,
                    label = building.name,
                    query = building.shortName,
                    resolved = true
                )
            }
            else -> {
                val building = buildingAncestorOf(ref)
                if (building == null) {
                    ProcedureMapTargetUi(rawPlaceRef, entity.name, query = null, resolved = true)
                } else {
                    ProcedureMapTargetUi(
                        placeRef = rawPlaceRef,
                        label = entity.name + " · " + building.name,
                        query = building.shortName,
                        resolved = true
                    )
                }
            }
        }
    }

    private fun buildingAncestorOf(ref: PlaceRef): BuildingNode? {
        var cursor = graph.entity(ref)?.parent
        val seen = hashSetOf<String>()
        while (cursor != null && seen.add(cursor.id)) {
            val entity = graph.entity(cursor) ?: return null
            if (entity is BuildingNode) return entity
            cursor = entity.parent
        }
        return null
    }
}
