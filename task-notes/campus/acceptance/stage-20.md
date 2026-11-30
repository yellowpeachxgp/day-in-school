# 阶段二十独立联调验收

2026-11-30（Asia/Shanghai），槽 10，阶段 S §12.8。范围为列车 031 合入后实际两仓常规门禁及 W6-01b 的 C22 AC‑43。现场时间使用 UTC。机读证据见 [stage-20.jsonl](evidence/stage-20.jsonl)。

## 实际冻结对和托管首轮

| 仓库 | 实际 GitHub 与开发机 main | 实际 main push 首轮 |
|---|---|---|
| Android | `4d673bf32409f67986d3f1214d8812e0b0111569` | 三个作业通过。[首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46300564689/attempts/1) |
| Cloud | `73fb582f85508b5268e9080b38caa658d40d39f8` | 作业 `141945460234` 通过。[首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46446567504/attempts/1) |

Cloud #50 实际双父 `faefc74654daddaa033408b2871dd46141efabff` / `9ae2b88fe7825a706369152911ff30a2cd3084d9`，Git 树 `8c24d78a0304f35a4a086fd4e7c69752804094f0`，逐项与 031 候选 `1b9a352bf0bc3b67f1ad23f3b83c773b77bc931f` 相同。相对第一父只变更 SDK 指南和教程回归。 [Cloud #50](https://github.com/yellowpeachxgp/cloud-in-school/pull/50)

## 低并行窗口的开发机首轮

两仓验收分支为 `acc/cis-stage-20`。Cloud 整仓先结束，再启动 Android 整仓。Android Gradle 项目并行关闭，最多 2 个 worker，保留标准缓存。门禁和教程使用 `umask 0002`，受限证据归档使用 `0077`。

| 门禁 | 起始 UTC | 退出 / 耗时 | 原件 |
|---|---|---|---|
| Android `contracts` | 15:18:59 | 0 / 1 秒 | `campus://artifacts/cis-stage-20/4d673bf32409f67986d3f1214d8812e0b0111569/contracts/` |
| Cloud `contracts` | 15:18:59 | 0 / 1 秒 | `campus://artifacts/cis-stage-20/73fb582f85508b5268e9080b38caa658d40d39f8/contracts/` |
| Android `secrets` | 15:19:00 | 0 / 7 秒 | `campus://artifacts/cis-stage-20/4d673bf32409f67986d3f1214d8812e0b0111569/secrets/` |
| Cloud `secrets` | 15:19:00 | 0 / 2 秒 | `campus://artifacts/cis-stage-20/73fb582f85508b5268e9080b38caa658d40d39f8/secrets/` |
| 严格 Cloud `cloud` | 15:19:02 | 0 / 52 秒 | `campus://artifacts/cis-stage-20/73fb582f85508b5268e9080b38caa658d40d39f8/cloud/` |
| Android `android-full` | 15:23:01 | 0 / 125 秒 | `campus://artifacts/cis-stage-20/4d673bf32409f67986d3f1214d8812e0b0111569/android-full/` |

两仓 `contracts` 的门禁回执与外层进程均退出 0。日志点名精确对端实际 main，前后回读一致。权威 Cloud 契约与 Android 副本的 Git 树为 `798ae98e6e77a3c1490eebc56dde7964bbef0059`，91 文件排序摘要为 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。两仓工作树 `secrets` 分别扫描 1,774、328 个文件，均 0 发现、0 警告。既有历史原件保留在原受限归档。

- Android JUnit 2,465 项。19 个纯 JVM 模块 1,146 项实跑，含整仓的 `:core:solver:test`。31 个 Android Debug 测试模块 1,319 项缓存，5 个模块无测试源码。用例失败、错误、跳过均为 0。两种 Lint 各 36 个任务实际通过，Debug 与未签名 Release APK 均产出。12 个 Roborazzi 比对任务已最新。保留 348 份原始 JUnit XML、双变体各 36 份最终 Lint XML、Roborazzi 原始 JSON 与两个 APK 的摘要。
- Cloud 实际 `npm test` 启用回环守卫，`CIS_REQUIRE_POSTGRES_MIGRATIONS=1`。原始 TAP 中 442 项和另 10 契约项均通过，失败、跳过、取消、待办均为 0。Docker PostgreSQL 0004–0011 八笔实库迁移与八项容器清理检查均通过。新旧待核对收据前后各 0，独占临时目录已移除。

