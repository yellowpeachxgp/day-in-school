package cn.edu.haut.campus.core.guide.android

import android.content.Context
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.FlowRunner
import cn.edu.haut.campus.core.guide.GuidePackage
import cn.edu.haut.campus.core.guide.GuideTimelineSource
import cn.edu.haut.campus.core.guide.OpportunityProgressTracker
import java.time.LocalDate
import java.time.ZoneId
import java.util.WeakHashMap

/** 同一账号数据库共享的 guide runtime；避免办事导航、机会中心与 Today 各自持有不同进度实例。 */
class GuideAndroidRuntime(
    val opportunityPackage: GuidePackage,
    val procedurePackage: GuidePackage,
    val progressStore: VaultGuideProgressStore,
    val zone: ZoneId
) {
    val opportunityTracker = OpportunityProgressTracker(progressStore)
    val flowRunner = FlowRunner(progressStore)
    val timelineSource = GuideTimelineSource(listOf(opportunityPackage, procedurePackage), progressStore, zone)
}

object GuideAndroidRuntimeRegistry {
    private val runtimes = WeakHashMap<HautDatabase, GuideAndroidRuntime>()

    fun hautGuide(
        context: Context,
        database: HautDatabase,
        zone: ZoneId,
        today: LocalDate = LocalDate.now(zone)
    ): GuideAndroidRuntime = synchronized(runtimes) {
        runtimes.getOrPut(database) {
            val store = VaultGuideProgressStore.forDatabase(database)
            GuideAndroidRuntime(
                opportunityPackage = EmbeddedHautOpportunityPack.load(context, today),
                procedurePackage = EmbeddedHautProcedurePack.load(context, today),
                progressStore = store,
                zone = zone
            )
        }
    }

    /** 兼容 W5-05 调用名；runtime 现在同时携带办事流程包，供 Timeline 统一投影。 */
    fun hautOpportunities(
        context: Context,
        database: HautDatabase,
        zone: ZoneId,
        today: LocalDate = LocalDate.now(zone)
    ): GuideAndroidRuntime = hautGuide(context, database, zone, today)
}
