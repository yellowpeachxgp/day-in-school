@file:Suppress("UNUSED_PARAMETER")

package cn.edu.haut.campus

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import cn.edu.haut.campus.core.campusservices.SchoolWebSessionManager
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusServicesRepository
import cn.edu.haut.campus.core.database.CommunityCacheWipeRegistration
import cn.edu.haut.campus.core.database.GradesRepository
import cn.edu.haut.campus.core.database.LibrarySeatRepository
import cn.edu.haut.campus.core.database.ParcelHubRepository
import cn.edu.haut.campus.core.database.ProfileDataWiper
import cn.edu.haut.campus.core.database.SyncOrchestrator
import cn.edu.haut.campus.core.designsystem.LauncherIconAliasReconciler
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusNotificationFactory
import cn.edu.haut.campus.feature.settings.cloud.ui.CloudBrowserLogin
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.util.ReflectionHelpers

/** 只有清除器看到这个空白内存账本。阶段与待办仍由 runWipe 写入，业务仓库不共享它。 */
internal class WipeJournal : DataStore<Preferences> {
    private val mutex = Mutex()
    override val data = MutableStateFlow(emptyPreferences())
    var localSteps = 0
    var resets = 0

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        mutex.withLock { transform(data.value).also { data.value = it } }
}

/** 只替换钩子之后的两项破坏性操作，不接管入口、重试、异常处理或状态发布。 */
@Implements(ProfileDataWiper::class)
class OfflineWipeSteps {
    @RealObject private lateinit var wiper: ProfileDataWiper
    private val journal get() = ReflectionHelpers.getField<WipeJournal>(wiper, "preferences")

    @Implementation
    suspend fun erasePersonalData() {
        journal.localSteps++
    }

    @Implementation
    suspend fun resetPreferences() {
        check(journal.localSteps == journal.resets + 1)
        journal.updateData { emptyPreferences() }
        journal.resets++
    }
}

/** 每次尝试都在社区缓存步骤之后暂停。没有显式放行就不可能进入下一步。 */
internal class OfflineProfileWipe(active: ActiveSession) : AutoCloseable {
    val wiper = active.repository.profileDataWiper
    val journal = WipeJournal()
    var cacheSteps = 0
        private set
    private val cacheClass = CommunityCacheWipeRegistration::class.java
    private val cacheField = "wipeProfileOverrideForTest"
    private val cache: suspend (File, String) -> Unit = { _, id ->
        check(id == active.profileId)
        cacheSteps++
    }
    private val hooks = ConcurrentHashMap<String, suspend () -> Unit>()
    private var pause: Pause? = null

    class Pause {
        val reached = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
    }

    init {
        // 即使影子方法失配，原实现的第一道锁也必须在任何业务读写之前拒绝进入。
        val forbidden = object : Mutex by Mutex() {
            override suspend fun lock(owner: Any?) = throw AssertionError("不允许调用真实清理步骤")
        }
        fun isolate(name: String, value: Any) {
            ReflectionHelpers.setField(wiper, name, value)
            check(ReflectionHelpers.getField<Any>(wiper, name) === value)
        }
        isolate("academicCredentialMutex", forbidden)
        isolate("cloudTokenMutex", forbidden)
        isolate("preferences", journal)
        isolate("beforeWipeHooks", hooks)
        wiper.registerBeforeWipeHook("offline_preferences") {
            val attempt = checkNotNull(pause)
            check(attempt.reached.complete(Unit))
            attempt.release.await()
        }
        check(ReflectionHelpers.getStaticField<Any?>(cacheClass, cacheField) == null)
        ReflectionHelpers.setStaticField(cacheClass, cacheField, cache)
    }

    fun next(): Pause {
        check(ReflectionHelpers.getStaticField<Any>(cacheClass, cacheField) === cache)
        check(hooks.keys == setOf("offline_preferences"))
        return Pause().also { pause = it }
    }

    override fun close() {
        pause?.release?.cancel()
        ReflectionHelpers.setStaticField(cacheClass, cacheField, null)
        // 合成仓库随沙箱销毁，绝不把真实钩子或业务锁装回可能还有迟到回调的清除器。
    }
}

// 切换到独立合成档案、进入主界面和打开数据页也有副作用。只在本组沙箱替换这些入口。
@Implements(SchoolWebSessionManager::class)
class OfflineSchoolSwitch {
    @Implementation suspend fun clearForProfileSwitch() = Unit
}

@Implements(LibrarySeatRepository::class)
class OfflineSeatSwitch {
    @Implementation suspend fun clearLibrarySeatSession() = Unit
}

@Implements(CloudBrowserLogin::class)
class OfflineBrowserRestore {
    @Implementation suspend fun restorePending() = Unit
}

@Implements(ParcelHubRepository::class)
class OfflineParcelAccounts {
    @Implementation fun getXiaomiAccounts(): List<Nothing> = emptyList()
}

@Implements(SyncOrchestrator::class)
class OfflineCloudStartup {
    @Implementation suspend fun syncWithCampusCloud(): Result<Nothing> = Result.failure(IOException("合成离线档案"))
}

@Implements(CampusServicesRepository::class)
class OfflineCampusStartup {
    @Implementation suspend fun refreshCampusCommunityContent(): Result<Nothing> = Result.failure(IOException("合成离线档案"))
    @Implementation suspend fun performPeriodicUtilitySampleIfEligible(nowEpochMs: Long) = false
}

@Implements(LauncherIconAliasReconciler::class)
class OfflineLauncherAlias {
    @Implementation fun reconcile(context: Context) = false
}

/** 只记录到达写入口的点击，新旧操作都不能写入实际档案。 */
@Implements(GradesRepository::class)
class OfflinePrivacyWrites {
    companion object {
        val requests = mutableListOf<Boolean>()
    }

    @Implementation suspend fun setGpaPrivacyShield(enabled: Boolean) {
        requests.add(enabled)
    }
}

@Implements(FocusNotificationFactory::class)
class OfflineFocusChannel {
    @Implementation fun ensureChannel(context: Context) = Unit
}

@Implements(FocusCoordinator::class)
class OfflineFocusLifecycle {
    @Implementation fun restoreOrCompleteActiveSessionAsync(nowEpochMs: Long) = Unit
    @Implementation suspend fun deactivate() = Unit
}

@Implements(ReminderCoordinator::class)
class OfflineReminderLifecycle {
    @Implementation suspend fun deactivate() = Unit
}
