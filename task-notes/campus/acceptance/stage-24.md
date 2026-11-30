# 阶段二十四独立联调验收

范围为 MASTER_PLAN §12.8 槽 10，列车 035 实合后的 C09、C27 收件箱数据范围、C15 正常列表与详情，以及 Android 标准门禁的 C19 合成输入。使用合成档案、原件和受控传输。

## 实际配对和双契约

| 仓库 | GitHub 与开发机实际 main | 源码 Git 树 |
|---|---|---|
| Android | `40a89ba742cd1a812908f3fc7c0f375f27ad4b19` | `d702ac68fb952bc402cea76dc2142211e5d78397` |
| Cloud | `045f778a63b255fffb69e4265653f3245e4aab90` | `eefc1b0dbd0d584967c26d6e110cc76fe00f65da` |

Android 依序实合 #180 `b4c3e6207837c88a1b7f1c1bc1f90c39e11443e6`、#226 `a95e9ffeb8f3263ad8122908f2ac7c6b1dfbcdb4`、#225 `40a89ba742cd1a812908f3fc7c0f375f27ad4b19`。逐笔回读双父，源码树与 035 候选的对应三笔相同。#225 追加阶段 22 报告和索引。 [实际合入回执](campus://artifacts/cis-stage-24.4eeh7qfeo4/pair/actual-merges.txt) · [候选逐笔源码树](campus://artifacts/cis-stage-24.4eeh7qfeo4/pair/tree-compare.txt)

