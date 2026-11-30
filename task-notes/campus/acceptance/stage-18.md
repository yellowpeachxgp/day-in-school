# 阶段十八独立联调验收

2026-11-30（Asia/Shanghai），阶段 S 槽 10，范围为 §12.8 列车 028 合入后的现场联调。现场时间以下统一用 UTC。机读证据见 [stage-18.jsonl](evidence/stage-18.jsonl)。

## 实际冻结对

- Android `6cf7c99427732a4276ec92346f570d863b271e3e`，源码树 `50f58abfb5914e0b538c167c6fc698b7e2ffaad1`。
- Cloud `faefc74654daddaa033408b2871dd46141efabff`，源码树 `2f1aed087bcd5202daee132c685bb7ccd923b00d`。

两仓 GitHub 与开发机 `main` 均回读一致。两仓开发机验收分支 `acc/cis-stage-18` 固定到这对提交。对 #209 与 #207 均核对首父链、第二父和源码树。

| 实际合并 | 第一父 | 第二父 | 源码树 | 列车对应提交 |
|---|---|---|---|---|
| #209 `c54d064421e584a71f443c3270f4fbfef0788498` | `9a9b55e47edc9c3c337c6595aad5908f2e6e9659` | `af69b7f2906f098b6e68918eef89c66c9f52510f` | `440ff2b21851e923dc3444fd914795a43f8bbb15` | `c18c2fcee97da369e38cfb60bafdebefd600a9b2` |
| #207 `6cf7c99427732a4276ec92346f570d863b271e3e` | `c54d064421e584a71f443c3270f4fbfef0788498` | `babcc07053290e81c2a301de2336dc1582e3c477` | `50f58abfb5914e0b538c167c6fc698b7e2ffaad1` | `ce552e8c9955f27c0f0d7d20f5f4d6129410054b` |

#207 相对第一父仅新增阶段 16 的 Markdown 与 JSONL。列车托管用于候选对照，实际主线托管见下节。 [#209](https://github.com/yellowpeachxgp/day-in-school/pull/209) · [#207](https://github.com/yellowpeachxgp/day-in-school/pull/207) · [列车候选](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46294399717/attempts/1)

## 实际主线托管首轮

| 仓库 | 开始 UTC | 完成 UTC | 结论 |
|---|---|---|---|
| Android | 18:28:32 | 18:35:03 | `6cf7c994` 的 `main` push attempt 1，契约、架构、全量与双 Lint/APK 三作业全部成功。[Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46295428778/attempts/1) |
| Cloud | 17:08:44 | 17:09:38 | `faefc746` 的 `main` push attempt 1，唯一门禁作业成功。[Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46287935907/attempts/1) |

## 开发机首轮现场

| 门禁 | 开始 UTC | 相应退出码和耗时 | 原件 |
|---|---|---|---|
| Android `contracts` | 18:36:04 | 0 / 1 秒 | `campus://artifacts/cis-stage-18/6cf7c99427732a4276ec92346f570d863b271e3e/contracts/` |
| Cloud `contracts` | 18:36:04 | 0 / 2 秒 | `campus://artifacts/cis-stage-18/faefc74654daddaa033408b2871dd46141efabff/contracts/` |
| Android `secrets` | 18:36:54 | 0 / 7 秒 | `campus://artifacts/cis-stage-18/6cf7c99427732a4276ec92346f570d863b271e3e/secrets/` |
| Cloud `secrets` | 18:36:54 | 0 / 2 秒 | `campus://artifacts/cis-stage-18/faefc74654daddaa033408b2871dd46141efabff/secrets/` |
| Android `android-full` | 18:37:01 | 0 / 133 秒 | `campus://artifacts/cis-stage-18/6cf7c99427732a4276ec92346f570d863b271e3e/android-full/` |
| Cloud 严格 `cloud` | 18:36:56 | 0 / 55 秒 | `campus://artifacts/cis-stage-18/faefc74654daddaa033408b2871dd46141efabff/cloud/` |

两仓 `contracts` 内外层均退出 0。日志确认另一仓精确的实际 `main`，并在门禁前后回读。Cloud 权威与 Android 副本的 Git 契约树均为 `798ae98e6e77a3c1490eebc56dde7964bbef0059`。91 个文件的排序清单按 `contracts/` 前缀计算，摘要均为 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。

冻结 Android 工作树扫描 1,746 文件，Cloud 328 文件，均 0 发现、0 警告。门禁以 `umask 0002` 执行，归档用 `0077`。

### Android 首轮实跑、缓存、跳过

| 证据 | 实跑 | 缓存或无需重做 |
|---|---:|---:|
| Debug JUnit | 2 模块、25 项 | 28 模块、1,212 项缓存 |
| 纯 JVM JUnit | 19 模块、1,146 项 | 0 |
| 毕业 Roborazzi | 8 张一致 | 0 |
| 成绩 Roborazzi | 0 | 12 张一致来自缓存 |

