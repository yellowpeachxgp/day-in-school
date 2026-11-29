# 阶段联调验收 stage-11

## 冻结点

| 项目 | 证据 |
|---|---|
| 日期与执行人 | 2026-11-29 UTC，阶段 S 槽 10，按计划 §12.8 |
| Android | `f0145b0cbef627dfa6a229d2e7287143a5b18cbf` |
| Cloud | `a95e65138b7ebf663dae330f57a7e63e60d860d5` |
| 事前回读 | GitHub Android 11:12:11 UTC、Cloud 11:12:13 UTC，开发机裸库两仓 11:12:17 UTC，`main` 均匹配冻结点 |
| 现场分支 | 双仓 `acc/cis-stage-11` 分别固定到各自冻结提交 |
| 列车 | `train/cis-021` `e29a3c8f8e454c7021ec86df1b7315d18a5b8413`，与 Android 冻结点的 Git 树均为 `66a88c0da1ed0d8393936c4f8dc1535b147407c8` |
| 合并提交 | #182 `e4d821968dc6eb82814c26f72c3f87a0c79ed7a3`，#183 `5c5f556ef74a3b18cd72aea4a22fec7649f84162`，#188 `f0145b0cbef627dfa6a229d2e7287143a5b18cbf` |
| 机读索引 | [stage-11.jsonl](evidence/stage-11.jsonl) |

先运行双向契约，再由两个独占检出分别运行整仓门禁。Android 首跑设置 `GRADLE_OPTS='-Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1 -Dorg.gradle.daemon=false -Dorg.gradle.caching=false'`，显式开启 Roborazzi 验证模式。原始产物留档后执行会重建检出的 secrets 门禁。

## 开发机首跑门禁

下表命令使用 `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate` 前缀。原始日志位于 `<campus-root>/logs/<仓库>/acc/cis-stage-11/`。

| 命令参数 | 开始 / 结束 UTC | 退出码 / 耗时 | 日志文件 |
|---|---|---:|---|
| `day-in-school acc/cis-stage-11 contracts` | 11:13:08 / 11:13:09 | 0 / 1 秒 | `f0145b0cbef627dfa6a229d2e7287143a5b18cbf-contracts.log` |
| `cloud-in-school acc/cis-stage-11 contracts` | 11:13:07 / 11:13:08 | 0 / 1 秒 | `a95e65138b7ebf663dae330f57a7e63e60d860d5-contracts.log` |
| `cloud-in-school acc/cis-stage-11 cloud` | 11:13:10 / 11:13:35 | 0 / 25 秒 | `a95e65138b7ebf663dae330f57a7e63e60d860d5-cloud.log` |
| `day-in-school acc/cis-stage-11 android-full` | 11:13:12 启动 | 执行中 | `f0145b0cbef627dfa6a229d2e7287143a5b18cbf-android-full.log` |

双仓 `contracts/` Git 树均为 `f36b7ca7eac996cc3c2cd8863bb908e24678699d`。Cloud 首跑 373 项通过，失败、取消和跳过均为 0。当前项目无依赖与锁文件，门禁将 `npm ci` 标为 no-op，并通过 `contract:check`。原始 TAP 和门禁摘要已留档。 `campus://artifacts/cis-stage-11/a95e65138b7ebf663dae330f57a7e63e60d860d5/cloud/`

## C10 与 C27 的 BYOK 范围

实际设置生产接线在冻结点逐段核对。我的页「AI 服务」经 `SettingsHomeRouteSection`、`SettingsScreen` 通到 `MainActivity` 的 AI 服务分支。该分支进入 `AiServiceRoute`，服务按当前账号 scope 装配，owner 由 Profile 与会话代数绑定。已核对现有守卫与设置页用例，动态结果待首跑回执。 [#182](https://github.com/yellowpeachxgp/day-in-school/pull/182)

### C10/C27 阻断

本轮冻结提交的 `AndroidAiKeyStore.withKeyMaterial` 在 IO 上解密并生成 `KeyMaterial`。解密载荷在 IO 内清零，传给调用者的字符缓冲只由上下文切回后的外层 `finally` 清零。调度切回遇到协程取消时，外层清理可能未进入，已解密的字符缓冲没有清零保证。

证据为冻结源码 `AndroidAiKeyStore.kt:183–205`（blob `c901773040dd80021e5f2e2776b0880184c21287`）及主代理转交的 #173 独立合成场景结论。主代理已开 C10/C27 共享修复卡。C10 与 C27 整项均阻断，C27 全表验收另待。#182 的正常设置、预览、截图和门禁执行结果单列。 [冻结源码](https://github.com/yellowpeachxgp/day-in-school/blob/f0145b0cbef627dfa6a229d2e7287143a5b18cbf/core/ai-android/src/main/kotlin/cn/edu/haut/campus/core/ai/android/AndroidAiKeyStore.kt#L183-L205)

## C24/C25 台账与 stage-9、stage-10 关联

#183 主体是台账、决策及终验模板，#188 保存 C25 的阶段 9 首轮证据。本轮同时按任务核对 #186 涉及的 C24 回放与三处截图护栏。#188 的报告及 JSONL 在冻结点和原报告提交的 Git blob 一致。原始 `android-full` 在三个 Loading 用例阻断，退出 143、耗时 482 秒，记录 `7679566d-efc9-464b-9f7e-b0ea905ef073`。stage-10 在 `82a6453059a321376b076b15382366a1868ae5ae` 实测各 44 张通过，关联结论保持可追溯。 [#183](https://github.com/yellowpeachxgp/day-in-school/pull/183) · [#188](https://github.com/yellowpeachxgp/day-in-school/pull/188) · [stage-9 报告](https://github.com/yellowpeachxgp/day-in-school/blob/f0145b0cbef627dfa6a229d2e7287143a5b18cbf/task-notes/campus/acceptance/stage-9.md) · [stage-10 报告](https://github.com/yellowpeachxgp/day-in-school/blob/79ab285b4c2da941fcac612d07c589bab0b59a68/task-notes/campus/acceptance/stage-10.md)

本轮仓储外观 539 行，低于 800 行。三处截图模块、开发机工具和架构护栏脚本相对 stage-10 冻结点一致。安装的 `cis-gate`、`cis-gradle` 与冻结源码 SHA-256 一致。等待本轮整仓动态护栏与截图结果。

## C26 待验

四款小组件完整快照、W0-11 的剩余接线和三阶段调度、R0-7 完整矩阵继续待验。当前台账列 W0-11 a 已合、其余接线在 #187 首审阻断。交叉复核待安排。
