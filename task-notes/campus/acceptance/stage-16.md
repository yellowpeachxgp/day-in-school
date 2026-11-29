# 阶段十六独立联调验收

## 正式冻结对

2026-11-30（Asia/Shanghai），槽 10 独立执行 §12.8。现场时间统一用 UTC。只读准备后收到主代理发来的正式冻结对，先回读 GitHub 和开发机实际 `main`，然后才固定 `acc/cis-stage-16` 启动现场门禁。机读证据见 [stage-16.jsonl](evidence/stage-16.jsonl)。

| 项目 | 实际冻结信息 |
|---|---|
| Android 实际 main | `1cd8568946c1e1642105d8be0605e09d94958d5e` |
| Android 第一父 | `992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5` |
| Android 第二父 #205 | `3ef75b870ce30102e5fd1b3986cc083f90ae48e9` |
| Android 合并树 | `c15b0de98c697ca5ad14cf7de735a486943aed40`，等同列车 `c588cc2739b3d41645ece14da1204a4f2893536e` 的树 |
| Cloud 实际 main | `7143168400a9614dcae87c11346c8e0ddfa61919` |
| Cloud 树 | `9d4396770ec2f8509f58e53f679387db6effefd2` |

相对 Android 第一父，本次合入只修改 `DegreeViewModelTest.kt`。#205 精确头、正式合并与列车均逐一核对。PR 与列车的托管是候选记录。 [#205](https://github.com/yellowpeachxgp/day-in-school/pull/205) · [PR 托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46282327494/attempts/1) · [列车托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46282980357/attempts/1)

## 现场首轮

| 门禁参数 | UTC 起始 | 实际退出码 / 耗时 | 原件 |
|---|---|---|---|
| `day-in-school acc/cis-stage-16 contracts` | 16:31:06 | 0 / 1 秒 | `campus://artifacts/cis-stage-16/1cd8568946c1e1642105d8be0605e09d94958d5e/contracts/` |
| `cloud-in-school acc/cis-stage-16 contracts` | 16:31:05 | 0 / 2 秒 | `campus://artifacts/cis-stage-16/7143168400a9614dcae87c11346c8e0ddfa61919/contracts/` |
| `day-in-school acc/cis-stage-16 android-full` | 16:31:22 | 0 / 89 秒 | `campus://artifacts/cis-stage-16/1cd8568946c1e1642105d8be0605e09d94958d5e/android-full/` |
| `cloud-in-school acc/cis-stage-16 cloud`（强制 PostgreSQL） | 16:31:22 | 0 / 54 秒 | `campus://artifacts/cis-stage-16/7143168400a9614dcae87c11346c8e0ddfa61919/cloud/` |
| `cloud-in-school acc/cis-stage-16 secrets` | 16:32:56 | 0 / 2 秒 | `campus://artifacts/cis-stage-16/7143168400a9614dcae87c11346c8e0ddfa61919/secrets/` |

两份契约回执均确认对端正是本轮另一仓 `main`。两仓各 91 个契约文件，Git 树 `798ae98e6e77a3c1490eebc56dde7964bbef0059`，排序字节清单 SHA-256 均为 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。