JUnit 共 2,383 项，1,171 项实跑、1,212 项缓存。5 个 Android 模块为 `NO-SOURCE`。失败、错误、用例跳过均为 0。首遍 Gradle 3,307 项中 1,939 执行、1,368 缓存，第二遍 19 个纯 JVM 实际执行，62 个依赖任务已最新。Debug 和 Release 各 35 项 Lint 实际执行，双 APK 与架构护栏通过。Debug 与未签名 Release 的摘要见首轮 `apk-digests.txt`。

先保留原始回执及 Gradle 输出，再从归档目录复点 341 份 JUnit XML、Debug 和 Release 最终 Lint XML 各 35 份，以及 20 张毕业/成绩基线和 167 份 Roborazzi JSON。收集脚本的首轮计数行漏做累加，复点回执 `archive-recount.txt` 单列。原件确认齐全后才启动专项。

### Cloud 首轮严格回环与真实 PostgreSQL

实际 `npm test` 预加载回环 guard，`CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 强制真实库。原始 TAP 两块分别通过 442 项和 10 项契约测试，失败、取消、跳过、待办均为 0。0005–0011 七笔实库和八项容器清理测试均通过。新旧收据门禁前后各为 0。门禁结束后清理本次独占 `TMPDIR`，确认目录已移除，见 `temp-cleanup.receipt`。

## C11 生产入口与首轮断言

- `DegreeAppNavigationTest.gradesOpenPersistedDegreeAuditAndDiscardDepartedSession` 在 `:app:testDebugUnitTest` 实跑。生产 `MainActivity` 经学业、成绩进入毕业进度，两档独立磁盘库载入合成成绩和方案。甲档显示「个人规划参考」、缺口、入账与来源依据。人工认定、撤销让学分 5→7→5，变更历史与档案绑定。
- 切到乙档后重放甲档旧导入确认。乙档独立导入后为 0/11，甲档切回仍为 5/11。两边持久化检查各只保留有效方案和预期认定记录。生产 `AppGraph` 按当前档案数据库及会话代际保护读写。
- `DegreeAuditorTest` 45 项、`TrainingPlanImporterTest` 15 项、`DegreeViewModelTest` 6 项、`DegreeScreenTextTest` 2 项均为首轮实跑。其中 `overrideRequiresReason` 和 `traceCoversEveryCreditedCourse` 通过。完整毕业页和成绩页对照状态按上表区分。

## C11 同头无缓存专项

先存放首轮原件，再从相同冻结头运行 `cis-gate day-in-school acc/cis-stage-18 quick :app :feature:degree :feature:grades :core:degree :core:database`。18:40:56 UTC 开始，378 秒，门禁与进程退出 0。单工作线程、Gradle 构建缓存关闭、Roborazzi 比对启用。607 个 Gradle 任务全部实际执行，5 个模块共产出 60 份 JUnit XML、342 项通过，失败、错误与跳过均为 0。

| 验收点 | 同头专项结果 |
|---|---|
| 生产入口与档案隔离 | `DegreeAppNavigationTest` 1 项实跑通过。生产学业入口、两档磁盘库、5→7→5、旧确认零写均复验通过。 |
| Degree 输入、退出与依据 | `DegreeViewModelTest` 6 项、`DegreeScreenTextTest` 2 项、`VaultDegreeRepositoryTest` 12 项、`GatewayPlanAdapterTest` 1 项均实跑。人工理由、同毫秒撤销、持久化、来源和个人规划文案均有对应证据。 |
| 成绩导入和 Room | `AcademicEntityWriteWiringTest` 3 项、`UniversalDatabaseMigrationChainTest` 12 项、`UniversalDatabaseMigrationTest` 15 项实跑通过。包含成绩写入覆盖旧行及迁移链。 |
| 毕业页比对 | 8 张一致，覆盖加载、空态、错误、导入、人工认定、已就绪推导、未确认估算、未分类。 |
| 成绩页比对 | 12 张一致，覆盖内容、加载、空态、两类错误、登录、权限、离线、部分结果、过期、学期不符及不支持。 |

两组 Roborazzi 摘要的新增、变更、重录均为 0。专项原件 `campus://artifacts/cis-stage-18/6cf7c99427732a4276ec92346f570d863b271e3e/c11-quick/`，含 JUnit XML、基线和对照摘要。首轮缓存计数继续保留。

## 阶段结论与复核

C11 的生产毕业入口、合成导入、审计、档案隔离、来源展示、两组截图及迁移链在本阶段通过。两仓契约、冻结工作树扫描、实际主线首轮和开发机全量均通过。业务验证限定为合成夹具、回环与校园专用测试数据库，真机和真实校方流程未运行。交叉审阅待完成，本轮为 §12.8。
