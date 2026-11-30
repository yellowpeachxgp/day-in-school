# 阶段二十三独立联调验收

范围为 MASTER_PLAN §12.8 槽 10，列车 034 实合后的 C12、C22 AC-33 和本轮 C19 回环。试验使用合成档案、本地课表与仓库签名参考包。

## 实际配对

| 仓库 | GitHub 与开发机的实际 main | 源码 Git 树 |
|---|---|---|
| Android | `4d7f2d4b1bf937ef134c19fa42eaa5d72df72832` | `16a84de4c69f71b4df123e1642e240c6b84fb1d2` |
| Cloud | `045f778a63b255fffb69e4265653f3245e4aab90` | `eefc1b0dbd0d584967c26d6e110cc76fe00f65da` |

Android 实合顺序为 #212 `1b1a69293f7d5c5df42c55494afc71a48b3fbfab`、#214 `6cebfb95b60ab9d79cc5f9e3d4c7e3ccd51bc8cd`、#224 `4d7f2d4b1bf937ef134c19fa42eaa5d72df72832`。逐笔回读双父，三笔源码树与 034 对应候选相同。#224 追加阶段 21 报告及证据。 [双父树原件](campus://artifacts/cis-stage-23.xh92i78ley/pair/actual-merges.txt) · [候选树比对](campus://artifacts/cis-stage-23.xh92i78ley/pair/tree-compare.txt)

