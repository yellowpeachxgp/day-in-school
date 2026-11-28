package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.plan.AuditReport
import cn.edu.haut.campus.core.plan.RequirementKind
import cn.edu.haut.campus.core.selection.ClassCapacity
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.ConflictReport
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.DraftEntry
import cn.edu.haut.campus.core.selection.SelectionAction
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.solver.FixedOccupancy
import cn.edu.haut.campus.core.solver.ScheduleSolution
import cn.edu.haut.campus.core.solver.SolveCompletion
import cn.edu.haut.campus.core.solver.SolveResult
import cn.edu.haut.campus.core.solver.SolverLocation
import cn.edu.haut.campus.core.solver.TeachingTimeGrid
import cn.edu.haut.campus.core.solver.TravelTimeMatrix
import cn.edu.haut.campus.core.timeline.TimelineEvent
import java.math.BigDecimal
import java.time.Instant

/** 选课沙盘约束编辑快照；默认值保持保守但不把容量未知改写成满员或有余量。 */
data class SandboxConstraints(
    val creditMinimum: BigDecimal = BigDecimal.ZERO,
    val creditMaximum: BigDecimal = BigDecimal("30"),
    val requiredOfferingIds: Set<String> = emptySet(),
    val mutuallyExclusiveOfferingGroups: List<Set<String>> = emptyList(),
    val excludeFullClasses: Boolean = true,
    val allowUnknownCapacity: Boolean = true,
    val excludeFirstSection: Boolean = false,
    val commuteBufferMinutes: Int = 10,
    val allowUnknownTravel: Boolean = false,
    val maxSectionsPerDay: Int = 8,
    val preferDegreeRequirements: Boolean = true,
    val maxSolutions: Int = 3
) {
    init {
        require(creditMinimum.signum() >= 0 && creditMaximum.signum() >= 0) { "学分范围不能为负" }
        require(creditMinimum <= creditMaximum) { "学分下限不能高于上限" }
        require(requiredOfferingIds.all { it.isNotBlank() }) { "必选课程 ID 不能为空" }
        require(mutuallyExclusiveOfferingGroups.all { group -> group.size >= 2 && group.all { it.isNotBlank() } }) {
            "互斥组至少包含两个非空课程 ID"
        }
        require(commuteBufferMinutes in 0..240) { "通勤缓冲分钟数超出范围" }
        require(maxSectionsPerDay in 1..ClassSlot.MAX_SECTION) { "每日节次阈值无效" }
        require(maxSolutions in 1..5) { "方案数量必须在 1..5 之间" }
    }
}

/** 原始教室文本到结构化地点的解析端口；无法确认楼栋/校区时必须返回未知，不得猜测。 */
fun interface SandboxLocationResolver {
    fun resolve(rawLocation: String?): SolverLocation?

    companion object {
        val RAW_ROOM_ONLY: SandboxLocationResolver = SandboxLocationResolver { raw ->
            raw?.takeIf { it.isNotBlank() }?.let { SolverLocation(room = it.trim()) }
        }
    }
}

/** 求解输入：课程目录、选课草稿、培养方案审计缺口、固定占用与显式教学周网格。 */
data class CourseSandboxInput(
    val scope: SchoolAccountScope,
    val termId: String,
    val offerings: List<CourseOffering>,
    val draft: SelectionDraft,
    val auditReport: AuditReport?,
    val timeGrid: TeachingTimeGrid,
    val travel: TravelTimeMatrix,
    val constraints: SandboxConstraints = SandboxConstraints(),
    val locationResolver: SandboxLocationResolver = SandboxLocationResolver.RAW_ROOM_ONLY,
    val fixedOccupancy: List<FixedOccupancy> = emptyList(),
    val fixedEvents: List<TimelineEvent> = emptyList()
) {
    init {
        require(termId.isNotBlank()) { "选课沙盘必须绑定学期" }
        require(draft.scope.termId == termId) { "选课草稿学期与沙盘输入不一致" }
        require(draft.scope.schoolId == scope.schoolId) { "选课草稿学校与沙盘 scope 不一致" }
        require(draft.scope.accountId == scope.accountId) { "选课草稿账号与沙盘 scope 不一致" }
        require(offerings.map { it.id }.distinct().size == offerings.size) { "课程 offering ID 不能重复" }
        require(offerings.all { it.termId == termId }) { "课程目录学期与沙盘输入不一致" }
    }
}

/** 一个 offering 能补上的培养方案缺口；只按课程代码或名称精确匹配，不做模糊猜测。 */
data class RequirementGapMatch(
    val groupId: String,
    val groupTitle: String,
    val kind: RequirementKind,
    val missingCredits: BigDecimal,
    val pendingCourseName: String,
    val matchedByCode: Boolean
)

