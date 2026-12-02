# 阶段 N 最终晨间交付报告（MORNING_REPORT_N）

> **报告日期**：2026-12-03（Asia/Shanghai）  
> **最终状态**：**阶段 S R4 + 阶段 N R2 双人终验全部通过，生产 Cloud 已升级至 `cdd1b50a`，Android `v0.21.0`（`versionCode 2100`）已正式签名发布并核验 11 项资产与证书一致，Cloud 测试/运维文档收尾已合入；正式停在待用户签收状态**。  
> **合规声明**：全程严守 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) 交接红线与 D13（**零 GitHub issue 公开回复/关闭/加标签写操作**，36 条均以草稿存放在 [issue-replies.md](issue-replies.md)）、**交接后未再改动生产 Cloud**（生产 Cloud 由 Opus 在用户授权下升级至 `cdd1b50a`，neon 仅执行公网只读复核）、**未推送 `v0.21.0` 以外任何 `v*` 标签**、**零 D16 真实 `<devbox>` 或生产机地址/账号/物理路径/密码/Token/Key 入库**（生产目录均采用 `<prod-backup-dir>` / `<prod-release-dir>` / `<prod-deploy-root>` / `<prod-deploy-tarball>` 脱敏占位符）。

---

## 1. 执行总览与最终结论

### 1.1 总体结论

