package cn.edu.haut.campus.feature.map.state

import cn.edu.haut.campus.core.campusgraph.BuildingNode
import cn.edu.haut.campus.core.campusgraph.CampusNode
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.location.CampusGeofenceRecognizer
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.PlaceRef
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile

internal data class MapPlaceTarget(val campusId: CampusId, val legacyBuildingId: String?) {
    fun detectCampus() = CampusGeofenceRecognizer.detectActiveCampus(
        userLocation = null,
        customZones = emptyList(),
        manualCampusId = campusId.value
    )

    fun buildingIn(campusBuildings: List<Building>): Building? {
        val id = legacyBuildingId ?: return null
        val legacyCampus = when (campusId) {
            SchoolDirectory.HAUT_LIANHUAJIE_CAMPUS_ID -> LegacyCampusGraphMigration.LIANHUAJIE_CAMPUS_ID
            SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID -> LegacyCampusGraphMigration.SONGSHANLU_CAMPUS_ID
            else -> return null
        }
        return campusBuildings.singleOrNull {
            it.id == id && (it.campusId == campusId.value || it.campusId == legacyCampus.value)
        }
    }
}

internal object MapPlaceTargetResolver {
    private val graph by lazy { LegacyCampusGraphMigration.migrateHautLegacySnapshot() }

    /** 房间和设施仅沿已登记的父节点回到所属楼栋，不按名称或附近坐标推断。 */
    fun enclosingBuilding(ref: PlaceRef, schoolId: SchoolId): MapPlaceTarget? {
        if (ref.schoolId != schoolId || schoolId != SchoolDirectory.HAUT_SCHOOL_ID) return null
        var current: PlaceRef? = ref
        val seen = mutableSetOf<PlaceRef>()
        while (current != null && current.campusId == ref.campusId && seen.add(current)) {
            val node = graph.entity(current) ?: return null
            if (node is BuildingNode) return resolve(node.ref.id, schoolId)
            current = node.parent
        }
        return null
    }

    fun resolve(input: String?, schoolId: SchoolId): MapPlaceTarget? {
        if (schoolId != SchoolDirectory.HAUT_SCHOOL_ID || input == null) return null
        val segments = input.split('/')
        if (segments.size != 4 || segments[0] != schoolId.value) return null
        val campusId = when (segments[1]) {
            LegacyCampusGraphMigration.LIANHUAJIE_CAMPUS_ID.value -> SchoolDirectory.HAUT_LIANHUAJIE_CAMPUS_ID
            LegacyCampusGraphMigration.SONGSHANLU_CAMPUS_ID.value -> SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID
            else -> return null
        }
        val ref = try {
            PlaceRef(input, schoolId, CampusId(segments[1]))
        } catch (error: IllegalArgumentException) {
            return null
        }
        return when (val node = graph.entity(ref)) {
            is CampusNode -> MapPlaceTarget(campusId, legacyBuildingId = null)
            is BuildingNode -> MapPlaceTarget(campusId, node.legacyBuildingId)
            else -> null
        }
    }
}

/** 仅返回可由校园地图原样解析的楼宇引用。目标校区可以与定位校区不同，不修改用户首选校区。 */
fun verifiedMapBuildingRef(
    school: SchoolProfile,
    campusId: String,
    buildingRef: String,
    buildings: List<Building>
): String? {
    if (!buildingRef.startsWith("${school.id.value}/$campusId/building/")) return null
    val target = MapPlaceTargetResolver.resolve(buildingRef, school.id) ?: return null
    if (school.campuses.singleOrNull { it.id == target.campusId } == null) return null
    return buildingRef.takeIf { target.buildingIn(buildings) != null }
}
