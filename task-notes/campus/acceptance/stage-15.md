# 阶段十五独立联调验收

## 冻结对与逐笔合并

2026-11-29 UTC，Fermat 作为槽 10 独立执行列车 025 合入后的 §12.8 阶段联调。GitHub 与开发机实际 `main` 已回读，开发机两仓 `acc/cis-stage-15` 分支分别固定到下表末行的 Android 和 Cloud 合并提交。机读证据见 [stage-15.jsonl](evidence/stage-15.jsonl)。

| 仓库与 PR | 实际合并 SHA | 列车对应 SHA | 两者共同的 Git tree |
|---|---|---|---|
| [Android #184](https://github.com/yellowpeachxgp/day-in-school/pull/184) | `2dd786cdd0857d97b843766fee7be834d8a16546` | `2e13139445d310faffc4ce584f17d460ad2ffedd` | `b04c6ce364db0af1e4c31126f3e9d8e941cf77f0` |
| [Android #198](https://github.com/yellowpeachxgp/day-in-school/pull/198) | `fa34f143e83d0d4dba8fcfa95c10cfc082f3c115` | `2976b3f66f398cb70ec5374a2a6777d1f6a10480` | `a218ba0538ea34ddef1e26d7cb25b7dc098ecf74` |
| [Android #199](https://github.com/yellowpeachxgp/day-in-school/pull/199) | `4e7a9a2e16965bd0389612f93eaf9dd76962f73b` | `45e1e1ac26747d02319e317b112a377bba32a4ed` | `6f83ba9a0bc736f9fd4498d697b9d07416f98863` |
| [Android #200](https://github.com/yellowpeachxgp/day-in-school/pull/200) | `992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5` | `97064806eb33c9fdc598358e2b1ccdb169d7d8ad` | `afd995f19d5044ac3dfe3c513675e943b34698b6` |
| [Cloud #39](https://github.com/yellowpeachxgp/cloud-in-school/pull/39) | `e615d16ce42efc1cc6c63a131d546e1829e2c3db` | `d73e4bf550dfe69167d34bb8bc6b673b9d1fa2f8` | `ecef6fbafcb741c52b55a4665f1313f68ca56505` |
| [Cloud #45](https://github.com/yellowpeachxgp/cloud-in-school/pull/45) | `7143168400a9614dcae87c11346c8e0ddfa61919` | `c50184e866a1f840609b6aafd330883963a934bf` | `9d4396770ec2f8509f58e53f679387db6effefd2` |

六笔均沿各自主线首父顺序比较，实际提交与列车候选的第二父逐笔相同。Android 首父基线为 `f64f441a7e902efc0ff028d7c175453854065f01`，Cloud 首父基线为 `9822d94bc46489468b8045274ac7fb9d412a1560`。本轮冻结 Android `992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5`，Cloud `7143168400a9614dcae87c11346c8e0ddfa61919`。

## Android 托管首轮阻断

Android 实际主线 `992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5` 的推送托管 `46278932957` 第一次失败。作业 `141396470378` 在 `:feature:degree:testDebugUnitTest` 完成 8 项，其中 `DegreeViewModelTest.overrideRequiresReason` 失败，进程退出 1。Roborazzi、Debug/Release Lint、APK 构建随后均跳过。跨仓契约与架构护栏两个作业成功。 [托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46278932957/attempts/1) · [失败作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46278932957/job/141396470378)

后续修复由主代理独立处理，修复 PR 待登记。开发机固定 SHA 的对应测试由缓存提供，作为现场区分记录。阶段 15 保留这项托管首轮阻断。

Cloud 的两笔实际主线托管均为 push 首次成功。最终 Cloud 作业日志包含回环 guard 预加载、442 项测试和 AC34 官方合成示例，以及 PostgreSQL 0011 通过。 [前一笔 46278641000](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46278641000/attempts/1) · [冻结点 46278660466](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46278660466/attempts/1)

## 独立现场首轮与 C28

| 门禁 | UTC 起始 | 实际退出码 / 耗时 | 首轮原件 |
|---|---|---|---|
| Android `contracts` | 15:40:29 | 0 / 1 秒 | `campus://artifacts/cis-stage-15/992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5/contracts/` |
| Cloud `contracts` | 15:40:29 | 0 / 1 秒 | `campus://artifacts/cis-stage-15/7143168400a9614dcae87c11346c8e0ddfa61919/contracts/` |
| Android `android-full` | 15:41:35 | 0 / 147 秒 | `campus://artifacts/cis-stage-15/992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5/android-full/` |
| Cloud 严格 `cloud` | 15:41:34 | 0 / 57 秒 | `campus://artifacts/cis-stage-15/7143168400a9614dcae87c11346c8e0ddfa61919/cloud/` |
| Cloud `secrets` | 15:43:42 | 0 / 1 秒 | `campus://artifacts/cis-stage-15/7143168400a9614dcae87c11346c8e0ddfa61919/secrets/` |

门禁进程用默认 `umask 0002`。归档用 `umask 0077`，原件留存后才重建工作树执行后续门禁。

Dirac 的实际 main 双向 `contracts` 原件经回读，在同一对 SHA 上均退出 0。与本次两个独立门禁的对端一致。Cloud 权威和 Android 副本各 91 个文件，Git 树 `798ae98e6e77a3c1490eebc56dde7964bbef0059`，排序清单 SHA-256 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。Dirac 原件 `campus://artifacts/cis-auto024-train025.8tkpbr1_/`。

Cloud 首轮现场 442 项通过，0 失败、取消和跳过，后续契约运行时一致性另有 10 项通过。`npm test` 日志实际执行 `node --import ./tests/helpers/isolate-test-fetch.mjs --test --test-concurrency=4 tests/*.test.mjs`。强制实库开启，0005–0011 七笔迁移和八项容器生命周期通过，分支收据目录均为 0 待核对项，专用临时目录已清理。

C28 实际校验 182 条 active 的双向路由与 OpenAPI，一共 13 条 Moments 路由。12 条 reserved 均返回 `501 FEATURE_NOT_ENABLED`。兼容证据限于现场运行，并随对应 TAP 留档。

## Android 全量的实跑与缓存

Gradle 第一遍 3,190 个任务，1,839 个执行、1,351 个缓存。第二遍 19 个纯 JVM 测试任务实际执行，62 个依赖任务已最新。

| 项目 | 实跑 | 缓存 |
|---|---|---|
| Android Debug JUnit | 8 模块，359 项 | 21 模块，826 项 |
| JVM JUnit | 19 模块，1,141 项 | 0 |
| Roborazzi | 8 模块，95 张匹配 | `core:ui-runtime` 49 张匹配 |

合计 2,326 项 JUnit 均通过，其中 1,500 项实际执行。Android 另有 5 个 `NO-SOURCE` 模块。Debug 实际执行的模块是 `app`、`widget:common`、`feature:grades`、`feature:timetable`、`feature:today`、`feature:map`、`feature:settings`、`feature:dorm`。两种 Lint 各 34 个模块实际执行；双 APK、依赖方向及行数护栏通过。现场 `feature:degree` 的 JUnit 由缓存提供。

首轮归档含 328 份 JUnit XML、16 张必要基线图、9 份 Roborazzi 汇总、双 Lint 原件及门禁命令和日志。Android APK 摘要为 Debug `e6c5d433538a0dfc3543213a21c8d1cd6ee1857859638a5b8f8ca1e09c7c84f3`、未签名 Release `9b3c3d2c188d252c43dfbb0fae7812f42da86e1715772477770768225e71ccb4`。

## C22 AC01、AC02 与 AC03

AC01 现场契约套件验证两份签名示例和 CLI `init` 四种输出通过正式 Schema。删掉必填字段的对照被拒绝。

AC02 两仓同步同一组 74 份共享夹具，含 12 份正例、62 份反例。Cloud 正式入口和 SDK 逐份对照通过或拒绝及规范错误码。Android `:core:school-packages:test` 本轮实际执行，`ExtensionManifestV2RuntimeConformanceTest` 的 7 项通过，包括同组夹具逐份校验。AC03 的六个槽位和保留槽位在权威矩阵、SDK 与 Android 一致，保留的社区槽位有拒绝断言。

## C22 AC34 与 AC35 的 Cloud 证据

AC34 用户批准的是模拟示例。Cloud 实际通过 TAP 259，官方维修预约示例首次加载、槽位渲染，卡片显示 `SIMULATED` 和 `UNVERIFIED`，报名按钮明确为演示非真实入口。`open_url` 和 `show_data` 只验证命令输出。新增权限需要确认，确认后升级；随后回滚并卸载，清理权限、存储和缓存。Cloud 托管和开发机均使用合成夹具与回环 guard，本轮无外部真实写入。

AC35 Cloud 冻结点 TAP 260、261 通过，第二发布者完成运行时生命周期，宿主输入摘要一致。旧 #45 头 `4b379fd94ab088a89287289e88fd7ad1da986e6c` 有两个隔离断网构建器的 OCI A/B 原件，本轮使用 SHA-256 固定的 `read-oci.py`（`07e4441edbafcb51cc663ca4646176f0184d7fb57191ee01ee8c06e6d7c578d7`）只读重核两份归档。

两份旧 OCI 各 62,138,368 字节、逐字节相同。归档 SHA-256 均为 `a68531148e29d3b0ae5bd52de06f6b5e619cbca32a4c9cfc9f5e1c5a92f429af`，manifest 均为 `sha256:9239a9ce84a3f7c78efd3dd5c4ca729c2c69e192e9bbaa2897075f8f34b5618f`。两份原始 ZIP 均为 0，六份文本夹具和两款参考插件保留。重核回执 `campus://artifacts/cis-stage-15/7143168400a9614dcae87c11346c8e0ddfa61919/oci-history-recheck/`。

冻结 Cloud 合并树相对这份旧 OCI 有 81 个 `contracts/` 文件变化，且 Dockerfile 把契约复制到镜像中。已安装的 `cis-gate` 提供 Android、Cloud、契约和扫描门禁，冻结 Cloud 的新 OCI A/B 构建未完成。Android #201（`6b1bf5575cf736677689e535ab33a00e82b33d56`）仍独立。AC35 保留部分证据，完整验收待同一最终冻结对上的冷 APK、OCI 及第二人安全复核。 [Cloud #45](https://github.com/yellowpeachxgp/cloud-in-school/pull/45) · [Android #201](https://github.com/yellowpeachxgp/day-in-school/pull/201)

## AC34 Android 无缓存实跑

Android 首轮的 `core:ui-runtime` 原件为缓存。在原件归档后，以同一冻结 SHA 通过 `cis-gate day-in-school acc/cis-stage-15 quick :core:ui-runtime` 关闭缓存补做，两端完整生命周期均有现场记录。专项 15:45:50 UTC 开始，60 秒实际退出 0。53 个 Gradle 任务均执行，75 项 JUnit 通过，49 张截图全部匹配。

`W605PluginEndToEndTest` 实际安装签名官方示例，加载并渲染服务槽，记录允许的 `open_url` 命令，新增权限等待确认后升级，随后回滚并卸载。`W605PluginSlotPolicyUiTest` 在真实槽位策略下断言「打开报名页（演示·非真实入口）」可见并点击，命令由测试回调接收。两端均使用合成夹具，真实校方与外部服务无业务写入。Android 的第二发布者生命周期用例亦实际通过，作为 AC35 的运行时部分。

专项原件 `campus://artifacts/cis-stage-15/992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5/ac34-quick/`，含 9 份 JUnit XML、测试对照汇总、16 张必要基线图、命令和原始日志。

## 验后回读与结论

Android `secrets` 于 15:49:22 UTC 开始，9 秒实际退出 0，1701 个文件为 0 发现、0 警告。Cloud 冻结点同样 0 发现、0 警告。原件 `campus://artifacts/cis-stage-15/992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5/secrets/`。

2026-11-29T15:49:21Z 两仓 GitHub 与开发机 `main` 仍与冻结点一致，报告更新前两条开发机验收 ref 仍为实际冻结 SHA。

阶段 15 因 Android 托管首轮失败而阻断。开发机全量、严格 Cloud、双向契约和两仓扫描均通过，AC34 两端合成实跑通过，AC35 保留部分证据。独立交叉复核待安排，本报告范围为 §12.8。
