# 阶段十七独立联调验收

## 实际冻结对与列车合并

2026-11-30（Asia/Shanghai），槽 10 独立验收列车 027 后实际主线，范围为 §12.8。UTC 用于全部现场回执。GitHub 与开发机的 `main` 各自回读一致，先实跑两仓 `main contracts`。随后把两仓开发机验收分支固定到两条实际主线提交。机读证据见 [stage-17.jsonl](evidence/stage-17.jsonl)。

Android 固定 `9a9b55e47edc9c3c337c6595aad5908f2e6e9659`，Cloud 固定 `faefc74654daddaa033408b2871dd46141efabff`。Android 六笔、Cloud 一笔逐笔验证各自首父串联、同一第二父与同一 Git tree。

| 合并 | 实际 SHA | 列车对应 SHA | Git tree |
|---|---|---|---|
| [Android #178](https://github.com/yellowpeachxgp/day-in-school/pull/178) | `4562e0e5d86c8e4c259f3432cd18810612bc60b8` | `b678e84e76e00c0f85ce4bd8e7c2f9667566209e` | `ce28adefbd33086e1b2f6a3d4b56d17b41d0cec9` |
| [Android #201](https://github.com/yellowpeachxgp/day-in-school/pull/201) | `880354ea19194891095a71c779ded48d313be538` | `ad0f8c5b516d956a252febf53ffaaa466f863ed1` | `f690419f68a11565644e1d6f21b22f3a3dff7cca` |
| [Android #203](https://github.com/yellowpeachxgp/day-in-school/pull/203) | `380e765bee0679556090c43175afd5babb063a3e` | `1a67b8e34fc2af57d9f1ef1836762b777e7a695e` | `8a31632819ac16131f55b5879c4e1f26461574dc` |
| [Android #204](https://github.com/yellowpeachxgp/day-in-school/pull/204) | `bd5bad6cbfd3ef33dc4a99e2fa0f5a17c4096aa3` | `b2993926a0fd616533c47c800cafbe6efef48b55` | `8eae1b0eb8f798b8b16db1b9e1fa0848d853edff` |
| [Android #185](https://github.com/yellowpeachxgp/day-in-school/pull/185) | `7b9d460cf5219365d27b7cf340b0a0cfbff68143` | `7d9db63d0f545a63e5f90adcb2584a3280e7fbba` | `8323e15a0aa9d5a0b3e529b88ad6fcaab05a4a72` |
| [Android #206](https://github.com/yellowpeachxgp/day-in-school/pull/206) | `9a9b55e47edc9c3c337c6595aad5908f2e6e9659` | `3524d93f15054f2d206dbcf6d65aba48bf893161` | `209dbc2bad94951c4725aab2b4e6df26391c4b63` |
| [Cloud #47](https://github.com/yellowpeachxgp/cloud-in-school/pull/47) | `faefc74654daddaa033408b2871dd46141efabff` | `e76773210efffc203b3a628bf6a9560b38263d7e` | `2f1aed087bcd5202daee132c685bb7ccd923b00d` |

## 实际主线契约与冻结点现场

| 门禁 | UTC 起始 | 实际退出码 / 耗时 | 原件 |
|---|---|---|---|
| `day-in-school main contracts` | 17:12:36 | 0 / 1 秒 | `campus://artifacts/cis-stage-17/9a9b55e47edc9c3c337c6595aad5908f2e6e9659/main-contracts/` |
| `cloud-in-school main contracts` | 17:12:35 | 0 / 2 秒 | `campus://artifacts/cis-stage-17/faefc74654daddaa033408b2871dd46141efabff/main-contracts/` |
| `day-in-school acc/cis-stage-17 secrets` | 17:14:47 | 0 / 16 秒 | `campus://artifacts/cis-stage-17/9a9b55e47edc9c3c337c6595aad5908f2e6e9659/secrets/` |
| `cloud-in-school acc/cis-stage-17 secrets` | 17:14:47 | 0 / 1 秒 | `campus://artifacts/cis-stage-17/faefc74654daddaa033408b2871dd46141efabff/secrets/` |
| `day-in-school acc/cis-stage-17 android-full` | 17:15:41 | 0 / 121 秒 | `campus://artifacts/cis-stage-17/9a9b55e47edc9c3c337c6595aad5908f2e6e9659/android-full/` |
| `cloud-in-school acc/cis-stage-17 cloud`（强制 PostgreSQL） | 17:15:41 | 0 / 58 秒 | `campus://artifacts/cis-stage-17/faefc74654daddaa033408b2871dd46141efabff/cloud/` |

两边实际 `main contracts` 的内层门禁回执、外层进程均为 0。Android 校验脚本、Cloud `contract:check` 及双向目录比较完成，日志分别指向另一仓精确 `main`。双方各 91 个契约文件，Git 树 `798ae98e6e77a3c1490eebc56dde7964bbef0059`，排序文件摘要 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。

Cloud 实际通过 442 项与另 10 项契约测试，失败、取消、跳过与待办均为 0。原始 `npm test` 确认回环 guard，`CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 强制真实库，0005–0011 七笔迁移和八项容器收尾通过，新旧待核对收据均为 0，专用临时目录已清理。C28 的 182 条 active、13 条 Moments 与 12 条 reserved 现场核对通过。12 条保留端点统一返回 `501 FEATURE_NOT_ENABLED`，无对应领域副作用。

Android 首轮 3,287 个 Gradle 任务中 1,893 个执行、1,394 个缓存。第二遍 19 个纯 JVM 测试任务实际执行，62 个依赖任务已最新。两种 Lint 各 35 个模块，Debug 和未签名 Release APK 均产出，架构护栏通过。

| Android 首轮 | 真实执行 | 缓存 |
|---|---:|---:|
| Debug JUnit | 5 模块 253 项 | 25 模块 975 项 |
| 纯 JVM JUnit | 19 模块 1,146 项 | 0 |
| Roborazzi | 50 张匹配 | 98 张匹配 |

合计 2,374 项 JUnit，1,399 项实际执行。5 个 Android 模块为 `NO-SOURCE`，失败、错误与跳过均为 0。首轮采用默认 `umask 0002`，按 `0077` 归档 339 份 JUnit XML、20 张必要基线图、Roborazzi 汇总、原始命令和日志后，才重建工作树做专项。

## C20 分支、材料与导航

- `FlowRunnerTest` 实跑 11 项，`ProceduresViewModelTest` 实跑 9 项。条件分支进入个人材料清单，经正常转诊与应急分支对照。来源链接异常可查看来源并反馈。次日复审提醒与流程定义变更时的旧进度冻结均通过。
- `ProcedureMapTargetResolverTest` 与 `MapPlaceTargetTest` 均实跑，校区和楼宇按身份定位，未知或无效地点拒绝。`GuideTimelineSourceTest` 实跑 9 项，已排定步骤可投影，过期与无效状态保留其他事件。`TodayProcedureReminderUiTest` 实跑，提醒可更新和移除。
- `MainActivity` 的办事导航入口已核对。`ProceduresScreenRoborazziTest` 的等待分支、应急、普通转诊和复核到期四张基线均实际匹配。流程、来源与备份验证使用隔离夹具和本地数据。

流程原件 `campus://artifacts/cis-stage-17/9a9b55e47edc9c3c337c6595aad5908f2e6e9659/android-full/build/feature/procedures/`。首轮中，Room 新旧备份兼容和 Vault 导出测试来自缓存。

在冻结 Android SHA 上，`cis-gate day-in-school acc/cis-stage-17 quick :core:guide-android :core:vault`（17:20:01 UTC 起、155 秒）内外层退出均为 0。两个 Debug 测试任务均实际执行，129 项通过，缓存、失败、错误和跳过均为 0。归档 21 份 JUnit XML。

- `VaultProcedureBackupCompatibilityTest` 验证合成 V14 旧备份恢复到新版及跨档案拒绝、新全量备份由旧读取器恢复基础字段并由新读取器保留分支材料、两种 V14 读取器恢复旧内联进度、合并恢复时材料归属隔离及后续写入清理陈旧行。
- `GuideBackupExportTest` 验证常规导出修复旧恢复的遗漏，保留不透明记录和来源，多个流程各自恢复对应材料。内置流程包与材料恢复套件各有 4 项实际通过，包含内置包签名与应急/普通两条分支。
- 兼容性结论来自合成 V14 备份与读写器、Room 回归。旧 APK 实机恢复未运行。

专项原件 `campus://artifacts/cis-stage-17/9a9b55e47edc9c3c337c6595aad5908f2e6e9659/c20-quick/`。

## C22 第二发布者与宿主树

`PluginRuntimeNonInterferenceTest.secondPublisherLifecycleWritesNothingIntoHostSourceTree` 在 Android 全量实际执行并通过。测试 blob `3e7e1af771185e0c7e1056b52b6dd8eaee3d78c3` 与 #201 精确头相同。真实安装器执行第二发布者包安装、授权确认升级、停用并检查命令不可用、再启用、回滚和卸载。命令判定与资源使用在合成范围内。

Git 宿主树前后均为 `209dbc2bad94951c4725aab2b4e6df26391c4b63`，归档前跟踪树和工作树检查均干净。普通构建的 Debug APK 摘要 `70c3a3bb842e706118089a1d7f2c6c4b30e92ffe6d5a2e9db05eac8ab75fd2de`，未签名 Release APK 摘要 `56a7b121e5c9ce1b43251f59f9262c074582607d4fa6c3227c2c54754cbdccbf`。

现有 `cis-gate` 无第二发布者冷 A/B APK 或 OCI 构建目标。冻结对的冷 APK 对照及 Cloud OCI 未运行，C22 本轮结论限于 #201 的运行时与宿主源码。 [Android #201](https://github.com/yellowpeachxgp/day-in-school/pull/201)

## C27 / R0-6 脱敏与历史预检

Android `secrets` 通过环境开关实际执行 #185 的 14 项历史合成自测。工作树扫描器的独立合成自测有 26 个正例发现，负例为 0。Android 当前工作树扫描 1741 个文件，Cloud 328 个，两边均 0 发现、0 警告。当前文件已由各自脱敏 PR 处理，旧 Git 祖先仍可达。 [Android #203](https://github.com/yellowpeachxgp/day-in-school/pull/203) · [历史工具 #185](https://github.com/yellowpeachxgp/day-in-school/pull/185) · [Cloud #47](https://github.com/yellowpeachxgp/cloud-in-school/pull/47)

在开发机以 Android 冻结工具预检两仓新祖先。预检只做只读扫描，使用各仓已审阅的基准与增量证据，合并时核对共同基线、事件去重及证明引用。阶段回执仅保存确切 SHA、退出码、覆盖、已匹配证据和匿名分类计数。

| 仓库 | 扫描器退出码 | 可达提交 | 已扫描路径对象 | 证据匹配 | 需复核分类 |
|---|---:|---:|---:|---:|---|
| Android | 1 | 1746 | 6293/6293 | 534/534 | 公开拓扑 4 个工具分组 / 10 次，拓扑待复核 1/1，待复核 1/1 |
| Cloud | 1 | 451 | 1545/1545 | 535/535 | 公开拓扑 4 个工具分组 / 18 次，拓扑待复核 1/1 |

用户先前批准的三组共 24 次处置继续单列，T1 两条未知由用户复核。新祖先的当前工具计数按作用域、规则、类别和匿名指纹分组，并保持扫描器退出 1。当前计数只用于复核，先前处置不自动扩展到新覆盖结果。R0-6 历史闭环与另一人扫描仍待完成。

用同一冻结扫描器与同一证据集合预检列车前成对基线。Android `1cd8568946c1e1642105d8be0605e09d94958d5e` 为 1,698 提交、6,119/6,119 路径对象，Cloud `7143168400a9614dcae87c11346c8e0ddfa61919` 为 449 提交、1,540/1,540 路径对象。两边同样退出 1，公开拓扑计数分别保持 4 组 / 10 次与 4 组 / 18 次。Android 的待复核 1/1 保持，当前覆盖在两仓各另有拓扑待复核 1/1。基线回执 `campus://artifacts/cis-stage-17/9a9b55e47edc9c3c337c6595aad5908f2e6e9659/history-baseline-compare/`。

C27 的 `activeProfileEraseClearsBothRowsAndLeavesOtherOfflineProfileIntact` 在同头无缓存复验通过，验证当前离线档案的进度及材料记录均擦除，另一档案的数据仍可读。历史项按上表保持待复核。

去原值的运行回执 `campus://artifacts/cis-stage-17/9a9b55e47edc9c3c337c6595aad5908f2e6e9659/history-preflight/`，Android 与 Cloud 各自的 receipt JSON。

## 实际主线托管

Cloud `faefc74654daddaa033408b2871dd46141efabff` 的 `main` push 首轮已通过。 [Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46287935907/attempts/1)

Android `9a9b55e47edc9c3c337c6595aad5908f2e6e9659` 的 `main` push 首轮在 17:26:08 UTC 成功。跨仓契约、架构、全量测试与双 Lint/APK 三个作业均成功。截取的首轮状态中各作业的步骤无失败、跳过或取消。 [Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46288085413/attempts/1) · [跨仓契约](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46288085413/job/141425213894) · [架构](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46288085413/job/141425214080) · [全量及 APK](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46288085413/job/141425214125)

Cloud 首轮在 17:09:38 UTC 成功，且唯一门禁作业 `141424740459` 成功。 [Cloud 门禁](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46287935907/job/141424740459)

## 阶段结论与交叉复核

| 验收范围 | 结论 | 证据边界 |
|---|---|---|
| C20 | 通过 | 027 的合成办事流程、地图与提醒、界面对照和新旧备份读写已实际验证。 |
| C22 | #201 生命周期通过；冷实物未运行 | 第二发布者真实安装器与宿主树已核对。冷双 APK 与 OCI 对照待有相应门禁后验证。 |
| C27 / R0-6 | 当前工作树及合成隔离通过；历史复核阻断 | 当前两仓工作树 0 发现；历史退出 1，T1 两条及匿名新增计数待复核。 |
| C28 | 通过 | 两个实际 main 契约双向核对，Cloud 现场主动与保留路由断言通过。 |

本轮仅为 §12.8 阶段联调。业务执行限定在合成夹具、回环和专用测试数据库。真校方、真实账号、真机与正式 §14 终验均未执行。报告交叉复核和另一人独立秘密扫描待完成。
