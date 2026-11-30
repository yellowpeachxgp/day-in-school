# 阶段 S §14 第二独立验收

**结论为不通过。** 实际 OCI 第二发布者生命周期首轮退出 1，记录权限错误。R0-6 按逐项来源证据闭合，两仓原始全史退出均为 1。

- Android `1caffe1ff576a68f0f76fb118e4dc7931eed75d2`
- Cloud `f74fdbaeff7720de6c7648820b64f38942a9d630`
- 共用契约树 `6a71a3abfe6ec0e760ff8444903e55b3957115d2`，两仓各 91 文件。
- 独占 ref `acc/cis-final-2-1caffe1-f74fdba`。开跑前后回读 GitHub 与开发机双 main，均为冻结 SHA。
- 首验重型槽于北京时间 05:57:36 前释放。二验按 Cloud、Android 顺序串行执行，重型槽于 06:16:18 释放。
- [第一人报告](campus://artifacts/cis-final-s-first.5o3x1pfi3z/reports/7fb1c4348dd0874dbcb597f63362f370c76367a7/task-notes/campus/acceptance/1caffe1ff576a68f0f76fb118e4dc7931eed75d2-f74fdbaeff7720de6c7648820b64f38942a9d630/ACCEPTANCE.md)

## 七项独立复验

- Cloud 严格原 `cloud`，退出 0（57 秒），主 TAP 447/447、契约 TAP 10/10。八段真实 PG、回环守卫、零跳过、零 PG 容器及收据残留。 [原件](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/)
- Android 原 `quick` 一次无缓存，单 worker、单次进程，退出 0（494 秒）。132 份 XML 共 949/949，零失败与跳过，17 图一致。Room 链 13/13，C19 合成 HTTPS 1/1。 [原件](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/)
- R0-6 两仓可达提交与路径对象覆盖为 Android 2,092 与 7,514/7,514、Cloud 461 与 1,560/1,560。首验和独立原计数之差分别由 3 和 186 条增量证据解释。净新增全部有原件，旧 BYOK 延续交接。 [对照原件](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-6/) 两处 T4 后继上下文现已核闭。 [补充原件](campus://artifacts/cis-r06-final-t4-context.4h119zd_/)

## 逐项复核

对照 35 个 R0／能力条目和 I43 的 28 项。首验 240 条 JUnit 引用、106 条 TAP 引用和 165 个校园原件指针均能回到原件。条目的运行边界和复验方式见下表。

### R0 全量回归

| 编号 | 结论 | 方式 | 核查与原件 |
|---|---|---|---|
| R0-1 | 通过 | 逐项核对首验原件 | 清理和 android-full 均退出 0。首验 392 份 XML 共 2,753 项，零失败和跳过。原日志有 Debug／Release 双 Lint、双 APK 和工程护栏，保留比较图及参考图。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/gate.log) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/app/build/outputs/apk/debug/app-debug.apk) |
| R0-2 | 通过 | 独立实跑及原件对照 | 独立无缓存 Room 链 13/13。v4–v14 到 v15 含发布版 v6、旧库快照、中断事务回滚、两次重开，与首验迁移原件一致。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/outputs/core/database/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.database.UniversalDatabaseMigrationChainTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/database/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.database.UniversalDatabaseMigrationChainTest.xml) |
| R0-3 | 通过 | 独立实跑及原件对照 | 独立严格 Cloud 首轮 0，447/447 加契约 10/10，零跳过。TAP 271–278 对应真实 PG 0004–0011，含回滚与重复执行。PG 容器、当前和旧收据、PG 临时对象均为 0。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/evidence.jsonl) [原件 2](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/pg-cleanup.json) |
| R0-4 | 通过 | 独立核对及原件对照 | 两仓当前契约树相同，各 91 文件。首验两侧契约门禁内外层退出 0，独立 TAP 29、30 核 12 个保留操作的 501、统一错误包及零副作用。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/contracts/android/files.sha256) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/contracts/cloud/files.sha256) |
| R0-5 | 通过 | 独立核对及原件对照 | 冻结实际 main 的 push A1 均成功。独立同头回读 Android 46514737254、Cloud 46514550871。 [原件 1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46514737254/attempts/1) [原件 2](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46514550871/attempts/1) |
| R0-6 | 通过 | 独立实跑及原件对照 | 独立双仓全史原退出各 1。冻结净增 Android 76、Cloud 1 全部归类。两仓各 1 处 T4 后继已对照 #203/#47、阶段 17／19 和原始等字节行，合成注入及拦截结果保留。用户批准的四组 26 次及旧 BYOK 交接按原范围单列。 [T4 原件](campus://artifacts/cis-r06-final-t4-context.4h119zd_/) [分项原退出](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-6/t4-context-review.json) |
| R0-7 | 通过 | 逐项核对首验原件 | 首验实际课表／成绩／考试、四小组件截图、学校包签名、九协议和三阶段预约原件均能回读，Cloud 合成调度含无学校写许可和到账幂等。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/academic/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.academic.HautZfsoftParserTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |

