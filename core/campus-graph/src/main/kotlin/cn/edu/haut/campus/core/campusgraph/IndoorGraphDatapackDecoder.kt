package cn.edu.haut.campus.core.campusgraph

import cn.edu.haut.campus.core.packages.datapack.DisDatapack
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.IndoorGraphItemType

/**
 * dis-datapack/v1 indoor-graph item → W6-03 运行时室内路网。
 *
 * CT-06 schema 只定义宽泛字段；这里固定无损语义并 fail-closed：
 * - level：placeRef=building 稳定 ID，levelRef=floor 稳定 ID，floor slug 必须采用 W1-07 迁移约定的 <building-slug>-f<floor-number>（与 FloorNode.levelIndex 一致，1F=1）；
 * - node：nodeKind/levelRef/latitude/longitude 必填，placeRef 可指向更具体 room/entrance，缺省时使用 building；
 * - edge：fromNodeId/toNodeId/distanceMeters 必填，端点必须引用本包 node；
 * - 不允许把字段缺失、跨包引用或未知楼层静默丢弃。
 */
object IndoorGraphDatapackDecoder {

    fun decode(pack: DisDatapack): IndoorRouteGraph {
        require(pack.kind == DisDatapackKind.INDOOR_GRAPH) {
            "datapack kind " + pack.kind.wireId + " 不是 indoor-graph"
        }
        val items = pack.items.map { item ->
            item as? DisDatapackItem.IndoorGraph
                ?: throw IllegalArgumentException("indoor-graph datapack 含有非 indoor item")
        }
        val duplicateIds = items.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        require(duplicateIds.isEmpty()) { "indoor-graph datapack item ID 重复：" + duplicateIds.joinToString() }

        val levelItems = items.filter { it.itemType == IndoorGraphItemType.LEVEL }
        val nodeItems = items.filter { it.itemType == IndoorGraphItemType.NODE }
        val edgeItems = items.filter { it.itemType == IndoorGraphItemType.EDGE }
        require(levelItems.isNotEmpty()) { "indoor-graph datapack 缺少 level item" }
        require(nodeItems.isNotEmpty()) { "indoor-graph datapack 缺少 node item" }
        require(edgeItems.isNotEmpty()) { "indoor-graph datapack 缺少 edge item" }

        val levels = levelItems.map { item -> decodeLevel(item) }
        val buildingRefs = levels.map { it.buildingRef }.distinct()
        require(buildingRefs.size == 1) { "indoor-graph datapack 试点版只允许一栋楼：" + buildingRefs.joinToString() }
        val buildingRef = buildingRefs.single()
        val levelByRef = levels.associateBy { it.levelRef }
        val levelById = levels.associateBy { it.id }

        val nodes = nodeItems.map { item ->
            require(item.nodeKind != null) { "indoor node 缺少 nodeKind：" + item.id }
            val levelRef = requireNotNull(item.levelRef) { "indoor node 缺少 levelRef：" + item.id }
            val level = levelByRef[levelRef]
                ?: throw IllegalArgumentException("indoor node 指向未声明 levelRef：" + item.id + " -> " + levelRef)
            require(item.latitude != null && item.longitude != null) { "indoor node 缺少坐标：" + item.id }
            require(item.fromNodeId == null && item.toNodeId == null && item.distanceMeters == null) {
                "indoor node 不得携带 edge 字段：" + item.id
            }
            val explicitPlaceRef = item.placeRef
            if (explicitPlaceRef != null) {
                val expectedTypes = when (item.nodeKind) {
                    cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind.ROOM -> setOf("room")
                    cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind.ENTRANCE -> setOf("entrance")
                    else -> setOf("building", "room", "entrance")
                }
                requireReferenceType(explicitPlaceRef, expectedTypes, "indoor node placeRef")
            }
            val placeRef = explicitPlaceRef ?: buildingRef
            requireReferenceType(placeRef, setOf("building", "room", "entrance"), "indoor node placeRef")
            requireSameSchoolAndCampus(placeRef, buildingRef, "indoor node placeRef")
            IndoorGraphNode(
                id = item.id,
                title = item.title,
                kind = item.nodeKind!!,
                buildingRef = buildingRef,
                levelId = level.id,
                levelRef = levelRef,
                placeRef = placeRef.takeIf { it != buildingRef },
                latitude = item.latitude!!,
                longitude = item.longitude!!,
                accessible = item.accessible,
                summary = item.summary
            )
        }

        val nodeIds = nodes.map { it.id }.toSet()
        val edges = edgeItems.map { item ->
            val from = requireNotNull(item.fromNodeId) { "indoor edge 缺少 fromNodeId：" + item.id }
            val to = requireNotNull(item.toNodeId) { "indoor edge 缺少 toNodeId：" + item.id }
            require(from in nodeIds) { "indoor edge fromNodeId 未声明：" + item.id + " -> " + from }
            require(to in nodeIds) { "indoor edge toNodeId 未声明：" + item.id + " -> " + to }
            require(item.distanceMeters != null && item.distanceMeters!! > 0.0) {
                "indoor edge 缺少正数 distanceMeters：" + item.id
            }
            require(item.nodeKind == null && item.latitude == null && item.longitude == null) {
                "indoor edge 不得携带 node 字段：" + item.id
            }
            IndoorGraphEdge(
                id = item.id,
                title = item.title,
                fromNodeId = from,
                toNodeId = to,
                distanceMeters = item.distanceMeters!!,
                accessible = item.accessible,
                summary = item.summary
            )
        }

        require(nodes.any { it.kind == cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind.ENTRANCE }) {
            "indoor-graph datapack 至少需要一个 entrance 节点用于室外衔接"
        }
        // levelById 目前只用于显式校验楼层 item 的 ID 命名空间；保留变量能发现未来重复/空引用重构。
        require(levelById.keys.size == levels.size)
        return IndoorRouteGraph(
            packId = pack.packId,
            packVersion = pack.version,
            buildingRef = buildingRef,
            levels = levels,
            nodes = nodes,
            edges = edges,
            verificationLevel = pack.verificationLevel,
            sources = pack.sources,
            verifiedAt = pack.verifiedAt,
            reviewBy = pack.reviewBy
        )
    }