Cloud 首轮 442 项通过，另 10 项契约测试通过，失败、取消、跳过、待办均为 0。原始 `npm test` 命令确认回环 guard 预加载。`CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 强制真实库，迁移 0005–0011 和 8 项容器收尾通过。新旧待核对收据均为 0，专用临时目录已清理。工作树扫描 328 个文件，0 发现、0 警告。

Android 首轮第 1 遍 3,190 项 Gradle 任务，执行 1,831 项、缓存 1,359 项。第 2 遍 19 个纯 JVM 测试任务执行，62 个依赖任务已最新。Debug 的 29 个有测试源码模块均命中缓存，另 5 个模块 `NO-SOURCE`。

| Android 首轮 | 实际执行 | 缓存结果 |
|---|---:|---:|
| JUnit | 1,141 项纯 JVM | 1,185 项 Android Debug |
| Roborazzi | 0 张新比对 | 144 张匹配 |
| Lint | Debug 和 Release 各 34 份模块报告 | 0 |

首轮 JUnit 共 2,326 项通过，失败、错误与跳过均为 0。双 Lint、Debug 和未签名 Release APK、依赖方向及文件行数护栏通过。Degree、Room 审计和成绩写入首轮来自缓存。按 `umask 0002` 执行，以 `0077` 归档 328 份 JUnit XML、12 张成绩页基线、Roborazzi 汇总、Lint 原件与原始日志，然后才开启同头定向复验。

## C11 可重放矩阵

| 验收面 | 当前树上的可重放证据 | 观察点 |
|---|---|---|
| DegreeViewModel | `DegreeViewModelTest` | 空库、导入进入就绪、空输入报错、认定理由必填、按报告与直接标识定位成绩、撤销记录。使用实际 ViewModel 和合成仓储。 |
| 方案导入与成绩写入 | `TrainingPlanImporterTest`、`GatewayPlanAdapterTest`、`VaultDegreeRepositoryTest`、`AcademicEntityWriteWiringTest.gradeImportUsesNestedWriteBoundaryAndCoversReplacedRows` | 实际 JSON/CSV 解析、网关夹具适配、Room 持久化激活和合成成绩覆盖旧记录。 |
| 分类与缺口 | `DegreeAuditorTest` | 重修只计一次，改名、替代与跨专业分类，要求组缺口、先修或季节风险。 |
| 人工认定、撤销 | `DegreeViewModelTest.overrideRequiresReason`、`VaultDegreeRepositoryTest.overrideIsJournaledAndAppliedToAudit`、`retractRecordedInSameMillisecondStillWinsAsLatestOverride` | 空理由拒绝、有效理由入变更历史、撤销恢复自动匹配。 |
| 依据与提示 | `DegreeAuditorTest.traceCoversEveryCreditedCourse`、`trustIsEstimatedWhenPlanNotConfirmed`、`DegreeScreenTextTest` | 计算轨迹和「个人规划参考」值，以及两项依据标题的文案。 |

首轮纯 JVM 的 `TrainingPlanImporterTest` 实际通过 15 项、`DegreeAuditorTest` 45 项。其余 C11 模块的现场实跑结果另列在定向复验节。

当前树已有 `DegreeRoute`、`DegreeRuntimeFactory` 和就绪状态的「个人规划参考」显示代码。全仓生产接线核对未找到 App 调用此路由，App 构建配置也未依赖 `:feature:degree`。方案与成绩分别验证，方案审计使用传入的合成成绩。现有 `DegreePreviewFixtures` 提供 `ready-derived-trace-expanded`、`ready-estimated-unconfirmed` 与 `override-dialog` 等状态，毕业页专属截图基线待验。

## 托管历史

Android 旧实际主线 `992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5` 的托管首轮 `46278932957` 保留失败记录。`DegreeViewModelTest.overrideRequiresReason` 未通过，后续截图、Lint 与 APK 步骤跳过。Cloud 冻结点 `7143168400a9614dcae87c11346c8e0ddfa61919` 的首次实际主线推送托管 `46278660466` 通过。 [Android 旧首败](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46278932957/attempts/1) · [Cloud 现首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46278660466/attempts/1)

### Android 正式主线首次托管

实际 `main` 推送 `46284211835` 的 attempt 1 对应 `1cd8568946c1e1642105d8be0605e09d94958d5e`。首次结论为 `success`，完成时间 2026-11-29T16:43:04Z。 [主线首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46284211835/attempts/1)

| 作业 | 名称 | 结果 | 失败或跳过步骤 |
|---|---|---|---|
| `141413028611` | 全模块单元测试、Lint 与 APK 构建 | success | — |
| `141413028738` | 核对 Cloud 实际 handler 报价与错误契约 | success | — |
| `141413028880` | 架构护栏（依赖方向与文件行数） | success | — |

Android 首轮单测、Roborazzi、Debug/Release Lint 和双 APK 均实际完成。旧主线首败和候选列车维持各自原有的证据记录。

## C11 同 SHA 无缓存复验

原件归档后运行 `cis-gate day-in-school acc/cis-stage-16 quick :feature:degree :core:degree :core:database :feature:grades`，使用单工作线程、关闭 Gradle 缓存并开启 Roborazzi 比对。16:33:59 UTC 开始，172 秒退出 0。211 项 Gradle 任务全部实际执行，四个测试模块合计 325 项通过，无失败、错误或跳过。

| 检查 | 实跑结果 |
|---|---|
| `:feature:degree` | `DegreeViewModelTest` 6 项与 `DegreeScreenTextTest` 2 项全部实跑。`overrideRequiresReason` 验证空理由拒绝、有效理由记录。撤销用例检查撤销通知和记录。 |
| `:core:degree` | `VaultDegreeRepositoryTest` 12 项与 `GatewayPlanAdapterTest` 1 项通过，涵盖内存 Room 方案导入激活、使用合成成绩的审计、重修去重、人工认定日记和撤销恢复自动匹配。 |
| `:core:database` | 成绩写入用例 `gradeImportUsesNestedWriteBoundaryAndCoversReplacedRows` 实跑通过。校验导入记录覆盖旧成绩及写入边界。 |
| `:feature:grades` | `GradesScreenRoborazziTest` 12 张整图实际比对全部匹配。 |

原始回执归档 `campus://artifacts/cis-stage-16/1cd8568946c1e1642105d8be0605e09d94958d5e/c11-quick/`，含 52 份 JUnit XML、12 张成绩页基线、Roborazzi 汇总与命令日志。成绩页内容图 `campus://artifacts/cis-stage-16/1cd8568946c1e1642105d8be0605e09d94958d5e/c11-quick/build/feature/grades/src/test/roborazzi/debug/cn.edu.haut.campus.feature.grades.GradesScreenRoborazziTest.contentGolden.png`，比对原件 `campus://artifacts/cis-stage-16/1cd8568946c1e1642105d8be0605e09d94958d5e/c11-quick/build/feature/grades/build/test-results/roborazzi/debug/results-summary.json`。该图仅作成绩输入侧的参考。

C11 部分通过。现有 ViewModel、Room、合成成绩审计、依据文案与提示值均有可重放证据。App 入口、从 App 导入培养方案及成绩到完整毕业审计的整条流程、毕业页专属对照图仍待验。未使用真实校方账号、成绩或账务。

## 冻结点扫描与验后回读

Android 工作树 `secrets` 于 16:37:07 UTC 开始，7 秒实际退出 0。扫描 1701 个文件，0 发现、0 警告。结果在 `campus://artifacts/cis-stage-16/1cd8568946c1e1642105d8be0605e09d94958d5e/secrets/`。

2026-11-29T16:37:05Z 双仓 GitHub 与开发机 `main` 仍为冻结对。移动报告 ref 前，开发机两仓验收分支也分别回读为冻结 SHA。首轮和定向原件目录权限为 0700，核对原件无组或其他访问权限。

## 阶段结论

独立现场门禁及两仓正式主线托管首轮通过。C11 保留部分覆盖，等待完整 App 串联与专属图。阶段交叉复核待安排，范围为 §12.8。
