package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.LibraryBookingSchoolWindow
import cn.edu.haut.campus.core.campusservices.LibraryBookingStageGateEvaluation
import cn.edu.haut.campus.core.campusservices.LibraryBookingTripleScheduleFacts
import cn.edu.haut.campus.core.campusservices.LibraryBookingTripleSchedulePolicy
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

internal fun LibraryBookingPlanEntity.hasCompletedBookingCheck(stage: TripleScheduleStage): Boolean = when (stage) {
    TripleScheduleStage.PRECHECK -> precheckStatus == "PRECHECK_OK"
    TripleScheduleStage.FINAL_CHECK -> finalCheckStatus == "FINAL_CHECK_OK"
    TripleScheduleStage.FIRE -> false
}

/**
 * W0-11 剩余接缝：把持久化预约行严格转换为三阶段纯语义事实。
 *
 * 行内 targetLocalDate/targetLocalTime/timezoneId/fireAtEpochMillis 任一不可解析时，
 * 调用方必须 fail-closed；不得用系统默认时区、当前日期或猜测值补救。
 */
internal object LibraryBookingTripleScheduleStrictSeam {
    fun factsOrNull(plan: LibraryBookingPlanEntity): LibraryBookingTripleScheduleFacts? {
        val schoolWindow = LibraryBookingSchoolWindow.forSchool(plan.schoolId) ?: return null
        val date = runCatching { LocalDate.parse(plan.targetLocalDate) }.getOrNull() ?: return null
        val time = runCatching {
            DualEngineReservationPlanner.parseTargetLocalTime(plan.targetLocalTime)
        }.getOrNull() ?: return null
        val zone = runCatching { ZoneId.of(plan.timezoneId) }.getOrNull() ?: return null
        if (zone != schoolWindow.zoneId) return null
        if (plan.fireAtEpochMillis <= 0L) return null
        val executionMode = when (plan.executionMode) {
            BookingExecutionMode.LOCAL_DEVICE.wireName,
            // 升级前库中曾使用的本机执行 wireName；显式枚举，不让未知字符串被宽松解释为可本机写入。
            "LOCAL_ASSISTED" -> BookingExecutionMode.LOCAL_DEVICE
            BookingExecutionMode.MANUAL_REMINDER.wireName -> BookingExecutionMode.MANUAL_REMINDER
            BookingExecutionMode.CLOUD_HOSTED.wireName -> BookingExecutionMode.CLOUD_HOSTED
            else -> return null
        }
        // planner 对已经过了原 FIRE 有效期的当天计划允许“迟到重建”：targetLocalTime 仍记录用户目标，
        // fireAtEpochMillis 则被推迟到原始 FIRE expiry 之后、当日学校窗口结束之前。严格接缝只允许
        // 这两种 planner 可产生的形态；提前 fire、轻微漂移或跨出当日窗口的脏数据一律 fail-closed。
        val targetFireAt = runCatching {
            ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()
        }.getOrNull() ?: return null
        if (plan.fireAtEpochMillis < targetFireAt) return null
        if (plan.fireAtEpochMillis != targetFireAt) {
            val originalFireExpiry = LibraryBookingTripleSchedulePolicy.expiresAtEpochMillis(
                targetLocalDate = date,
                timezoneId = zone,
                fireAtEpochMillis = targetFireAt,
                schoolWindow = schoolWindow
            )
            val schoolWindowEnd = LibraryBookingTripleSchedulePolicy.schoolWindowEndAtEpochMillis(date, zone, schoolWindow)
            if (plan.fireAtEpochMillis <= originalFireExpiry || plan.fireAtEpochMillis >= schoolWindowEnd) {
                return null
            }
        }
        return LibraryBookingTripleScheduleFacts(
            executionMode = executionMode,
            targetLocalDate = date,
            targetLocalTime = time,
            timezoneId = zone,
            fireAtEpochMillis = plan.fireAtEpochMillis,
            schoolWindow = schoolWindow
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
