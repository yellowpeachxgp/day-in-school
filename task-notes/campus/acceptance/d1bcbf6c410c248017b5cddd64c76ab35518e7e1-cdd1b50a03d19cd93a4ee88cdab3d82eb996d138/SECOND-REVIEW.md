# 阶段 S 第四轮双人终验（第二独立验收与复核报告）

**第二独立验收人结论：全部通过（与第一独立验收人结论 100% 一致；自动验证最高 `MOCK_TESTED`，真机限定项单列 `DEVICE_TESTED 待用户`，不计入通过）。**

本报告由未参与相关修复开发与首验执行的第二独立验收人，在严格冻结成对 SHA（Android `d1bcbf6c410c248017b5cddd64c76ab35518e7e1`、Cloud `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`）上，依照 `MASTER_PLAN.md §14`、`I43.md §5` 及 D1–D16 零容错规范完成两阶段独立验证：

- **Phase 1（独立并行无缓存实跑，独占分支 `acc/cis-s-final-r4-second` 与独占前缀 `cis-r4second-*`）**：
  - **Cloud `R0-3`（全量含真实 PostgreSQL 0004–0011 迁移）**：`CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 退出 `0`（48 秒），`npm test` **449/449 通过 / 0 失败 / 0 跳过**（含 W4-07 TAP #5–#7 游标规范编码回归），`contract:check` **10/10 通过**，真实 PostgreSQL 0004–0011 **8/8 `VERIFIED_OK`**，收尾 PG 容器残留 `0`。
  - **Android 18 模块无缓存实跑（挂独立 C19 回环）**：在 15 个必跑模块（`:core:database`、`:core:vault`、`:core:ai`、`:core:ai-android`、`:core:inbox-ai`、`:core:knowledge`、`:feature:inbox`、`:core:guide-android`、`:core:school-packages`、`:core:ui-runtime`、`:feature:settings`、`:core:campusservices`、`:core:community`、`:feature:teamtime`、`:app`）基础上额外追加 PR #248 变更模块 `:feature:knowledge`、`:feature:timetable`、`:feature:today`，自启独立进程组 `cloud-loopback.mjs` 通过三项 TLS/CONNECT 预检（`0` / `1` / `403`），在 `-Dorg.gradle.caching=false -Dorg.gradle.workers.max=1` 下退出 `0`（543 秒），**18/18 测试任务全部实跑、0 `FROM-CACHE`、198 份 JUnit XML、1,319 项测试全过 / 0 失败 / 0 错误 / 0 跳过**，C19 回环实跑 1/1（1.061s）+ 10 条 HTTP 200 事件，PR #247/#248 全部修复套件零死锁零超时通过，收尾自身进程组与临时目录精准清零。
  - **AC-35 Cloud 双冷 OCI 与非 root 只读 15 步生命周期**：独占前缀 `cis-r4second-ac35-cdd1b50a03`，固定基像 `node:22-alpine`（摘要 `sha256:1314fb30ec37592d5845e5a160d522c0e680972aa534549940b8d73bde88481a`），双冷 A/B 构建均退出 `0` 且 `0 CACHED`，A/B tar 逐字节一致（`62,150,144` 字节，SHA-256 `8190d9815126b834cbe216ba8b071009d7f84dc98199d2d9d5a47bf99e01b057`），底层 OCI manifest（`sha256:52b3b2684db59f9c8824309d74173464964f487622d4b855486999cc071208cb`）、config（`sha256:6cc2872047727e30ce7d0dfacc1773356db9224f291b6ab2f38dda429041783f`）及全部 layers 摘要与首验独立构建 **100% 逐字节一致**；用冻结 `plugin-w605-oci-fixtures.mjs stage` 跑非 root 只读 `--network none` 15 步生命周期全 PASS，容器与镜像残留均为 `0`。
  - **`R0-4` / `R0-5` / `R0-6` 独立实测**：双仓 `contracts` 门禁 `0`/`0` 且 91 份契约逐字节一致（清单 SHA-256 `1124c9dbe84406c3a0906f360b72e9795d73c7ac55642234bbd9a5f55328318a`、12 保留端点 501、0 planned）；GitHub Actions 两仓冻结 `main` push Attempt 1 均 `success`（Android `runs/46723396250` 3/3 jobs、Cloud `runs/46686167833` `verify`）；两仓工作树 `secrets` 退出 `0`/`0`（Android 1,936 文件 0 发现、Cloud 330 文件 0 发现），两仓 `--history` 全史扫描（原生退出 `1`/`1`）匿名命中多重集较 R2/R3 净新增待分类为 **0**。
- **Phase 2（首验全量报告与原始产物独立审计）**：直接读取首验分支 `cafbd100450a7edecc1b3443b99523a745f515c6` 的 [ACCEPTANCE.md](ACCEPTANCE.md) 与 [evidence/final-4.jsonl](evidence/final-4.jsonl)，并在 `<devbox>` 独立重算首验证据归档 `campus://artifacts/cis-final-s-round4-first.guBsy5b4/` 全部原始 XML、Lint XML、Roborazzi 摘要、OCI/APK 文件哈希与日志，确认 **393 份 XML / 2,755 项测试 0 失败 0 错误 0 跳过、124/124 引用测试套件全部存在且全绿、与二验 18 模块重叠的 198 份套件 100% 零差异、全部真机项单列 `DEVICE_TESTED 待用户` 未计入通过**。

