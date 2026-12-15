package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 仅保存展示旧清单所需的名称、规则摘要和用户输入。历史记录不能作为可执行的流程定义。 */
data class GuidePersonalRecord(
    val title: String,
    val materialNames: List<String>,
    val stepNames: Map<String, String>,
    val fingerprints: Map<String, String>,
    val tasks: List<OpportunityTask> = emptyList(),
    val versions: Map<Int, MaterialRevision> = emptyMap()
) {
    init {
        require(title.isNotBlank() && materialNames.all { it.isNotBlank() })
        require(versions.keys.all { it in materialNames.indices })
        require(tasks.size <= 100 && tasks.distinctBy { it.id }.size == tasks.size)
    }

    fun changes(current: GuidePersonalRecord?): String {
        if (current == null) return "来源暂不可用。旧清单仅供查阅，请重新确认办理要求。"
        val changed = current.fingerprints.filter { (key, hash) -> fingerprints[key] != hash }.keys
        return if (changed.isEmpty()) "资料版本有更新，请重新确认。"
        else "请重新确认有变化的内容：" + changed.joinToString("、")
    }
}

/** 用户记下的事项和凭证说明。时间可空，只有明确填写的时间进入时间流。 */
data class OpportunityTask(
    val id: String,
    val title: String,
    val at: Instant?,
    val note: String,
    val completed: Boolean = false
) {
    init {
        require(id.matches(Regex("[a-zA-Z0-9-]{1,64}")))
        require(title.isNotBlank() && title.length <= 100 && title.none { it.isISOControl() })
        require(note.length <= 500 && note.none { it.isISOControl() && it != '\n' && it != '\t' })
        require(at == null || at.atZone(java.time.ZoneOffset.UTC).year in 1..9999)
    }
}

data class MaterialRevision(val version: String, val validUntil: Instant?) {
    init {
        require(version.isNotBlank() && version.length <= 80 && version.none { it.isISOControl() })
    }
}

fun GuidePackage.recordFor(itemId: String): GuidePersonalRecord? {
    val item = items.singleOrNull { it.id == itemId } ?: return null
    val fingerprints = linkedMapOf<String, String>()
    fun record(part: String, vararg fields: Any?) {
        fingerprints[part] = Digests.sha256Hex(*fields.map { it.toString() }.toTypedArray())
    }
    val metadata = metadataFor(itemId)
    record("来源", metadata.sources, metadata.verifiedAt, metadata.reviewBy, metadata.verificationLevel)
    record("适用范围", item.title, item.summary)
    return when (item) {
        is DisDatapackItem.ProcedureGuide -> {
            record("办理步骤和条件", item.questions, item.steps, item.dependsOn)
            record("地点和联系方式", item.placeRef, item.steps.map { it.placeRef }, item.contacts, item.officeHours)
            record("材料", item.materials)
            GuidePersonalRecord(item.title, item.materials.map { it.name }, item.steps.associate { it.id to it.title }, fingerprints)
        }
        is DisDatapackItem.OpportunityCatalog -> {
            record("资格条件", item.requirements, item.organizer, item.category)
            record("材料", item.materials)
            record("申请入口", item.applicationUrl)
            record("截止时间", item.deadlineAt)
            GuidePersonalRecord(item.title, item.materials.map { it.name }, emptyMap(), fingerprints)
        }
        else -> null
    }
}

private val archiveTime = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")

private fun StringBuilder.materialLines(
    record: GuidePersonalRecord?,
    completed: Map<Int, Instant>,
    notes: Map<Int, String>
) {
    val indices = record?.materialNames.orEmpty().indices.toSet() + completed.keys + notes.keys
    if (indices.isNotEmpty()) appendLine("原材料清单（含不同情形下的材料）")
    indices.sorted().forEach { index ->
        val name = record?.materialNames?.getOrNull(index) ?: "材料 ${index + 1}"
        appendLine(listOfNotNull(if (index in completed) "已勾选" else "未勾选", name,
            record?.versions?.get(index)?.version, notes[index]).joinToString(" · "))
    }
}

fun ProcedureRunSnapshot.history(current: GuidePackage?, zone: ZoneId): String = buildString {
    appendLine("${personal?.title ?: itemId} · 旧版 $packVersion")
    appendLine(personal?.changes(current?.recordFor(itemId)) ?: "原资料已更新或撤下，请重新确认步骤、材料和地点。")
    answers.forEach { (key, answer) -> appendLine("原回答 $key · $answer") }
    (completedStepIds + scheduledSteps.keys).distinct().forEach { id ->
        val time = scheduledSteps[id]?.startAt?.let { archiveTime.withZone(zone).format(it) }
        appendLine(listOfNotNull(personal?.stepNames?.get(id) ?: id,
            if (id in completedStepIds) "已完成" else null, time).joinToString(" · "))
    }
    materialLines(personal, completedMaterials, materialNotes)
}.trimEnd()

fun OpportunityProgressSnapshot.history(current: GuidePackage?, zone: ZoneId): String =
    personalHistory(zone, archived = false, current = current)

internal fun OpportunityProgressSnapshot.personalHistory(
    zone: ZoneId,
    archived: Boolean,
    current: GuidePackage? = null
): String = buildString {
    appendLine("${personal?.title ?: itemId} · 旧版 $packVersion")
    if (archived) {
        appendLine("只读历史 · 第 ${revision} 次保存 · ${archiveTime.withZone(zone).format(updatedAt)} · 不计入当前资格和材料")
    } else {
        appendLine(personal?.changes(current?.recordFor(itemId)) ?: "原资料已更新或撤下，请重新确认资格、材料和截止时间。")
    }
    val label = when (applicationStatus) {
        OpportunityApplicationStatus.TRACKING -> "跟踪中"
        OpportunityApplicationStatus.SUBMITTED -> "已提交"
        OpportunityApplicationStatus.ACCEPTED -> "已通过"
        OpportunityApplicationStatus.REJECTED -> "未通过"
        OpportunityApplicationStatus.WITHDRAWN -> "已撤回"
        OpportunityApplicationStatus.ARCHIVED -> "已归档"
    }
    appendLine("个人记录 · $label")
    facts.filterValues { it.source == RequirementFactSource.USER_ATTESTATION }.forEach { (key, fact) ->
        val result = when (fact.satisfaction) {
            RequirementSatisfaction.SATISFIED -> "本人记录符合"
            RequirementSatisfaction.NOT_SATISFIED -> "本人记录不符合"
            RequirementSatisfaction.UNKNOWN -> "待核对"
        }
        appendLine(listOfNotNull("个人核对依据", key, result, fact.note,
            fact.recordedAt?.let { archiveTime.withZone(zone).format(it) }).joinToString(" · "))
    }
    eligibilityOverride?.let { appendLine("原修正依据 · ${it.reason}") }
    materialLines(personal, completedMaterials, emptyMap())
    personal?.tasks?.forEach { task ->
        appendLine(listOfNotNull(if (task.completed) "已完成" else "待办", task.title,
            task.at?.let { archiveTime.withZone(zone).format(it) }, task.note.ifBlank { null }).joinToString(" · "))
    }
}.trimEnd()
