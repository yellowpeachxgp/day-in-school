package cn.edu.haut.campus.feature.dorm

import cn.edu.haut.campus.feature.dorm.preview.DormPreviewFixtures
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DormRotationTest {
    private val rota = DormPreviewFixtures.contentSnapshot.rotas.single().copy(
        startDate = "2026-12-18", generatedThroughDate = "2026-12-31", timeZone = "Asia/Shanghai",
    )
    private val active = rota.rotationMemberIds.toSet()
    private val now = Instant.parse("2026-12-31T16:01:00Z")

    @Test
    fun 本地跨年重启重试同键且不超过结束日() {
        val patch = checkNotNull(rota.plan(active, now))
        assertEquals(LocalDate.parse("2027-01-14"), patch.expectedThrough)
        assertEquals(patch, rota.plan(active, now.plusSeconds(3600)))
        assertEquals(2, patch.weeks)
        assertNull(patch.members)
        assertNull(patch.status)
        assertNotEquals(patch.key, rota.plan(active, now.plusSeconds(86400))?.key)
        assertEquals(LocalDate.parse("2027-01-04"), rota.copy(endDate = "2027-01-04").plan(active, now)?.expectedThrough)
        assertNull(rota.copy(endDate = "2026-12-31").plan(active, now))
        assertNull(rota.copy(generatedThroughDate = "2027-01-14").plan(active, now))
    }

    @Test
    fun 暂停归档不生成恢复不追补过去的任务() {
        val paused = rota.copy(status = "PAUSED")
        assertNull(paused.plan(active, now))
        assertEquals("ACTIVE", paused.plan(active, now, RotaChange.RESUME)?.status)
        assertEquals(LocalDate.parse("2027-01-14"), paused.plan(active, now, RotaChange.RESUME)?.expectedThrough)
        assertNull(rota.copy(status = "ARCHIVED").plan(active, now, RotaChange.RESUME))
        assertNull(rota.plan(active, now, RotaChange.PAUSE)?.expectedThrough)
    }

    @Test
    fun 离群不静默补人且仅管理员确认后保留原顺序() {
        val leave = active - rota.rotationMemberIds[1] + "new-member"
        assertNull(rota.plan(leave, now))
        assertNull(rota.copy(status = "PAUSED").plan(leave, now, RotaChange.RESUME))
        val repair = checkNotNull(rota.plan(leave, now, RotaChange.REMOVE_DEPARTED))
        assertEquals(listOf(rota.rotationMemberIds.first(), rota.rotationMemberIds.last()), repair.members)
        assertNull(rota.plan(setOf(rota.rotationMemberIds.first()), now, RotaChange.REMOVE_DEPARTED))
    }
}