## 冻结双仓与独立复核窗口

| 项目 | 冻结 / 实测值 |
|---|---|
| Android (`day-in-school`) `main` | `d1bcbf6c410c248017b5cddd64c76ab35518e7e1`（`HEAD^{tree}` `ff2d254fb011fb79bdba083f1c7d5a7121431ec4`） |
| Cloud (`cloud-in-school`) `main` | `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`（`HEAD^{tree}` `fb71ed2d69aa0e07fd7f0f0ae9d4d67690e3ceaf`） |
| 双仓 `contracts/` Git 树与 91 文件清单 SHA-256 | `c19622a6e25523941948ec102620dc3b1598300c` · `1124c9dbe84406c3a0906f360b72e9795d73c7ac55642234bbd9a5f55328318a` |
| 首验报告提交与归档目录（只读复核） | `cafbd100450a7edecc1b3443b99523a745f515c6` · `campus://artifacts/cis-final-s-round4-first.guBsy5b4/` |
| 二验独占开发机分支（仅推 `<devbox>`） | `acc/cis-s-final-r4-second`（两仓精确指向冻结 SHA，未推 `origin`） |
| 二验独占证据目录与机读索引 | `campus://artifacts/cis-final-s-round4-second.F5r72anm/` · [second-review.jsonl](second-review.jsonl) |
| Phase 1 开跑 / 收尾回读（UTC） | `2026-12-01T19:15:27Z` / `2026-12-01T19:27:18Z`（收尾复核两仓 GitHub 与 `<devbox>` `main` 零漂移） |
| 门前资源与收尾隔离检查 | 无 `PAUSE`；`MemAvailable = 84,124,932 kB`（≥ 24 GiB）；`datapack-contrib.yml` 较 `1caffe1f` 0 改动；收尾 `cis-r4second-*` 容器 0、镜像 0、PG 容器 0、自有回环进程 0 |