### C01–C28 能力矩阵

| 编号 | 结论 | 方式 | 核查与原件 |
|---|---|---|---|
| C01 | 通过 | 逐项核对首验原件 | 课中节拍、不可调度的隐藏状态及换身份取消对应提醒 JUnit，设备通知外观留待用户。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/reminder/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.reminder.LiveCourseTickerTest.xml) |
| C02 | 通过 | 逐项核对首验原件 | 自然推进、手动学期锁定和空学期不投影旧考试对应 Room 类、页面用例和截图。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/database/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.database.TermContextRepositoryTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/ui-runtime/src/test/roborazzi/debug/cn.edu.haut.campus.core.uiruntime.FeatureUiRendererRoborazziTest.unknownNodeDegradesToErrorStateLight.png) |
| C03 | 通过 | 逐项核对首验原件 | 多日多节实践课、同步保留手动编辑、时段校验和提醒重排对应相关 Room、提醒与撤销用例。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/database/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.database.CourseManualAndPracticeAcceptanceTest.xml) |
| C04 | 通过 | 逐项核对首验原件 | 课程、考试、实践、停课调休与唯一事件标识、ICS 幂等用例已回读。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/timeline/build/test-results/test/TEST-cn.edu.haut.campus.core.timeline.DefaultTimelineServiceTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/timetable/src/test/roborazzi/debug/cn.edu.haut.campus.feature.timetable.TimetableScreenRoborazziTest.contentGolden.png) |
| C05 | 通过 | 逐项核对首验原件 | 四类写入、前后快照、撤销与档案隔离对应日志、撤销和 outbox 首轮 JUnit。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/vault/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.vault.RoomVaultJournalTest.xml) |
| C06 | 通过 | 逐项核对首验原件 | 中文查询、筛选、正文定位及有效结果路由对应搜索 JUnit 和相同测次截图。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/vault/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.vault.RoomSearchIndexTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/map/src/test/roborazzi/debug/cn.edu.haut.campus.feature.map.CampusMapScreenshotTest.searchEmpty.png) |
| C07 | 通过 | 独立实跑及原件对照 | 独立 VaultBackupServiceTest 17/17。备份清空恢复零差异，损坏、错口令、过高版本、身份不匹配及失败回滚零写入。加密和同步 JUnit 与 Cloud 112–118、127–130 证明链共核。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/junit-cases.jsonl) [原件 2](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) |
| C08 | 通过 | 逐项核对首验原件 | 四个模板、时间与阈值、暂停删除、同事件幂等、陈旧数据保护、试运行与运行记录有正式用例。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/automation/build/test-results/test/TEST-cn.edu.haut.campus.core.automation.DefaultAutomationEngineTest.xml) |
| C09 | 通过 | 逐项核对首验原件 | App 启动分享、证据原文、候选确认、更新不新增和缺日期处理由首轮 JUnit 及图片覆盖。独立 App 也覆盖分享及擦除边界。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.InboxShareColdStartTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/app/src/test/roborazzi/debug/cn.edu.haut.campus.InboxScreenScreenshotTest.editedReschedule.png) |
| C10 | 通过 | 独立实跑及原件对照 | 独立 core:ai 26/26、ai-android 29/29 及正式 Settings 用例。端侧加密、按档隔离、默认关闭、HTTPS、预览与单次同意、自动化拒绝、日志／诊断／备份隔离及取消清零。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/junit-cases.jsonl) [原件 2](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/roborazzi-output.jsonl) |
| C11 | 通过 | 逐项核对首验原件 | 培养方案与成绩、学分缺口、依据回溯、修正和规划参考对应 App 真实入口及 Degree 用例。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.DegreeAppNavigationTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/ui-runtime/src/test/roborazzi/debug/cn.edu.haut.campus.core.uiruntime.FeatureUiRendererRoborazziTest.unknownNodeDegradesToErrorStateLight.png) |
| C12 | 通过 | 逐项核对首验原件 | 课表入口的档案及学期草稿、冲突与多方案、无解原因和无提交链路对应原始 JUnit 与截图。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.CourseSandboxAppNavigationTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/selectionsandbox/src/test/roborazzi/debug/cn.edu.haut.campus.feature.selectionsandbox.CourseSandboxScreenRoborazziTest.contentGolden.png) |
| C13 | 通过 | 逐项核对首验原件 | 正常课资料问答、导入与 PDF 确认、引用来源、补充区分、单次出站和会话撤权有同头的知识模块与 App 原件。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.KnowledgeQaCompositionOwnerTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/knowledge/src/test/roborazzi/debug/cn.edu.haut.campus.feature.knowledge.KnowledgeQaScreenRoborazziTest.displaysLocalOriginalAndRequiresExplicitExtractionConfirmation.png) |
| C14 | 通过 | 逐项核对首验原件 | 邀请、过期与次数、权限角色、退出和错身份隔离对应同头 Cloud 实际 handler TAP。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/community/build/test-results/test/TEST-cn.edu.haut.campus.core.community.GroupMembershipPortTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| C15 | 通过 | 逐项核对首验原件 | 共享投影仅忙闲、共同空闲、投票和撤回，调课只提示及并发边界对应 Android 和 Cloud 原件。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/teamtime/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.teamtime.TeamTimeViewModelTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| C16 | 通过 | 逐项核对首验原件 | 宿舍协作的分账精度、历史、变更重确认及无真实支付由首轮合成账本用例与界面对照。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/dorm/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.dorm.DormLedgerSemanticsTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| C17 | 通过 | 逐项核对首验原件 | 设施筛选及报告、未知与过期、类型和信号可信状态由同轮 Cloud 与 Android 用例支持。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/facility/build/test-results/test/TEST-cn.edu.haut.campus.core.facility.FacilityCatalogProjectorTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| C18 | 通过 | 逐项核对首验原件 | 12 个保留操作统一 501 和零写入，Android 无可用入口、默认关闭，契约／迁移与运行态原件相符。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/community/build/test-results/test/TEST-cn.edu.haut.campus.core.community.CommunityContractParityTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| C19 | 通过 | 独立核对及原件对照 | 独立 C19 真正合成 HTTPS 1/1、零跳过、10 条 HTTP 事件。核签名、版本、过期、退役和另一发布者拒绝。贡献触发依批准的 #213 原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/c19/receipt.jsonl) [原件 2](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/c19/http-events.txt) |
| C20 | 通过 | 逐项核对首验原件 | 来源、清单、地图跳转、提醒、条件分支及失效状态对应首轮办事套件和截图。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/guide-android/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.guide.android.EmbeddedHautProcedurePackTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/procedures/src/test/roborazzi/debug/cn.edu.haut.campus.feature.procedures.ProceduresScreenRoborazziTest.awaitingBranch.png) |
| C21 | 通过 | 逐项核对首验原件 | 建档、材料、来源与时间、缺失信息、手动修正和提醒对应首轮用例及界面。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/guide-android/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.guide.android.EmbeddedHautOpportunityPackTest.xml) |
| C22 | 不通过 | 独立实跑及原件对照 | I43 28 项逐条核对，AC-11～24 安全项均有独立原件。AC-35 的实际 OCI 生命周期首轮失败，能力整体不通过。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/junit-cases.jsonl) |
| C23 | 通过 | 逐项核对首验原件 | 单楼教室、跨楼层及手动或扫码起点对应室内路线主入口与试点测试原件。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/campus-graph/build/test-results/test/TEST-cn.edu.haut.campus.core.campusgraph.PilotIndoorDatapackTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/map/src/test/roborazzi/debug/cn.edu.haut.campus.feature.map.CampusMapScreenshotTest.indoorLoading.png) |
| C24 | 通过 | 逐项核对首验原件 | 全天回放、双课表距离、跨楼次和通勤比较的实际 JUnit 与截图已核。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/map/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.map.replay.DayReplayEngineTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/map/src/test/roborazzi/debug/cn.edu.haut.campus.feature.map.DayReplayScreenshotTest.comparison.png) |
| C25 | 通过 | 逐项核对首验原件 | 首验 Android 冷场的依赖方向、文件行数及常规脚本原日志。独立 Android 在同校园约束下用单 worker、禁止缓存的原 quick 复验入口。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/gate.log) |
| C26 | 通过 | 逐项核对首验原件 | R0-7 回归与 W0-10 证据、已集成 W0-11 的绑定、世代、普通结束和作用域全局解绑链有同头双端原件。真机条目单列。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/academic/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.academic.HautZfsoftParserTest.xml) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| C27 | 通过 | 独立实跑及原件对照 | 独立核身份擦除各组件计数归零、同/异档互不干扰、拒绝过时结果、旧分享撤权、凭据／Cookie／AI Key 排除备份日志。Cloud 对应 E2EE 行和物理密文擦除、各侧合成原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/junit-cases.jsonl) [原件 2](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) |
| C28 | 通过 | 独立核对及原件对照 | 双向实际路由／权威 OpenAPI 比对的 TAP 58–61、70，182 活动路由、12 保留，Moments 13；两份契约、错误码、幂等、授权与示例随原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/contracts/) |

