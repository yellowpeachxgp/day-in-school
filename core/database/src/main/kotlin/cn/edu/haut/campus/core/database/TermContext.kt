package cn.edu.haut.campus.core.database

/**
 * 学业页与同步入口共享的学期上下文事实。
 *
 * viewingTermId 是当前生效查看学期（优先持久化激活学期；缺失时沿用 currentTermFlow 的最新学期/自然学期 fallback）；
 * naturalTermId 是按学校时区从当天日期推导的自然学期。
 * isLockedByUser 只表示「用户在当前自然学期内显式选择查看非自然学期」；升级遗留的旧学期
 * 或同步 fallback 造成的错配不是手动锁定，仍由 seasonal rollover 自动纠正。
 */
data class TermContext(
    val viewingTermId: String,
    val naturalTermId: String,
    val isLockedByUser: Boolean
) {
    init {
        requireValidContextTermId(viewingTermId, "viewingTermId")
        requireValidContextTermId(naturalTermId, "naturalTermId")
        require(!isLockedByUser || viewingTermId != naturalTermId) {
            "isLockedByUser 只能出现在 viewingTermId 与 naturalTermId 错配时"
        }
    }

    /** 查看学期与自然学期是否错配；无论是否手动锁定，UI 都必须显式提示。 */
    val mismatchesNaturalTerm: Boolean
        get() = viewingTermId != naturalTermId
}

internal fun resolveTermContext(
    currentTermId: String?,
    naturalTermId: String,
    manualLockSeason: String?
): TermContext {
    requireValidContextTermId(naturalTermId, "naturalTermId")
    val viewing = currentTermId?.takeIf { it.isNotBlank() } ?: naturalTermId
    return TermContext(
        viewingTermId = viewing,
        naturalTermId = naturalTermId,
        isLockedByUser = viewing != naturalTermId && manualLockSeason == naturalTermId
    )
}

private fun requireValidContextTermId(value: String, field: String) {
    require(value.isNotBlank() && value.length <= 128) { field + " 为空或过长" }
    require(value.none { it.isISOControl() || it.isWhitespace() }) { field + " 不能包含空白或控制字符" }
}
