# 决策记录（DECISIONS）

> 每条记录包含编号、结论、日期和依据。D1–D16 是 MASTER_PLAN §0.5 的初始用户决策，日期均为 2026-11-26，权威表述以 `docs/roadmap/MASTER_PLAN.md` §0.5 为准。

## D1–D16 初始用户决策

| 编号 | 决策 | 落地要求 |
|---|---|---|
| D1 | **不与学校合作** | 学校数据只来自公开资料和用户本人账号的只读访问。#38 #41 的数据包由维护者从公开页面整理，每条带 `sources` 和 `verifiedAt`，代理产出的数据一律标 `UNVERIFIED`，等人工核对。选课提交、自动写入等需要校方授权的能力继续默认关闭，**不追求官方授权**。§11 第 1 条作废 |
| D2 | **论坛（#45）和私信（#9）只留接口，不做** | 云端：`boards / posts / replies / reports / moderation / media` 端点全部写进 OpenAPI，标注 `x-dis-status: reserved`，实现统一返回 `501` 和错误码 `FEATURE_NOT_ENABLED`；**不建表、不写业务逻辑**。Android：`:core:community` 中定义 `CommunityForumPort`，只提供 `DisabledForumPort` 实现，开关 `community.forum` 默认关闭，没有任何 UI 入口。插件槽 `community.boards` 只登记为保留。G6 保留为将来开启的前置条件 |
| D3 | **AI 功能用户自带 Key（BYOK）** | 新增 `AiProviderPort`（OpenAI 兼容的 chat 与 vision 接口，见 §6.8），用户填写 baseUrl、model、key。Key 用 Keystore AES-GCM 加密，按 Profile 隔离，不进备份、日志和诊断信息；云端不代理、不存储。默认关闭；每次发送前可预览发送内容；只允许 HTTPS。现有 Parcel AI Key 的存储方式能复用就复用 |
| D4 | **两阶段执行：先 swe-2.1，再 neon** | 阶段 S：swe-2.1 完成全部 `[S]` 卡和可用的骨架 UI（M3 默认组件，状态矩阵完整，不做视觉打磨），并通过阶段 S 终验（§14）。阶段 N：之后才由 neon 执行全部 `[N]` 卡（§15）。两个阶段不重叠 |
| D5 | **全程在开发机上构建和测试** | 编译、测试、Lint、截图、模拟器、容器全部在开发机上进行。本机 Mac（16GB）只保留代理会话、只含源码的 worktree，以及 `ssh / git / gh` 这类轻量命令（§12.2） |
| D6 | **与企业项目共用开发机，互不干扰** | 校园项目的资源统一用 `cis-` 前缀，目录集中在 `<campus-root>/`。不得触碰 `xpeach-stg-*`、`ent-*`、`swe2-*` 容器，企业项目的 runner、企业项目 repos/worktrees（路径去标识化）和企业 CI 目录（路径去标识化）。严禁任何全局 `docker ... prune` |
| D7 | **全程 10 个子代理并发** | 槽 1–8 通用，槽 9 集成列车，槽 10 阶段联调验收（§12.4） |
| D8 | **合并方式** | `main` 是唯一集成分支。只用 merge commit；禁止 squash、rebase、force push、改写历史；按合并列车合入（§12.5） |
| D9 | **交叉审阅** | 每个 PR 至少 1 个没参与它的审阅者；Room 迁移、擦除链路、凭据与 Key 存储、契约、自动化动作风险等级、备份格式类 PR 需要 2 个独立审阅者 |
| D10 | **推理强度分级** | 简单任务用 `high`，其余一律 `xhigh`；封闭清单见 §12.7 |
| D11 | **CI 继续用 GitHub 托管 runner** | 两个仓库都是**公开仓库**，托管 runner 免费。**禁止给公开仓库注册开发机自托管 runner**：任何人提交的 fork PR 都可能在开发机上执行代码。开发机现场门禁是第一道关，托管 CI 作为合并记录 |
| D12 | **发布边界** | 不推 `v*` 标签（会触发 `android-release.yml` 正式发版）、不建 GitHub Release、不部署云端生产机、不碰正式签名密钥 |
| D13 | **公开的 GitHub 操作要用户确认** | issue 的回复、关闭、加标签，先把草稿写进 `task-notes/campus/issue-replies.md`，用户确认后再由主代理执行。PR 正常创建，不在此列 |
| D14 | **编号统一分配** | Room 版本号（从 v11 起）、云端 SQL 迁移编号（从 `0005` 起）由主代理分配（初始分配见 §13），带迁移的 PR 严格按编号顺序合入 |
| D15 | **契约的唯一权威是 `cloud-in-school/contracts/`** | Android 仓库的 `contracts/` 是同步副本。目前两份已经漂移（`openapi/cloud-v1.yaml`、`endpoints/endpoint-inventory.yaml` 不同），由 INF-02 收敛，并在两仓 CI 中加一致性检查。契约同一时间只由契约线（CT 系列）修改 |
| D16 | **开发机地址和账号不进公开仓库** | 仓库里的 `DEVBOX.md` 和脚本一律用 `<devbox>` 或环境变量 `CIS_DEVBOX`；真实地址只出现在本机启动提示词里。任何密码、Token、Key 都不写进仓库、PR、Issue、任务板、日志和子代理汇总 |

## 用户指示

| 编号 | 日期 | 结论 | 依据 | 状态 |
|---|---|---|---|---|
| USER-2026-11-27-I43 | 2026-11-27 | 用户指示按 issue #43 插件 SDK 核查报告调整 W6 路线：后续相关卡引用 `task-notes/campus/research/I43.md`；扩充 INF-02；新增 W6-HOTFIX 与 W6-00；W6-01 拆成 W6-01a 插件安全底座和 W6-01b 开发者工具；W6-02/W6-05 按报告阶段2与 AC-31…AC-36 调整；SQL 0011 分配给 W6-01a，Room v19 预留；同步验收矩阵与 #43 issue 回复草稿 | 用户高优先级指示与 `task-notes/campus/research/I43.md` | 已记录，待合入 |