1. **阶段 S 正式闭环与自动签收**：
   - 修复阶段 S 遗留唯一阻断 `W4-07` 分页游标非规范编码校验（[Cloud #57](https://github.com/yellowpeachxgp/cloud-in-school/pull/57)，合并 SHA `cdd1b50a`）；
   - 阶段 S 第三轮 §14 终验（Android `3d82ff5c` / Cloud `cdd1b50a`）诚实暴露并归档 `CourseSandboxAppNavigationTest` 15s `ComposeTimeoutException` 阻断（[#241](https://github.com/yellowpeachxgp/day-in-school/pull/241)），随后以 [#247](https://github.com/yellowpeachxgp/day-in-school/pull/247)（补齐 `XPeachBottomDock` Tab 语义并根治 C12/C11 切档竞态）与 [#248](https://github.com/yellowpeachxgp/day-in-school/pull/248)（根治 3 个单测文件死锁与忙等）彻底闭合；
   - **阶段 S 第四轮 §14 双人独立终验**（冻结对 Android `d1bcbf6c` / Cloud `cdd1b50a`，[#249](https://github.com/yellowpeachxgp/day-in-school/pull/249)，合并 SHA `c836fa7c`）由 Primary 与 Secondary **100% 一致判定「全部通过」**（R0 7/7、C01–C28 28/28、I43 §5 28/28 零失败零跳过零 `FROM-CACHE`），依 `USER-2026-12-01-NEON-TAKEOVER` 自动签收并正式进入阶段 N。
2. **阶段 N 全量交付与双人独立终验全部通过**：
   - 严格按 `MASTER_PLAN.md §15` 与 `AUTO-052` 分四波次推进：完成 Wave 0 设计系统底座 `N-01`、`N-13a`（静态检查脚本）、`N-13b`（五款桌面小组件）、两批 17 模块测试构建对齐、`v0.20.23` Room 10→15 专项迁移测试、JVM 性能基准与 3 项状态层修订 `UCR-001/002/003`；完成 Wave 1 + Wave 2 全部 **17 张业务界面卡**（其中 `N-02a` 按目录拆分为 `N-02a1` / `N-02a2` 落地，合共 18 个业务 UI PR）及 **3 项 CI/测试稳定性根治**（`#265`、`#271`、`#273`）；完成 Wave 3 **`N-13c`**（全站无障碍深度收口、`ui-token-check --all-ui` 接入 Android CI 与 `file-line-gate/baseline.txt` 清零至 5 条阶段 S 非 UI 条目，[#275](https://github.com/yellowpeachxgp/day-in-school/pull/275)）；
   - 阶段 N 第一轮双人终验（`cc144a85` / `cdd1b50a`，[#276](https://github.com/yellowpeachxgp/day-in-school/pull/276)）在所有业务、界面、性能、CI 全绿前提下，按零容错原则诚实拦截唯一阻断 `R0-6`（阶段 N 新增 204 张 Roborazzi PNG 的 `IDAT` 像素区碰撞未登记，0 源码命中 / 0 秘密泄漏）；经 [#277](https://github.com/yellowpeachxgp/day-in-school/pull/277)（合并 SHA `cc2b0ffb`）编程校验 CRC-32 补录 358 条 `image-data` 历史证据后彻底闭环；
   - **阶段 N 第二轮双人独立终验**（冻结对 Android `cc2b0ffb` / Cloud `cdd1b50a`，[#278](https://github.com/yellowpeachxgp/day-in-school/pull/278)，合并 SHA `0a04443e`）由两位独立验收人 **100% 一致判定「全部通过」**（自动 `MOCK_TESTED` 级别下 R0 7/7、C01–C28 28/28、I43 §5 28/28、阶段 N 界面与性能专项 6/6 全量通过，零失败、零错误、零跳过、零缓存放水、零跨提交复用、零重试）。
3. **`v0.21.0` 发版闸门解封、正式签名发布与 Cloud 收尾维护完成**：
   - **前期暂停脉络（`AUTO-051`）**：于 `2026-12-02T10:00:33Z`（UTC）对生产 Cloud 执行公开只读复核时，生产 Cloud 仍停留在 **`ee8687d`**（`/readyz` 仅含 SQL 迁移 `0001..0004`、`/api/v1/boards` 返回 `404`、`openapi_ops = 97`、`has_logout_precond = false`）；按 `NEON_TAKEOVER.md` §5、D12 与 `AUTO-051`（严格保留 W0-11 显式全局解绑 fail-closed），当时暂停打标并备齐全部发版候选材料（随 PR [#279](https://github.com/yellowpeachxgp/day-in-school/pull/279) `4a48f040` 合入归档），交用户部署新版 Cloud 后放行；
   - **2026-12-03 生产 Cloud 升级与正式发版完成**：在用户授权下，Opus 于 `2026-12-03 04:57（+08）` 将生产 Cloud 从 `ee8687d` 升级至 `cloud-in-school` `main` `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`（见 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md)）；neon 于 `2026-12-02T21:08:03Z`（UTC）完成公网只读复核，确认 `/readyz` 返回 200 `READY_OK`（`0001_initial_campus_cloud`–`0011_plugin_security_foundation` 共 11 项迁移齐备、`redis_buffer.connected=true`）、`/api/v1/boards` 返回 501 `FEATURE_NOT_ENABLED`、`/api/v1/openapi.json` 显示 `registered_operations=182`（194 操作含 reserved 路由）；
   - 前置放行条件满足后，按交接步骤合入 Android 发版 PR [#280](https://github.com/yellowpeachxgp/day-in-school/pull/280)（Head `519e54ff` → D8 合并 SHA **`50e8e8ff`**），在 `50e8e8ff` 上创建附注标签 `v0.21.0`（Tag SHA **`36e69ff7`**），首跑 [Run 46975221214](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975221214) 因 Robolectric Maven Central 瞬态网络 `IOException` 失败后严守红线未删 tag 重打，改用 `workflow_dispatch`（`tag_name=v0.21.0`）触发 [Run 46975933281](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975933281)（5m48s）正式签名发布 [日在校园 v0.21.0（Android 12–16）](https://github.com/yellowpeachxgp/day-in-school/releases/tag/v0.21.0)，11/11 项资产齐全、双 APK SHA-256 与签名证书（`5fbc46c4...`）相对 `v0.20.23` 逐字节一致；随后完成 Cloud 仓两项零运行代码变更的收尾维护 PR（[Cloud #59](https://github.com/yellowpeachxgp/cloud-in-school/pull/59) `62f9663a` 与 [Cloud #58](https://github.com/yellowpeachxgp/cloud-in-school/pull/58) `1a6524b3`，合入后 `main` CI [Run 46975284852](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46975284852) 全绿），全程未再触碰生产 Cloud，正式停在待用户签收状态。

### 1.2 最终冻结基线对照

| 节点 | Android (`day-in-school`) | Cloud (`cloud-in-school`) | 双仓 `contracts/` 树与清单 |
|---|---|---|---|
| 上一正式版基线 | `v0.20.23`（`0ca750f3`，`versionCode 2023`，Room v10） | 升级前生产机停留 `ee8687d`（SQL `0001..0004`、`openapi_ops = 97`） | 旧版未同步阶段 S 契约 |
| 阶段 S R4 双人终验冻结对（PR `#249`） | `d1bcbf6c410c248017b5cddd64c76ab35518e7e1`（`HEAD^{tree}` `ff2d254fb011fb79bdba083f1c7d5a7121431ec4`） | `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`（`HEAD^{tree}` `fb71ed2d69aa0e07fd7f0f0ae9d4d67690e3ceaf`） | `c19622a6e25523941948ec102620dc3b1598300c`（91 文件一致） |
| **阶段 N R2 双人终验冻结产品对（PR `#278`）** | **`cc2b0ffb566f96bc71814529648a4b112a021150`**（`HEAD^{tree}` `75f85f2a20eeeb729f1dc2c4d67f1060a00907b0`，领先 `v0.20.23` 共 **2,128** 提交） | **`cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`**（`HEAD^{tree}` `fb71ed2d69aa0e07fd7f0f0ae9d4d67690e3ceaf`） | `c19622a6e25523941948ec102620dc3b1598300c`（91/91 逐字节一致，带前缀 SHA-256 `1124c9db...` / 去前缀 `8894de9a...`；182 active + 0 planned + 12 reserved） |
| 初版报告基线（含 PR `#278` / `#279`） | `0a04443e384a256d7eba8fd860d39f3f5f811816`（`#278`；随后 `#279` 合并至 `4a48f04063179943740f84b1528a84ea245a22b5`） | `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138` | 同上（91/91 零漂移） |
| **`v0.21.0` 正式发布与收尾基线（2026-12-03）** | **`50e8e8ff1f93162fe9516790bb85b43fc20d0b3e`**（PR `#280`，`HEAD^{tree}` `87221a6856eee733bf10879b0a1f50514eeace8c`，领先 `v0.20.23` 共 **2,137** 提交；附注标签 `v0.21.0` Tag SHA `36e69ff7d481fe6777a44c8f38318b5bcc23a3d7`，`versionCode 2100`） | 生产机运行 **`cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`**（SQL `0001`–`0011`、194 ops，交接后未再变动）；仓库 `main` 为 **`1a6524b306779311e1c4e6d03a8e9965bf8c151c`**（含纯测试 `#59` + 纯运维文档 `#58`，零运行代码/契约改动） | 同上（`c19622a6e25523941948ec102620dc3b1598300c`，91/91 零漂移） |

---

## 2. 全量进度台账（阶段 S 收尾 + 阶段 N Wave 0/1/2/3 + CI 根治 + 验收）

自 2026-12-01 交接 neon 起，全部交付严格采用 D8 双父 merge commit 合入 `main`（无 squash、无 rebase、无 force push），共合入 **Cloud 3 个 PR（`#57`–`#59`，无一遗漏）+ Android 46 个 PR（`#235`–`#280`，无一遗漏）**（不含本发版归档收口 PR `docs/cis-v0210-release-record`）：

### 2.1 Cloud 仓（`yellowpeachxgp/cloud-in-school`）

| 阶段 | PR | 卡号/主题 | 分支 | 结果 SHA | 合并 SHA | 关键交付与验证要点 |
|---|---|---|---|---|---|---|
| 阶段 S 收尾 | [Cloud #57](https://github.com/yellowpeachxgp/cloud-in-school/pull/57) | W4-07 游标规范编码 | `fix/cis-w4-07-cursor-canonical` | `9028bbbf` | `cdd1b50a` | `packages/availability/src/index.mjs` 拒绝非规范 base64url 游标并补齐填充位确定性单测；不改 `contracts/`；Cloud 严格全量 449/449 + PG 8/8 + 托管 Attempt 1 全绿 |
| 发版后收尾维护 | [Cloud #59](https://github.com/yellowpeachxgp/cloud-in-school/pull/59) | `future-plan-flow` 时钟冻结 | `test/cis-future-plan-flow-clock-fix` | `3c016ed6` | `62f9663a` | 纯测试修复 `tests/future-plan-flow.test.mjs`（`+12/-8`，冻结模拟时钟避免随真实日期超过 7 天过期，零弱化业务断言、零改动生产代码与契约）；`<devbox>` `CIS_REQUIRE_POSTGRES_MIGRATIONS=1` `cloud` 449/449 + PG 0004–0011 8/8 + `contract:check` 10/10 全绿、`secrets` 0 命中、独立审阅 APPROVE、托管 CI 全绿；未触碰生产 Cloud |
| 发版后收尾维护 | [Cloud #58](https://github.com/yellowpeachxgp/cloud-in-school/pull/58) | `OPERATIONS.md` 0011 补齐 | `docs/cis-operations-0011-update` | `cbf1bc56` | `1a6524b3` | 补齐 `docs/OPERATIONS.md` 的 0001–0011（22 文件）迁移清单、`/readyz` 核验、`RELEASE_COMMIT`、四服务说明与脱敏升级/回滚红线；`secrets` 0 命中、独立审阅 APPROVE，于 `#59` 合入后以 `--merge` 合入；合后 `main`（`1a6524b3`）托管 CI（[Run 46975284852](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46975284852)，1m0s）全绿；生产 Cloud 保持运行 `cdd1b50a` 未再变动 |

### 2.2 Android 仓（`yellowpeachxgp/day-in-school`，PR `#235`–`#280` 全账本）

#### A. 阶段 S 交接、阻断根治与 R3/R4 双人终验（6 PR）

| 序 | PR | 卡号/主题 | 分支 | 结果 SHA | 合并 SHA | 关键交付与验证要点 |
|---:|---|---|---|---|---|---|
| 1 | [#235](https://github.com/yellowpeachxgp/day-in-school/pull/235) | neon 交接总览 | `docs/cis-neon-takeover` | `78386306` | `3d82ff5c` | 落盘 `NEON_TAKEOVER.md`，汇总前序工作、W4-07 根因、剩余计划与 `v0.21.0` 发版边界 |
| 2 | [#241](https://github.com/yellowpeachxgp/day-in-school/pull/241) | 阶段 S R3 终验归档 | `docs/cis-s-final-r3-acceptance` | `e991a2fe` | `87ba842a` | 归档 `3d82ff5c-cdd1b50a` 零容错首验失败（唯一实败：`CourseSandboxAppNavigationTest` 15s 超时） |
| 3 | [#247](https://github.com/yellowpeachxgp/day-in-school/pull/247) | C12/C11 切档修复 | `fix/cis-c12-sandbox-profile-switch` | `b15c4549` | `37b51d5c` | D9 双审通过；补齐 `XPeachBottomDock` `Role.Tab`/`selected` 语义，修复 `.pointerInput` 复位与按 `(profileId, generation)` 绑定宿主状态 |
| 4 | [#248](https://github.com/yellowpeachxgp/day-in-school/pull/248) | 测试死锁/忙等根治 | `fix/cis-test-deadlock-busywait` | `626a9376` | `d1bcbf6c` | 纯测试 3 文件修复 `CourseArchiveCommitTest` AB-BA 死锁与 `Today/TimetableViewModelDurableWriteTest` 忙等饿死 |
| 5 | [#249](https://github.com/yellowpeachxgp/day-in-school/pull/249) | **阶段 S R4 双人终验** | `docs/cis-s-final-r4-acceptance` | `e9023ed9` | `c836fa7c` | `d1bcbf6c-cdd1b50a` Primary + Secondary 100% 一致「全部通过」，依 `USER-2026-12-01-NEON-TAKEOVER` 自动签收进入阶段 N |
| 6 | [#250](https://github.com/yellowpeachxgp/day-in-school/pull/250) | 阶段 N 任务板建表 | `docs/cis-stage-n-taskboard-init` | `2184dd2a` | `19c50665` | 签收阶段 S R4、建表阶段 N 任务板并在 `DECISIONS.md` 登记 `AUTO-051`–`AUTO-053` |

#### B. 阶段 N Wave 0 前置底座（集成列车 `train/cis-049` 10 PR + `stage-30` 文档 PR，共 11 PR）

| 序 | PR | 卡号/主题 | 分支 | 结果 SHA | 合并 SHA | 关键交付与验证要点 |
|---:|---|---|---|---|---|---|
| 7 | [#236](https://github.com/yellowpeachxgp/day-in-school/pull/236) | `N-13a` | `feat/cis-n13a-ui-token-check` | `610226dd` | `a5fb3c3b` | 设计 token 与无障碍静态检查脚本（`tools/ui-token-check/`），摸底盘点全仓 3,110 token + 10 a11y 违规 |
| 8 | [#237](https://github.com/yellowpeachxgp/day-in-school/pull/237) | D13 回复草稿 | `docs/cis-issue-replies-v0210` | `3376e39c` | `00cc7345` | 补全 `v0.21.0` 候选基线全部 36/36 OPEN issue 回复、标签与关闭草稿（仅草稿） |
| 9 | [#238](https://github.com/yellowpeachxgp/day-in-school/pull/238) | `v0.20.23` 覆盖升级测试 | `test/cis-v02023-room10-to-15-upgrade` | `7ed42b1d` | `2e63e348` | D9 迁移类双审；新增 `V02023UpgradeToV15MigrationTest`（10/10，线上 Room v10→v15 无损迁移专项） |
| 10 | [#239](https://github.com/yellowpeachxgp/day-in-school/pull/239) | 构建依赖对齐 (1/2) | `chore/cis-stage-n-roborazzi-test-deps` | `5acbf737` | `b4b2316d` | 11 个 `feature/*` 模块补齐 Roborazzi / Compose UI 测试依赖与 `forkEvery = 10` |
| 11 | [#242](https://github.com/yellowpeachxgp/day-in-school/pull/242) | 构建依赖对齐 (2/2) | `chore/cis-stage-n-build-deps-part2` | `a50fb4e7` | `fc0e7d0e` | 其余 6 个 `feature/*` 模块依赖对齐（17/17 `feature/*` 与 21/21 Roborazzi 全部对齐） |
| 12 | [#240](https://github.com/yellowpeachxgp/day-in-school/pull/240) | `UCR-001` / `UCR-002` | `feat/cis-ucr-001-002-state-layer` | `a268f489` | `8d65ea7f` | §15 D9 双审；补齐 `AutomationUiState.latestDryRun`/`ClearDryRun` 与 `InboxProposalUiModel.sourceSpans` |
| 13 | [#246](https://github.com/yellowpeachxgp/day-in-school/pull/246) | `UCR-003` | `feat/cis-ucr-003-cloud-graceful-degrade` | `08e98890` | `cf22a892` | §15 D9 双审；旧版 Cloud `404 Route not found:`/`501` 优雅降级与 E2EE 启用前探活，严守 W0-11 fail-closed |
| 14 | [#243](https://github.com/yellowpeachxgp/day-in-school/pull/243) | `N-01` | `feat/cis-n01-designsystem-tokens` | `d5470e43` | `f360df27` | D9 双审；拆分 `HautTheme.kt`（2,992→396 行），落地 tokens/主题/`ProvenanceBadge`（7+1）/`CampusStateView`（9+1）/18 黄金图 |
| 15 | [#244](https://github.com/yellowpeachxgp/day-in-school/pull/244) | 阶段 N 性能基准 | `test/cis-stage-n-perf-benchmark` | `f0752dcd` | `a45c3417` | 新增 `StageNPerformanceBenchmarkTest`（4 用例 10 指标，`ENV=devbox-robolectric-jvm`，`AUTO-053`） |
| 16 | [#245](https://github.com/yellowpeachxgp/day-in-school/pull/245) | `N-13b` | `feat/cis-n13b-widgets-a11y-dark` | `5f4accd2` | `8614be31` | 五款桌面小组件 + 切档占位深色修复、48dp 热区无障碍语义与 30 张浅/深/200% Roborazzi 基线 |
| 17 | [#252](https://github.com/yellowpeachxgp/day-in-school/pull/252) | `stage-30` 联调报告 | `docs/cis-stage-30-acceptance` | `2c890150` | `f833cba9` | Wave 0 合入后 `8614be31-cdd1b50a` 全量联调验收归档（2,881 测试 / 241 PNG / C19 / 双仓契约与秘密全通） |

#### C. 阶段 N Wave 1 业务 UI 精修（9 PR）

| 序 | PR | 卡号/主题 | 分支 | 结果 SHA | 合并 SHA | 关键交付与验证要点 |
|---:|---|---|---|---|---|---|
| 18 | [#251](https://github.com/yellowpeachxgp/day-in-school/pull/251) | `N-04b` | `feat/cis-n04b-importer-ui` | `79d1dc84` | `54106af4` | 导入器拆入 `ui/`（1→5 文件，包根兼容 21 行），68→0 err，补齐 15 张三套截图与 7 项语义测试 |
| 19 | [#253](https://github.com/yellowpeachxgp/day-in-school/pull/253) | `N-05` | `feat/cis-n05-automation-ui` | `328c9fc8` | `30554d7f` | 自动化可视化编辑器、模板库、消费 `UCR-001` 试运行结构化详情（`SIMULATED`），18 图 + 12 语义测试 |
| 20 | [#254](https://github.com/yellowpeachxgp/day-in-school/pull/254) | `N-02e` | `feat/cis-n02e-settings-secondary-pages` | `08af8c05` | `5c9ef2eb` | 设置二级页全集（网络/主题/数据/更新/云账号/快递/专注/内容包），`ParcelHubScreen` 1,468→415 行，接入 `UCR-003` |
| 21 | [#255](https://github.com/yellowpeachxgp/day-in-school/pull/255) | `N-02a1` | `feat/cis-n02a1-today-timetable-ui` | `e5a8091f` | `78ac93ae` | 今日与课表主视图重构（`N-02a` 前半，20 文件清零 5 条 a11y 警告，200% Bento 降单列） |
| 22 | [#256](https://github.com/yellowpeachxgp/day-in-school/pull/256) | `N-02c` | `feat/cis-n02c-settings-campus-services` | `9fa1a738` | `463e0a80` | 校园生活服务 5 页打磨，拆分 `AutomatedLibrarySeatBookingWorkbench`（1,521→523 行），清零 `file-line-gate` WARNING |
| 23 | [#257](https://github.com/yellowpeachxgp/day-in-school/pull/257) | `N-02a2` | `feat/cis-n02a2-grades-map-outdoor-ui` | `aa9d9b59` | `7979d961` | 学业主页与地图户外主视图（`N-02a` 后半），拆分 `CampusMapScreenContent`（1,684→106 行），抽离 `GradesTermMismatchBanner` |
| 24 | [#258](https://github.com/yellowpeachxgp/day-in-school/pull/258) | `N-02s` | `feat/cis-n02s-settings-root-home` | `ca92ffc5` | `43a12f36` | 设置根壳与我的主页 Token 化与拆分，独占 `strings_settings_root.xml`，12 图 + 6 语义测试 |
| 25 | [#260](https://github.com/yellowpeachxgp/day-in-school/pull/260) | `N-02d` | `feat/cis-n02d-settings-community-moments` | `165f4c27` | `2b4cd19a` | 校园社区集市与互助动态设计系统统一（412→0 err），严守 D2 无论坛/私信 UI 入口 |
| 26 | [#259](https://github.com/yellowpeachxgp/day-in-school/pull/259) | `N-04a` | `feat/cis-n04a-search-and-backup-ui` | `6f8bf4b5` | `bd01f8bb` | 全局搜索、变更历史抽屉与加密备份恢复向导接入设计系统与 `UCR-003` 降级，严守 D3/D16 |

#### D. 阶段 N Wave 2 业务 UI 精修、3 项 CI 根治与 `stage-31` 联调（13 PR）

| 序 | PR | 卡号/主题 | 分支 | 结果 SHA | 合并 SHA | 关键交付与验证要点 |
|---:|---|---|---|---|---|---|
| 27 | [#265](https://github.com/yellowpeachxgp/day-in-school/pull/265) | CI 根治 (1/3) | `test/cis-today-durable-write-flake-fix` | `e0ba6118` | `919114d3` | 根治 `TodayViewModelDurableWriteTest` 清理核对候选后 DataStore 并发冷读超时（纯测试 1 文件） |
| 28 | [#261](https://github.com/yellowpeachxgp/day-in-school/pull/261) | `N-08` | `feat/cis-n08-degree-sandbox-knowledge-ui` | `0e32f7c4` | `cba82ad3` | 毕业进度 / 选课沙盘 / 课程空间与知识问答三件套接入设计系统与无障碍，区分原文引文与模型补充（D1/D3） |
| 29 | [#262](https://github.com/yellowpeachxgp/day-in-school/pull/262) | `N-09` | `feat/cis-n09-teamtime-dorm-facilityradar-ui` | `ead21e46` | `9d40ed8a` | 组队找时间 / 宿舍协作 / 设施雷达 UI 与 `UCR-003` 降级，清零设施雷达 18dp 热区与分歧态并列展示 |
| 30 | [#263](https://github.com/yellowpeachxgp/day-in-school/pull/263) | `N-10` | `feat/cis-n10-procedures-opportunities-ui` | `5ba68d69` | `40b9cc9f` | 办事导航与机会中心 UI 精修与 10 态矩阵，补齐 `Opportunities` 首套 19 张截图基线（守 D1 三态标示） |
| 31 | [#270](https://github.com/yellowpeachxgp/day-in-school/pull/270) | `stage-31` 联调报告 | `docs/cis-stage-31-acceptance` | `0be3b092` | `115cccdb` | Wave 1 合入后 `bd01f8bb-cdd1b50a` 全量联调验收归档（3,114 测试 / 393 PNG / `file-line-gate` 0 FAILED 0 WARNING） |
| 32 | [#264](https://github.com/yellowpeachxgp/day-in-school/pull/264) | `N-12` | `feat/cis-n12-plugin-and-uiruntime-ui` | `f95ec72b` | `20e984fa` | D9 双审；插件管理页与声明式渲染器视觉及无障碍规范，守护 `core/ui-runtime` 49 图硬锁 + 15 `stage-n` 图与 I43 护栏 |
| 33 | [#269](https://github.com/yellowpeachxgp/day-in-school/pull/269) | `N-11` | `feat/cis-n11-map-indoor-day-replay` | `49ad545c` | `60fb0e61` | 5 号楼室内导航试点与 2.5D 一日回放精修，清零 42dp 热区与裸 `"UNVERIFIED"`（改全中文 `ProvenanceBadge`） |
| 34 | [#267](https://github.com/yellowpeachxgp/day-in-school/pull/267) | `N-02b` | `feat/cis-n02b-app-shell-onboarding` | `693db66d` | `65664145` | D9 双审；拆分宿主底栏与浮层（`MainActivity` 1,487→993 行）及引导页（`OnboardingFlowScreen` 1,727→482 行） |
| 35 | [#266](https://github.com/yellowpeachxgp/day-in-school/pull/266) | `N-06` | `feat/cis-n06-inbox-ui` | `f299298b` | `374b583e` | 收件箱 `UCR-002` 颜色+编号+下划线对照高亮、缺原日期阻断落盘、迁移清理 `:app` 旧收件箱截图测试 |
| 36 | [#271](https://github.com/yellowpeachxgp/day-in-school/pull/271) | CI 根治 (2/3) | `test/cis-sandbox-nav-flake-fix` | `b199adc8` | `77b2b79e` | 根治 `CourseSandboxAppNavigationTest` 的 `SnapshotStateObserver` 跨线程竞态（纯测试 1 文件） |
| 37 | [#273](https://github.com/yellowpeachxgp/day-in-school/pull/273) | CI 根治 (3/3) | `test/cis-settings-securekey-snapshot-isolation-fix` | `4adab425` | `a0c8cfd7` | 根治 `SecureKeyInputTest` 污染 Robolectric Compose 快照调度引发的 `AppNotIdleException`（纯测试 1 文件） |
| 38 | [#268](https://github.com/yellowpeachxgp/day-in-school/pull/268) | `N-07` | `feat/cis-n07-ai-service-ui` | `4012a8c9` | `05c2edbc` | D9 双审；AI 服务配置页与发送预览页视觉/无障碍/D3 隐私精修（HTTPS、脱敏计数、不播报明文 Key） |
| 39 | [#272](https://github.com/yellowpeachxgp/day-in-school/pull/272) | `N-03` | `feat/cis-n03-academic-term-period-matrix` | `5820cbcb` | `3eba3abe` | `#24` 教务设置拆分（`SettingsAcademicSection` 1,283→488 行）、`#12` 提示条精修、`#22` 批量平移与 TalkBack 步进矩阵 |

#### E. 阶段 N Wave 3 收口与 R1/R2 双人独立终验（5 PR）

| 序 | PR | 卡号/主题 | 分支 | 结果 SHA | 合并 SHA | 关键交付与验证要点 |
|---:|---|---|---|---|---|---|
| 40 | [#274](https://github.com/yellowpeachxgp/day-in-school/pull/274) | Wave 2 文档与草稿校准 | `docs/cis-stage-n-wave2-sync-and-replies` | `3a537aa0` | `db356b26` | 同步 Wave 2 全量台账并按实码逐项校准 `issue-replies.md` 36 条草稿（含 `#12`/`#22`/`#24`/`#31`/`#36`/`#37`/`#39`/`#42`/`#43`，D13 仅草稿） |
| 41 | [#275](https://github.com/yellowpeachxgp/day-in-school/pull/275) | **`N-13c`** | `feat/cis-n13c-a11y-baseline-closure` | `a46e41ec` | `cc144a85` | D9 双审；补齐 `XPeachIconButton`/`XPeachFeedbackBanner`/`XPeachSearchField` 48dp 热区与 4 主题 WCAG AA 守护；新增 `ui-token-check --all-ui` 并接入 Android CI；`baseline.txt` 清零收紧（16→5 条非 UI）；同步 11 模块 196 张基线并清理 `SettingsThemeRouteSection` 142 行死 import |
| 42 | [#276](https://github.com/yellowpeachxgp/day-in-school/pull/276) | **阶段 N R1 终验归档** | `docs/cis-stage-n-final-acceptance` | `1bf819a0` | `c29577c7` | `cc144a85-cdd1b50a` 首验诚实判不通过：全产品/界面/CI 全绿，唯一阻断为 `R0-6` 204 张新增 PNG `IDAT` 证据未登记（0 源码命中） |
| 43 | [#277](https://github.com/yellowpeachxgp/day-in-school/pull/277) | `R0-6` PNG 证据补录 | `chore/cis-secret-scan-stage-n-png-evidence` | `a6e09e37` | `cc2b0ffb` | D9 双审；纯证据文件变更（零代码/测试改动），CRC-32 校验补录 204 张 PNG（243 blob）共 358 条 `image-data` 事件（531→889 条），使 `R0-6` 净新增待分类严格归零 |
| 44 | [#278](https://github.com/yellowpeachxgp/day-in-school/pull/278) | **阶段 N R2 双人终验** | `docs/cis-stage-n-r2-final-acceptance` | `d4085c95` | `0a04443e` | `cc2b0ffb-cdd1b50a` Primary + Secondary **100% 一致「全部通过」**（R0 7/7、C01–C28 28/28、I43 28/28、界面与性能专项 6/6 全过） |

#### F. 晨间交付归档与 `v0.21.0` 正式发版（2 PR）

| 序 | PR | 卡号/主题 | 分支 | 结果 SHA | 合并 SHA | 关键交付与验证要点 |
|---:|---|---|---|---|---|---|
| 45 | [#279](https://github.com/yellowpeachxgp/day-in-school/pull/279) | 阶段 N 晨间报告与发版草稿 | `docs/cis-morning-report-n` | `171810fa` | `4a48f040` | 合入初版 `MORNING_REPORT_N.md`、终态 `TASKBOARD.md` 与 `v0.21.0-release-notes-draft.md`，过 `<devbox>` `secrets`（0 findings）后以 D8 `--merge` 合入 |
| 46 | [#280](https://github.com/yellowpeachxgp/day-in-school/pull/280) | **`v0.21.0` 正式发版** | `release/v0.21.0` | `519e54ff` | `50e8e8ff` | 升级 `version.properties` 至 `0.21.0` / `versionCode 2100`、更新 `RELEASE_NOTES.md` 顶部发版说明、归档并脱敏 `task-notes/campus/release/v0.21.0-HANDOFF.md`（修复 Devin Review 提示的物理路径暴露）；通过 `<devbox>` `android-full`（255s）与 `secrets`（0 findings）、托管 CI 4/4 全绿（[Run 46972906798](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46972906798)）及独立审阅 APPROVE 后以 `--merge` 合入；合后 `main` push CI（[Run 46975092507](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975092507)）全绿；在 `50e8e8ff` 上创建附注标签 `v0.21.0`（Tag SHA `36e69ff7`）并经 `workflow_dispatch` [Run 46975933281](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975933281)（5m48s）正式签名发布，11/11 资产与签名证书逐字节一致 |

---

## 3. 两次双人终验结论、实测指标与报告路径

### 3.1 阶段 S R4 与阶段 N R1 / R2 终验总览对比

| 轮次与冻结成对 SHA | PR / 合并 SHA | 双人判定 | R0 回归 | C01–C28 | I43 §5 | 阶段 N 界面与性能 | 归档报告路径 |
|---|---|---|---|---|---|---|---|
| **阶段 S R4**<br>`d1bcbf6c` / `cdd1b50a` | [#249](https://github.com/yellowpeachxgp/day-in-school/pull/249)<br>`c836fa7c` | **双人 100% 一致全部通过**（自动签收进入阶段 N） | **7/7**（393 XML / 2,755 测试 `0/0/0`；33/33 迁移；16 Roborazzi 208 PNG；Cloud 449/449 + PG 8/8；双托管 A1 绿） | **28/28** | **28/28**（AC-35 双冷 OCI 跨人一致 & 双冷 APK `4b5be362...`；AC-43 8/8） | —（阶段 S 不适用） | [ACCEPTANCE.md](acceptance/d1bcbf6c410c248017b5cddd64c76ab35518e7e1-cdd1b50a03d19cd93a4ee88cdab3d82eb996d138/ACCEPTANCE.md) · [SECOND-REVIEW.md](acceptance/d1bcbf6c410c248017b5cddd64c76ab35518e7e1-cdd1b50a03d19cd93a4ee88cdab3d82eb996d138/SECOND-REVIEW.md) |
| **阶段 N R1**<br>`cc144a85` / `cdd1b50a` | [#276](https://github.com/yellowpeachxgp/day-in-school/pull/276)<br>`c29577c7` | **首验诚实不通过**（唯一阻断：`R0-6` 204 张新增 PNG `IDAT` 证据未登记；0 源码命中/0 秘密泄漏；PR `#277` 闭环） | 6/7（`R0-6` 净增 +90 组 / +358 次 PNG `IDAT`；其余 6 项全绿） | **28/28** | **28/28** | **6/6** | [ACCEPTANCE.md](acceptance/cc144a85-cdd1b50a/ACCEPTANCE.md) |
| **阶段 N R2**<br>`cc2b0ffb` / `cdd1b50a` | [#278](https://github.com/yellowpeachxgp/day-in-school/pull/278)<br>`0a04443e` | **双人 100% 一致全部通过**（`MOCK_TESTED` 全绿；真机项 6 类单列 `DEVICE_TESTED 待用户`） | **7/7**（454 XML / 3,458 测试 `0/0/0`；43/43 迁移含 `V02023` 10/10；21 Roborazzi 630 PNG；Cloud 449/449 + PG 8/8；双托管 A1 绿；双仓全史 `netNewOpen=0/0`） | **28/28**（二验独立直跑 ≥22/28 = 78.6%） | **28/28**（安全 14/14 双跑；AC-35 双冷 OCI 跨人逐字节一致 `e902c229...` & 双冷 APK `c5c0a395...`；AC-43 8/8） | **6/6**（`ui-token-check` 481/956 全 `0/0/0`；630 PNG 0 diff；32 套件 348 语义测试；12 组双人目视抽检；性能 10 项对比完整归因） | [ACCEPTANCE.md](acceptance/cc2b0ffb-cdd1b50a/ACCEPTANCE.md) · [SECOND-REVIEW.md](acceptance/cc2b0ffb-cdd1b50a/SECOND-REVIEW.md) |

### 3.2 阶段 N R2 核心实测账本（`cc2b0ffb` / `cdd1b50a`）

1. **R0 全量回归（7/7 双人一致通过）**：
   - `R0-1` Android 冷全量（`clean` + C19 三项 TLS/CONNECT 探针 `0`/`1`/`403` + `android-full` 2,503s）：阶段一 `3658 actionable tasks: 3658 executed`（`0 FROM-CACHE`，可执行任务 `0 UP-TO-DATE`），阶段二纯 JVM `--no-build-cache` 19/19 `:test` 实跑（`0 FROM-CACHE`）；57 模块（53 实跑 + 4 无单测源码 `:widget:{nextclass,today,timeline,week}`）产出 **454 份 JUnit XML、3,458 项单测（`0` 失败 / `0` 错误 / `0` 跳过）**；`lintDebug` 38/38 模块 0 Error（237 Warning）、`lintRelease` 38/38 模块 0 Error（217 Warning）；双 APK 产出；`dep-check` PASSED（57 模块 / 237 边 / 0 违规 / 0 警告）；`file-line-gate` 相对冻结 `main` **`FAILED 0 / WARNING 0 / INFO 0`**（1,672 文件，基线仅余 5 条阶段 S 非 UI 条目）；C19 回环实跑 1/1 + 10/10 HTTP 200；二验独立无缓存重跑 24 模块（266 XML / 2,007 项测试）+ 8 个高危 Roborazzi 模块，与首验重叠 266/266 套件零差异；
   - `R0-2` Room 迁移链（v4 → v15）：**43/43** 全通过（含线上 `v0.20.23` 覆盖升级专项 **`V02023UpgradeToV15MigrationTest` 10/10**、`UniversalDatabaseMigrationChainTest` 13/13、`UniversalDatabaseMigrationTest` 15/15、`ExportedRoomSchemaConsistencyTest` 1/1、`VaultMigration12SqlTest` 1/1、`ReminderDatabaseMigrationTest` 3/3），双人必重跑一致；
   - `R0-3` Cloud 严格全量 + 真实 PostgreSQL（48s）：`npm test` **449/449**（0 fail / 0 skip）、真实 PostgreSQL (`postgres:17-alpine`) **0004–0011 8/8 `VERIFIED_OK`**、后置 `contract:check` **10/10**、残留 `cis-*` 容器与卷均为 `0`，双人必重跑一致；
   - `R0-4` 双仓 `contracts/` 一致：双 `exit 0`，**91/91** 契约逐字节一致（Git 树 `c19622a6...`），OpenAPI 3.1.2 182 active / 0 planned / 12 reserved（501 `FEATURE_NOT_ENABLED`）；
   - `R0-5` 两仓托管 `push` CI Attempt 1 双绿：Android `cc2b0ffb`（[runs/46807693331/attempts/1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46807693331/attempts/1)，3/3 jobs、38/38 steps `success`）与 Cloud `cdd1b50a`（[runs/46686167833/attempts/1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46686167833/attempts/1)，1/1 job、12/12 steps `success`），0 重试；
   - `R0-6` 双仓工作树 + 全史秘密扫描：工作树双 `exit 0`（Android 2,144 文件 `0 findings` / Cloud 330 文件 `0 findings`）；冻结全史同密钥逐指纹对比相对 R4 `d1bcbf6c` / R2 `993c92c4` 双仓均 **`netNewOpenGroups = 0, netNewOpenCount = 0`**（`exact_open_fingerprint_maps_equal = true`，Android 批准证据 SHA-256 `2df063ca...` 覆盖 889 条事件）；
   - `R0-7` 既有功能零回归：全套自动回归全绿，真机项单列 `DEVICE_TESTED 待用户`。
2. **I43 §5 插件专项（28/28 双人一致通过）**：
   - 安全类 `AC-11`–`AC-24`（14/14）与阶段 N `N-12` 重点 `AC-31`/`AC-32`/`AC-33`（49 图硬锁 + 15 `stage-n` 图、6 槽 × 4 态、权限差异弹窗与无手填入口）双人两端独立实跑一致通过；
   - **`AC-35` 双冷产物跨人一致**：
     - Cloud 双冷 OCI：A/B `0 CACHED` 且首验与二验独立构建的 tar SHA-256（**`e902c22973d644aa8aafaa2983c65cbb7ddbb06c310032796601931722087f98`**，`62,150,144` B）、manifest（`sha256:089a8e7eaa065ed1b0417d91ea6cc39e0afc5ffed605a882805d5086245673bd`）、config（`sha256:92ef5982...`）与全部 8 layers **跨人 100% 逐字节一致**；非 root `discloud`（`100:101`）`--network none --read-only` 15 步生命周期 PASS，残留全 `0`；
     - Android 双冷 Debug APK（无内容包公钥环境变量）：A == B（**`c5c0a395975f8bd391ed0ed1ac58d388e7c064fa985a84fd028dfedc4dff20d6`**，`173,896,588` B，329/329 ZIP 条目逐项一致，`trusted-publishers.json == "{}"`，`apksigner` `0`/`0`，`src/main` 特判 0 命中）；
   - **`AC-43`**：空目录提取 `docs/PLUGIN_SDK_GUIDE.md` §10 脚本块实跑 8 步 CLI（`doctor` 11 PASS / 0 WARN / 0 FAIL、`pack` 1,680 B、`verify` 通过）全部 `exit 0`。
3. **阶段 N 界面与无障碍专项（6/6 双人一致通过）**：
   - **`ui-token-check` 全仓 0/0/0**：自测 15/15；`--strict-a11y --all-ui`（481 文件）与 `--all-ui --no-exempt`（481 文件）、默认（151 文件）及全仓非 `core/designsystem` 主源码 **956 文件（含 `--no-exempt`）**全部 **`0 errors / 0 warnings / 0 exempt`**（从阶段 N 前 3,120 项违规清零，并已硬化接入 Android CI）；
   - **21/21 模块 630 张黄金 PNG 0 diff**：从阶段 S R4 的 16 模块 208 图增至全仓 21 模块 **630 图**（消除全部零图模块），12 组必抽视觉清单由首验（36 张）与二验（32 张）亲眼 `read_file` 互补抽检 100% 通过；
   - **4 主题 × 深浅 WCAG AA 对比度 + `LocalReducedMotion`**：`HautBlueThemeSchemeTest`（3）、`HautBlueIssue14RegressionTest`（2）、`DesignSystemAccessibilitySemanticsTest`（15）、`LiquidGlassThemeSdkTest`（4）全绿；
   - **无障碍语义测试总账**：全仓 **32 个** `*Accessibility*Test` / `*Semantics*Test` 套件、**348 项**测试 `0 failed / 0 errors / 0 skipped`。

### 3.3 `StageNPerformanceBenchmarkTest` 阶段 N 前后 10 项指标对比表

> **诚实环境标注（`AUTO-053`）**：`ENV=devbox-robolectric-jvm (no-kvm-emulator; Macrobenchmark pending kvm group)`。本表为 `<devbox>` 单核无缓存 Robolectric JVM 回归对比，**不冒充真机或模拟器 AndroidX Macrobenchmark**；真机 TTID / TTFD / 掉帧率单列 `DEVICE_TESTED 待用户`。

| 指标 (`metric`) | 样本 `n` | 防退化 P95 上限 (ms) | 阶段 N 前 P50 / P95 (`f0752dcd`) | R2 首验 P50 / P95 (`cc2b0ffb`) | R2 二验独立 P50 / P95 (`cc2b0ffb`) | 变化与双人交叉判定 |
|---|---:|---:|---:|---:|---:|---|
| `cold_start_today_ms` | 9 | 5,000 | 76.24 / 86.86 | 104.73 / 161.28 | 118.47 / 165.62 | 仅占上限 3.3%；冷测量增幅见 §6.3 归因说明，通过 |
| `cold_start_timetable_ms` | 9 | 5,000 | 41.77 / 55.83 | 44.06 / 84.34 | 49.99 / 89.50 | 仅占上限 1.8%；中位数温和，尾峰见 §6.3 归因，通过 |
| `cold_start_grades_ms` | 9 | 5,000 | 47.79 / 53.95 | 58.36 / 85.85 | 56.66 / 63.63 | 二验 P95 仅 +9.68ms（≤20ms），印证首验尾峰属 JVM 抖动；通过 |
| `today_scroll_frame_ms` | 40 | 1,000 | 0.25 / 1.07 | 0.40 / 0.70 | 0.41 / 0.75 | **P95 优于阶段 N 前（-29.9% ~ -34.6%）**，无滚动卡顿；通过 |
| `today_scroll_swipe_ms` | 4 | 5,000 | 19.57 / 22.65 | 23.71 / 33.87 | 24.46 / 72.25 | P50 23.7–24.5ms 稳定，二验 n=4 末次单样本 GC 尾峰 72.25ms（占上限 1.4%）；通过 |
| `global_search_100_scroll_frame_ms` | 50 | 1,000 | 0.21 / 2.75 | 0.29 / 3.11 | 0.33 / 2.88 | P95 +4.7% ~ +13.1%，单帧均值 <1ms；通过 |
| `global_search_100_scroll_swipe_ms` | 5 | 5,000 | 44.11 / 62.34 | 48.37 / 67.43 | 50.41 / 71.89 | P95 +8.2% ~ +15.3%，占上限 1.4%；通过 |
| `theme_light_to_dark_today_ms` | 9 | 3,000 | 22.58 / 27.35 | 32.96 / 39.17 | 36.91 / 43.86 | P95 增量 ≤16.5ms，占上限 1.5%；通过 |
| `font_scale_1x_to_2x_today_ms` | 9 | 3,000 | 14.32 / 32.09 | 27.68 / 53.28 | 26.32 / 36.03 | 二验 P95 仅 +3.94ms（≤20ms），无异常持续重组；通过 |
| `theme_dark_font_2x_grades_ms` | 7 | 3,000 | 20.36 / 22.65 | 23.90 / 30.77 | 25.23 / 27.25 | P95 增量 ≤8.1ms，占上限 1.0%；通过 |

---

## 4. 自主决策清单（待用户复核）

全部决策原文与依据均登记于 [DECISIONS.md](DECISIONS.md)，按「计划推荐默认 → 与已决事项一致 → 对隐私和数据更保守」原则裁定，**全部待用户复核确认**（用户推翻任一条时追加新决策，不改写原记录）：

### 4.1 阶段 N 新增核心自主决策（`AUTO-051`–`AUTO-053`）

| 编号 | 日期 | 核心结论 | 依据与当前状态 |
|---|---|---|---|
| **`AUTO-051`** | 2026-12-02 | 生产 Cloud 仍停留在 `ee8687d`：① 通过 `UCR-003`（PR `#246`）为 W4 社区三端、W5 内容包目录与 W4-12 E2EE 同步实现旧版 `404 Route not found:` / `501` 优雅降级及启用前只读探活（零误写 `consents`）；② **严格保留 W0-11 显式全局解绑 fail-closed（`AUTO-047`）**，不对旧版 Cloud 弱化校验；③ 在阶段 N 双人终验全部通过后**暂停打 `v0.21.0` 标签**，交用户先部署新版 Cloud（`cdd1b50a`，含 SQL `0005`–`0011`）或明确确认后再放行正式发版。 | `NEON_TAKEOVER.md` §5、D12、`AUTO-047`、生产只读核查实据（2026-12-02T01:08:18Z & 10:00:33Z）；**已于 2026-12-03 随生产 Cloud 升级至 `cdd1b50a` 放行 `v0.21.0` 正式发版，原决策仍待用户复核** |
| **`AUTO-052`** | 2026-12-02 | 阶段 N 按「目录/文件级零重叠」切分为四波次（Wave 0–3），将 `N-02`/`N-04`/`N-13` 拆为细粒度零冲突子卡并分两批对齐 17 个 `feature/*` 测试构建依赖；`feature/settings` 8 卡并行各自独占 `strings_settings_*.xml` 与 `*RoborazziTest.kt`；Wave 1/2 禁改 `baseline.txt`（由 Wave 3 `N-13c` 独占清零）；增补 `UCR-001/002/003` 均走 D9 双审；严守 D4 待阶段 S R4 签收后合入 `main`。 | `MASTER_PLAN.md` §12/§15、`tools/ui-token-check` 全仓盘点、`AUTO-011/023/035`；**已全部执行完毕，待用户复核** |
| **`AUTO-053`** | 2026-12-02 | `<devbox-user>` 暂未加入 `kvm` 组且无模拟器镜像，暂无法跑真机/模拟器 Macrobenchmark；阶段 N 改以独立 `StageNPerformanceBenchmarkTest`（PR `#244`）在 `<devbox>` 实测前后 10 项指标并强制标明 `ENV=devbox-robolectric-jvm (no-kvm-emulator; Macrobenchmark pending kvm group)`，真机/模拟器 Macrobenchmark 诚实单列 `DEVICE_TESTED 待用户`。 | `MASTER_PLAN.md` §14.3/§15/§16、`AGENTS.md` §6、D5/D16；**生效并已完成 R2 双人复跑，待用户复核** |

### 4.2 阶段 S 自主决策与流程自纠汇总（`AUTO-001`–`AUTO-050`、`PROC-001`，全部待用户复核）

| 分类 | 涵盖编号 | 核心裁决摘要（详情见 [DECISIONS.md](DECISIONS.md)） |
|---|---|---|
| 基础设施、门禁与测试稳态 | `AUTO-001`、`AUTO-006`、`AUTO-010`、`AUTO-015`、`AUTO-017`、`AUTO-031`、`AUTO-032`、`AUTO-039`、`AUTO-046`、`AUTO-050` | Bootstrap 前置与补偿门禁；无依赖 Cloud 跳过 `npm ci`；`file-line-gate` 排除 `contracts/**`；`feature:map` 禁用工具链竞态单项 lint（`MultipleAwaitPointerEventScopes`）待 AGP/Compose 升级复评；夜间限流期降并发；`cis-gate android` 对齐全模块 lint；固定虚拟帧稳定加载态截图；C19 合成回环配方 |
| D16 隐私补救与扫描边界 | `AUTO-003`、`AUTO-004`、`AUTO-005`、`AUTO-007`、`AUTO-008`、`AUTO-009`、`AUTO-018` | 公开仓库统一去标识化；旧 INF-01/acceptance 分支二次干净重建并如实披露已关 PR 公开 diff 残留；本机 Mac worktree 路径不作 D16 秘密；合成验收 fixture 精确 allowlist |
| 拆分、热点边界与架构接缝 | `AUTO-002`、`AUTO-011`、`AUTO-013`、`AUTO-014`、`AUTO-019`、`AUTO-023`、`AUTO-026`、`AUTO-027`、`AUTO-034`、`AUTO-035`、`AUTO-036`、`AUTO-043`、`AUTO-044`、`AUTO-045`、`AUTO-048` | `W0-09` 独占 `issue-replies.md`；`CampusRepository` 分批拆分与收官压缩；最小接缝授权（W0-02/W0-08/W0-10/W5-07）；`W0-06b` 地图纯搬移暂不 VM 化；`W1-03`/`W1-03b` 拆分与共享 outbox 类型权威；`W3-03` 手录候选班本地沙盘 |
| 契约演进与 Room 编号分配 | `AUTO-012`、`AUTO-020`、`AUTO-021`、`AUTO-022`、`AUTO-024`、`AUTO-025`、`AUTO-028`、`AUTO-029`、`AUTO-037`、`AUTO-040`、`AUTO-041`、`AUTO-042`、`AUTO-049` | 成对契约循环依赖以字节一致 + 合入后双仓 `contracts` 强制补偿闭环；`planned → active` 原子翻转；跨端运行时校验取最严合理解释；按 D14 暂缓无消费方 Room 版本并将 W5-01/02 已安装内容包登记分配至 Room v15 |
| 安全、隐私与流程自纠 | `AUTO-016`、`AUTO-030`、`AUTO-033`、`AUTO-038`、`AUTO-047`、`PROC-001` | FIRE 闭区间 `[fireAt, expiresAt]`；忙闲共享严格自服务（仅本人可改）；凭据异步清洗竞态独立先行修复；社群成员信封不落地缓存；W0-11 普通换号家族退出 + 显式全局解绑前置校验 fail-closed；`PROC-001` 诚实披露 CT-01..05 早期单审程序瑕疵并已完成独立补查 |

> 另：前期已获用户明示批准的指示（`USER-2026-11-27-I43`、`USER-2026-11-29-I43-AC02`、`USER-2026-11-29-I43-AC34`、`USER-2026-11-29/30-R06*` 4 组 26 次停用历史标识单列风险、`USER-2026-11-30-W507` 模拟贡献 PR、`USER-2026-12-01-NEON-TAKEOVER`）均严格按批准口径落盘并在 R2 双人终验中逐项复核。

---

## 5. UI 契约变更请求（UCR-001 / UCR-002 / UCR-003）及落地结果

全部 3 项状态层修订均严格遵循 `MASTER_PLAN.md §15`（先登记 `task-notes/campus/ui-change-requests/`，再由独立子代理实现并通过 **D9 双独立审阅**，零改动 Room Schema、`contracts/` 与 Cloud 代码）：

| 编号 | 文档路径 | PR / 结果 SHA / 合并 SHA | D9 双审 | 状态层变更摘要 | 下游 UI 消费与影响范围 |
|---|---|---|---|---|---|
| **`UCR-001`** | [UCR-001-automation-dryrun.md](ui-change-requests/UCR-001-automation-dryrun.md) | [#240](https://github.com/yellowpeachxgp/day-in-school/pull/240)<br>`a268f489` → `8d65ea7f` | **2 位独立审阅全通** | `AutomationUiState` 纯增量追加 `latestDryRun: AutomationRun? = null`、`AutomationUiAction.ClearDryRun`，在草稿变更/保存/删除/切页时自动清理并防并发迟到回写 | 解锁 **`N-05`**（[#253](https://github.com/yellowpeachxgp/day-in-school/pull/253)）可视化试运行详情面板（条件评估 `Certainty`、失败原因与证据、动作风险分级、`SIMULATED` 徽章），R2 终验 `AutomationScreenRoborazziTest` 18/18 与语义 12/12 全绿 |
| **`UCR-002`** | [UCR-002-inbox-source-spans.md](ui-change-requests/UCR-002-inbox-source-spans.md) | [#240](https://github.com/yellowpeachxgp/day-in-school/pull/240)<br>`a268f489` → `8d65ea7f` | **2 位独立审阅全通** | `InboxProposalUiModel` 纯增量透传 `sourceSpans: List<TextSpan> = emptyList()`（直接复用 `:core:inbox` 权威类型），覆盖 `PENDING`/预览失败/`APPLIED`/`IGNORED` 全态 | 解锁 **`N-06`**（[#266](https://github.com/yellowpeachxgp/day-in-school/pull/266)）原文与抽取字段颜色 + 编号 `[1]/[2]/[3]` + 下划线三重对照高亮及跨日/补日期交互，R2 终验 `InboxScreenRoborazziTest` 18/18 与语义 14/14 全绿 |
| **`UCR-003`** | [UCR-003-legacy-cloud-degradation.md](ui-change-requests/UCR-003-legacy-cloud-degradation.md) | [#246](https://github.com/yellowpeachxgp/day-in-school/pull/246)<br>`08e98890` → `cf22a892` | **2 位独立审阅全通** | ① W4 社区三端与 W5 内容包目录对旧版 Cloud `404 Route not found:` / `501` 优雅映射纯中文 `UNSUPPORTED`（保留已安装可信内容包只读验签回退，绝不误判业务 `GROUP_NOT_FOUND`/`PLACE_NOT_FOUND`）；② W4-12 E2EE 同步在密钥生成/落盘/`POST /api/v1/me/consents` 前强制只读探活 `GET /api/v1/sync/devices`（未启用即中止且零写入）；③ **严格未触碰并保持 W0-11 fail-closed（`AUTO-047`）** | 解锁 **`N-04a`**（[#259](https://github.com/yellowpeachxgp/day-in-school/pull/259) 备份同步降级）、**`N-02e`**（[#254](https://github.com/yellowpeachxgp/day-in-school/pull/254) 内容包目录降级）与 **`N-09`**（[#262](https://github.com/yellowpeachxgp/day-in-school/pull/262) 社区三端降级），全路径在 R2 终验与双人 PNG 目视抽检中均确认纯中文无英文报错泄漏 |

---

## 6. `v0.21.0` 正式发版完成与资产/证书核验账本、未解决问题与风险

### 6.1 生产 Cloud 升级至 `cdd1b50a` 就绪复核与 Cloud 收尾维护（`AUTO-051` 阻断解除）

- **前期暂停脉络（历史留证）**：`2026-12-02T01:08:18Z` 与 `2026-12-02T10:00:33Z`（UTC）公网只读核查确认生产 Cloud 当时仍停留在 `ee8687d`（`/readyz` 仅含迁移 `0001..0004`、`/api/v1/boards` 返回 `404`、`openapi_ops = 97`、`has_logout_precond = false`）；因 W0-11 显式全局解绑严格保持 fail-closed（`AUTO-047`），当时依 `NEON_TAKEOVER.md` §5 与 `AUTO-051` 暂停 `v0.21.0` 打标。
- **生产 Cloud 升级完成（Opus 执行，交接后全程未再触碰生产 Cloud）**：
  - 在用户授权下，Opus 于 `2026-12-03 04:57（+08）` 将生产 Cloud 从 `ee8687d` 升级至 `cloud-in-school` `main` **`cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`**（详见 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) §1；停机 68ms 排空持久化并留存成套冷备）。
- **neon 公网只读复核实证（`2026-12-02T21:08:03Z` UTC，零写入）**：
  - `GET /readyz`：HTTP `200` `READY_OK`，`migrations_applied` 已齐备 `0001_initial_campus_cloud`–`0011_plugin_security_foundation` 共 **11 项**，`redis_buffer.connected=true`；
  - `GET /api/v1/boards`：HTTP `501` `FEATURE_NOT_ENABLED`（D2 预留端点生效）；
  - `GET /api/v1/openapi.json`：`registered_operations=182`（共 194 操作含 reserved 路由）。
- **脱敏回滚与目录边界（严守 D16，真实路径仅存于生产机不入库）**：
  - 升级前成套备份目录：`<prod-backup-dir>`（含停机后状态数据快照、旧代码 `ee8687d` 与旧目录树、systemd 单元/环境配置及 `SHA256SUMS`）；
  - 新版本目录：`<prod-release-dir>`；运行目录：`<prod-deploy-root>`（以 `<prod-deploy-root>/RELEASE_COMMIT` 为准，原 `.git` 已归档至 `<prod-backup-dir>`）；路径映射记录于生产机 `<prod-last-deploy-env>`；本次部署包：`<prod-deploy-tarball>`；
  - 回滚红线：旧代码不能直接接管含新写入字段的新快照；回滚前先停 API 并备份对账，任何时候只能有一个 API 写者。
- **Cloud 仓库收尾维护 PR（不触碰生产机，零运行代码/契约变动）**：
  - [Cloud #59](https://github.com/yellowpeachxgp/cloud-in-school/pull/59)（`test/cis-future-plan-flow-clock-fix`，Head `3c016ed6` → Merge SHA `62f9663a68a07cf22812f1c896844a8f05e3eedf`）：纯测试修复 `tests/future-plan-flow.test.mjs`（`+12/-8`，冻结模拟时钟避免随真实日期超过 7 天过期，零弱化业务断言）；`<devbox>` `CIS_REQUIRE_POSTGRES_MIGRATIONS=1` `cloud` 449/449 + PG 0004–0011 8/8 + `contract:check` 10/10 全绿、`secrets` 0 命中、独立审阅 APPROVE、托管 CI 全绿后合入；
  - [Cloud #58](https://github.com/yellowpeachxgp/cloud-in-school/pull/58)（`docs/cis-operations-0011-update`，Head `cbf1bc56` → Merge SHA `1a6524b306779311e1c4e6d03a8e9965bf8c151c`）：补齐 `docs/OPERATIONS.md` 的 0001–0011（22 文件）迁移清单、`/readyz` 核验、`RELEASE_COMMIT`、四服务说明与脱敏升级/回滚红线；`secrets` 0 命中、独立审阅 APPROVE，于 `#59` 合入后以 `--merge` 合入；
  - 合入后 `cloud-in-school` `main`（`1a6524b3`）托管 CI（[Run 46975284852](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46975284852)，1m0s）全绿通过；生产 Cloud 保持运行 `cdd1b50a` 未再变动。

### 6.2 `v0.21.0` 正式发版完成与资产/证书核验账本

| 核验项 | 状态 | 实证参数与结果 |
|---|---|---|
| 发版 PR 合入与双门禁 | **已合并全绿** | PR [#280](https://github.com/yellowpeachxgp/day-in-school/pull/280)（`release/v0.21.0`，Head `519e54ff75aa860790c781c6a114d61da36b2668` → D8 Merge SHA **`50e8e8ff1f93162fe9516790bb85b43fc20d0b3e`**）：升级 `version.properties` 至 `0.21.0` / `versionCode 2100`、更新 `RELEASE_NOTES.md` 顶部说明、归档并脱敏 `task-notes/campus/release/v0.21.0-HANDOFF.md`（修复 Devin Review 提示的物理路径暴露）；`<devbox>` `android-full`（255s）与 `secrets`（0 findings）全绿、托管 CI 4/4 全绿（[Run 46972906798](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46972906798)）、独立审阅 APPROVE 后以 `--merge` 合入；合后 `main` push CI（[Run 46975092507](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975092507)）全绿；线上 `v0.20.23` 覆盖升级 `V02023UpgradeToV15MigrationTest` 10/10 + Room v4→v15 43/43 已于 R2 冷跑全绿 |
| 附注标签与发版工作流 | **全部步骤成功** | 附注标签 `v0.21.0`（Tag 对象 SHA **`36e69ff7d481fe6777a44c8f38318b5bcc23a3d7`** → 指向合并提交 `50e8e8ff1f93162fe9516790bb85b43fc20d0b3e`）。首推触发 [Run 46975221214](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975221214) 因 Robolectric 从 Maven Central 下载依赖发生瞬态 `HttpURLConnection` `IOException`（与 PR `#280` 首次 CI 同因）失败；严守交接红线**未删 tag 重打**，改用 `workflow_dispatch`（`tag_name=v0.21.0`）触发 **[Run 46975933281](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975933281)**（耗时 5m48s），全部步骤成功完成 |
| GitHub Release 发布状态 | **100% 通过** | 名称：`日在校园 v0.21.0（Android 12–16）`；URL：https://github.com/yellowpeachxgp/day-in-school/releases/tag/v0.21.0 （`isDraft=false`、`isPrerelease=false`、`publishedAt=2026-12-02T21:40:47Z`） |
| Release 全部资产清单（11/11） | **11 项齐全** | `day-in-school-v0.21.0-release.apk`（`150,746,233` B）、`day-in-school-v0.21.0-debug.apk`（`173,896,588` B）、`SHA256SUMS.txt`、`APK_SIGNATURE.txt`、`VERSION.txt`、`SOURCE_COMMIT.txt`、`SOURCE_ARCHIVE_URL.txt`、`RELEASE_NOTES.txt`、`LICENSE`、`LICENSES.tar.gz`、`THIRD_PARTY_NOTICES.md` |
| 实下载双 APK 摘要校验 | **两项全 `OK`** | 实下载执行 `shasum -a 256 -c SHA256SUMS.txt` 两项全 `OK`：<br>• `day-in-school-v0.21.0-release.apk`：`6af9d15c1f9d1f1fc4cc0d1264066b5bc92045053dc2f5b852c1004af43dc39a`<br>• `day-in-school-v0.21.0-debug.apk`：`41a2f9b54740e2d786193d92cd0f240d6077ad9b9be7abcffe8b24fac77256e9` |
| 元数据文件核验 | **一致** | `VERSION.txt`：`VERSION_NAME=0.21.0` / `VERSION_CODE=2100`；`SOURCE_COMMIT.txt`：`50e8e8ff1f93162fe9516790bb85b43fc20d0b3e` |
| 正式签名证书核验（`APK_SIGNATURE.txt`） | **与 `v0.20.23` 逐字节一致** | APK Signature Scheme v3 验证通过、1 signer、`CN=HAUT Campus Assistant, OU=Mobile, O=HAUT, L=Zhengzhou, ST=Henan, C=CN`（RSA 2048，无 `CN=Android Debug`），证书 SHA-256 为 **`5fbc46c4e19804ccb1b1fc795f29c91dd3fbbc590ed3509d3fb66cac4dcdd7e8`**，与 `v0.20.23` Release `APK_SIGNATURE.txt` **逐字节一致** |

### 6.3 `DEVICE_TESTED 待用户` 6 大类与未解决问题 / 历史遗留项

1. **`DEVICE_TESTED 待用户` 6 大类（无法在无真机 / 无 `kvm` 环境证明，均未计入通过）**：
   1. 真机通知栏实况外观、Android 16 `ProgressStyle` 与国产厂商 ROM 后台限制下的实况刷新节拍（关联 `#24`、`C01`、`R0-7`）；
   2. 五款系统桌面小组件真机拖拽、最小尺寸与系统 200% 大字号实际刷新渲染（关联 `R0-7`、`C26`）；
   3. 真机 TalkBack 读屏焦点遍历、200% 系统字号真机渲染、4 主题自定义壁纸实机观感，以及 `#6` 地图双指缩放、`#10` 嵩山路真实 GPS、`#18` 桌面图标切换；
   4. 真机或带 `kvm` 模拟器上的 AndroidX Macrobenchmark（TTID / TTFD / 掉帧率，`AUTO-053`）；
   5. 国产厂商 ROM 后台限制下的自动化本地提醒准点性（`C08`）与真机相机扫码定位室内起点（`C23`）；
   6. 线上已发布正式版 APK（`v0.20.23`）真机实机覆盖安装迁移，以及真实学校账号（已登录、非合成环境）只读教务同步与三阶段预约设备联调（未达 `SCHOOL_VERIFIED`）。
2. **性能指标 JVM 波动归因说明**：
   - 在 `ENV=devbox-robolectric-jvm` 单核冷跑下，阶段 N 首验出现 3–4 项 P95 增幅 >+50% 且绝对增量 >20ms（R1 为 `cold_start_today_ms`、`cold_start_timetable_ms`、`font_scale_1x_to_2x_today_ms` 3 项；R2 首验另含 `cold_start_grades_ms` 尾峰），而 R2 二验独立复跑已印证 `cold_start_grades_ms`（63.63ms，+9.68ms）与 `font_scale_1x_to_2x_today_ms`（36.03ms，+3.94ms）回落至 ≤20ms，`today_scroll_frame_ms` P95 反而优于阶段 N 前（-29.9% ~ -34.6%）。
   - 根因：阶段 N 为主视图引入统一 `XPeachPageCanvas` 底幕、48dp 外扩热区、`ProvenanceBadge` 与完整 TalkBack `semantics` 修饰符树，在单核冷 Robolectric JVM 首次组合与 GC/类加载时增加约 25–40ms，远低于 5,000ms 防退化上限且无滚动卡顿或持续重组退化。真机体验需待 `kvm` 模拟器或真机 Macrobenchmark 复核。
3. **承接自阶段 S 与阶段 N 的历史遗留项（非发版阻断，留存交接）**：
   - 视觉微瑕备忘：`dorm` 卡片展示群组角色文本 `我的角色 OWNER`（角色枚举字面量，非可信度裸枚举，可在后续版本汉化润色）；
   - 产品决策：私聊发件箱 `PendingSend` 当前仅存内存态，进程被杀会丢失未确认发送；
   - 云端运维边界：Cloud 按单写者设计（无租约或 fencing，禁止多副本写入）；`FINANCE_SSO_*_VERIFIED` 保持关闭；凭据重加密生产执行需停写与备份窗口；生产机既有 5 个旧绑定需重新授权；
   - 数据与合规待核验：`#5`/`#13`/`#16`/`#17` 缺少校方原始公开清单原件；`W5-06` 首批办事/机会/设施数据包及 5 号楼室内路网均为 `UNVERIFIED` 公开来源草稿；`R02`（OCR）与 `R03`（MET 天气 ToS）许可证待复核；`#11` 公众号 / `#19` QQ 群 / `#20` 小程序运营待决策；旧 BYOK 清除测试历史扫描来源作交接备查（现行主线零命中）；
   - D13 公开草稿：`task-notes/campus/issue-replies.md` 已于 PR `#274` 按 Wave 2 实码校准全部 36 条 OPEN issue（顶部元信息停在 `3eba3abe`，实际公开粘贴前可确认最终版本号与云端同步部署口径）。

---

## 7. 用户待办清单（按优先级排列）

> **已完成（2026-12-03）**：~~原 P0「部署新版 Cloud 至生产机，随后放行 Android `v0.21.0` 发版」~~——生产 Cloud 已由 Opus 在用户授权下升级至 `cdd1b50a` 并经 neon 公网只读复核确认，Android `v0.21.0`（`versionCode 2100`）已随 PR [#280](https://github.com/yellowpeachxgp/day-in-school/pull/280)（`50e8e8ff`）、附注标签 `v0.21.0`（`36e69ff7`）与 [Run 46975933281](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975933281) 正式签名发布并核验 11/11 资产与签名证书逐字节一致，Cloud 收尾维护 PR `#59`/`#58` 已合入且 `main` CI（Run `46975284852`）全绿。

1. **【P0】签收阶段 S R4、阶段 N R2 双人终验与 `v0.21.0` 正式发版结果**：
   - 审阅并签收 [阶段 S R4 双人终验](acceptance/d1bcbf6c410c248017b5cddd64c76ab35518e7e1-cdd1b50a03d19cd93a4ee88cdab3d82eb996d138/ACCEPTANCE.md)（`d1bcbf6c-cdd1b50a`）、[阶段 N R2 双人终验](acceptance/cc2b0ffb-cdd1b50a/ACCEPTANCE.md) / [复核报告](acceptance/cc2b0ffb-cdd1b50a/SECOND-REVIEW.md)（`cc2b0ffb-cdd1b50a`），以及生产 Cloud `cdd1b50a` 升级与 [日在校园 v0.21.0 GitHub Release](https://github.com/yellowpeachxgp/day-in-school/releases/tag/v0.21.0)（`50e8e8ff` / `36e69ff7`）发版核验结果。
2. **【P1】审阅并批复 `task-notes/campus/issue-replies.md` 全部 36 条 OPEN issue 草稿（D13）**：
   - 含 `#12`/`#22`/`#24`/`#43` 等全部 36 条草稿；明确确认哪些 issue 立即回复、加标签或关闭，确认后再由主代理执行公开写操作。
3. **【P1】复核 `task-notes/campus/DECISIONS.md` 中全部 `AUTO-*` 自主决策**：
   - 重点复核阶段 N 新增 `AUTO-051`、`AUTO-052`、`AUTO-053`，及阶段 S `AUTO-001`–`AUTO-050`、`PROC-001`。
4. **【P2】`<devbox>` 运维与安全收尾**：
   - 在 `<devbox>` 将 `<devbox-user>` 加入 `kvm` 组并安装 Android Emulator 与 system-images，解锁真机级 Macrobenchmark（`AUTO-053`）；
   - 按既定安全提醒更换 `<devbox>` root 密码并关闭 SSH 密码登录。
5. **【P2】真机与真实学校账号验收**：
   - 完成 §6.3 所列 `DEVICE_TESTED 待用户` 6 大类真机验证、使用已发布的 `v0.21.0` 正式签名 APK 完成线上 `v0.20.23` 实机覆盖安装、真实学校账号教务只读同步与三阶段预约实机联调，以及第二所学校接入与 `UNVERIFIED` 校园数据人工核验。
6. **【P3 / 可选】生产机临时部署包与 GitHub Web UI 编辑历史清理（运维与 D16 留痕提示）**：
   - 生产机确认无需复用本次部署包后，可按 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) §1 清理 `<prod-deploy-tarball>`（其余回滚目录映射见生产机 `<prod-last-deploy-env>`，严守单写者与回滚前先停写备份对账红线）；
   - 如需彻底消除公开编辑历史痕迹，可在 GitHub Web UI 手动删除 PR `#239` 与 `#240` 首版 PR 正文的编辑历史（正文本身在审阅期间已即时脱敏）。
