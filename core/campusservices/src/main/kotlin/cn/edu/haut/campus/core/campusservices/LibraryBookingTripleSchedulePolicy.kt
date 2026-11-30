package cn.edu.haut.campus.core.campusservices

import cn.edu.haut.campus.core.domain.SchoolDirectory
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** 应用内置的校方规则。学校没有已知规则时，运行时拒绝本地预约调度。 */
data class LibraryBookingSchoolWindow(
    val startsAt: LocalTime,
    val endsBefore: LocalTime,
    val zoneId: ZoneId
) {
    init {
        require(startsAt < endsBefore) { "学校预约窗口的起点必须早于终点" }
    }

    operator fun contains(time: LocalTime): Boolean = time >= startsAt && time < endsBefore

    companion object {
        val HAUT = LibraryBookingSchoolWindow(
            startsAt = LocalTime.of(7, 0),
            endsBefore = LocalTime.of(21, 30),
            zoneId = ZoneId.of("Asia/Shanghai")
        )

        private val bySchoolId = mapOf(SchoolDirectory.HAUT_SCHOOL_ID.value to HAUT)

        fun forSchool(schoolId: String): LibraryBookingSchoolWindow? = bySchoolId[schoolId]
    }
}

/**
 * T−30/T−5/T 三阶段预约窗口的纯 JVM 语义模型。
 *
 * PRECHECK 与 FINAL_CHECK 使用半开区间 [opensAt, closesAt)，保证相邻阶段在边界毫秒唯一归属。
 * FIRE 沿用 planner 现有语义使用闭区间 [fireAt, expiresAt]：expiresAt 是最后可执行毫秒，之后第一毫秒才过期。
 * 本模型只决定“本地执行门禁”；CLOUD_HOSTED 的权威执行在云端，永不因本地闹钟触发写操作。
 */
data class LibraryBookingTripleScheduleFacts(
    val executionMode: BookingExecutionMode,
    val targetLocalDate: LocalDate,
    val targetLocalTime: LocalTime,
    val timezoneId: ZoneId,
    val fireAtEpochMillis: Long,
    val schoolWindow: LibraryBookingSchoolWindow = LibraryBookingSchoolWindow.HAUT
)

data class LibraryBookingStageWindow(
    val stage: TripleScheduleStage,
    val opensAtEpochMillis: Long,
    val closesAtEpochMillis: Long,
    val closeInclusive: Boolean
) {
    fun contains(atEpochMillis: Long): Boolean {
        if (atEpochMillis < opensAtEpochMillis) return false
        return if (closeInclusive) {
            atEpochMillis <= closesAtEpochMillis
        } else {
            atEpochMillis < closesAtEpochMillis
        }
    }
}

data class LibraryBookingTripleScheduleWindows(
    val precheck: LibraryBookingStageWindow,
    val finalCheck: LibraryBookingStageWindow,
    val fire: LibraryBookingStageWindow,
    val expiresAtEpochMillis: Long
) {
    fun windowFor(stage: TripleScheduleStage): LibraryBookingStageWindow = when (stage) {
        TripleScheduleStage.PRECHECK -> precheck
        TripleScheduleStage.FINAL_CHECK -> finalCheck
        TripleScheduleStage.FIRE -> fire
    }
}

enum class LibraryBookingStageGateDecision {
    DUE,
    NOT_DUE,
    STAGE_WINDOW_CLOSED,
    FIRE_WINDOW_CLOSED,
    TARGET_OUTSIDE_SCHOOL_WINDOW,
    CLOUD_HOSTED_NOT_LOCAL
}

data class LibraryBookingStageGateEvaluation(
    val stage: TripleScheduleStage,
    val decision: LibraryBookingStageGateDecision,
    val window: LibraryBookingStageWindow,
    val expiresAtEpochMillis: Long
)

object LibraryBookingTripleSchedulePolicy {
    const val FIRE_MAX_LATENESS_MILLIS: Long = 30L * 60L * 1000L

    fun schoolWindowEndAtEpochMillis(
        targetLocalDate: LocalDate,
        timezoneId: ZoneId,
        schoolWindow: LibraryBookingSchoolWindow = LibraryBookingSchoolWindow.HAUT
    ): Long = ZonedDateTime.of(
        targetLocalDate,
        schoolWindow.endsBefore,
        timezoneId
    ).toInstant().toEpochMilli()

