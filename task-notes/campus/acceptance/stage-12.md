# 阶段联调验收 stage-12

## 冻结点与合并链

| 项目 | 现场证据 |
|---|---|
| 验收角色 | 2026-11-29 UTC，槽 10 独立执行，交叉复核待主代理安排 |
| Android 主线 | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` |
| Cloud 主线 | `31be5478ba7fc165b8b710b945502803c00ca290` |
| Android Git tree | `abbb9b05b2f041e1a970ece5b9f230bab0cc29b9`，与 `train/cis-022` 的 `688584048d107df07cf9380e79eef362b94fef73` 一致 |
| 证据索引 | [stage-12.jsonl](evidence/stage-12.jsonl) |

启动前逐仓核对 GitHub 和开发机裸库 `main`，四个引用与冻结点一致。Android 首父链从 `f0145b0cbef627dfa6a229d2e7287143a5b18cbf` 依次包含以下双父合并。开发机两仓 `acc/cis-stage-12` 分支固定到各自冻结点。

| PR | 合并 SHA | 验收范围 |
|---|---|---|
| [Android #192](https://github.com/yellowpeachxgp/day-in-school/pull/192) | `cdbd662d73cb664bf661a1cc4f4afac63cbb813f` | C28 权威契约同步 |
| [Android #190](https://github.com/yellowpeachxgp/day-in-school/pull/190) | `93385cd44e088a1d8e6a47d19b12a78bcc48b90e` | R0-2 旧库迁移保真 |
| [Android #191](https://github.com/yellowpeachxgp/day-in-school/pull/191) | `0f1d480d1a57ef639f6ab620cb30d9cc954bd50e` | R0-7 / C26 四款旧小组件截图 |
| [Android #193](https://github.com/yellowpeachxgp/day-in-school/pull/193) | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | stage-9 原始失败和 stage-10 复验证据 |
| [Cloud #41](https://github.com/yellowpeachxgp/cloud-in-school/pull/41) | `31be5478ba7fc165b8b710b945502803c00ca290` | C28 权威契约与运行时对照 |

#193 的报告和索引已包含在本轮 Android 冻结提交。[stage-10 报告](stage-10.md)记录此前的版本对、stage-9 退出 143 与三个 Loading 用例的复验。[stage-10 机读证据](evidence/stage-10.jsonl)

## AUTO-024 主线双向补偿

| 开发机命令参数 | 精确执行 SHA | 对端主线精确 SHA | 开始 UTC | 实际退出码 / 耗时 |
|---|---|---|---|---|
| `day-in-school main contracts` | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | `31be5478ba7fc165b8b710b945502803c00ca290` | 12:24:10 | 0 / 7 秒 |
| `cloud-in-school main contracts` | `31be5478ba7fc165b8b710b945502803c00ca290` | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | 12:24:10 | 0 / 0 秒 |

两个 `cis-gate` 进程的实际退出码与门禁摘要均为 0。日志分别确认 `contracts match` 及上表对端提交。完整日志、摘要和资源采样在重新使用构建目录前已归档。

- Android 原始日志 `<campus-root>/logs/day-in-school/main/32cc8e3872af694fdffd8e01d07f7598ae0c248a-contracts.log`，归档 `campus://artifacts/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a/main-contracts/`
- Cloud 原始日志 `<campus-root>/logs/cloud-in-school/main/31be5478ba7fc165b8b710b945502803c00ca290-contracts.log`，归档 `campus://artifacts/cis-stage-12/31be5478ba7fc165b8b710b945502803c00ca290/main-contracts/`

## R0-3 云端全量与真实 PostgreSQL 迁移

| 门禁 | 执行 SHA | 首轮开始 UTC | 实际退出码 / 耗时 | 归档 |
|---|---|---|---|---|
| `cloud-in-school acc/cis-stage-12 cloud` | `31be5478ba7fc165b8b710b945502803c00ca290` | 12:25:51 | 0 / 59 秒 | `campus://artifacts/cis-stage-12/31be5478ba7fc165b8b710b945502803c00ca290/cloud/` |
| `cloud-in-school acc/cis-stage-12 secrets` | `31be5478ba7fc165b8b710b945502803c00ca290` | 12:28:01 | 0 / 2 秒 | `campus://artifacts/cis-stage-12/31be5478ba7fc165b8b710b945502803c00ca290/secrets/` |