data class OfferingRequirementMatch(
    val offeringId: String,
    val courseName: String,
    val gaps: List<RequirementGapMatch>
) {
    val helpsGraduationRequirement: Boolean get() = gaps.isNotEmpty()
}

/** 已选教学班对培养方案缺口的解释；学分只是本地估算，不代表学校认定。 */
data class SelectionRequirementCoverage(
    val offeringId: String,
    val teachingClassId: String,
    val courseName: String,
    val groupId: String,
    val groupTitle: String,
    val kind: RequirementKind,
    val estimatedCredits: BigDecimal,
    val matchedByCode: Boolean
)

/** 方案对比指标；时间类指标按显式教学周网格展开，未知周次与未知通勤不隐藏。 */
data class ScenarioMetrics(
    val totalCredits: BigDecimal,
    val early8Count: Int,
    val gapMinutes: Long,
    val travelMinutes: Long,
    val unknownTravelPairs: Int,
    val maxDailySections: Int,
    val overloadedDayCount: Int,
    val unknownCapacityClassCount: Int,
    val unknownWeeksClassCount: Int,
    val coveredRequirementCount: Int,
    val estimatedCoveredCredits: BigDecimal
)

enum class CourseSandboxScenarioStatus(val label: String) {
    FEASIBLE("可行"),
    INFEASIBLE("不可行")
}

/** 已保存方案中的一个教学班选择；它只是选课草稿内容，不表示已向教务提交。 */
data class CourseSandboxScenarioSelection(
    val offeringId: String,
    val teachingClassId: String,
    val courseName: String,
    val credits: BigDecimal,
    val slots: List<ClassSlot>,
    val capacity: ClassCapacity = ClassCapacity.Unknown,
    val requirementGaps: List<RequirementGapMatch> = emptyList()
)

/** 多方案比较中保存的一份候选方案；导出只能还原为本地 :core:selection 草稿。 */
data class CourseSandboxScenario(
    val id: String,
    val name: String,
    val scope: SchoolAccountScope,
    val termId: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val status: CourseSandboxScenarioStatus,
    val selections: List<CourseSandboxScenarioSelection>,
    val metrics: ScenarioMetrics?,
    val requirementCoverages: List<SelectionRequirementCoverage>,
    val warnings: List<String> = emptyList(),
    val conflictCoreLabels: List<String> = emptyList(),
    val relaxationHints: List<String> = emptyList(),
    val completion: SolveCompletion? = null,
    val solutionSignature: String? = null,
    val constraints: SandboxConstraints = SandboxConstraints(),
    val sourceDraftRevision: Long = 0L
) {
    init {
        require(id.isNotBlank() && name.isNotBlank()) { "方案 ID 与名称不能为空" }
        require(termId.isNotBlank()) { "方案必须绑定学期" }
        require(!updatedAt.isBefore(createdAt)) { "方案更新时间早于创建时间" }
        require(selections.map { it.offeringId }.distinct().size == selections.size) { "方案中同一课程只能出现一次" }
    }

    /** 导出为本地草稿；调用方仍需用户确认，绝不触发教务提交。 */
    fun exportDraft(revision: Long = 0L): SelectionDraft {
        val entries = selections.map { selection ->
            DraftEntry(
                offeringId = selection.offeringId,
                courseName = selection.courseName,
                teachingClassId = selection.teachingClassId,
                action = SelectionAction.ENROLL,
                slots = selection.slots
            )
        }
        return SelectionDraft(
            scope = cn.edu.haut.campus.core.selection.SelectionScope(scope.schoolId, scope.accountId, termId),
            revision = revision,
            entries = entries
        )
    }
}

/** 求解器不可行解释的用户级投影；只含约束标签与放松建议，不泄露内部搜索节点。 */
data class SandboxInfeasibleExplanation(
    val conflictCoreLabels: List<String>,
    val relaxationHints: List<String>,
    val explanationStatusLabel: String,
    val draftConflictSummaries: List<String>
)

data class GeneratedCoursePlan(
    val solution: ScheduleSolution,
    val completion: SolveCompletion,
    val metrics: ScenarioMetrics,
    val requirementCoverages: List<SelectionRequirementCoverage>
)

/** 一次沙盘求解的完整领域输出。 */
data class CourseSandboxEvaluation(
    val solveResult: SolveResult,
    val requirementMatches: List<OfferingRequirementMatch>,
    val generatedPlans: List<GeneratedCoursePlan>,
    val draftConflictReports: List<ConflictReport>,
    val unresolvedDraftEntries: List<DraftEntry>,
    val infeasibleExplanation: SandboxInfeasibleExplanation?
)
