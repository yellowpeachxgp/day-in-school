# 阶段联调验收 stage-10

## 冻结点与首跑记录

| 项目 | 证据 |
|---|---|
| 验收日期与角色 | 2026-11-29 UTC，槽 10 独立执行，交叉复核待主代理安排 |
| Android | `82a6453059a321376b076b15382366a1868ae5ae` |
| Cloud | `a95e65138b7ebf663dae330f57a7e63e60d860d5` |
| 启动前回读 | GitHub 两仓 `main` 在 09:20 UTC 与冻结点相符。开发机裸库 `main` 在首跑前回读相同，验收分支 `acc/cis-stage-10` 固定到各自冻结提交 |
| 验后回读 | GitHub Android `main` 10:02:18 UTC，Cloud `main` 10:02:19 UTC；开发机双仓 `main` 10:02:20 UTC。均与表中冻结点一致，开发机两验收分支在执行后亦回读一致 |
| 列车 | `train/cis-019` 的 #181 与 `train/cis-020` 的 #186。020 现场列车 `772f1b841031082f975e43d1762f3165454efbb3` 和 Android 冻结提交的源码树均为 `a0554045744007e0350c956bb7e55f217828f581` |
| 机读索引 | [stage-10.jsonl](evidence/stage-10.jsonl) |

stage-9 在 Android `33fae5e14db1343ab73b8fb9aee85fc1e3092b86`、同一 Cloud SHA 上独立首跑，`android-full` 在三处 Loading 截图等待虚拟帧时中止，退出 143、耗时 482 秒。原证据记录 `7679566d-efc9-464b-9f7e-b0ea905ef073`。本轮使用已合入 #186 的新冻结点复验。 [#188](https://github.com/yellowpeachxgp/day-in-school/pull/188) · [stage-9 报告](https://github.com/yellowpeachxgp/day-in-school/blob/d06d45ac09458ef244b75af9fc589b35b73d3cfb/task-notes/campus/acceptance/stage-9.md) · [stage-9 原始证据](https://github.com/yellowpeachxgp/day-in-school/blob/d06d45ac09458ef244b75af9fc589b35b73d3cfb/task-notes/campus/acceptance/evidence/stage-9.jsonl)

本轮从列车 020 现场通过的串行无缓存策略开始。Android 进程设置 `GRADLE_OPTS='-Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1 -Dorg.gradle.daemon=false -Dorg.gradle.caching=false'`，由 `cis-gate` 调用校园 `cis-gradle`、使用分支锁和构建槽。Roborazzi 通过 `ORG_GRADLE_PROJECT_roborazzi.test.verify=true`，以及 `JAVA_TOOL_OPTIONS='-Dorg.gradle.project.roborazzi.test.verify=true -Droborazzi.test.verify=true'` 显式开启整图比对。列车 020 最早的 Compose Lint 类加载失败留在 `train/cis-020/first-lint-failure`，随后串行无缓存门禁退出 0、耗时 751 秒。

## 开发机门禁

以下命令前缀为 `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate`。日志目录为 `<campus-root>/logs/<仓库>/acc/cis-stage-10/`，每个文件名以实际 SHA 开头。

| 命令参数 | 首跑 UTC | 退出码 / 耗时 | 日志文件 | 结论 |
|---|---|---:|---|---|
| `day-in-school acc/cis-stage-10 contracts` | 09:24:38 | 0 / 1 秒 | `82a6453059a321376b076b15382366a1868ae5ae-contracts.log` | 通过 |
| `day-in-school acc/cis-stage-10 secrets` | 09:24:39 | 0 / 8 秒 | `82a6453059a321376b076b15382366a1868ae5ae-secrets.log` | 通过 |
| `cloud-in-school acc/cis-stage-10 cloud` | 09:24:38 | 0 / 35 秒 | `a95e65138b7ebf663dae330f57a7e63e60d860d5-cloud.log` | 通过 |
| `cloud-in-school acc/cis-stage-10 contracts` | 09:25:13 | 0 / 1 秒 | `a95e65138b7ebf663dae330f57a7e63e60d860d5-contracts.log` | 通过 |
| `cloud-in-school acc/cis-stage-10 secrets` | 09:25:14 | 0 / 2 秒 | `a95e65138b7ebf663dae330f57a7e63e60d860d5-secrets.log` | 通过 |
| `day-in-school acc/cis-stage-10 android-full` | 09:24:48 | 0 / 2010 秒 | `82a6453059a321376b076b15382366a1868ae5ae-android-full.log` | 通过 |
| `day-in-school acc/cis-stage-10 quick :feature:map :feature:grades :feature:dorm` | 09:58:35 | 0 / 212 秒 | `82a6453059a321376b076b15382366a1868ae5ae-quick.log` | 通过 |

Cloud 373 项通过，失败、取消、跳过均为 0。`npm ci` 因该 SHA 无依赖和锁文件记为 no-op，`contract:check` 通过。两仓契约门禁各自校验并回读冻结的对端 `main`，两个 `contracts/` Git 树均为 `f36b7ca7eac996cc3c2cd8863bb908e24678699d`。两仓工作树 secrets 均为 0 命中、0 警告。