## C22 本轮验收 AC‑43

严格 Cloud 现场的 `W6-01b AC-43：在空目录按教程编辑、重签、模拟和验证` 用例通过。另从实际 `73fb582f85508b5268e9080b38caa658d40d39f8` 工作树取指南 §10 并执行其原始 Bash 块。指南 blob `21e097adeec3d6395217fa7817b185874b020b34`，代码块 SHA-256 `69828a3081906368adc13d3be82f1c51f55c63bf78a253028a3c2edc7299c228`，Node `v22.23.5`。第一条命令开始时教程目录为空，包含编辑后的合成插件名称、卡片标题和声明式数据。 [冻结指南](https://github.com/yellowpeachxgp/cloud-in-school/blob/73fb582f85508b5268e9080b38caa658d40d39f8/docs/PLUGIN_SDK_GUIDE.md)

两次观察均实录 `keygen → init → validate → sign → simulate → doctor → pack → verify` 的八个 CLI 进程退出 0，教程 Bash 也退出 0。首次 15:24:30 UTC 的额外 ZIP 归档检查遗漏了 SDK 允许的公钥项，归档检查退出 1，原始命令回执与该检查结果在 `campus://artifacts/cis-stage-20/73fb582f85508b5268e9080b38caa658d40d39f8/ac43/`。补齐封闭集核对后，15:26:44 UTC 使用相同指南从另一空目录复跑，产物检查退出 0，原件在 `campus://artifacts/cis-stage-20/73fb582f85508b5268e9080b38caa658d40d39f8/ac43-readback/`。

| 验收点 | 实际结果 |
|---|---|
| 校验与签名 | 目录清单通过，临时密钥环重签两个产物 |
| 离线模拟 | 6 个槽位，`home.cards` 展示「模拟自习卡片」，`showCardData` 读取「空位 12」和合成溯源 |
| doctor | 11 项全通过，含 `signature.verify`、`pack.readiness` |
| 打包与验证 | ZIP 封闭集、CRC、编辑后的清单和数据核查通过，`verify` 以 `zip` 输入、`keyring` 验证 2 个签名产物 |
| 清理 | 教程使用回环守卫与合成数据。临时密钥环、工作目录已移除，Cloud 源工作树前后干净 |

合成 ZIP 摘要 `042d459dd45b365168840bfc1ca3ba9cf3ed38f047856169003cdfed3b442f12`，私钥未进入归档。教程止于本地包验证，未调用发布或安装接口。C22 本轮结论限于 AC‑43。

## 030 与 031 的列车证据单列

- 030 的 Android 候选 `b32585258e2087d62874dddf0b738f7a2e87b623` 首轮 `android-full` 在 322 秒退出 1，原日志标记 `:core:solver:test` 失败。原日志与回执逐字节副本在 `campus://artifacts/cis-stage-20/73fb582f85508b5268e9080b38caa658d40d39f8/train-comparison/030-android-first-failure/`。
- 031 的 Cloud 候选 `1b9a352bf0bc3b67f1ad23f3b83c773b77bc931f` 同轮 `cloud` 56 秒退出 0，共 442 与 10 项，`contracts` 和 `secrets` 也退出 0。原件副本 `campus://artifacts/cis-stage-20/73fb582f85508b5268e9080b38caa658d40d39f8/train-comparison/031-cloud-candidate/`。 [031 候选托管首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46445014774/attempts/1)

两仓实际常规门禁和 AC‑43 本轮验收通过。报告待另一独立审阅者交叉复核。证据范围为 §12.8，正式 §14 另跑。
