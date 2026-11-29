package cn.edu.haut.campus.core.guide.android

import android.content.Context
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.GuidePackage
import cn.edu.haut.campus.core.guide.GuideTimelineSource
import cn.edu.haut.campus.core.guide.OpportunityProgressTracker
import java.time.LocalDate
import java.time.ZoneId
import java.util.WeakHashMap

/** 同一账号数据库共享的 guide runtime；避免机会中心与 Today 各自持有不同进度实例。 */
class GuideAndroidRuntime(
    val opportunityPackage: GuidePackage,
    val progressStore: VaultGuideProgressStore,
    zone: ZoneId
) {
    val opportunityTracker = OpportunityProgressTracker(progressStore)
    val timelineSource = GuideTimelineSource(listOf(opportunityPackage), progressStore, zone)
}

object GuideAndroidRuntimeRegistry {
    private val runtimes = WeakHashMap<HautDatabase, GuideAndroidRuntime>()

    fun hautOpportunities(
        context: Context,
        database: HautDatabase,
        zone: ZoneId,
        today: LocalDate = LocalDate.now(zone)
    ): GuideAndroidRuntime = synchronized(runtimes) {
        runtimes.getOrPut(database) {
            val store = VaultGuideProgressStore.forDatabase(database)
            GuideAndroidRuntime(
                opportunityPackage = EmbeddedHautOpportunityPack.load(context, today),
                progressStore = store,
                zone = zone
            )
        }
    }
}
