# 阶段联调验收 stage-10

## 冻结点与首跑记录

| 项目 | 证据 |
|---|---|
| 验收日期与角色 | 2026-11-29 UTC，槽 10 独立执行，交叉复核待主代理安排 |
| Android | `82a6453059a321376b076b15382366a1868ae5ae` |
| Cloud | `a95e65138b7ebf663dae330f57a7e63e60d860d5` |
| 启动前回读 | GitHub 两仓 `main` 在 09:20 UTC 与冻结点相符。开发机裸库 `main` 在首跑前回读相同，验收分支 `acc/cis-stage-10` 固定到各自冻结提交 |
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

Cloud 373 项通过，失败、取消、跳过均为 0。`npm ci` 因该 SHA 无依赖和锁文件记为 no-op，`contract:check` 通过。两仓契约门禁各自校验并回读冻结的对端 `main`，两个 `contracts/` Git 树均为 `f36b7ca7eac996cc3c2cd8863bb908e24678699d`。两仓工作树 secrets 均为 0 命中、0 警告。

Android 首跑两遍 Gradle 分别成功于 31 分 44 秒、55 秒。34 个 Android 模块、19 个纯 JVM 模块的结果包含 Android 单测 1104 项、纯 JVM 单测 1136 项，失败、错误、跳过均为 0。Debug 和 Release Lint 各覆盖 34 个模块，生成 `app-debug.apk` 和 `app-release-unsigned.apk`，构建缓存命中为 0。 [Android 同 SHA 托管记录](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46246096778)

## C25 架构与工程

`CampusRepository.kt` 从 #181 第一父提交的 1766 行减到 539 行，本轮冻结点仍为 539 行，符合 800 行门限。抽查的领域文件最大为 `TimetableRepository.kt` 的 1191 行。开发机安装的 `cis-gate`、`cis-gradle` 与冻结源码的 SHA-256 分别一致，为 `312e6ceec8610e1000b21d83840c16c42b6e21aedeadc68813ef3edb61676340`、`5d80e5699a9cb15525ba81e9f8dc3b6483e762bf1b8dccd66c8e0cd153d0ee96`。依赖方向 `dep-check` 和行数门禁 `file-line-gate` 均在本轮 Android 首跑最后通过。 [#181](https://github.com/yellowpeachxgp/day-in-school/pull/181)

## C24 全天回放与两课表通勤对比

冻结点的三模块定向门禁已启动，等待回放、通勤对比及截图独立回执。 [#186](https://github.com/yellowpeachxgp/day-in-school/pull/186)

## C26 零回归范围

本轮 #181 的 8 组仓储特征测试 39 项通过，三组既有 Room 迁移测试 19 项通过。#186 的地图、成绩、宿舍在 Android 首跑分别比对 21、12、11 张，合计 44 张全部匹配。三个 Loading 都有返回结果，新增、变化、重录、缺失和重复均为 0。四款小组件完整快照和 W0-11 剩余接线的三阶段预约验收待验，R0-7 与 C26 整项待验。真机小组件行为单列 `DEVICE_TESTED 待用户`。
