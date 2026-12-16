package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem

enum class MaterialApplicability { REQUIRED, OPTIONAL, PENDING, EXCLUDED }

/** 仅处理已收录包中能从材料原文、问题和选项共同确认的分支。保持签名包下标不变。 */
fun GuidePackage.materialApplicability(
    item: DisDatapackItem.ProcedureGuide,
    index: Int,
    answers: Map<String, String>
): MaterialApplicability {
    val material = item.materials[index]
    if (material.required) return MaterialApplicability.REQUIRED
    if (packId != "haut.procedures" || schoolId != "haut") return MaterialApplicability.OPTIONAL
    val (questionId, match, other) = when {
        item.id == "medical-expense-reimbursement" && material.name == "转诊证明" &&
            material.note == "普通转外门诊需要；急诊不需要" ->
            Triple("reimbursement-kind", "regular-referral", "emergency")
        item.id == "graduate-id-reissue-or-replace" && material.name == "遗失声明报纸原件及扫描件" &&
            material.note == "仅丢失补办需要" ->
            Triple("certificate-case", "lost", "damaged")
        item.id == "graduate-id-reissue-or-replace" && material.name == "破损研究生证" &&
            material.note == "仅破损换发需要交回" ->
            Triple("certificate-case", "damaged", "lost")
        else -> return MaterialApplicability.OPTIONAL
    }
    val question = item.questions.singleOrNull { it.id == questionId }
    if (question?.options?.map { it.value }?.toSet() != setOf(match, other)) return MaterialApplicability.OPTIONAL
    return when (answers[questionId]) {
        match -> MaterialApplicability.REQUIRED
        other -> MaterialApplicability.EXCLUDED
        else -> MaterialApplicability.PENDING
    }
}