    private fun decodeLevel(item: DisDatapackItem.IndoorGraph): IndoorGraphLevel {
        val buildingRef = requireNotNull(item.placeRef) { "indoor level 缺少 building placeRef：" + item.id }
        val levelRef = requireNotNull(item.levelRef) { "indoor level 缺少 levelRef：" + item.id }
        requireReferenceType(buildingRef, setOf("building"), "indoor level placeRef")
        requireReferenceType(levelRef, setOf("floor"), "indoor level levelRef")
        requireSameSchoolAndCampus(levelRef, buildingRef, "indoor level levelRef")
        require(item.nodeKind == null && item.latitude == null && item.longitude == null &&
            item.fromNodeId == null && item.toNodeId == null && item.distanceMeters == null) {
            "indoor level 不得携带 node/edge 字段：" + item.id
        }
        return IndoorGraphLevel(
            id = item.id,
            title = item.title,
            buildingRef = buildingRef,
            levelRef = levelRef,
            floorIndex = parseFloorIndex(levelRef, buildingRef, item.id),
            summary = item.summary
        )
    }

    private fun requireReferenceType(raw: String, expectedTypes: Set<String>, label: String) {
        val segments = raw.split('/')
        require(segments.size == 4) { label + " 必须是四段 Campus Graph 稳定 ID：" + raw }
        require(segments[2] in expectedTypes) { label + " 类型必须是 " + expectedTypes.joinToString("/") + "：" + raw }
    }

    private fun requireSameSchoolAndCampus(raw: String, buildingRef: String, label: String) {
        val segments = raw.split('/')
        val buildingSegments = buildingRef.split('/')
        require(segments.size == 4 && buildingSegments.size == 4)
        require(segments[0] == buildingSegments[0] && segments[1] == buildingSegments[1]) {
            label + " 不能跨学校/校区：" + raw
        }
    }

    private fun parseFloorIndex(levelRef: String, buildingRef: String, itemId: String): Int {
        val slug = levelRef.substringAfterLast('/')
        val buildingSlug = buildingRef.substringAfterLast('/')
        val prefix = buildingSlug + "-f"
        require(slug.startsWith(prefix)) {
            "indoor level levelRef slug 必须采用 <building-slug>-f<floor-number>：" + itemId + " -> " + levelRef
        }
        val floor = slug.removePrefix(prefix).toIntOrNull()
            ?: throw IllegalArgumentException("indoor level floor number 非法：" + itemId + " -> " + levelRef)
        require(floor in 1..99) { "indoor level floor number 必须在 1..99：" + itemId + " -> " + levelRef }
        return floor
    }
}
