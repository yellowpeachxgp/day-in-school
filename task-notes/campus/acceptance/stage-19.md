# 阶段十九独立联调验收

2026-11-30（Asia/Shanghai），阶段 S 槽 10。范围是 §12.8 列车 029 合入后的独立联调。现场回执时间使用 UTC。机读证据见 [stage-19.jsonl](evidence/stage-19.jsonl)。

## 实际冻结对和合并父链

- Android `4d673bf32409f67986d3f1214d8812e0b0111569`，源码树 `82932856703a614b2575ed8c02cdd511a44ee9e0`。
- Cloud `faefc74654daddaa033408b2871dd46141efabff`，源码树 `2f1aed087bcd5202daee132c685bb7ccd923b00d`。

两仓 GitHub 与开发机实际 `main` 相同，开发机 `acc/cis-stage-19` 以该对冻结。Android 三笔逐一核对首父链、第二父与列车源码树。

| PR 与实际合并 | 第一父 | 第二父 | 源码树 | 列车对应提交 |
|---|---|---|---|---|
| [#179](https://github.com/yellowpeachxgp/day-in-school/pull/179) `da2cd8b622ac2994a16aa309b09ee7bb363c8a62` | `6cf7c99427732a4276ec92346f570d863b271e3e` | `e53aa4433a0167ee5ff00494540136b8d26b16c4` | `f6685a496f9a01c0a337dde070a306828d024b3d` | `a8683fa295fb0e335c4dc5fe43c34ad1b92a0e5c` |
| [#210](https://github.com/yellowpeachxgp/day-in-school/pull/210) `05d5ade35bede44549d47d4130d6f1840213129f` | `da2cd8b622ac2994a16aa309b09ee7bb363c8a62` | `358977efc12ff169501fde14bd6a43341caaa40b` | `c09f7f0d6befc122ae7fd69873ceee595e0ab9a7` | `3df361c51f14bb5b517e3c9c9460fcb666b7ee7e` |
| [#211](https://github.com/yellowpeachxgp/day-in-school/pull/211) `4d673bf32409f67986d3f1214d8812e0b0111569` | `05d5ade35bede44549d47d4130d6f1840213129f` | `4772994c08176c8a74fcc8d69fd5e2ae9410c5fa` | `82932856703a614b2575ed8c02cdd511a44ee9e0` | `39bed2aa189419dc08d92d2b762fe326a90c68aa` |

#179 合入 W1-03b，#210 仅更新决策和任务板，#211 仅新增阶段 17 报告与证据。列车候选 `39bed2aa189419dc08d92d2b762fe326a90c68aa` 的三个作业首轮通过，附列车来源对照。 [列车首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46298607198/attempts/1)

## 托管首轮和旧来源作业

Android `4d673bf32409f67986d3f1214d8812e0b0111569` 的 `main` push attempt 1 于 19:38:57 UTC 成功，契约、架构、整仓与 APK 三个作业均成功。 [Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46300564689/attempts/1) · [全量作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46300564689/job/141464265764)

Cloud `faefc74654daddaa033408b2871dd46141efabff` 的 `main` push 首轮成功，作业 `141424740459` 成功。 [Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46287935907/attempts/1)

以下是旧头的两次公开 URL 检查。每组第 5 步的首次失败和同 SHA 第二轮成功均保留。

| 精确头 | 首轮失败 | 同头复跑 |
|---|---|---|
| `e528d941a64237ec3478338f4c856763f8aa7f29` | [46264547296 首败](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46264547296/attempts/1) · [作业 141351510684](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46264547296/job/141351510684) | [同头第二轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46264547296/attempts/2) · [作业 141352632329](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46264547296/job/141352632329) |
| `e53aa4433a0167ee5ff00494540136b8d26b16c4` | [46289685981 首败](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46289685981/attempts/1) · [作业 141430278815](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46289685981/job/141430278815) | [同头第二轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46289685981/attempts/2) · [作业 141436177117](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46289685981/job/141436177117) |

## 开发机整仓首轮

| 门禁 | 起始 UTC | 进程退出 / 耗时 | 原件 |
|---|---|---|---|
| Android `contracts` | 19:28:31 | 0 / 2 秒 | `campus://artifacts/cis-stage-19/4d673bf32409f67986d3f1214d8812e0b0111569/contracts/` |
| Cloud `contracts` | 19:28:31 | 0 / 2 秒 | `campus://artifacts/cis-stage-19/faefc74654daddaa033408b2871dd46141efabff/contracts/` |
| Android `secrets` | 19:28:33 | 0 / 9 秒 | `campus://artifacts/cis-stage-19/4d673bf32409f67986d3f1214d8812e0b0111569/secrets/` |
| Cloud `secrets` | 19:28:33 | 0 / 3 秒 | `campus://artifacts/cis-stage-19/faefc74654daddaa033408b2871dd46141efabff/secrets/` |
| Android `android-full` | 19:28:42 | 0 / 144 秒 | `campus://artifacts/cis-stage-19/4d673bf32409f67986d3f1214d8812e0b0111569/android-full/` |
| Cloud 严格 `cloud` | 19:28:36 | 0 / 60 秒 | `campus://artifacts/cis-stage-19/faefc74654daddaa033408b2871dd46141efabff/cloud/` |

两仓 `contracts` 内层回执、进程均退出 0，日志中的对端实际 `main` SHA 与前后回读一致。契约 Git 树 `798ae98e6e77a3c1490eebc56dde7964bbef0059`，91 个文件使用 `contracts/` 前缀的排序清单摘要均为 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。Android 工作树扫描 1,774 文件，Cloud 328，均 0 发现、0 警告。现场进程使用 `umask 0002`，受限归档使用 `0077`。

### Android 首轮实跑和缓存

| 证据 | 实跑 | 缓存或无需重做 |
|---|---:|---:|
| Debug JUnit | 0 | 31 模块、1,319 项缓存 |
| 纯 JVM JUnit | 19 模块、1,146 项 | 0 |
| Debug / Release Lint | 各 36 个任务 | 0 |
| 搜索 / 办事对照图 | 0 | 14 + 4 张来自缓存，核对摘要一致 |

共 2,465 项 JUnit，5 个 Debug 模块无测试源码，失败、错误与用例跳过均为 0。首遍 Gradle 3,404 项，1,959 执行、1,445 缓存。纯 JVM 第二遍的 19 个测试任务实际执行，另 62 个依赖任务已最新。双 APK 和架构护栏通过。348 份原始 JUnit XML、双变体各 36 份最终 Lint XML、182 份 Roborazzi JSON 和所需基线先归档，再启动关键样本专项。

### Cloud 严格回环与 PostgreSQL

实际 `npm test` 预加载回环 guard，并设置 `CIS_REQUIRE_POSTGRES_MIGRATIONS=1`。原始两块 TAP 分别有 442 项和 10 项通过，失败、取消、跳过、待办为 0。0005–0011 七笔真实数据库迁移和 8 项容器清理测试通过。新旧收据前后各 0，本轮专用 `TMPDIR` 已移除，留 `temp-cleanup.receipt`。

## R0-6 当前扫描与历史预检

#210 记录的用户批准四组 26 次继续单列为历史风险。批准只对应原处置范围。本轮 Android 以冻结工具和已审阅证据预检新祖先，原始退出 1。1,800 个可达提交，6,501/6,501 个路径对象，534/534 条证据匹配。匿名公开拓扑 4 组 10 次，拓扑待复核 1 组 1 次，待复核 6 组 15 次。归档仅含计数和状态，原始退出保留。回执 `campus://artifacts/cis-stage-19/4d673bf32409f67986d3f1214d8812e0b0111569/history-preflight/day-in-school.receipt.json`。同工具和证据集合预检列车前 `6cf7c99427732a4276ec92346f570d863b271e3e`，原始退出 1。1,756 个可达提交，6,319/6,319 个路径对象，534/534 条证据匹配。匿名「待复核」从 2 组 2 次到 6 组 15 次，公开拓扑与拓扑待复核计数保持。对照回执 `campus://artifacts/cis-stage-19/4d673bf32409f67986d3f1214d8812e0b0111569/history-baseline-compare/day-in-school.receipt.json`。

Cloud 冻结 SHA 的历史预检沿用阶段 17 的同 SHA 记录，其原始退出 1。正式双人扫描及新增匿名分类复核仍待完成。 [#210 授权记录](https://github.com/yellowpeachxgp/day-in-school/pull/210)

## C05 和 C06 同头无缓存现场

归档首轮后，在同一 Android SHA 上运行 `cis-gate day-in-school acc/cis-stage-19 quick :core:database :core:vault :core:knowledge :core:automation-android :feature:timetable :feature:search :feature:procedures :app`。19:31:53 UTC 开始，449 秒，内外层均退出 0。单工作线程、构建缓存关闭并启用 Roborazzi 比对。8 模块实际执行，701 个 Gradle 任务全部执行，98 份 JUnit XML 共 600 项通过。失败、错误、跳过与缓存均为 0。原件 `campus://artifacts/cis-stage-19/4d673bf32409f67986d3f1214d8812e0b0111569/c05-c06-quick/`。

### C05 变更历史、撤销与所有权

| 写入途径或场景 | 现场证据 |
|---|---|
| 同步 | `VaultBackupSyncStoreTest` 4 项通过。同步写入本地化到当前 Profile，Room 历史记录 `SYNC` 与实体引用。 |
| 用户 | `RoomVaultJournalTest` 19 项通过。创建、编辑、删除保留前后快照，恢复原值并标记原历史，写入失败整体回滚。 |
| 恢复 | `VaultBackupServiceTest` 17 项通过。合成导出、擦除和恢复保留 `RESTORE` 审计，注入中断后无恢复历史和部分写入。 |
| 自动化 | 首轮 `BuiltinAutomationRuntimeTest` 9 项实跑，执行器向注入存储传递 `AUTOMATION`。专项 `AutomationOutboxProcessorTest` 5 项实跑，验证自动化事件确认与避免反馈。生产 `AutomationRuntime` 将当前档案的 `RoomPersonalEventStore` 接到执行器，Room 写入回归实跑。两档案实际触发自动化并落库的整链未运行。 |
| 撤销、重排和旧表单 | `PracticalCourseJournalUndoTest` 10 项和 `TimetableWriteFailureUiTest` 2 项实跑。覆盖撤销先提交、重排先提交、旧提交拒绝、同键新数据、无归属旧待排和跨档案/学期/规则的占用拒绝。失败分支保持零部分写入。 |

`GlobalSearchViewModelTest` 与组件测试核对历史确认边界。未知或另一 Profile 的条目被拒，上一抽屉迟到的撤销回调及旧确认不会污染当前抽屉。两套 Room 迁移回归分别实际通过 12 和 15 项，保留数据库模块原始 XML。

### C06 中文搜索、生产入口与正文定位

- `RoomSearchIndexTest` 21 项和 `GlobalSearchViewModelTest` 22 项实际执行。中文别名、单字、混合字段、类型、学期、有效时间、两档案隔离、500 条以上翻页和旧输入失效均覆盖。搜索返回后复用原筛选。
- `GlobalSearchScreenTest` 4 项、`GlobalSearchSessionScopeTest` 3 项、`VaultCourseMaterialReaderTest` 3 项和 `VaultKnowledgeRepositoryEdgeTest` 26 项实际通过。有效正文页只读对应档案和页，元数据打开原资料，缺页码保留真实摘要和父资料历史。旧代际回调和跨档案正文访问拒绝。
- `MainActivity` 的个人页全局搜索入口、课表/学业/今天页面级回调和返回状态已经核对。组件语义与应用内资料阅读有测试证据。整机真实点击、课程行级高亮与外部 URI 未运行。
- 搜索 14 张和办事 4 张均实际比对一致，新增、变更、重录均为 0。各模块的基线与 Roborazzi 原始比较 JSON 单独留存。

### C11 学业入口回归

`DegreeAppNavigationTest.gradesOpenPersistedDegreeAuditAndDiscardDepartedSession` 在 `:app:testDebugUnitTest` 无缓存实跑通过，测试 blob `7d42c11c9d462ccd189d38151238aabeae708091` 与 #209 合入后相同。生产入口的两档磁盘库、学分 5→7→5 与旧确认零写复验通过。首轮整仓该测试为缓存。

## 阶段结论与交叉复核

C05 同步、用户、恢复、撤销及归属有合成实库证据，自动化以执行器、Room 接线和组件回归为当前证据。C06 中文与筛选、正文定位、隔离和生产接线通过本轮对应证据。C11 的入口回归、Room、两仓常规门禁和实际主线托管首轮通过。历史预检待复核，整机点击、外部 URI 和自动化双档案整链仍待验证。证据范围为 §12.8，报告待另位交叉复核。
