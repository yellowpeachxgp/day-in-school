package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.LibraryBookingStageGateEvaluation
import cn.edu.haut.campus.core.campusservices.LibraryBookingTripleScheduleFacts
import cn.edu.haut.campus.core.campusservices.LibraryBookingTripleSchedulePolicy
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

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
        val executionMode = when (plan.executionMode) {
            BookingExecutionMode.LOCAL_DEVICE.wireName,
            // 升级前库中曾使用的本机执行 wireName；显式枚举，不让未知字符串被宽松解释为可本机写入。
            "LOCAL_ASSISTED" -> BookingExecutionMode.LOCAL_DEVICE
            BookingExecutionMode.MANUAL_REMINDER.wireName -> BookingExecutionMode.MANUAL_REMINDER
            BookingExecutionMode.CLOUD_HOSTED.wireName -> BookingExecutionMode.CLOUD_HOSTED
            else -> return null
        }
        // targetLocalDate/targetLocalTime/timezoneId 与 fireAtEpochMillis 是同一份预约事实的两种持久化形态；
        // 任一漂移都说明行已损坏或被非 planner 路径改写。严格接缝不得自行选择一个版本继续执行。
        val coherentFireAt = runCatching {
            ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()
        }.getOrNull() ?: return null
        if (coherentFireAt != plan.fireAtEpochMillis) return null
        return LibraryBookingTripleScheduleFacts(
            executionMode = executionMode,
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
