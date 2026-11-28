package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.EntityRef
import java.time.LocalDate
import java.time.LocalTime

/** 收件箱条目生命周期。PROCESSING 只覆盖抽取/解析中的瞬时态；PENDING 是等待用户确认的稳定态。 */
enum class InboxItemStatus {
    PROCESSING,
    PENDING,
    PARSE_FAILED,
    APPLIED,
    IGNORED
}

/** 单条结构化候选的处理状态；只有 PENDING 候选允许进入确认页。 */
enum class InboxProposalStatus {
    PENDING,
    APPLIED,
    IGNORED
}

/**
 * 课表单次节次的纯 JVM 快照。由 Android 适配层用课表投影展开结果填充；
 * 预览/应用规划只依赖本快照，不直接触碰 Room 或课表仓储。
 */
data class InboxOccurrenceSnapshot(
    val occurrenceId: String,
    val courseId: String,
    val courseName: String,
    val teacher: String?,
    val termId: String,
    val date: LocalDate,
    val teachingWeek: Int?,
    val startPeriod: Int,
    val endPeriod: Int,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val room: String
) {
    init {
        require(occurrenceId.isNotBlank() && occurrenceId.length <= 256) { "occurrenceId 为空或过长" }
        require(courseId.isNotBlank() && courseId.length <= 256) { "courseId 为空或过长" }
        require(courseName.isNotBlank() && courseName.length <= 128) { "课程名为空或过长" }
        require(termId.isNotBlank() && termId.length <= 128) { "termId 为空或过长" }
        require(startPeriod in 1..30 && endPeriod in 1..30 && endPeriod >= startPeriod) { "节次范围非法" }
        if (startTime != null && endTime != null) {
            require(endTime.isAfter(startTime)) { "节次结束时间必须晚于开始时间" }
        }
        require(room.length <= 128) { "教室过长" }
    }

    val periodLabel: String
        get() = if (startPeriod == endPeriod) {
            "第" + startPeriod + "节"
        } else {
            "第" + startPeriod + "-" + endPeriod + "节"
        }
}

/** 预览/应用规划查找课程节次的端口；Android 实现按当前课表投影解析。 */
interface InboxOccurrenceLookup {
    suspend fun findOccurrence(courseRef: EntityRef, date: LocalDate): InboxOccurrenceSnapshot?
}

/**
 * 指纹级重复应用检测端口。返回已应用候选的写入引用；
 * 用于预览提示与_apply 时的幂等收敛，绝不静默创建第二份相同日程。
 */
interface InboxAppliedFingerprintLookup {
    suspend fun findAppliedRefs(fingerprint: String, excludeProposalId: String?): List<EntityRef>
}

/** 预览中的一行字段 diff。before/after 都是面向用户的展示文本；缺失用 null 表示。 */
data class ApplyPreviewField(
    val key: String,
    val label: String,
    val before: String?,
    val after: String?,
    val confidence: Confidence? = null,
    val editable: Boolean = false
) {
    init {
        require(key.isNotBlank() && key.length <= 64 && key.none { it.isISOControl() || it.isWhitespace() }) {
            "预览字段 key 为空、过长或含非法字符"
        }
        require(label.isNotBlank() && label.length <= 64) { "预览字段标签为空或过长" }
        require((before?.length ?: 0) <= 512 && (after?.length ?: 0) <= 512) { "预览字段值过长" }
    }

    val changed: Boolean get() = before != after
}

/** 单条候选的确认页预览：逐字段 diff、可修正提示与阻断性问题。 */
data class ApplyPreviewItem(
    val key: String,
    val action: ProposedAction,
    val title: String,
    val kindLabel: String,
    val fields: List<ApplyPreviewField>,
    val warnings: List<String> = emptyList(),
    val blockingIssues: List<String> = emptyList(),
    val duplicateAppliedRefs: List<EntityRef> = emptyList()
) {
    init {
        require(key.isNotBlank() && key.length <= 128 && key.none { it.isISOControl() || it.isWhitespace() }) {
            "预览项 key 为空、过长或含非法字符"
        }
        require(title.isNotBlank() && title.length <= 256) { "预览项标题为空或过长" }
        require(title.none { it.isISOControl() }) { "预览项标题不能包含控制字符" }
        require(kindLabel.isNotBlank() && kindLabel.length <= 64) { "预览项类型标签为空或过长" }
        require(fields.size <= 64) { "预览字段数量超限" }
        require(warnings.size <= 32 && warnings.all { it.isNotBlank() && it.length <= 256 }) { "预览警告为空、过多或过长" }
        require(blockingIssues.size <= 32 && blockingIssues.all { it.isNotBlank() && it.length <= 256 }) {
            "预览阻断问题为空、过多或过长"
        }
    }

    val applicable: Boolean get() = blockingIssues.isEmpty()
}

/** MASTER_PLAN §6.4 的应用预览。确认页必须逐条展示后才能写入。 */
data class ApplyPreview(
    val items: List<ApplyPreviewItem>
) {
    init {
        require(items.map { it.key }.distinct().size == items.size) { "预览项 key 不能重复" }
    }

    val applicableItems: List<ApplyPreviewItem> get() = items.filter { it.applicable }
}

/**
 * MASTER_PLAN §6.4 的应用 Port。硬性规则：推断结果一律先 preview 由用户确认，
 * apply 只接受同一个 preview 会话中（可能被用户逐字段修正过）的动作集合；
 * 实现必须在写入前重新校验阻断条件，失败时 fail-closed，不做部分静默写入。
 */
interface ProposalApplier {
    suspend fun preview(p: List<ProposedAction>): ApplyPreview
    suspend fun apply(confirmed: ApplyPreview): List<EntityRef>
}
