package cn.edu.haut.campus.core.database

/**
 * 夏夏搭配写入的请求快照。
 *
 * 令牌在 UI 请求进入存储层前创建，冻结当前活动会话实例、账号会话世代和擦除世代。
 * 存储层不会用当前值重新生成令牌，因此擦除完成后才抵达的旧请求仍会被拒绝。
 */
class XiaxiaMixWriteToken internal constructor(
    internal val sessionOwner: Any,
    internal val sessionGeneration: Long,
    internal val wipeGeneration: Long
)
