package cn.edu.haut.campus.widget.common

import cn.edu.haut.campus.core.model.ClassStatus
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.beforeClasses
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.chainRules
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.compose
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.config
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.courseA
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.courseB
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.courseC
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.data
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.monday
import cn.edu.haut.campus.widget.common.WidgetScheduleFixture.term
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * 小组件课表链全链回归：DirectScheduleData（仓储直连快照）→ composeWidgetSnapshot →
 * 日时间轴 / 整周排课 / 倒计时基准 / 导入标记。覆盖双课表（两门并列）与三套课表
 * （三门链式并列）场景下四款小组件共用数据源的一致性行为——
 * 生产接缝仅限 composeWidgetSnapshot 纯函数提取，组装口径与 loadForWidget 完全一致。
 */
class WidgetSnapshotChainTest {

    @Test
    fun tripleChain_daySnapshotExposesThreeColumnClusterAndWeekOccurrences() {
        val now = beforeClasses
        val snapshot = compose(data(), now)

        assertEquals("prof_test", snapshot.profileId)
        assertEquals(3L, snapshot.generation)
        assertTrue(snapshot.hasImportedCourses)
        assertEquals(1, snapshot.daySnapshot.teachingWeek)

        // 日链：三门链式并列全部出现在时间轴且分栏计数为 3
        assertEquals(3, snapshot.daySnapshot.items.size)
        for (item in snapshot.daySnapshot.items) {
            assertEquals(3, item.occurrence.conflictColumnCount)
        }

        // 周链（WEEK_4X4 数据源）：周一三门并列，整周 7 天齐全
        assertEquals(7, snapshot.weekOccurrences.size)
        val mondayOccurrences = snapshot.weekOccurrences.getValue(monday)
        assertEquals(3, mondayOccurrences.size)
        assertEquals(
            listOf(courseA.id, courseB.id, courseC.id),
            mondayOccurrences.map { it.courseId }
        )

        // 倒计时链：activeOrNext 是 08:00 的 A，基准 = elapsed + 30 分钟
        val active = snapshot.daySnapshot.activeOrNextClass
        assertNotNull(active)
        assertEquals(courseA.id, active!!.occurrence.courseId)
        assertEquals(ClassStatus.UPCOMING, active.status)
        assertEquals(1_000_000L + 30 * 60 * 1000L, snapshot.chronometerTargetElapsedRealtime)
    }

    @Test
    fun doubleChain_afterMiddleCancel_columnsCollapseAndWeekMatchesDay() {
        val cancelB = OccurrenceOverride(
            id = "ov_cancel_b",
            termId = term.id,
            courseRuleId = "r_b",
            date = monday,
            canceled = true,
            reason = "单次停课"
        )
        val now = beforeClasses
        val snapshot = compose(data(occurrenceOverrides = listOf(cancelB)), now)

        // 链环拆除：A 与 C 不再桥接，全部回退无分栏
        assertEquals(2, snapshot.daySnapshot.items.size)
        for (item in snapshot.daySnapshot.items) {
            assertEquals(1, item.occurrence.conflictColumnCount)
        }
        // 周链与日链同口径：周一也是 2 门且无分栏
        val mondayOccurrences = snapshot.weekOccurrences.getValue(monday)
        assertEquals(2, mondayOccurrences.size)
        assertTrue(mondayOccurrences.all { it.conflictColumnCount == 1 })
    }

    @Test
    fun unresolvedTime_neverFabricatesChronometerCountdown() {
        // 作息表缺失（timeTableId 不匹配 → 节次无法解析）：倒计时必须为 null，绝不伪造
        val now = beforeClasses
        val snapshot = compose(data(periodTimes = emptyList()), now)

        assertEquals(3, snapshot.daySnapshot.items.size)
        val active = snapshot.daySnapshot.activeOrNextClass
        assertNotNull(active)
        assertFalse(active!!.occurrence.hasResolvedTime)
        assertNull(snapshot.chronometerTargetElapsedRealtime)
    }

