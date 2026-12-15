package cn.edu.haut.campus.core.database

/** 在启动选择器、申请权限或读取桌面之前取得。仅用于本次读取，不跨进程保存。 */
class WallpaperReadScope private constructor(
    private val wiper: ProfileDataWiper,
    private val session: Long,
    private val generation: Long
) {
    companion object {
        fun capture(repository: CampusRepository): WallpaperReadScope? {
            val session = repository.sessionGeneration ?: return null
            val wiper = repository.profileDataWiper
            val state = wiper.wipeState.value
            if (!state.allowsAccess) return null
            return WallpaperReadScope(wiper, session, state.generation)
        }
    }

    /** 外部读取在屏障外完成。首次登记与后续提交不能被同一档案的擦除穿过。 */
    suspend fun commit(
        repository: CampusRepository,
        localPath: String?,
        primarySeedArgb: Long,
        extractedSwatches: List<Long>,
        enableLiquidGlass: Boolean = false
    ): Boolean {
        if (repository.profileDataWiper !== wiper || repository.sessionGeneration != session) return false
        return wiper.withProfileDataAccess(generation, requireConfiguration = false) {
            if (repository.sessionGeneration != session) return@withProfileDataAccess false
            val service = repository.campusServicesRepository
            if (localPath == null) {
                service.saveExtractedDesktopSwatches(primarySeedArgb, extractedSwatches)
            } else {
                service.saveCustomWallpaperTheme(localPath, primarySeedArgb, extractedSwatches, enableLiquidGlass)
            }
            true
        } == true
    }
}
