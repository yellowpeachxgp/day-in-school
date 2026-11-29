# 阶段联调验收 stage-9

## 元信息

| 字段 | 值 |
|---|---|
| 验收日期 | 2026-11-29，现场时间采用 UTC |
| 验收子代理 | 槽 10，未参与 #181 开发及组车 |
| 交叉复核子代理 | pending，由主代理安排 |
| 列车 / PR | `train/cis-019` `2f5bd520f7f23a4b453af1aff5ec29d804537927`，[Android #181](https://github.com/yellowpeachxgp/day-in-school/pull/181) |
| Android main SHA | `33fae5e14db1343ab73b8fb9aee85fc1e3092b86` |
| Cloud main SHA | `a95e65138b7ebf663dae330f57a7e63e60d860d5` |
| 证据索引 | [evidence/stage-9.jsonl](evidence/stage-9.jsonl) |

两仓在 GitHub 和开发机裸库均回读到表中 SHA。两个 `contracts/` 的 Git 树均为 `f36b7ca7eac996cc3c2cd8863bb908e24678699d`。Android 合并提交、#181 精确头 `2e3143a6880c751ce2e42bcb59e0b5e3ea67e18f` 和列车提交的源码树均为 `235628d280a87429ac7ab51739c93220501cdd3a`。

## 开发机门禁汇总

| 门禁 | 命令 | SHA | 退出码 / 耗时 | 开发机日志路径 | 结论 |
|---|---|---|---:|---|---|
| day-in-school android-full | `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate day-in-school main android-full` | `33fae5e14db1343ab73b8fb9aee85fc1e3092b86` | 143 / 482 秒 | `<campus-root>/logs/day-in-school/main/33fae5e14db1343ab73b8fb9aee85fc1e3092b86-android-full.log` | blocked |
| cloud-in-school cloud | `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate cloud-in-school main cloud` | `a95e65138b7ebf663dae330f57a7e63e60d860d5` | 0 / 31 秒 | `<campus-root>/logs/cloud-in-school/main/a95e65138b7ebf663dae330f57a7e63e60d860d5-cloud.log` | pass |
| day-in-school contracts | `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate day-in-school main contracts` | `33fae5e14db1343ab73b8fb9aee85fc1e3092b86` | 0 / 1 秒 | `<campus-root>/logs/day-in-school/main/33fae5e14db1343ab73b8fb9aee85fc1e3092b86-contracts.log` | pass |
| cloud-in-school contracts | `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate cloud-in-school main contracts` | `a95e65138b7ebf663dae330f57a7e63e60d860d5` | 0 / 0 秒 | `<campus-root>/logs/cloud-in-school/main/a95e65138b7ebf663dae330f57a7e63e60d860d5-contracts.log` | pass |
| day-in-school secrets | `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate day-in-school main secrets` | `33fae5e14db1343ab73b8fb9aee85fc1e3092b86` | 0 / 6 秒 | `<campus-root>/logs/day-in-school/main/33fae5e14db1343ab73b8fb9aee85fc1e3092b86-secrets.log` | pass |
| cloud-in-school secrets | `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate cloud-in-school main secrets` | `a95e65138b7ebf663dae330f57a7e63e60d860d5` | 0 / 2 秒 | `<campus-root>/logs/cloud-in-school/main/a95e65138b7ebf663dae330f57a7e63e60d860d5-secrets.log` | pass |

Cloud 通过 373 项，失败、取消和跳过均为 0，契约校验通过。当前提交无依赖及锁文件，门禁记录 `CIS_CLOUD_NPM_CI=skipped-no-lockfile-no-dependencies`。两侧 `contracts` 各自完成校验并比对了上表指定的对端 `main`。两仓工作树 secrets 均为 0 命中、0 警告。

## 本趟列车声明能力逐项验收

| 能力 | 标题 | 结论 | 测试 / 命令 | 证据索引记录 | 日志或截图路径 | 备注 |
|---|---|---|---|---|---|---|
| C25 | W0-05 仓储外观收官 | pass | 读取固定提交的 Git 对象并用 `wc -l` 计数 | C25 静态证据 | `core/database/src/main/kotlin/cn/edu/haut/campus/core/database/CampusRepository.kt` | 合并第一父提交 1766 行，主线 539 行，低于 800。抽检的领域仓储、同步、擦除及预约引擎文件均低于 1500 行，最大为 `TimetableRepository.kt` 的 1191 行。#181 相对第一父提交修改 83 个文件，未新增文件。 |
| C25 | 依赖方向与文件行数门禁 | blocked | 开发机 `android-full`，同 SHA 托管架构护栏作为补充 | C25 开发机与托管记录 | 见 Android 主线日志和下方列车凭证 | 本次在第一遍 Gradle 卡住，编排在第二遍 JVM 测试之后的两项开发机护栏均未执行。同 SHA 托管作业的两项检查通过。 |
| C25 | 截图框架与开发机复跑 | blocked | `android-full`、加载态线程采样、校对安装脚本 | C25 命令与静态证据 | 见 Android 主线日志 | 门禁发现 34 个 Android、19 个纯 JVM 模块。Robolectric 4.18.1、Roborazzi 1.60.0，8 个模块应用截图插件，提交含 127 张截图基线。第一遍 Gradle 未结束，Debug / Release Lint、APK、迁移测试和截图未取得该门禁的完整通过凭证。 |
| C25 | §12.8 本趟联调结论 | blocked | 复核成对 SHA 和门禁回执 | [stage-9.jsonl](evidence/stage-9.jsonl) | 见门禁汇总 | 截图修复合入后，以新的成对主线 SHA 独立复跑并交叉复核。 |

开发机上的 `cis-gate` 和 `cis-gradle` 与 Android `main` 的 `tools/devbox/` 对应文件 SHA-256 分别一致。`cis-gate` 为 `312e6ceec8610e1000b21d83840c16c42b6e21aedeadc68813ef3edb61676340`，`cis-gradle` 为 `5d80e5699a9cb15525ba81e9f8dc3b6483e762bf1b8dccd66c8e0cd153d0ee96`。主线门禁经分支锁及 Gradle 构建槽启动。

托管护栏以 Android 主线精确 SHA 运行并通过。列车同源码树的历史 `android-full` 退出 0、耗时 294 秒，日志含 `dep-check: PASSED` 和 `file-line-gate: PASSED`。列车日志在 `<campus-root>/logs/day-in-school/train/cis-019/2f5bd520f7f23a4b453af1aff5ec29d804537927-android-full.log`。 [主线托管架构护栏](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46242035883/job/141280792798) · [列车托管记录](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46239666780)

#181 的审阅说明记录共享锁序 `bookingPlanStateMutex → cloudIdentityMutex`、Profile 会话隔离及擦除钩子接线，合并提交记录同一 PR 头经过两名独立审阅者。互锁和擦除仅引用审阅说明，C27 尚无本趟专项独立复验。 [#181 审阅说明](https://github.com/yellowpeachxgp/day-in-school/pull/181)

合并记录将仓内调用方迁移归于 AUTO-045。恢复文档仍把该决定列为待用户复核。

## DEVICE_TESTED 待用户（不计入通过）

本趟声明的 C25 在能力矩阵中没有真机专属子项。

## 失败与分诊

| 能力 / 门禁 | 失败现象 | 首要证据 | 对应修复卡 | 是否阻断列车 |
|---|---|---|---|---|
| C25 / Android android-full | 第一遍 Gradle 加载态截图卡死，三个模块均未生成单测 XML。日志从 08:26:03 UTC 冻结至 08:32:15 UTC。终止本次 Gradle 客户端后，门禁返回 143。 | 08:31:18 和 08:31:47 UTC 对本次测试 JVM 的线程采样均指向 `ShadowPausedLooper.idle` 与 `captureRoboImage`，活跃用例见下。原始门禁日志见汇总。 | `test/cis-c24-replay-loading-clock` / AUTO-046 | 阻断 stage-9 签收。列车已合入。 |

- 地图 `DayReplayScreenshotTest.loading`（`DayReplayScreenshotTest.kt:42`）。
- 成绩 `GradesScreenRoborazziTest.loadingGolden`（`GradesScreenRoborazziTest.kt:22`）。
- 宿舍 `DormScreenRoborazziTest.loadingGolden`（`DormScreenRoborazziTest.kt:20`）。

复核线程采样时，在目标门禁运行期间，以 `<campus-root>/build/day-in-school/main/feature/` 下的对应模块工作目录定位三个 Gradle 测试 JVM，读取 `jcmd <pid> Thread.print`，核对上列用例与 `ShadowPausedLooper.idle`。

## 恢复文档分支独立审阅

| 开发机 SHA | 增量审阅结论 | secrets | 开发机日志 |
|---|---|---|---|
| `5147593642d8aa83f8518b91749606627a72bf91` | 相对 `cfb96d8c5086c960ef4e9b87439aa4ef8df4224d` 仅改任务板和决策记录，`git diff --check` 通过。已核对 #181 主线合并、W0-06 合并祖先、历史扫描和实库预检的引用范围。`AUTO-046` 前的空行断开了 Markdown 表格。 | 0 / 6 秒，0 命中、0 警告 | `<campus-root>/logs/day-in-school/docs/cis-stage-s-resume/5147593642d8aa83f8518b91749606627a72bf91-secrets.log` |
| `fdfee934bac88c63e4056719cd54076226e88782` | 逐行复核通过。唯一增量为删除 `DECISIONS.md` 中的一行空行，`AUTO-046` 连回表格。`git diff --check` 通过。 | 0 / 9 秒，0 命中、0 警告 | `<campus-root>/logs/day-in-school/docs/cis-stage-s-resume/fdfee934bac88c63e4056719cd54076226e88782-secrets.log` |

两次门禁前后均回读了对应开发机分支 SHA。08:32 UTC 回读时，GitHub #183 仍在 `cfb96d8c5086c960ef4e9b87439aa4ef8df4224d`。 [恢复文档 PR](https://github.com/yellowpeachxgp/day-in-school/pull/183) · [历史扫描预检](https://github.com/yellowpeachxgp/day-in-school/pull/185) · [云端实库迁移候选](https://github.com/yellowpeachxgp/cloud-in-school/pull/40)

## 交叉复核

- 复核人：pending。
- 复核范围：成对主线 SHA、现场门禁退出码和三个卡住的用例、C25 行数、两项护栏的运行来源。
- 重跑项：截图修复合入后，以新的成对主线 SHA 运行两仓门禁并复核 C25。
- 复核结论：pending。

## 总结论

- [ ] 本趟列车声明能力全部通过（不含 `DEVICE_TESTED 待用户`）
- [x] 存在阻断，已回报主代理，现有截图时钟修复卡已覆盖三个卡住的加载态

stage-9 结论为 `blocked`。正式 §14 终验尚未开始。
