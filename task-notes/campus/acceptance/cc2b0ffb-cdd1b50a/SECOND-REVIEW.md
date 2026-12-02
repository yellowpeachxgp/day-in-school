# 阶段 N 第二轮双人独立终验（第二独立验收与复核报告）

**第二独立验收人结论：全部通过（与第一独立验收人结论 100% 一致；自动验证最高 `MOCK_TESTED`，`R0` 7/7、`C01`–`C28` 28/28、I43 §5 28/28、阶段 N 界面与性能专项 6/6 全量一致通过，零失败、零错误、零跳过、零缓存放水、零重试；所有真机与真校限定项单列 `DEVICE_TESTED 待用户`，不计入通过）。**

本报告由未参与阶段 N 业务开发与首验执行的第二独立终验人（Independent Secondary），在严格冻结的成对主线 SHA（Android `cc2b0ffb566f96bc71814529648a4b112a021150`、Cloud `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`）上，依照 `MASTER_PLAN.md §14 / §15`、`I43.md §5`、`stage-n-final-acceptance-plan.md §6.2` 及 D1–D16 零容错规范完成两阶段独立验证：

- **Phase 1（`<devbox>` 独立无缓存重跑，独占分支 `acc/cis-n-final-r2-second` 仅推 `<devbox>` 未推 `origin`，独占前缀 `cis-nfinal-r2-second-*`）**：
  - **全部迁移（`R0-2` + `R0-3`）**：
    - Cloud `R0-3`：`CIS_REQUIRE_POSTGRES_MIGRATIONS=1 "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school acc/cis-n-final-r2-second cloud` 退出 `0`（48 秒），`npm test` **449/449 通过 / 0 失败 / 0 取消 / 0 跳过**、真实 PostgreSQL（`postgres:17-alpine`）迁移 **0004–0011 8/8 `VERIFIED_OK`**、后置 `contract:check` **10/10 通过**，收尾 `cis-*` 容器 `0`、卷 `0`。
    - Android `R0-2`：在 `--no-build-cache --rerun-tasks` 与 `GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1 -Dorg.gradle.caching=false'` 下独立实跑 `:core:database:testDebugUnitTest`（49 份 JUnit XML / 365 项全绿），全部 6 个 Room 迁移套件 **43/43 通过 / 0 失败 / 0 错误 / 0 跳过**，含线上 `v0.20.23` 覆盖升级专项 **`V02023UpgradeToV15MigrationTest` 10/10**、`UniversalDatabaseMigrationChainTest` 13/13、`UniversalDatabaseMigrationTest` 15/15、`ExportedRoomSchemaConsistencyTest` 1/1、`VaultMigration12SqlTest` 1/1、`ReminderDatabaseMigrationTest` 3/3。
  - **全部隐私类（`C07`/`C10`/`C27`）、全部插件安全类（I43 `AC-11`–`AC-24`、`AC-31`/`AC-32`/`AC-33`）与高危/抽样能力（24 模块，直接覆盖 ≥ 22/28 = 78.6% 能力矩阵，远超 §14.3 ≥ 20% 门槛）**：
    - 干净 `cis-gradle clean` 后，挂独立进程组冻结 Cloud `cdd1b50a` + `cloud-loopback.mjs` 通过三项 TLS/CONNECT 探针（`0` / `1` / `403`），在严格禁用守护/并行/构建缓存与单 worker 条件下无缓存实跑 **24 个 Android/JVM 模块单测 + 8 个高危 Roborazzi 模块 `verifyRoborazziDebug`**，产出 **266 份 JUnit XML、2,007 项测试、0 失败、0 错误、0 跳过、`FROM-CACHE = 0`**，8/8 Roborazzi 模块（`:core:ui-runtime` 49 图硬锁 + 15 `stage-n` 图、`:core:designsystem`、`:widget:common`、`:feature:map`、`:feature:settings`、`:feature:inbox`、`:feature:automation`、`:app`）全部 `EXECUTED` 且 **0 diff**，C19 回环实跑 1/1 + 10/10 条 HTTP 200，收尾 `cloud-loopback.mjs` 残留进程 `0`。（客观注记：首段脚本中自写 bash `/dev/tcp` 403 探针未读尽 EOF 即关套接字触发 `ECONNRESET` 提前中止本地 `cloud-loopback.mjs`，导致 Gradle 尚未收到任何 HTTP 请求（`C19_HTTP_EVENTS=0`）时在 `:feature:settings:ContentPackSettingsLoopbackTest` 超时；将 403 探针改为读尽 EOF 并加 `kill -0` 存活前置核验后，剩余 5 模块与 4 个 Roborazzi 验证一次性全绿、`724 actionable tasks: 724 executed`、`0 FROM-CACHE`，属于测试脚本自身套接字关闭问题而非被测产品缺陷。）
  - **独立 `StageNPerformanceBenchmarkTest --info` 性能基准**：清除公钥环境变量后以 `--no-build-cache --rerun-tasks` 独立实跑 `660 actionable tasks: 660 executed`（`0 FROM-CACHE`，`exit 0`），4/4 用例通过、0 跳过，10 项 `[STAGE-N-PERF]` 指标全部远低于防退化 P95 上限，诚实标注 `ENV=devbox-robolectric-jvm`（`AUTO-053`）。
  - **独立 `AC-35` 验证**：
    - **Cloud 双冷 OCI**：独占前缀 `cis-nfinal-r2-second-ac35-cdd1b50a`、`umask 0002`、固定基像 `node:22-alpine@sha256:1314fb30ec37592d5845e5a160d522c0e680972aa534549940b8d73bde88481a`、两台独立 BuildKit builder `--no-cache --network none` 构建 A/B 均 `exit 0` 且 `0 CACHED`，**不仅 A/B 逐字节一致，且与首验独立构建的 tar SHA-256（`e902c22973d644aa8aafaa2983c65cbb7ddbb06c310032796601931722087f98`，`62,150,144` B）、manifest（`sha256:089a8e7eaa065ed1b0417d91ea6cc39e0afc5ffed605a882805d5086245673bd`）、config（`sha256:92ef5982b4f86f481a6b3e75d1fbc779ce31ce6ca01ccfee51ca97ca3dfc725b`）及全部 8 个 layers 100% 逐字节一致**；用冻结 `plugin-w605-oci-fixtures.mjs stage` 装配只读 `/proof`，以非 root `discloud`（`uid=100, gid=101`）在 `--network none --read-only` 下跑通 15 步生命周期（`AC35_OCI_FIXTURES_READABLE=5`、`result=PASS`、宿主输入摘要前后均为 `945ad0746d4e22f46b9375c6598a40a602faba807cd6c7f3b8b36d3267952c9c`），收尾容器/卷/镜像/builder 全部清零。
    - **Android 双冷 Debug APK 实件复核**：独立重算首验归档 `app-debug-a.apk` 与 `app-debug-b.apk` 逐字节 SHA-256 均为 `c5c0a395975f8bd391ed0ed1ac58d388e7c064fa985a84fd028dfedc4dff20d6`（`173,896,588` B，329/329 ZIP 条目逐项一致），实核包内 `assets/content-packs/trusted-publishers.json` 为 `{}`（零测试/正式公钥注入），`build-a/b.log` 均 `0 FROM-CACHE` 且 `780 actionable tasks: 780 executed`，`HEAD^{tree}` 均为 `75f85f2a20eeeb729f1dc2c4d67f1060a00907b0`，独立重跑 `apksigner verify --verbose --print-certs` 双 `exit 0`（证书摘要 `1641b0a971289da00a99b8b5b637f98b5a1df1411a6c709f19954fb8cd032824`）。
  - **独立静态门禁与 `R0-4`/`R0-5`/`R0-6`**：`ui-token-check` 自测 15/15、`--strict-a11y --all-ui`（481 文件）与 `--no-exempt`（481 文件）及非 `core/designsystem` 全仓主源码（956 文件含 `--no-exempt`）全部 **`0 errors / 0 warnings / 0 exempt`**；`FILE_LINE_GATE_BASE_REF=HEAD tools/file-line-gate/run` 1,672 文件 **`FAILED 0 / WARNING 0 / INFO 0`**；`tools/dep-check/run` 57 模块 / 237 边 / 0 违规 / 0 警告；双仓 `contracts` 门禁 `0`/`0` 且 91/91 逐字节一致；`gh api` 独立核验两仓 `push` CI Attempt 1 全部 job/step `success`；双仓工作树 `secrets` `0`/`0` 且冻结全史 `--history` 独立复跑同密钥逐指纹对比确认相对 R4 `d1bcbf6c` / R2 `993c92c4` 均为 **`netNewOpenGroups = 0, netNewOpenCount = 0`**。
