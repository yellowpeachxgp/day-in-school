package cn.edu.haut.campus.feature.selectionsandbox.state

import androidx.compose.runtime.Immutable

/** 阶段 S 统一 11 态矩阵。 */
enum class CourseSandboxStatus {
    LOADING,
    EMPTY,
    CONTENT,
    PARTIAL,
    STALE,
    ERROR_RETRYABLE,
    ERROR_TERMINAL,
    NEEDS_PERMISSION,
    NEEDS_LOGIN,
    OFFLINE,
    UNSUPPORTED
}

@Immutable
data class SandboxConstraintUi(
    val creditMinimumInput: String = "0",
    val creditMaximumInput: String = "30",
    val excludeFullClasses: Boolean = true,
    val allowUnknownCapacity: Boolean = true,
    val excludeFirstSection: Boolean = false,
    val allowUnknownTravel: Boolean = false,
    val maxSectionsPerDay: Int = 8,
    val preferDegreeRequirements: Boolean = true,
    val maxSolutions: Int = 3,
    val required: Set<String> = emptySet(),
    val manualFull: Set<Pair<String, String>> = emptySet(),
    val keepFridayAfternoonFree: Boolean = false,
    val preferLunchBreak: Boolean = false,
    val useDraft: Boolean = true,
    val commuteBufferMinutes: Int = 10,
    val mutuallyExclusiveOfferingGroups: List<Set<String>> = emptyList()
)

@Immutable
data class GeneratedPlanUi(
    val index: Int,
    val title: String,
    val selectionCount: Int,
    val creditsLabel: String,
    val early8Label: String,
    val gapLabel: String,
    val travelLabel: String,
    val dailyLoadLabel: String,
    val requirementLabel: String,
    val costLabel: String,
    val warnings: List<String>,
    val coverages: List<String>,
    val selections: List<String>
)

@Immutable
data class SavedScenarioUi(
    val id: String,
    val title: String,
    val statusLabel: String,
    val selectionCount: Int,
    val creditsLabel: String,
    val early8Label: String,
    val gapLabel: String,
    val travelLabel: String,
    val dailyLoadLabel: String,
    val requirementLabel: String,
    val updatedLabel: String,
    /** 数据质量计数（学分/容量/周次未知教学班数）；对比与列表都显式展示，不藏在成本里。 */
    val unknownLabel: String,
    val selectedForCompare: Boolean,
    val checklist: String? = null,
    val courses: List<String> = emptyList()
)

@Immutable
data class LocalCandidatesUi(
    val text: String,
    val appliedText: String,
    val teachingClassCount: Int = 0,
    val error: String? = null
) {
    val hasChanges: Boolean get() = text != appliedText
}

/** 选课沙盘不可变渲染快照；UI 不接触 solver、draft store 或 vault 类型。 */
@Immutable
data class CourseSandboxUiState(
    val status: CourseSandboxStatus = CourseSandboxStatus.LOADING,
    val termLabel: String = "",
    val constraints: SandboxConstraintUi = SandboxConstraintUi(),
    val draftEntryCount: Int = 0,
    val degreeGapCount: Int? = null,
    val requirementMatchCount: Int = 0,
    val generatedPlans: List<GeneratedPlanUi> = emptyList(),
    val savedScenarios: List<SavedScenarioUi> = emptyList(),
    val compareScenarioIds: Set<String> = emptySet(),
    val draftConflictMessages: List<String> = emptyList(),
    val unresolvedDraftMessages: List<String> = emptyList(),
    val droppedDraftMessages: List<String> = emptyList(),
    val infeasibleStatusLabel: String? = null,
    val conflictCoreLabels: List<String> = emptyList(),
    val relaxationHints: List<String> = emptyList(),
    /** 求解结果为空时的诚实声明（已证明无非空方案 / 预算内未知）；非空或不可行时为 null。 */
    val emptyOutcomeLabel: String? = null,
    val working: Boolean = false,
    val errorMessage: String? = null,
    val notice: String? = null,
    // 初始状态在异步读取开始前就能被观察到。只有正式输入和目录一起发布后才允许求解。
    val catalogAvailable: Boolean = false,
    val canSolve: Boolean = false,
    val localCandidates: LocalCandidatesUi? = null,
    val candidateConflictMessages: List<String> = emptyList(),
    val catalog: PlanningCatalogUi? = null
) {
    // 待保存的导入、已应用的候选和求解无解都有各自的提示，只有目录确实为空时才引导录入。
    val showEmptyCatalog: Boolean
        get() = status == CourseSandboxStatus.EMPTY && !canSolve &&
            (localCandidates == null || (localCandidates.teachingClassCount == 0 && !localCandidates.hasChanges))

    val comparisonScenarios: List<SavedScenarioUi> get() = savedScenarios.filter { it.id in compareScenarioIds }
}
