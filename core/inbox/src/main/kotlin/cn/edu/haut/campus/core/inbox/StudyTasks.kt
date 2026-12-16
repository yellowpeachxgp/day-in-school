package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Digests
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** 本人提供的学习通记录，与超星智慧教务的登录、会话、课表完全独立。 */
enum class StudyStatus(val label: String) {
    PENDING("待提交"), SUBMITTED("已提交"), RETURNED("退回重做"), GRADED("已批阅"),
    INCOMPLETE("未完成"), COMPLETE("已完成"), UNKNOWN("待核实")
}

enum class StudyBucket { TODO, UNKNOWN, EXPIRED, FINISHED }

data class StudyTask(
    val course: String,
    val assignment: String?,
    val status: StudyStatus,
    val progress: String?,
    val deadline: Instant?
) {
    init {
        require(course.isNotBlank() && course.length <= 120)
        require(assignment == null || (assignment.isNotBlank() && assignment.length <= 120))
        if (assignment == null) {
            require(status in setOf(StudyStatus.UNKNOWN, StudyStatus.INCOMPLETE, StudyStatus.COMPLETE))
            if (progress != null) {
                require(Regex("""\d{1,3}(\.\d{1,2})?""").matches(progress))
                val percent = progress.toBigDecimal()
                require(percent <= 100.toBigDecimal())
                val complete = percent.compareTo(100.toBigDecimal()) == 0
                require(status == StudyStatus.UNKNOWN || (status == StudyStatus.COMPLETE) == complete)
            }
        } else {
            require(progress == null && status != StudyStatus.COMPLETE && status != StudyStatus.INCOMPLETE)
        }
    }

    // 同名不同班或学期需要在课程名中保留班级或学期，确认更新前对照旧值。
    val key: String get() = Digests.sha256Hex(course, assignment.orEmpty())

    val effectiveStatus: StudyStatus
        get() = when {
            status != StudyStatus.UNKNOWN || progress == null -> status
            progress.toBigDecimal() < 100.toBigDecimal() -> StudyStatus.INCOMPLETE
            else -> StudyStatus.COMPLETE
        }

    fun bucket(now: Instant): StudyBucket = when (effectiveStatus) {
        StudyStatus.UNKNOWN -> StudyBucket.UNKNOWN
        StudyStatus.PENDING, StudyStatus.INCOMPLETE, StudyStatus.RETURNED ->
            if (deadline != null && deadline <= now) StudyBucket.EXPIRED else StudyBucket.TODO
        else -> StudyBucket.FINISHED
    }

    fun trigger(now: Instant, minutes: Int): Instant? {
        if (minutes !in listOf(10, 60) || bucket(now) != StudyBucket.TODO) return null
        return deadline?.minus(Duration.ofMinutes(minutes.toLong()))?.takeIf { it > now }
    }

    fun source(scope: SchoolAccountScope, confirmedAt: Instant) = DataProvenance(
        providerId = StudyTextSource.ID,
        schoolId = scope.schoolId,
        accountId = scope.accountId,
        sourceSystem = "学习通本人摘录",
        sourceRecordId = key,
        fetchedAt = confirmedAt,
        completeness = SnapshotCompleteness.PARTIAL,
        trust = VerificationLevel.UNVERIFIED
    )
}

fun interface StudySource {
    fun preview(text: String, zone: ZoneId): List<StudyTask>
}

/** 仅接受逐项标明的原文。遇到未知字段、半个日期、状态冲突时整批退回，避免误覆盖。 */
object StudyTextSource : StudySource {
    const val ID = "inbox.chaoxing.study.local"
    const val MAX_CHARS = 16_384
    private val date = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm[:ss]").withResolverStyle(ResolverStyle.STRICT)
    private val sensitive = Regex("""(?i)://|cookie|token|password|密码|验证码|授权码|[\p{Cc}\p{Cf}]""")
    private val fields = mapOf(
        "课程" to "课程", "课程名" to "课程", "课程名称" to "课程",
        "作业" to "作业", "作业名称" to "作业",
        "进度" to "进度", "学习进度" to "进度", "课程进度" to "进度",
        "状态" to "状态", "提交状态" to "状态", "作业状态" to "状态", "课程状态" to "状态",
        "截止" to "截止", "截止时间" to "截止"
    )

    override fun preview(text: String, zone: ZoneId): List<StudyTask> {
        require(text.isNotBlank() && text.length <= MAX_CHARS)
        val entries = linkedMapOf<String, StudyTask>()
        val values = mutableMapOf<String, String>()
        fun finish() {
            if (values.isEmpty()) return
            val item = parse(values, zone)
            val previous = entries.put(item.key, item)
            require(previous == null || previous == item)
            require(entries.size <= 50)
            values.clear()
        }
        for (line in text.lineSequence()) {
            if (line.isBlank()) {
                finish()
                continue
            }
            for (piece in line.split('|', '｜')) {
                val parts = piece.split('：', ':', limit = 2)
                require(parts.size == 2)
                val key = requireNotNull(fields[parts[0].trim()])
                val value = parts[1].trim()
                require(!sensitive.containsMatchIn(value))
                require(values.put(key, value) == null)
            }
        }
        finish()
        require(entries.isNotEmpty())
        return entries.values.toList()
    }

    private fun parse(values: Map<String, String>, zone: ZoneId): StudyTask {
        val assignment = values["作业"]?.also { require(it.isNotBlank()) }
        val percent = values["进度"]?.takeIf { it.isNotBlank() && it != "未知" }?.let {
            require(it.endsWith('%') || it.endsWith('％'))
            it.dropLast(1).trim()
        }
        val status = when (val raw = values["状态"]) {
            null, "", "未知", "待核实" -> StudyStatus.UNKNOWN
            "未交", "未提交" -> StudyStatus.PENDING
            "已交", "待批阅" -> StudyStatus.SUBMITTED
            "打回重做", "退回重做" -> StudyStatus.RETURNED
            "未学习", "学习中" -> StudyStatus.INCOMPLETE
            "已学完" -> StudyStatus.COMPLETE
            else -> requireNotNull(StudyStatus.entries.find { it.label == raw })
        }
        val deadline = values["截止"]?.takeIf { it.isNotEmpty() && it !in listOf("未知", "未公布", "无") }?.let {
            val local = LocalDateTime.parse(it, date)
            require(local.year in 1900..9999)
            // 夏令时缺口和回拨时刻都需要本人核对，不替用户选择偏移。
            local.toInstant(requireNotNull(zone.rules.getValidOffsets(local).singleOrNull()))
        }
        return StudyTask(requireNotNull(values["课程"]), assignment, status, percent, deadline)
    }
}
