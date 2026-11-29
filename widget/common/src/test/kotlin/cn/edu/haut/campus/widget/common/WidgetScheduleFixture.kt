package cn.edu.haut.campus.widget.common

import cn.edu.haut.campus.core.database.DirectScheduleData
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.model.WidgetInstanceConfig
import cn.edu.haut.campus.core.model.WidgetType
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** 数据链测试与桌面小组件截图共用的合成课表。 */
internal object WidgetScheduleFixture {
    val term = Term(
        id = "2026-2027-1",
        academicYear = "2026-2027",
        termNumber = 1,
        startDate = LocalDate.of(2026, 9, 7), // 周一，第 1 周
        weekCount = 20,
        timeTableId = "tt_chain_test",
        current = true
    )

    private val periods = listOf(
        PeriodTime("p1", "tt_chain_test", 1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
        PeriodTime("p2", "tt_chain_test", 2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
        PeriodTime("p3", "tt_chain_test", 3, LocalTime.of(10, 10), LocalTime.of(10, 55)),
        PeriodTime("p4", "tt_chain_test", 4, LocalTime.of(11, 5), LocalTime.of(11, 50)),
        PeriodTime("p5", "tt_chain_test", 5, LocalTime.of(14, 30), LocalTime.of(15, 15)),
        PeriodTime("p6", "tt_chain_test", 6, LocalTime.of(15, 25), LocalTime.of(16, 10))
    )

    val courseA = Course("c_alpha", "JW-A", "高等数学A", "甲老师", 0xFF2563EB, BigDecimal("4.0"))
    val courseB = Course("c_beta", "JW-B", "大学物理B", "乙老师", 0xFFEA580C, BigDecimal("3.5"))
    val courseC = Course("c_gamma", "JW-C", "离散数学C", "丙老师", 0xFF059669, BigDecimal("2.0"))
    private val courses = listOf(courseA, courseB, courseC)

    val monday = LocalDate.of(2026, 9, 7)
    val beforeClasses = ZonedDateTime.of(monday, LocalTime.of(7, 30), HAUT_ZONE_ID)
    val config = WidgetInstanceConfig(appWidgetId = 7, widgetType = WidgetType.NEXT_CLASS_2X2)
    val accentArgb = 0xFF053968.toInt()

    private fun rule(id: String, courseId: String, startPeriod: Int, endPeriod: Int, termId: String = term.id) =
        CourseScheduleRule(
            id = id,
            courseId = courseId,
            termId = termId,
            weekday = DayOfWeek.MONDAY,
            startPeriod = startPeriod,
            endPeriod = endPeriod,
            weeks = (1..16).toSet(),
            rawRoom = "3号教学楼3101"
        )

    fun chainRules() = listOf(
        rule("r_a", courseA.id, 1, 2),
        rule("r_b", courseB.id, 2, 3),
        rule("r_c", courseC.id, 3, 4)
    )

    fun data(
        term: Term? = this.term,
        rules: List<CourseScheduleRule> = chainRules(),
        occurrenceOverrides: List<OccurrenceOverride> = emptyList(),
        periodTimes: List<PeriodTime> = periods
    ) = DirectScheduleData(
        term = term,
        courses = courses,
        rules = rules,
        periodTimes = periodTimes,
        calendarOverrides = emptyList(),
        occurrenceOverrides = occurrenceOverrides,
        buildings = emptyList()
    )

    fun compose(
        data: DirectScheduleData,
        now: ZonedDateTime,
        elapsedRealtime: Long = 1_000_000L,
        config: WidgetInstanceConfig = this.config,
        profileId: String = "prof_test",
        generation: Long = 3L
    ) = ScheduleSnapshotUseCase.composeWidgetSnapshot(
        data = data,
        config = config,
        themeAccentArgb = accentArgb,
        profileId = profileId,
        generation = generation,
        now = now,
        elapsedRealtime = elapsedRealtime
    )
}
