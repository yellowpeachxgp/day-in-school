package cn.edu.haut.campus.feature.grades.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.database.TermContext
import cn.edu.haut.campus.core.model.ExamScheduleItem

/** 学期错配提示条的不可变渲染模型；点击语义固定为切回 naturalTermId。 */
@Immutable
data class TermMismatchBanner(
    val viewingTermId: String,
    val naturalTermId: String,
    val isLockedByUser: Boolean
) {
    /** 任务卡要求的骨架提示原文；UI 不在该句中插入额外营销或诊断内容。 */
    val text: String
        get() = "正在查看 " + viewingTermId + " · 切换到本学期"
}

/** viewingTermId != naturalTermId 时必须进入 UiState；一致或上下文尚未就绪时不渲染提示条。 */
fun termMismatchBannerFor(context: TermContext?): TermMismatchBanner? {
    if (context == null || !context.mismatchesNaturalTerm) return null
    return TermMismatchBanner(
        viewingTermId = context.viewingTermId,
        naturalTermId = context.naturalTermId,
        isLockedByUser = context.isLockedByUser
    )
}

/** 考试安排按目标学期隔离后的渲染投影；历史归档显式分离，绝不混入 primaryTermExams。 */
@Immutable
data class ExamTermProjection(
    val targetTermId: String,
    val primaryTermExams: List<ExamScheduleItem>,
    val historicalArchivedExams: List<ExamScheduleItem>
)

fun projectExamSchedulesForTerm(
    examSchedules: List<ExamScheduleItem>,
    targetTermId: String,
    includeHistoricalArchive: Boolean
): ExamTermProjection = ExamTermProjection(
    targetTermId = targetTermId,
    primaryTermExams = examSchedules.filter { it.termId == targetTermId },
    historicalArchivedExams = if (includeHistoricalArchive) {
        examSchedules.filter { it.termId != targetTermId }
    } else {
        emptyList()
    }
)

/** 空考试列表标题。只有目标学期就是自然本学期时才可使用任务卡要求的「当前学期」措辞。 */
fun examEmptyTitleForTerm(
    targetTermId: String,
    naturalTermId: String,
    explicitTermFilter: String?
): String = if (targetTermId == naturalTermId && (explicitTermFilter == null || explicitTermFilter == naturalTermId)) {
    "当前学期暂无考试安排"
} else {
    targetTermId + " 暂无考试安排"
}

/** 空考试列表说明；只有目标学期是自然本学期时才说「本学期」，历史学期目标不得被再次自然化。 */
fun examEmptySubtitleForTerm(
    targetTermId: String,
    naturalTermId: String,
    hasHistoricalArchive: Boolean
): String {
    val subject = if (targetTermId == naturalTermId) "本学期" else "该学期"
    return if (hasHistoricalArchive) {
        subject + "暂未发布或尚未同步考试安排；下方保留历史学期考试归档供查阅"
    } else {
        subject + "暂未发布或尚未同步考试安排，教务公布后可点击同步获取"
    }
}