Android 首跑两遍 Gradle 分别成功于 31 分 44 秒、55 秒。34 个 Android 模块、19 个纯 JVM 模块的结果包含 Android 单测 1104 项、纯 JVM 单测 1136 项，失败、错误、跳过均为 0。Debug 和 Release Lint 各覆盖 34 个模块，生成 `app-debug.apk` 和 `app-release-unsigned.apk`，构建缓存命中为 0。 [Android 同 SHA 托管记录](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46246096778)

## C25 架构与工程

`CampusRepository.kt` 从 #181 第一父提交的 1766 行减到 539 行，本轮冻结点仍为 539 行，符合 800 行门限。抽查的领域文件最大为 `TimetableRepository.kt` 的 1191 行。开发机安装的 `cis-gate`、`cis-gradle` 与冻结源码的 SHA-256 分别一致，为 `312e6ceec8610e1000b21d83840c16c42b6e21aedeadc68813ef3edb61676340`、`5d80e5699a9cb15525ba81e9f8dc3b6483e762bf1b8dccd66c8e0cd153d0ee96`。依赖方向 `dep-check` 和行数门禁 `file-line-gate` 均在本轮 Android 首跑最后通过。 [#181](https://github.com/yellowpeachxgp/day-in-school/pull/181)

## C24 全天回放与两课表通勤对比

定向门禁 109 项通过，失败、错误和跳过均为 0。地图模块 53 项中，`DayReplayEngineTest` 16 项、`DayReplayTimelineMapperTest` 7 项、`DayReplayPreviewFixturesTest` 6 项、`DayReplayScreenshotTest` 6 项。

- 全天回放实跑覆盖时序排序、停课剔除、首课前、课内、步行插值、课间停留与末课后。Timeline 映射另覆盖跨午夜、教室和考试地点识别。
- 两课表通勤对比实跑覆盖步行距离、跨楼次数、通勤分钟数。双方案夹具断言相差 −260 米、−1 次跨楼、−4 分钟，`DayReplayScreenshotTest.comparison` 整图匹配。 [#186](https://github.com/yellowpeachxgp/day-in-school/pull/186)

## 三处 Loading 截图

在 Android 首跑和定向首跑分别读取 Roborazzi 汇总，并按冻结点的基线文件名逐张核对。

| 模块 | 定向 JUnit | 全量首跑匹配 | 定向匹配 | Loading 用例 |
|---|---:|---:|---:|---|
| 地图 | 53 | 21/21 | 21/21 | `DayReplayScreenshotTest.loading` |
| 成绩 | 24 | 12/12 | 12/12 | `GradesScreenRoborazziTest.loadingGolden` |
| 宿舍 | 32 | 11/11 | 11/11 | `DormScreenRoborazziTest.loadingGolden` |
| 合计 | 109 | 44/44 | 44/44 | 三项均完成 |

两次比对的新增、变化、重录、漏项和重项均为 0。复验覆盖了 stage-9 卡在 `ShadowPausedLooper.idle` 和 `captureRoboImage` 的三项。每次的 Roborazzi 汇总和三模块 JUnit 均已留档，目录为 `campus://artifacts/cis-stage-10/82a6453059a321376b076b15382366a1868ae5ae/android-full/`、`campus://artifacts/cis-stage-10/82a6453059a321376b076b15382366a1868ae5ae/quick/`。

## C26 零回归范围

| 已合入范围 | 本轮证据 | 状态 |
|---|---|---|
| #181 仓储外观压缩 | 8 组仓储特征测试 39 项、三组现有 Room 迁移测试 19 项，全部通过。Room 测试为 `ReminderDatabaseMigrationTest`、`UniversalDatabaseMigrationTest`、`VaultMigration12SqlTest` | 部分通过 |
| #186 加载态时钟 | 两个现场门禁均完成地图、成绩、宿舍 44 张比对，三个 Loading 均通过 | 部分通过 |
| 四款小组件完整快照 | 完整快照专项留待包含对应基线的冻结点验收 | 待验 |
| W0-11 三阶段预约 | W0-11a 纯语义模型已合入，剩余接线及三阶段调度整体验证待验 | 待验 |

C26 整项及 R0-7 完整矩阵待验。实际小组件行为单列 `DEVICE_TESTED 待用户`。#181 的 JUnit 原件位于 `campus://artifacts/cis-stage-10/82a6453059a321376b076b15382366a1868ae5ae/android-full/database/`。

## 首跑分诊与交叉复核

- stage-9 原始退出 143 保持登记，本轮在新冻结点验证三个原阻断用例和 `android-full` 完成。Android 全量和定向均为各自首跑。
- 本趟现场门禁及 C24、C25 通过，C26 已记录部分证据。交叉复核待主代理安排，复核以本报告的冻结双 SHA、原始门禁摘要和两次截图汇总为准。