    /**
     * 从持久化事实与当前校规推导 FIRE 过期点，取允许迟到时限与当日校规截止的较早者。
     * 生产默认 maxLateness 为 30 分钟；显式参数仅供 planner 保持既有自定义测试/兼容入口。
     */
    fun expiresAtEpochMillis(
        targetLocalDate: LocalDate,
        timezoneId: ZoneId,
        fireAtEpochMillis: Long,
        maxLatenessMillis: Long = FIRE_MAX_LATENESS_MILLIS,
        schoolWindow: LibraryBookingSchoolWindow = LibraryBookingSchoolWindow.HAUT
    ): Long {
        val lateness = maxLatenessMillis.coerceAtLeast(0L)
        val fireExpiry = saturatingAdd(fireAtEpochMillis, lateness)
        return minOf(fireExpiry, schoolWindowEndAtEpochMillis(targetLocalDate, timezoneId, schoolWindow))
    }

    fun deriveWindows(facts: LibraryBookingTripleScheduleFacts): LibraryBookingTripleScheduleWindows {
        val fireAt = facts.fireAtEpochMillis
        val precheckAt = fireAt - TripleScheduleStage.PRECHECK.leadSeconds * 1000L
        val finalCheckAt = fireAt - TripleScheduleStage.FINAL_CHECK.leadSeconds * 1000L
        val expiresAt = expiresAtEpochMillis(
            targetLocalDate = facts.targetLocalDate,
            timezoneId = facts.timezoneId,
            fireAtEpochMillis = fireAt,
            schoolWindow = facts.schoolWindow
        )
        return LibraryBookingTripleScheduleWindows(
            precheck = LibraryBookingStageWindow(
                stage = TripleScheduleStage.PRECHECK,
                opensAtEpochMillis = precheckAt,
                closesAtEpochMillis = finalCheckAt,
                closeInclusive = false
            ),
            finalCheck = LibraryBookingStageWindow(
                stage = TripleScheduleStage.FINAL_CHECK,
                opensAtEpochMillis = finalCheckAt,
                closesAtEpochMillis = fireAt,
                closeInclusive = false
            ),
            fire = LibraryBookingStageWindow(
                stage = TripleScheduleStage.FIRE,
                opensAtEpochMillis = fireAt,
                closesAtEpochMillis = expiresAt,
                closeInclusive = true
            ),
            expiresAtEpochMillis = expiresAt
        )
    }

    fun evaluateLocalStage(
        facts: LibraryBookingTripleScheduleFacts,
        stage: TripleScheduleStage,
        atEpochMillis: Long
    ): LibraryBookingStageGateEvaluation {
        val windows = deriveWindows(facts)
        val window = windows.windowFor(stage)
        val decision = when {
            facts.targetLocalTime !in facts.schoolWindow ->
                LibraryBookingStageGateDecision.TARGET_OUTSIDE_SCHOOL_WINDOW
            facts.executionMode == BookingExecutionMode.CLOUD_HOSTED ->
                LibraryBookingStageGateDecision.CLOUD_HOSTED_NOT_LOCAL
            atEpochMillis < window.opensAtEpochMillis ->
                LibraryBookingStageGateDecision.NOT_DUE
            !window.contains(atEpochMillis) ->
                if (stage == TripleScheduleStage.FIRE) {
                    LibraryBookingStageGateDecision.FIRE_WINDOW_CLOSED
                } else {
                    LibraryBookingStageGateDecision.STAGE_WINDOW_CLOSED
                }
            else -> LibraryBookingStageGateDecision.DUE
        }
        return LibraryBookingStageGateEvaluation(
            stage = stage,
            decision = decision,
            window = window,
            expiresAtEpochMillis = windows.expiresAtEpochMillis
        )
    }

    private fun saturatingAdd(left: Long, right: Long): Long {
        if (right > 0L && left > Long.MAX_VALUE - right) return Long.MAX_VALUE
        if (right < 0L && left < Long.MIN_VALUE - right) return Long.MIN_VALUE
        return left + right
    }
}
