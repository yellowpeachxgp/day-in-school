# 阶段 S 第三轮双人终验（首验报告）

**第一独立验收人结论：不通过。**

在冻结成对 SHA 上，Cloud 严格全量（`R0-3`，449/449 + 10/10 + 真实 PostgreSQL 0004–0011，含 W4-07 分页游标修复与确定性填充位回归）、双仓契约一致（`R0-4`，91/91 字节一致）、两仓托管 push 首轮 CI（`R0-5`）、两仓工作树与全史秘密扫描（`R0-6`，净新增待分类 0）以及 I43 定点闭环（`AC-01` 裸 Schema、`AC-35` 新 Cloud 双冷 OCI 与非 root 只读 15 步生命周期 + 新 Android 双冷 Debug APK 复现、`AC-43` 空目录教程 8 步）全部通过。

**唯一实败阻断发生在 `R0-1` Android 冷全量首个测试任务 `:app:testDebugUnitTest`**：`cn.edu.haut.campus.CourseSandboxAppNavigationTest#timetableEntryRunsOfflineSandboxAndOnlyRestoresDraftInItsProfile` 在切换离线档案后调用 `openFromTimetable()` 等待 `"选课沙盘"` 时触发 15 秒 `ComposeTimeoutException`（`CourseSandboxAppNavigationTest.kt:165` → `152` → `134`），导致 `android-full` 在第 296 秒退出 1，其余 51 个测试任务、C19 回环测试（`:feature:settings:testDebugUnitTest`）、Room 迁移链（`:core:database:testDebugUnitTest`）、Roborazzi 16 项截图比对、双 Lint、双 APK、依赖方向与文件行数门禁均未到达。按 `MASTER_PLAN.md §14.3` 零容错规则（超时与中断一律判失败，不重试、不豁免、不修改断言），本轮首验判定为**不通过**，保留原始失败原件供定位修复及第二独立验收人复核。

## 冻结双仓与执行窗口

| 项目 | 冻结值 |
|---|---|
| Android (`day-in-school`) `main` | `3d82ff5c3449cc207000a93b343dacffa7486050` |
| Android 源码树 (`HEAD^{tree}`) | `f08a03eceeba748fd7303db333626f4324068c98` |
| Cloud (`cloud-in-school`) `main` | `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138` |
| Cloud 源码树 (`HEAD^{tree}`) | `fb71ed2d69aa0e07fd7f0f0ae9d4d67690e3ceaf` |
| 双仓 `contracts/` Git 树 | `c19622a6e25523941948ec102620dc3b1598300c`（91 文件） |
| 91 份契约逐文件排序 SHA-256 清单摘要 | `1124c9dbe84406c3a0906f360b72e9795d73c7ac55642234bbd9a5f55328318a` |
| 独占开发机验收分支（仅推 `<devbox>`） | `acc/cis-s-final-r3-first`（两仓均精确指向冻结 SHA） |
| 开跑 / 收尾回读（UTC） | `2026-12-01T16:09:51Z` / `2026-12-01T16:38:21Z` |
| 门前资源检查 | 无 `PAUSE`；`MemAvailable = 82,069,432 kB`（≥ 24 GiB）；门禁 `umask 0002`，归档 `umask 077` |
| 收尾冻结与清理核验 | GitHub 与 `<devbox>` 两仓 `main` 均零漂移；`.github/workflows/datapack-contrib.yml` 相对 `1caffe1f` 0 改动；`cis-*` 容器 0、卷 0、镜像 0、`cloud-loopback.mjs` 进程 0 |
| 证据目录与机读索引 | `campus://artifacts/cis-final-s-round3-first.z7iaXQop/` · [final-3.jsonl](evidence/final-3.jsonl) |

