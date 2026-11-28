package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.LibraryBookingStageGateEvaluation
import cn.edu.haut.campus.core.campusservices.LibraryBookingTripleScheduleFacts
import cn.edu.haut.campus.core.campusservices.LibraryBookingTripleSchedulePolicy
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import java.time.LocalDate
import java.time.ZoneId

/**
 * W0-11 剩余接缝：把持久化预约行严格转换为三阶段纯语义事实。
 *
 * 行内 targetLocalDate/targetLocalTime/timezoneId/fireAtEpochMillis 任一不可解析时，
 * 调用方必须 fail-closed；不得用系统默认时区、当前日期或猜测值补救。
 */
internal object LibraryBookingTripleScheduleStrictSeam {
    fun factsOrNull(plan: LibraryBookingPlanEntity): LibraryBookingTripleScheduleFacts? {
        val date = runCatching { LocalDate.parse(plan.targetLocalDate) }.getOrNull() ?: return null
        val time = runCatching {
            DualEngineReservationPlanner.parseTargetLocalTime(plan.targetLocalTime)
        }.getOrNull() ?: return null
        val zone = runCatching { ZoneId.of(plan.timezoneId) }.getOrNull() ?: return null
        if (plan.fireAtEpochMillis <= 0L) return null
        return LibraryBookingTripleScheduleFacts(
            executionMode = BookingExecutionMode.fromWire(plan.executionMode),
            targetLocalDate = date,
            targetLocalTime = time,
            timezoneId = zone,
            fireAtEpochMillis = plan.fireAtEpochMillis
        )
    }

    fun evaluate(
        plan: LibraryBookingPlanEntity,
        stage: TripleScheduleStage,
        atEpochMillis: Long
    ): LibraryBookingStageGateEvaluation? {
        val facts = factsOrNull(plan) ?: return null
        return LibraryBookingTripleSchedulePolicy.evaluateLocalStage(
            facts = facts,
            stage = stage,
            atEpochMillis = atEpochMillis
        )
    }

    fun isFireWindowDue(plan: LibraryBookingPlanEntity, atEpochMillis: Long): Boolean =
        evaluate(plan, TripleScheduleStage.FIRE, atEpochMillis)?.decision ==
            cn.edu.haut.campus.core.campusservices.LibraryBookingStageGateDecision.DUE
}
