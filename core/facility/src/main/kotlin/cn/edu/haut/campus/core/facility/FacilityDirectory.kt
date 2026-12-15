package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.campusgraph.BuildingNode
import cn.edu.haut.campus.core.campusgraph.CampusGraphProvenance
import cn.edu.haut.campus.core.campusgraph.CampusGraphRoomKind
import cn.edu.haut.campus.core.campusgraph.CampusGraphSnapshot
import cn.edu.haut.campus.core.campusgraph.CampusGraphSourceLevel
import cn.edu.haut.campus.core.campusgraph.EntranceNode
import cn.edu.haut.campus.core.campusgraph.FloorNode
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.campusgraph.RoomNode
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel

/** 只接受同校、同校区、同类型的一对一历史编号。别名文本或相邻坐标都不授予写权限。 */
class FacilityDirectory(schoolId: SchoolId, rows: List<FacilityCatalogEntry>) {
    val entries = rows.filter { it.matches(schoolId.value, it.campusId, it.placeType) }
        .groupBy { it.placeRef }.values.map { candidates ->
            candidates.singleOrNull() ?: candidates.first().copy(
                previousPlaceRefs = emptySet(), catalogWarning = "多个来源使用相同编号，请核对目录版本"
            )
        }
    private val current = entries.associateBy { it.placeRef }
    private val aliases = entries.flatMap { entry ->
        val prefix = entry.placeRef.substringBeforeLast('/') + "/"
        entry.previousPlaceRefs.filter {
            it.startsWith(prefix) && it.split('/').size == 4 && it !in current && entry.catalogWarning == null
        }.map { it to entry.placeRef }
    }.groupBy({ it.first }, { it.second }).mapNotNull { (old, ids) ->
        ids.singleOrNull()?.let { old to it }
    }.toMap()

    fun canonical(ref: String): String = aliases[ref] ?: ref
    fun favorites(refs: Set<String>): Set<String> = refs.mapTo(linkedSetOf(), ::canonical)

    /** 下架时保留已经开始的计时与收藏，改名时仅更新展示名称和明确映射的编号。 */
    fun timer(timer: FacilityTimer): FacilityTimer {
        if (timer.status != FacilityTimerStatus.ACTIVE) return timer
        val row = current[canonical(timer.placeRef)] ?: return timer
        return timer.copy(placeRef = row.placeRef, facilityName = row.name)
    }

    companion object {
        fun fromGraph(snapshot: CampusGraphSnapshot): List<FacilityCatalogEntry> {
            val facilities = FacilityCatalogProjector().project(snapshot)
            val places = snapshot.entities.mapNotNull { node ->
                val building = when (node) {
                    is BuildingNode -> node
                    is RoomNode -> snapshot.entity(node.buildingRef) as? BuildingNode
                    is EntranceNode -> snapshot.entity(node.buildingRef) as? BuildingNode
                    else -> return@mapNotNull null
                } ?: return@mapNotNull null
                val campus = snapshot.campus(node.ref.campusId)
                val room = node as? RoomNode
                val floor = room?.floorRef?.let { snapshot.entity(it) as? FloorNode }?.floorLabel
                val (key, label) = when {
                    node is EntranceNode -> "entrance" to "出入口"
                    room?.roomKind == CampusGraphRoomKind.STUDY_ROOM -> "study" to "学习空间"
                    room != null -> "room" to "房间"
                    else -> "building" to "楼宇"
                }
                FacilityCatalogEntry(
                    placeRef = node.ref.id, name = node.name, typeKey = key, typeLabel = label,
                    campusId = node.ref.campusId.value, campusName = campus?.name, buildingName = building.name,
                    floorLabel = floor, roomName = room?.name,
                    locationLabel = listOfNotNull(campus?.name, building.name, floor, room?.name).distinct().joinToString(" · "),
                    location = node.location ?: building.location, openingHours = null, capabilities = emptySet(),
                    priceLabel = null, paymentLabel = null, instructions = null, catalogItemCount = 0,
                    provenance = node.provenance, buildingRef = building.ref.id
                )
            }
            return facilities + places
        }

        /** 仅映射云端 createDefaultCampusGraphPlaces 明列的 5 号楼和自习设施。仍须在线逐项核验。 */
        fun hautBaseline(snapshot: CampusGraphSnapshot): List<FacilityCatalogEntry> {
            val all = fromGraph(snapshot)
            val legacy = all.singleOrNull { it.placeRef == "haut/lianhuajie/building/b_t5" } ?: return all
            val building = legacy.copy(
                placeRef = "haut/lianhuajie/building/5", previousPlaceRefs = setOf(legacy.placeRef),
                catalogVersion = "bootstrap-v1", bootstrap = true
            )
            val seats = building.copy(
                placeRef = "haut/lianhuajie/facility/5-study-seats", previousPlaceRefs = emptySet(),
                name = "5 号楼自习座位", typeKey = "study", typeLabel = "学习空间",
                instructions = "位置仅精确到楼宇，请现场核实。", provenance = CampusGraphProvenance(
                    sourceLevel = CampusGraphSourceLevel.DATA_PACKAGE,
                    provenance = CampusGraphProvenance.legacySnapshot(
                        LegacyCampusGraphMigration.HAUT_SCHOOL_ID, "place-status", "bootstrap-building-centroid",
                        sourceRecordId = "5-study-seats", trust = VerificationLevel.UNVERIFIED
                    ),
                    sourceReference = "校园云地点初始目录"
                )
            )
            val south = all.singleOrNull { it.placeRef == FacilityIndoorAccess.LEGACY_SOUTH }
            val entries = listOfNotNull(seats, building, south?.copy(
                placeRef = FacilityIndoorAccess.CLOUD_SOUTH, previousPlaceRefs = setOf(south.placeRef),
                catalogVersion = "bootstrap-v1", bootstrap = true
            ))
            return entries + all.filterNot { it == legacy || it == south }
        }
    }
}
