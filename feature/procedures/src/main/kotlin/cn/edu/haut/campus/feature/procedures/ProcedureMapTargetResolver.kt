package cn.edu.haut.campus.feature.procedures

import cn.edu.haut.campus.core.campusgraph.BuildingNode
import cn.edu.haut.campus.core.campusgraph.CampusNode
import cn.edu.haut.campus.feature.procedures.state.MapPrecision
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.PlaceRef
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.feature.procedures.state.ProcedureMapTargetUi

/**
 * 用保持校区身份的 Campus Graph 引用定位地图。房间或服务可定位到所属楼宇，
 * 只有校区级证据时定位到校区。
 */
object ProcedureMapTargetResolver {
    private val graph by lazy { LegacyCampusGraphMigration.migrateHautLegacySnapshot() }

    fun resolve(rawPlaceRef: String): ProcedureMapTargetUi {
        val segments = rawPlaceRef.split('/')
        if (segments.size != 4 || segments.any { it.isEmpty() }) {
            return ProcedureMapTargetUi(rawPlaceRef, "未解析地点", destinationRef = null)
        }
        val ref = try {
            PlaceRef(rawPlaceRef, SchoolId(segments[0]), CampusId(segments[1]))
        } catch (error: IllegalArgumentException) {
            return ProcedureMapTargetUi(rawPlaceRef, "未解析地点", destinationRef = null)
        }
        val entity = graph.entity(ref)
            ?: return ProcedureMapTargetUi(rawPlaceRef, "未收录地点", destinationRef = null)
        var cursor: PlaceRef? = ref
        val seen = hashSetOf<String>()
        while (cursor != null && seen.add(cursor.id)) {
            val node = graph.entity(cursor) ?: break
            if (node is CampusNode || node is BuildingNode) {
                val label = if (node.ref == ref) entity.name else entity.name + " · " + node.name
                val precision = if (node is CampusNode) MapPrecision.CAMPUS else MapPrecision.BUILDING
                return ProcedureMapTargetUi(rawPlaceRef, label, node.ref.id, precision)
            }
            cursor = node.parent
        }
        return ProcedureMapTargetUi(rawPlaceRef, entity.name, destinationRef = null)
    }
}
