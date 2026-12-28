package cn.edu.haut.campus

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import cn.edu.haut.campus.core.database.GradesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.util.ReflectionHelpers

/** 仅观察当前合成档案成绩仓库的写入口。需要验证取消时，在进入真实事务前挂起一次。 */
internal class SettingsPrivacyProbe(private val grades: GradesRepository) : AutoCloseable {
    private val store = ReflectionHelpers.getField<DataStore<Preferences>>(grades, "preferences")
    val writes = mutableListOf<Job>()
    var holdFirstWrite = false

    init {
        val observed = object : DataStore<Preferences> by store {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                writes += currentCoroutineContext().job
                if (holdFirstWrite && writes.size == 1) awaitCancellation()
                return store.updateData(transform)
            }
        }
        ReflectionHelpers.setField(grades, "preferences", observed)
    }

    override fun close() = ReflectionHelpers.setField(grades, "preferences", store)
}

private const val privacyLabel = "隐藏成绩与学号"

@OptIn(ExperimentalComposeUiApi::class)
private fun List<SemanticsNode>.privacyTitle() = single { node ->
    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == privacyLabel } == true
}

@OptIn(ExperimentalComposeUiApi::class)
internal fun ComposeSemanticsHarness.scrollToPrivacy() {
    val title = nodes().privacyTitle()
    val scroller = generateSequence(title.parent) { it.parent }
        .first { it.config.contains(SemanticsActions.ScrollBy) }
    val dy = title.positionInRoot.y - scroller.positionInRoot.y - scroller.size.height / 2f
    assertTrue(scroller.config[SemanticsActions.ScrollBy].action!!.invoke(0f, dy))
    repeat(10) { pump() }
}

/** 开关和标题是同一行的兄弟节点。只接受当前窗口中唯一覆盖标题中线的可用开关。 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun ComposeSemanticsHarness.privacyClick(checked: Boolean): () -> Boolean {
    val tree = currentNodes()
    val title = tree.privacyTitle().boundsInWindow
    assertTrue("隐私标题应在屏内", !title.isEmpty)
    val toggle = tree.single { node ->
        val bounds = node.boundsInWindow
        node.config.contains(SemanticsProperties.ToggleableState) && !bounds.isEmpty &&
            title.center.y in bounds.top..bounds.bottom
    }
    assertTrue(!toggle.config.contains(SemanticsProperties.Disabled))
    assertEquals(if (checked) ToggleableState.On else ToggleableState.Off,
        toggle.config[SemanticsProperties.ToggleableState])
    return checkNotNull(toggle.config[SemanticsActions.OnClick].action)
}