Cloud TAP 389 项通过，失败、取消、跳过和待办均为 0。`npm ci` 在当前无包依赖、无锁文件的仓库由门禁记录为无需执行，`npm run contract:check` 完成。工作树 secrets 扫描 305 个文件，0 命中、0 警告。

宿主默认 `umask 0002`，`CIS_REQUIRE_POSTGRES_MIGRATIONS=1`，独占 `TMPDIR` 按权限 0700 建立。迁移容器测试包含正常、迟到创建、回执缺失、受控中止、同名异主及脚本失败后的清理断言。该验收分支在 campus artifacts 与旧 logs 收据目录的待核对文件各为 0。门禁结束后单独清理了本轮 TMPDIR 中的合成测试临时文件。

实际 PostgreSQL 验收为 TAP 244–250，依次对应 0005–0011。包括上行、下行、再次执行、已有行保留及 0011 双向中断后的事务保真。TAP 251–258 复验容器生命周期和回收。测试输入均为隔离的合成数据。原始 TAP 和 summary 位于 `campus://artifacts/cis-stage-12/31be5478ba7fc165b8b710b945502803c00ca290/cloud/`。

## C28 运行时契约与托管补偿

- 现场 TAP 39–42、51、150–153 覆盖运行时到 OpenAPI 和端点清单双向一致、Moments 12 条 JSON 路由及 1 条认领 HTML 路由、认领页响应和隐私投影、认证分支及错误响应。现场计数为 182 条 active、12 条 reserved、13 条 Moments。TAP 10–11 验证 12 条预留操作都返回 `501 FEATURE_NOT_ENABLED`，同时保持无审计或 outbox 副作用。
- Cloud `contracts/` 为权威，Android 为同步副本。两边各 13 个文件，Git 树均为 `84e8c885b0c1c07d812b6b7c9aa8752398c0a82b`。从准确提交的文件字节生成排序清单后，两边 `tree_sha256` 均为 `e8500cdab1b7bdf253b740a784c4389a10722d58eac9fa313a9ee093311774f5`。
- Cloud 主线同头托管通过。Android 列车 `688584048d107df07cf9380e79eef362b94fef73` 的第一次跨仓任务读取的 Cloud `main` 为 `a95e65138b7ebf663dae330f57a7e63e60d860d5`，权威契约哈希比对失败。同一 Android 提交第二次作业通过，日志记录本轮 Cloud SHA 与同一 `tree_sha256`。 [Cloud 主线托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46261539792) · [列车首轮跨仓](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46260576443/job/141339076389) · [同头第二轮跨仓](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46260576443/job/141342645176)
- Android 主线 `32cc8e3872af694fdffd8e01d07f7598ae0c248a` 的托管跨仓契约作业也通过，记录相同 Cloud SHA 与契约摘要。 [Android 主线跨仓作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46261961992/job/141343450082)

## Android 首轮门禁与归档

| 门禁 | 执行 SHA | 开始 UTC | 实际退出码 / 耗时 | 原始日志 |
|---|---|---|---|---|
| `day-in-school acc/cis-stage-12 android-full` | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | 12:25:53 | 0 / 2011 秒 | `<campus-root>/logs/day-in-school/acc/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a-android-full.log` |
| `day-in-school acc/cis-stage-12 secrets` | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | 12:59:41 | 0 / 14 秒 | `<campus-root>/logs/day-in-school/acc/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a-secrets.log` |

Android 从新检出首次运行。两遍 Gradle 均成功，构建缓存命中为 0。环境沿用 #193 所记录的串行和截图比对设置。

```bash
GRADLE_OPTS='-Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1 -Dorg.gradle.daemon=false -Dorg.gradle.caching=false'
ORG_GRADLE_PROJECT_roborazzi.test.verify=true
JAVA_TOOL_OPTIONS='-Dorg.gradle.project.roborazzi.test.verify=true -Droborazzi.test.verify=true'
```

Android 测试任务覆盖 34 个 Android 模块，29 个产出 XML，5 个明确为 `NO-SOURCE`。Android 单测 1171 项，19 个纯 JVM 模块 1136 项，共 2307 项通过，失败、错误和跳过均为 0。Debug 与 Release Lint 各留存 34 份模块 XML，Debug 和未签名 Release APK 均生成。