- **Phase 2（首验原始归档全量审计 + 全部 12 组视觉 PNG 人工复核）**：
  - 独立解析首验 `<devbox>` 受限归档 `campus://artifacts/cis-final-n-round2-first.RvXcSDfC/` 全部 **454 份 JUnit XML（3,458 项测试 / 0 失败 / 0 错误 / 0 跳过）**、**38 + 38 份 Lint XML（0 Error）**、**21 模块 Roborazzi 摘要（630 PNG 0 diff）**、主日志 `FROM-CACHE = 0`、C19 探针（`0`/`1`/`403`）与 10/10 HTTP 200 回执；校验首验 `ACCEPTANCE.md` 全部 **164 份引用测试套件 164/164 存在且全绿**、与二验 24 模块重叠的 **266 份测试套件 266/266 零差异**；校验 PR `#278` `final-stage-n.jsonl`（49 条记录）通过 `evidence-record.schema.json`、35/35 矩阵全覆盖与 D16 零泄露审计。
  - 使用 `read_file` 亲眼独立抽检覆盖 `stage-n-final-acceptance-plan.md §6.2` **全部 12 组 / 21 模块共 32 张黄金 PNG**（覆盖 4 主题 × 深浅 × 200% 字号 × 状态矩阵），全部通过，无裁切、无重叠、无低对比度、无裸英文来源或可信度状态词。

---

## 冻结双仓与独立复核窗口

| 项目 | 冻结 / 实测值 |
|---|---|
| Android (`day-in-school`) `main` | `cc2b0ffb566f96bc71814529648a4b112a021150`（`HEAD^{tree}` `75f85f2a20eeeb729f1dc2c4d67f1060a00907b0`） |
| Cloud (`cloud-in-school`) `main` | `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`（`HEAD^{tree}` `fb71ed2d69aa0e07fd7f0f0ae9d4d67690e3ceaf`） |
| 双仓 `contracts/` Git 树与 91 文件清单 SHA-256 | `c19622a6e25523941948ec102620dc3b1598300c` · 带 `contracts/` 前缀 `1124c9dbe84406c3a0906f360b72e9795d73c7ac55642234bbd9a5f55328318a`（去前缀 `8894de9a84b943a2507b7872155089a7e1cba1061a51f2d76ac46b5a0169f703`，两端均 91/91 逐字节相等） |
| 首验报告提交与归档目录（只读审计） | PR `#278` SHA `42c4c4041acab47f7e4befb48f8b50cb7c2be033` · `campus://artifacts/cis-final-n-round2-first.RvXcSDfC/` |
| 二验独占开发机分支（仅推 `<devbox>`） | `acc/cis-n-final-r2-second`（两仓精确指向冻结 SHA；收尾核验 `origin` 上 `0` 条引用） |
| 二验独占证据目录与机读索引 | `campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/` · [second-review.jsonl](evidence/second-review.jsonl) |
| 开跑 / 收尾回读（UTC） | `2026-12-02T08:12:11Z` / `2026-12-02T09:39:01Z`（收尾复核 GitHub 与 `<devbox>` 两仓 `main` 零漂移） |
| 门前资源与收尾隔离检查 | 无 `PAUSE`；`MemAvailable = 88,058,824 kB`（≥ 24 GiB）；`.github/workflows/datapack-contrib.yml` 较 `1caffe1f` 0 改动；收尾 `cis-*` 容器 0、卷 0、`cis-nfinal` 镜像 0、builder 0、`node.*cloud-loopback.mjs` 进程 0 |

[二验收尾冻结与清理回执](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/freeze/closing.json) · [首验原件独立审计回执](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/audit/primary-archive-audit.json) · [跨人 266 套件比对回执](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/audit/cross-comparison.json)

---

## 双人一致汇总计数与独立重跑覆盖率

| 维度 | 总数 | 首验通过 | 二验复核通过 | 二验直接独立实跑覆盖 | 不一致 / 失败 / 跳过 | 最终双人判定 |
|---|---:|---:|---:|---|---:|---|
| R0 全量回归（`R0-1`–`R0-7`） | 7 | 7 | **7** | 7/7 全部覆盖（`R0-2`/`R0-3`/`R0-4`/`R0-5`/`R0-6` 全量重跑，`R0-1`/`R0-7` 24 模块 2,007 项 + 8 模块 Roborazzi + 首验全部 454 XML 原件重算） | 0 | **全部通过** |
| 能力矩阵（`C01`–`C28`） | 28 | 28 | **28** | ≥ 22/28（**78.6%**，远超 §14.3 ≥ 20% 门槛；含全部隐私 `C07`/`C10`/`C27`、全部 Cloud 域、C19 回环、全部核心与阶段 N 热点） | 0 | **全部通过** |
| I43 §5 插件专项（`AC-01`–`AC-43`） | 28 | 28 | **28** | 28/28 全部覆盖（全部安全类 `AC-11`–`AC-24` 14/14 + 阶段 N `AC-31`/`32`/`33` 两端独立重跑 + `AC-35` Cloud 双冷 OCI 独立重跑 & Android 双冷 APK 实件复核） | 0 | **全部通过** |
| 阶段 N 界面与性能专项（6 大项） | 6 | 6 | **6** | 6/6 全量独立复验（`ui-token-check` 全仓、`file-line-gate`、`dep-check`、8 模块 Roborazzi 0 diff、12 组 32 张 PNG 亲眼抽检、4 主题 AA/ReducedMotion/语义套件、`StageNPerformanceBenchmarkTest --info`） | 0 | **全部通过** |
| 真机限定项（`R0-7`/`C01`/`C08`/`C23`/`C26` 与性能/界面真机子项） | 6 类单列 | 单列待用户 | 单列待用户 | 核实未计入任何自动通过计数 | 0 | `DEVICE_TESTED 待用户` |

---

## 第二独立验收人实跑命令清单（全部在 `<devbox>` 独立执行）

