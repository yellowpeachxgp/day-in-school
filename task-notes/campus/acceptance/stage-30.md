# 阶段 30 实际主线联调验收（波次 0 集成列车 `train/cis-049` 合入后，§12.8）

阶段 S 第四轮 §14 双人终验（[#249](https://github.com/yellowpeachxgp/day-in-school/pull/249)，合并 SHA `c836fa7c`）与阶段 N 任务板建表（[#250](https://github.com/yellowpeachxgp/day-in-school/pull/250)，合并 SHA `19c50665`）及阶段 N 波次 0 全部 10 个前置 PR（`#236` / `#237` / `#238` / `#239` / `#242` / `#240` / `#246` / `#243` / `#244` / `#245`）均以 D8 双父 merge commit 合入 `main` 后执行本轮独立主线联调验收。

**总判定：`<devbox>` 全部指定主线联调门禁与波次 0 全部 10 项交付核验通过；单列两项事实边界：**
1. **GitHub 托管 push CI 首轮失败留证（D11 / 零容错单列）**：Android `8614be31` 托管 push Attempt 1（[`46740991107`](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46740991107/attempts/1)）中「架构护栏」与「核对 Cloud 契约」通过，但「全模块单元测试、Lint 与 APK 构建」因 Maven Central 对 `org.robolectric:android-all-instrumented:16-robolectric-13921718-2-i7.jar` 返回 **HTTP 429** 导致 `:core:designsystem:testDebugUnitTest` 与 `:core:ui-runtime:testDebugUnitTest` 下载失败（非代码缺陷；两模块均已在 `<devbox>` 单 worker 无缓存实跑 100% 通过）。按零容错纪律不计入托管首轮通过，留档记录；不影响 Wave 1 展开，阶段 N 终验冻结 SHA 须满足双仓托管 Attempt 1 全绿。
2. **真机与公开操作边界**：小组件桌面缩放/拖拽/真机 200% 字号、Macrobenchmark（`<devbox>` 无 `kvm` 组，`AUTO-053`）、实况通知/TalkBack/真实 GPS/图标切换仍列为 `DEVICE_TESTED 待用户`（不计入通过）；36 条 GitHub issue 草稿严守 D13 待用户确认，未执行任何公开写操作。

## 1. 冻结实际主线、D8 合入链与契约一致

开跑前与收尾后均在两仓 `_seed` 回读 `origin/main` 与 `devbox/main`，两仓零漂移；收尾核验 `<devbox>` 残留 `cis-*` 容器 `0`、卷 `0`、`cloud-loopback.mjs` 进程 `0`。

| 仓库 | 冻结 `main`（40 位 SHA） | 源码树（`HEAD^{tree}`） | 契约树（`HEAD:contracts`） | 托管 push Attempt 1 |
|---|---|---|---|---|
| Android (`day-in-school`) | `8614be317fed68ec057987e0102d65944cb5cd45` | `f72052ed205c3373430799cd265937c90932f6ad` | `c19622a6e25523941948ec102620dc3b1598300c`（91 文件） | [`46740991107`](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46740991107/attempts/1) 失败（Maven HTTP 429 限流下载 Robolectric SDK 16 jar；非代码缺陷） |
| Cloud (`cloud-in-school`) | `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138` | `fb71ed2d69aa0e07fd7f0f0ae9d4d67690e3ceaf` | `c19622a6e25523941948ec102620dc3b1598300c`（91 文件） | [`46686167833`](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46686167833/attempts/1) 通过 |

`train/cis-049`（`cc9ba8b5`）与 `8614be31` 的源码差异（`git diff --stat train/cis-049 8614be31`）仅包含 `#249`/`#250` 引入的 6 份治理/终验文档文件，产品代码与测试代码树完全等价。12 笔合入（`#249`、`#250` 及波次 0 10 PR）经 `git show --first-parent` 逐笔核验均为严格双父 merge commit（符合 D8）：

| 顺序 | PR | 对应卡 / 主题 | 结果 SHA（2nd Parent） | 实际合并 SHA（40 位） |
|---:|---|---|---|---|
| 前置 1 | `#249` | 阶段 S 第四轮双人终验归档 | `e9023ed9` | `c836fa7c7ebf20453a417c9820d028346cf566d2` |
| 前置 2 | `#250` | 阶段 S 签收与阶段 N 任务板建表 | `2184dd2a` | `19c506657f061219cf6073e94386fce88c0c325a` |
| W0-1 | `#236` | `N-13a` 设计 token 与无障碍静态检查 | `610226dd` | `a5fb3c3bf66693eca993d5db214605e3d5a90c67` |
| W0-2 | `#237` | `D13` 36 条 OPEN issue 回复草稿 | `3376e39c` | `00cc7345686a4576e013f7d04c81af1a33cf27d4` |
| W0-3 | `#238` | `v0.20.23` Room 10→15 迁移专项测试 | `7ed42b1d` | `2e63e348c1566ddd5380471f32824e46c101c8b4` |
| W0-4 | `#239` | 11 个业务模块 Roborazzi/Compose 依赖对齐 | `5acbf737` | `b4b2316dd6a950d86700c378d428de9201e08acf` |
| W0-5 | `#242` | 其余 6 个业务模块构建依赖对齐（17/17） | `a50fb4e7` | `fc0e7d0e3095b1e17a3861b6c45f313a7f2afd17` |
| W0-6 | `#240` | `UCR-001` / `UCR-002` 状态层修订 | `a268f489` | `8d65ea7f778cce048e5b681b9c934eadab8af41d` |
| W0-7 | `#246` | `UCR-003` 旧版 Cloud 降级与 E2EE 探活 | `08e98890` | `cf22a89228520cb4b0450a705b255a3177a6dcaa` |
| W0-8 | `#243` | `N-01` 设计系统 token/theme/components | `d5470e43` | `f360df275eca1ed75d67f5311032c2255323c783` |
| W0-9 | `#244` | 阶段 N JVM/Robolectric 性能基准 | `f0752dcd` | `a45c3417e12f98fd339f499005019c3b52651bc6` |
| W0-10 | `#245` | `N-13b` 5 款桌面小组件无障碍与深色修复 | `5f4accd2` | `8614be317fed68ec057987e0102d65944cb5cd45` |

## 2. `<devbox>` 现场门禁与补充实跑汇总

全部构建、测试、Lint、Roborazzi、契约、秘密扫描与 Node 22 基线检查均在 `<devbox>` 执行（加载 `$CIS_DEVBOX` / `$CIS_CAMPUS_ROOT`，本机零执行）。

| 科目 | 实际命令（`<devbox>`） | 退出码 | 耗时 | 关键结果 | 日志 / 证据路径 |
|---|---|---:|---:|---|---|
| Android `android-full` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school main android-full` | `0` | 85s | 57 模块全覆盖（19 纯 JVM 二段无缓存实跑 + 34 Android 命中缓存回放 + 4 小组件 `NO-SOURCE`）；406 份 JUnit XML 合计 **2,881 项 / 0 失败 / 0 错误 / 1 跳过**（仅 `ContentPackSettingsLoopbackTest` 缺 C19 回环环境跳过，下方已实跑补齐）；38/38 `lintDebug`（0 Fatal/Error、213 Warning）与 38/38 `lintRelease`（0 Fatal/Error、193 Warning）全实跑；Debug+Release 双 APK 实建；21/21 `verifyRoborazziDebug`；`dep-check` PASSED（57 模块 / 237 边 / 0 违规）；`file-line-gate` PASSED（1,525 文件 / 0 FAILED / 2 WARNING / 12 INFO） | `<campus-root>/logs/day-in-school/main/8614be317fed68ec057987e0102d65944cb5cd45-android-full.log` |
| Android 波次 0 无缓存单 worker 实跑 + 21 模块 Roborazzi | `GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1' "$CIS_CAMPUS_ROOT/bin/cis-gradle" --no-daemon --max-workers=1 --no-build-cache` 实跑 11 个波次 0 核心模块 `:testDebugUnitTest --rerun` + 全仓 `verifyRoborazziDebug --rerun` | `0` | 700s | 补足 `android-full` 缓存回放：`1010 actionable tasks: 802 executed`（`CIS_GRADLE_MEMORY_PEAK_BYTES=4073242624` ≈ 3.79 GiB）；**23 个 Android 测试任务 + 全部 21/21 `verifyRoborazziDebug` 实跑零缓存通过**（241 张 Roborazzi 黄金图零差异）；218 份 JUnit XML 合计 1,362 项 / 0 失败 / 0 错误（仅同上 C19 回环 1 跳过）。（留证：此前未加 `--no-daemon --max-workers=1` 的并行临时调用因 10G scope 内守护进程中止退出 1，详见 `*-stage30-live-verify.log`，未隐瞒。） | `<campus-root>/logs/day-in-school/main/8614be317fed68ec057987e0102d65944cb5cd45-stage30-live-singleworker.log` |
| C19 设置入口合成 HTTPS 回环 | `CIS_CAMPUS_ROOT="$CIS_CAMPUS_ROOT" python3 <build>/tools/devbox/cis-c19 main 8614be317fed68ec057987e0102d65944cb5cd45 cdd1b50a03d19cd93a4ee88cdab3d82eb996d138 quick` | `0` | 87s | 实跑 `:feature:settings:testDebugUnitTest`（单 worker），TLS 探针 `0`/`1`/`403` 通过，`ContentPackSettingsLoopbackTest` **1/1 通过、0 失败、0 错误、0 跳过**（1.004s），回环记录 10 条 HTTP 200 事件 | `campus://artifacts/cis-c19-8614be317fed-cdd1b50a03d1-quick.334x9_oa/` · `<campus-root>/logs/day-in-school/main/8614be317fed68ec057987e0102d65944cb5cd45-quick.log` |
| Cloud `cloud` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school main cloud` | `0` | 53s | `CIS_CLOUD_NPM_CI=skipped-no-lockfile-no-dependencies`；`npm test` **449/449 通过 / 0 失败 / 0 跳过**；`npm run contract:check` **10/10 通过 / 0 失败 / 0 跳过** | `<campus-root>/logs/cloud-in-school/main/cdd1b50a03d19cd93a4ee88cdab3d82eb996d138-cloud.log` |
| Android `contracts` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school main contracts` | `0` | 4s | 74 份插件夹具（12 正 / 62 反）、6 YAML + 6 JSON Schema 2020-12、182 active + 0 planned + 12 reserved OpenAPI 3.1.2 全通；与 Cloud `cdd1b50a` 91/91 文件字节一致 | `<campus-root>/logs/day-in-school/main/8614be317fed68ec057987e0102d65944cb5cd45-contracts.log` |
| Cloud `contracts` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school main contracts` | `0` | 1s | TAP **10/10 通过 / 0 失败 / 0 跳过**；与 Android `8614be31` 91/91 文件字节一致 | `<campus-root>/logs/cloud-in-school/main/cdd1b50a03d19cd93a4ee88cdab3d82eb996d138-contracts.log` |
| Android `secrets` | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school main secrets` | `0` | 9s | `SECRET_SCAN_PASS files=1993 tracked=2251 findings=0 allowlistEntries=60 allowlistUsed=48 warnings=0` | `<campus-root>/logs/day-in-school/main/8614be317fed68ec057987e0102d65944cb5cd45-secrets.log` |
| Cloud `secrets`（附加） | `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school main secrets` | `0` | 1s | `SECRET_SCAN_PASS files=330 tracked=331 findings=0 allowlistEntries=115 allowlistUsed=100 warnings=0` | `<campus-root>/logs/cloud-in-school/main/cdd1b50a03d19cd93a4ee88cdab3d82eb996d138-secrets.log` |
| `ui-token-check` 自测 | `<campus-root>/node/bin/node tools/ui-token-check/check.test.mjs`（Node `v22.23.5`） | `0` | <1s | `UI_TOKEN_CHECK_SELFTEST_PASS tests=14`（14/14 全通） | `<devbox>` `main` 检出实测输出 |
| `ui-token-check` 起点基线 | `<campus-root>/node/bin/node tools/ui-token-check/check.mjs --strict-a11y --format summary`（Node `v22.23.5`） | `1`（预期基线） | <1s | 98 份 `feature/*/ui/` 文件：**2,816 errors**（`color=181`、`dp=2,601` [50/403/6/2,142]、`sp=24`、`a11y=10`）、`warnings=0`、`exempt=0`（非严格模式 `2,806 err / 10 warn`；另 `--paths feature/importer` 1 文件 `68 err`） | 见 §4 模块基线表 |

### Android 双 APK 产物摘要（`8614be31` 实建）

| APK | 字节数 | SHA-256 |
|---|---:|---|
| `app-debug.apk` | `169,116,058` | `c96e6d278e50a559a9578e3f97627d6165b3f7be63dba11d1103e6a907c819d1` |
| `app-release-unsigned.apk` | `146,826,667` | `4b048c00f3f3b1d48f982c55106cd6a338c9af4093c62640e5a2136ca59daaae` |

## 3. 波次 0 声明交付与能力逐项核验（8/8 类全部实证）

| 交付项 | 对应 PR / 合并 SHA | 能力 | 核验结论与可复核证据（源码行号 + 实跑 JUnit 计数） |
|---|---|---|---|
| **N-01 设计系统** | `#243` / `f360df27` | C25 | **通过**。`core/designsystem/.../HautTheme.kt` 实测 `396` 行（基线 `2,992` 行，已低于基线），拆分为 `tokens/`（9 文件）、`theme/`（5 文件）、`components/`（5 文件）与 `preview/CampusPreviewHarness.kt`（73 行）；核实 `ProvenanceBadge.kt:55`（`ProvenanceBadgeKind`）、`CampusStateView.kt:65,145`（`CampusUiStateKind` / `CampusViewState`）与 18 张黄金图。单 worker 实跑：`DesignSystemAccessibilitySemanticsTest` **13/0/0/0**（7.686s）、`DesignSystemRoborazziTest` **18/0/0/0**（8.082s）、`DesignTokensAndCompatTest` **8/0/0/0**（1.795s）。 |
| **N-13a 静态检查** | `#236` / `a5fb3c3b` | C25 | **通过**。`tools/ui-token-check/` 5 文件（`README.md`、`check.mjs`、`check.test.mjs`、`lib/kotlin-lex.mjs`、`run`）完整；`<devbox>` Node `v22.23.5` 实跑 `check.test.mjs` **14/14** 通过（exit `0`），`check.mjs --strict-a11y --format summary` 产出 16 模块 98 文件起点基线（详见 §4）。 |
| **N-13b 5 款小组件** | `#245` / `8614be31` | C26 | **通过（`MOCK_TESTED`；桌面缩放/真机字号列 `DEVICE_TESTED 待用户`）**。覆盖 `NextClass`/`Today`/`Parcel`/`Timeline`/`Week` 五款小组件及 `widget_account_switching.xml`、`WidgetDisplayStyle.kt`、`values-night/colors.xml`，共 30 张黄金图（15 原基线 + 15 浅/深/200% 新基线）。单 worker 实跑：`WidgetReapplyRegressionTest` **9/0/0/0**（0.860s，覆盖 5 款小组件 + 切档 200%→100% 复原与 XML 像素度量）、`WidgetAccessibilityTest` **8/0/0/0**（1.505s，48dp 热区与 TalkBack 语义）、`WidgetThemeAndScaleRoborazziTest` **15/0/0/0**（1.473s）、`LegacyWidgetRoborazziTest` **23/0/0/0**（9.003s）。 |
| **UCR-001 / UCR-002** | `#240` / `8d65ea7f` | C08 C09 | **通过**。核实文档 `task-notes/campus/ui-change-requests/UCR-001-automation-dryrun.md` 与 `UCR-002-inbox-source-spans.md`、`AutomationUiState.kt:320,338`（`latestDryRun: AutomationRun? = null`、`ClearDryRun`）、`InboxUiState.kt:60`（`sourceSpans: List<TextSpan> = emptyList()`）。单 worker 实跑：`AutomationViewModelDryRunTest` **12/0/0/0**（0.201s）、`InboxProposalSourceSpansTest` **5/0/0/0**（4.232s）。 |
| **UCR-003 旧版 Cloud 降级** | `#246` / `cf22a892` | C07 C14–C17 C19 | **通过**。核实 `UCR-003-legacy-cloud-degradation.md`、`E2eeSyncClient.kt:56-59`（启用前先只读探活 `GET /api/v1/sync/devices`、零误写 `consents`）、`BackupCenterViewModel.kt:53,299,328,385` 及 W4/W5 降级；`git diff-tree cf22a892^1 cf22a892` 确认 **0 触碰** `CampusCloudClientAndAuth` / `LibrarySeat` / `Booking`（W0-11 fail-closed `AUTO-047`/`AUTO-051` 完好）。单 worker + 二段纯 JVM 实跑：`CommunityClientTest` **26/0/0/0**、`DataPackCatalogClientTest` **2/0/0/0**、`ContentPackCatalogUnsupportedFallbackTest` **3/0/0/0**、`E2eeSyncClientLifecycleTest` **6/0/0/0**、`HttpE2eeSyncApiTest` **4/0/0/0**、`CommunityDormCollaborationAdapterTest` **5/0/0/0**、`DormViewModelTest` **8/0/0/0**、`FacilityRadarRepositoryTest` **3/0/0/0**、`FacilityRadarViewModelTest` **10/0/0/0**、`CommunityTeamTimeRepositoryTest` **3/0/0/0**、`TeamTimeViewModelTest` **8/0/0/0**、`BackupCenterViewModelTest` **5/0/0/0**、`ContentPackSettingsEntryTest` **4/0/0/0**。 |
| **v0.20.23 Room 10→15 迁移** | `#238` / `2e63e348` | R0-2 C26 C27 | **通过**。`git diff-tree 2e63e348^1 2e63e348` 确认仅新增 4 份测试及夹具文件（`V02023UpgradeFixtures.kt`、`V02023UpgradeToV15MigrationTest.kt`、`v0.20.23/{GlobalProfileRegistry/1,HautDatabase/10}.json`），未修改 `HautDatabase.kt` 与 `core/database/schemas/**`。单 worker 实跑：`V02023UpgradeToV15MigrationTest` **10/0/0/0**（8.239s，含旧库 schema 一致、无损升级至 v15、多档冷重开、禁止破坏性迁移、10→15 逐段中断回滚恢复）、`UniversalDatabaseMigrationChainTest` **13/0/0/0**、`UniversalDatabaseMigrationTest` **15/0/0/0**、`ExportedRoomSchemaConsistencyTest` **1/0/0/0**。 |
| **阶段 N JVM 性能基准** | `#244` / `a45c3417` | C25 | **通过（`ENV=devbox-robolectric-jvm`；Macrobenchmark 列 `DEVICE_TESTED 待用户`）**。`StageNPerformanceBenchmarkTest.kt` 单 worker 实跑 **4/0/0/0**（4.789s），10 项指标均诚实标注 `ENV=devbox-robolectric-jvm (no-kvm-emulator; Macrobenchmark pending kvm group)`（见 §5）。 |
| **17 模块构建对齐** | `#239` / `b4b2316d` + `#242` / `fc0e7d0e` | C25 | **通过**。`#239`（11 模块）与 `#242`（6 模块）文件零重叠；全仓 17/17 `feature/*/build.gradle.kts` 均具备 Roborazzi、Compose UI test、`forkEvery = 10` 与 `:core:designsystem`，与 `:app`、`:core:designsystem`、`:core:ui-runtime`、`:widget:common` 共组成 21 个 `verifyRoborazziDebug` 模块（21/21 实跑通过）。 |
| **D13 36 条 issue 草稿** | `#237` / `00cc7345` | —（D13） | **通过（仅草稿，待用户确认）**。只读比对 `gh issue list -R yellowpeachxgp/day-in-school --state open`（36 条：`#5`–`#202`）与 `task-notes/campus/issue-replies.md` 索引表（36 条）及正文草稿小节（36 节）集合 **100% 精确一致**；Cloud OPEN issue 为 `0`；未在 GitHub 执行任何写操作。 |

## 4. 阶段 N 起点 `ui-token-check` 基线（`8614be31`）

命令：`node tools/ui-token-check/check.mjs --strict-a11y --format summary`（Node `v22.23.5`，退出码 `1`，`files=98 errors=2816 warnings=0 exempt=0 color=181 dp=2601 sp=24 a11y=10`；非严格模式 `errors=2806 warnings=10`；附加 `--paths feature/importer` 1 文件 `errors=68 dp=68(2/16/0/50)`）。

| 模块 | 文件数 | `--strict-a11y` Error | `color` | `dp`（总：border/shape/elev/layout） | `sp` | `a11y` |
|---|---:|---:|---:|---|---:|---:|
| `feature/automation` | 1 | 36 | 0 | 36 (0/0/0/36) | 0 | 0 |
| `feature/degree` | 1 | 27 | 0 | 27 (0/0/0/27) | 0 | 0 |
| `feature/dorm` | 6 | 60 | 0 | 60 (1/6/0/53) | 0 | 0 |
| `feature/facilityradar` | 1 | 43 | 4 | 38 (0/3/0/35) | 0 | 1 |
| `feature/grades` | 6 | 112 | 0 | 112 (0/4/0/108) | 0 | 0 |
| `feature/inbox` | 3 | 50 | 1 | 49 (0/8/0/41) | 0 | 0 |
| `feature/knowledge` | 4 | 39 | 0 | 39 (3/0/0/36) | 0 | 0 |
| `feature/map` | 16 | 441 | 135 | 298 (5/36/6/251) | 7 | 1 |
| `feature/opportunities` | 1 | 27 | 0 | 27 (0/2/0/25) | 0 | 0 |
| `feature/procedures` | 2 | 48 | 0 | 48 (0/5/0/43) | 0 | 0 |
| `feature/search` | 2 | 33 | 0 | 33 (1/0/0/32) | 0 | 0 |
| `feature/selectionsandbox` | 1 | 40 | 0 | 40 (0/0/0/40) | 0 | 0 |
| `feature/settings` | 30 | 1,374 | 41 | 1,326 (29/241/0/1,056) | 4 | 3 |
| `feature/teamtime` | 2 | 41 | 0 | 41 (0/0/0/41) | 0 | 0 |
| `feature/timetable` | 10 | 249 | 0 | 233 (7/69/0/157) | 13 | 3 |
| `feature/today` | 12 | 196 | 0 | 194 (4/29/0/161) | 0 | 2 |
| **合计（默认 16 模块 `/ui/`）** | **98** | **2,816** | **181** | **2,601 (50/403/6/2,142)** | **24** | **10** |

## 5. 阶段 N 起点 JVM/Robolectric 性能基线（`8614be31` 单 worker 实跑）

环境标签：`ENV=devbox-robolectric-jvm (no-kvm-emulator; Macrobenchmark pending kvm group)`（来源：`<campus-root>/logs/day-in-school/main/8614be317fed68ec057987e0102d65944cb5cd45-stage30-live-singleworker.log` 中 `StageNPerformanceBenchmarkTest` 实跑标准输出）：

| 指标 | 样本 `n` | P50 (ms) | P95 (ms) | Mean (ms) | Max (ms) |
|---|---:|---:|---:|---:|---:|
| `cold_start_today_ms` | 9 | 75.91 | 117.89 | 80.42 | 117.89 |
| `cold_start_timetable_ms` | 9 | 34.42 | 47.43 | 35.76 | 47.43 |
| `cold_start_grades_ms` | 9 | 37.94 | 57.74 | 43.60 | 57.74 |
| `today_scroll_frame_ms` | 40 | 0.23 | 0.36 | 0.30 | 2.33 |
| `today_scroll_swipe_ms` | 4 | 16.02 | 25.54 | 19.10 | 25.54 |
| `global_search_100_scroll_frame_ms` | 50 | 0.21 | 2.98 | 0.68 | 3.71 |
| `global_search_100_scroll_swipe_ms` | 5 | 46.64 | 59.92 | 45.65 | 59.92 |
| `theme_light_to_dark_today_ms` | 9 | 29.11 | 32.38 | 28.04 | 32.38 |
| `font_scale_1x_to_2x_today_ms` | 9 | 13.90 | 17.44 | 13.95 | 17.44 |
| `theme_dark_font_2x_grades_ms` | 7 | 26.45 | 28.85 | 26.51 | 28.85 |

## 6. `DEVICE_TESTED 待用户` 与待确认清单（不计入自动通过）

1. **小组件真机表现（`N-13b` / `C26`）**：真实桌面拖拽缩放、系统 200% 字体缩放、厂商桌面深浅色实时切换。
2. **性能 Macrobenchmark（`AUTO-053`）**：`<devbox>` 尚未将开发机用户加入 `kvm` 组并安装模拟器镜像，TTID/TTFD 与真机掉帧率待 `kvm` 就绪或真机实测。
3. **既有真机/真校限定项**：已登录真校账号预约全链路、实况通知外观与厂商后台保活、TalkBack 真实手势朗读、`#6` 双指地图缩放、`#10` 嵩山路真实 GPS、`#18` 厂商桌面图标切换。
4. **D13 公开操作**：`task-notes/campus/issue-replies.md` 中 36 条回复草稿待用户确认后方可由主代理执行。