## 自主决策

| 编号 | 日期 | 结论 | 依据 | 状态 |
|---|---|---|---|---|
| AUTO-001 | 2026-11-26 | bootstrap 期间 INF-00/INF-01 与文档卡无法等待 cis-gate，可用静态自检先开 PR，后续仍须补现场门禁；自主决策，待用户复核 | INF-00 尚未使 cis-gate 可用；INF-01 属于治理与文档基线，若不先行入库会阻塞全部任务卡引用 | 待用户复核 |
| AUTO-002 | 2026-11-26 | INF-01 不再持有 issue-replies.md，W0-09 作为该文件唯一 owner；自主决策，待用户复核 | 主代理冲突裁决：W0-09 已在 PR#47 中新增 substantive task-notes/campus/issue-replies.md，为避免 add/add 冲突并保持文件锁清晰 | 待用户复核 |
| AUTO-003 | 2026-11-26 | 公开仓库不保存真实开发机账号/路径；统一用 `<devbox-user>`/`<campus-root>`/`$CIS_CAMPUS_ROOT`；本公开 roadmap 副本按 D16 去标识化；自主决策，待用户复核 | 主代理高优先级隐私裁决：D16 与正文冲突时以 D16 为准，即使 roadmap 入库副本不能逐字包含真实账号/路径 | 待用户复核 |
| AUTO-004 | 2026-11-26 | 为降低未合并公开分支中开发机账号/路径字面量的可见性，已删除两仓旧 INF-01 远端分支；但删除分支不等于彻底消除公开 diff，两个自动关闭 PR 的 diff 仍可能公开可读；该残留属于低敏感账号/路径元数据，列入用户复核；自主决策，待用户复核 | 主代理隐私补救说明：旧远端分支和开发机裸库 ref 已删除，两个自动关闭 PR 不更新不重开；可见性降低不得宣称完全清除 | 待用户复核 |
| AUTO-005 | 2026-11-26 | INF-00/INF-01 两卡曾因旧分支历史含开发机账号/路径字面量而采用干净分支重建；干净分支压缩为最少逻辑提交属于隐私补救例外，但后续复核发现 INF-01 首个 clean 分支历史仍含拼接编码的 devbox account，不能宣称完全无污染；最终处置见 AUTO-008，公开 diff 残留列入用户复核 | 主代理补充裁决：隐私更保守优先于细化提交原则；不得宣称公开 diff 已完全清除 | 待用户复核 |
| AUTO-006 | 2026-11-26 | cloud 当前无依赖且无 lockfile 时，cis-gate cloud 跳过安装步骤；一旦 package.json 出现 dependencies/devDependencies 而无 lockfile 则失败；自主决策，待用户复核 | cloud-in-school 当前 package.json 无 dependencies/devDependencies 且无 lockfile；npm ci EUSAGE 与项目无依赖现实冲突，需区分无依赖跳过安装与缺 lockfile 失败 | 待用户复核 |
| AUTO-007 | 2026-11-26 | 本机 Mac worktree 路径（/Volumes/...）不是开发机地址/账号，也不是 D16 秘密；roadmap 和 AGENTS 可保留，scanner 不应把它当违规；自主决策，待用户复核 | 主代理澄清裁决：避免过度去标识化破坏计划可执行性 | 待用户复核 |
| AUTO-008 | 2026-11-26 | 因首个 clean 分支历史仍含拼接编码的 devbox account，INF-01 需二次干净重建；隐私补救例外，待用户复核 | 主代理隐私裁决：首个 feat/cis-inf-01-governance-clean 提交不得进入 main 历史；最终从最新 origin/main 建 feat/cis-inf-01-governance-clean2，这不是 force push，也不改写 main | 待用户复核 |
| AUTO-009 | 2026-11-26 | acceptance 工具第一/第二版因含拼接编码的 devbox 敏感字面量，PR#48/#56 均不合并；最终以 acc/cis-stage-0-skeleton-clean2 二次干净重建，隐私补救例外，待用户复核 | 主代理隐私裁决：acceptance 骨架与 INF-01 同样不得把拼接编码的敏感字面量带入 main 历史 | 待用户复核 |
| AUTO-010 | 2026-11-27 | INF-00 属 secrets scanner 自举前置且两仓契约漂移已由 INF-02 专卡处理；train/cis-001 的 secrets exit3 与 contracts exit1 不视为 INF-00 内容失败。INF-00 可基于人工/审阅脱敏证据、android-full/cloud 全绿、两独立审阅与阶段验收先合入；INF-01/INF-02 合入后必须在 main 重跑 secrets/contracts。自主决策，待用户复核 | 主代理自举与依赖裁决：secrets/contracts 工具链尚未合入 main 时不能把固有 bootstrap 缺口记为 INF-00 内容失败；后续 main 重跑作为强制补偿门禁 | 待用户复核 |
| AUTO-011 | 2026-11-27 | W0-07 独占既有 build.gradle.kts/gradle/**；W1/W4 新纯 JVM 模块在并行期只允许新增本模块 build.gradle.kts 并在 settings.gradle.kts 末尾追加注册，不得修改 root 或既有构建文件。此为例行解释而非放松热点规则，冲突由列车处理；自主决策，待用户复核 | 主代理热点文件解释：限制并行期 Gradle 冲突面，同时不改变 W0-07 对既有构建文件的独占；列车负责相邻追加行冲突合并 | 待用户复核 |
| AUTO-012 | 2026-11-27 | W0-08 不改 contracts/；97 个 core endpoint 做 OpenAPI/inventory/runtime 三方 100% 双向，12 个预存 moments extension 只做显式 extension inventory 与 exact 自检，契约化缺口由 INF-02/契约线关闭；自主决策，待用户复核 | 主代理契约边界裁决：W0-08 专注路由拆分与既有 core endpoint 对齐，不越权修改契约权威；extension 缺口必须由契约线关闭 | 待用户复核 |
| AUTO-013 | 2026-11-27 | W0-08 因拆分 `app.mjs` 必然改变整文件 hash，授权最小扩大到 `tools/contract-ci/generate-reservation-fixtures.mjs` 与 `tests/fixtures/reservation-*.json`；优先改语义指纹，不得改 `contracts/`；自主决策，待用户复核 | 主代理行为不变证据裁决：纯搬移后整文件 hash 必然变化，语义指纹比文件 hash 更能证明 handler 等价；范围不得再扩大 | 待用户复核 |
| AUTO-014 | 2026-11-27 | W0-02 可对 `CampusRepository.kt` 做 3 行配置接缝、对 `core/model/src/main/kotlin/cn/edu/haut/campus/core/model/ReminderModels.kt` 做 1 行 `liveProgressRefreshMinutes` 配置字段、对 `core/reminder/build.gradle.kts` 做最小测试依赖改动；不得扩大；自主决策，待用户复核 | 主代理最小接缝裁决：实况进度需要读取刷新频率配置并补测试依赖，三处均为必要最小接缝，但不得演变成 Repository、模型或构建文件宽泛改动 | 待用户复核 |
| AUTO-015 | 2026-11-27 | INF-00/INF-01 bootstrap 列车中，`contracts` 的两仓预存漂移归 INF-02；scanner 未合入前的 exit3 只适用于 INF-00；INF-01 起 secrets 必须真实通过。workflow 暂不覆盖 `train/**`，以原 PR 托管 CI 作合并记录；自主决策，待用户复核 | 主代理 bootstrap 边界裁决：区分工具未合入的 exit3 与真实扫描通过，避免把 INF-02 契约漂移或 train 分支覆盖缺口记为 INF-00/INF-01 内容失败 | 待用户复核 |
| AUTO-016 | 2026-11-27 | FIRE 兼容语义采用闭区间 `[fireAt, expiresAt]`：`expiresAt` 是最后可执行毫秒，只有 `expiresAt + 1ms` 起才过期；不扩大到其他调度阶段；自主决策，待用户复核 | 主代理兼容裁决：保持既有 planner、云端和测试对 FIRE 边界的一致语义，避免修边界时引入二次行为变化 | 待用户复核 |
| AUTO-017 | 2026-11-27 | `file-line-gate` 不把 `contracts/**` 纳入源代码棘轮；契约文件的规模与演进由契约线、contract parity 和专门 CI 治理；自主决策，待用户复核 | 主代理门禁边界裁决：`contracts/**` 包含契约 YAML/JSON 与同步副本，不是应用源代码棘轮对象，避免契约补全文档时被错误拦截 | 待用户复核 |
| AUTO-018 | 2026-11-27 | 允许 PR#58 为 acceptance 合成 fixture 增加精确 allowlist 条目；仅限合成测试样例的精确值，不放宽真实秘密、生产凭据或通用模式；自主决策，待用户复核 | 主代理最小例外裁决：验收合成 fixture 需要可重复示例，但 scanner 例外必须精确、可审计、可过期 | 待用户复核 |
| AUTO-019 | 2026-11-27 | W0-05 按 a/b/c/d 分批拆分 `CampusRepository`；每批独立 PR、行为不变、特征测试一致，公开 API 外观先保持兼容；自主决策，待用户复核 | 主代理拆分节奏裁决：巨型 Repository 一次拆分风险过高，分批可降低冲突并让每批可编译、可审阅、可回退 | 待用户复核 |
| AUTO-020 | 2026-11-27 | INF-02 成对契约列车存在循环依赖（两仓 contracts 同步副本互相依赖对方先合入）；以两仓 train 分支 contracts 逐字节 diff 一致加内层 contract-ci PASS 作为列车合并证据，合入后 main 必须重跑 contracts 全绿作为强制补偿；自主决策，待用户复核 | 主代理循环依赖裁决：成对契约 PR 互相校验对方 main 未更新时无法先绿，列车级字节一致加 main 重跑等价于双边门禁且不放松最终约束 | 待用户复核 |
| AUTO-021 | 2026-11-27 | CT 系列 planned 契约机制：OpenAPI 操作标 `x-dis-status: planned`，endpoint inventory 标 `status: planned` 并记 `contract_card`；active 端点仍保持 100% 双向 parity，planned 显式计数且唯一，runtime 出现未登记 active 路由必须失败；实现卡合入时同一 PR 把 planned 转 active；自主决策，待用户复核 | 主代理契约演进裁决：契约先行（contract-first）需要不落地的登记位，planned 语义既阻止 runtime 偷跑又避免 active parity 被未实现端点破坏 | 待用户复核 |
| AUTO-022 | 2026-11-27 | W6-00 契约面（plugin schema snake_case/6 槽位/host-api-matrix/contracts fixtures）因 CT 契约线独占 `contracts/**` 而 deferred；W6-00 首批 PR 只做非契约面收敛，AC-01/02/03 契约字面项如实标注部分满足，契约线空闲后以契约面微切片补齐；禁止用非 contracts 镜像夹具冒充契约共享夹具验收；自主决策，待用户复核 | 主代理冲突回避裁决：contracts 单线修改规则（D15）优先于单卡字面完整性，诚实标注部分满足优于夹具冒充 | 待用户复核 |
| AUTO-023 | 2026-11-27 | W0-06 系列拆分允许在本模块自身 `build.gradle.kts` 追加最小必要的 viewmodel/roborazzi 测试接线（不得改 root 或其他模块构建文件），与 AUTO-011 一致；自主决策，待用户复核 | 主代理接缝裁决：拆分需要的 ViewModel/Roborazzi 依赖接线是必要最小改动，逐一返工不划算 | 待用户复核 |
| AUTO-024 | 2026-11-27 | AUTO-020 的成对契约循环依赖处置推广适用于全部 CT 系列成对契约 PR：两仓 contracts 逐字节 diff 一致（tree_sha256 双侧相同）+ 两仓内层 contract-ci PASS 即可先行成对合并（先云端权威、后 Android 副本），合并后立即重跑两仓 main contracts 至 exit 0 作为强制补偿；CT-01 为首个适用实例；自主决策，待用户复核 | 主代理流程裁决：成对契约的循环依赖是结构性的，逐案重复裁决无意义，统一机制+强制补偿门禁更安全 | 待用户复核 |
| AUTO-025 | 2026-11-27 | 契约 planned→active 翻转与契约线并行修改存在文件级冲突；W4 系列实现卡先只实现运行时，planned→active 的契约翻转在契约线空闲时以独立微 PR 执行或并入后续契约卡同 PR；自主决策，待用户复核 | 主代理排序裁决：避免实现卡与契约卡并发改 contracts/** 造成必然冲突，运行时实现先行不违反 runtime-inert 约束 | 待用户复核 |
| AUTO-026 | 2026-11-27 | W0-10 第二切片 #6 视口数学测试缝（`core/location/CampusMapViewportMath.kt` 纯抽取）经独立审阅逐行验证行为不变，批准作为 `src/test/**` 字面范围的例外；自主决策，待用户复核 | 主代理最小接缝裁决：与 AUTO-013/014 一致，纯抽取且行为逐行不变的测试缝可接受 | 待用户复核 |
| AUTO-027 | 2026-11-27 | W0-06b 地图拆分不引入 ViewModel 的 §10.2 偏离经审阅验证后批准：瓦片/定位/跟随语义逐字一致、Profile 切换随 composition 销毁重建无串账号路径、生命周期与拆前完全一致；地图画布手势状态不适配 VM，纯搬移优先，架构演进留待后续；自主决策，待用户复核 | 主代理架构裁决：纯搬移的行为保真优先于结构统一，VM 化留待功能演进时一并处理 | 待用户复核 |
| AUTO-028 | 2026-11-27 | W6-00 运行时 parity 缺口裁定语义：`legacy_schema_version` 若存在必须枚举校验（仅 `dis-campus-plugin/v1`）两端一致拒绝非法值；`name`/`ui_slots[].title` 等显示字符串非空白（拒绝纯空格，字符集按 ECMAScript `\s` 对齐）；`min_host_api`/`max_host_api` 仅接受整数且上限 2^31-1；取最严合理解释双端对齐并补跨端夹具；自主决策，待用户复核 | 主代理一致性裁决：跨端运行时语义分歧时取最严合理解释，避免宽松端成为注入面 | 待用户复核 |
| AUTO-029 | 2026-11-27 | AUTO-025 细化：parity fail-closed 要求 runtime 路由必须登记 active，故实现卡与 planned→active 翻转必须原子合并；契约线无在途卡时实现卡可在同 PR 携带自己端点的翻转；有在途契约卡时仍需排序避让；自主决策，待用户复核 | 主代理原子性裁决：翻转拆出会造成 runtime 已上线而契约 planned 的 fail-closed 违例窗口，原子合并优先于文件级排序便利 | 待用户复核 |
| AUTO-030 | 2026-11-27 | 成员忙闲 `sharing_level` 严格自服务：只有成员本人可修改自己的共享级别；OWNER/ADMIN 不得为他人开启/修改共享（管理动作仅在成员退出/移除时由系统置 NONE）；CT-01 契约文本与此冲突处以本决策从严，契约线后续对齐文本；自主决策，待用户复核 | 主代理隐私裁决：隐私同意优先于管理便利，忙闲共享属个人数据授权，管理员不得代为开启 | 042 已完成两仓文本对齐。既定决策待用户复核。 [阶段 28](acceptance/stage-28.md) |
| AUTO-031 | 2026-11-27 | `feature:map` 的 `lintAnalyzeRelease` NoClassDefFoundError 经诊断为 lint 31.8.2（AGP 8.8.2）/compose ui 1.7.8 lint.jar 在高并发分析窗口的偶发类加载失败，非代码缺陷；批准仅 feature:map 禁用 `MultipleAwaitPointerEventScopes` 单项检查（全仓唯一 `awaitPointerEventScope` 调用点且用法合规），须带证据注释与 issue 跟踪草稿，AGP/compose 升级后复评移除；注：审阅发现初版证据中「触发文件在 3 个绿色 main SHA 均已存在」对其中 2 个 SHA 不实、flake 实证链部分不可审计，已要求作者修正降级表述，该瑕疵不改变工具链竞态的核心诊断（红色失败日志与闲时多次复现绿均真实）；自主决策，待用户复核 | 主代理工具链裁决：风格类检查在唯一合规调用点上的覆盖损失，小于 main 门禁随机阻断的协作成本；证据不实部分必须诚实降级，不得因结论方向正确而姑息 | 待用户复核 |
| AUTO-032 | 2026-11-27 | 2026-11-27 晚 22 点后三波共 15 个子代理在并发 3-6 下集体失联（同一时刻集中死亡，呈时间相关性外部事件特征），单代理探针存活正常；并发策略降档：同时活跃子代理上限从 10 降为夜间 2-4，按关键路径优先级排队，宁可降速不团灭；失联恢复以远端分支盘点续用为准；自主决策，待用户复核 | 主代理容量裁决：集体失联的主因是时间相关的 API/harness 容量事件而非任务内容，降档并发+增量推送是损失最小化策略；待用户白天复核是否恢复 10 并发或排查根因 | 待用户复核 |
| AUTO-033 | 2026-11-27 | PR#121 审阅暴露的既有竞态（`sanitizePersistedNullLiterals` 异步清洗可用旧快照整行回写覆盖学号切换隔离的 CANCELLED/stateVersion/generation）裁决为独立安全修复卡先行（PR#122），不混入 W0-05 纯搬迁 PR；修复方向为条件更新/世代守卫；自主决策，待用户复核 | 主代理安全裁决：凭据隔离完整性是隐私核心语义，竞态虽系既有缺陷但已被测试实证，必须先行修复而非并入搬迁浑水 | 待用户复核 |
| AUTO-034 | 2026-11-28 | W0-05 的 <800 facade 压缩批不再作为 W0-03/W0-04/W1-03/W1-07 的前置——拆分结构已稳定（c1-c8+d 首切片合入），这些卡解锁；<800 压缩批与迁移并行推进；Room 迁移编号顺序仍为硬约束；自主决策，待用户复核 | 主代理并行化裁决：结构拆分的解锁价值已经完成，压缩是收尾工程，不应继续阻塞整个上游功能线 | 待用户复核 |
| AUTO-035 | 2026-11-28 | W1-03 切分为核心 vault（本卡）与 W1-03b 骨架 UI（全局搜索页+实体变更历史抽屉）——体量与 MainActivity 热点原因，核心先合入解锁关键路径；自主决策，待用户复核 | 主代理切分裁决：vault 核心是 W1-04/W2-02/W2-05/W3-04 共同前置，UI 可独立验收，分卡降低单卡耗尽风险 | 待用户复核 |
| AUTO-036 | 2026-11-28 | personal event 契约类型唯一权威在 core/timeline（W1-02b 定义）；core:vault 依赖 timeline 接口故不得反向被依赖；vault 实体变更事件必须经 DomainEventCodecRegistry 类型化 codec（含敏感字段校验），禁止 ad-hoc 自定义类型字符串进共享 outbox；自主决策，待用户复核 | 主代理一致性裁决：双接口漂移已在审阅中实证，类型权威必须唯一且依赖方向不可逆；共享 outbox 的类型化防线是防毒化关键 | 待用户复核 |
| AUTO-037 | 2026-11-28 | W4-05 的 Room v17 暂缓——v11-v16 编号顺序风险与迁移顺序硬约束下，本卡以 Profile 隔离文件缓存替代 Room 持久化并如实标注；v17 编号保留给后续真正需要 Room 社群存储的卡；自主决策，待用户复核 | 主代理编号裁决：无消费方的死 schema 抢跑违反 D14 顺序约束，过渡存储优于编号浪费 | 待用户复核 |
| AUTO-038 | 2026-11-28 | W4-05 社群缓存隐私口径：本地仅缓存群组元数据快照（群名/角色/计数等非他人在场数据）；成员信封（cloud_user_id/display_name/sharing_level）一律不落地缓存，在线可用离线显式失败，与 MASTER_PLAN §7 一致；自主决策，待用户复核 | 主代理隐私裁决：成员信封属他人在场数据，按不缓存额外他人隐私原则收紧 | 待用户复核 |
| AUTO-039 | 2026-11-28 | devbox cis-gate 的 android/android-full 原只跑 :app:lintDebug/:app:lintRelease，库模块 lint 报告任务结构性失明（PR#141 证据）；对齐 CI——android 门跑非限定 lintDebug、android-full 跑非限定 lintDebug+lintRelease；已随 PR#143/cloud#31 合入；自主决策，待用户复核 | 主代理门禁裁决：门禁与 CI 语义必须一致，否则库模块 lint error 可带绿门禁进 main 到托管才爆 | 待用户复核 |
| AUTO-040 | 2026-11-28 | W5-01 不消耗 Room v18——已安装数据包表属 W5-02 content-catalog 生命周期一并交付；W5-01 只交付 Schema/加载器/签名；自主决策，待用户复核 | 同 AUTO-037 编号裁决 | 待用户复核 |
| AUTO-041 | 2026-11-28 | W3-04 不消耗 Room v16——course_materials/review_tasks 元数据以版本化 canonical JSON 存既有 blob_store，FTS/search_docs/personal_events 复用 vault；v16 编号保留给后续显式迁移窗口；自主决策，待用户复核 | 同 AUTO-037 编号裁决 | 待用户复核 |
| AUTO-042 | 2026-11-28 | W3-01 不消耗 Room v14/v15——training_plan_imports/audit_overrides 以版本化 canonical JSON 存 blob_store，override 文档存 blob+journal 审计痕；v15 编号保留给后续显式迁移窗口；自主决策，待用户复核 | 同 AUTO-037 编号裁决 | 待用户复核 |
| PROC-001 | 2026-11-28 | 流程自纠：CT-01..05 成对契约 PR 均只有 1 个独立审阅者即合入，不符合 D9「契约类 PR 需 2 个独立审阅者」；缓释因素：各审均为对抗性深审且挖出真实阻断多轮返修，但程序瑕疵存在，列入用户复核；自 CT-06 起契约类一律 2 独立审阅；自主决策，待用户复核 | 主代理流程自纠：程序合规与实质审阅强度必须同时满足，历史瑕疵如实披露 | 待用户复核。2026-12-01 由未参与原开发和首审的独立审阅者补查五对，保留合入时单审记录。CT-01 声明补齐 AUTO-030 的本人共享约束，已随 042 合入两仓。CT-02 至 CT-05 的内容复核未发现新增阻断 |

| AUTO-043 | 2026-11-29 | DSH 主代理授权 W5-07 增加数据贡献工作流 `.github/workflows/datapack-contrib.yml`，仅限该文件。自主决策，待用户复核 | PR#175 的独立审阅核对了只读权限、fork PR 权限与工作流触发方式 | 待用户复核 |
| AUTO-044 | 2026-11-29 | DSH 主代理记录 W2-05 切片二的过渡行为：未接线的 `UpdateExisting` 候选拒绝写入；考试通知建立个人日程；调课目的字段缺失时保留源值并在预览提示；预览与写入共用解析，空白修正视为无输入。自主决策，待用户复核 | PR#180；C09 对识别为更新时修改已有事项的要求仍由终验证明 | 待用户复核 |
| AUTO-045 | 2026-11-29 | DSH 主代理同意 W0-05 收官批迁移仓内调用方并移除已拆出的外观委托，目标低于 800 行；`importAuditsFlow` 归入课表仓储。自主决策，待用户复核 | W0-06 已合入；PR#181 仍需交叉审阅行为与公开 API 影响 | 待用户复核 |
| AUTO-046 | 2026-11-29 | 以固定虚拟帧稳定 Robolectric 加载态截图，保留同一真实 UI、逐像素比对及全部状态。只有旧图与固定帧的差异局限在加载指示器动画且有前后证据时，才在独立测试卡中重录对应基线。自主决策，待用户复核 | 地图、成绩、宿舍加载态在整仓门禁中出现循环帧；地图图像差异已定位到进度环 | 待用户复核 |
| AUTO-047 | 2026-11-30 | W0-11 普通换号用设备会话家族退出。新 Android 的明确全局解绑先取得服务端前置条件，再以同一宿主会话提交经用户确认的操作。Cloud 在持久提交点复核，失效返回正式错误且零业务写入。已有客户端与控制台沿用既有默认契约。自主决策，待用户复核 | Android #187 双审发现本地回包复核无法保护 Cloud 提交。Cloud #48 和 Android #208 提供相互引用的正式契约和合成现场证据 | 待独立验证和用户复核 |
| AUTO-048 | 2026-11-30 | W3-03 候选教学班由用户手录，按档案和学期保存在本地。真实本地课表固定占用和培养方案缺口用于求解，导出为本地草稿。自主决策，待用户复核 | 计划 C12 要求冲突、多解、无解和手动判断。沿用 D1 的公开及本地资料边界。Android #212 | 已合 Android `1b1a6929`，实际沙盘 21 项无缓存通过，待用户复核 |
| AUTO-049 | 2026-11-30 | W5-01/02 的 Android 已安装内容包记录分配 Room 15。当前真实链为 v14，本次按 D14 续接 14→15，原排期 v18 按 AUTO-040 延后。自主决策，待用户复核 | Android 实际源码的 HautDatabase 与导出 schemas 均以 v14 为最新。W3-01 依 AUTO-042 未消耗 v15 | 已合 Android `14af8ea7`，独立数据库迁移与擦除 287/287，待用户复核 |
| AUTO-050 | 2026-12-01 | C19 采用已实证的合成回环配方，从准确 Android 源码读取预期目录主机名，保持现行生产白名单。测试临时 TLS 工厂只允许回环上的分层握手，证据保留实际门禁和中断退出。 | 既有成功配方与回环原件。预验证采用的 .invalid 域名被实际产品白名单拒绝，已保留首败 | 043 已合入，待用户复核 |
| AUTO-051 | 2026-12-02 | 对生产 Cloud 执行只读版本与健康核查（遵守 D12，零写入、零部署），确认生产 Cloud 仍停留在 `ee8687d`，尚未部署阶段 S 新增 SQL 迁移 `0005`–`0011`、W4/W5 新路由及 W0-11 `logout_all_precondition`；且旧版 Cloud 缺失路由时返回 HTTP `404`（`code: "NOT_FOUND"`、`message: "Route not found: ..."`），旧版 `POST /api/v1/me/consents` 会忽略 `purpose` 并误写预约授权记录。按「对隐私和数据更保守」及 `NEON_TAKEOVER.md` §5 兼容门禁决定：① 客户端通过状态层修订 `UCR-003`（Android PR `#246`，`08e98890`）补齐 W4 社区三端（组队找时间、宿舍协作、设施雷达）与 W5 内容包目录对 `404 Route not found:` / `501` 的纯中文 `UNSUPPORTED` 优雅降级，并要求 W4-12 E2EE 同步在密钥生成、状态落盘与 `POST /api/v1/me/consents` 前先只读探活 `GET /api/v1/sync/devices`（未启用即中止且零写入、零调用 `consents`）；② **严格保留 W0-11 显式全局解绑的 fail-closed 语义（`AUTO-047`）**，不对未提供 `logout_all_precondition` 的旧版 Cloud 做降级跳过或弱化校验；③ 虽 `USER-2026-12-01-NEON-TAKEOVER` 对 D12 授予了 Android `v0.21.0` 发版例外，但因旧版生产 Cloud 无法完整承接 W0-11 全局解绑前置校验与 W4/W5 协同闭环，决定在阶段 N 双人终验全部通过并备齐发版材料后**暂停打 `v0.21.0` 标签**，交用户先部署新版 Cloud（含 `0005`–`0011` 迁移、W0-11 前置条件与 `cdd1b50a` W4-07 修复）或明确确认后再触发正式发版。自主决策，待用户复核 | `NEON_TAKEOVER.md` §5（「不得假设生产 Cloud 已部署」「做不到时，暂停发版，请用户决定是否先部署 Cloud」）；D12（禁止代部署 Cloud 生产机）与 `USER-2026-12-01-NEON-TAKEOVER`；`AUTO-047`（W0-11 持久提交点复核 fail-closed）；生产 Cloud 只读核查记录（停留 `ee8687d`）；`task-notes/campus/ui-change-requests/UCR-003-legacy-cloud-degradation.md`（PR `#246`） | 生效（`UCR-003` PR `#246` `08e98890` 双审全通并入列车 `train/cis-049`；`v0.21.0` 暂停打标闸门预设就绪），待用户复核 |
| AUTO-052 | 2026-12-02 | 在严格遵守 `MASTER_PLAN.md` §15（阶段 N 仅改 UI/Preview/DesignSystem/文案；状态层变更须经 `ui-change-requests/` 由独立子代理实施并 D9 双审）与 D4/D7/D8/D9 的前提下，将阶段 N 按「目录/文件级零重叠」原则切分为四波次并增补 3 项 UCR：① 独立子卡切分：`N-02` 拆为 `N-02a`（今日/课表主视图/学业/地图户外）、`N-02s`（设置根壳/主页/档案/同步历史）、`N-02c`（图书馆/空教室/电费/学校中心）、`N-02d`（校园社区/动态）、`N-02e`（设置二级页全集：网络/主题/数据/更新/云账号/快递/专注/内容包）、`N-02b`（App 宿主底栏与新手引导拆分）；`N-04` 拆为 `N-04a`（全局搜索、历史抽屉与加密备份向导）与 `N-04b`（导入器拆入 `ui/` 并补齐截图基线）；`N-13` 拆为 `N-13a`（静态 token 与无障碍检查脚本，PR `#236`）、`N-13b`（五款桌面小组件无障碍与深色修复，PR `#245`）与 `N-13c`（全站无障碍收口、全仓 0 errors/0 warnings 终验与 `tools/file-line-gate/baseline.txt` 一次性收紧清除 10 条旧 UI 大文件条目）；另设前置构建依赖对齐两批零重叠 PR（`#239` 11 模块 + `#242` 6 模块，对齐全部 17 个 `feature/*` 的 Roborazzi/Compose 测试与 `forkEvery = 10`）。② 零冲突边界：`feature/settings` 八卡并行禁止修改共享 `strings.xml`，各卡独占专属 `strings_settings_<子域>.xml` 与独立 `*RoborazziTest.kt`；`:app` 旧收件箱截图测试由 `N-06` 独占迁移清理；Wave 1/2 严禁修改 `baseline.txt`（由 `N-13c` 独占收紧）；`N-02a` 合入 `main` 后再启动 `N-03`（精修抽离的 `GradesTermMismatchBanner.kt` 与 `#22` 双弹窗）和 `N-11`（室内导航与一日回放）；覆盖全部 17 个 `feature/*`、`:core:designsystem`、`:core:ui-runtime`、`:app` 与 5 个 `widget/*`，目标清零 3,110 条 token errors 与 10 条静态 a11y warnings。③ 增补 3 项向后兼容的 UI 契约/状态层变更请求并走 D9 双审：`UCR-001`（`AutomationUiState.latestDryRun` + `ClearDryRun`，解锁 `N-05`）、`UCR-002`（`InboxProposalUiModel.sourceSpans` 透传，解锁 `N-06`，同属 PR `#240`）、`UCR-003`（旧版 Cloud 404/501 优雅降级与 E2EE 启用前探活，PR `#246`，解锁 `N-04a`/`N-02e`/`N-09`）。④ 严守 D4：阶段 S 第四轮 §14 双人终验签收（PR `#249`）前，所有阶段 N PR 仅准备与交叉审阅、严禁合入 `main`；签收后按波次随合并列车合入。自主决策，待用户复核 | `MASTER_PLAN.md` §12.4/§12.5/§12.11/§15；`AGENT_TASK_CARDS.md` N-01–N-13；`tools/ui-token-check/check.mjs`（PR `#236`）在 `<devbox>` 对 `3d82ff5c` 的全仓盘点基线；`AUTO-011`/`AUTO-023`/`AUTO-035` 既有切分与构建接线先例；PR `#236`/`#239`/`#240`/`#242`/`#243`/`#245`/`#246` | 执行中（阶段 S 第四轮双人终验 `#249` 已全通签收；波次 0 全部 10 个 PR 审阅全通并入列车 `train/cis-049`），待用户复核 |
| AUTO-053 | 2026-12-02 | 经在 `<devbox>` 只读核查，`<devbox-user>` 当前尚未加入 `kvm` 组且未安装 Android Emulator / system-images，暂无法在 `<devbox>` 执行模拟器 Macrobenchmark（见 `MASTER_PLAN.md` §16 用户待办）。按「诚实标注、严禁伪造验证等级」原则，阶段 N 冷启动与主要列表滑动性能回归采用独立 JVM/Robolectric 性能基准测试（Android PR `#244`，`app/src/test/kotlin/cn/edu/haut/campus/perf/StageNPerformanceBenchmarkTest.kt`）在 `<devbox>` 记录阶段 N 前后对比数据（覆盖首帧组合、长列表多帧滑动、主题与 200% 字号切换重组），日志与验收报告强制标明 `ENV=devbox-robolectric-jvm (no-kvm-emulator; Macrobenchmark pending kvm group)`，绝不冒充 Macrobenchmark 成绩；真机/模拟器级冷启动（TTID/TTFD）、掉帧率与 Macrobenchmark 专项统一列入 `DEVICE_TESTED 待用户` 清单，待用户在 `<devbox>` 执行 `usermod -aG kvm <devbox-user>` 并配置模拟器镜像或在真机补测后签收。自主决策，待用户复核 | `MASTER_PLAN.md` §14.3 第 5 条、§15、§16 用户待办；`AGENTS.md` §6（未在真机验证不标 `DEVICE_TESTED`）；D5/D16；Android PR `#244`（`f0752dcd`，独立审阅 APPROVE） | 生效（PR `#244` `f0752dcd` 审阅全通并入列车 `train/cis-049`；Macrobenchmark 列 `DEVICE_TESTED` 待用户），待用户复核 |

## 接续执行指示

| 编号 | 日期 | 结论 | 依据 | 状态 |
|---|---|---|---|---|
| USER-2026-11-29-STAGE-S | 2026-11-29 | 从两仓最新 `main` 接续阶段 S，6～8 个子代理并发，开发机构建测试，尽可能在 1 小时内推进。保留 §14 两次独立验收、晨间报告与 neon 交接，等待用户签收。 | 用户接手指示；当前代理工具实际同时启动 6 个槽位 | 执行中 |
| USER-2026-11-29-RUNTIME | 2026-11-29 | 接续任务采用 Fast 与 max。新派发显式指定 max；本机默认配置的 Fast 为 priority。 | 用户接续指示 | 执行中 |
| USER-2026-11-29-I43-AC02 | 2026-11-29 | AC-02 按 SDK、Android 解析器与正式契约入口对同一批共享夹具的通过或拒绝和错误码一致验收。原始 JSON 词法及宿主上下文用正式入口的检查处理；标准 JSON Schema 单独运行的已知差异另存证据。 | 用户选择「按正式契约入口的三端一致验收」 | 已批准，待冻结对实跑 |
| USER-2026-11-29-I43-AC34 | 2026-11-29 | AC-34 允许使用明确标注的模拟「计算机服务社维修预约」替代真实公开报名页。在两端依原清单验证加载、渲染、`open_url`、新增权限确认升级、回滚和卸载。 | 用户选择「批准模拟示例替代」 | 已批准，待冻结对实跑 |
| USER-2026-11-29-R06 | 2026-11-29 | 用户确认 Cloud 历史中两次出现的同一生产运维标识已经停用，批准将该标识单列为历史风险。最终仍扫描两仓冻结点的全部可达提交，保留两处命中及独立核对记录，其他发现继续按原门槛处理。Git 历史按 D8 保留。 | 用户选择「我确认该标识已停用，批准单列为历史风险」 | 已批准，待冻结对全史复核 |
| USER-2026-11-29-R06-TOPOLOGY | 2026-11-29 | 用户确认另两个历史生产网络标识组已停用，批准将两组共 22 次命中单列历史风险。当前文档可逆脱敏，Git 历史保留。Android 另两条未确证注释与其他发现仍按原门槛核查。 | 用户选择「我确认两组均已停用，批准单列历史风险」 | 已批准，待当前文件脱敏及冻结对全史复核 |
| USER-2026-11-30-R06-OPAC | 2026-11-30 | 用户确认 Android 书目查询旧注释涉及的标识已停用，批准仅将对应两处历史命中单列风险。现行注释已随 #203 脱敏，保留 Git 历史、原始扫描命中和退出码。三次处置合计覆盖四组 26 次。阶段 17 两仓新增匿名命中仍按原门槛独立核查。 | 用户选择「确认已停用，批准单列两处历史风险」 | 已批准，待冻结对独立全史复核 |
| USER-2026-11-30-W507 | 2026-11-30 | 用户批准用明确标注的模拟外部贡献 PR 验收 W5-07。Android #213 只使用虚构学校的待核验样例，实际 PR 三项流水线首轮均通过，下载了差异及来源产物。草稿关闭，样例分支保留。首次分支推送基线失败另行留证 | 用户选择「批准明确标注的模拟外部贡献」。02:21（Asia/Shanghai） | 已批准，实际 PR 证据已归档 |
| USER-2026-11-30-R06-BYOK | 2026-11-30 | 旧版 BYOK 清除测试中尚待确认来源的 Key 格式字面量已从现行版本移除。对两仓实际主线的精确查找均零命中。保留历史原始扫描，将来源待核事实记入 neon 交接。四组已批准的历史风险仍按原记录管理 | 用户回复「该删就删，剩下的留给 neon」，随后要求按持久化分工执行。阶段 N 依总体规划 §15 签收后开工 | 现行移除已核，历史来源随交接备查 |
| USER-2026-12-01-STAGE-S | 2026-12-01 | Mill 服务限流由 Feynman 接续，按持久化分工继续阶段 S，已有适用回执直接复用，晨报和 neon 清单交用户核对，阶段 N 等待签收。 | 用户指定续办范围。相同 Android 提交复用托管和双冷 APK 实物，R0 冷全量仍按新对执行。 | 功能合入和双人复核均完成，第二轮终验不通过。 [第二轮终验](acceptance/1caffe1ff576a68f0f76fb118e4dc7931eed75d2-993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44/ACCEPTANCE.md) |
| USER-2026-12-01-NEON-TAKEOVER | 2026-12-01 | swe 与 GPT 的工作告一段落，由 neon 接手剩余计划、回归和新版本发布。W4-07 修复后，第三轮 §14 双人终验全部通过即视为阶段 S 签收，neon 直接进入阶段 N。**对 D12 的例外**：阶段 N 终验和发版门禁通过后，neon 可以发布 Android 新版本（建议 v0.21.0），即合入版本提交、打 `v*` 标签、由 `android-release.yml` 用仓库 Secrets 签名并创建 Release。部署 Cloud 生产机、回复或关闭 issue 仍需用户另行确认。 | 用户指示「让 neon 来接手剩下的计划和回归以及推送新版本」 | 生效，具体要求见 [neon 接手总览](NEON_TAKEOVER.md) §4–§5 |

## 追加规则

- 主代理自主决策按「计划推荐默认 → 与已决事项一致 → 对隐私和数据更保守」顺序选择，并标注「自主决策，待用户复核」。
- 用户复核推翻某条自主决策时，追加新决策，不改写原记录。
