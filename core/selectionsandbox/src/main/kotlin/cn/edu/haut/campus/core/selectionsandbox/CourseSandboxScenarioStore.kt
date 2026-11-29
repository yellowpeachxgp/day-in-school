package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.model.SchoolAccountScope

/** 多方案保存边界；生产实现必须按 SchoolAccountScope 隔离并随 Profile 擦除。 */
interface CourseSandboxScenarioStore {
    suspend fun list(): List<CourseSandboxScenario>
    suspend fun load(id: String): CourseSandboxScenario?
    suspend fun save(scenario: CourseSandboxScenario)
    suspend fun delete(id: String): Boolean
}

/** 纯 JVM 内存实现，供测试与预览使用；不代表生产持久化。 */
class InMemoryCourseSandboxScenarioStore(
    private val scope: SchoolAccountScope
) : CourseSandboxScenarioStore {
    private val scenarios = linkedMapOf<String, CourseSandboxScenario>()

    override suspend fun list(): List<CourseSandboxScenario> =
        scenarios.values.sortedWith(compareByDescending<CourseSandboxScenario> { it.updatedAt }.thenBy { it.id })

    override suspend fun load(id: String): CourseSandboxScenario? = scenarios[id]

    override suspend fun save(scenario: CourseSandboxScenario) {
        require(scenario.scope == scope) { "选课方案 scope 与存储 scope 不一致" }
        val existing = scenarios[scenario.id]
        if (existing != null) {
            require(!scenario.updatedAt.isBefore(existing.updatedAt) || scenario == existing) {
                "拒绝用旧时间戳方案覆盖新版本"
            }
        }
        scenarios[scenario.id] = scenario
    }

    override suspend fun delete(id: String): Boolean = scenarios.remove(id) != null
}
