package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.campusgraph.CampusGraphEntityType
import cn.edu.haut.campus.core.campusgraph.CampusGraphIds
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.SourceRef
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.ProcedureStep
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineEvent
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineSource
import cn.edu.haut.campus.core.timeline.TimelineTextSafety
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.time.DateTimeException
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

private const val GUIDE_TITLE_METADATA_KEY = "guide.title"
const val GUIDE_PROCEDURE_TITLE_METADATA_KEY = "guide.procedureTitle"

/**
 * guide → Timeline 投影。只投影用户显式追踪/计划的数据：
 * procedure 必须有用户登记的开始时间；opportunity deadline 只在已有进度记录时出现。
 * 没有正时长的步骤使用 UNCERTAIN 锚点，deadline 使用 DEADLINE 点事件，二者绝不互相伪装。
 */
class GuideTimelineSource(
    private val guidePackages: List<GuidePackage>,
    private val store: GuideProgressStore,
    private val zone: ZoneId
) : TimelineSource {

    override val id: String = "guide"
    override val kinds: Set<TimelineKind> = setOf(
        TimelineKind.PROCEDURE_STEP,
        TimelineKind.OPPORTUNITY_MILESTONE
    )

    override fun observe(scope: SchoolAccountScope, window: TimeWindow): Flow<List<TimelineEvent>> = combine(
        observeProgress(scope, DisDatapackKind.PROCEDURE_GUIDE) { store.observeProcedureRuns(scope) },
        observeProgress(scope, DisDatapackKind.OPPORTUNITY_CATALOG) { store.observeOpportunityProgress(scope) }
    ) { runs, opportunities ->
        project(scope, window, runs, opportunities)
    }

    /** Guide 是可选来源；一类快照无法读取时，另一类来源和 Today 仍可继续更新。 */
    private fun <T> observeProgress(
        scope: SchoolAccountScope,
        kind: DisDatapackKind,
        observe: () -> Flow<List<T>>
    ): Flow<List<T>> {
        if (guidePackages.none { it.kind == kind && it.schoolId == scope.schoolId.value }) {
            return flowOf(emptyList())
        }
        return flow { emitAll(observe()) }.catch { error ->
            if (error is CancellationException || error !is Exception) throw error
            emit(emptyList())
        }
    }

    private fun project(
        scope: SchoolAccountScope,
        window: TimeWindow,
        runs: List<ProcedureRunSnapshot>,
        opportunities: List<OpportunityProgressSnapshot>
    ): List<TimelineEvent> {
        val events = mutableListOf<TimelineEvent>()
        runs.forEach { run -> projectSafely { procedureEvents(scope, run) }?.let(events::addAll) }
        opportunities.forEach { progress ->
            projectSafely { opportunityEvent(scope, progress) }?.let(events::add)
            progress.personal?.tasks.orEmpty().filter { it.at != null }.forEach { task ->
                projectSafely { opportunityEvent(scope, progress, task) }?.let(events::add)
            }
        }
        return events.filter { it.overlaps(window) }.sortedWith(
            compareBy<TimelineEvent> { it.start }.thenBy { it.id.value }
        )
    }

    private fun procedureEvents(scope: SchoolAccountScope, run: ProcedureRunSnapshot): List<TimelineEvent> {
        if (run.scope != scope || run.scheduledSteps.isEmpty()) return emptyList()
        val pack = compatiblePack(scope, run.packId, run.packVersion, run.artifactSha256) ?: return emptyList()
        val item = pack.procedureOrNull(run.itemId) ?: return emptyList()
        val evaluation = ProcedurePathEvaluator.evaluate(item, run.answers, run.completedStepIds, run.completedMaterials, run.materialNotes)
        val routeSteps = evaluation.path.steps.associateBy { it.id }
        val provenance = provenance(scope, pack, item.id)
        val entity = EntityRef(EntityType.PROCEDURE, stableEntityId("procedure", run.packId, run.itemId), scope)
        val procedureTitle = TimelineTextSafety.safeTimelineTitle(item.title, blankFallback = "办事流程")
        return run.scheduledSteps.mapNotNull { (stepId, schedule) ->
            val step = routeSteps[stepId] ?: return@mapNotNull null
            projectSafely {
                procedureEvent(scope, run, stepId, schedule, step, entity, provenance, evaluation.path.complete, procedureTitle)
            }
        }
    }

    private fun procedureEvent(
        scope: SchoolAccountScope,
        run: ProcedureRunSnapshot,
        stepId: String,
        schedule: ScheduledStep,
        step: ProcedureStep,
        entity: EntityRef,
        provenance: DataProvenance,
        pathComplete: Boolean,
        procedureTitle: String
    ): TimelineEvent {
        val duration = schedule.duration ?: step.estimatedMinutes?.takeIf { it > 0 }?.let { minutes ->
            Duration.ofMinutes(minutes.toLong())
        }
        val end = duration?.let { schedule.startAt.plus(it) }
        val timed = end != null
        val stepDigest = Digests.sha256Hex(stepId)
        val safeTitle = TimelineTextSafety.safeTimelineTitle(step.title, blankFallback = "流程步骤")
        return TimelineEvent(
            id = TimelineEventId("guide:procedure/" + stableRunDigest(run.packId, run.itemId) + "/" + stepDigest),
            scope = scope,
            kind = TimelineKind.PROCEDURE_STEP,
            title = safeTitle,
            start = schedule.startAt,
            end = end,
            timeSemantics = if (timed) TimelineTimeSemantics.TIMED else TimelineTimeSemantics.UNCERTAIN,
            zone = zone,
            // 校区中心不能用作到访窗口或计算行程的坐标，原始地点仍可在办事详情中查看。
            place = step.placeRef?.let { GuidePlaceRefs.parse(it, scope.schoolId, "流程步骤 placeRef") }
                ?.takeUnless { CampusGraphIds.typeOf(it) == CampusGraphEntityType.CAMPUS },
            source = SourceRef(entity, provenance),
            provenance = provenance,
            status = if (step.id in run.completedStepIds) EventStatus.DONE else EventStatus.SCHEDULED,
            busy = if (timed) BusyLevel.TENTATIVE else BusyLevel.FREE,
            revision = run.revision,
            links = listOf(entity),
            sourceMetadata = metadataWithLosslessTitle(
                linkedMapOf(
                    "packId" to run.packId,
                    "itemId" to run.itemId,
                    "stepId" to stepId,
                    "artifactSha256" to run.artifactSha256,
                    "pathComplete" to pathComplete.toString(),
                    GUIDE_PROCEDURE_TITLE_METADATA_KEY to procedureTitle
                ),
                rawTitle = step.title,
                safeTitle = safeTitle
            )
        )
    }

    private fun opportunityEvent(
        scope: SchoolAccountScope,
        progress: OpportunityProgressSnapshot,
        task: OpportunityTask? = null
    ): TimelineEvent? {
        if (progress.scope != scope) return null
        if (progress.applicationStatus == OpportunityApplicationStatus.REJECTED ||
            progress.applicationStatus == OpportunityApplicationStatus.WITHDRAWN ||
            progress.applicationStatus == OpportunityApplicationStatus.ARCHIVED
        ) {
            return null
        }
        val pack = compatiblePack(scope, progress.packId, progress.packVersion, progress.artifactSha256) ?: return null
        val item = pack.opportunityOrNull(progress.itemId) ?: return null
        val deadlineText = if (task != null) task.at?.toString() ?: return null else item.deadlineAt ?: return null
        val deadline = OffsetDateTime.parse(deadlineText).toInstant()
        val provenance = provenance(scope, pack, item.id)
        val entity = EntityRef(EntityType.OPPORTUNITY, stableEntityId("opportunity", progress.packId, progress.itemId), scope)
        val done = task?.completed ?: (progress.applicationStatus == OpportunityApplicationStatus.SUBMITTED ||
            progress.applicationStatus == OpportunityApplicationStatus.ACCEPTED)
        val suffix = if (task == null) "deadline" else "task/" + Digests.sha256Hex(task.id)
        // 自定义标题可能含凭证或申请编号，时间流只显示公开项目名，详情留在机会中心。
        val rawTitle = item.title + if (task == null) " 截止" else " · 个人提醒"
        val safeTitle = TimelineTextSafety.safeTimelineTitle(rawTitle, blankFallback = "机会截止")
        return TimelineEvent(
            id = TimelineEventId("guide:opportunity/" + stableRunDigest(progress.packId, progress.itemId) + "/" + suffix),
            scope = scope,
            kind = TimelineKind.OPPORTUNITY_MILESTONE,
            title = safeTitle,
            start = deadline,
            end = null,
            timeSemantics = TimelineTimeSemantics.DEADLINE,
            zone = zone,
            place = null,
            source = SourceRef(entity, provenance),
            provenance = provenance,
            status = if (done) EventStatus.DONE else EventStatus.SCHEDULED,
            busy = BusyLevel.FREE,
            revision = progress.revision,
            links = listOf(entity),
            sourceMetadata = metadataWithLosslessTitle(
                linkedMapOf(
                    "packId" to progress.packId,
                    "itemId" to progress.itemId,
                    "artifactSha256" to progress.artifactSha256,
                    "applicationStatus" to progress.applicationStatus.name,
                    (if (task == null) "deadlineAt" else "personalReminderAt") to deadlineText
                ),
                rawTitle = rawTitle,
                safeTitle = safeTitle
            )
        )
    }

    private fun metadataWithLosslessTitle(
        base: Map<String, String>,
        rawTitle: String,
        safeTitle: String
    ): Map<String, String> = buildMap {
        putAll(base)
        if (safeTitle != rawTitle) {
            TimelineTextSafety.encodeLosslessTextFields(this, listOf(GUIDE_TITLE_METADATA_KEY to rawTitle))
        }
    }

    /** 冻结旧进度；包缺失或升级时保留存档，仅移除该条目的时间流投影。 */
    private fun compatiblePack(
        scope: SchoolAccountScope,
        packId: String,
        version: String,
        artifactSha256: String
    ): GuidePackage? = guidePackages.firstOrNull {
        it.schoolId == scope.schoolId.value && it.packId == packId &&
            it.version == version && it.artifactSha256 == artifactSha256
    }

    /** 单个条目或时间字段损坏时，其余合法事件仍进入合并流。 */
    private inline fun <T> projectSafely(project: () -> T): T? = try {
        project()
    } catch (error: IllegalArgumentException) {
        null
    } catch (error: DateTimeException) {
        null
    } catch (error: ArithmeticException) {
        null
    }

    private fun provenance(scope: SchoolAccountScope, pack: GuidePackage, itemId: String): DataProvenance {
        val metadata = pack.metadataFor(itemId)
        return DataProvenance(
            providerId = "dis-datapack",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "core-guide",
            sourceRecordId = pack.packId + "/" + itemId,
            completeness = SnapshotCompleteness.COMPLETE,
            trust = metadata.verificationLevel,
            schemaVersion = 1,
            contentRevision = pack.version + "@" + pack.artifactSha256
        )
    }

    private fun stableRunDigest(packId: String, itemId: String): String = Digests.sha256Hex(packId, itemId)

    private fun stableEntityId(kind: String, packId: String, itemId: String): String =
        kind + "/" + stableRunDigest(packId, itemId)
}