[二验开跑回执](campus://artifacts/cis-final-s-round4-second.F5r72anm/freeze/opening.json) · [二验收尾回执](campus://artifacts/cis-final-s-round4-second.F5r72anm/freeze/closing.json) · [首验原件独立审计回执](campus://artifacts/cis-final-s-round4-second.F5r72anm/first-artifact-audit.json)

## 双人一致汇总计数与独立重跑覆盖率

| 维度 | 总数 | 首验通过 | 二验复核通过 | 二验直接独立实跑覆盖 | 不一致 / 失败 / 跳过 | 最终双人判定 |
|---|---:|---:|---:|---|---:|---|
| R0 全量回归（`R0-1`–`R0-7`） | 7 | 7 | 7 | 7/7 全部覆盖（`R0-2`/`R0-3`/`R0-4`/`R0-5`/`R0-6` 全量重跑，`R0-1`/`R0-7` 18 模块 1,319 项 + 全部 393 XML 原件重算） | 0 | **全部通过** |
| 能力矩阵（`C01`–`C28`） | 28 | 28 | 28 | ≥ 18/28（64.3%，远超 §14.3 ≥ 20% 门槛；含全部隐私 `C07`/`C10`/`C27`、全部变更热点 `C03`/`C11`/`C12`/`C13`/`C15`/`C19`/`C22`/`C26`/`C28` 与全部 Cloud 域） | 0 | **全部通过** |
| I43 §5 插件专项（`AC-01`–`AC-43`） | 28 | 28 | 28 | 28/28 全部覆盖（全部安全类 `AC-11`–`AC-24` 14/14 两端独立重跑 + `AC-35` Cloud 双冷 OCI 独立重跑 + Android 双冷 APK 原件哈希重算） | 0 | **全部通过** |
| 真机限定项（`R0-7`/`C01`/`C08`/`C23`/`C26` 子项） | 5 类单列 | 单列待用户 | 单列待用户 | 核实未计入任何自动通过计数 | 0 | `DEVICE_TESTED 待用户` |

## 第二独立验收人实跑命令清单（全部在 `<devbox>` 独立执行）

| 代号 | 实际命令或入口 | 退出码 | 耗时 | 关键结果与原件 |
|---|---|---:|---:|---|
| `S2-CLOUD` | `umask 0002 && CIS_REQUIRE_POSTGRES_MIGRATIONS=1 "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school acc/cis-s-final-r4-second cloud` | `0` | 48s | `npm test` 449/449（0 fail/0 skip）、`contract:check` 10/10、PG 0004–0011 8/8 `VERIFIED_OK`、PG 容器残留 `0`（`<campus-root>/logs/cloud-in-school/acc/cis-s-final-r4-second/cdd1b50a03d19cd93a4ee88cdab3d82eb996d138-cloud.log`） |
| `S2-C19` | 自启独立进程组冻结 Cloud `cdd1b50a` + 冻结 Android `cloud-loopback.mjs` 并执行 OpenSSL valid / wrong-host / CONNECT 403 三项探针 | `0`/`1`/`403` | — | `tls_valid_ok=true`、`tls_wrong_host_rejected=true`、`proxy_wrong_connect_403=true`；10 条 HTTP 200；收尾精准清理自有进程组与临时目录（[c19-fixture-scope.json](campus://artifacts/cis-final-s-round4-second.F5r72anm/android/c19-fixture-scope.json)） |
| `S2-AND18` | `unset ORG_GRADLE_PROJECT_cisContentPackPublisherKeysFile`，导出 `CIS_C19_LOOPBACK_RECEIPT` 与 `ORG_GRADLE_PROJECT_cisContentPackTestPublisherKeysFile` 后执行 `umask 0002 && env GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1 -Dorg.gradle.caching=false' "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school acc/cis-s-final-r4-second quick :core:database :core:vault :core:ai :core:ai-android :core:inbox-ai :core:knowledge :feature:knowledge :feature:inbox :core:guide-android :core:school-packages :core:ui-runtime :feature:settings :core:campusservices :core:community :feature:teamtime :app :feature:timetable :feature:today` | `0` | 543s | 18/18 测试任务全部实跑（`FROM-CACHE=0`）、198 XML / **1,319 项测试全过 / 0 fail / 0 err / 0 skip**；Gradle 内存峰值 3.74 GiB（`<campus-root>/logs/day-in-school/acc/cis-s-final-r4-second/d1bcbf6c410c248017b5cddd64c76ab35518e7e1-quick.log`） |
| `S2-AC35` | 独占前缀 `cis-r4second-ac35-cdd1b50a03`，固定基像 `node:22-alpine` 摘要 `sha256:1314fb30...`，双冷 BuildKit `--no-cache --network none` A/B 构建 + 冻结 `plugin-w605-oci-fixtures.mjs stage` 非 root 只读 `--network none` 15 步生命周期 | 构建 `0`/`0`、运行 `0` | 20s | `0 CACHED`；A/B tar 逐字节相等（`62,150,144` B，SHA-256 `8190d981...`）；manifest/config/layers 与首验 100% 一致；15 步全 PASS；容器/镜像残留 `0`（[ac35-cloud/evidence.jsonl](campus://artifacts/cis-final-s-round4-second.F5r72anm/ac35-cloud/evidence.jsonl)） |
| `S2-CT` | 两仓分别执行 `umask 0002 && "$CIS_CAMPUS_ROOT/bin/cis-gate" <repo> acc/cis-s-final-r4-second contracts` + 独立 91 文件逐字节 SHA-256 与 OpenAPI 501 扫描 | `0` / `0` | 1s / 2s | 91/91 逐字节一致（清单 SHA-256 `1124c9db...`），12 保留 501、0 planned（[contracts/manifest-sha256.json](campus://artifacts/cis-final-s-round4-second.F5r72anm/contracts/manifest-sha256.json)） |
| `S2-SEC` | 两仓工作树 `cis-gate <repo> acc/cis-s-final-r4-second secrets` + 冻结 `tools/secret-scan/run --history` 完整可达历史扫描 | 工作树 `0`/`0`；全史 `1`/`1` | 7s / 1s | 工作树 Android 1,936 文件 / Cloud 330 文件均 `findings=0, warnings=0`；全史 Android 2,128 提交 / Cloud 467 提交匿名多重集较 R2/R3 净新增待分类 `0`（[secrets/history](campus://artifacts/cis-final-s-round4-second.F5r72anm/secrets/history/android/anonymous-summary.json)） |
| `S2-CI` | `gh api` 独立核查两仓冻结 `main` push 工作流及全部 job/step 结论 | 2/2 `success` | — | Android `runs/46723396250` Attempt 1 3/3 jobs `success`；Cloud `runs/46686167833` Attempt 1 `verify` `success`，0 重试 |

## R0 全量回归逐项复核（7/7 一致通过）

| 编号 | 科目 | 首验结论 | 二验方式 | 二验实测与原件交叉核验 | 复核判定 |
|---|---|---|---|---|---|
| `R0-1` | Android `clean` + `android-full` | 通过 | 首验原件重算 + 18 模块无缓存重跑 | 独立重算首验 `android/raw` 产出 **393 XML / 2,755 项 / 0 fail / 0 err / 0 skip**、`clean.exit=0`、`gate.exit=0`、`FROM-CACHE=0`、33+19 测试任务实跑（仅 5 无源码模块 `NO-SOURCE`）、Debug/Release Lint 各 38/38 XML 0 Error/Fatal、Roborazzi 16/16 任务 208 图 0 diff、`dep-check` PASSED（57 模块 235 边 0 违规）、`file-line-gate` PASSED（1,479 文件 0 FAILED）。与二验独立 18 模块 198 XML / 1,319 项逐套件比对 **0 差异**。 | **一致通过** |
| `R0-2` | Room 迁移链（v4 → v15） | 通过 | **必重跑**（`S2-AND18` `:core:database`） | 二验独立实跑 `:core:database`（47 XML / 352 项全过）：`UniversalDatabaseMigrationChainTest` 13/13、`UniversalDatabaseMigrationTest` 15/15、`ExportedRoomSchemaConsistencyTest` 1/1、`VaultMigration12SqlTest` 1/1、`ReminderDatabaseMigrationTest` 3/3，与首验 100% 一致。 | **一致通过** |
| `R0-3` | Cloud 严格全量 + 真实 PG | 通过 | **必重跑**（`S2-CLOUD`） | 二验独立跑 `CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 退出 `0`（48s）：`npm test` 449/449（含 W4-07 TAP #5–#7）、`contract:check` 10/10、PG 0004–0011 8/8 `VERIFIED_OK`、PG 残留 `0`，与首验逐段完全一致。 | **一致通过** |
| `R0-4` | 双仓契约一致 + 12 保留 501 | 通过 | **全量重跑**（`S2-CT` + `S2-CLOUD`） | 二验独立跑双仓 `contracts` 门禁 `0`/`0`，独立算得 91/91 清单 SHA-256 均为 `1124c9dbe84406c3a0906f360b72e9795d73c7ac55642234bbd9a5f55328318a`，12 保留端点 501（TAP #30/#31）、0 planned，与首验完全一致。 | **一致通过** |
| `R0-5` | 两仓冻结 `main` 托管 CI 首轮 | 通过 | **独立复查**（`S2-CI`） | 独立查询 GitHub Actions API 确认两仓 `push` 均在 `run_attempt=1` 全绿（Android `46723396250` 3/3 jobs、Cloud `46686167833` `verify`，0 非 success 步骤）。 | **一致通过** |
| `R0-6` | 工作树 + 全史 `secrets` 扫描 | 通过 | **全量重跑**（`S2-SEC`） | 二验独立实跑工作树双仓 `0`/`0`（1,936 与 330 文件 `findings=0`）；独立重跑两仓 `--history`（原生退出 `1`/`1`，批准证据 SHA-256 `75dced84...` 与 `db691460...` 与 R2/R3 一致），匿名命中多重集（`(rule, scope, classification, count)`）新增 `0`、移除 `0`、净新增待分类 `0`。 | **一致通过** |
| `R0-7` | 既有功能零回归 | 通过（自动） | 首验原件复核 + 热点模块重跑 | 核实首验工大解析、四款小组件、签名学校包、九协议合同、三阶段预约全部引用套件均在 raw XML 全绿；二验独立重跑 `:core:school-packages`（141 项）、`:core:campusservices`（61 项）、`:feature:settings`（157 项）、`:feature:timetable`（30 项）、`:feature:today`（28 项）及 Cloud 预约/授权测试全过；真机与真校项正确单列 `DEVICE_TESTED 待用户`。 | **一致通过** |

## C01–C28 能力矩阵逐项复核（28/28 一致通过）

| 编号 | 能力 | 复核方式 | 双人交叉核验摘要 | 复核判定 |
|---|---|---|---|---|
| `C01` | #24 实况进度 | 原件复核 | 核实首验 `LiveCourseTickerTest`（4/4）与 `LiveCourseTickerRobolectricTest`（1/1）raw XML 全绿；厂商 ROM 实机节拍单列 `DEVICE_TESTED 待用户`。 | **一致通过** |
| `C02` | #12 学期上下文 | 原件复核 + 部分重跑 | 核实首验 `TermContextRepositoryTest`（5/5）与 `ExamTermRepairTest`（21/21）raw XML 全绿（二验 `:core:database` 352 项复跑含数据库层回归）。 | **一致通过** |
| `C03` | #22 节次与实践课 | **独立重跑** + 原件复核 | 二验实跑 `:feature:timetable`（30/30，含 PR #248 `TimetableViewModelDurableWriteTest` 3/3 0.965s）与 `:core:database`；核实首验 `CourseManualAndPracticeAcceptanceTest`（10/10）与 `PeriodTimeEditorTest`（9/9）全绿。 | **一致通过** |
| `C04` | 统一时间流 | 原件复核 + 部分重跑 | 核实首验 `DefaultTimelineServiceTest`（12/12）、`CourseTimelineSourceTest`（14/14）、`ExamTimelineSourceTest`（7/7）、`GuideTimelineSourceTest`（9/9）全绿；二验重跑 `:core:guide-android`（17/17）。 | **一致通过** |
| `C05` | 变更历史 | **独立重跑** + 原件复核 | 二验独立重跑 `:core:vault`（145/145，含 `RoomVaultJournalTest` 19/19）与 `:core:database`（352/352）；核实首验 `PracticalCourseJournalUndoTest`（10/10）全绿。 | **一致通过** |
| `C06` | 全局搜索 | **独立重跑** + 原件复核 | 二验独立重跑 `:core:vault`（含 `RoomSearchIndexTest` 21/21、`SearchTextNormalizerTest` 10/10）与首验全绿一致。 | **一致通过** |
| `C07` | 备份、恢复与同步（隐私必重跑） | **隐私必重跑** | 二验独立重跑 `:core:vault`（`VaultBackupServiceTest` 17/17、`VaultBackupSyncStoreTest` 4/4）、`:feature:settings`（`BackupCenterSectionTest` 7/7）、`:core:database`（`SyncBackupTableSelectionTest` 1/1）及 Cloud TAP #114–#133 / PG 0010 全过，与首验 100% 一致。 | **一致通过** |
| `C08` | 自动化引擎（#36） | 原件复核 | 核实首验 `DefaultAutomationEngineTest`（23/23）、`BuiltinAutomationTemplatesTest`（16/16）、`AutomationWipeTest`（1/1）raw XML 全绿；厂商 ROM 准点性单列 `DEVICE_TESTED 待用户`。 | **一致通过** |
| `C09` | 通知收件箱（#31） | **独立重跑** + 原件复核 | 二验独立重跑 `:feature:inbox`（4/4）与 `:core:inbox-ai`（23/23，含 `AiNoticeParserTest`）；核实首验 `InboxShareColdStartTest`（14/14）、`InboxConfirmationTest`（12/12）、`InboxWipeTest`（1/1）全绿。 | **一致通过** |
| `C10` | BYOK AI（隐私必重跑） | **隐私必重跑** | 二验独立重跑 `:core:ai`（26/26，含 `AiPrivacyContractTest` 2/2）、`:core:ai-android`（29/29，含 `AiAndroidPrivacyGuardTest` 3/3、`AndroidAiKeyStoreTest` 26/26）、`:core:inbox-ai`（23/23）全过，与首验 100% 一致。 | **一致通过** |
| `C11` | 毕业进度（#29） | **独立重跑** + 原件复核 | 二验独立重跑 `:app`（`DegreeAppNavigationTest` 1/1 5.127s，含 PR #247 会话重置）；核实首验 `DegreeViewModelTest`（6/6）与 `DegreeScreenTextTest`（2/2）全绿。 | **一致通过** |
| `C12` | 选课沙盘（#30） | **独立重跑** + 原件复核 | 二验独立重跑 `:app`（PR #247 `CourseSandboxAppNavigationTest` 1/1 7.783s、`XPeachBottomDockTest` 2/2 0.433s，零超时）；核实首验 `CourseSandboxPlannerTest`（7/7）与 `CourseSandboxFixRegressionTest`（7/7）全绿。 | **一致通过** |
| `C13` | 课程知识空间（#34） | **独立重跑** | 二验独立重跑 `:core:knowledge`（61/61）与 `:feature:knowledge`（44/44，含 PR #248 `CourseArchiveCommitTest` 2/2 3.189s 零死锁、`KnowledgeQaCompositionOwnerTest` 2/2、`AccountKnowledgeQaSessionTest` 1/1），与首验 100% 一致。 | **一致通过** |
| `C14` | 群组 | **独立重跑** | 二验独立重跑 `:core:community`（63/63，含 `GroupMembershipPortTest` 3/3、`GroupSnapshotPrivacyTest` 4/4、`CommunityClientTest` 23/23）与 Cloud TAP #32–#38 / PG 0005，与首验 100% 一致。 | **一致通过** |
| `C15` | 共同空闲（#33） | **独立重跑** | 二验独立重跑 `:feature:teamtime`（23/23，含 `TeamTimeViewModelTest` 7/7、`TeamTimeConfirmedConflictTest` 1/1、`TeamTimeGroupControlsTest` 3/3）、`:core:community` 及 Cloud W4-07 TAP #5/#6/#7 / PG 0006，与首验 100% 一致。 | **一致通过** |
| `C16` | 宿舍协作（#37） | **Cloud 独立重跑** + 原件复核 | 二验独立重跑 Cloud TAP #156–#162 / PG 0007 与 `:core:community`（`CommunityDormCollaborationAdapterTest` 4/4）；核实首验 `DormLedgerSemanticsTest`（9/9）全绿。 | **一致通过** |
| `C17` | 设施雷达（#39） | **Cloud 独立重跑** + 原件复核 | 二验独立重跑 Cloud TAP #183–#194 / PG 0008；核实首验 `FacilityCatalogProjectorTest`（3/3）、`FacilityPlaceStatusContractTest`（5/5）与 Roborazzi 全绿。 | **一致通过** |
| `C18` | 社区接口预留（#45 #9） | **独立重跑** | 二验独立重跑 `:core:community`（`CommunityForumPortTest` 3/3、`CommunityContractParityTest` 4/4、`CommunityDomainContractValidationTest` 7/7）与 Cloud TAP #30/#31（12 保留端点 501、无建表），与首验 100% 一致。 | **一致通过** |
| `C19` | 数据包与内容目录 | **独立重跑** | 二验独立自启回环完成 3/3 TLS/CONNECT 预检（0/1/403）、实跑 `:feature:settings`（157/157，含 `ContentPackSettingsLoopbackTest` 1/1 1.061s + 10 HTTP 200）、`:core:school-packages`（141/141）及 Cloud TAP #50–#58 / PG 0009；核实 `datapack-contrib.yml` 零改动。 | **一致通过** |
| `C20` | 办事导航（#38） | **部分重跑** + 原件复核 | 二验独立重跑 `:core:guide-android`（17/17）与 `:core:vault`（`VaultProcedureMaterialProgressTest` 4/4）；核实首验 `EmbeddedHautProcedurePackTest`（4/4）、`FlowRunnerTest`（11/11）、`ProceduresViewModelTest`（9/9）、`ProcedureMapTargetResolverTest`（3/3）、`ProceduresScreenRoborazziTest`（4/4）全绿。 | **一致通过** |
| `C21` | 机会中心（#41） | **部分重跑** + 原件复核 | 二验独立重跑 `:core:guide-android`（17/17）；核实首验 `EmbeddedHautOpportunityPackTest`（1/1）、`OpportunityEligibilityTest`（7/7）、`OpportunityAcademicFactsTest`（5/5）、`OpportunitiesViewModelTest`（3/3）、`OpportunityProgressTrackerConcurrencyTest`（1/1）全绿。 | **一致通过** |
| `C22` | 插件 v2.1（I43 §5） | **全量安全重跑** + OCI 重跑 + 原件复核 | 见下表 `AC-01`–`AC-43` 全 28 项逐项双人核验，28/28 一致通过。 | **一致通过** |
| `C23` | 室内路网试点（#35） | **部分重跑** + 原件复核 | 二验独立重跑 `:core:school-packages`（`DisDatapackCampusGraphDecoderTest` 10/10）；核实首验 `IndoorRouteGraphTest`（7/7）、`PilotIndoorDatapackTest`（2/2）、`PilotIndoorNavigationTest`（3/3）全绿；相机扫码单列 `DEVICE_TESTED 待用户`。 | **一致通过** |
| `C24` | 一日回放（#44 轻量） | 原件复核 | 核实首验 `DayReplayEngineTest`（16/16）、`DayReplayTimelineMapperTest`（7/7）、`DayReplayPreviewFixturesTest`（6/6）、`DayReplayScreenshotTest`（6/6）raw XML 全绿。 | **一致通过** |
| `C25` | 架构与工程 | 原件复核 | 直接核对首验 `android/gate.log` 原文：`dep-check: 检查模块 57 个，依赖边 235 条，违规 0 条，警告 0 条 / PASSED`、`file-line-gate: 检查文件 1479 个，FAILED 0，WARNING 2，INFO 11 / PASSED`；二验全程使用标准 `<devbox>` 脚本复现零残留。 | **一致通过** |
| `C26` | 零回归 | **独立重跑** + 原件复核 | 二验独立重跑 `:feature:today`（28/28，含 PR #248 `TodayViewModelDurableWriteTest` 3/3 1.067s）、`:feature:timetable`（30/30）、`:core:campusservices`（61/61）、Cloud 回归测试，并核实首验 W0-10/Issue 回归套件全部 raw XML 全绿；真机项单列 `DEVICE_TESTED 待用户`。 | **一致通过** |
| `C27` | 擦除与隐私（隐私必重跑） | **隐私必重跑** | 二验独立重跑 `:core:vault`（`VaultWipeTest` 1/1）、`:core:database`（`ExtensionPluginWipeTest` 1/1）、`:core:community`（`CommunityCacheWipeTest` 2/2）、`:core:ai`（`AiPrivacyContractTest` 2/2）、`:core:ai-android`（`AiAndroidPrivacyGuardTest` 3/3）、`:core:campusservices`（`CloudIdentityPrivacyRegressionTest` 19/19）、Cloud 全部擦除隐私 TAP 与 `R0-6` 全史扫描；核实首验 `AutomationWipeTest`（1/1）与 `InboxWipeTest`（1/1）全绿。 | **一致通过** |
| `C28` | 契约一致 | **全量重跑** | 二验独立重跑 `R0-4` 双仓 `contracts`（91/91 一致 `1124c9db...`）及 `R0-3` Cloud `contract:check` 10/10 与 TAP #59/#60/#63/#69/#70/#71，与首验 100% 一致。 | **一致通过** |

## I43 §5（C22）全 28 项逐项双人复核（28/28 一致通过，安全类 14/14 独立双跑）

| 编号 | 阶段 | 首验判定 | 二验复核证据（两端交叉实证） | 复核判定 |
|---|---|---|---|---|
| `AC-01` | 0 | 通过 | 二验独立跑 Cloud TAP #237/#239 & `contract:check` #8/#10 全过；核查首验 `i43/bare/results.json` `ac01_all_pass=true`（3 正例全过、3 缺 `plugin_id` 全拒）。 | **一致通过** |
| `AC-02` | 0 | 通过 | 二验独立跑 `:core:school-packages`（`ExtensionManifestV2RuntimeConformanceTest` 7/7）与 Cloud TAP #230/#233；核查首验 `i43/bare/results.json` 74 夹具（12 正 / 62 反）正式入口与 SDK 0 差异、裸 Schema 6 差异依 `USER-2026-11-29-I43-AC02` 单列。 | **一致通过** |
| `AC-03` | 0 | 通过 | 二验独立跑 `:core:school-packages`（`ExtensionManifestV2RuntimeConformanceTest` 7/7）、`:app`（`ExtensionSlotHostIntegrationGuardTest` 3/3）与 Cloud TAP #234，与首验 100% 一致。 | **一致通过** |
| `AC-04` | 0 | 通过 | 二验独立跑 Cloud TAP #227/#228/#229 及 `S2-AC35` 实容器验证 `reference_plugins_loaded=2`、`failed_count=0`。 | **一致通过** |
| `AC-05` | 0 | 通过 | 二验独立跑 Cloud TAP #238 & `contract:check` #9 全过。 | **一致通过** |
| `AC-11` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #240/#242/#243 + Android `:feature:settings` `PluginManagementImportTest`（7/7）& `:core:school-packages` `W605PluginEndToEndTest`（5/5）均 0 失败 0 跳过。 | **一致通过** |
| `AC-12` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #240/#244/#255 + Android `:feature:settings` `PluginManagementScreenTest`（7/7）& `:core:school-packages` `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-13` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #246/#247/#257 + Android `:feature:settings` `PluginManagementScreenTest`（7/7）、`:core:ui-runtime` `DeclarativeCommandGateTest`（6/6）& `PluginRuntimeSafetyGuardTest`（2/2）全过。 | **一致通过** |
| `AC-14` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #248 + Android `:core:ui-runtime` `PluginRuntimeSafetyGuardTest`（2/2）& `:core:school-packages` `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-15` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #249 + Android `:core:school-packages` `ExtensionPackageSecurityTest`（13/13）& `PackageStoreTest`（12/12）全过。 | **一致通过** |
| `AC-16` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #252–#259 + Android `:core:school-packages` `PackageVerifierTest`（9/9）、`ExtensionPackageSecurityTest`（13/13）& `ExtensionPackZipVerificationTest`（17/17）全过。 | **一致通过** |
| `AC-17` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #260 + Android `:core:ui-runtime` `DeclarativeCommandGateTest`（6/6）& `:core:school-packages` `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-18` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #262 + Android `:core:ui-runtime` `PluginRuntimeSafetyGuardTest`（2/2）& `W605PluginSlotPolicyUiTest`（1/1）全过。 | **一致通过** |
| `AC-19` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #263 + Android `:core:school-packages` `ExtensionPackageSecurityTest`（13/13）、`:core:database` `ExtensionPluginWipeTest`（1/1）& `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-20` | 1（安全） | 通过 | **双人独立实跑一致**：Android `:core:school-packages` `ExtensionInstallPathGuardTest`（2/2）+ `:feature:settings` & `:app` 两处 `PluginManualInstallEntryGuardTest`（合计 2/2）全过。 | **一致通过** |
| `AC-21` | 1（安全） | 通过 | **双人独立实跑一致**：Android `:core:school-packages` `ExtensionPackageSecurityTest`（13/13）、`ExtensionPackZipVerificationTest`（17/17）& `PackageVerifierTest`（9/9）全过。 | **一致通过** |
| `AC-22` | 1（安全） | 通过 | **双人独立实跑一致**：Android `:core:school-packages` `ExtensionPackageSecurityTest`（13/13，含中途写失败原子性用例）& `PackageInstallerTest`（10/10）全过。 | **一致通过** |
| `AC-23` | 1（安全） | 通过 | **双人独立实跑一致**：Android `:core:database` `ExtensionPluginWipeTest`（1/1）& `:core:vault` `VaultWipeTest`（1/1）全过。 | **一致通过** |
| `AC-24` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud TAP #201/#212/#213/#224/#225/#226/#264 全过。 | **一致通过** |
| `AC-31` | 2 | 通过 | 二验独立跑 `:core:ui-runtime`（75/75，含 `ExtensionUiGoldenCoverageTest` 1/1、`FeatureUiRendererRoborazziTest` 25/25、`FeatureUiCardCodecTest` 3/3）；核实首验 Roborazzi 16/16 任务 208/208 0 diff。 | **一致通过** |
| `AC-32` | 2 | 通过 | 二验独立跑 `:core:ui-runtime`（`ExtensionSlotHostRoborazziTest` 24/24、`W605PluginSlotPolicyUiTest` 1/1）& `:app`（`ExtensionSlotHostIntegrationGuardTest` 3/3）；核实首验 Roborazzi 全绿。 | **一致通过** |
| `AC-33` | 2 | 通过 | 二验独立跑 `:feature:settings`（`PluginManagementImportTest` 7/7、`PluginManagementScreenTest` 7/7、`PluginManagementRoborazziTest` 4/4）全过。 | **一致通过** |
| `AC-34` | 2 | 通过 | 二验独立跑 Cloud TAP #266 + Android `:core:school-packages` `W605PluginEndToEndTest`（5/5）& `:core:ui-runtime` `W605PluginSlotPolicyUiTest`（1/1），依 `USER-2026-11-29-I43-AC34` 明确模拟口径全过。 | **一致通过** |
| `AC-35` | 2 | 通过 | **Cloud 双冷 OCI 独立重跑一致**：二验独占 `cis-r4second-ac35-cdd1b50a03` 一次通过（0 `CACHED`、A/B tar 逐字节相等 `8190d981...`、非 root 只读 `--network none` 15 步 PASS、残留 0），且底层 OCI `manifest`（`sha256:52b3b268...`）、`config`（`sha256:6cc28720...`）、`layers` 与宿主前后输入摘要（`945ad074...`）与首验 **100% 逐字节相等**（首验注记外层初始 `umask 077` 仅属测试脚本环境配置，规范 `umask 0002` 下双人各自首轮均一次全通）。**Android 双冷 Debug APK 实件复核**：独立重算首验 `A.apk`/`B.apk` SHA-256 均为 `4b5be362422148022f8658bac89f8319e697fa6e5e8ff538cd03d24719fc0869`（327/327 条目一致、`A.log`/`B.log` 均 `FROM-CACHE=0` 且 `780 actionable tasks: 780 executed`、`HEAD^{tree}` 前后均为 `ff2d254f...`、`apksigner` 0/0 证书 `1641b0a9...`）；二验同时独立重跑 `PluginRuntimeNonInterferenceTest`（1/1）与 `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-36` | 2 | 通过 | 二验独立跑 Cloud TAP #269/#369 + Android `W605PluginEndToEndTest`（5/5）& `ExtensionPackageSecurityTest`（13/13）全过。 | **一致通过** |
| `AC-41` | 3 | 通过 | 二验独立跑 Cloud TAP #204/#205/#206 全过；核查首验 `i43/tutorial/steps.summary` `has_simulate_6_slots=true`。 | **一致通过** |
| `AC-42` | 3 | 通过 | 二验独立跑 Cloud TAP #207–#211 + Android `:core:school-packages` `ExtensionPackZipVerificationTest`（17/17）& `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-43` | 3 | 通过 | 二验独立跑 Cloud TAP #214 全过；核查首验空目录复现 `i43/tutorial/outer.exit=0`、`doctor` 11 pass / 0 warn / 0 fail / 0 skip、`pack` 1,680 字节、`verify` 通过。 | **一致通过** |

## 首验产物独立审计要点

1. **零容错与零跳过核查**：独立解析首验 `android/raw` 全部 393 份 JUnit XML（2,755 项）、`cloud/gate.tap.log`（449 + 10 项）及二验 198 份 Android XML（1,319 项）+ 449 + 10 Cloud 项，**失败 = 0、错误 = 0、跳过 = 0、`FROM-CACHE` = 0**；全部 124 份首验报告引用的 Android 测试套件均在原始 XML 实件中存在且全绿（0 缺失、0 异常）。
2. **首验与二验重叠套件零漂移**：二验 18 模块无缓存实跑产出的 198 份测试套件与首验冷全量对应 198 份套件在用例总数、通过数与零跳过结果上 **198/198 100% 一致**；核心安全、隐私、迁移、C19 与 PR #247/#248 回归 38/38 套件全部双跑全绿。
3. **跨轮复用与边界核查**：第四轮在冻结成对 SHA 上全量冷重跑了 R0-1..R0-7、C01..C28、AC-35 Cloud 双冷 OCI 与 Android 无测试公钥双冷 Debug APK，不存在违规跨 SHA 借证；`USER-2026-11-29-I43-AC02`、`USER-2026-11-29-I43-AC34` 与 `USER-2026-11-30-W507`（已实核 `.github/workflows/datapack-contrib.yml` 较 `1caffe1f` 0 改动）均严格依已决口径执行。
4. **真机项与秘密脱敏核查**：首验与二验均将 5 类真机/真校限定项单列 `DEVICE_TESTED 待用户`（`deviceTestedPendingUser: true`、`acceptanceOutcome: "device-pending-user"`），未计入通过；机读证据均通过 `evidence-record.schema.json`（Draft 2020-12）与 `sensitive-utils.mjs` 0 错误 0 告警校验及 `<devbox>` `secrets` 门禁 0 发现。

## `DEVICE_TESTED 待用户` 清单（双人一致单列，不计入通过）

- 真机通知样式与四款系统桌面小组件实际外观与刷新行为（关联 `R0-7`、`C26`）；
- TalkBack 读屏与 200% 系统字号在真实设备上的实际渲染与焦点顺序；
- 厂商 ROM 后台限制下的实况进度节拍（关联 `C01`）与本地自动化/提醒准点性（关联 `C08`）；
- 真机相机扫码定位起点（关联 `C23`）与旧版已发布 APK 覆盖安装迁移；
- 真实学校账号（已登录、非合成环境）下的只读教务同步与预约执行（未达 `SCHOOL_VERIFIED`）。

## 最终双人一致结论

- [x] **全部通过**（第一独立验收人与第二独立验收人结论 100% 一致；R0 7/7、C01–C28 28/28、I43 §5 28/28 零失败零跳过零缓存放水；真机限定项单列 `DEVICE_TESTED 待用户`，不计入通过）
- [ ] 不通过

**交接建议**：阶段 S 第四轮 §14 双人终验已满足 `MASTER_PLAN.md §14.3` 与 `USER-2026-12-01-NEON-TAKEOVER` 全部自动验收与双人复核条件，可提交文档 PR 并提请用户签收进入阶段 N（后续阶段 N 联调序号顺延自 `stage-30`）。
