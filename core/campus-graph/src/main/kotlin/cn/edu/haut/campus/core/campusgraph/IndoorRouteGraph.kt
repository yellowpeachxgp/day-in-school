package cn.edu.haut.campus.core.campusgraph

import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind

/**
 * W6-03 室内路网楼层。dis-datapack/v1 没有独立 floorIndex 字段；
 * 本运行时模型只接受 levelRef 为 Campus Graph floor 稳定 ID 且 slug 采用 W1-07 <building-slug>-f<floor-number> 约定；floor number 与 FloorNode.levelIndex 一致（1F=1）。
 */
data class IndoorGraphLevel(
    val id: String,
    val title: String,
    val buildingRef: String,
    val levelRef: String,
    val floorIndex: Int,
    val summary: String? = null
)

/** 室内路网节点；coordinates 是 WGS-84。accessible=null 表示公开来源未声明，不得冒充无障碍可用。 */
data class IndoorGraphNode(
    val id: String,
    val title: String,
    val kind: IndoorGraphNodeKind,
    val buildingRef: String,
    val levelId: String,
    val levelRef: String,
    val placeRef: String?,
    val latitude: Double,
    val longitude: Double,
    val accessible: Boolean?,
    val summary: String? = null
)

/** 室内路网连接边。边默认双向；distanceMeters 是数据包声明的步行长度，vertical 由端点楼层推导。 */
data class IndoorGraphEdge(
    val id: String,
    val title: String,
    val fromNodeId: String,
    val toNodeId: String,
    val distanceMeters: Double,
    val accessible: Boolean?,
    val summary: String? = null
)

/**
 * 一栋楼的不可变室内路网快照。它只是导航拓扑，不替代 Campus Graph 实体层级；
 * 需要图实体索引时通过 decodeIndoorProjection 同时得到 Floor/Room/Entrance/IndoorNode 投影。
 */
data class IndoorRouteGraph(
    val packId: String,
    val packVersion: String,
    val buildingRef: String,
    val levels: List<IndoorGraphLevel>,
    val nodes: List<IndoorGraphNode>,
    val edges: List<IndoorGraphEdge>,
    val verificationLevel: VerificationLevel,
    val sources: List<DataPackSource>,
    val verifiedAt: String,
    val reviewBy: String
) {
    private val levelById = levels.associateBy { it.id }
    private val nodeById = nodes.associateBy { it.id }
    private val edgeById = edges.associateBy { it.id }

    init {
        require(packId.isNotBlank()) { "室内路网 packId 不能为空" }
        require(packVersion.isNotBlank()) { "室内路网版本不能为空" }
        require(buildingRef.isNotBlank()) { "室内路网楼宇引用不能为空" }
        require(levels.isNotEmpty()) { "室内路网至少需要一个楼层" }
        require(nodes.isNotEmpty()) { "室内路网至少需要一个节点" }
        require(edges.isNotEmpty()) { "室内路网至少需要一条连接边" }
        require(levels.map { it.id }.distinct().size == levels.size) { "室内路网楼层 ID 重复" }
        require(nodes.map { it.id }.distinct().size == nodes.size) { "室内路网节点 ID 重复" }
        require(edges.map { it.id }.distinct().size == edges.size) { "室内路网边 ID 重复" }
        require((levels.map { it.id } + nodes.map { it.id } + edges.map { it.id }).let { ids ->
            ids.distinct().size == ids.size
        }) { "室内路网 level/node/edge 共享命名空间存在重复 ID" }
        require(levels.all { it.buildingRef == buildingRef }) { "室内路网楼层必须属于同一试点楼" }
        require(nodes.all { it.buildingRef == buildingRef }) { "室内路网节点必须属于同一试点楼" }
        require(levels.map { it.levelRef }.distinct().size == levels.size) { "室内路网 levelRef 重复" }
        require(levels.map { it.floorIndex }.distinct().size == levels.size) { "室内路网 floorIndex 重复" }
        require(levels.all { it.floorIndex >= 0 }) { "室内路网 floorIndex 不能为负" }
        nodes.forEach { node ->
            require(node.levelId in levelById) { "室内节点指向不存在的楼层：" + node.id }
            require(node.levelRef == levelById.getValue(node.levelId).levelRef) {
                "室内节点 levelRef 与楼层声明不一致：" + node.id
            }
            require(node.latitude.isFinite() && node.latitude in -90.0..90.0) { "室内节点纬度非法：" + node.id }
            require(node.longitude.isFinite() && node.longitude in -180.0..180.0) { "室内节点经度非法：" + node.id }
        }
        edges.forEach { edge ->
            require(edge.fromNodeId in nodeById) { "室内边起点不存在：" + edge.id }
            require(edge.toNodeId in nodeById) { "室内边终点不存在：" + edge.id }
            require(edge.fromNodeId != edge.toNodeId) { "室内边不能自环：" + edge.id }
            require(edge.distanceMeters.isFinite() && edge.distanceMeters > 0.0 && edge.distanceMeters <= 10_000.0) {
                "室内边距离非法：" + edge.id
            }
        }
    }

    fun level(id: String): IndoorGraphLevel? = levelById[id]
    fun node(id: String): IndoorGraphNode? = nodeById[id]
    fun edge(id: String): IndoorGraphEdge? = edgeById[id]
    fun entrances(): List<IndoorGraphNode> = nodes.filter { it.kind == IndoorGraphNodeKind.ENTRANCE }
    fun nodesOnLevel(levelId: String): List<IndoorGraphNode> = nodes.filter { it.levelId == levelId }
    fun floorLabel(levelId: String): String = levelById[levelId]?.title ?: levelId

    /** 基础室内查询：按标题做大小写不敏感包含匹配，精确命中优先；不静默猜测跨楼或跨校区。 */
    fun findNodes(
        query: String,
        kinds: Set<IndoorGraphNodeKind>? = null,
        levelId: String? = null,
        limit: Int = 24
    ): List<IndoorGraphNode> {
        val q = query.trim()
        require(limit in 1..200) { "室内查询 limit 必须在 1..200" }
        if (q.isEmpty()) return emptyList()
        return nodes.asSequence()
            .filter { (levelId == null || it.levelId == levelId) && (kinds == null || it.kind in kinds) }
            .filter { it.title.contains(q, ignoreCase = true) }
            .sortedWith(
                compareBy<IndoorGraphNode> { if (it.title.equals(q, ignoreCase = true)) 0 else 1 }
                    .thenBy { it.title.length }
                    .thenBy { it.title }
                    .thenBy { it.id }
            )
            .take(limit)
            .toList()
    }

    fun roomNodes(): List<IndoorGraphNode> = nodes.filter { it.kind == IndoorGraphNodeKind.ROOM }

    fun verticalNodes(): List<IndoorGraphNode> = nodes.filter {
        it.kind == IndoorGraphNodeKind.STAIRS || it.kind == IndoorGraphNodeKind.ELEVATOR
    }

    fun isVerticalEdge(edge: IndoorGraphEdge): Boolean {
        val from = nodeById[edge.fromNodeId] ?: return false
        val to = nodeById[edge.toNodeId] ?: return false
        return from.levelId != to.levelId
    }
}
