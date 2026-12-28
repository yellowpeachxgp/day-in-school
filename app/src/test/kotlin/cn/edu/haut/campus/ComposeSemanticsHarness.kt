package cn.edu.haut.campus

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.AndroidUiFrameClock
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.WindowRecomposerFactory
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import org.robolectric.Robolectric
import org.robolectric.Shadows
import java.io.Closeable
import java.time.Duration

/** Robolectric 专用空 Activity；只在 src/test 注册，不进入生产 manifest。 */
class ComposeSemanticsHarnessActivity : ComponentActivity()

/**
 * 不依赖 compose-ui-test 的 Robolectric 语义树测试夹具。
 *
 * Compose 1.7 的 ViewRootForTest/RootForTest 是公开测试接口；本夹具只读取
 * semantics、调用 SemanticsActions.OnClick，并显式执行 measureAndLayoutForTest。
 * 这样可以验证真实 composable 的文案与点击接线，而不引入截图或设备测试。
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ComposeSemanticsHarness private constructor(
    private val scenario: ActivityScenario<out ComponentActivity>,
    private val host: ComponentActivity,
    private val rootForTest: RootForTest
) : Closeable {

    private fun composeRoots(): List<RootForTest> {
        if (host.lifecycle.currentState == Lifecycle.State.DESTROYED) return emptyList()
        // 弹窗有独立的装饰视图。按其 Compose 视图的上下文找宿主，不能按全局窗口顺序猜测。
        val children = WindowInspector.getGlobalWindowViews()
            .filterNot { it === host.window.decorView }
            .mapNotNull { findViewRootForTest(it, host) }
        return (listOf(rootForTest) + children).distinct()
    }

    fun pump() {
        Robolectric.flushForegroundThreadScheduler()
        repeat(3) {
            // 主线程收集器的状态写入可能尚未通知重组器，在推进帧前显式交付。
            Snapshot.sendApplyNotifications()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            composeRoots().forEach { it.measureAndLayoutForTest() }
            Robolectric.flushForegroundThreadScheduler()
        }
    }

    fun nodes(): List<SemanticsNode> {
        pump()
        return currentNodes()
    }

    /** 不推进主队列或帧，供核对状态已变化、界面尚未重组的瞬间。 */
    internal fun currentNodes(): List<SemanticsNode> {
        return composeRoots().flatMap { root ->
            root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false, skipDeactivatedNodes = true)
        }
    }

    fun allTexts(): List<String> = nodes()
        .flatMap { directTexts(it) }
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    fun hasText(fragment: String): Boolean = allTexts().any { it.contains(fragment) }

    fun hasTestTag(tag: String): Boolean = nodes().any { node ->
        node.config.contains(SemanticsProperties.TestTag) &&
            node.config[SemanticsProperties.TestTag] == tag
    }

    fun awaitText(fragment: String, timeoutMs: Long = 3_000L): Boolean {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            if (hasText(fragment)) return true
            Thread.sleep(25L)
        }
        return hasText(fragment)
    }

    fun awaitTestTag(tag: String, timeoutMs: Long = 10_000L): Boolean {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            if (hasTestTag(tag)) return true
            Thread.sleep(25L)
        }
        return hasTestTag(tag)
    }

    fun requireText(fragment: String, timeoutMs: Long = 3_000L) {
        if (!awaitText(fragment, timeoutMs)) {
            throw AssertionError("未在 Compose 语义树中找到文本「" + fragment + "」。当前文本：\n" + dumpText())
        }
    }

    fun requireTestTag(tag: String, timeoutMs: Long = 10_000L) {
        if (!awaitTestTag(tag, timeoutMs)) {
            throw AssertionError("未在 Compose 语义树中找到 testTag「" + tag + "」。当前文本：\n" + dumpText())
        }
    }

    fun clickTestTag(tag: String): Boolean {
        val node = nodes().firstOrNull { candidate ->
            candidate.config.contains(SemanticsProperties.TestTag) &&
                candidate.config[SemanticsProperties.TestTag] == tag &&
                candidate.config.contains(SemanticsActions.OnClick) &&
                candidate.config[SemanticsActions.OnClick].action != null
        } ?: throw AssertionError("未找到可点击 testTag「$tag」。当前文本：\n" + dumpText())
        val handled = node.config[SemanticsActions.OnClick].action!!.invoke()
        check(handled) { "未执行 testTag「$tag」的点击" }
        pump()
        return handled
    }

    fun requireNoText(fragment: String) {
        pump()
        if (hasText(fragment)) {
            throw AssertionError("Compose 语义树中不应再出现文本「" + fragment + "」。当前文本：\n" + dumpText())
        }
    }

    /**
     * 点击语义子树中包含 [fragment] 的最具体 clickable 节点。
     * 直接调用 OnClick semantics action，验证的是 composable 接线，而非像素级触摸手势。
     */
    fun clickText(fragment: String, occurrence: Int = 1): Boolean {
        val all = nodes()
        val clickable = all.filter { node ->
            node.config.contains(SemanticsActions.OnClick) &&
                node.config[SemanticsActions.OnClick].action != null
        }
        val matches = clickable
            .filter { subtreeText(it).contains(fragment) }
            .sortedWith(
                compareBy<SemanticsNode> { subtreeText(it).length }
                    .thenBy { subtreeText(it) }
            )
        val node = matches.getOrNull(occurrence - 1)
            ?: throw AssertionError(
                "未找到可点击文本「" + fragment + "」（occurrence=" + occurrence + "）。\n" +
                    "可点击节点：\n" + clickable.joinToString("\n") { "- " + subtreeText(it).replace('\n', ' ') } +
                    "\n全部文本：\n" + dumpText()
            )
        val handled = node.config[SemanticsActions.OnClick].action!!.invoke()
        pump()
        return handled
    }

    fun dumpText(): String = allTexts().distinct().joinToString("\n") { "- " + it }

    fun tapText(text: String) {
        val node = nodes().firstOrNull { text in directTexts(it) && !it.boundsInWindow.isEmpty }
            ?: throw AssertionError("未找到触摸目标「$text」\n" + dumpText())
        val center = node.boundsInWindow.center
        scenario.onActivity { activity ->
            val startedAt = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(startedAt, SystemClock.uptimeMillis(), action, center.x, center.y, 0)
                try {
                    activity.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
            }
        }
        pump()
    }

    fun captureClick(text: String): () -> Boolean = nodes()
        .firstNotNullOfOrNull { node ->
            if (subtreeText(node) == text && node.config.contains(SemanticsActions.OnClick)) {
                node.config[SemanticsActions.OnClick].action
            } else {
                null
            }
        } ?: throw AssertionError("未找到可点击文本「$text」\n" + dumpText())

    fun clickExact(text: String) {
        check(captureClick(text).invoke()) { "未执行「$text」的点击" }
        pump()
    }

    fun enterText(text: String) {
        val editor = nodes().single { it.config.contains(SemanticsActions.SetText) }
        check(editor.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text)) == true) {
            "文本输入未生效"
        }
        pump()
    }

    fun scrollToText(fragment: String, forward: Boolean = true) {
        repeat(16) {
            if (hasText(fragment)) return
            val scroller = nodes().firstOrNull {
                it.config.contains(SemanticsProperties.VerticalScrollAxisRange) &&
                    it.config.contains(SemanticsActions.ScrollBy)
            }
            if (scroller != null) {
                scroller.config[SemanticsActions.ScrollBy].action?.invoke(0f, if (forward) 480f else -480f)
            } else {
                Thread.sleep(25L)
            }
            repeat(4) { pump() }
        }
        requireText(fragment)
    }

    private fun directTexts(node: SemanticsNode): List<String> {
        val config = node.config
        val result = mutableListOf<String>()
        if (config.contains(SemanticsProperties.Text)) {
            result += config[SemanticsProperties.Text].map { it.text }
        }
        if (config.contains(SemanticsProperties.ContentDescription)) {
            result += config[SemanticsProperties.ContentDescription]
        }
        if (config.contains(SemanticsProperties.EditableText)) {
            result += config[SemanticsProperties.EditableText].text
        }
        if (config.contains(SemanticsProperties.StateDescription)) {
            result += config[SemanticsProperties.StateDescription]
        }
        return result
    }

    private fun subtreeText(node: SemanticsNode): String {
        val parts = mutableListOf<String>()
        fun visit(current: SemanticsNode) {
            parts += directTexts(current)
            current.children.forEach(::visit)
        }
        visit(node)
        return parts.filter { it.isNotBlank() }.joinToString(" ")
    }

    override fun close() {
        try {
            scenario.close()
        } finally {
            // 销毁窗口会异步取消组合。沙箱重置主队列前，执行已排队的清理回调。
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    companion object {
        fun launch(content: @Composable () -> Unit): ComposeSemanticsHarness {
            // src/test 的 manifest 合并不保证注册测试 Activity；按 Robolectric 推荐路径动态登记，
            // 与 Roborazzi 的 registerRoborazziActivityToRobolectricIfNeeded 同一规避方式。
            val appContext: Application = ApplicationProvider.getApplicationContext()
            Shadows.shadowOf(appContext.packageManager).addActivityIfNotPresent(
                ComponentName(appContext, ComposeSemanticsHarnessActivity::class.java)
            )
            val scenario = ActivityScenario.launch(ComposeSemanticsHarnessActivity::class.java)
            scenario.onActivity { activity ->
                activity.setContent { content() }
            }
            return attach(scenario)
        }

        // Robolectric 会在用例间清空消息队列，但进程级 AndroidUiDispatcher 可能仍标记为已调度。
        // 每个窗口使用当前主线程和当前帧时钟，保留窗口生命周期以及真实的 IO → 主线程切换。
        private val windowFactory = WindowRecomposerFactory { view ->
            view.createLifecycleAwareWindowRecomposer(
                Dispatchers.Main + AndroidUiFrameClock(Choreographer.getInstance())
            )
        }

        // 普通 launch 仍尊重调用者的窗口策略（例如收件箱的无限动画控制）。
        internal fun withIsolatedWindow(launch: () -> ComposeSemanticsHarness): ComposeSemanticsHarness =
            WindowRecomposerPolicy.withFactory(windowFactory, launch)

        fun launchMainActivity(): ComposeSemanticsHarness = withIsolatedWindow {
            attach(ActivityScenario.launch(MainActivity::class.java))
        }

        internal fun attach(scenario: ActivityScenario<out ComponentActivity>): ComposeSemanticsHarness {
            lateinit var host: ComponentActivity
            var root: RootForTest? = null
            scenario.onActivity { activity ->
                host = activity
                root = findViewRootForTest(activity.window.decorView)
            }
            val resolved = root ?: throw AssertionError("Compose ViewRootForTest 未创建")
            return ComposeSemanticsHarness(scenario, host, resolved).also { it.pump() }
        }

        private tailrec fun Context.hostActivity(): ComponentActivity? = when (this) {
            is ComponentActivity -> this
            is ContextWrapper -> baseContext.hostActivity()
            else -> null
        }

        private fun findViewRootForTest(view: View, owner: ComponentActivity? = null): ViewRootForTest? {
            if (view is ViewRootForTest) {
                return view.takeIf { owner == null || view.context.hostActivity() === owner }
            }
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    findViewRootForTest(view.getChildAt(index), owner)?.let { return it }
                }
            }
            return null
        }
    }
}
