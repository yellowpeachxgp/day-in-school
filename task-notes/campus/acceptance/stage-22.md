# 阶段二十二独立联调验收

范围为 MASTER_PLAN §12.8 槽 10、列车 033 实际合入后的冻结对。核对 R0-1–6、C14、C15、C17、C19、C27 本车涉及部分。回环使用合成帐号、发行者公钥和测试证书。实体设备与真实校方未验。

## 实际配对和托管首轮

| 仓库 | GitHub 与开发机 main | 源码 Git 树 | 实际 push 托管首轮 |
|---|---|---|---|
| Android | `794bc0cbb7d188a4c52063926004df248affcdc8` | `3368d640292f85c3458147d9db2b6f6f597c653c` | [46468807583 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46468807583/attempts/1)，跨仓、架构、全量三项成功 |
| Cloud | `045f778a63b255fffb69e4265653f3245e4aab90` | `eefc1b0dbd0d584967c26d6e110cc76fe00f65da` | [46468616964 A1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46468616964/attempts/1)，verify 成功 |

逐笔回读 Cloud #51 与 Android #220、#217、#216、#221、#223 的双父和源码树。实际记录在 `campus://artifacts/cis-stage-22.vZBQTSrR/pair/actual-merges.txt`，候选逐笔对照在 `campus://artifacts/train-cis-033/git-evidence.json`。#223 只追加阶段 20 报告和索引。