两侧各从实际 `main` 跑一次 `contracts`，外层和门禁内层均退出 0，各 1 秒。日志明确点名对端实际 SHA。Cloud 权威和 Android 镜像 91 文件逐字节一致，Git 子树 `5c79b2254edc49804c5c986cd595f4d5edce27a7`。 [Android 契约回执](campus://artifacts/cis-stage-23.xh92i78ley/android-main-contracts.log) · [Cloud 契约回执](campus://artifacts/cis-stage-23.xh92i78ley/cloud-main-contracts.log)

## Cloud 同头证据

按本轮授权复用阶段 22 在同一 Cloud SHA 上的严格门禁。回环 guard 全量 TAP 443/443、契约检查 10/10、实库 PostgreSQL 0004–0011 八版通过，失败和跳过均为 0。临时目录已删，迁移容器残留 0。Cloud 工作树 `secrets` 扫描 328 文件、0 命中、0 警告。托管 push 首轮 verify 通过。 [严格门禁原件](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/gate.tap.log) · [清理](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/pg-residue.txt) · [扫描](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/secrets/gate.log) · [Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46468616964/attempts/1)


## Android 实际开发机首轮

冻结引用为 `acc/cis-stage-23`。门禁按校园 PAUSE、构建锁及内存护栏执行。测试 `umask 0002`，受限归档 `077`。第一轮使用标准 `android-full` 和 `GRADLE_OPTS='-Dorg.gradle.daemon=false'`，原门禁两个 Gradle 调用各使用单次进程。外层及门禁内层退出 0，207 秒。

JUnit 365 份 XML、2546 项。实跑 1317，缓存 1229，失败、错误和跳过均为 0。第一段 Gradle 执行 1980 个任务、缓存 1440 个；第二段 19 个纯 JVM 测试任务实跑，62 个 up-to-date。双 Lint、双 APK、截图与架构门禁通过。本车相关模块留存 6 份 Lint XML，零 Error 或 Fatal。冻结 Android 的 `secrets` 退出 0，扫描 1826 文件，零命中、零警告。 [首轮原日志](campus://artifacts/cis-stage-23.xh92i78ley/android/gate.log) · [原始 XML 和实跑统计](campus://artifacts/cis-stage-23.xh92i78ley/android/xml-summary.json) · [扫描原件](campus://artifacts/cis-stage-23.xh92i78ley/android/secrets/gate.log)

## C12 正常课表入口与沙盘

- 全量中 `CourseSandboxAppNavigationTest` 实跑 1/1。从 MainActivity 的「课表 → 选课沙盘」进入，使用合成档案课表固定占用，断言冲突过滤、保存、重开和另一档案不可见。用例禁用网络。 [正式入口 JUnit](campus://artifacts/cis-stage-23.xh92i78ley/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.CourseSandboxAppNavigationTest.xml)
- 全量的 `:feature:selectionsandbox` 从缓存还原 21 项。仅对该模块用校园 `quick` 关闭构建缓存复验，门禁内外层均退出 0，156 秒，21/21 实跑，无失败和跳过。两份 7 个 XML 的用例集合完全相同。初次取证按早先 20 项核对时返回 1，实际测试门禁为 0。按两份原始 JUnit 逐项核对后确认 21 项，原计数摘要保留。实际头加入了草稿修改班次时段后重开的回归，以 21 条原件复核。全量的 `:core:selectionsandbox:test` 实跑 20/20。 [无缓存日志](campus://artifacts/cis-stage-23.xh92i78ley/c12-target/gate.log) · [逐用例复核](campus://artifacts/cis-stage-23.xh92i78ley/c12-target/verified.json) · [原计数](campus://artifacts/cis-stage-23.xh92i78ley/c12-target/summary.json) · [核心 JUnit](campus://artifacts/cis-stage-23.xh92i78ley/android/raw/core/selectionsandbox/build/test-results/test/)
- 全量沙盘 Roborazzi 11 张均为 unchanged，0 changed。 [逐图汇总](campus://artifacts/cis-stage-23.xh92i78ley/android/raw/feature/selectionsandbox/build/test-results/roborazzi/debug/results-summary.json) · [#212](https://github.com/yellowpeachxgp/day-in-school/pull/212)

## C22 AC-33 与 C19 首轮输入

- 全量 `PluginManagementImportTest` 实跑 7/7。正常 Settings「云账号与扩展 → 扩展功能」调用本机 ZIP 选择，仓库签名参考包经宿主信任根验签后安装为活动版本。其余用例覆盖升级待审与显式确认、撤权、停用、回滚与卸载，以及坏签名、超限读取、迟到回执和切档后不落盘。限本轮 AC-33 合成场景。 [设置签名 ZIP JUnit](campus://artifacts/cis-stage-23.xh92i78ley/android/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.plugin.PluginManagementImportTest.xml) · [#214](https://github.com/yellowpeachxgp/day-in-school/pull/214)
- 首轮前按阶段 22 配方从 Cloud 实际 SHA 的 `git archive` 启动合成 HTTPS，两项测试环境变量均已就绪。正式设置内容包用例实跑 1/1、零跳过。两版本详情可读，受信版本下载验签入库，另一发布者未发起下载。 [本轮 JUnit](campus://artifacts/cis-stage-23.xh92i78ley/android/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml) · [本轮请求原件](campus://artifacts/cis-stage-23.xh92i78ley/android/c19/) · [复用配方](campus://artifacts/cis-w5-02-c19-publisher.android.njIExUXM/fixture.JqWYV789/cloud-loopback.mjs)

## 034 候选旧轮次

Android 候选 `5603c5160782d9db3c2e328d38bee51ac856fcd3` 首轮现场 608 秒退出 1。课表的 `sameKindConcurrentCompletionsStayBoundToOwnOperationToken` 与 `realAccountSessionSwitchIsMutexedWithWritesAndStaleWriteFailsClosed` 失败，保留原 717 项部分回执。候选同头独立 Gradle 恢复 873 秒、退出 0，2546 项仍有 1 项跳过。该候选托管 A1 三项通过。 [首败原件](campus://artifacts/train-cis-034/day-in-school/first/) · [恢复原件](campus://artifacts/train-cis-034/day-in-school/independent-gradle-recheck/) · [候选 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46476968636/attempts/1)

## Android 实际托管首轮

实际 `main` push A1 `46480203797` 的头为 `4d7f2d4b1bf937ef134c19fa42eaa5d72df72832`，跨仓契约、架构与全量三项成功。全量通过 JVM 与 Android 单测、Roborazzi 基线、双 Lint、Debug 和未签名 Release APK。 [实际 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46480203797/attempts/1) · [同轮测试与静态分析产物](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46480203797/artifacts/15409500640)

本轮现场、实际托管和契约通过，Cloud 严格门禁沿用同头回执。规范证据索引为 `evidence/stage-23.jsonl`，待另一位交叉复核。
