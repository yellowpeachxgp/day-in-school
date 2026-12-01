# UCR-002：收件箱候选原文 Span 透传（N-06）

- **编号**：UCR-002
- **关联卡片**：N-06（收件箱：原文与抽取结果对照高亮、逐字段修正、补充日期交互）
- **依据规范**：`docs/roadmap/MASTER_PLAN.md` §6.4、§10.2、§15；`docs/roadmap/AGENT_TASK_CARDS.md` 阶段 N
- **提出背景**：阶段 N Wave A 审计发现，`:core:inbox` 与 `:core:inbox-android` 已经完整生成、持久化并解码了 `ProposedAction.sourceSpans: List<TextSpan>`（`InboxProposalView.sourceSpans`），但 `feature/inbox` 的 `InboxViewModel.toUiModel()` 未将该字段透传到 `InboxProposalUiModel`。这导致 N-06 纯 UI 层无法根据字符区间在原文中对照高亮对应抽取片段。
- **审阅与合入要求**：遵循 `MASTER_PLAN.md` §15，由专门「状态层修订」子代理（`xhigh`）实施，需 **2 位独立审阅者**交叉审阅，且须待阶段 S 第三轮终验签收后方可合入 `main`。

## 1. 变更原因

1. `MASTER_PLAN.md` §6.4 明确要求 `ProposedAction` 携带 `sourceSpans: List<TextSpan>`，用于原文高亮回溯，帮助用户对照通知原文核验抽取字段。
2. `RoomInboxStore.decodeProposal()` 已将持久化的 `sourceSpansJson` 解码为 `InboxProposalView.sourceSpans: List<TextSpan>`，仅缺从 `InboxViewModel.toUiModel()` 到 `InboxProposalUiModel` 的最后一段透传。
3. 按 §15 分工，neon 不直接修改 `UiState` 或 `ViewModel`，必须由本 UCR 以纯增量方式补齐。

## 2. 涉及文件与字段变更

### 2.1 `feature/inbox/src/main/kotlin/cn/edu/haut/campus/feature/inbox/state/InboxUiState.kt`

- **`InboxProposalUiModel`**（参数列表末尾纯增量追加）：
  - `val sourceSpans: List<TextSpan> = emptyList()`
  - 直接复用 `:core:inbox` 既有权威类型 `cn.edu.haut.campus.core.inbox.TextSpan`（含 `startOffset`、`endOffset`、`lineIndex`、`pageIndex`），绝不另造等价类型。

### 2.2 `feature/inbox/src/main/kotlin/cn/edu/haut/campus/feature/inbox/InboxViewModel.kt`

- `toUiModel(view: InboxProposalView, editValues: Map<String, String>)` 委托同文件 `internal suspend fun toInboxProposalUiModel(...)`，在构建 `InboxProposalUiModel` 时直接透传 `sourceSpans = view.sourceSpans`。
- 透传覆盖全部候选状态：
  - `PENDING` 且预览成功（含逐字段修正后重新预览，`InboxActionEditor.applyEdits` 保持 `sourceSpans` 不变）；
  - `PENDING` 且预览因修正值非法/数据变化而失败（此时 `confirmation == null`，仍保留 `sourceSpans` 便于对照原文纠错）；
  - `APPLIED` / `IGNORED` 终态候选（此时不触发预览，仍保留 `sourceSpans` 便于回溯对照）。
- `InboxViewModel` 既有账号授权、擦除撤权屏障（`Access` / `withCurrentSession` / `stateForDisplay` / `canReadOriginal`）及逐字段修正、重解析、确认应用链路零改动。

## 3. 向后兼容性

- **默认值兼容**：`sourceSpans: List<TextSpan> = emptyList()` 追加于 `InboxProposalUiModel` 参数末尾，所有既有构造调用、`InboxPreviewFixtures` 11 态矩阵与详情 fixtures、以及既有 `InboxScreenScreenshotTest`（Roborazzi 截图基线）均零改动兼容。
- **类型复用合规**：使用 `:core:inbox` 的 `TextSpan`（`:feature:inbox` 既已通过 `api(project(":core:inbox"))` 暴露），无新增 Gradle 依赖，不另造等价类型。
- **红线边界**：未修改 `feature/inbox/src/main/kotlin/.../ui/**`、`core/**`、`contracts/**`、Room 数据库或云端代码。

## 4. 测试证明

- 新增单测：`feature/inbox/src/test/kotlin/cn/edu/haut/campus/feature/inbox/InboxProposalSourceSpansTest.kt`
  - 覆盖：`InboxProposalUiModel` 省略 `sourceSpans` 时的默认值 `emptyList()` 向后兼容；
  - 覆盖：`toInboxProposalUiModel` 透传多个 `TextSpan`（含 `startOffset`、`endOffset`、`lineIndex`、`pageIndex`）；
  - 覆盖：`view.sourceSpans` 为空列表时的空态透传；
  - 覆盖：`PENDING` 预览失败（`IllegalArgumentException` / 一般异常）及 `APPLIED` / `IGNORED` 终态下持续保留 `sourceSpans`；
  - 覆盖：真实 `InboxViewModel` + `InboxRuntime` + Room 端到端链路（摄取通知 → 打开详情 → 验证 `detail.proposals.single().sourceSpans` 与 Room 持久化一致且切片命中 `detail.extractedText` → 逐字段修正后再预览仍完整保留 `sourceSpans`）。
- 既有单测：`SharedContentAccessTest`、`UnlinkedInboxPdfTest` 以及 `:app` 的 `InboxShareColdStartTest` / `InboxScreenScreenshotTest` 全部原样通过。
- 开发机门禁（在 `<devbox>` 上通过 `$CIS_CAMPUS_ROOT/bin/cis-gate` 执行）：
  - `quick :feature:automation :feature:inbox`
  - `android`
  - `secrets`
