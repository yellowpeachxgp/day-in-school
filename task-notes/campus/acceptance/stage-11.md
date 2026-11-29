# 阶段联调验收 stage-11

## 冻结点

| 项目 | 证据 |
|---|---|
| 日期与执行人 | 2026-11-29 UTC，阶段 S 槽 10，按计划 §12.8 |
| Android | `f0145b0cbef627dfa6a229d2e7287143a5b18cbf` |
| Cloud | `a95e65138b7ebf663dae330f57a7e63e60d860d5` |
| 事前回读 | GitHub Android 11:12:11 UTC、Cloud 11:12:13 UTC，开发机裸库两仓 11:12:17 UTC，`main` 均匹配冻结点 |
| 事后回读 | GitHub Android 11:46:19 UTC、Cloud 11:46:22 UTC，开发机两仓 11:46:21 UTC。两仓 `main` 与执行阶段的 `acc/cis-stage-11` 分别匹配既定冻结点 |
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
| `day-in-school acc/cis-stage-11 android-full` | 11:13:12 / 11:45:39 | 0 / 1947 秒 | `f0145b0cbef627dfa6a229d2e7287143a5b18cbf-android-full.log` |
| `day-in-school acc/cis-stage-11 secrets` | 11:46:04 / 11:46:18 | 0 / 14 秒 | `f0145b0cbef627dfa6a229d2e7287143a5b18cbf-secrets.log` |
| `cloud-in-school acc/cis-stage-11 secrets` | 11:46:04 / 11:46:06 | 0 / 2 秒 | `a95e65138b7ebf663dae330f57a7e63e60d860d5-secrets.log` |

双仓 `contracts/` Git 树均为 `f36b7ca7eac996cc3c2cd8863bb908e24678699d`。Cloud 首跑 373 项通过，失败、取消和跳过均为 0。当前项目无依赖与锁文件，门禁将 `npm ci` 标为 no-op，并通过 `contract:check`。原始 TAP 和门禁摘要已留档。 `campus://artifacts/cis-stage-11/a95e65138b7ebf663dae330f57a7e63e60d860d5/cloud/`

Android 两遍 Gradle 分别用时 30 分 53 秒及 1 分 12 秒。Android 单测 1136 项、纯 JVM 单测 1136 项，失败、错误和跳过均为 0。Debug 与 Release Lint 各 34 个模块。产出 `app-debug.apk` 和 `app-release-unsigned.apk`。构建缓存命中 0，依赖方向和行数护栏均通过。两仓工作树 secrets 各为 0 命中、0 警告。

## 原始产物与留档范围

Android 归档在 11:45:59 UTC 留档，早于 11:46:04 UTC 的 secrets。归档包含门禁摘要、326 份原始 JUnit XML、各模块 JUnit HTML 报告及其配套文件共 594 件、137 份 Roborazzi JSON 和 129 张冻结基线 PNG。八个模块的 129 张比较全部匹配，成功比较目录未生成独立渲染 PNG。配置和发送预览的基线与逐图比较记录均在归档内。 `campus://artifacts/cis-stage-11/f0145b0cbef627dfa6a229d2e7287143a5b18cbf/android-full/`

`:feature:importer`、`:widget:nextclass`、`:widget:today`、`:widget:timeline`、`:widget:week` 的独立单测任务为 `NO-SOURCE`，相应 JUnit XML 和 HTML 摘要未生成。从留档回读原始报告和两张 BYOK PNG 均在，Cloud TAP 与摘要也留档。

## C10 与 C27 的 BYOK 范围

