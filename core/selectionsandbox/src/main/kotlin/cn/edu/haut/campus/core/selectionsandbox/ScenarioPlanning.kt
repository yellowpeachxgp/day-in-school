package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.plan.PlanningSheets
import cn.edu.haut.campus.core.selection.CapacityVerdict
import cn.edu.haut.campus.core.selection.SelectionAction

/** 应用临时满员反馈。保留原方案课程要求，解除原班次锁定，尽可能少改其他课程。 */
fun CourseSandboxInput.replan(
    full: Set<Pair<String, String>>,
    previous: CourseSandboxScenario? = null
): CourseSandboxInput {
    require(previous == null || (previous.scope == scope && previous.termId == termId)) { "只能调整当前档案和学期的方案" }
    // 替补只更新余量和班次。即使从空白页面重新进入，也先使用保存时的全部约束。
    val rules = previous?.constraints ?: constraints
    val excluded = full.toMutableSet()
    if (rules.excludeFullClasses) {
        offerings.forEach { course ->
            course.classes.filter { it.capacityVerdict == CapacityVerdict.FULL }.forEach { excluded += course.id to it.id }
        }
    }
    val enrolled = draft.entries.filter { it.action == SelectionAction.ENROLL }
    val alternatives = previous?.selections?.associate { it.offeringId to it.teachingClassId }
        ?: enrolled.filter { (it.offeringId to it.teachingClassId) in excluded }.associate { it.offeringId to it.teachingClassId }
    val available = offerings.map { course ->
        course.copy(classes = course.classes.filterNot { (course.id to it.id) in excluded })
    }
    return copy(
        offerings = available,
        draft = draft.copy(entries = draft.entries.filterNot {
            it.action == SelectionAction.ENROLL && it.offeringId in alternatives
        }),
        constraints = rules.copy(requiredOfferingIds = rules.requiredOfferingIds + alternatives.keys),
        preferredClassIds = alternatives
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