两个实际 main 的 `contracts` 各耗时 2 秒，外层与门禁内层均退出 0，日志分别点名对端实际 main 的完整 SHA。两套指纹清单与 Git 对象清单均逐字节相同，Cloud 权威与 Android 副本共 91 文件，Git 树 `5c79b2254edc49804c5c986cd595f4d5edce27a7`，排序 SHA-256 `74835bff405e01b2aec0bfc62aae4c0f61b63536b21860f286695be7a5433bbf`。 [契约原件](campus://artifacts/cis-stage-22.vZBQTSrR/pair/)

## 开发机首轮

实际合入后先跑双主线契约，整仓和工作树扫描固定在开发机两仓 `acc/cis-stage-22`。门禁及子进程以 `umask 0002` 运行，原件归档使用 `077`。使用校园原门禁与构建锁。

| 门禁 | 实际结果 | 原件 |
|---|---|---|
| Android `android-full` | 0，583 秒 | [门禁日志](campus://artifacts/cis-stage-22.vZBQTSrR/android/gate.log) · [JUnit 汇总](campus://artifacts/cis-stage-22.vZBQTSrR/android/xml-summary.json) |
| Cloud 严格 `cloud` | 0，68 秒 | [原始 TAP](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/gate.tap.log) · [清理](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/cleanup.txt) |
| Android 与 Cloud `contracts` | 两次均为 0，各 2 秒 | [Android](campus://artifacts/cis-stage-22.vZBQTSrR/android-main-contracts.log) · [Cloud](campus://artifacts/cis-stage-22.vZBQTSrR/cloud-main-contracts.log) |
| Android `secrets` | 0，17 秒，1815 文件 | [扫描回执](campus://artifacts/cis-stage-22.vZBQTSrR/android/secrets/gate.log) |
| Cloud `secrets` | 0，3 秒，328 文件 | [扫描回执](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/secrets/gate.log) |

Android 首轮原门禁的两个 Gradle 调用均使用 `GRADLE_OPTS='-Dorg.gradle.daemon=false'`。第一段 1971 个任务执行、1437 个来自缓存，第二段 19 个纯 JVM 测试任务实跑、62 个任务 up-to-date。361 份 JUnit XML 共 2521 项，1305 实跑、1216 来自缓存，失败、错误和跳过均为 0。双 Lint、双 APK、Roborazzi 和架构门禁完成。六个与本车相关的模块保留了 12 份 Lint XML，均无 Error 或 Fatal。 [执行与缓存清单](campus://artifacts/cis-stage-22.vZBQTSrR/android/test-execution.json)

Cloud 的 `npm test` 实际载入 `tests/helpers/isolate-test-fetch.mjs`，443/443，后续契约测试 10/10，无跳过。以 `CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 和独立临时目录执行 PostgreSQL 0005–0011 七个版本均通过；含 0011 全链、回滚、重跑和两向中断保真。临时目录移除，迁移容器残留 0。运行路由与 OpenAPI 双向全量对照通过。两仓工作树扫描均 0 命中、0 警告，本轮范围限工作树。 [PG 残留计数](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/pg-residue.txt)

## 本车能力

- **R0-2 与 C27 内容包范围。** Room v15 的 `UniversalDatabaseMigrationChainTest` 13/13，含旧 v14 实库上行至 v15。专项迁移 15/15，导出 schema 1/1。内容包 Room 测试覆盖按档案和 Cloud 权威分区、只擦除目标档案、擦除时挡住在途下载回写。以上数据库 XML 由首轮缓存还原。 [迁移原件](campus://artifacts/cis-stage-22.vZBQTSrR/android/xml/core/database/build/test-results/testDebugUnitTest/) · [擦除原件](campus://artifacts/cis-stage-22.vZBQTSrR/android/xml/core/database/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.database.ContentPackCatalogIntegrationTest.xml)
- **C14 邀请与群组缓存。** `:core:community:test` 无缓存实跑 63/63。正常邀请、加入、角色与退出覆盖两合成档案。旧列表／详情快照首次离线读时原子收敛到允许字段，另一档案保留。共同空闲和宿舍的标准入口 XML 来自缓存。 [核心原件](campus://artifacts/cis-stage-22.vZBQTSrR/android/xml/core/community/build/test-results/test/) · [共同空闲](campus://artifacts/cis-stage-22.vZBQTSrR/android/xml/feature/teamtime/) · [宿舍](campus://artifacts/cis-stage-22.vZBQTSrR/android/xml/feature/dorm/)
- **C17 唯一调度。** 设施模块 43/43，含 `FacilityTimerRecoveryWorkerTest` 3/3。重建运行时后唯一补偿工作仍交付，取消或切档后迟到工作不通知，两种调度失败留原闹钟。首轮两组数字均为缓存证据。 [设施原件](campus://artifacts/cis-stage-22.vZBQTSrR/android/xml/feature/facilityradar/build/test-results/testDebugUnitTest/)
- **C19 合成 HTTPS Settings。** 在本轮独占目录从 Cloud 实际 `045f778a63b255fffb69e4265653f3245e4aab90` 做 `git archive`，复用 #221 已验的供应端脚本。两项必需环境变量在首轮前就绪。正式「我的 → 设置 → 内容包」的 `ContentPackSettingsLoopbackTest` 实跑 1/1，零跳过。目录和两版本详情返回 200，受信版唯一下载、验签并写入 Room；另一有效发布者停在详情，下载未发生。留合成回执摘要、请求记录和原始 XML。 [本轮 JUnit](campus://artifacts/cis-stage-22.vZBQTSrR/android/xml/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml) · [本轮 HTTPS 原件](campus://artifacts/cis-stage-22.vZBQTSrR/android/c19/) · [#221 同配置原件](campus://artifacts/cis-w5-02-c19-publisher.android.njIExUXM/)
- **C15 Cloud 投影。** TAP 7、8、58 通过。覆盖列表／详情一致、持久历史冲突、原会期及关联 ID 保留、退出后的授权限制和跨校隔离。权威及 Android 镜像 OpenAPI 均含 `last_conflict_detected_at`。Android 提示 UI 待另验。 [投影及路由原件](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/c15/projection.tap-lines) · [Cloud #51](https://github.com/yellowpeachxgp/cloud-in-school/pull/51) · [Android #220](https://github.com/yellowpeachxgp/day-in-school/pull/220)

## 列车首轮差异

- Android 候选 `4c952f4f11d70179c81cbf31cab4a0720ab4714d` 的首轮现场退出 1，原任务 `:core:ui-runtime:lintAnalyzeRelease` 失败。同头禁复用 Gradle daemon 的第二份现场回执退出 0，2521 项中有 1 次无 C19 合成输入的跳过。两轮原始记录各自保留。 [首轮 Lint](campus://artifacts/train-cis-033/day-in-school/first/) · [无合成输入回执](campus://artifacts/train-cis-033/day-in-school/independent-gradle-first/)
- Android 候选托管 A1 的单一失败为跨仓，读到 Cloud 旧主线 `73fb582f85508b5268e9080b38caa658d40d39f8`。同候选 A2 与本报告 Cloud 实际 SHA 跨仓成功。Cloud 候选 A1 成功，头为 `c6b5732c07e2e0e63088d1f748b0b945b08237d5`。 [Android 候选 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46464608699/attempts/1) · [Android 候选 A2](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46464608699/attempts/2) · [Cloud 候选 A1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46463369370/attempts/1)

本轮实际配对的首轮现场与托管通过。设施和 Room 缓存来源、Android C15 提示未验及旧轮次异常均保留。21 条规范证据索引在 `evidence/stage-22.jsonl`。待另一位交叉复核。