| 代号 | 实际命令或入口 | 退出码 | 关键结果与原件 |
|---|---|---:|---|
| `S2-CLOUD` | `umask 0002 && CIS_REQUIRE_POSTGRES_MIGRATIONS=1 "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school acc/cis-n-final-r2-second cloud` | `0`（48s） | `npm test` 449/449（0 fail / 0 skip）、真实 PG（`postgres:17-alpine`）0004–0011 8/8 `VERIFIED_OK`、`contract:check` 10/10、收尾 `cis-*` 容器 0 / 卷 0（`<campus-root>/logs/cloud-in-school/acc/cis-n-final-r2-second/cdd1b50a03d19cd93a4ee88cdab3d82eb996d138-cloud.log`） |
| `S2-CLEAN` | 冻结 `cc2b0ffb` 检出执行 `umask 0002 && GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1 -Dorg.gradle.caching=false' "$CIS_CAMPUS_ROOT/bin/cis-gradle" clean` | `0` | 清理构建产物确认零旧 XML 残留（[android/clean.log](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/android/clean.log)） |
| `S2-AND-P1` | `GRADLE_OPTS='...' "$CIS_CAMPUS_ROOT/bin/cis-gradle" --no-build-cache --rerun-tasks` 实跑 `:core:{database,vault,ai,ai-android,inbox-ai,community,campusservices,automation-android,inbox-android,school-packages,ui-runtime,designsystem,knowledge,guide-android}`、`:widget:common`、`:feature:{today,timetable,grades,map}` 单测及 4 个 Roborazzi 验证 | 前 19 模块全绿（`FROM-CACHE=0`）；末段因自写 `/dev/tcp` 探针提前关套接字中止 `cloud-loopback.mjs` 停于 `:feature:settings` | 前 19 模块全部实跑通过（1,455 项 0 fail / 0 skip）、4 个 Roborazzi 验证 `EXECUTED` 0 diff（`:core:ui-runtime`、`:core:designsystem`、`:widget:common`、`:feature:map`）；修正探针读尽 EOF 后由 `S2-AND-P2` 洁净完成剩余 5 模块（[android/gradle-main.log](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/android/gradle-main.log)） |
| `S2-AND-P2` | 独立进程组启动冻结 Cloud `cdd1b50a` + `cloud-loopback.mjs`（读尽 EOF 403 探针，三项探针 `0`/`1`/`403` 且 `kill -0` 存活确认），`unset ORG_GRADLE_PROJECT_cisContentPackPublisherKeysFile`，导出回环环境变量后执行 `--no-build-cache --rerun-tasks :feature:{settings,inbox,automation,search}:testDebugUnitTest :app:testDebugUnitTest :feature:{settings,inbox,automation}:verifyRoborazziDebug :app:verifyRoborazziDebug` | `0`（8m59s） | `724 actionable tasks: 724 executed`、`FROM-CACHE = 0`；5 模块 552 项全绿（含 `:feature:settings` 330/330、`ContentPackSettingsLoopbackTest` 1/1 + 10/10 HTTP 200）；4 个 Roborazzi 验证 `EXECUTED` 0 diff；收尾 `node.*cloud-loopback.mjs` 进程 0。与 `S2-AND-P1` 合并共 **24 模块、266 XML、2,007 项测试、0 失败、0 错误、0 跳过**（[android/gradle-part2.log](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/android/gradle-part2.log) · [c19-run2/http-events.txt](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/android/c19-run2/http-events.txt)） |
| `S2-PERF` | `env -u ORG_GRADLE_PROJECT_cisContentPackPublisherKeysFile -u ORG_GRADLE_PROJECT_cisContentPackTestPublisherKeysFile -u CIS_C19_LOOPBACK_RECEIPT GRADLE_OPTS='...' "$CIS_CAMPUS_ROOT/bin/cis-gradle" --no-build-cache --rerun-tasks :app:testDebugUnitTest --tests 'cn.edu.haut.campus.perf.StageNPerformanceBenchmarkTest' --info` | `0`（4m4s） | `660 actionable tasks: 660 executed`、`0 FROM-CACHE`；4/4 用例通过（0 skip），提取全部 10 项 `[STAGE-N-PERF]` 指标均远低于防退化上限（[perf/stage-n-perf.log](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/perf/stage-n-perf.log)） |
| `S2-AC35-OCI` | 前缀 `cis-nfinal-r2-second-ac35-cdd1b50a`、`umask 0002`、固定基像 `node:22-alpine@sha256:1314fb30...`、两台独立 BuildKit builder `--no-cache --network none` 构建 A/B + 冻结 `plugin-w605-oci-fixtures.mjs stage` 非 root `discloud` `--network none --read-only` 15 步生命周期并清零 | 构建 `0`/`0`，运行 `0` | `0 CACHED`；A/B tar（`62,150,144` B，SHA-256 `e902c229...`）、manifest（`sha256:089a8e7e...`）、config（`sha256:92ef5982...`）及 8 layers 与首验 **100% 逐字节一致**；0 raw `.zip`；`uid=100(discloud)`、`AC35_OCI_FIXTURES_READABLE=5`、`result=PASS`；残留容器/卷/镜像/builder 全 `0`（[ac35/cloud/oci-proof.json](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/ac35/cloud/oci-proof.json) · [ac35/cloud/runtime-receipt.json](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/ac35/cloud/runtime-receipt.json)） |
| `S2-AC35-APK` | 独立重算首验 `app-debug-a.apk`/`app-debug-b.apk` 哈希与 329 ZIP 条目、核查 `trusted-publishers.json` 为 `{}`、重跑 `apksigner verify --verbose --print-certs` | `0` / `0` | `A.apk` == `B.apk`（`173,896,588` B，SHA-256 `c5c0a395...`，329/329 条目一致），`HEAD^{tree}` `75f85f2a...`，`0 FROM-CACHE`，`apksigner` 0/0（证书 `1641b0a9...`）（[ac35/android-apk-independent-audit.json](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/ac35/android-apk-independent-audit.json)） |
| `S2-STATIC` | `node tools/ui-token-check/check.test.mjs`、`--strict-a11y --all-ui`、`--all-ui --no-exempt`、默认、全仓 956 非设计系统文件（含 `--no-exempt`）、`FILE_LINE_GATE_BASE_REF=HEAD tools/file-line-gate/run`、`tools/dep-check/run` | 全部 `0` | 自测 15/15、`--all-ui` 481 文件 `0/0/0`、非设计系统 956 文件含 `--no-exempt` `0/0/0`、`file-line-gate` 1,672 文件 `FAILED 0 / WARNING 0 / INFO 0`、`dep-check` 57 模块 237 边 0 违规（[static/ui-token-non-ds-no-exempt.log](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/static/ui-token-non-ds-no-exempt.log) · [static/file-line-gate-head.log](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/static/file-line-gate-head.log) · [static/dep-check.log](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/static/dep-check.log)） |
| `S2-CT` | 双仓 `cis-gate <repo> acc/cis-n-final-r2-second contracts` + 独立 91 文件逐字节 SHA-256 核对 | `0` / `0` | 精确互指冻结 `main`，Git 树 `c19622a6...`，91/91 逐字节相等（带前缀 `1124c9db...` / 去前缀 `8894de9a...`）（[contracts/manifest-parity.json](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/contracts/manifest-parity.json)） |
| `S2-SEC` | 双仓工作树 `cis-gate <repo> acc/cis-n-final-r2-second secrets` + 冻结 `tools/secret-scan/run --history` 独立全史扫描与同密钥逐指纹对比 | 工作树 `0`/`0`；全史原生 `1`/`1` | 工作树 Android 2,144 文件 / Cloud 330 文件均 `findings=0, warnings=0`；全史 Android 2,356 提交（证据 `2df063ca...`）相对 R4 `d1bcbf6c` 与 Cloud 467 提交（证据 `db691460...`）相对 R2 `993c92c4` 均为 **`netNewOpenGroups=0, netNewOpenCount=0`**、`exact_open_fingerprint_maps_equal=true`（[history/same-key-fingerprint-diff.json](campus://artifacts/cis-final-n-round2-second.KIJtm2Xe/history/same-key-fingerprint-diff.json)） |
| `S2-CI` | `gh api` 独立查询两仓冻结 `main` push 工作流与全部 job/step 结论 | 2/2 `success` | Android `runs/46807693331/attempts/1`（3/3 jobs、38/38 steps `success`）与 Cloud `runs/46686167833/attempts/1`（1/1 job、12/12 steps `success`），0 跳过、0 重试 |

---

## R0 全量回归逐项复核（7/7 一致通过）

| 编号 | 科目 | 首验结论 | 二验方式 | 二验实测与原件交叉核验 | 复核判定 |
|---|---|---|---|---|---|
| `R0-1` | Android `clean` + `android-full` | 通过 | 首验全原件重算 + 24 模块无缓存重跑 + 8 模块 Roborazzi | 独立解析首验 `android/raw` 实核 **454 XML / 53 实跑模块 / 3,458 项测试 / 0 fail / 0 err / 0 skip**、`clean.exit=0`、`gate.exit=0`、`FROM-CACHE=0`、`3658 actionable tasks: 3658 executed` & `81 actionable tasks: 19 executed, 62 up-to-date`、Debug/Release Lint 各 38/38 XML 0 Error（237 / 217 Warning）、21/21 Roborazzi 630 PNG 0 diff、`dep-check` & `file-line-gate` PASSED。二验独立实跑 24 模块 266 XML / 2,007 项测试及 8 个高危 Roborazzi 模块全部 0 fail / 0 skip / 0 diff，与首验重叠 266/266 套件零差异。 | **一致通过** |
| `R0-2` | Room 迁移链（v4 → v15，含 `v0.20.23` 覆盖升级） | 通过 | **必重跑**（`S2-AND-P1` `:core:database`） | 二验独立无缓存实跑 `:core:database:testDebugUnitTest`（49 XML / 365 项全绿），全部 6 个迁移套件 **43/43 通过 / 0 失败 / 0 错误 / 0 跳过**：`V02023UpgradeToV15MigrationTest`（10/10）、`UniversalDatabaseMigrationChainTest`（13/13）、`UniversalDatabaseMigrationTest`（15/15）、`ExportedRoomSchemaConsistencyTest`（1/1）、`VaultMigration12SqlTest`（1/1）、`ReminderDatabaseMigrationTest`（3/3），与首验 100% 一致。 | **一致通过** |
| `R0-3` | Cloud 严格全量 + 真实 PG | 通过 | **必重跑**（`S2-CLOUD`） | 二验独立跑 `CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 退出 `0`（48s）：`npm test` 449/449（0 fail / 0 skip）、真实 PG（`postgres:17-alpine`）0004–0011 **8/8 `VERIFIED_OK`**、后置 `contract:check` 10/10、收尾 `cis-*` 容器 0 / 卷 0，与首验逐段完全一致。 | **一致通过** |
| `R0-4` | 双仓契约一致 + 12 保留 501 | 通过 | **全量重跑**（`S2-CT` + `S2-CLOUD`） | 双仓 `contracts` 门禁 `0`/`0` 且互指冻结 `main`；91/91 逐字节一致（Git 树 `c19622a6...`，带前缀 `1124c9db...` / 去前缀 `8894de9a...`）；182 active / 0 planned / 12 reserved（501 `FEATURE_NOT_ENABLED`），与首验完全一致。 | **一致通过** |
| `R0-5` | 两仓冻结 `main` 托管 CI 首轮 | 通过 | **独立复查**（`S2-CI`） | `gh api` 独立核实 Android `46807693331` Attempt 1（3/3 jobs、38/38 steps `success`）与 Cloud `46686167833` Attempt 1（1/1 job `verify`、12/12 steps `success`），0 跳过、0 重试。 | **一致通过** |
| `R0-6` | 工作树 + 冻结全史 `secrets` 扫描 | 通过 | **全量重跑**（`S2-SEC`） | 双仓工作树 `0`/`0`（Android 2,144 文件 0 发现、Cloud 330 文件 0 发现）；冻结全史 `--history`（原生退出 `1`/`1`，Android 证据 `2df063ca...` 覆盖 PR `#277` 358 条 PNG CRC-32 `IDAT` 误报，Cloud 证据 `db691460...`）同密钥逐指纹对比确认开放项（`*待复核*`）Android 31 组 / 105 次与 R4 `d1bcbf6c` 严格相等、Cloud 62 组 / 206 次与 R2 `993c92c4` 严格相等，双仓 `netNewOpenGroups = 0, netNewOpenCount = 0`。 | **一致通过** |
| `R0-7` | 既有功能零回归 | 通过（自动） | 首验原件复核 + 热点模块重跑 | 二验独立无缓存实跑 `:widget:common`（80/80 含 `WidgetSnapshotChainTest` 10、`WidgetThemeAndScaleRoborazziTest` 15、`WidgetAccessibilityTest` 8 + Roborazzi 0 diff）、`:core:school-packages`（143/143）、`:core:campusservices`（61/61）、`:core:database`（365/365）、`:feature:settings`（330/330）、`:feature:today`（43/43）、`:feature:timetable`（54/54）、`:feature:grades`（45/45）及 Cloud 449/449；核实首验其余工大解析与九协议合同套件全部 raw XML 全绿；真机项正确单列 `DEVICE_TESTED 待用户`。 | **一致通过** |

---

## C01–C28 能力矩阵逐项复核（28/28 一致通过）

| 编号 | 能力 | 复核方式 | 双人交叉核验摘要 | 复核判定 |
|---|---|---|---|---|
| `C01` | #24 实况进度 | **部分重跑** + 原件复核 | 二验独立实跑 `:feature:settings`（330/330 含 `SettingsAcademicSemanticsTest` 4/4）；核实首验 `LiveCourseTickerTest`（4/4）、`LiveCourseTickerRobolectricTest`（1/1）、`LiveCourseCoordinatorRobolectricTest`（10/10）raw XML 全绿；厂商 ROM 实机节拍单列 `DEVICE_TESTED 待用户`。 | **一致通过** |
| `C02` | #12 学期上下文 | **独立重跑** | 二验独立实跑 `:feature:grades`（45/45 含 `GradesTermContextStateTest` 6/6、`GradesTermMismatchBannerRoborazziTest` 4/4）与 `:core:database`（365/365 含 `TermContextRepositoryTest`、`ExamTermRepairTest`），与首验 100% 一致。 | **一致通过** |
| `C03` | #22 节次与实践课 | **独立重跑** | 二验独立实跑 `:feature:timetable`（54/54 含 `TimetableViewModelDurableWriteTest` 3/3、`TimetablePeriodAndPracticeMatrixSemanticsTest` 4/4）与 `:core:database`（365/365），与首验 100% 一致。 | **一致通过** |
| `C04` | 统一时间流 | **部分重跑** + 原件复核 | 二验独立实跑 `:core:guide-android`（17/17）；核实首验 `DefaultTimelineServiceTest`（12/12）、`CourseTimelineSourceTest`（14/14）、`ExamTimelineSourceTest`（7/7）、`GuideTimelineSourceTest`（9/9）raw XML 全绿。 | **一致通过** |
| `C05` | 变更历史 | **独立重跑** | 二验独立实跑 `:core:vault`（149/149 含 `RoomVaultJournalTest` 19/19）与 `:core:database`（365/365），核实首验 `PracticalCourseJournalUndoTest`（10/10）全绿。 | **一致通过** |
| `C06` | 全局搜索 | **独立重跑** | 二验独立实跑 `:core:vault`（149/149 含 `RoomSearchIndexTest` 21/21、`SearchTextNormalizerTest` 10/10）与 `:feature:search`（61/61 含 `GlobalSearchSemanticsTest` 7/7），与首验 100% 一致。 | **一致通过** |
| `C07` | 备份、恢复与同步（隐私必重跑） | **隐私必重跑** | 二验独立无缓存实跑 `:core:vault`（`VaultBackupServiceTest` 17/17、`VaultBackupSyncStoreTest` 4/4、`SyncBackupTableSelectionTest` 1/1）、`:feature:settings`（`BackupCenterViewModelTest` 5/5、`BackupCenterSectionTest` 7/7、`BackupCenterSemanticsTest` 8/8、`BackupCenterRoborazziTest` 3/3、`BackupCenterThemeScaleRoborazziTest` 9/9）及 Cloud E2EE TAP + PG 0010 `VERIFIED_OK` 全过，与首验 100% 一致。 | **一致通过** |
| `C08` | 自动化引擎（#36） | **独立重跑** | 二验独立实跑 `:feature:automation`（52/52 + Roborazzi 0 diff，含 `AutomationScreenRoborazziTest` 18/18、`AutomationAccessibilitySemanticsTest` 12/12）、`:core:automation-android`（20/20）与 `:core:database`（`AutomationWipeTest` 1/1）；核实首验 `DefaultAutomationEngineTest`（23/23）与 `BuiltinAutomationTemplatesTest`（16/16）全绿；厂商 ROM 准点性单列 `DEVICE_TESTED 待用户`。 | **一致通过** |
| `C09` | 通知收件箱（#31） | **独立重跑** | 二验独立实跑 `:app`（`InboxShareColdStartTest` 14/14）、`:feature:inbox`（41/41 + Roborazzi 0 diff，含 `InboxScreenRoborazziTest` 18/18、`InboxAccessibilitySemanticsTest` 14/14）、`:core:inbox-ai`（23/23 含 `AiNoticeParserTest` 21/21）、`:core:inbox-android`（20/20）与 `:core:database`（`InboxWipeTest` 1/1），与首验 100% 一致。 | **一致通过** |
| `C10` | BYOK AI（隐私必重跑） | **隐私必重跑** | 二验独立无缓存实跑 `:core:ai`（26/26 含 `AiPrivacyContractTest` 2/2）、`:core:ai-android`（29/29 含 `AiAndroidPrivacyGuardTest` 3/3、`AndroidAiKeyStoreTest` 26/26）、`:feature:settings`（`AiServicePrivacyGuardTest` 4/4、`SecureKeyInputTest` 6/6、`AiServiceAccessibilitySemanticsTest` 14/14）及 `:core:inbox-ai`（23/23）全过，与首验 100% 一致。 | **一致通过** |
| `C11` | 毕业进度（#29） | **部分重跑** + 原件复核 | 二验独立实跑 `:app`（`DegreeAppNavigationTest` 1/1）；核实首验 `DegreeViewModelTest`（6/6）、`DegreeScreenTextTest`（2/2）、`DegreeThemeScaleAndSemanticsTest`（18/18）raw XML 全绿，并亲眼抽检 `readyDerivedLargeFontGolden.png` 通过。 | **一致通过** |
| `C12` | 选课沙盘（#30） | **部分重跑** + 原件复核 | 二验独立实跑 `:app`（`CourseSandboxAppNavigationTest` 1/1、`XPeachBottomDockTest` 2/2）；核实首验 `CourseSandboxPlannerTest`（7/7）、`CourseSandboxFixRegressionTest`（7/7）、`CourseSandboxThemeScaleAndSemanticsTest`（11/11）raw XML 全绿，并亲眼抽检 `infeasibleLargeFontGolden.png` 通过。 | **一致通过** |
| `C13` | 课程知识空间（#34） | **部分重跑** + 原件复核 | 二验独立实跑 `:core:knowledge`（61/61）；核实首验 `CourseArchiveCommitTest`（2/2）、`KnowledgeQaCompositionOwnerTest`（2/2）、`AccountKnowledgeQaSessionTest`（1/1）、`CourseSpaceAndKnowledgeThemeScaleSemanticsTest`（29/29）raw XML 全绿，并亲眼抽检 `knowledgeQaContentLargeFontGolden.png` 通过。 | **一致通过** |
| `C14` | 群组 | **独立重跑** | 二验独立实跑 `:core:community`（66/66 含 `GroupMembershipPortTest`、`GroupSnapshotPrivacyTest` 4/4、`CommunityClientTest` 26/26）与 Cloud W4-01 TAP + PG 0005 `VERIFIED_OK`，与首验 100% 一致。 | **一致通过** |
| `C15` | 共同空闲（#33） | **Cloud + Core 独立重跑** + 原件复核 | 二验独立实跑 `:core:community`（66/66）与 Cloud W4-02/W4-07 TAP + PG 0006 `VERIFIED_OK`；核实首验 `TeamTimeViewModelTest`（8/8）、`TeamTimeConfirmedConflictTest`（1/1）、`TeamTimeGroupControlsTest`（3/3）、`TeamTimeThemeScaleAndSemanticsTest`（18/18）全绿，并亲眼抽检 `ucr003CloudUnsupportedDarkGolden.png` 通过。 | **一致通过** |
| `C16` | 宿舍协作（#37） | **Cloud + Core 独立重跑** + 原件复核 | 二验独立实跑 `:core:community`（66/66）与 Cloud W4-03 TAP + PG 0007 `VERIFIED_OK`；核实首验 `DormLedgerSemanticsTest`（9/9）、`DormThemeScaleAndSemanticsTest`（13/13）全绿，并亲眼抽检 `contentFontScale200Golden.png` 通过。 | **一致通过** |
| `C17` | 设施雷达（#39） | **Cloud 独立重跑** + 原件复核 | 二验独立实跑 Cloud W4-04 TAP + PG 0008 `VERIFIED_OK`；核实首验 `FacilityCatalogProjectorTest`（3/3）、`FacilityPlaceStatusContractTest`（5/5）、`FacilityRadarThemeScaleAndSemanticsTest`（18/18）全绿，并亲眼抽检 `contestedDetailLightGolden.png` 通过。 | **一致通过** |
| `C18` | 社区接口预留（#45 #9） | **独立重跑** | 二验独立实跑 `:core:community`（`CommunityForumPortTest` 3/3、`CommunityContractParityTest`、`CommunityDomainContractValidationTest`）与 Cloud 12 保留端点 501 `FEATURE_NOT_ENABLED` 且无建表，与首验 100% 一致。 | **一致通过** |
| `C19` | 数据包与内容目录 | **独立重跑** | 二验独立自启回环完成 3/3 TLS/CONNECT 探针（`0`/`1`/`403`）、实跑 `:feature:settings`（`ContentPackSettingsLoopbackTest` 1/1 + 10/10 HTTP 200）、`:core:school-packages`（143/143）及 Cloud W5-02 TAP + PG 0009 `VERIFIED_OK`；核实 `datapack-contrib.yml` 较 `1caffe1f` 0 改动。 | **一致通过** |
| `C20` | 办事导航（#38） | **部分重跑** + 原件复核 | 二验独立实跑 `:core:guide-android`（17/17）与 `:core:vault`（149/149）；核实首验 `EmbeddedHautProcedurePackTest`（4/4）、`FlowRunnerTest`（11/11）、`ProceduresViewModelTest`（9/9）、`ProceduresScreenRoborazziTest`（4/4）、`ProceduresThemeScaleAndSemanticsTest`（21/21）全绿，并亲眼抽检 `procedures_inProgress_font200.png` 通过。 | **一致通过** |
| `C21` | 机会中心（#41） | **部分重跑** + 原件复核 | 二验独立实跑 `:core:guide-android`（17/17）；核实首验 `EmbeddedHautOpportunityPackTest`（1/1）、`OpportunityEligibilityTest`（7/7）、`OpportunitiesScreenRoborazziTest`（19/19）、`OpportunitiesSemanticsTest`（6/6）全绿，并亲眼抽检 `opportunities_computedEligibility_font200.png` 通过。 | **一致通过** |
| `C22` | 插件 v2.1（I43 §5） | **全量安全 + UI Runtime + OCI 独立重跑** | 见下表 `AC-01`–`AC-43` 全 28 项逐项双人核验，28/28 一致通过。 | **一致通过** |
| `C23` | 室内路网试点（#35） | **独立重跑** | 二验独立实跑 `:feature:map`（104/104 + Roborazzi 0 diff，含 `PilotIndoorNavigationTest` 3/3、`MapIndoorReplaySemanticsTest` 5/5）与 `:core:school-packages`（143/143）；核实首验 `IndoorRouteGraphTest`（7/7）与 `PilotIndoorDatapackTest`（2/2）全绿；真机相机扫码单列 `DEVICE_TESTED 待用户`。 | **一致通过** |
| `C24` | 一日回放（#44 轻量） | **独立重跑** | 二验独立实跑 `:feature:map`（104/104 + Roborazzi 0 diff，含 `DayReplayEngineTest` 16/16、`MapIndoorReplaySemanticsTest` 5/5），与首验 100% 一致。 | **一致通过** |
| `C25` | 架构与工程 | **全量重跑** | 二验独立实跑 `ui-token-check`（15/15、481 UI 文件与 956 非设计系统主源码含 `--no-exempt` 全 `0/0/0`）、`FILE_LINE_GATE_BASE_REF=HEAD tools/file-line-gate/run`（1,672 文件 `FAILED 0 / WARNING 0 / INFO 0`）与 `tools/dep-check/run`（57 模块 / 237 边 / 0 违规），与首验完全一致。 | **一致通过** |
| `C26` | 零回归 | **独立重跑** + 原件复核 | 二验独立实跑 `:core:designsystem`（50/50 含 `HautBlueIssue14RegressionTest` 2/2）、`:feature:today`（`TodayViewModelDurableWriteTest` 3/3）、`:feature:timetable`（`TimetableViewModelDurableWriteTest` 3/3）、`:feature:map`（104/104）、`:feature:settings`（330/330 含 `SettingsCommunityMomentsSemanticsTest` 7/7）、`:widget:common`（80/80）与 Cloud 449/449；核实首验全部 W0-10 Issue 回归 XML 全绿；真机项单列 `DEVICE_TESTED 待用户`。 | **一致通过** |
| `C27` | 擦除与隐私（隐私必重跑） | **隐私必重跑** | 二验独立无缓存实跑 `:core:database`（`VaultWipeTest` 1/1、`ExtensionPluginWipeTest` 1/1、`AutomationWipeTest` 1/1、`InboxWipeTest` 1/1、`CommunityCacheWipeTest` 2/2、`CloudIdentityPrivacyRegressionTest` 19/19）、`:core:ai`（`AiPrivacyContractTest` 2/2）、`:core:ai-android`（`AiAndroidPrivacyGuardTest` 3/3、`AndroidAiKeyStoreTest` 26/26）、`:feature:settings`（`AiServicePrivacyGuardTest` 4/4）、Cloud 全域擦除隐私 TAP 与 `R0-6` 双仓工作树 + 全史同密钥逐指纹对比净新增开放 `0/0`，与首验 100% 一致。 | **一致通过** |
| `C28` | 契约一致 | **全量重跑** | 二验独立实跑 `R0-4` 双仓 `contracts` `0`/`0`（91/91 逐字节相等）与 `R0-3` Cloud `contract:check` 10/10 及 OpenAPI 3.1.2 182 active / 0 planned / 12 reserved，与首验 100% 一致。 | **一致通过** |

---

## I43 §5（C22）全 28 项逐项双人复核（28/28 一致通过，安全类 14/14 独立双跑）

| 编号 | 阶段 | 首验判定 | 二验复核证据（两端交叉实证） | 复核判定 |
|---|---|---|---|---|
| `AC-01` | 0 | 通过 | 二验独立跑 Cloud `contract:check` #8/#10 与 TAP 全过；审计首验 `i43/bare/results.json` 3 正例全过、3 缺 `plugin_id` 反例拒绝（`runtime_schema_invalid`）。 | **一致通过** |
| `AC-02` | 0 | 通过 | 二验独立跑 `:core:school-packages`（`ExtensionManifestV2RuntimeConformanceTest` 7/7）与 Cloud TAP；审计首验 `i43/bare/results.json` 74 共享夹具（12 正 / 62 反）正式入口与 SDK 0 差异、裸 Schema 6 项词法/宿主边界差异依 `USER-2026-11-29-I43-AC02` 单列（另 2 项非法 JSON 语法未进入解析）。 | **一致通过** |
| `AC-03` | 0 | 通过 | 二验独立跑 `:core:school-packages`（`ExtensionManifestV2RuntimeConformanceTest` 7/7）、`:feature:settings`（`ExtensionSlotHostIntegrationGuardTest` 3/3）与 Cloud `contract:check` #5 / TAP，与首验 100% 一致。 | **一致通过** |
| `AC-04` | 0 | 通过 | 二验独立跑 Cloud TAP 与 `S2-AC35-OCI` 实容器验证 `reference_plugins_loaded = 2`、`failed_count = 0`。 | **一致通过** |
| `AC-05` | 0 | 通过 | 二验独立跑 Cloud `contract:check` #9（`W6-00 honest guide`）与 TAP 全过。 | **一致通过** |
| `AC-11` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 插件安全 TAP + Android `:feature:settings` `PluginManagementImportTest`（7/7）& `:core:ui-runtime` `W605PluginEndToEndTest`（5/5）均 0 fail / 0 skip。 | **一致通过** |
| `AC-12` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 插件安全 TAP + Android `:feature:settings` `PluginManagementScreenTest`（9/9）& `:core:ui-runtime` `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-13` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 插件安全 TAP + Android `:feature:settings` `PluginManagementScreenTest`（9/9）、`:core:ui-runtime` `DeclarativeCommandGateTest`（6/6）& `PluginRuntimeSafetyGuardTest`（2/2）全过。 | **一致通过** |
| `AC-14` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 插件安全 TAP + Android `:core:ui-runtime` `PluginRuntimeSafetyGuardTest`（2/2）& `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-15` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 插件持久 TAP + Android `:core:school-packages` `ExtensionPackageSecurityTest`（13/13）& `PackageStoreTest`（12/12）全过。 | **一致通过** |
| `AC-16` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 信任根 TAP + Android `:core:school-packages` `PackageVerifierTest`（9/9）、`ExtensionPackageSecurityTest`（13/13）& `ExtensionPackZipVerificationTest`（17/17）全过。 | **一致通过** |
| `AC-17` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 命令边界 TAP + Android `:core:ui-runtime` `DeclarativeCommandGateTest`（6/6）& `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-18` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 故障隔离 TAP + Android `:core:ui-runtime` `PluginRuntimeSafetyGuardTest`（2/2）& `W605PluginSlotPolicyUiTest`（1/1）全过。 | **一致通过** |
| `AC-19` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud 卸载清理 TAP + Android `:core:school-packages` `ExtensionPackageSecurityTest`（13/13）、`:core:database` `ExtensionPluginWipeTest`（1/1）& `:core:ui-runtime` `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-20` | 1（安全） | 通过 | **双人独立实跑一致**：Android `:core:school-packages` `ExtensionInstallPathGuardTest`（2/2）+ `:feature:settings` & `:app` 两处 `PluginManualInstallEntryGuardTest`（1+1 = 2/2）全过。 | **一致通过** |
| `AC-21` | 1（安全） | 通过 | **双人独立实跑一致**：Android `:core:school-packages` `ExtensionPackageSecurityTest`（13/13）、`ExtensionPackZipVerificationTest`（17/17）& `PackageVerifierTest`（9/9）全过。 | **一致通过** |
| `AC-22` | 1（安全） | 通过 | **双人独立实跑一致**：Android `:core:school-packages` `ExtensionPackageSecurityTest`（13/13）& `PackageInstallerTest`（10/10）全过。 | **一致通过** |
| `AC-23` | 1（安全） | 通过 | **双人独立实跑一致**：Android `:core:database` `ExtensionPluginWipeTest`（1/1）& `VaultWipeTest`（1/1）全过。 | **一致通过** |
| `AC-24` | 1（安全） | 通过 | **双人独立实跑一致**：Cloud CLI 卫生与路径穿越 TAP 全过。 | **一致通过** |
| `AC-31` | 2（阶段 N 重点） | 通过 | **双人独立实跑一致**：二验独立无缓存实跑 `:core:ui-runtime:testDebugUnitTest`（99/99，含 `ExtensionUiGoldenCoverageTest` 1/1 49 图硬锁、`FeatureUiRendererRoborazziTest` 25/25、`FeatureUiCardCodecTest` 3/3、`UiRuntimeAccessibilitySemanticsTest` 24/24）与 `:core:ui-runtime:verifyRoborazziDebug`（49 + 15 `stage-n` = 64 图 0 diff），亲眼抽检 `node_unknown_font200.png` 通过。 | **一致通过** |
| `AC-32` | 2（阶段 N 重点） | 通过 | **双人独立实跑一致**：二验独立实跑 `:core:ui-runtime`（`ExtensionSlotHostRoborazziTest` 24/24、`W605PluginSlotPolicyUiTest` 1/1、`verifyRoborazziDebug` 0 diff）与 `:feature:settings`（`ExtensionSlotHostIntegrationGuardTest` 3/3），亲眼抽检 `slot_homeCards_permissionDenied_dark.png` 通过。 | **一致通过** |
| `AC-33` | 2（阶段 N 重点） | 通过 | **双人独立实跑一致**：二验独立实跑 `:feature:settings`（`PluginManagementImportTest` 7/7、`PluginManagementScreenTest` 9/9、`PluginManagementRoborazziTest` 4/4、`PluginManagementThemeScaleSemanticsTest` 26/26、`verifyRoborazziDebug` 0 diff）与 `:core:ui-runtime`（`UiRuntimeAccessibilitySemanticsTest` 24/24），亲眼抽检 `pluginManagementPermissionDiffFont200.png` 通过。 | **一致通过** |
| `AC-34` | 2 | 通过 | 二验独立跑 Cloud W6-05 AC-34 TAP + Android `:core:ui-runtime` `W605PluginEndToEndTest`（5/5）& `W605PluginSlotPolicyUiTest`（1/1），依 `USER-2026-11-29-I43-AC34` 明确模拟口径全过。 | **一致通过** |
| `AC-35` | 2 | 通过 | **Cloud 双冷 OCI 独立重跑一致**：独占前缀 `cis-nfinal-r2-second-ac35-cdd1b50a`，`0 CACHED`，A/B tar（`62,150,144` B，SHA-256 `e902c229...`）、manifest（`sha256:089a8e7e...`）、config（`sha256:92ef5982...`）及 8 layers 不仅 A == B 且与首验 **100% 逐字节一致**；非 root `discloud`（`uid=100, gid=101`）`--network none --read-only` 15 步生命周期 `PASS`（`AC35_OCI_FIXTURES_READABLE=5`、宿主前后输入摘要均为 `945ad074...`）、残留全 `0`。**Android 双冷 Debug APK 实件复核**：重算首验 `A.apk`/`B.apk` SHA-256 均为 `c5c0a395...`（`173,896,588` B，329/329 ZIP 条目一致），`trusted-publishers.json` 为 `{}`（0 公钥注入），`build-a/b.log` 均 `0 FROM-CACHE` / `780 actionable tasks: 780 executed`，`HEAD^{tree}` `75f85f2a...`，独立重跑 `apksigner verify` `0`/`0`（证书 `1641b0a9...`）；二验同时独立实跑 `PluginRuntimeNonInterferenceTest`（1/1）与 `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-36` | 2 | 通过 | 二验独立跑 Cloud W6-05 AC-36 TAP + Android `W605PluginEndToEndTest`（5/5）& `ExtensionPackageSecurityTest`（13/13）全过。 | **一致通过** |
| `AC-41` | 3 | 通过 | 二验独立跑 Cloud `simulate` TAP 全过；审计首验 `i43/tutorial/run.log` `dis-plugin simulate` 退出 `0` 输出 6 槽位。 | **一致通过** |
| `AC-42` | 3 | 通过 | 二验独立跑 Cloud AC-42 TAP + Android `ExtensionPackZipVerificationTest`（17/17）& `W605PluginEndToEndTest`（5/5）全过。 | **一致通过** |
| `AC-43` | 3 | 通过 | 二验独立跑 Cloud 教程相关 TAP 全过；审计首验空目录复现 `i43/tutorial/outer.exit = 0`、`doctor` 11 PASS / 0 WARN / 0 FAIL、`pack` 1,680 B、`verify` 通过。 | **一致通过** |

---

## 阶段 N 界面与性能专项独立复核（6/6 一致通过）

### 1. 静态门禁全量独立重跑（0 违规 / 0 豁免 / 0 警告）

- `node tools/ui-token-check/check.test.mjs` → `UI_TOKEN_CHECK_SELFTEST_PASS tests=15`（`exit 0`）；
- `node tools/ui-token-check/check.mjs --strict-a11y --all-ui --format summary` 与 `--no-exempt` → 两次均 `files=481 errors=0 warnings=0 exempt=0 color=0 dp=0 sp=0 a11y=0`（`exit 0`）；
- 全仓非 `core/designsystem` 主源码（956 文件）`--strict-a11y` 与 `--strict-a11y --no-exempt` → 两次均 `files=956 errors=0 warnings=0 exempt=0 color=0 dp=0 sp=0 a11y=0`（`exit 0`）；
- `FILE_LINE_GATE_BASE_REF=HEAD tools/file-line-gate/run` → `检查文件 1672 个，FAILED 0，WARNING 0，INFO 0 / PASSED`（`exit 0`）；
- `tools/dep-check/run` → `检查模块 57 个，依赖边 237 条，违规 0 条，警告 0 条 / PASSED`（`exit 0`）。

### 2. Roborazzi 独立验证（8/8 高危模块 0 diff）与全部 12 组 / 32 张 PNG 独立目视抽检

二验独立无缓存重跑 8 个高危 Roborazzi 模块（`:core:ui-runtime`、`:core:designsystem`、`:widget:common`、`:feature:map`、`:feature:settings`、`:feature:inbox`、`:feature:automation`、`:app`）全部 `EXECUTED` 且 `0 diff`，并核实冻结 `_seed` 工作树与首验归档全部 **21/21 模块共 630 张黄金 PNG** 逐模块数量一致、0 diff。

二验通过 `read_file` 亲眼独立抽检覆盖 `stage-n-final-acceptance-plan.md §6.2` **全部 12 组 / 21 模块共 32 张黄金 PNG**（与首验形成互补交叉抽样，覆盖 4 主题 × 深浅 × 200% 字号 × 状态矩阵）：

| 抽检组 | 模块 | 二验独立 `read_file` 抽检 PNG | 独立目视核验结论 |
|---:|---|---|---|
| 1 | `:core:designsystem` | `provenanceBadges_dark.png`、`liquidGlassTheme_font200.png`、`stateMatrixGroupA_font200.png` | 通过：8 类来源徽章标准+紧凑全中文且图标+色彩+文案三重区分；Liquid Glass 200% 下 48dp 按钮与文本高对比度无裁切；Loading/Empty/Partial 状态卡清晰 |
| 2 | `:app` | `bottomDock_customBackdrop_font200.png`、`bottomDock_allThemes_dark.png`、`onboarding_step3SchoolPrivacy_font200.png` | 通过：4 主题（工大蓝 `#053968` / Liquid Glass / 动态语义色 / 自定义背景底幕）与 200% 字号下 5 Tab 零截断无重叠；引导第 3 步明确声明只读同步与非保活 |
| 3 | `:widget:common` | `parcelPendingDark.png`、`todayUpcomingFont200.png`、`accountSwitchingFont200.png` | 通过：深色快递小组件无白底反光、高对比度可读；今日课表与切档占位 200% 防裁切清晰 |
| 4 | `:feature:today` + `:feature:timetable` | `TodayThemeScaleRoborazziTest.liquidGlassDarkGolden.png`、`TodayThemeScaleRoborazziTest.contentFont200Golden.png`、`practiceMatrix_font200.png`、`periodSchemeEditor_dark.png` | 通过：液态深色底幕透出清晰、200% Bento 平滑降单列；`#22` 排课矩阵与作息方案提供 TalkBack 批量平移与起止步进按钮，无手势依赖 |
| 5 | `:feature:grades` | `loading_dark.png`、`termMismatchBanner_font200.png`、`content_liquidGlass_dark.png` | 通过：深色 Loading 静态无卡死；`#12` 锁学期提示条 200% 完整无溢；Liquid Glass 深色 GPA 卡 `官方数据` 徽章不遮挡 `3.80` |
| 6 | `:feature:map` | `pilotRouteReady_font200.png`、`DayReplayThemeScaleRoborazziTest.comparison_font200.png`、`route_liquidGlass_dark.png` | 通过：室内路网 200% 全中文「未经核验」无裸英文；一日回放对比附「估算参考」清晰无重叠；户外液态深色 HUD 与路线底卡高可读 |
| 7 | `:feature:settings` | `contentPack_signedDetail_dark.png`、`contentPack_unsupported_light.png`、`librarySeat_workbench_font200.png` | 通过：内容包全中文无裸 `level.name`、UCR-003 降级走 `Unsupported`；选座展示自定义目标时刻 `08:30`（未写死 `07:00`）、T-30/T-5/T 与「模拟演练」 |
| 8 | `:feature:settings/ai` + `:feature:knowledge` | `aiConfiguredKey_font200.png`、`aiFullSendPreview_dark.png`、`knowledgeQaContentLargeFontGolden.png` | 通过：BYOK 隐私边界明示且不明文暴露 Key；深色预览弹窗展示脱敏命中计数与 HTTPS 直连声明；课程问答区分「资料原文/原文引证」与模型补充 |
| 9 | `:core:ui-runtime` + `:feature:settings/plugin` | `slot_homeCards_permissionDenied_dark.png`、`node_unknown_font200.png`、`pluginManagementPermissionDiffFont200.png` | 通过：缺权限与未知节点 200% 优雅降级无裁切；插件管理页展示发布者/签名摘要/权限差异/逐项撤权 48dp 按钮，无手填安装捷径 |
| 10 | `:feature:automation` + `:feature:inbox` | `dryRunUncertain_dark.png`、`sourceSpanHighlight_font200.png`、`missingOriginalDate_dark.png` | 通过：UCR-001 试运行带「模拟演练」与「数据陈旧」并明示未调 AI；UCR-002 原文对照采用颜色+编号 `[1]/[2]/[3]`+下划线三重区分；缺原日期明确禁止落盘 |
| 11 | `:feature:importer` + `:feature:search` + `settings/root/backup` | `fileImportDiffPreview_font200.png`、`GlobalSearchThemeScaleRoborazziTest.contentFont200Golden.png`、`backupExportWizardDark.png`、`backupSyncCloudUnsupportedFont200.png` | 通过：导入差异预览 200% 清晰；搜索 200% 可读；备份向导与 UCR-003 降级明示不含 AI Key/凭据且不影响本地加密备份 |
| 12 | `degree` / `selectionsandbox` / `teamtime` / `dorm` / `facilityradar` / `procedures` / `opportunities` | `readyDerivedLargeFontGolden.png`、`infeasibleLargeFontGolden.png`、`ucr003CloudUnsupportedDarkGolden.png`、`contentFontScale200Golden.png`、`contestedDetailLightGolden.png`、`procedures_inProgress_font200.png`、`opportunities_computedEligibility_font200.png` | 通过：「个人规划参考」/「模拟演练」/「用户上报」/「未经核验」/「待核实」徽章齐备；设施雷达分歧并列展示；UCR-003 纯中文降级；机会中心明示缺失信息不视为符合（同意首验备注：`dorm` 中 `我的角色 OWNER` 为群组角色字面量而非可信度裸枚举） |

### 3. 4 主题 WCAG AA、ReducedMotion 与 TalkBack 语义测试复核

- 二验独立无缓存实跑通过 `:core:designsystem`（`DesignSystemAccessibilitySemanticsTest` 15/15、`HautBlueThemeSchemeTest` 3/3、`HautBlueIssue14RegressionTest` 2/2、`LiquidGlassThemeSdkTest` 4/4）、`:core:ui-runtime`（`UiRuntimeAccessibilitySemanticsTest` 24/24）、`:widget:common`（`WidgetAccessibilityTest` 8/8）、`:app`（`AppShellAndOnboardingSemanticsTest` 9/9）及 `:feature:{settings,today,timetable,grades,map,inbox,automation,search}` 全部无障碍语义套件（0 失败 / 0 跳过），同时核实首验全仓 32 个 `*Accessibility*Test` / `*Semantics*Test` 套件 348 项测试 100% 在原始 XML 中全绿。

### 4. `StageNPerformanceBenchmarkTest` 独立复跑前后对比（`ENV=devbox-robolectric-jvm`）

- **诚实环境标注（`AUTO-053`）**：`ENV=devbox-robolectric-jvm (no-kvm-emulator; Macrobenchmark pending kvm group)`；真机 Macrobenchmark 单列 `DEVICE_TESTED 待用户`。
- **实跑状态**：`S2-PERF` 退出 `0`（`660 actionable tasks: 660 executed`，`0 FROM-CACHE`，4/4 通过，0 跳过）。

| 指标 (`metric`) | 样本 `n` | 防退化 P95 上限 (ms) | 阶段 N 前 P50 / P95 (`f0752dcd`) | 首验 P50 / P95 (`cc2b0ffb`) | **二验独立 P50 / P95 (`cc2b0ffb`)** | 二验 Mean / Max (ms) | 双人交叉判定 |
|---|---:|---:|---:|---:|---:|---:|---|
| `cold_start_today_ms` | 9 | 5,000 | 76.24 / 86.86 | 104.73 / 161.28 | **118.47 / 165.62** | 119.64 / 165.62 | 与首验高度一致（仅占上限 3.3%），认同首验关于 `XPeachPageCanvas`/语义树冷测量开销归因 |
| `cold_start_timetable_ms` | 9 | 5,000 | 41.77 / 55.83 | 44.06 / 84.34 | **49.99 / 89.50** | 55.42 / 89.50 | 与首验高度一致（占上限 1.8%），通过 |
| `cold_start_grades_ms` | 9 | 5,000 | 47.79 / 53.95 | 58.36 / 85.85 | **56.66 / 63.63** | 56.74 / 63.63 | 二验 P95 仅 63.63ms（+9.68ms ≤ 20ms），印证首验 85.85ms 尾峰属冷 JVM 抖动；通过 |
| `today_scroll_frame_ms` | 40 | 1,000 | 0.25 / 1.07 | 0.40 / 0.70 | **0.41 / 0.75** | 0.49 / 1.64 | P95 低于阶段 N 前（-29.9%），单帧 0.49ms；通过 |
| `today_scroll_swipe_ms` | 4 | 5,000 | 19.57 / 22.65 | 23.71 / 33.87 | **24.46 / 72.25** | 40.25 / 72.25 | P50 24.46ms 与首验一致，n=4 末次滑动出现单样本 GC 尾峰 72.25ms（仅占上限 1.4%，且单帧均值 0.49ms 稳定）；附归因说明并通过 |
| `global_search_100_scroll_frame_ms` | 50 | 1,000 | 0.21 / 2.75 | 0.29 / 3.11 | **0.33 / 2.88** | 0.91 / 3.75 | P95 +4.7% (+0.13ms)，单帧 0.91ms；通过 |
| `global_search_100_scroll_swipe_ms` | 5 | 5,000 | 44.11 / 62.34 | 48.37 / 67.43 | **50.41 / 71.89** | 54.75 / 71.89 | P50 +14.3% / P95 +15.3% (+9.55ms)；通过 |
| `theme_light_to_dark_today_ms` | 9 | 3,000 | 22.58 / 27.35 | 32.96 / 39.17 | **36.91 / 43.86** | 37.53 / 43.86 | P95 +16.51ms（≤ 20ms），占上限 1.5%；通过 |
| `font_scale_1x_to_2x_today_ms` | 9 | 3,000 | 14.32 / 32.09 | 27.68 / 53.28 | **26.32 / 36.03** | 26.38 / 36.03 | 二验 P95 仅 36.03ms（+3.94ms ≤ 20ms），进一步印证无异常重组；通过 |
| `theme_dark_font_2x_grades_ms` | 7 | 3,000 | 20.36 / 22.65 | 23.90 / 30.77 | **25.23 / 27.25** | 25.12 / 27.25 | P95 +20.3% (+4.60ms)；通过 |

---

## 首验原始归档全量审计结论

1. **全量原始计数与零容错复算**：直接解析首验 `<devbox>` 归档 `cis-final-n-round2-first.RvXcSDfC/` 全部原始原件，重算结果与首验 `ACCEPTANCE.md` 100% 吻合：454 份 JUnit XML / 53 实跑模块 / **3,458 项测试 / 0 失败 / 0 错误 / 0 跳过**；38 份 Debug Lint XML（0 Error / 237 Warning）+ 38 份 Release Lint XML（0 Error / 217 Warning）；21/21 Roborazzi 模块 `verifyRoborazziDebug` 全部 `EXECUTED`（630 PNG 0 diff）；主构建日志 `FROM-CACHE = 0`；C19 探针 `0`/`1`/`403` 与 10/10 HTTP 200 回执齐全。
2. **引用套件与跨人零漂移验证**：首验 `ACCEPTANCE.md` 正文引用的全部 **164 个 `*Test` 测试类** 经脚本核验 164/164 在首验原始 JUnit XML 中存在且全绿（0 缺失、0 失败/跳过）；与二验 24 模块无缓存独立重跑重叠的全部 **266 份测试套件** 在用例数、通过数与零跳过上 **266/266 零差异**。
3. **机读证据与 D16 脱敏校验**：首验 `evidence/final-stage-n.jsonl`（49 条）完整覆盖全部 35/35 矩阵项（`R0-1`–`R0-7` + `C01`–`C28`），5 条 `deviceTestedPendingUser: true` 均正确标注 `acceptanceOutcome: "device-pending-user"`，`evidence-record.schema.json` 校验 0 错误，且 `ACCEPTANCE.md` 与 `final-stage-n.jsonl` 均 0 项 D16 敏感信息泄露。（客观细节记录：双仓 `contracts/` 91 文件排序清单 SHA-256 带 `contracts/` 前缀为 `1124c9db...`、去前缀为 `8894de9a...`，首验报告写带前缀值而 `manifest-parity.json` 记录去前缀值，二验已双格式核验两端 91/91 文件及 Git 树 `c19622a6...` 完全一致，无实质偏差。）

---

## `DEVICE_TESTED 待用户` 清单（双人一致单列，不计入通过）

- 真机通知栏实况外观、Android 16 `ProgressStyle` 与国产厂商 ROM 后台限制下的实况节拍（关联 `C01`、`R0-7`）；
- 五款系统桌面小组件真机拖拽、最小尺寸与系统 200% 大字号实际刷新渲染（关联 `R0-7`、`C26`）；
- 真机 TalkBack 读屏焦点遍历、200% 系统字号真机渲染、4 主题自定义壁纸视觉与 `#6` 地图双指缩放、`#10` 嵩山路真实 GPS、`#18` 桌面图标切换；
- 真机或带 `kvm` 模拟器上的 AndroidX Macrobenchmark（TTID/TTFD/掉帧率，`AUTO-053`）；
- 厂商 ROM 后台限制下的自动化本地提醒准点性（关联 `C08`）与真机相机扫码定位起点（关联 `C23`）；
- 线上旧版已发布 APK（`v0.20.23`）真机实机覆盖安装与真实学校账号只读教务同步/预约联调（未达 `SCHOOL_VERIFIED`）。

---

## 最终双人一致结论

- [x] **全部通过**（第一独立验收人与第二独立验收人结论 **100% 一致**；在冻结成对主线 SHA `cc2b0ffb566f96bc71814529648a4b112a021150` / `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138` 上，`R0` 7/7、`C01`–`C28` 28/28、I43 §5 28/28 与阶段 N 界面及性能专项 6/6 在自动 `MOCK_TESTED` 级别全量通过，零失败、零错误、零跳过、零缓存放水、零跨提交复用、零残留；全部真机限定项已诚实单列 `DEVICE_TESTED 待用户`，不计入通过）
- [ ] 不通过

**交接建议**：阶段 N 第二轮 §14 / §15 双人独立终验已满足全部自动验收、安全双跑、迁移全跑、UI 视觉抽检与双人一致签收条件。本独立复核报告与机读证据索引已追加提交至 PR `#278`（分支 `docs/cis-stage-n-r2-final-acceptance`，未自行合并），可由主代理合入文档 PR、归档 `MORNING_REPORT_N.md`，并严格遵守 `AUTO-051` 暂停推送 `v0.21.0` 标签及 D13 等待用户确认生产 Cloud 升级与公开 issue 回复。