实际设置生产接线在冻结点逐段核对。我的页「AI 服务」经 `SettingsHomeRouteSection`、`SettingsScreen` 通到 `MainActivity` 的 AI 服务分支。该分支进入 `AiServiceRoute`，服务按当前账号 scope 装配，owner 由 Profile 与会话代数绑定。设置会话守卫和设置页 Compose 交互由本轮首跑的 JUnit 佐证。 [#182](https://github.com/yellowpeachxgp/day-in-school/pull/182)

### C10 正常路径回执

本轮相关 Android 52 项和纯 JVM 24 项，共 76 项通过。用例使用合成 Key 和注入的记录传输。应用级菜单连续点击、硬件 Keystore 和回环 TLS 实连留待相应运行环境验证。

| 检查 | 已核对证据 |
|---|---|
| 设置入口 | 生产导航链和会话 owner 源码相符。`SettingsLifecycleWiringGuardTest` 与 `AiServiceScreenTest` 通过，后者实际点击配置保存、连通性预览与确认 |
| 默认关闭 | 模型默认关闭，停用状态在访问 Key 或调用传输前拒绝预览与发送 |
| Profile 隔离和加密保存 | owner 与 Profile 和会话代数绑定。Robolectric 使用替代密钥提供器，实测生产储存代码的 AES-GCM 密文和 `noBackupFilesDir`。已覆盖跨 Profile 密文拒绝、清除一个 Profile 后另一个仍可用 |
| HTTPS | 地址验证拒绝明文 HTTP 及带凭据、查询串或片段的 URL。生产客户端采用 HTTPS 并关闭自动重定向 |
| 预览、同意与幂等 | 已验证先预览、同意与同一预览绑定并只消费一次，重复确认最多一次，已失效预览不能代为确认新预览 |
| 系统自动化拒绝 | 运行时枚举生产内置动作表，AI 动作未注册。自动化引擎在执行计划中拒绝未注册动作，相关注册表守卫通过 |
| 备份、日志与诊断 | `noBackupFilesDir` 和备份目录清单守卫通过，UI、核心日志和状态守卫通过。首跑日志及三处 BYOK 模块原始 JUnit 共 69 个文件中，7 个合成样本的命中数为 0 |
| #182 两张截图 | `AiServiceScreenTest.aiServiceContentBaseline`、`AiServiceScreenTest.aiSendPreviewBaseline` 均逐图匹配，设置模块合计 13/13 |

### C27 的本车范围

本车仅核对 BYOK 的 UI 短期 Key 材料、会话取消保存、按 Profile 的储存擦除与应用擦除 hook。常规回调清零、擦除密文和启用标记、清除一账号不影响另一账号均有 JUnit。完整全表与跨领域擦除验收另待 C27。

### C10/C27 阻断

本轮冻结提交的 `AndroidAiKeyStore.withKeyMaterial` 在 IO 上解密并生成 `KeyMaterial`。解密载荷在 IO 内清零，传给调用者的字符缓冲只由上下文切回后的外层 `finally` 清零。调度切回遇到协程取消时，外层清理可能未进入，已解密的字符缓冲没有清零保证。

证据为冻结源码 `AndroidAiKeyStore.kt:183–205`（blob `c901773040dd80021e5f2e2776b0880184c21287`）及主代理转交的 #173 独立合成场景结论。主代理已开 C10/C27 共享修复卡。C10 与 C27 整项均阻断，C27 全表验收另待。#182 的正常设置、预览、截图和门禁执行结果单列。 [冻结源码](https://github.com/yellowpeachxgp/day-in-school/blob/f0145b0cbef627dfa6a229d2e7287143a5b18cbf/core/ai-android/src/main/kotlin/cn/edu/haut/campus/core/ai/android/AndroidAiKeyStore.kt#L183-L205)

## C24/C25 台账与 stage-9、stage-10 关联

#183 主体是台账、决策及终验模板，#188 保存 C25 的阶段 9 首轮证据。本轮同时按任务核对 #186 涉及的 C24 回放与三处截图护栏。#188 的报告及 JSONL 在冻结点和原报告提交的 Git blob 一致。原始 `android-full` 在三个 Loading 用例阻断，退出 143、耗时 482 秒，记录 `7679566d-efc9-464b-9f7e-b0ea905ef073`。stage-10 在 `82a6453059a321376b076b15382366a1868ae5ae` 实测各 44 张通过，关联结论保持可追溯。 [#183](https://github.com/yellowpeachxgp/day-in-school/pull/183) · [#188](https://github.com/yellowpeachxgp/day-in-school/pull/188) · [stage-9 报告](https://github.com/yellowpeachxgp/day-in-school/blob/f0145b0cbef627dfa6a229d2e7287143a5b18cbf/task-notes/campus/acceptance/stage-9.md) · [stage-10 报告](https://github.com/yellowpeachxgp/day-in-school/blob/79ab285b4c2da941fcac612d07c589bab0b59a68/task-notes/campus/acceptance/stage-10.md)

本轮仓储外观 539 行，低于 800 行。三处截图模块、开发机工具和架构护栏脚本相对 stage-10 冻结点一致。安装的 `cis-gate`、`cis-gradle` 与冻结源码 SHA-256 一致。首跑 `dep-check` 与 `file-line-gate` 均为 `PASSED`。C24 在本轮地图 53 项中实跑回放引擎、Timeline、状态夹具和截图共 35 项，覆盖全天路线、步行插值，以及两课表的步行距离、跨楼次数和通勤时间。地图 21/21、成绩 12/12、宿舍 11/11，共 44/44，三处 Loading 均匹配。

## C26 待验

四款小组件完整快照、W0-11 的剩余接线和三阶段调度、R0-7 完整矩阵继续待验。当前台账列 W0-11 a 已合、其余接线在 #187 首审阻断。已合入仓储特征测试 39 项及既有 Room 迁移 19 项通过。C26 整项保持待验。

## 首跑分诊与交叉复核

冻结点的全部现场门禁均为各自首跑，退出码 0。历史首失败是 stage-9 的 143，原始记录保持。C24 与 C25 现场复核通过。阶段 11 结论为阻断，阻断项为 C10/C27 的取消清零边界，正常路径证据继续有效。

独立复核待指派。复核重点为双仓 SHA、归档时间与原始 JUnit 和图像结果、stage-9/10 关联、C10/C27 阻断及 C26 的待验边界。交叉复核后再处理 PR。