### I43 全 28 项

| 编号 | 结论 | 方式 | 核查与原件 |
|---|---|---|---|
| AC-01 | 通过 | 逐项核对首验原件 | 两个签名参考样例和 CLI init 生成物过 Schema，逐项缺必填字段反例被拒。独立 Cloud TAP 236、238。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/i43/bare/results.json) |
| AC-02 | 通过 | 逐项核对首验原件 | 按用户批准的三入口，74 夹具逐件同判同码。Android JUnit、Cloud TAP 229–230 和正式入口原件齐。裸 Schema 的六项差异仍单列。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/school-packages/build/test-results/test/TEST-cn.edu.haut.campus.core.packages.v2.ExtensionManifestV2RuntimeConformanceTest.xml) |
| AC-03 | 通过 | 逐项核对首验原件 | SDK 和 Android 六槽与 `host-api` 权威矩阵逐项一致，首轮及独立 Cloud TAP 233。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/school-packages/build/test-results/test/TEST-cn.edu.haut.campus.core.packages.v2.ExtensionManifestV2RuntimeConformanceTest.xml) |
| AC-04 | 通过 | 逐项核对首验原件 | 全新 app 加载两个签名参考插件，缺公钥的 features 错误可见。原始及独立 TAP 226–228。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| AC-05 | 通过 | 逐项核对首验原件 | 指南 CLI、权限、槽位和边界逐项与契约及运行代码互验，独立 TAP 237。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| AC-11 | 通过 | 独立安全用例和双端首验原件 | 升级新增权限不自动授予，保持旧版本与既有授权至显式确认。独立 TAP 239，加首验 Android 原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-12 | 通过 | 独立安全用例和双端首验原件 | 显式回滚收缩到旧版本权限。独立 TAP 239，并复核 Android 权限及回滚断言。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-13 | 通过 | 独立安全用例和双端首验原件 | 撤销单项权限即时拒绝网络命令，独立 TAP 245 与 Android 命令门禁原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-14 | 通过 | 独立安全用例和双端首验原件 | 跨用户和学校隔离要求由 Cloud 独立 TAP 247 与 Android 隔离用例对照。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-15 | 通过 | 独立安全用例和双端首验原件 | 新 app 实例回读安装、权限、签名固定。独立 TAP 248 及 Android 对照原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-16 | 通过 | 独立安全用例和双端首验原件 | Broker 不存私钥，生产拒未知发布者及混淆公钥。独立 TAP 251、252、253 和 Android 验签原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-17 | 通过 | 独立安全用例和双端首验原件 | 未知命令拒绝、payload 不回显、非授权 origin 拒绝。独立 TAP 259 和 Android 指令守卫。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-18 | 通过 | 独立安全用例和双端首验原件 | 失败阈值停用、审计、kill switch 与其他插件隔离。独立 TAP 261 及 Android 运行时原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-19 | 通过 | 独立安全用例和双端首验原件 | 卸载授权／存储／缓存归零，写审计，重装不读旧分区。独立 TAP 262 及 Android 擦除原件。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-20 | 通过 | 独立安全用例和双端首验原件 | 独立 App 和 Settings 两个安装入口守卫，加 core:school-packages 的唯一写入路径护栏均实跑。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/junit-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-21 | 通过 | 独立安全用例和双端首验原件 | 独立原始 JUnit 的 ac21Rejects… 用例验证改清单、改产物、未知发布者、ZIP 越界、非 HTTPS 和超出 host API 不写入。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/junit-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-22 | 通过 | 独立安全用例和双端首验原件 | 独立 JUnit ac22MidWriteFailure… 实跑，旧版本保持可用，分片和写入无半成品。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/junit-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-23 | 通过 | 独立安全用例和双端首验原件 | 独立 Room 擦除插件安装、授权、存储与缓存归零，ExtensionPluginWipeTest 原始 XML。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/android-quick/junit-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) |
| AC-24 | 通过 | 独立安全用例和双端首验原件 | CLI 私钥留在 keyring，`.gitignore` 和越界签名路径拒绝，独立 TAP 263。 [原件 1](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-3/tap-cases.jsonl) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| AC-31 | 通过 | 逐项核对首验原件 | 节点矩阵的浅色、深色、200% 截图及未知节点错误态，核首次 JUnit 和图。真机字体与交互另列。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/ui-runtime/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.uiruntime.ExtensionUiGoldenCoverageTest.xml) |
| AC-32 | 通过 | 逐项核对首验原件 | 六槽位各有有插件、无插件、停用、错误的原始截图和守卫。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/ui-runtime/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.uiruntime.ExtensionSlotHostRoborazziTest.xml) |
| AC-33 | 通过 | 逐项核对首验原件 | 正常 Settings 签名安装、查看发布者、权限差异、撤权、停用、回滚和卸载；独立设置用例与首轮图可核。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.plugin.PluginManagementImportTest.xml) |
| AC-34 | 通过 | 逐项核对首验原件 | 批准的模拟示例在两端实际加载、渲染和判定命令，真实完成确认升级、回滚、卸载；URL 只作合成判定，独立 TAP 264。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/ui-runtime/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.uiruntime.W605PluginEndToEndTest.xml) |
| AC-35 | 不通过 | 逐项核对首验原件 | 复算实际冷 APK A/B 与 OCI A/B 整件 SHA-256 分别相同。构建退出为 0，实际 OCI 第二发布者生命周期首轮退出 1，有 EACCES。单独诊断退出 0，保留首轮不通过。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/ac35/android/A.apk) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/ac35/android/B.apk) |
| AC-36 | 通过 | 逐项核对首验原件 | 两端故障、跨身份、签名替换、升级回滚及存储反例按拒绝或降级，补核运行时独立 TAP 267。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/ui-runtime/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.uiruntime.W605PluginEndToEndTest.xml) |
| AC-41 | 通过 | 逐项核对首验原件 | 三种模板离线模拟及六槽输出，错误夹具非零。独立 TAP 203–205。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) |
| AC-42 | 通过 | 逐项核对首验原件 | CLI pack 生成的签名 ZIP 通过 Android 与 Cloud 的现有实际安装链。独立 TAP 210 与 Android 包安装 JUnit。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/test-index.json) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/raw/core/school-packages/build/test-results/test/TEST-cn.edu.haut.campus.core.packages.v2.ExtensionPackZipVerificationTest.xml) |
| AC-43 | 通过 | 逐项核对首验原件 | 新空目录从 keygen 到 verify 的八命令首轮 0，独立 TAP 213 和逐步日志相符。 [原件 1](campus://artifacts/cis-final-s-first.5o3x1pfi3z/cloud/gate.tap.log) [原件 2](campus://artifacts/cis-final-s-first.5o3x1pfi3z/i43/tutorial/steps.summary) |

## AC-35 冷构建整件校验

- Android A/B APK 各 168,630,830 字节，独立复算均为 `dd8ee72544d626a472e3bb654e50f6ff34f888965a213ec8a3c30bf631e10768`。
- Cloud A/B OCI 各 62,149,632 字节，独立复算均为 `5f43433a0eca9eed07cc332d08ed4714a58c7b46a3740d7a5d4a840d353d8d54`。OCI manifest 对照相同。
- 首轮实际 OCI 生命周期退出 1，日志含 EACCES。权限调整后的同镜像诊断退出 0，单独归档。 [首轮和诊断](campus://artifacts/cis-final-s-first.5o3x1pfi3z/ac35/cloud/)

## DEVICE_TESTED 待用户

- 设备通知外观、TalkBack、200% 字号实际渲染与厂商 ROM 后台限制留待用户实测。

本报告只归档在校园开发机。阶段 N 未启动。逐项原件见同目录 JSONL。
