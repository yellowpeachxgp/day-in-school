# 阶段 31 实际主线联调验收（阶段 N Wave 1 全部 9 卡合入后，§12.8）

阶段 30 文档 PR（[#252](https://github.com/yellowpeachxgp/day-in-school/pull/252)，合并 SHA `f833cba9`）与阶段 N Wave 1 全部 9 张 UI 卡片（`N-04b` `#251`、`N-05` `#253`、`N-02e` `#254`、`N-02a1` `#255`、`N-02c` `#256`、`N-02a2` `#257`、`N-02s` `#258`、`N-02d` `#260`、`N-04a` `#259`）均以 D8 双父 merge commit 合入 Android `main`（冻结 SHA `bd01f8bb`）后，按零容错纪律执行本轮独立主线联调验收。

**总判定：`<devbox>` 冻结基线（`bd01f8bb` / `cdd1b50a`）全部指定主线联调门禁（`android-full` / `contracts` / `secrets` / `cis-c19` / 单 worker 无缓存 22 模块单测 + 21 模块 Roborazzi / Wave 1 联合 `ui-token-check`）与 Wave 1 全部 9 卡交付核验通过；单列两项事实边界：**
1. **GitHub 托管 push CI 并发取消留证（D11 / 零容错单列）**：Android `bd01f8bb` 托管 push Attempt 1（[`46764783006`](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46764783006)）中「架构护栏（依赖方向与文件行数）」与「核对 Cloud 实际 handler 报价与错误契约」均已 `success`，但「全模块单元测试、Lint 与 APK 构建」因 2026-12-01T23:04Z–23:05Z 后续 `main` 推进触发 GitHub Actions `concurrency.cancel-in-progress` 而被取消（`cancelled`，非代码缺陷）。按零容错纪律不计入托管首轮通过，留档备查；本轮所有完整单测、Lint、Roborazzi 与双 APK 均已在 `<devbox>` 精确冻结 SHA `bd01f8bb` 上一次性实测通过，阶段 N 终验冻结 SHA 须满足双仓托管 Attempt 1 全绿。
2. **真机与公开操作边界**：桌面小组件拖拽缩放/真机 200% 字号、性能 Macrobenchmark（`<devbox>` 无 `kvm` 组，`AUTO-053`）、已登录真校账号预约全链、实况通知外观与厂商保活、TalkBack 真机手势、`#6` 双指缩放、`#10` 真实 GPS、`#18` 桌面图标切换均列为 `DEVICE_TESTED 待用户`（不计入通过）；D13 36 条 OPEN issue 回复草稿待用户确认，未执行任何公开写操作。

## 1. 冻结实际主线、D8 合入链与边界护栏

开跑前与实跑收尾后均在两仓 `_seed` 与 `<devbox>` 工作区回读冻结 SHA（`HEAD_AFTER=bd01f8bb36ac11ce137f95adf69b56aff2ddc677`、`STATUS_AFTER=0`），全程未追更主线；收尾核验 `<devbox>` 残留 `cis-*` 容器 `0`、卷 `0`、`cloud-loopback.mjs` 进程 `0`。

| 仓库 | 冻结 `main`（40 位 SHA） | 源码树（`HEAD^{tree}`） | 契约树（`HEAD:contracts`） | 托管 push Attempt 1 |
|---|---|---|---|---|
| Android (`day-in-school`) | `bd01f8bb36ac11ce137f95adf69b56aff2ddc677` | `6c84012a4f23c2d52e35806be794f4e3d19ac46b` | `c19622a6e25523941948ec102620dc3b1598300c`（91 文件） | [`46764783006`](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46764783006) 护栏与契约两项 `success`，构建作业因后续 `main` 推进被并发组 `cancelled`（单列留证） |
| Cloud (`cloud-in-school`) | `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138` | `fb71ed2d69aa0e07fd7f0f0ae9d4d67690e3ceaf` | `c19622a6e25523941948ec102620dc3b1598300c`（91 文件） | [`46686167833`](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46686167833/attempts/1) 通过 |

自 stage-30 冻结基线 `8614be31` 至 `bd01f8bb` 共 10 笔合入（`#252` + Wave 1 全部 9 卡），经 `git log --first-parent --format="%H | %P | %s"` 逐笔核验均为严格双父 merge commit（符合 D8）；Wave 1 9 卡累计变更 `398 files changed, 46348 insertions(+), 21628 deletions(-)`：

| 顺序 | PR | 对应卡 / 主题 | 结果 SHA（2nd Parent） | 实际合并 SHA（40 位） | 变更规模（文件 / 增删 / 触碰 PNG） |
|---:|---|---|---|---|---|
| 前置 | `#252` | `stage-30` 波次 0 合入后联调报告与任务板 | `2c890150` | `f833cba975ec25bc48c3e8340d2b4531a352bd08` | 文档 2 文件 |
| W1-1 | `#251` | `N-04b` 导入器拆入 `ui/`、Token 化与三套截图基线 | `79d1dc84` | `54106af442da30115d6a19280120f76d4fd8cdd9` | 27 files (+3,192 / -1,052), 15 PNG |
| W1-2 | `#253` | `N-05` 自动化规则编辑器、模板库与 `UCR-001` 试运行面板 | `328c9fc8` | `30554d7f2235afc3b60b13a30b9f90b2c4f5fa71` | 32 files (+4,571 / -544), 18 PNG |
| W1-3 | `#254` | `N-02e` 设置二级页全集、`UCR-003` 与 `ParcelHubScreen` 拆分 | `08af8c05` | `5c9ef2eb6439ab56934a8cfc42f5a15ed6b322e9` | 53 files (+7,696 / -4,127), 25 PNG |
| W1-4 | `#255` | `N-02a1` 今日与课表主视图 Token 化、动效与无障碍基线 | `e5a8091f` | `78ac93ae7e345b802108dd156cc43838beb23bc0` | 62 files (+3,967 / -1,687), 38 PNG |
| W1-5 | `#256` | `N-02c` 设置校园生活服务 5 页与选座工作台拆分 | `9fa1a738` | `463e0a8044adf232027a47a5927ceb9bdaab8e66` | 42 files (+7,250 / -4,314), 18 PNG |
| W1-6 | `#257` | `N-02a2` 学业主页与校园地图户外主视图及大文件拆分 | `aa9d9b59` | `7979d961243a20d7ba035b9fba370170f8007e9f` | 81 files (+5,990 / -3,236), 52 PNG |
| W1-7 | `#258` | `N-02s` 设置根壳与我的主页 Token 化与无障碍基线 | `ca92ffc5` | `43a12f365a2f76c4747088453147db7222279086` | 22 files (+3,668 / -1,703), 12 PNG |
| W1-8 | `#260` | `N-02d` 设置校园社区集市与互助动态 UI 统一（守 D2） | `165f4c27` | `2b4cd19a7f860de0e8079cedd8e2d39a91f93f03` | 26 files (+5,608 / -3,965), 12 PNG |
| W1-9 | `#259` | `N-04a` 全局搜索、历史抽屉与加密备份恢复向导（含 `UCR-003`） | `6f8bf4b5` | `bd01f8bb36ac11ce137f95adf69b56aff2ddc677` | 53 files (+4,406 / -1,000), 34 PNG |

**跨界零触碰护栏实证（`git diff --name-only 8614be31 bd01f8bb`）**：
- `contracts/`、`core/database/`（含 `HautDatabase.kt` 与 `schemas/**`）、`core/designsystem/`、`app/`、`tools/file-line-gate/baseline.txt`：**0 触碰**；
- Wave 2 独占边界（`#22` 双弹窗 `PeriodScheduleSchemeEditorDialog.kt` / `PracticeCourseScheduleMatrixDialog.kt`、`feature/map/**/ui/indoor/`、`feature/map/**/replay/ui/`）：**0 触碰**；
- 12 个 Wave 1 独占字符串资源文件（`strings_automation.xml`、`strings_grades.xml`、`strings_importer.xml`、`strings_map_outdoor.xml`、`strings_search.xml`、`strings_settings_backup.xml`、`strings_settings_campus.xml`、`strings_settings_community.xml`、`strings_settings_root.xml`、`strings_settings_secondary.xml`、`strings_timetable_main.xml`、`strings_today.xml`）按卡隔离、零冲突。

## 2. `<devbox>` 现场门禁与无缓存实跑汇总

全部重型构建、测试、Lint、Roborazzi、契约、秘密扫描与 Node 22 静态检查均在 `<devbox>` 上执行（加载 `$CIS_DEVBOX` / `$CIS_CAMPUS_ROOT`，本机零执行）。

| 科目 | 实际命令（`<devbox>`） | 退出码 | 耗时 | 关键结果 | 日志 / 证据路径 |
|---|---|---:|---:|---|---|
| Android `android-full` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school main android-full` | `0` | 225s | 57 模块全覆盖（19 纯 JVM 二段无缓存实跑 + 34 Android 命中缓存回放 + 4 小组件 `NO-SOURCE`；`3658 actionable tasks: 2113 executed, 1545 from cache`）；430 份 JUnit XML 合计 **3,114 项 / 0 失败 / 0 错误 / 1 跳过**（较 stage-30 2,881 项净增 **+233 项**；唯一跳过为 `ContentPackSettingsLoopbackTest` 缺 C19 回环，下方已补齐 1/1）；38/38 `lintDebug`（0 Fatal/Error、226 Warning）与 38/38 `lintRelease`（0 Fatal/Error、206 Warning）全实跑；Debug+Release 双 APK 实建；21/21 `verifyRoborazziDebug`；`dep-check` PASSED（57 模块 / 237 边 / 0 违规 / 0 警告）；`file-line-gate` PASSED（1,614 文件 / **FAILED 0 / WARNING 0** / INFO 12，较 stage-30 WARNING 2 清零） | `<campus-root>/logs/day-in-school/main/bd01f8bb36ac11ce137f95adf69b56aff2ddc677-android-full.log` |
| Android 无缓存单 worker 实跑（Wave 1 + 迁移链 + 全仓 21 模块 Roborazzi） | `GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1' "$CIS_CAMPUS_ROOT/bin/cis-gradle" --no-daemon --max-workers=1 --no-build-cache` 实跑 `:core:database` + Wave 1 全部 8 模块 `:testDebugUnitTest` + 全仓 `verifyRoborazziDebug --rerun` | `0` | 818s | 消除 `android-full` 缓存回放：`997 actionable tasks: 789 executed, 208 up-to-date`（`CIS_GRADLE_MEMORY_PEAK_BYTES=4120940544` ≈ 3.84 GiB）；**全部 22 个 Android 模块 `:testDebugUnitTest` + 全部 21/21 `verifyRoborazziDebug` 100% EXECUTED 零缓存通过**（224 份 XML 合计 1,446 项 / 0 失败 / 0 错误 / 1 跳过）；34 个 Roborazzi/截图类 **394 项用例**校验全部 **393 张黄金图**（较 stage-30 241 张净增 **+152 张**）零差异；`V02023UpgradeToV15MigrationTest` **10/0/0/0**（9.037s）、`UniversalDatabaseMigrationChainTest` **13/0/0/0**、`UniversalDatabaseMigrationTest` **15/0/0/0**、`ExportedRoomSchemaConsistencyTest` **1/0/0/0** 全无缓存通过 | `<campus-root>/logs/day-in-school/main/bd01f8bb36ac11ce137f95adf69b56aff2ddc677-stage31-live-singleworker.log` |
| C19 设置入口合成 HTTPS 回环 | `CIS_CAMPUS_ROOT="$CIS_CAMPUS_ROOT" python3 <build>/tools/devbox/cis-c19 main bd01f8bb36ac11ce137f95adf69b56aff2ddc677 cdd1b50a03d19cd93a4ee88cdab3d82eb996d138 quick` | `0` | ~130s | 补齐上述唯一跳过：单 worker 实跑 `ContentPackSettingsLoopbackTest` **1/1 通过 / 0 失败 / 0 错误 / 0 跳过**；TLS 探针 `VALID=0` / `WRONG_HOST=1`；回环记录 `10` 条 HTTP 200 事件 | `campus://artifacts/cis-c19-bd01f8bb36ac-cdd1b50a03d1-quick.8alsm8b4/` |
| Android `contracts` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school main contracts` | `0` | 2s | 74 份插件夹具（12 正 / 62 反）、6 YAML + 6 JSON Schema 2020-12、182 active + 0 planned + 12 reserved OpenAPI 3.1.2 全通；与 Cloud `cdd1b50a` **91/91 文件零漂移** | `<campus-root>/logs/day-in-school/main/bd01f8bb36ac11ce137f95adf69b56aff2ddc677-contracts.log` |
| Cloud `contracts` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school main contracts` | `0` | 1s | TAP **10/10 通过 / 0 失败 / 0 跳过**；与 Android `bd01f8bb` **91/91 文件零漂移** | `<campus-root>/logs/cloud-in-school/main/cdd1b50a03d19cd93a4ee88cdab3d82eb996d138-contracts.log` |
| Android `secrets` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school main secrets` | `0` | 10s | `SECRET_SCAN_PASS files=2083 tracked=2493 findings=0 allowlistEntries=60 allowlistUsed=48 warnings=0` | `<campus-root>/logs/day-in-school/main/bd01f8bb36ac11ce137f95adf69b56aff2ddc677-secrets.log` |
| Cloud `secrets`（附加） | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school main secrets` | `0` | 2s | `SECRET_SCAN_PASS files=330 tracked=331 findings=0 allowlistEntries=115 allowlistUsed=100 warnings=0` | `<campus-root>/logs/cloud-in-school/main/cdd1b50a03d19cd93a4ee88cdab3d82eb996d138-secrets.log` |
| `ui-token-check` 自测与 Wave 1 联合严卡 | `<campus-root>/node/bin/node tools/ui-token-check/check.test.mjs` 与 `check.mjs --strict-a11y --no-exempt --paths <Wave1全部文件>`（Node `v22.23.5`） | `0` | <2s | 自测 **14/14** 通过；Wave 1 全部 **106 个 `/ui/` 文件**与 Wave 1 触碰的全部 **130 个主源码 `.kt` 文件**（含 `contentpack`/`root/backup`/包根入口）均 **0 errors / 0 warnings / 0 exempt** | 见 §4 清零进度表 |

### Android 双 APK 产物摘要（`bd01f8bb` 实建）

| APK | 字节数 | SHA-256 |
|---|---:|---|
| `app-debug.apk` | `171,439,518` | `a3f04ff687b07dbd6eac6ee6076976ad0ca87da9fef18dac6c533ab8928ee6a6` |
| `app-release-unsigned.apk` | `148,691,379` | `f7c08a99ea6b0a140e639076c2f1007af46be2d3891951ca64edaf7a592c4020` |

## 3. Wave 1 全部 9 张卡交付与能力逐卡核验（9/9 实证）

全部单测与 Roborazzi 计数均取自 `<devbox>` 冻结 `bd01f8bb` 单 worker 无缓存实跑（`*-stage31-live-singleworker.log`）对应 JUnit XML 原件。

| 卡号 | PR / 合并 SHA | 能力 | 核验结论与可复核证据（拆分行数 / 源码行号 / 无缓存 JUnit 计数） |
|---|---|---|---|
| **N-04b** | `#251` / `54106af4` | C04 C25 C26 | **通过**。包根 `ImporterScreen.kt` 精简为 `21` 行并 100% 保持既有公开签名（`ImporterScreen(repository, onNavigateToTimetable, onBack)` 委派至 `ImporterRoute`），纯 UI 拆入 `feature/importer/ui/`（5 文件，全部 0 err/0 warn/0 exempt）；独占 `strings_importer.xml`。无缓存实跑：`ImporterScreenRoborazziTest` **15/0/0/0**（8.285s，新增 15 张黄金图）、`ImporterAccessibilitySemanticsTest` **7/0/0/0**（8.419s）。 |
| **N-05** | `#253` / `30554d7f` | C08 | **通过**。`feature/automation/ui/` 拆分为 10 个聚焦文件（均 <520 行，0 err/0 warn/0 exempt）；核实 `UCR-001` 接线：`AutomationScreen.kt:157-160` 直接消费 `state.latestDryRun` 并在关闭时派发 `AutomationUiAction.ClearDryRun`，`AutomationDryRunResultSheet.kt:192` 与 `AutomationUiFormatters.kt:62` 挂载 `ProvenanceBadgeKind.SIMULATED`；独占 `strings_automation.xml`。无缓存实跑：`AutomationScreenRoborazziTest` **18/0/0/0**（8.208s，新增 18 张黄金图）、`AutomationAccessibilitySemanticsTest` **12/0/0/0**（11.136s）。 |
| **N-02e** | `#254` / `5c9ef2eb` | C19 C25 C26 | **通过**。`ParcelHubScreen.kt` 由原 `1,468` 行拆分为 `415` 行（伴随 `ParcelEntryDialogs.kt` 523 / `ParcelItemCards.kt` 467 / `ParcelStationSection.kt` 178 / `ParcelXiaomiWebLoginDialog.kt` 360）；核实 `UCR-003` 接线：`ContentPackCatalogScreen.kt:224,261` 将 `CatalogFailure.UNSUPPORTED` 映射至 `CampusViewState.Unsupported`，且 `ContentPackCatalogScreen.kt` 实测 `ui-token-check --strict-a11y --no-exempt` 0/0/0；`CloudBrowserLogin` 公开入口保持完好；独占 `strings_settings_secondary.xml`。无缓存实跑：`SettingsSecondaryPagesRoborazziTest` **21/0/0/0**（11.125s）、`SettingsPreviewRoborazziTest` **4/0/0/0**（7.910s）、`SettingsSecondaryPagesSemanticsTest` **5/0/0/0**（1.046s）。 |
| **N-02a1** | `#255` / `78ac93ae` | C01 C04 C25 C26 | **通过**。`feature/today/ui/`（12 文件）与 `feature/timetable/ui/` 主视图（8 文件）全部清零（0 err/0 warn/0 exempt），零触碰 `#22` 双弹窗；原基线 5 条触控热区 a11y 警告（`TodayWeekSelector`×2、`TimetableEditingDialogs`×2、`TimetableScreen`×1）全部清零；独占 `strings_today.xml` 与 `strings_timetable_main.xml`。无缓存实跑：`TodayScreenRoborazziTest` **11/0/0/0**、`TodayThemeScaleRoborazziTest` **8/0/0/0**、`TodayAccessibilitySemanticsTest` **7/0/0/0**、`TimetableScreenRoborazziTest` **11/0/0/0**、`TimetableThemeScaleRoborazziTest` **8/0/0/0**、`TimetableAccessibilitySemanticsTest` **5/0/0/0**。 |
| **N-02c** | `#256` / `463e0a80` | C19 C25 C26 | **通过**。`AutomatedLibrarySeatBookingWorkbench.kt` 由原 `1,521` 行（stage-30 `file-line-gate` WARNING 之一）拆分为 `523` 行，拆出 `LibrarySeatExecutionTimelineCard.kt`（513）、`LibrarySeatSelectionCards.kt`（509）、`LibrarySeatTaskConfigCard.kt`（316）、`LibrarySeatStatusStrips.kt`（316）、`LibrarySeatMockDrillSection.kt`（183，`:38,89` 标注 `ProvenanceBadgeKind.SIMULATED`，严守 D1）；原基线 `LibraryCatalogScreen.kt` 2 条 `a11y-missing-content-description` 清零；独占 `strings_settings_campus.xml`。无缓存实跑：`SettingsCampusServicesRoborazziTest` **18/0/0/0**（5.812s）、`SettingsCampusServicesSemanticsTest` **5/0/0/0**（0.804s）。 |
| **N-02a2** | `#257` / `7979d961` | C02 C25 C26 | **通过**。`CampusMapScreenContent.kt` 由原 `1,684` 行（stage-30 `file-line-gate` 另一条 WARNING）拆分为 `106` 行（组件均 <550 行），促成全仓 `file-line-gate` 达成 `FAILED 0 / WARNING 0`；抽离 `GradesTermMismatchBanner.kt`（119 行）供 `N-03` 精修；`feature/grades/ui/`（9 文件）与 `feature/map` 户外（14 文件）全部清零（0/0/0），零触碰 `ui/indoor/` 与 `replay/ui/`；独占 `strings_grades.xml` 与 `strings_map_outdoor.xml`。无缓存实跑：`GradesScreenRoborazziTest` **12/0/0/0**、`GradesThemeScaleRoborazziTest` **9/0/0/0**、`GradesAccessibilitySemanticsTest` **7/0/0/0**、`MapOutdoorThemeScaleRoborazziTest` **14/0/0/0**、`MapOutdoorAccessibilitySemanticsTest` **5/0/0/0**。 |
| **N-02s** | `#258` / `43a12f36` | C05 C25 C26 | **通过**。设置根壳 `SettingsScreen.kt`（481 行）与 `root/home/ui/`、`ProfileComponents`、`SyncHistoryDialog` 全部清零（0/0/0）；独占 `strings_settings_root.xml`。无缓存实跑：`SettingsRootHomeRoborazziTest` **12/0/0/0**（5.898s）、`SettingsRootHomeSemanticsTest` **6/0/0/0**（1.864s）。 |
| **N-02d** | `#260` / `2b4cd19a` | C18 C25 C26 | **通过**。`feature/settings/hub/ui/` 与 `moments/ui/` 全部清零（0/0/0）；核实 `feature/**/ui/` 中 `CommunityForumPort` / `DisabledForumPort` 引用为 **0**，严格遵守 D2 未新增独立论坛或私信 UI 入口（仅保留既有失物招领认领受控联系流程）；独占 `strings_settings_community.xml`。无缓存实跑：`SettingsCommunityMomentsRoborazziTest` **12/0/0/0**（8.910s）、`SettingsCommunityMomentsSemanticsTest` **7/0/0/0**（2.903s）。 |
| **N-04a** | `#259` / `bd01f8bb` | C05 C06 C07 C27 | **通过**。`feature/search/ui/`（3 文件）+ `SearchMaterialRoute.kt` + `feature/settings/root/backup/`（9 文件）全部清零（0/0/0）；核实 `UCR-003` 降级接线：`BackupCenterSection.kt:179,192,206-207,424` 与 `BackupCenterPreviewFixtures.kt:112,157` 正确呈现 `CampusViewState.Unsupported`，`GlobalSearchScreen.kt:164-206,315` 与 `EntityHistoryDrawerSheet.kt:123-138` 全面接入 `CampusStateView` / `ProvenanceBadge`；独占 `strings_search.xml` 与 `strings_settings_backup.xml`。无缓存实跑：`GlobalSearchScreenRoborazziTest` **14/0/0/0**、`GlobalSearchThemeScaleRoborazziTest` **8/0/0/0**、`GlobalSearchSemanticsTest` **7/0/0/0**、`BackupCenterRoborazziTest` **3/0/0/0**、`BackupCenterThemeScaleRoborazziTest` **9/0/0/0**、`BackupCenterSemanticsTest` **8/0/0/0**。 |

## 4. `ui-token-check` 清零进度统计与 Wave 2 剩余清单对照（`bd01f8bb`）

运行环境：`<devbox>` Node `v22.23.5`，零豁免审计确认全仓 `exempt=0`（`--strict-a11y` 与 `--strict-a11y --no-exempt` 计数完全一致）。

### 4.1 Wave 1 联合严卡实测（全部清零）

- **Wave 1 所属全部 `/ui/` 文件**（106 文件，横跨 8 个模块）：`--strict-a11y --no-exempt` 退出码 **`0`**，`files=106 errors=0 warnings=0 exempt=0`。
- **Wave 1 触碰全部主源码 `.kt` 文件**（130 文件，含 `/ui/` + `contentpack/` + `root/backup/` + `importer` / `settings` / `search` 根入口）：`--strict-a11y --no-exempt` 退出码 **`0`**，`files=130 errors=0 warnings=0 exempt=0`。

### 4.2 全仓默认 `feature/*/ui/` 进度表（17 模块 143 文件，对比 stage-30 起点）

命令：`node tools/ui-token-check/check.mjs --strict-a11y --format summary`（退出码 `1`，`files=143 errors=740 warnings=0 exempt=0 color=81 dp=651 sp=5 a11y=3`；非严格模式 `errors=737 warnings=3`）。较 stage-30 起点（16 模块 98 文件 `2,816` + `feature/importer` 1 文件 `68` = **`2,884`** strict errors，含 10 条 a11y），**Wave 1 净清零 `2,144` 条（-74.34%）**，其中 10 条无障碍警告清零 7 条、仅余 3 条。

| 模块 | 当前文件数 | 起点 strict err | 当前 strict err | 变化 | `color` | `dp`（border/shape/elev/layout） | `sp` | `a11y` | 归属状态 |
|---|---:|---:|---:|---:|---:|---|---:|---:|---|
| `feature/automation` | 10 | 36 | **0** | -36 | 0 | 0 (0/0/0/0) | 0 | 0 | Wave 1 (`N-05`) 已清零 |
| `feature/grades` | 9 | 112 | **0** | -112 | 0 | 0 (0/0/0/0) | 0 | 0 | Wave 1 (`N-02a2`) 已清零 |
| `feature/importer` | 5 | 68 | **0** | -68 | 0 | 0 (0/0/0/0) | 0 | 0 | Wave 1 (`N-04b`) 已清零 |
| `feature/search` | 3 | 33 | **0** | -33 | 0 | 0 (0/0/0/0) | 0 | 0 | Wave 1 (`N-04a`) 已清零 |
| `feature/today` | 12 | 196 | **0** | -196 | 0 | 0 (0/0/0/0) | 0 | 0 | Wave 1 (`N-02a1`) 已清零 |
| `feature/timetable` | 10 | 249 | **26** | -223 | 0 | 26 (0/14/0/12) | 0 | 0 | 主视图 8 文件已清零；剩 `#22` 2 文件归 `N-03` |
| `feature/map` | 23 | 441 | **196** | -245 | 76 | 114 (2/9/3/100) | 5 | 1 | 户外 14 文件已清零；剩室内/回放 9 文件归 `N-11` |
| `feature/settings` | 50 | 1,374 | **143** | -1,231 | 0 | 142 (3/27/0/112) | 0 | 1 | 45 `/ui/` 文件已清零；剩 `academic`/`ai`/`plugin` 归 `N-03`/`N-07`/`N-12` |
| `feature/degree` | 1 | 27 | **27** | 0 | 0 | 27 (0/0/0/27) | 0 | 0 | Wave 2 (`N-08`) |
| `feature/dorm` | 6 | 60 | **60** | 0 | 0 | 60 (1/6/0/53) | 0 | 0 | Wave 2 (`N-09`) |
| `feature/facilityradar` | 1 | 43 | **43** | 0 | 4 | 38 (0/3/0/35) | 0 | 1 | Wave 2 (`N-09`) |
| `feature/inbox` | 3 | 50 | **50** | 0 | 1 | 49 (0/8/0/41) | 0 | 0 | Wave 2 (`N-06`) |
| `feature/knowledge` | 4 | 39 | **39** | 0 | 0 | 39 (3/0/0/36) | 0 | 0 | Wave 2 (`N-08`) |
| `feature/opportunities` | 1 | 27 | **27** | 0 | 0 | 27 (0/2/0/25) | 0 | 0 | Wave 2 (`N-10`) |
| `feature/procedures` | 2 | 48 | **48** | 0 | 0 | 48 (0/5/0/43) | 0 | 0 | Wave 2 (`N-10`) |
| `feature/selectionsandbox` | 1 | 40 | **40** | 0 | 0 | 40 (0/0/0/40) | 0 | 0 | Wave 2 (`N-08`) |
| `feature/teamtime` | 2 | 41 | **41** | 0 | 0 | 41 (0/0/0/41) | 0 | 0 | Wave 2 (`N-09`) |
| **合计（17 模块 `/ui/`）** | **143** | **2,884** | **740** | **-2,144** | **81** | **651 (9/74/3/565)** | **5** | **3** | **111 文件 0/0，32 文件待 Wave 2** |

### 4.3 扩展 UI 文件与 Wave 2 全部 9 卡清零预期逐卡核对（零漂移）

叠加 12 个扩展非 `/ui/` 文件（`MainActivity.kt` 29、`OnboardingFlowScreen.kt` 130、`core/ui-runtime` 9 文件 30、`InboxShareReceiverActivity.kt` 3，合计 `192` strict errors），当前全仓总剩余 **`932` strict errors（`929 err / 3 warn`）**，**100% 精确落入 Wave 2 9 张卡片预期范围（0 遗漏、0 回归）**：

| Wave 2 卡 | 剩余非零文件（含扩展） | 当前 strict err（err / a11y warn） | 对照任务板预期 |
|---|---|---:|---|
| `N-02b` | `app/MainActivity.kt` (29)、`app/OnboardingFlowScreen.kt` (130) | **159** (159 / 0) | 100% 一致（159 err） |
| `N-03` | `SettingsAcademicSection.kt` (100, 含 1 a11y)、`PeriodScheduleSchemeEditorDialog.kt` (12)、`PracticeCourseScheduleMatrixDialog.kt` (14) | **126** (125 / 1) | 100% 一致（125 err / 1w） |
| `N-06` | `InboxScreen.kt` (48)、`InboxOriginalDialog.kt` (2)、`InboxShareReceiverActivity.kt` (3) | **53** (53 / 0) | 100% 一致（53 err） |
| `N-07` | `AiServiceScreen.kt` (13)、`AiSendPreviewDialog.kt` (7) | **20** (20 / 0) | 100% 一致（20 err） |
| `N-08` | `DegreeScreen.kt` (27)、`CourseSandboxScreen.kt` (40)、`feature/knowledge/ui/` 4 文件 (39) | **106** (106 / 0) | 100% 一致（106 err） |
| `N-09` | `feature/dorm/ui/` 5 非零文件 (60)、`FacilityRadarScreen.kt` (43, 含 1 a11y)、`feature/teamtime/ui/` 2 文件 (41) | **144** (143 / 1) | 100% 一致（143 err / 1w） |
| `N-10` | `OpportunitiesScreen.kt` (27)、`feature/procedures/ui/` 2 文件 (48) | **75** (75 / 0) | 100% 一致（75 err） |
| `N-11` | `feature/map/ui/indoor/` 5 非零文件 (147, 含 1 a11y)、`feature/map/replay/ui/` 2 文件 (49) | **196** (195 / 1) | 100% 一致（195 err / 1w） |
| `N-12` | `PluginManagementScreen.kt` (23)、`core/ui-runtime` 3 非零文件 (`ExtensionSlotHost` 14 + `FeatureUiCardRenderer` 14 + `ExtensionUiPreviewFixtures` 2) | **53** (53 / 0) | 100% 一致（53 err） |
| **合计（Wave 2 全部 9 卡）** | **32 个 `/ui/` + 6 个非零扩展文件** | **932** (929 / 3) | **与 Wave 2 预期 100% 匹配，Wave 1 遗留 0** |

## 5. Wave 1 合入后 JVM/Robolectric 性能基准对照（`bd01f8bb` vs `8614be31`）

环境标签：`ENV=devbox-robolectric-jvm (no-kvm-emulator; Macrobenchmark pending kvm group)`（来源：`<devbox>` 单 worker 无缓存实跑 `StageNPerformanceBenchmarkTest` 4/0/0/0，耗时 4.932s，日志见 `<campus-root>/logs/day-in-school/main/bd01f8bb36ac11ce137f95adf69b56aff2ddc677-stage31-live-singleworker.log`）：

| 指标 | 样本 `n` | stage-30 P50 / P95 (ms) | stage-31 P50 / P95 (ms) | stage-31 Mean / Max (ms) |
|---|---:|---:|---:|---:|
| `cold_start_today_ms` | 9 | 75.91 / 117.89 | 78.29 / 108.20 | 82.47 / 108.20 |
| `cold_start_timetable_ms` | 9 | 34.42 / 47.43 | 33.99 / 36.36 | 34.24 / 36.36 |
| `cold_start_grades_ms` | 9 | 37.94 / 57.74 | 47.13 / 56.80 | 45.43 / 56.80 |
| `today_scroll_frame_ms` | 40 | 0.23 / 0.36 | 0.21 / 0.30 | 0.27 / 1.76 |
| `today_scroll_swipe_ms` | 4 | 16.02 / 25.54 | 22.02 / 25.29 | 21.85 / 25.29 |
| `global_search_100_scroll_frame_ms` | 50 | 0.21 / 2.98 | 0.31 / 2.17 | 0.71 / 2.50 |
| `global_search_100_scroll_swipe_ms` | 5 | 46.64 / 59.92 | 42.56 / 58.93 | 45.55 / 58.93 |
| `theme_light_to_dark_today_ms` | 9 | 29.11 / 32.38 | 25.84 / 29.26 | 25.68 / 29.26 |
| `font_scale_1x_to_2x_today_ms` | 9 | 13.90 / 17.44 | 17.78 / 44.40 | 20.23 / 44.40 |
| `theme_dark_font_2x_grades_ms` | 7 | 26.45 / 28.85 | 27.07 / 31.53 | 27.29 / 31.53 |

## 6. `DEVICE_TESTED 待用户` 与待确认清单（不计入自动通过）

1. **小组件与真机缩放表现（`N-13b` / `C26`）**：真实桌面拖拽缩放、系统 200% 字体缩放、厂商桌面深浅色实时切换。
2. **性能 Macrobenchmark（`AUTO-053`）**：`<devbox>` 尚未将开发机用户加入 `kvm` 组并安装模拟器镜像，TTID/TTFD 与真机掉帧率待 `kvm` 就绪或真机实测。
3. **既有真机/真校限定项**：已登录真校账号预约全链路、实况通知外观与厂商后台保活、TalkBack 真实手势朗读、`#6` 双指地图缩放、`#10` 嵩山路真实 GPS、`#18` 厂商桌面图标切换。
4. **D13 公开操作**：`task-notes/campus/issue-replies.md` 中 36 条回复草稿待用户确认后方可由主代理执行。
