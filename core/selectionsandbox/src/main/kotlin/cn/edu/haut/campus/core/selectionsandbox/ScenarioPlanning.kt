package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.plan.DegreeAuditor
import cn.edu.haut.campus.core.plan.PlanningSheets
import cn.edu.haut.campus.core.selection.CapacityVerdict
import cn.edu.haut.campus.core.selection.SelectionAction

private const val LOCAL_CODE_PREFIX = "local-code:"

fun localOfferingIdForCode(code: String): String =
    LOCAL_CODE_PREFIX + requireNotNull(DegreeAuditor.normalizedCourseCode(code))

/** 应用临时满员反馈。保留原方案课程要求，解除原班次锁定，尽可能少改其他课程。 */
fun CourseSandboxInput.replan(
    full: Set<Pair<String, String>>,
    previous: CourseSandboxScenario? = null
): CourseSandboxInput {
    require(previous == null || (previous.scope == scope && previous.termId == termId)) { "只能调整当前档案和学期的方案" }
    // 替补只更新余量和班次。即使从空白页面重新进入，也先使用保存时的全部约束。
    val rules = previous?.constraints ?: constraints
    // 历史方案和导出的草稿可能以原始大小写保存。只对本地课程号做临时映射，不重写历史编号。
    val catalogIds = offerings.mapTo(mutableSetOf()) { it.id }
    fun currentId(id: String): String {
        if (id in catalogIds || !id.startsWith(LOCAL_CODE_PREFIX)) return id
        val code = id.removePrefix(LOCAL_CODE_PREFIX)
        if (code.isBlank()) return id
        return localOfferingIdForCode(code).takeIf { it in catalogIds } ?: id
    }
    val excluded = full.mapTo(mutableSetOf()) { currentId(it.first) to it.second }
    if (rules.excludeFullClasses) {
        offerings.forEach { course ->
            course.classes.filter { it.capacityVerdict == CapacityVerdict.FULL }.forEach { excluded += course.id to it.id }
        }
    }
    val entries = draft.entries.map { it.copy(offeringId = currentId(it.offeringId)) }
    val alternatives = previous?.selections?.map { currentId(it.offeringId) to it.teachingClassId }
        ?: entries.filter { it.action == SelectionAction.ENROLL && (it.offeringId to it.teachingClassId) in excluded }
            .map { it.offeringId to it.teachingClassId }
    val byCourse = alternatives.groupBy({ it.first }, { it.second })
    val remaining = entries.filterNot { it.action == SelectionAction.ENROLL && it.offeringId in byCourse }
    require(remaining.distinctBy { it.offeringId }.size == remaining.size) {
        "旧草稿中同一课程有多个选择，请关闭使用草稿并重新核对教学班"
    }
    val available = offerings.map { course ->
        course.copy(classes = course.classes.filterNot { (course.id to it.id) in excluded })
    }
    return copy(
        offerings = available,
        draft = draft.copy(entries = remaining),
        constraints = rules.copy(
            requiredOfferingIds = rules.requiredOfferingIds.map(::currentId).toSet() + byCourse.keys,
            mutuallyExclusiveOfferingGroups = rules.mutuallyExclusiveOfferingGroups
                .map { group -> group.map(::currentId).toSet() }.filter { it.size > 1 }
        ),
        preferredClassIds = byCourse.mapNotNull { (id, classes) ->
            classes.distinct().singleOrNull()?.let { id to it }
        }.toMap()
    )
}

fun CourseSandboxScenario.toManualCsv(): String = buildString {
    fun row(vararg fields: String) = appendLine(PlanningSheets.exportRow(*fields))
    row("本地候选方案", name, "学期", termId, "未提交，余量及先修条件请在教务系统复核")
    row("课程", "教学班", "学分", "星期", "起节", "止节", "周次", "教室", "对应要求")
    selections.forEach { selection ->
        val groups = requirementCoverages.filter { it.offeringId == selection.offeringId }
            .joinToString("、") { it.groupTitle }
        selection.slots.forEach { slot ->
            row(selection.courseName, selection.teachingClassId, selection.credits.toPlainString(),
                slot.weekday.toString(), slot.startSection.toString(), slot.endSection.toString(),
                slot.weeks.displayText, slot.location.orEmpty(), groups)
        }
    }
    warnings.forEach { row("待核对", it) }
}
