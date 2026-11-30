package cn.edu.haut.campus.feature.knowledge

import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.currentAccountScope
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class AccountKnowledgeQaSessionTest {
    @Test
    fun realSwitchingSignalRejectsOldScopeAndQueuedActions() = runBlocking {
        val coordinator = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = coordinator.initialize()
        val next = coordinator.createOfflineProfile(active.school, "合成离线身份")
        val scope = active.repository.currentAccountScope
        val session = AccountKnowledgeQaSession(coordinator, scope, active)
        val staleGeneration = AccountKnowledgeQaSession(coordinator, scope, active.copy(generation = active.generation + 1))
        assertTrue(session.isCurrent())
        assertTrue(session.validity.first())
        assertEquals("当前", session.whileCurrent { "当前" })
        assertFalse(staleGeneration.isCurrent())
        assertNull(staleGeneration.whileCurrent { "过期" })

        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        coordinator.registerLifecycleHook(
            key = "knowledge-qa-fixture",
            beforeSwitch = {
                started.complete(Unit)
                release.await()
                // 只测试切换起点和失败后的旧代次，不调用真实网页会话。
                throw CancellationException("结束本地测试切换")
            },
            afterSwitch = {}
        )
        val switching = async { runCatching { coordinator.switchProfile(next.id) } }
        try {
            withTimeout(5_000) { started.await() }
            assertTrue(coordinator.states.value is AccountSessionState.Switching)
            assertFalse(session.isCurrent())
            assertFalse(session.validity.first())
            val invoked = AtomicInteger()
            val queued = async(start = CoroutineStart.UNDISPATCHED) {
                session.whileCurrent { invoked.incrementAndGet() }
            }
            release.complete(Unit)
            assertNull(queued.await())
            assertEquals(0, invoked.get())
            assertTrue(switching.await().isFailure)
            assertFalse(session.isCurrent())

            val reopened = coordinator.initialize()
            assertEquals(active.profileId, reopened.profileId)
            assertEquals(active.generation, reopened.generation)
            assertNotSame(active, reopened)
            assertFalse(session.isCurrent())
            assertNull(session.whileCurrent { "旧回填" })
            val current = AccountKnowledgeQaSession(coordinator, scope, reopened)
            assertTrue(current.isCurrent())
            assertEquals("新回填", current.whileCurrent { "新回填" })
        } finally {
            release.complete(Unit)
        }
    }
}
