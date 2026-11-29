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