首轮归档在 `campus://artifacts/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a/android-full/`，包含 328 份 JUnit XML、9 份 Roborazzi 汇总、23 张必要基线图、Lint XML、原始门禁日志、摘要及资源采样。9 个模块的 144 张截图全部命中各自基线，新增、变化和重录均为 0。归档完成后才重建 Android 构建目录执行工作树 secrets，1673 个文件扫描为 0 命中、0 警告。

| APK | SHA-256 |
|---|---|
| `app-debug.apk` | `0ab71c21f58ce2f0a669d61eac4d591da77682185aafd14404210a59dfe11121` |
| `app-release-unsigned.apk` | `bab500253bfeabc4f7376c8c3a7265002eb496cb6c26fff299210232de19fb11` |

## R0-2 Room 迁移链

`UniversalDatabaseMigrationChainTest` 的 12 个用例全部通过。覆盖 v4–v13 逐版本向 v14 升级、从 v0.14.0 实际导出 Schema 生成的独立 v6 旧库，以及 v14 重开。保真合成夹具使用 Room 与原生 SQLite，检查全部旧表摘要、序列、FTS、旧预约字段及新增字段映射。每组旧库同时执行正常打开和末段事务中断后的原模式核对与恢复，升级后连续重开两次。另有 19 条既有迁移用例通过。

原始 JUnit `campus://artifacts/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a/android-full/build/core/database/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.database.UniversalDatabaseMigrationChainTest.xml`。

## C24 全天回放与两课表通勤对比

地图的 `DayReplayEngineTest`、`DayReplayTimelineMapperTest`、`DayReplayPreviewFixturesTest`、`DayReplayScreenshotTest` 分别通过 16、7、6、6 项。用例覆盖按时间推进、课中与课间切换、跨楼、步行插值、停课过滤与未解析地点。两课表夹具实测对比差值为 −260 米、−1 次跨楼、−4 分钟，6 张回放基线全部匹配。

地图整图结果 `campus://artifacts/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a/android-full/build/feature/map/build/test-results/roborazzi/debug/results-summary.json`，留存的对比基线 `campus://artifacts/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a/android-full/build/feature/map/src/test/roborazzi/debug/cn.edu.haut.campus.feature.map.DayReplayScreenshotTest.comparison.png`。

## C25 架构与工程

首轮 `android-full` 实际通过 `dep-check` 和 `file-line-gate`。`CampusRepository.kt` 为 539 行，低于 800 行门限。双 Lint、双 APK 和截图比对均有同一首轮回执。开发机安装的 `cis-gate`、`cis-gradle` 分别与冻结提交脚本字节摘要相同。

| 脚本 | SHA-256 |
|---|---|
| `cis-gate` | `312e6ceec8610e1000b21d83840c16c42b6e21aedeadc68813ef3edb61676340` |
| `cis-gradle` | `5d80e5699a9cb15525ba81e9f8dc3b6483e762bf1b8dccd66c8e0cd153d0ee96` |

## C26 已验证范围

今日、周课表、时间线和下一节四款旧小组件共 15 张整图匹配。`LegacyWidgetRoborazziTest` 23 项、`WidgetSnapshotChainTest` 10 项、`WidgetRefreshCoordinatorTest` 9 项、`WidgetRoomFormatterTest` 6 项，全部通过。#193 对应的地图、成绩和宿舍三个 Loading 基线也在本报告冻结点匹配。

小组件整图结果 `campus://artifacts/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a/android-full/build/widget/common/build/test-results/roborazzi/debug/results-summary.json`。

C26 为部分通过。W0-11 的三阶段持久调度新版仍缺少本轮冻结点上的对照，完整 R0-7 待验。小组件真机表现为 `DEVICE_TESTED 待用户`。 [W0-11 #187](https://github.com/yellowpeachxgp/day-in-school/pull/187)

## 验后回读与交叉复核

两仓 GitHub 与开发机 `main` 在 2026-11-29T12:59:39Z 再次回读一致。开发机两仓 `acc/cis-stage-12` 当时仍分别指向冻结点。报告在完成冻结点门禁后提交到 Android 验收分支。两仓冻结点托管 CI 均通过。 [Android 同 SHA 托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46261961992) · [Cloud 同 SHA 托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46261539792)

本轮现场 AUTO-024 双向补偿、Android 和 Cloud 全量门禁、工作树 secrets 均通过。R0-2、R0-3、C24、C25、C28 的本轮范围通过，C26 保留上述部分证据。报告的交叉复核待主代理安排。
