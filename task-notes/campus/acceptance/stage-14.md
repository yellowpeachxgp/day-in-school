# §12.8 阶段 14 联调报告

## 列车 024 冻结点

| 项目 | 凭据 |
|---|---|
| 日期与执行 | 2026-11-29 UTC，槽 10 独立执行，第二人交叉复核待办 |
| Android | `f64f441a7e902efc0ff028d7c175453854065f01` |
| Cloud | `9822d94bc46489468b8045274ac7fb9d412a1560` |
| Android Git 树 | `9642065e5d31c2e6ee4dbc1502279f0ce8c4738b`，与列车候选 `8457b4836c6c098b6b33492a3db187bd9c97a40f` 相同 |
| 启动前回读 | 两仓 GitHub `main` 于 14:07:07 UTC，开发机两仓裸库 `main` 于 14:07:10 UTC，均与冻结点相同 |
| 验后回读 | GitHub Android 14:16:57 UTC、Cloud 14:17:00 UTC，开发机双仓 14:16:59 UTC。两仓 `main` 及开发机验收分支与冻结点一致 |
| 现场分支 | 两仓 `acc/cis-stage-14` 各指向其冻结提交 |
| 机读证据 | [stage-14.jsonl](evidence/stage-14.jsonl) |

Android 首父链依次合入 #194 `6500c89c25c8a0191a7571d7a7d166dac729d152`、#195 `2bac9fb6a53fb7f49bbd153d2057f011c42c9073`、#197 `f64f441a7e902efc0ff028d7c175453854065f01`。Cloud 冻结点为 #42 的正式合并提交，常规 `npm test` 已预加载回环 guard。 [#194](https://github.com/yellowpeachxgp/day-in-school/pull/194) · [#195](https://github.com/yellowpeachxgp/day-in-school/pull/195) · [#197](https://github.com/yellowpeachxgp/day-in-school/pull/197) · [Cloud #42](https://github.com/yellowpeachxgp/cloud-in-school/pull/42)

## 开发机原始门禁

命令前缀 `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate`。所有 gate 进程以 `umask 0002` 启动，`077` 用于归档目录。门禁原件、资源采样和命令摘要分别位于对应归档。

| 仓库与门禁 | 起止 UTC | 退出码 / 耗时 | 归档目录 |
|---|---|---:|---|
| day-in-school `acc/cis-stage-14 contracts` | 14:08:39–14:08:40 | 0 / 1 秒 | `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/contracts/` |
| cloud-in-school `acc/cis-stage-14 contracts` | 14:08:39–14:08:40 | 0 / 0 秒 | `campus://artifacts/cis-stage-14/9822d94bc46489468b8045274ac7fb9d412a1560/contracts/` |
| day-in-school `acc/cis-stage-14 android-full` | 14:08:42–14:10:08 | 0 / 86 秒 | `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/android-full/` |
| cloud-in-school `acc/cis-stage-14 cloud` | 14:08:42–14:09:36 | 0 / 54 秒 | `campus://artifacts/cis-stage-14/9822d94bc46489468b8045274ac7fb9d412a1560/cloud/` |
| cloud-in-school `acc/cis-stage-14 cloud`，显式实库 | 14:10:36–14:11:25 | 0 / 49 秒 | `campus://artifacts/cis-stage-14/9822d94bc46489468b8045274ac7fb9d412a1560/cloud-strict/` |
| cloud-in-school `acc/cis-stage-14 secrets` | 14:13:30–14:13:32 | 0 / 2 秒 | `campus://artifacts/cis-stage-14/9822d94bc46489468b8045274ac7fb9d412a1560/secrets/` |

| day-in-school `acc/cis-stage-14 quick :core:ai :core:ai-android`，无缓存 | 14:12:39–14:14:33 | 0 / 114 秒 | `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/quick/` |
| day-in-school `acc/cis-stage-14 secrets` | 14:16:26–14:16:32 | 0 / 6 秒 | `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/secrets/` |

