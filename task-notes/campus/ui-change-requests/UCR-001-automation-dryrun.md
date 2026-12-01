# UCR-001：自动化试运行结构化结果透传（N-05）

- **编号**：UCR-001
- **关联卡片**：N-05（自动化：可视化规则编辑器、模板库、试运行结果、运行记录）
- **依据规范**：`docs/roadmap/MASTER_PLAN.md` §6.3、§10.2、§15；`docs/roadmap/AGENT_TASK_CARDS.md` 阶段 N
- **提出背景**：阶段 N Wave A 审计发现，`feature/automation` 的 `AutomationViewModel.dryRunDraft()` 虽然调用了 `runtime.dryRun(draft.toRule(runtime.scope))` 并拿到了完整的 `AutomationRun`，但只把 `run.status` 与 `run.statusReason` 拼接成单行 `message`，丢弃了 `evaluations`（条件评估结果、确定性 `Certainty`、失败原因与证据 `Evidence`）和 `outcomes`（动作预览状态 `ActionOutcomeStatus` 与风险分级 `ActionRisk`）。这导致 N-05 纯 UI 层无法完整呈现「试运行结果」的结构化依据与预览明细。
- **审阅与合入要求**：遵循 `MASTER_PLAN.md` §15，由专门「状态层修订」子代理（`xhigh`）实施，需 **2 位独立审阅者**交叉审阅，且须待阶段 S 第三轮终验签收后方可合入 `main`。

## 1. 变更原因

1. `MASTER_PLAN.md` §6.3 明确规定 `AutomationEngine.dryRun(rule, at)` 返回完整的 `AutomationRun`，用于「预览将如何执行」，并要求 `certainty == UNKNOWN` 的条件视为不通过且展示原因与证据。
2. `AGENT_TASK_CARDS.md` 中 N-05 要求在自动化编辑器内展示结构化试运行结果。按 §15 分工，neon 不可直接修改 `UiState` 或 `ViewModel`，必须由本 UCR 以纯增量方式补齐状态层契约。

## 2. 涉及文件与字段变更

### 2.1 `feature/automation/src/main/kotlin/cn/edu/haut/campus/feature/automation/state/AutomationUiState.kt`

- **`AutomationUiState`**（参数列表末尾纯增量追加）：
  - `val latestDryRun: AutomationRun? = null`
  - 直接复用 `:core:automation` 既有权威模型 `cn.edu.haut.campus.core.automation.AutomationRun`（与既有 `runs: List<AutomationRun>` 同源，绝不另造等价类型）。
  - 完整承载试运行所需的 `runId`、`ruleId`、`firedAt`、`evaluations: List<ConditionResult>`（含 `passed`、`effectivePassed`、`certainty`、`reason`、`evidence`）、`outcomes: List<ActionOutcome>`（含 `actionType`、`risk`、`status`、`detail`、`evidence`）、`status`、`dryRun`、`statusReason`、`startedAt`、`finishedAt`。
- **`AutomationUiAction`**（纯增量追加）：
  - `data object ClearDryRun : AutomationUiAction`
  - 供 N-05 UI 在不干扰顶部提示横幅（`ClearMessage`）的前提下，显式收起或清空试运行结果面板。

### 2.2 `feature/automation/src/main/kotlin/cn/edu/haut/campus/feature/automation/AutomationViewModel.kt`

- 写入与清理生命周期：
  - **写入**：`dryRunDraft()` 成功后将 `runtime.dryRun(...)` 返回的 `AutomationRun` 写入 `latestDryRun = run`，同时**保持原有 `message` 字符串格式与 `error = null` 完全不变**。
  - **清理为 `null`（并取消在途试运行协程、递增 revision 防止迟到结果回写）**：
    1. `NewRule`（新建规则草稿）
    2. `UseTemplate`（成功载入模板草稿）
    3. `EditRule`（切换编辑已有规则）
    4. `UpdateDraft`（编辑当前草稿任意字段，防止陈旧试运行结果误导）
    5. `BackToList` / `OpenRuns`（离开编辑器）；`Back` 同步防御性取消在途试运行
    6. `SaveDraft`（校验失败，或保存挂起前后及切回列表/保存失败前均再次取消在途试运行，杜绝保存期间并发 `DryRunDraft` 迟到回写 `latestDryRun` 或覆写保存成功/失败提示）
    7. `DryRunDraft`（草稿校验失败、启动新一轮试运行前清旧结果、或执行异常失败）
    8. `ClearDryRun`（显式清除试运行结果）
    9. `DeleteRule`（命中当前草稿、在途试运行 `dryRunRuleId` 或当前 `latestDryRun.ruleId` 时，在删除前后同步取消在途试运行并清理 `latestDryRun`）
  - **`ClearMessage` 行为保持不变**：仅清空 `message` 和 `error`，不误删用户正在查看的结构化试运行结果面板。
- 可测性边界：新增包内 `internal interface AutomationRuntimeGateway` 与 `internal constructor`，公开主路径 `constructor(runtime: AutomationRuntime)` 与 `AutomationViewModel.factory(runtime)` 签名与行为 100% 不变。

## 3. 向后兼容性

- **默认值兼容**：`latestDryRun: AutomationRun? = null` 追加于 `AutomationUiState` 参数末尾，既有命名参数与位置参数构造调用方、`AutomationPreviewFixtures` 11 态矩阵均零改动即可编译且语义不变。
- **既有行为兼容**：`dryRunDraft()` 产生的 `message`（`"试运行：" + run.status + ...`）与 `error`（`"试运行失败：..."`）文案、规则校验与保存流程、既有单测断言 100% 保持不变。
- **红线边界**：未修改 `feature/automation/src/main/kotlin/.../ui/**`、`core/**`、`contracts/**`、Room 数据库或云端代码。

## 4. 测试证明

- 新增单测：`feature/automation/src/test/kotlin/cn/edu/haut/campus/feature/automation/AutomationViewModelDryRunTest.kt`
  - 覆盖：默认值 `latestDryRun == null` 向后兼容；
  - 覆盖：`DryRunDraft` 成功写入完整 `evaluations`（含 `Certainty.UNKNOWN` 不通过原因与 `Evidence`）、`outcomes` 与原有 `message`；
  - 覆盖：草稿校验失败与运行期异常时清空 `latestDryRun` 并保留原有错误语义；
  - 覆盖：`UpdateDraft` / `NewRule` / `UseTemplate` / `EditRule` / `BackToList` / `OpenRuns` / `SaveDraft` / `ClearDryRun` / `DeleteRule` 清理 `latestDryRun`；
  - 覆盖：`ClearMessage` 仅清理横幅文案，保留有效 `latestDryRun`；
  - 覆盖：重叠并发竞态与 `NonCancellable` 迟到返回保护（草稿编辑、两次 `DryRunDraft` 重叠连点、`SaveDraft` 挂起期间并发 `DryRunDraft`、`DeleteRule` 期间并发/在途 `DryRunDraft`、`Back` 防御性取消及迟到异常均不得回写 `latestDryRun`、污染 `mode` 或覆写 `message`/`error`）。
- 既有单测：`AutomationEditorDraftTest` 全部原样通过。
- 开发机门禁（在 `<devbox>` 上通过 `$CIS_CAMPUS_ROOT/bin/cis-gate` 执行）：
  - `quick :feature:automation :feature:inbox`
  - `android`
  - `secrets`