[开跑冻结回执](campus://artifacts/cis-final-s-round3-first.z7iaXQop/freeze/opening.json) · [收尾冻结与清理回执](campus://artifacts/cis-final-s-round3-first.z7iaXQop/freeze/closing.json)

## 汇总计数

| 维度 | 总数 | 通过 | 实败 | 阻塞缺证 | 判定 |
|---|---:|---:|---:|---:|---|
| R0 全量回归（`R0-1`–`R0-7`） | 7 | 4 | 1 (`R0-1`) | 2 (`R0-2`, `R0-7`) | 不通过 |
| 能力矩阵（`C01`–`C28`） | 28 | 1 (`C28`) | 1 (`C12`) | 26 (`C01`–`C11`, `C13`–`C27`) | 不通过 |
| I43 §5 插件专项（`AC-01`–`AC-43`） | 28 | 7 (`AC-01/04/05/24/35/41/43`) | 0 | 21 (`AC-02/03/11–23/31–34/36/42`) | 不通过 |
| 真机限定项 | 单列 | — | — | — | `DEVICE_TESTED 待用户`（不计入通过） |

## 实际命令清单（全部在 `<devbox>` 串行执行）

| 代号 | 实际命令或入口 | 退出码 |
|---|---|---:|
| `CLEAN` | 独占 `3d82ff5c` 检出中 `env GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1 -Dorg.gradle.caching=false' "$CIS_CAMPUS_ROOT/bin/cis-gradle" clean` | `0` |
| `C19-PROBE` | 以冻结 Cloud `cdd1b50a` 与冻结 Android `cloud-loopback.mjs` 启动回环供应端，执行 OpenSSL 正常主机名 / 错主机名 / 错 `CONNECT` 三项探针 | `0` / `1` / `403` |
| `A` | `unset ORG_GRADLE_PROJECT_cisContentPackPublisherKeysFile`，导出 `CIS_C19_LOOPBACK_RECEIPT` 与 `ORG_GRADLE_PROJECT_cisContentPackTestPublisherKeysFile` 后执行 `umask 0002 && env GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1 -Dorg.gradle.caching=false' "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school acc/cis-s-final-r3-first android-full` | **`1`**（296s） |
| `C` | `umask 0002 && CIS_REQUIRE_POSTGRES_MIGRATIONS=1 "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school acc/cis-s-final-r3-first cloud` | `0`（49s） |
| `CT-A` / `CT-C` | 两仓分别执行 `umask 0002 && "$CIS_CAMPUS_ROOT/bin/cis-gate" <repo> acc/cis-s-final-r3-first contracts`，并逐文件计算 91 份契约 SHA-256 清单 | `0` / `0` |
| `S-A` / `S-C` | 两仓分别执行 `umask 0002 && "$CIS_CAMPUS_ROOT/bin/cis-gate" <repo> acc/cis-s-final-r3-first secrets` | `0` / `0` |
| `H-A` / `H-C` | 使用冻结 Android `tools/secret-scan/run --history` 与冻结批准证据文件分别扫描两仓完整可达历史 | `1` / `1`（原生保留；净新增待分类 `0`） |
| `I43-BARE` | 在冻结 Cloud `cdd1b50a` 归档上运行 `dis-plugin init` + 裸 Schema 校验（3 正例 + 3 缺必填反例）+ 74 共享夹具正式入口/SDK/裸 Schema 对照 | `0` |
| `AC35-OCI` | 前缀 `cis-r3first-ac35-cdd1b50a03`，固定基像 `node:22-alpine@sha256:1314fb30ec37592d5845e5a160d522c0e680972aa534549940b8d73bde88481a` 与独立 BuildKit builder 双冷 `--no-cache --network none` 构建 A/B，随后用冻结 `tests/helpers/plugin-w605-oci-fixtures.mjs stage` 装配只读 `/proof` 运行非 root 只读 `--network none` 15 步生命周期并清理 | 构建 `0`/`0`，运行 `0` |
| `AC35-APK` | 两份干净 `3d82ff5c` 检出，取消全部测试/发布公钥环境变量，分别执行 `cis-gradle --no-build-cache :app:assembleDebug` + `apksigner verify --verbose --print-certs` 与逐条目比对 | `0` / `0` |
| `AC43` | 直接提取冻结 Cloud `docs/PLUGIN_SDK_GUIDE.md` 教程脚本块（1,567 字节）并在全新空目录执行全部 8 项 CLI 步骤 | `0` |

## R0 全量回归逐项结果（7 项：4 通过 / 3 不通过）

| 编号 | 科目 | 首验判定 | 命令 / 退出 | 实际测试、断言与计数 | 可复核原件 | 第二人复核 |
|---|---|---|---|---|---|---|
| `R0-1` | Android `clean` + `android-full` | **不通过（实败）** | `CLEAN` `0`；`A` **`1`**（296s） | `661 actionable tasks: 661 executed`，`FROM-CACHE = 0`。在首个测试任务 `:app:testDebugUnitTest` 中断：12 份 JUnit XML、38 项测试、**1 失败**、0 错误、0 跳过。失败用例：`CourseSandboxAppNavigationTest#timetableEntryRunsOfflineSandboxAndOnlyRestoresDraftInItsProfile`（`ComposeTimeoutException: Condition still not satisfied after 15000 ms` at `CourseSandboxAppNavigationTest.kt:165` → `152` → `134`）。其余 51 个测试任务、Roborazzi 16 任务、Debug/Release Lint（各 38 模块）、门禁内双 APK、`dep-check`、`file-line-gate` 均未到达。`cloud-loopback.mjs` 进程收尾核验为 0。 | [gate.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/gate.log) · [gate.summary](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/gate.summary) · [metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) · [失败 XML](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.CourseSandboxAppNavigationTest.xml) · [clean.exit](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/clean.exit) | 待第二人复核 |
| `R0-2` | Room 迁移链（v4 → 最新） | **不通过（阻塞缺证）** | `A` 中断未达 | `:core:database:testDebugUnitTest`（`UniversalDatabaseMigrationChainTest`、`UniversalDatabaseMigrationTest`、`ExportedRoomSchemaConsistencyTest`、`VaultMigration12SqlTest`、`ReminderDatabaseMigrationTest`）因 `R0-1` 在 `:app:testDebugUnitTest` 中断未执行。 | [test-index.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/test-index.json) | 待第二人复核 |
| `R0-3` | Cloud `cloud` + 真实 PG 迁移 | **通过** | `C` `0`（49s） | `npm test` **449/449 通过、0 失败、0 跳过、0 取消**（含 W4-07 TAP #5 游标分页与 TAP #6 确定性非规范 base64url 拒绝回归）；真实 `postgres:17-alpine` 迁移 `0004`–`0011` 共 8/8 通过（TAP #273–#280）及容器生命周期清理验证（TAP #281–#288），收尾 `cis-*` 容器与卷残留均为 0；后置 `npm run contract:check` **10/10 通过、0 失败、0 跳过**。 | [gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) · [gate.summary](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.summary) · [post-docker-ps.txt](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/post-docker-ps.txt) | 待第二人复核 |
| `R0-4` | 双仓 `contracts/` 一致 & 保留端点 501 | **通过** | `CT-A` `0`；`CT-C` `0` | 两仓 91 份契约文件逐字节一致（Git 树 `c19622a6e25523941948ec102620dc3b1598300c`，排序 SHA-256 清单 `1124c9dbe84406c3a0906f360b72e9795d73c7ac55642234bbd9a5f55328318a`）；OpenAPI 3.1.2 含 182 active + 0 planned + 12 reserved 端点（100% 生命周期台账一致）；Cloud TAP #30/#31 实证 12 保留端点统一返回 `501 FEATURE_NOT_ENABLED`；Moments 13 项（12 JSON + 1 认领 HTML）登记 active（TAP #60）。 | [Android contracts](campus://artifacts/cis-final-s-round3-first.z7iaXQop/contracts/day-in-school/gate.log) · [Cloud contracts](campus://artifacts/cis-final-s-round3-first.z7iaXQop/contracts/cloud-in-school/gate.log) · [manifest-sha256.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/contracts/manifest-sha256.json) | 待第二人复核 |
| `R0-5` | 两仓最终 SHA 托管 CI 首轮全绿 | **通过** | GitHub Actions Attempt 1 | Android `3d82ff5c`：`Android 持续集成` `push` Attempt 1 `success`（3/3 jobs 全绿，0 失败/跳过步骤）；Cloud `cdd1b50a`：`Campus Cloud CI & Contract Gate` `push` Attempt 1 `success`（`verify` 全绿，0 失败/跳过步骤）。 | [Android A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46682331177/attempts/1) · [Cloud A1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46686167833/attempts/1) | 待第二人复核 |
| `R0-6` | 工作树 + 全史 `secrets` 扫描 | **通过** | `S-A`/`S-C` `0`/`0`；`H-A`/`H-C` `1`/`1` | 工作树双仓 0 发现（Android 1,933 文件 / 0 findings；Cloud 330 文件 / 0 findings）。全史扫描使用冻结批准证据（SHA-256 与 R2 一致）保留原生退出码 1/1：Android 覆盖 2,118 提交 / 7,576 路径对象，Cloud 覆盖 467 提交 / 1,565 路径对象；两仓匿名命中多重集与 R2 完全一致（`added_vs_round2 = []`、`removed_vs_round2 = []`，净新增待分类 = **0**）。既有四组 26 次用户批准停用风险、合成 T4/阶段 17/阶段 19 及旧 BYOK 来源待核交接项均照原口径保留。 | [Android worktree](campus://artifacts/cis-final-s-round3-first.z7iaXQop/secrets/android/gate.log) · [Cloud worktree](campus://artifacts/cis-final-s-round3-first.z7iaXQop/secrets/cloud/gate.log) · [Android history](campus://artifacts/cis-final-s-round3-first.z7iaXQop/history/android/anonymous-summary.json) · [Cloud history](campus://artifacts/cis-final-s-round3-first.z7iaXQop/history/cloud/anonymous-summary.json) | 待第二人复核 |
| `R0-7` | 既有功能零回归 | **不通过（阻塞缺证）** | `A` 中断；`C` `0` | Cloud 侧三阶段预约/会话续期/资金 Saga/授权隔离测试在 `R0-3` 全过（TAP #14–#15, #65–#68, #137–#155, #163–#182, #289–#400），但 Android 侧工大课表/成绩/考试、四款小组件、签名学校包、九协议合同与预约调度回归因 `R0-1` 中断未执行。 | [test-index.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/test-index.json) · [cloud gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) | 待第二人复核 |

## C01–C28 能力矩阵逐项结果（28 项：1 通过 / 1 实败 / 26 阻塞缺证）

> 注：所有自动化证据最高仅支撑 `MOCK_TESTED`。本轮因 `R0-1` 在首个测试任务 `:app:testDebugUnitTest` 中断，仅已在本轮完整闭环的项判「通过」，其余 Android 未到达模块项一律按零容错判「不通过（阻塞缺证）」，不跨 SHA 或跨轮借用旧测试结果。

| 编号 | 能力 | 首验判定 | 证据等级 | 本轮实际证据与缺失说明 | 原件 |
|---|---|---|---|---|---|
| `C01` | #24 实况进度 | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:feature:today` / `:widget:*` / `:core:academic` 未到达（因 `R0-1` 中断）。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C02` | #12 学期上下文 | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:database` / `:feature:timetable` / `:feature:grades` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C03` | #22 节次与实践课 | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:database` / `:core:timeline` / `:feature:timetable` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C04` | 统一时间流 | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:timeline` / `:core:database` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C05` | 变更历史 | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:database` / `:feature:settings` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C06` | 全局搜索 | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:database` / `:feature:search` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C07` | 备份、恢复与同步 | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | Cloud W4-11 E2EE 仅密文同步、墓碑、配额、擦除与 PG 0010 已过（TAP #114–#136, #279）；Android `:core:vault` / `:core:database` / `:feature:settings` 备份恢复与防部分写入测试未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) · [android/test-index.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/test-index.json) |
| `C08` | 自动化引擎（#36） | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:automation` / `:feature:automation` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C09` | 通知收件箱（#31） | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | `:app` `InboxShareColdStartTest`（14/14）与 `InboxScreenScreenshotTest`（3/3）通过；`:core:inbox` / `:core:inbox-ai` / `:feature:inbox` 未到达。 | [InboxShareColdStartTest.xml](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.InboxShareColdStartTest.xml) · [InboxScreenScreenshotTest.xml](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.InboxScreenScreenshotTest.xml) |
| `C10` | BYOK AI | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:ai` / `:core:ai-android` / `:core:vault` / `:feature:settings` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C11` | 毕业进度（#29） | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | `:app` `DegreeAppNavigationTest`（1/1）通过；`:core:academic-plan` / `:feature:degree` 未到达。 | [DegreeAppNavigationTest.xml](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.DegreeAppNavigationTest.xml) |
| `C12` | 选课沙盘（#30） | **不通过（实败）** | `MOCK_TESTED`（实败） | `:app:testDebugUnitTest` 中 `CourseSandboxAppNavigationTest#timetableEntryRunsOfflineSandboxAndOnlyRestoresDraftInItsProfile` 在切换离线档案（第 130–133 行）后调用 `openFromTimetable()`（第 134 → 152 行）等待 `"选课沙盘"` 触发 15 秒 `ComposeTimeoutException`（第 165 行）；`:core:selectionsandbox` / `:feature:selectionsandbox` / `:core:solver` 亦未到达。 | [CourseSandboxAppNavigationTest.xml](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.CourseSandboxAppNavigationTest.xml) |
| `C13` | 课程知识空间（#34） | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | `:app` `KnowledgeQaCompositionOwnerTest`（2/2）通过；`:core:knowledge` / `:feature:knowledge` 未到达。 | [KnowledgeQaCompositionOwnerTest.xml](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.KnowledgeQaCompositionOwnerTest.xml) |
| `C14` | 群组 | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | Cloud W4-01 群组/邀请码/跨校隔离/擦除与 PG 0005 已过（TAP #32–#45, #274）；Android `:core:community` / `:feature:teamtime` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `C15` | 共同空闲（#33） | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | Cloud W4-02/W4-07 与 PG 0006 全过（含 W4-07 修复 TAP #5 分页与 TAP #6 确定性非规范 base64url 游标拒绝，TAP #3–#10, #275）；Android `:core:community` / `:feature:teamtime` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `C16` | 宿舍协作（#37） | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | Cloud W4-03 分摊/结算/值日/报修/擦除与 PG 0007 已过（TAP #156–#162, #276）；Android `:core:ledger` / `:feature:dorm` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `C17` | 设施雷达（#39） | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | Cloud W4-04 状态聚合/TTL 过期未知/举报审核/擦除与 PG 0008 已过（TAP #183–#200, #277）；Android `:core:facility` / `:feature:facilityradar` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `C18` | 社区接口预留（#45/#9） | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | Cloud CT-05 12 保留端点统一返回 `501 FEATURE_NOT_ENABLED` 且无建表（TAP #30–#31, `R0-4`）；Android `:core:community`（`DisabledForumPort`）/ `:feature:settings` 护栏未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) · [R0-4 contracts](campus://artifacts/cis-final-s-round3-first.z7iaXQop/contracts/cloud-in-school/gate.log) |
| `C19` | 数据包与内容目录 | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | Cloud W5-02 生命周期/签名/速率限制/擦除与 PG 0009 已过（TAP #50–#58, #278）；贡献流水线 `.github/workflows/datapack-contrib.yml` 相对 `1caffe1f` 0 改动（依 `USER-2026-11-30-W507` 沿用 #213 原件口径）；本轮合成回环 3 项 TLS/CONNECT 探针全过（`tls-valid=0`、`tls-wrong-host=1`、`CONNECT 403=true`）；但 Android `:feature:settings:testDebugUnitTest`（`ContentPackSettingsLoopbackTest`）与 `:core:school-packages` 因 `R0-1` 中断未到达（`http-events.txt` 为 0 行）。 | [c19/fixture-scope.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/c19/fixture-scope.json) · [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `C20` | 办事导航（#38） | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:guide` / `:core:guide-android` / `:feature:procedures` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C21` | 机会中心（#41） | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:guide` / `:feature:opportunities` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C22` | 插件 v2.1（I43 §5） | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | I43 28 项中 7 项闭环通过（含 Cloud/Android 双侧 `AC-35` 双冷产物与运行时及 `AC-01/04/05/24/41/43`），21 项因 Android `:core:school-packages` / `:core:ui-runtime` / `:feature:settings` / Roborazzi 未到达而阻塞（详见下节 I43 逐项表）。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) · [ac35/](campus://artifacts/cis-final-s-round3-first.z7iaXQop/ac35/) |
| `C23` | 室内路网试点（#35） | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:campus-graph` / `:feature:map` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C24` | 一日回放（#44 轻量） | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | `:core:campus-graph` / `:feature:map` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `C25` | 架构与工程 | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | 本地 `R0-1` 在 `:app:testDebugUnitTest` 中断，未到达 `tools/dep-check/run` 与 `tools/file-line-gate/run`（托管 CI 上 `架构护栏（依赖方向与文件行数）` job 已绿，但不能替代本地 `R0-1`）。 | [android/gate.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/gate.log) |
| `C26` | 零回归 | **不通过（阻塞缺证）** | `MOCK_TESTED`（未闭环） | 依赖 `R0-7` 与 Android W0-10 回归套件，未到达。 | [android/test-index.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/test-index.json) |
| `C27` | 擦除与隐私 | **不通过（阻塞缺证）** | `MOCK_TESTED`（部分覆盖） | Cloud 全部域擦除与隐私测试已过（TAP #10, #36, #41, #45, #58, #118, #129, #131, #162, #171, #191, #199, #409）且 `R0-6` 通过；Android 各新表擦除后为 0、凭据/Cookie/AI Key 隔离与防进备份/日志测试未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `C28` | 契约一致 | **通过** | `MOCK_TESTED` | `R0-4` 双仓 `contracts` 退出 `0/0`、91 份文件逐字节一致（清单 SHA-256 `1124c9dbe84406c3a0906f360b72e9795d73c7ac55642234bbd9a5f55328318a`）；`R0-3` `contract:check` 10/10 与 TAP #59–#64, #70–#71, #174–#177 实证运行路由与 OpenAPI 182 active / 0 planned / 12 reserved 100% 双向一致、Moments 13 项及安全/错误/幂等/分页闭环。 | [contracts/manifest-sha256.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/contracts/manifest-sha256.json) · [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |

## I43 §5（C22）全 28 项逐项结果（7 通过 / 21 阻塞缺证）

> 阶段 1（`AC-11`–`AC-24`）属安全类，按 `MASTER_PLAN.md §14.3` 与 `I43.md §5` 须由第二独立验收人复核。本轮 `AC-11`–`AC-19`、`AC-02`、`AC-03`、`AC-34`、`AC-36`、`AC-42` 的 Cloud 侧用例均已实跑通过，但对应 Android 端配套测试因 `R0-1` 中断未到达，按零容错全部记为「不通过（阻塞缺证）」。

| 编号 | 阶段 | 验收标准 | 首验判定 | 实际证据与缺证边界 | 原件 |
|---|---|---|---|---|---|
| `AC-01` | 0 | 两示例与 `init` 通过 Schema，缺必填字段拒绝 | **通过** | `I43-BARE` 退出 0：两示例及本轮 CLI `init` 清单裸 Schema 3/3 通过，移除 `plugin_id` 3/3 拒绝；Cloud TAP #237/#239 及 `contract:check` #8/#10 通过。 | [i43/bare/results.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/i43/bare/results.json) · [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-02` | 0 | SDK、Android 解析器、正式契约入口 74 共享夹具一致 | **不通过（阻塞缺证）** | Cloud 正式入口与 SDK 对 74 共享夹具 0 差异（TAP #230/#231, `contract:check` #1/#2, `I43-BARE`），裸 Schema 6 项词法/宿主边界差异依 `USER-2026-11-29-I43-AC02` 单列；Android `:core:school-packages:test`（`ExtensionManifestV2RuntimeConformanceTest`）因 `R0-1` 中断未执行。 | [i43/bare/results.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/i43/bare/results.json) · [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-03` | 0 | 槽位表唯一权威来源 | **不通过（阻塞缺证）** | Cloud SDK 6 槽与保留槽匹配权威矩阵（TAP #234, `contract:check` #5）；Android `ExtensionManifestV2RuntimeConformanceTest` 与 `ExtensionSlotHostIntegrationGuardTest` 未执行。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-04` | 0 | 全新克隆加载内置参考插件 & 缺公钥非静默 | **通过** | Cloud TAP #227/#228/#229 全过；`AC35-OCI` 实容器运行验证 2 份参考插件加载成功（`reference_plugins_loaded = 2`）。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) · [ac35/cloud/runtime-first/receipt.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/ac35/cloud/runtime-first/receipt.json) |
| `AC-05` | 0 | 指南与代码/契约一致 | **通过** | Cloud TAP #238 及 `contract:check` #9（`W6-00 honest guide`）通过。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-11` | 1（安全） | 升级新增权限不自动授予 | **不通过（阻塞缺证）** | Cloud TAP #240–#243 通过；Android `PluginManagementImportTest` / `W605PluginEndToEndTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-12` | 1（安全） | 回滚收缩权限 | **不通过（阻塞缺证）** | Cloud TAP #240/#244/#255 通过；Android `PluginManagementScreenTest` / `W605PluginEndToEndTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-13` | 1（安全） | 逐项撤权立即生效 | **不通过（阻塞缺证）** | Cloud TAP #246/#247/#257 通过；Android `PluginManagementScreenTest` / `DeclarativeCommandGateTest` / `PluginRuntimeSafetyGuardTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-14` | 1（安全） | 跨用户/跨学校隔离 | **不通过（阻塞缺证）** | Cloud TAP #248 通过；Android `PluginRuntimeSafetyGuardTest` / `W605PluginEndToEndTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-15` | 1（安全） | 重启后状态不丢 | **不通过（阻塞缺证）** | Cloud TAP #249/#250 通过；Android `ExtensionPackageSecurityTest` / `PackageStoreTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-16` | 1（安全） | 信任根（broker 无私钥、生产拒未列公钥） | **不通过（阻塞缺证）** | Cloud TAP #251–#259 通过；Android `PackageVerifierTest` / `ExtensionPackageSecurityTest` / `ExtensionPackZipVerificationTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-17` | 1（安全） | 第三方命令防伪装与 `open_url` 域边界 | **不通过（阻塞缺证）** | Cloud TAP #260/#261 通过；Android `DeclarativeCommandGateTest` / `W605PluginEndToEndTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-18` | 1（安全） | 故障隔离与 kill switch | **不通过（阻塞缺证）** | Cloud TAP #262 通过；Android `PluginRuntimeSafetyGuardTest` / `W605PluginSlotPolicyUiTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-19` | 1（安全） | 卸载清理归零 | **不通过（阻塞缺证）** | Cloud TAP #263 通过；Android `ExtensionPluginWipeTest` / `ExtensionPackageSecurityTest` / `W605PluginEndToEndTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-20` | 1（安全） | Android 唯一安装路径 & 删手填弹窗 | **不通过（阻塞缺证）** | `:app` `PluginManualInstallEntryGuardTest`（1/1）通过；`:core:school-packages` `ExtensionInstallPathGuardTest` 未到达。 | [PluginManualInstallEntryGuardTest.xml](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.PluginManualInstallEntryGuardTest.xml) |
| `AC-21` | 1（安全） | Android 拒绝非法包（6 类） | **不通过（阻塞缺证）** | `:core:school-packages`（`ExtensionPackageSecurityTest` / `ExtensionPackZipVerificationTest` / `PackageVerifierTest`）未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `AC-22` | 1（安全） | Android 安装原子性 | **不通过（阻塞缺证）** | `:core:school-packages`（`ExtensionPackageSecurityTest` / `PackageInstallerTest`）未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `AC-23` | 1（安全） | 擦除链路插件表/存储为 0 | **不通过（阻塞缺证）** | `:core:database`（`ExtensionPluginWipeTest` / `VaultWipeTest`）未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `AC-24` | 1（安全） | CLI 私钥隔离与路径穿越拒绝 | **通过** | Cloud TAP #264（`AC-24`）、#201/#202/#212/#224/#225/#226 全过；本轮 `AC43` `doctor` 检查 `hygiene.private_key`、`hygiene.gitignore` 均 PASS。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) · [i43/tutorial/run.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/i43/tutorial/run.log) |
| `AC-31` | 2 | 渲染器覆盖首批节点与 Roborazzi 截图 | **不通过（阻塞缺证）** | `:core:ui-runtime` 与 `verifyRoborazziDebug` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `AC-32` | 2 | 6 槽 4 态截图测试 | **不通过（阻塞缺证）** | `:core:ui-runtime` / `:feature:settings` 与 `verifyRoborazziDebug` 未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `AC-33` | 2 | Settings 插件管理页 UI 完整 | **不通过（阻塞缺证）** | `:feature:settings`（`PluginManagementImportTest` / `PluginManagementScreenTest` / `PluginManagementRoborazziTest`）未到达。 | [android/metrics.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/metrics.json) |
| `AC-34` | 2 | 明确标注模拟官方示例全流程（`USER-2026-11-29-I43-AC34`） | **不通过（阻塞缺证）** | Cloud TAP #266（`W6-05 AC-34 cloud`）通过；Android `W605PluginEndToEndTest` / `W605PluginSlotPolicyUiTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-35` | 2 | 零修改宿主（第二发布者生命周期 + 双冷 OCI + 双冷 Debug APK） | **通过** | **Cloud 双冷 OCI（无跨 SHA 复用）**：`cdd1b50a` A/B 独立 BuildKit `--no-cache --network none` 均退出 0、0 `CACHED`，`cloud-a.oci.tar` 与 `cloud-b.oci.tar` 逐字节相等（`62,150,144` 字节，SHA-256 `86b975b6de96e41db1c0596c76bd6961ae33ba3878efd1b7ba108e5ff29cee8a`，manifest `sha256:52b3b2684db59f9c8824309d74173464964f487622d4b855486999cc071208cb`）；冻结 `plugin-w605-oci-fixtures.mjs stage` 装配只读 `/proof`，非 root 用户 `discloud`、`--network none --read-only` 运行 15 步生命周期退出 0（`AC35_OCI_FIXTURES_READABLE=5`、`result=PASS`、参考插件 2、独立停用与旁路无干扰、容器与匿名卷及临时镜像全清理）；Cloud TAP #265/#267/#268/#270 通过。**Android 双冷 Debug APK（无跨 SHA 复用）**：`3d82ff5c` 两份干净检出移除全部测试/发布公钥环境变量，`--no-build-cache :app:assembleDebug` 均退出 0、0 `FROM-CACHE`，`HEAD^{tree}` 前后均为 `f08a03eceeba748fd7303db333626f4324068c98`，`A.apk`/`B.apk` 逐字节相等（`168,630,830` 字节，SHA-256 `df1ff47296b2490e3780f382ea7b91cc55deba413097e235bbaf5c348b5efb69`，327/327 ZIP 条目完全一致，`apksigner` 退出 0/0 且签名证书摘要均为 `1641b0a971289da00a99b8b5b637f98b5a1df1411a6c709f19954fb8cd032824`）；`:app` `PluginRuntimeNonInterferenceTest#secondPublisherLifecycleWritesNothingIntoHostSourceTree` 实跑 1/1 通过。（注：`:core:school-packages` 的 `W605PluginEndToEndTest` 因 R0-1 中断未执行，记于此备查。） | [ac35/cloud/oci-proof.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/ac35/cloud/oci-proof.json) · [ac35/cloud/runtime-first/receipt.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/ac35/cloud/runtime-first/receipt.json) · [ac35/cloud/runtime-first/isolation.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/ac35/cloud/runtime-first/isolation.json) · [ac35/android/compare.json](campus://artifacts/cis-final-s-round3-first.z7iaXQop/ac35/android/compare.json) · [PluginRuntimeNonInterferenceTest.xml](campus://artifacts/cis-final-s-round3-first.z7iaXQop/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.PluginRuntimeNonInterferenceTest.xml) |
| `AC-36` | 2 | 两端失败安全（4 类反例） | **不通过（阻塞缺证）** | Cloud TAP #269（`W6-05 AC-36 cloud`）通过；Android `W605PluginEndToEndTest` / `ExtensionPackageSecurityTest` 未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-41` | 3 | `simulate` 3 模板离线跑通及反例非零退出 | **通过** | Cloud TAP #204/#205/#206 全过；`AC43` 实跑 `dis-plugin simulate` 退出 0 并输出全部 6 个槽位及声明式命令结果。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) · [i43/tutorial/run.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/i43/tutorial/run.log) |
| `AC-42` | 3 | `pack` ZIP 两端可安装 | **不通过（阻塞缺证）** | Cloud TAP #207–#211（`W6-01b AC-42 cloud`）通过；Android `:core:school-packages`（`ExtensionPackZipVerificationTest` / `W605PluginEndToEndTest`）未到达。 | [cloud/gate.tap.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/cloud/gate.tap.log) |
| `AC-43` | 3 | 新空目录按指南复现教程 | **通过** | 直接从冻结 Cloud `docs/PLUGIN_SDK_GUIDE.md` 提取脚本块，在新空目录完成 `keygen` → `init` → 编辑 → `validate` → `sign` → `simulate` → `doctor`（11/11 pass, 0 warn/fail/skip）→ `pack`（1,682 字节）→ `verify` 全部退出 0；Cloud TAP #214 通过。 | [i43/tutorial/outer.exit](campus://artifacts/cis-final-s-round3-first.z7iaXQop/i43/tutorial/outer.exit) · [i43/tutorial/steps.summary](campus://artifacts/cis-final-s-round3-first.z7iaXQop/i43/tutorial/steps.summary) · [i43/tutorial/run.log](campus://artifacts/cis-final-s-round3-first.z7iaXQop/i43/tutorial/run.log) |

## 首轮阻断明细与定位线索

1. **阻断位置**：`R0-1`（Android 冷全量）→ `:app:testDebugUnitTest` → `cn.edu.haut.campus.CourseSandboxAppNavigationTest#timetableEntryRunsOfflineSandboxAndOnlyRestoresDraftInItsProfile`。
2. **原始异常**：
   - `androidx.compose.ui.test.ComposeTimeoutException: Condition still not satisfied after 15000 ms`
   - 调用栈：`CourseSandboxAppNavigationTest.awaitText(CourseSandboxAppNavigationTest.kt:165)` ← `openFromTimetable(CourseSandboxAppNavigationTest.kt:152)` ← `timetableEntryRunsOfflineSandboxAndOnlyRestoresDraftInItsProfile(CourseSandboxAppNavigationTest.kt:134)`，耗时 `22.727s`。
3. **只读源码上下文线索**：
   - 第 124–128 行：测试处于课表 Tab 下的选课沙盘子页面并完成第一离线档案校验。
   - 第 130–133 行：在 `local { ... }`（`Dispatchers.IO` 协程 + 主 Looper 轮询）内创建第二离线档案并执行 `sessions.switchProfile(other.id)` 及 `prepareProfile(...)`。
   - 第 134 → 150–152 行：`openFromTimetable()` 中 `awaitText("课表", substring = false)` 通过并点击底栏 `"课表"` 节点后，等待 `"选课沙盘"` 入口出现超时 15 秒。建议建修复卡核查 `switchProfile` 切换后 `MainActivity` 导航复位与 Robolectric Compose 同步竞态，经交叉审阅合入后在新成对 SHA 从 R0 整轮重跑。
4. **未阻断但须知**：
   - 本轮未修改任何产品代码或测试代码，未对失败的 `android-full` 执行重试。
   - Cloud W4-07 分页游标修复在 `R0-3` 已通过实证（449/449 + 10/10 + PG 0004–0011 全通，残留 0），较第二轮阻断已闭环。

## `DEVICE_TESTED 待用户` 清单（不计入通过）

以下只能在真实物理设备或真实学校账号上证明的项单列待用户确认，**不计入通过，也不冒充通过**：

- 真机通知样式与四款系统桌面小组件实际外观；
- TalkBack 读屏与 200% 系统字号在真实设备上的实际渲染与焦点顺序；
- 厂商 ROM 后台限制下的实况进度节拍与本地提醒准点性；
- 真机扫码定位起点与旧版已发布 APK 覆盖安装迁移；
- 真实学校账号（已登录、非合成环境）下的只读教务同步与预约执行（未达 `SCHOOL_VERIFIED`）。

## 结论与待办

- [x] **不通过**（第一独立验收人首验结论）
- [ ] 全部通过

**后续动作**：待第二独立验收人按 §14.3 复核本报告并追加 `SECOND-REVIEW.md` 后，由主代理为 `CourseSandboxAppNavigationTest` 切换档案后导航超时问题建立修复卡，修复并合入新冻结成对 SHA 后，依 §14.3 规则 3 从 R0 启动下一轮整轮重跑。
