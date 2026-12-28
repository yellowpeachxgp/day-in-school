package cn.edu.haut.campus

import android.content.Context
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.model.WidgetInstanceConfig
import cn.edu.haut.campus.core.model.WidgetType
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers

/** 只计刷新请求，不查询桌面或发送组件广播。 */
@Implements(WidgetRefreshCoordinator::class)
class OfflineWidgetRefresh {
    @Implementation
    @Suppress("UNUSED_PARAMETER")
    fun requestImmediateRefreshAll(context: Context) {
        // 进入设置后启动任务仍可能完成。按最近的调用方区分，不能减去固定次数或只按时间切分。
        val caller = Thread.currentThread().stackTrace.firstOrNull { frame ->
            frame.fileName == "SettingsScreen.kt" || frame.fileName == "MainActivity.kt" ||
                frame.fileName == "TodayRoute.kt" || frame.fileName == "TodayWriteExecutor.kt"
        }
        when (caller?.fileName) {
            "MainActivity.kt" -> startup++
            "TodayRoute.kt", "TodayWriteExecutor.kt" -> today++
            "SettingsScreen.kt" -> settings++
            else -> unknown++
        }
    }

    companion object {
        var startup = 0
        var today = 0
        var settings = 0
        var unknown = 0

        fun reset() {
            startup = 0
            today = 0
            settings = 0
            unknown = 0
        }
    }
}

internal enum class WidgetToggle(val tag: String, val feedback: String, val initial: Boolean) {
    COMPACT("settings_academic_switch_widget_compact", "已更新小组件紧凑布局。", false),
    PRIVACY("settings_academic_switch_widget_privacy", "已更新小组件隐私保护。", true);

    // 两个实例的另一个开关不同，可检出误把两个默认值一起覆盖的写入。
    val fixtures get() = listOf(
        WidgetInstanceConfig(361, WidgetType.NEXT_CLASS_2X2, privacyMode = true),
        WidgetInstanceConfig(362, WidgetType.WEEK_4X4, compact = this == PRIVACY,
            privacyMode = this == PRIVACY, showTeacher = false)
    )

    fun updated(config: WidgetInstanceConfig) = when (this) {
        COMPACT -> config.copy(compact = true)
        PRIVACY -> config.copy(privacyMode = false)
    }
}

/** 观察合成档案的偏好写入口，替换通知监听器，结束时两者均恢复。 */
internal class SettingsWidgetProbe(private val repository: CampusRepository) : AutoCloseable {
    private val services = repository.campusServicesRepository
    private val owner = ReflectionHelpers.getField<Any>(services, "appPreferencesStore")
    private val store = ReflectionHelpers.getField<DataStore<Preferences>>(owner, "preferences")
    private val listener = repository.onScheduleOrPolicyChangedListener
    private val notifications = mutableListOf<String>()
    val writes = mutableListOf<Job>()
    var holdBeforeTransaction = false

    init {
        val observed = object : DataStore<Preferences> by store {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                writes += currentCoroutineContext().job
                if (holdBeforeTransaction) awaitCancellation()
                return store.updateData(transform)
            }
        }
        ReflectionHelpers.setField(owner, "preferences", observed)
        repository.onScheduleOrPolicyChangedListener = { notifications.add(it) }
    }

    // 在后台独立订阅实际存储，不使用主线程注入给分区的快照或不存在组件的默认回退。
    suspend fun verify(toggle: WidgetToggle, committed: Boolean, entries: Int, feedback: Boolean) {
        val prefs = services.preferencesFlow.first()
        val configs = services.widgetConfigsFlow.first().sortedBy { it.appWidgetId }
        val expected = if (committed) toggle.fixtures.map(toggle::updated) else toggle.fixtures
        val refreshes = OfflineWidgetRefresh.settings
        val summary = "入口=${writes.size} 紧凑=${prefs.widgetDefaultCompact} 隐私=${prefs.widgetDefaultPrivacyMode} " +
            "配置变化=${configs != toggle.fixtures} 通知=${notifications.size} 刷新=$refreshes 反馈=$feedback"
        assertEquals(summary, committed && toggle == WidgetToggle.COMPACT, prefs.widgetDefaultCompact)
        assertEquals(summary, !committed || toggle != WidgetToggle.PRIVACY, prefs.widgetDefaultPrivacyMode)
        assertEquals(summary, expected, configs)
        assertEquals(summary, if (committed) listOf("WIDGET_CONFIG_UPDATED") else emptyList(), notifications)
        assertEquals("未识别的刷新不能忽略", 0, OfflineWidgetRefresh.unknown)
        assertEquals(summary, if (committed) 1 else 0, refreshes)
        assertEquals(summary, committed, feedback)
        assertEquals(summary, entries, writes.size)
    }

    override fun close() {
        repository.onScheduleOrPolicyChangedListener = listener
        ReflectionHelpers.setField(owner, "preferences", store)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
internal fun ComposeSemanticsHarness.scrollToWidget(toggle: WidgetToggle) {
    val box = nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == toggle.tag }
    val scroller = generateSequence(box.parent) { it.parent }.first { it.config.contains(SemanticsActions.ScrollBy) }
    val dy = box.positionInRoot.y - scroller.positionInRoot.y - scroller.size.height / 2f
    assertTrue(scroller.config[SemanticsActions.ScrollBy].action!!.invoke(0f, dy))
    repeat(10) { pump() }
}

/** 标签属于外层容器，动作必须取自该容器之内当前可见的唯一开关。 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun ComposeSemanticsHarness.widgetClick(toggle: WidgetToggle, checked: Boolean = toggle.initial): () -> Boolean {
    val node = currentNodes().single { candidate ->
        candidate.config.contains(SemanticsProperties.ToggleableState) &&
            generateSequence(candidate) { it.parent }.any { it.config.getOrNull(SemanticsProperties.TestTag) == toggle.tag }
    }
    assertFalse(node.boundsInWindow.isEmpty)
    assertFalse(node.config.contains(SemanticsProperties.Disabled))
    assertEquals(if (checked) ToggleableState.On else ToggleableState.Off, node.config[SemanticsProperties.ToggleableState])
    return checkNotNull(node.config[SemanticsActions.OnClick].action)
}
