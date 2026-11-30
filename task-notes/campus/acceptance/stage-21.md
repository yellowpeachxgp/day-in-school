# 阶段二十一独立联调验收

2026-11-30（Asia/Shanghai）开始，槽 10，阶段 S §12.8。范围为列车 032 合入后的实际两仓常规门禁，以及 C12 求解和既有回归。现场时间使用 UTC。机读证据见 [stage-21.jsonl](evidence/stage-21.jsonl)。

## 实际冻结对与托管首轮

| 仓库 | 实际 GitHub / 开发机 main | 实际 main push 首轮 |
|---|---|---|
| Android | `334196b1d4e2f000ee882679b5e25d8954038f62` | 三个作业成功，15:53:57 UTC 完成。[首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46454375064/attempts/1) |
| Cloud | `73fb582f85508b5268e9080b38caa658d40d39f8` | 作业 `141945460234` 成功，15:08:11 UTC 完成。[首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46446567504/attempts/1) |

Android 四笔实际合并的前序、第二父及源码树如下。逐笔 Git tree 与列车相同，Cloud 仍使用上述已同步的实际 main。

| PR 和实际合并 | 第一父 | 第二父 | 源码树 | 列车对应提交 |
|---|---|---|---|---|
| [#222](https://github.com/yellowpeachxgp/day-in-school/pull/222) `277243b92a8642965ae0facf4f2bf8f0ff7ff2a9` | `4d673bf32409f67986d3f1214d8812e0b0111569` | `563123448539ded1afa73a62447dafa8f663e09e` | `01de33b666c26c2e72bb234e5929d3e56df779e5` | `fed8f1c92a3dc74b73a566be036ee62d193cb069` |
| [#215](https://github.com/yellowpeachxgp/day-in-school/pull/215) `0f2a21783b6e4f25d085585c2c6abc87065231a1` | `277243b92a8642965ae0facf4f2bf8f0ff7ff2a9` | `8bdc419760d95d93671326af66530798d0e701ab` | `72af8b096ec106c1ae16ade5e161a5f5df65dc06` | `9fcfbd2adda94d06278c566408ce4f6c6efaef3e` |
| [#218](https://github.com/yellowpeachxgp/day-in-school/pull/218) `eb6b8f9de0b5ff5bfea8208ec89150630715c914` | `0f2a21783b6e4f25d085585c2c6abc87065231a1` | `44c7a0c94127ca439fdb4bb86d2b196803503c01` | `37ea96120e5b1d46d5116362b3c84ae8d38b63ce` | `4f829ffff8f14c0ba75c6752940dca39af149090` |
| [#219](https://github.com/yellowpeachxgp/day-in-school/pull/219) `334196b1d4e2f000ee882679b5e25d8954038f62` | `eb6b8f9de0b5ff5bfea8208ec89150630715c914` | `ca54c734cc2d71e3b9d033e6ffe8d5dd904dea4f` | `ddad1c62d6db95ffa6eebdb43c7b99d16dcd4d98` | `1d41f8a9cc1de1eb5cc7269dfb16b3ca01628a8f` |

#222 只修改 `SearchEngine.kt`，原 solver 用例与预算断言保留。其余三笔为报告、决策与任务板。032 候选 `1d41f8a9cc1de1eb5cc7269dfb16b3ca01628a8f` 三个托管作业首轮成功，单列候选证据。 [032 候选首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46452359451/attempts/1)

## 本轮实际现场

两仓各自的 `acc/cis-stage-21` 固定到上表实际 SHA。门禁与子进程使用 `umask 0002`，受限归档使用 `0077`。Android 整仓使用标准缓存，Gradle 项目并行关闭且最多 2 个 worker。

| 门禁 | 起始 UTC | 退出 / 耗时 | 受限原件 |
|---|---|---|---|
| Android `contracts` | 15:53:41 | 0 / 1 秒 | `campus://artifacts/cis-stage-21/334196b1d4e2f000ee882679b5e25d8954038f62/contracts/` |
| Cloud `contracts` | 15:53:42 | 0 / 1 秒 | `campus://artifacts/cis-stage-21/73fb582f85508b5268e9080b38caa658d40d39f8/contracts/` |
| Android `secrets` | 15:53:42 | 0 / 7 秒 | `campus://artifacts/cis-stage-21/334196b1d4e2f000ee882679b5e25d8954038f62/secrets/` |
| Cloud `secrets` | 15:53:43 | 0 / 2 秒 | `campus://artifacts/cis-stage-21/73fb582f85508b5268e9080b38caa658d40d39f8/secrets/` |
| 严格 Cloud `cloud` | 15:53:45 | 0 / 50 秒 | `campus://artifacts/cis-stage-21/73fb582f85508b5268e9080b38caa658d40d39f8/cloud/` |

两仓 `contracts` 的门禁回执和外层进程都为 0。日志指向另一仓精确实际 main。契约树 `798ae98e6e77a3c1490eebc56dde7964bbef0059`，91 文件的排序清单摘要为 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。工作树扫描 Android 1,778 文件、Cloud 328 文件，均 0 发现、0 警告。

Cloud 实际 `npm test` 预加载回环守卫并强制真实 PostgreSQL。442 项和另 10 项契约测试通过，失败、取消、跳过、待办均为 0。Docker PostgreSQL 0004–0011 八笔实库迁移和八个清理检查通过，新旧待核对收据均为 0，独占临时目录已移除。

## 既有 solver 首败与修复分支证据

- 030 的 Android 候选 `b32585258e2087d62874dddf0b738f7a2e87b623` 整仓首轮 322 秒退出 1。#222 记录 Sparse 冷态返回 `BEST_FOUND_BUDGET_EXHAUSTED`，原始日志和回执仍在 `campus://artifacts/train-cis-030/day-in-school/first/b32585258e2087d62874dddf0b738f7a2e87b623-android-full.log` 与同名 `.summary`。 [#222 来源](https://github.com/yellowpeachxgp/day-in-school/pull/222)
- 列车前实际基线 `4d673bf32409f67986d3f1214d8812e0b0111569` 的无缓存 solver 首轮 511 秒退出 1，21 项中 1 项失败。原始带部分基准的记录在 `campus://artifacts/cis-r0-1-c12-solver-4d673bf32409f67986d3f1214d8812e0b0111569/`。
- #222 修复分支 `563123448539ded1afa73a62447dafa8f663e09e` 的既有无缓存专项和整仓首轮均退出 0。原件 `campus://artifacts/cis-r0-1-c12-solver-563123448539ded1afa73a62447dafa8f663e09e/`。

## Android 整仓与 C12 现场证据

Android `android-full` 从 15:53:49 UTC 实际运行 340 秒，门禁与外层进程均退出 0。原件 `campus://artifacts/cis-stage-21/334196b1d4e2f000ee882679b5e25d8954038f62/android-full/`。共 2,465 项 JUnit，其中 19 个纯 JVM 模块 1,146 项实跑，31 个 Android Debug 模块 1,319 项缓存，5 个模块无测试源码。失败、错误、用例跳过均为 0。Debug 和 Release 各 36 个 Lint 任务实跑。双 APK 产出，12 个 Roborazzi 比对任务已最新。Room 两个迁移套件共 27 项来自本轮缓存。归档含 348 份原始 JUnit XML、两个构建变体的 Lint XML、原始 Roborazzi JSON 和 APK 摘要。

`:core:solver:test` 在同一次 `android-full` 的无缓存纯 JVM 段实际执行。4 份 XML 共 21 项，0 失败、0 错误、0 跳过。原始 `benchmark-evidence.txt` 与 JUnit 标准输出的 11 条记录逐项匹配。原件 `campus://artifacts/cis-stage-21/334196b1d4e2f000ee882679b5e25d8954038f62/android-full/build/core/solver/build/reports/solver-benchmark/benchmark-evidence.txt` 与 `campus://artifacts/cis-stage-21/334196b1d4e2f000ee882679b5e25d8954038f62/android-full/build/core/solver/build/test-results/test/`。

种子 20260301，S50 仍用原求解预算 1,900 ms，冷态与五次稳态最大值的原门槛为 2,000 ms。三个冷态结果均通过 `PROVEN_COST_TOP_K` 断言。

| S50 家族 | 冷态 ms | 五次稳态 P95 / 最大 ms | 冷态节点 |
|---|---:|---:|---:|
| `medium-planted` | 89.622 | 31.857 / 31.857 | 114 |
| `sparse-many-solutions` | 339.172 | 246.554 / 246.554 | 2199 |
| `dense-conflict` | 19.950 | 10.088 / 10.088 | 82 |

- 合成快速矩阵的可行解经 `ScheduleVerifier` 检查，覆盖 50、100、200 候选。S200 Medium 于 1900.468 ms 返回已找到且校验为可行的解，完成状态为 `BEST_FOUND_BUDGET_EXHAUSTED`。
- S50 Near-infeasible 冷态求解加解释为 9.891 ms，6 次 oracle 调用。快速矩阵记录为 `INFEASIBLE_MINIMAL_VERIFIED`，原断言的冲突种类为 `REQUIRED_OFFERING`。另外两项 QuickXplain 用例覆盖最低学分不可满足和必修课程冲突。
- 13 项 `TimetableSolverTest` 均通过，包含时间冲突、单双周、容量与学分、固定占用、跨校区、Top-K 和极小预算的状态区分。上述 solver 原件均来自本轮单次正常整仓门禁。

## 阶段结论

两仓实际常规门禁和托管首轮通过。C12 本轮覆盖求解、基准、无解解释和既有测试。#212 沙盘 App 未验收，C12 完整验收仍待后续。旧首败原件单列保留。报告待另一独立审阅者复核，本轮为 §12.8。
