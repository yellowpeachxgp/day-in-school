package cn.edu.haut.campus.feature.settings.ai

import cn.edu.haut.campus.feature.settings.ai.ui.SecureKeyInput
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SecureKeyInput 核心语义：片段并入、末尾删除清零、clear 全清零、秘密不以 String 驻留。
 *
 * 保持纯 JVM 单测（不启用 RobolectricTestRunner）：SecureKeyInput 内部持有 Compose Snapshot 状态
 * （mutableIntStateOf），若在无 ComposeTestRule 且未排空主 Looper 的 Robolectric 沙箱中写入，
 * 会触发 GlobalSnapshotManager 派发回调并被 Robolectric post-test reset 丢弃，导致同进程后续
 * Compose 测试的 AndroidUiDispatcher.Main 永久卡死（60s AppNotIdleException）。
 */
class SecureKeyInputTest {

    @Test
    fun fragmentsAccumulateAndCopySecretMatchesTypedOrder() {
        val holder = SecureKeyInput()
        holder.appendFragment("kk-")
        holder.appendFragment("ab")
        holder.appendFragment("123")
        assertEquals(8, holder.length)
        assertArrayEquals("kk-ab123".toCharArray(), holder.copySecret())
    }

    @Test
    fun maskContainsNoSecretCharacters() {
        val holder = SecureKeyInput()
        holder.appendFragment("secret-canary")
        val mask = SecureKeyInput.mask(holder.length)
        assertEquals(holder.length, mask.length)
        assertTrue(mask.all { it == SecureKeyInput.MASK_CHAR })
        assertFalse(mask.contains("secret-canary"))
    }

    @Test
    fun deleteLastWipesTailSlotsAndShrinksLength() {
        val holder = SecureKeyInput()
        holder.appendFragment("abcdef")
        holder.deleteLast(2)
        assertEquals(4, holder.length)
        assertArrayEquals("abcd".toCharArray(), holder.copySecret())
        // 已删除的槽位不得再被 copySecret 暴露；长度语义保证。继续追加不复活旧字符。
        holder.appendFragment("XY")
        assertArrayEquals("abcdXY".toCharArray(), holder.copySecret())
    }

    @Test
    fun clearWipesEverythingAndCopySecretIsEmpty() {
        val holder = SecureKeyInput()
        holder.appendFragment("canary-should-vanish")
        holder.clear()
        assertEquals(0, holder.length)
        assertTrue(holder.isEmpty)
        assertArrayEquals(CharArray(0), holder.copySecret())
    }

    @Test
    fun copySecretIsIndependentSnapshotNotSharedBuffer() {
        val holder = SecureKeyInput()
        holder.appendFragment("token")
        val snapshot = holder.copySecret()
        holder.clear()
        // 快照是调用方的责任副本；holder 清零不影响已取出的副本（调用方必须自行清零）。
        assertArrayEquals("token".toCharArray(), snapshot)
    }

    @Test
    fun overlongFragmentsAreRejectedNotTruncated() {
        val holder = SecureKeyInput(maxLength = 4)
        holder.appendFragment("ab")
        holder.appendFragment("cdef")
        assertEquals(2, holder.length)
        assertArrayEquals("ab".toCharArray(), holder.copySecret())
    }
}