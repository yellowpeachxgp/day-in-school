package cn.edu.haut.campus.feature.opportunities.state

import cn.edu.haut.campus.core.guide.MaterialRevision
import cn.edu.haut.campus.core.guide.MaterialSource
import cn.edu.haut.campus.core.guide.OpportunityTask
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

data class ReusableMaterial(
    val source: MaterialSource,
    val title: String,
    val name: String,
    val version: MaterialRevision,
    val expiresAt: Instant?
)

enum class EditorMode { EVIDENCE, TASK, PLAN, DELETE, MATERIAL, REUSE, RECONFIRM }

/** 编辑期间固定用户看到的步骤和材料版本。只有明确保存后才写入本机。 */
data class OpportunityEditor(
    val item: OpportunityItemUi,
    val mode: EditorMode,
    val task: OpportunityTask? = null,
    val material: OpportunityMaterialUi? = null,
    val requirement: OpportunityRequirementUi? = null,
    val reuse: ReusableMaterial? = null,
    val title: String = task?.title.orEmpty(),
    val note: String = task?.note.orEmpty(),
    val dateTime: String = item.formatTime(task?.at),
    val interval: String = "7",
    val error: String? = null
) {
    fun parsedTime(): Instant? {
        if (dateTime.isBlank()) return null
        return try {
            val local = LocalDateTime.parse(dateTime.trim(), INPUT_TIME)
            val offset = item.zone.rules.getValidOffsets(local).singleOrNull() ?: return null
            local.toInstant(offset).takeIf { local.year in 1..9999 }
        } catch (_: DateTimeException) {
            null
        }
    }

    /** 目标时间和间距都由用户确认。缺失资格仅提示核对，不推断用户一定需要补考或申请证书。 */
    fun previewPlan(): List<Pair<String, Instant>> {
        val target = parsedTime()?.atZone(item.zone) ?: return emptyList()
        val days = interval.toLongOrNull()?.takeIf { it in 1L..365L } ?: return emptyList()
        val steps = buildList {
            item.requirements.filter { it.automaticSatisfaction != RequirementSatisfaction.SATISFIED }.forEach {
                add("核对条件 · " + it.text)
            }
            item.materials.filter { it.required && !it.effectivelyCompleted }.forEach { add("准备 · " + it.name) }
            add("核对申请结果或提交进度")
        }
        return steps.mapIndexed { index, label ->
            val time = target.minusDays((steps.lastIndex - index) * days)
            label.filterNot { it.isISOControl() }.take(100) to time.toInstant()
        }
    }
}

private val INPUT_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

fun OpportunityItemUi.formatTime(at: Instant?): String = at?.let { INPUT_TIME.withZone(zone).format(it) }.orEmpty()