    @Test
    fun inProgressClass_chronometerTargetsEndTime() {
        // 09:50 时 B（08:55-10:55）进行中：倒计时基准 = elapsed + 到 10:55 的差值（65 分钟）
        val now = ZonedDateTime.of(monday, LocalTime.of(9, 50), HAUT_ZONE_ID)
        val snapshot = compose(data(), now)

        val active = snapshot.daySnapshot.activeOrNextClass
        assertNotNull(active)
        assertEquals(courseB.id, active!!.occurrence.courseId)
        assertEquals(ClassStatus.IN_PROGRESS, active.status)
        assertEquals(1_000_000L + 65 * 60 * 1000L, snapshot.chronometerTargetElapsedRealtime)
    }

    @Test
    fun afterAllClassesFinished_chronometerNullAndHintPointsToNextWeek() {
        // 20:00 全部结课：倒计时为 null；下周同规则仍有课 → hint 指向下一周周一（+7 天）
        val now = ZonedDateTime.of(monday, LocalTime.of(20, 0), HAUT_ZONE_ID)
        val snapshot = compose(data(), now)

        assertNull(snapshot.daySnapshot.activeOrNextClass)
        assertNull(snapshot.chronometerTargetElapsedRealtime)
        val hint = snapshot.daySnapshot.nextClassDayHint
        assertNotNull(hint)
        assertEquals(7L, hint!!.daysUntil)
        assertEquals(monday.plusDays(7), hint.nextDate)
    }

    @Test
    fun noRulesForCurrentTerm_reportsNotImported() {
        // 只有其他学期的规则：当前学期无课 → 未导入分支（小组件显示「点击导入课表」）
        val foreignRules = chainRules().map { it.copy(termId = "2025-2026-2") }
        val now = beforeClasses
        val snapshot = compose(data(rules = foreignRules), now)

        assertFalse(snapshot.hasImportedCourses)
        assertEquals(0, snapshot.daySnapshot.items.size)
    }

    @Test
    fun emptySchedule_reportsNotImportedAndNoChronometer() {
        val now = beforeClasses
        val snapshot = compose(data(rules = emptyList()), now)

        assertFalse(snapshot.hasImportedCourses)
        assertNull(snapshot.daySnapshot.activeOrNextClass)
        assertNull(snapshot.chronometerTargetElapsedRealtime)
    }

    @Test
    fun nullTerm_weekOccurrencesEmptyAndGracefulSnapshot() {
        val now = beforeClasses
        val snapshot = compose(data(term = null, rules = emptyList()), now)

        assertNull(snapshot.daySnapshot.term)
        assertTrue(snapshot.weekOccurrences.isEmpty())
        assertNull(snapshot.daySnapshot.activeOrNextClass)
    }

    @Test
    fun configAndTheme_passThroughUnmodified() {
        val now = beforeClasses
        val snapshot = compose(data(), now)

        assertEquals(config, snapshot.config)
        assertEquals(0xFF053968.toInt(), snapshot.themeAccentArgb)
    }

    @Test
    fun weekOccurrences_currentWeekDerivedFromTeachingWeekNotCalendarWeek() {
        // 周三查看时 teachingWeek 仍为 1，周链仍产出第 1 周周一至周日（绝不按自然周重锚）
        val wednesday = monday.plusDays(2)
        val now = ZonedDateTime.of(wednesday, LocalTime.of(7, 30), HAUT_ZONE_ID)
        val snapshot = compose(data(), now)

        assertEquals(1, snapshot.daySnapshot.teachingWeek)
        assertEquals(7, snapshot.weekOccurrences.size)
        assertTrue(snapshot.weekOccurrences.containsKey(monday))
        // 周三无规则 → 空列表；周一三门并列不变
        assertEquals(0, snapshot.weekOccurrences.getValue(wednesday).size)
        assertEquals(3, snapshot.weekOccurrences.getValue(monday).size)
    }
}