两侧从实际 `main` 运行 `contracts`，Android 1 秒、Cloud 2 秒。门禁内外层全部退出 0，日志各自点名对端实际 SHA。Cloud 权威与 Android 镜像 91 文件逐字节相同，契约 Git 子树 `5c79b2254edc49804c5c986cd595f4d5edce27a7`。 [Android 契约](campus://artifacts/cis-stage-24.4eeh7qfeo4/android-main-contracts.log) · [Cloud 契约](campus://artifacts/cis-stage-24.4eeh7qfeo4/cloud-main-contracts.log)

## Cloud 同头复用

复用阶段 22 的严格 Cloud 首轮回环 guard，443 项测试、10 项契约检查、实库 PostgreSQL 0004–0011 八版均过，无失败和跳过。临时目录删除，PG 迁移容器残留 0。工作树 secrets 扫描 328 文件、零命中、零警告。Cloud 同一实际头托管 A1 verify 成功。 [严门禁原 TAP](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/gate.tap.log) · [清理](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/pg-residue.txt) · [扫描](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/secrets/gate.log) · [Cloud A1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46468616964/attempts/1)

## Android 实际开发机首轮

使用 `acc/cis-stage-24` 固定实际 SHA。校园 PAUSE、构建锁和内存限制由原门禁执行。测试和子进程 `umask 0002`，原件归档 `077`。标准 `android-full` 使用 `GRADLE_OPTS='-Dorg.gradle.daemon=false'`，两个 Gradle 调用各使用单次进程。外层及门禁内层退出 0，243 秒。

376 份 JUnit XML 共 2615 项，实跑 1361、缓存 1254，失败、错误和跳过均为 0。第一段 Gradle 执行 2097 个任务、缓存 1523 个；第二段 19 个纯 JVM 测试任务实跑、62 个 up-to-date。双 Lint、双 APK、截图及架构门禁通过。八份本车相关 Lint XML 均无 Error 或 Fatal。冻结 Android 的 `secrets` 退出 0，1867 文件零命中、零警告。 [首轮日志](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/gate.log) · [实跑与缓存清单](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/xml-summary.json) · [工作树扫描](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/secrets/gate.log)

035 候选 `2ac508423536c25477e37fd1105c0d997094504f` 的列车独立现场首轮退出 0，559 秒，2615 项均无失败、错误及跳过。候选完整 Git 树等于实际主线。将本轮 `FROM-CACHE` 的关键 XML 与候选原始 XML 逐套件比对用例集合，并核对候选对应 Gradle 测试任务实际执行。缺口为 0，业务范围采用本轮实跑或标注的同树候选原件。 [候选原始归档](campus://artifacts/train-cis-035/day-in-school/first/) · [候选执行模式](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/candidate-scope.json) · [逐套件比对](campus://artifacts/cis-stage-24.4eeh7qfeo4/pair/business-evidence.json)

## C09 正常分享、收件箱与确认更新

- 本轮 App `InboxShareColdStartTest` 实跑 14/14，覆盖正常分享冷启动、显式离线档案、重启去重、切档期间旧分享拒绝和普通收件箱预览。App `InboxScreenScreenshotTest` 三项实跑通过。 [分享入口](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.InboxShareColdStartTest.xml) · [收件箱截图 JUnit](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.InboxScreenScreenshotTest.xml)
- 摄取 8/8、确认 12/12、原件授权 2/2 和无具名 PDF 临时文件 2/2 在本轮为 `FROM-CACHE`，以 035 同树候选实跑原件核准。原时段定位已有课程条目，经确认更新同一事件，保留两个来源，未生成另一条改课。原件读取需精确分享授权，授权撤销时停止读取。 [摄取](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/xml/TEST-cn.edu.haut.campus.core.inbox.android.InboxIngestServiceTest.xml) · [确认](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/xml/TEST-cn.edu.haut.campus.core.inbox.android.InboxConfirmationTest.xml) · [原件授权](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/xml/TEST-cn.edu.haut.campus.feature.inbox.SharedContentAccessTest.xml) · [PDF 原件处理](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/xml/TEST-cn.edu.haut.campus.feature.inbox.ui.UnlinkedInboxPdfTest.xml) · [#180](https://github.com/yellowpeachxgp/day-in-school/pull/180)

## C27 收件箱按档擦除与读取隔离

App 14 项中对应路径实跑覆盖普通预览关闭、已获准的 Room 查询退出后推进擦除、旧 Collector 在持久 WIPING 期间条目表和候选表取行 SELECT 各 0、旧详情不回填、失败或取消后重启的关闭状态及另一档案仍可用。Room `InboxWipeTest` 1/1 与确认用例内的原件按档授权及擦除撤权，本轮为 `FROM-CACHE`，原始实跑取自同树候选。 [宿主擦除与读取](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.InboxShareColdStartTest.xml) · [Room 擦除](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/xml/TEST-cn.edu.haut.campus.core.database.InboxWipeTest.xml) · [PDF 原件撤权](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/xml/TEST-cn.edu.haut.campus.core.inbox.android.InboxConfirmationTest.xml)

## C15 正常列表、详情与原会期

`:feature:teamtime` 本轮 23 项为 `FROM-CACHE`。同树候选的 `TeamTimeConfirmedConflictTest` 实跑 1/1，`TeamTimeViewModelTest` 实跑 7/7。正常 TeamTime 页面经生产仓库读取列表和详情，合成 HTTP 传输覆盖两档案。组织者确认后，成员的新忙闲冲突只添加历史提示，详情显示原会期与检测时间。撤回、离组和切档后按当前档案显示。组织者的个人时间流端口仅写入原会期一次，事件类型为 `GROUP_MEETING`。Cloud 侧持久投影沿用同头 TAP。 [双档案与时间流](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/xml/TEST-cn.edu.haut.campus.feature.teamtime.TeamTimeConfirmedConflictTest.xml) · [ViewModel](campus://artifacts/cis-stage-24.4eeh7qfeo4/candidate/xml/TEST-cn.edu.haut.campus.feature.teamtime.TeamTimeViewModelTest.xml) · [Cloud 同头投影](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/c15/projection.tap-lines) · [#226](https://github.com/yellowpeachxgp/day-in-school/pull/226)

C19 在 Android 首轮前从 Cloud 实际 SHA 的归档启动合成 HTTPS，回执与发行者公钥映射均就绪。普通设置内容包用例本轮实跑 1/1、零跳过。受信版本下载验签写入，另一发行者停在详情。 [本轮 JUnit](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml) · [回环原件](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/c19/)

## 候选与异常首轮

- 035 候选托管首轮 46483946030 三项通过，现场首轮原件及对应的 C19 覆盖保留。 [候选 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46483946030/attempts/1) · [候选现场首轮](campus://artifacts/train-cis-035/day-in-school/first/)
- #180 历史头 `07f5ed921c6281a60cf42ba2d7b981bc64a127ff` 的 PR A1 在 App 26 项中有 3 项失败，归档仍保留分享切换超时与两项堆耗尽。旧头 `ab6855c57a9837ad8a6453f4155d2ad6795c7aac` 的 push A1 有一项提前恢复失败，同头 PR A1 通过。 [早期 PR 首败](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46297887778/attempts/1) · [旧 push 首败](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46445837438/attempts/1) · [同头 PR A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46445846441/attempts/1)
- #226 早期 `4e188a35501a64d37c0ee55d918ac4d1d4ee483a` 定向录图首轮的撤回文案断言失败保留。 [首败原件](campus://artifacts/cis-w4-07-conflict-notice/4e188a35501a64d37c0ee55d918ac4d1d4ee483a/quick-record-first/)

## Android 实际托管首轮

实际 `main` push A1 `46487402413` 的头为 `40a89ba742cd1a812908f3fc7c0f375f27ad4b19`。跨仓、架构及全量三项成功。Roborazzi、双 Lint、Debug 和未签名 Release APK 通过。 [实际 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46487402413/attempts/1) · [同轮质量与截图原件](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46487402413/artifacts/15412511304)

机读索引 `evidence/stage-24.jsonl` 共 24 条。待另一位交叉复核。
