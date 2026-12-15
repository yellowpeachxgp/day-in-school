package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.plan.DegreeAuditor
import cn.edu.haut.campus.core.selection.CapacityVerdict
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxPlanner
import cn.edu.haut.campus.feature.selectionsandbox.state.CatalogClassUi
import cn.edu.haut.campus.feature.selectionsandbox.state.CatalogCourseUi
import cn.edu.haut.campus.feature.selectionsandbox.state.PendingCourseUi
import cn.edu.haut.campus.feature.selectionsandbox.state.PlanningCatalogUi
import java.time.Instant

internal fun CourseSandboxPageData.describe(now: Instant): PlanningCatalogUi {
    val audit = input.auditReport
    val matches = CourseSandboxPlanner.matchRequirements(input.offerings, audit).associateBy { it.offeringId }
    val warnings = mutableListOf<String>()
    val source = if (localCandidates == null) "只读目录" else "本地目录"
    val timestamp = updatedAt?.atZone(input.timeGrid.zone)?.toLocalDateTime()?.toString()?.replace('T', ' ')?.take(16)
    if (updatedAt == null || updatedAt > now || updatedAt < now.minusSeconds(24 * 3600L)) {
        warnings.add("目录时间未知或已过一天，请在选课前核对余量。")
    }
    val courses = input.offerings.map { course ->
        val matched = matches[course.id]
        val prerequisites = course.prerequisites.filterNot { it.trim().lowercase() in completed }
        val detail = buildList {
            add(course.courseCode ?: "课程号未知")
            add(course.credits?.let { it.toPlainString() + " 学分" } ?: "学分未知")
            matched?.gaps?.map { it.groupTitle }?.distinct()?.let { add("可补 " + it.joinToString("、")) }
            if (prerequisites.isNotEmpty()) add("先修待核对：" + prerequisites.joinToString("、"))
            if (course.classes.isEmpty()) add("缺少教学班")
        }
        CatalogCourseUi(course.id, course.name, detail.joinToString(" · "), course.classes.map { section ->
            val slots = section.slots.joinToString("；") { slot ->
                slot.weekdayLabel + " " + slot.sectionText + " " + slot.weeks.displayText + " " +
                    (slot.location ?: "地点未知")
            }.ifBlank { "缺少上课时间，暂不参与计算" }
            CatalogClassUi(section.id, section.name + " · " + section.capacityText + "\n" + slots,
                section.capacityVerdict == CapacityVerdict.FULL)
        }, matched != null)
    }.sortedByDescending { it.matchesGap }
    val pending = audit?.gaps.orEmpty().flatMap { gap ->
        if (gap.pendingCourses.isEmpty()) warnings += gap.title + " 还差 " + gap.missingCredits + " 学分，方案未列出可补课程"
        gap.pendingCourses.map { ref ->
            val matched = input.offerings.filter { DegreeAuditor.matchesCourseRef(ref, it.courseCode.orEmpty(), it.name) }
            val current = enrolled.filter { DegreeAuditor.matchesCourseRef(ref, it.externalId.orEmpty(), it.name) }
            val unmet = ref.prerequisites.filterNot { it.trim().lowercase() in completed }
            val basis = buildList {
                add(gap.title + " 还差 " + gap.missingCredits.toPlainString() + " 学分")
                add(ref.offering.label)
                if (current.isNotEmpty()) add("本学期已排，尚未计入已获学分")
                if (unmet.isNotEmpty()) add("先修待核对：" + unmet.joinToString("、"))
                if (matched.isEmpty()) add("目录暂未匹配，请补录教学班")
            }
            PendingCourseUi(ref.name, ref.code.orEmpty(), gap.title, basis.joinToString(" · "), matched.map { it.id })
        }
    }
    val summary = audit?.let {
        it.planVersion + " · 认定 " + it.totalEarnedCredits.toPlainString() + " / " +
            it.totalRequiredCredits.toPlainString() + " 学分，还差 " + it.totalRemainingCredits.toPlainString()
    } ?: "没有激活的培养方案，可独立排课"
    return PlanningCatalogUi(
        source + " · " + (timestamp?.let { "记录于 " + it + "（" + input.timeGrid.zone.id + "）" } ?: "时间未知"),
        summary, courses, pending, warnings,
        input.draft.entries.map { it.courseName + " · " + it.teachingClassId + " · " + it.action.label }
    )
}