Cloud 常规首轮 437 项通过，零跳过。首轮启动遗漏显式的实库强制开关，仍归档首轮原件。随后在同一冻结分支开启 `CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 单独跑严格 `cloud`，437 项通过，失败、取消、跳过、待办均为 0。TAP 261–268 为八个 PostgreSQL 0004–0011 实库迁移，另有八项容器生命周期用例。两种待核对收据目录均为 0。本槽严格实库专用的合成临时目录已清理，首轮、严格轮原件均保留。正常全量中的 W4-07 一并保留，学校回执使用合成数据。两仓 `contracts/` 树均为 `84e8c885b0c1c07d812b6b7c9aa8752398c0a82b`，两个现场门禁各确认冻结对端。

## Android 首轮归档与缓存

常规首轮从独占工作树检出。Android JUnit 1185 项、纯 JVM 1138 项，共 2323 项通过，失败、错误和跳过为 0。首轮 1359 个 Gradle 任务命中构建缓存，其中 29 个 Android 单测任务命中缓存，纯 JVM 测试第二遍使用 `--no-build-cache`。Debug、Release Lint 各 34 模块，Debug 和未签名 Release APK 生成，`dep-check`、`file-line-gate` 均通过。

已封存 328 份 JUnit XML、68 份 Lint XML、596 份 JUnit HTML 报告及配套文件、153 份 Roborazzi JSON、144 张冻结基线。九模块的 144 张比对记录全部匹配，未发现独立渲染 PNG。5 个 `NO-SOURCE` 模块没有相应 XML。归档根为 `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/android-full/`，原始产物在其 `outputs/` 下。后续重建工作树后复查，328 份 JUnit XML、144 张 PNG 和重点复验 6 份 XML 均在归档。Android 工作树 1678 文件、Cloud 工作树 309 文件的 secrets 扫描均为 0 命中、0 警告。

首轮 Debug APK SHA-256 为 `2092d18bfde0d55f76d45008e1f9a7b0c99bef3caa66b59598d008c63c1bf071`，未签名 Release APK SHA-256 为 `8d5bce67ecf958c033b8c9b58f16944ed95ff89ac7f03e2f5a17dbdf0ace7085`。

## C10 与 C27 复验范围

[stage-13 报告](https://github.com/yellowpeachxgp/day-in-school/blob/0cca642df5497f9d5455f41aa1e68fcd1f5d761d/task-notes/campus/acceptance/stage-13.md) 的五项主线阻断为调用方单独取消与清零、撤权重叠、响应异常清理、合法 HTTP 状态映射、单次 POST。其 C10 与 C27 历史记录分别为 `20b07893-2e35-4379-9d46-566d92968e50` 和 `12f7d343-3848-4772-946b-34075591e496`。#194 已进入冻结点。完整首轮产物留档后，同一冻结 SHA 独立执行 `quick :core:ai :core:ai-android`。关闭 Gradle 构建缓存并串行运行，26 项纯 JVM 和 28 项 Android 全部通过，失败、错误、跳过均为 0，`FROM-CACHE` 为 0。全部使用合成凭据和受控客户端，联调无真实 AI、校方或生产写入。

| 阶段 13 阻断 | 无缓存 JUnit 锚点 | 本轮状态 |
|---|---|---|
| 单独取消、真实队列与原副本清零 | `cancellingOnlyThePausedCallerCancelsQueuedClientBeforeDispatch`、`clearCancelsARealQueuedClientCallBeforeAnyDnsLookup`、`promptCancellationBeforeCallerResumesClearsEveryAcquiredCopy`、`keyMaterialExistsOnlyInsideCallbackAndArrayIsWipedAfterwards` | 恢复。真实 OkHttp 队列中的旧调用未发出 DNS，回切取消清零已登记副本，正常消费结束清零同一借用副本。 |
| Call 取消和 Profile 清除或替换重叠 | `revocationWaitsForCallerCancellationToFinishCancellingTheRealCall`、`clearAndReplacementAloneBlockPreparedCallsBeforeClientEnqueue`、`clearCancelsSubmittedCallWithoutWaitingAndDiscardsLateResponse` | 恢复。撤权与已排队 Call 按取消完成排序，旧请求无法提交，迟到结果被丢弃。 |
| 响应读取、转换或关闭异常 | `responseConversionExceptionCompletesTheRequestAndWipesItsCopy`、`throwingFromCallbackClearsTheSameCopyAndPropagatesFailure`、`cancellationDuringSuspendedCallbackClearsTheSameCopy` | 恢复。合成响应转换故障结束等待，并清理同一副本；消费回调异常和挂起取消也清零原借用副本。 |
| 合法 HTTP 错误映射 | `validHttpErrorsKeepTheirStatusMapping`、`legacyProviderKeepsCallerDispatcherAndTransportErrorMapping` | 恢复。错误状态映射及旧接口的调用方协程语义保留。 |
| 同一确认只提交一次且请求体不重放 | `oneConsentCanSubmitOnlyOneNonReplayablePost` | 恢复。一次确认实际只提交一次 POST，且同一请求体只写一次。 |

相关 Android 源 JUnit 在 `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/quick/outputs/core/ai-android/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.ai.android.AndroidAiKeyStoreTest.xml`。纯 JVM 的调用方 dispatcher、HTTP 错误和同意消费回执见 `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/quick/outputs/core/ai/build/test-results/test/TEST-cn.edu.haut.campus.core.ai.OpenAiCompatibleProviderTest.xml`。

正式设置入口「我的 → AI 服务」的生产接线已核对。`SettingsHomeSection` 经设置路由交给 `MainActivity` 的 `ai_service` 分支，由 `AiServiceRoute` 按 Profile 和会话代数装配。首轮设置页的 38 条相关回执及两张 BYOK 基线来自该门禁的缓存输出，均保留。原件 `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/android-full/outputs/feature/settings/build/test-results/testDebugUnitTest/`，逐图汇总 `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/android-full/outputs/feature/settings/build/test-results/roborazzi/debug/results-summary.json`。

核心无缓存回执验证默认关闭、预览后同意与只消费一次、HTTPS 地址校验、跨 Profile 隔离及内置自动化系统无 AI 动作。生产密文和 enabled 标记位于 `noBackupFilesDir/ai_byok_v1`。合成测试实际使用 Robolectric 的 `noBackupFilesDir/ai_byok_test_*` 与合成密钥提供器。备份目录、UI 状态、日志和诊断守卫均通过。在本轮首跑及重点复验日志、相关 JUnit 的 86 个文件中，7 个合成凭据样本命中 0。 `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/quick/slot10-synthetic-key-log-check.json`

C10 的 §12.8 合成验收范围通过，C27 的上述五项恢复。

C27 完整全表擦除尚待 #180，C27 整项保留待验。用户已处置的指定历史标识未写入报告。R0-6 完整历史扫描与双人复核留正式终验。 [#180](https://github.com/yellowpeachxgp/day-in-school/pull/180)

## C26 已验证范围与待验

四款旧小组件 15 张首轮比对记录匹配。Cloud #42 的调度与写入授权证据属于合成 Cloud 环境。Android #187 的完整新版三阶段调度、完整 R0-7 与相关设备验收仍待验。 [#187](https://github.com/yellowpeachxgp/day-in-school/pull/187)

## 托管与交叉复核

- Android 列车候选 `8457b4836c6c098b6b33492a3db187bd9c97a40f` 的 46269890538 第一次通过。 [列车托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46269890538/attempts/1)
- Android 最终实际 main `f64f441a7e902efc0ff028d7c175453854065f01` 的 46270845077 第一次通过。 [Android 冻结点托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46270845077/attempts/1)
- Cloud 实际 main `9822d94bc46489468b8045274ac7fb9d412a1560` 的 46268427786 第一次通过。 [Cloud 冻结点托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46268427786/attempts/1)

本报告签收范围为 §12.8 阶段 14 联调。现场门禁、C10 合成回归和 C27 五项 BYOK 恢复已有回执。C27 整项、C26 和 R0-6 全历史继续待验。报告限两个证据文件，第二人交叉复核待办。
