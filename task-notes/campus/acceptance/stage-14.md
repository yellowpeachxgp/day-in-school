# §12.8 阶段 14 联调报告

## 列车 024 冻结点

| 项目 | 凭据 |
|---|---|
| 日期与执行 | 2026-11-29 UTC，槽 10 独立执行，第二人交叉复核待办 |
| Android | `f64f441a7e902efc0ff028d7c175453854065f01` |
| Cloud | `9822d94bc46489468b8045274ac7fb9d412a1560` |
| Android Git 树 | `9642065e5d31c2e6ee4dbc1502279f0ce8c4738b`，与列车候选 `8457b4836c6c098b6b33492a3db187bd9c97a40f` 相同 |
| 启动前回读 | 两仓 GitHub `main` 于 14:07:07 UTC，开发机两仓裸库 `main` 于 14:07:10 UTC，均与冻结点相同 |
| 现场分支 | 两仓 `acc/cis-stage-14` 各指向其冻结提交 |
| 机读证据 | [stage-14.jsonl](evidence/stage-14.jsonl) |

Android 首父链依次合入 #194 `6500c89c25c8a0191a7571d7a7d166dac729d152`、#195 `2bac9fb6a53fb7f49bbd153d2057f011c42c9073`、#197 `f64f441a7e902efc0ff028d7c175453854065f01`。Cloud 冻结点为 #42 的正式合并提交，常规 `npm test` 已预加载回环 guard。 [#194](https://github.com/yellowpeachxgp/day-in-school/pull/194) · [#195](https://github.com/yellowpeachxgp/day-in-school/pull/195) · [#197](https://github.com/yellowpeachxgp/day-in-school/pull/197) · [Cloud #42](https://github.com/yellowpeachxgp/cloud-in-school/pull/42)

## 开发机原始门禁

命令前缀 `ssh "$CIS_DEVBOX" <campus-root>/bin/cis-gate`。所有 gate 进程以 `umask 0002` 启动，`077` 用于归档目录。门禁原件、资源采样和命令摘要分别位于对应归档。

| 仓库与门禁 | 起止 UTC | 退出码 / 耗时 | 归档目录 |
|---|---|---:|---|
| day-in-school `acc/cis-stage-14 contracts` | 14:08:39–14:08:40 | 0 / 1 秒 | `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/contracts/` |
| cloud-in-school `acc/cis-stage-14 contracts` | 14:08:39–14:08:40 | 0 / 0 秒 | `campus://artifacts/cis-stage-14/9822d94bc46489468b8045274ac7fb9d412a1560/contracts/` |
| day-in-school `acc/cis-stage-14 android-full` | 14:08:42–14:10:08 | 0 / 86 秒 | `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/android-full/` |
| cloud-in-school `acc/cis-stage-14 cloud` | 14:08:42–14:09:36 | 0 / 54 秒 | `campus://artifacts/cis-stage-14/9822d94bc46489468b8045274ac7fb9d412a1560/cloud/` |
| cloud-in-school `acc/cis-stage-14 cloud`，显式实库 | 14:10:36–14:11:25 | 0 / 49 秒 | `campus://artifacts/cis-stage-14/9822d94bc46489468b8045274ac7fb9d412a1560/cloud-strict/` |
| cloud-in-school `acc/cis-stage-14 secrets` | 14:13:30–14:13:32 | 0 / 2 秒 | `campus://artifacts/cis-stage-14/9822d94bc46489468b8045274ac7fb9d412a1560/secrets/` |

Cloud 常规首轮 437 项通过，零跳过。首轮启动遗漏显式的实库强制开关，仍归档首轮原件。随后在同一冻结分支开启 `CIS_REQUIRE_POSTGRES_MIGRATIONS=1` 单独跑严格 `cloud`，437 项通过，失败、取消、跳过、待办均为 0。TAP 261–268 为八个 PostgreSQL 0004–0011 实库迁移，另有八项容器生命周期用例。两种收据目录均清空。正常全量中的 W4-07 一并保留，学校回执使用合成数据。两仓 `contracts/` 树均为 `84e8c885b0c1c07d812b6b7c9aa8752398c0a82b`，两个现场门禁各确认冻结对端。

## Android 首轮归档与缓存

常规首轮从独占工作树检出。Android JUnit 1185 项、纯 JVM 1138 项，共 2323 项通过，失败、错误和跳过为 0。首轮 1359 个 Gradle 任务命中构建缓存，其中 29 个 Android 单测任务命中缓存，纯 JVM 测试第二遍使用 `--no-build-cache`。Debug、Release Lint 各 34 模块，Debug 和未签名 Release APK 生成，`dep-check`、`file-line-gate` 均通过。

已封存 328 份 JUnit XML、68 份 Lint XML、596 份 JUnit HTML 报告及配套文件、153 份 Roborazzi JSON、144 张冻结基线。九模块的 144 张比对记录全部匹配，未发现独立渲染 PNG。5 个 `NO-SOURCE` 模块没有相应 XML。归档根为 `campus://artifacts/cis-stage-14/f64f441a7e902efc0ff028d7c175453854065f01/android-full/`，原始产物在其 `outputs/` 下。

## C10 与 C27 复验范围

[stage-13 报告](https://github.com/yellowpeachxgp/day-in-school/blob/0cca642df5497f9d5455f41aa1e68fcd1f5d761d/task-notes/campus/acceptance/stage-13.md) 的五项主线阻断为调用方单独取消与清零、撤权重叠、响应异常清理、合法 HTTP 状态映射、单次 POST。其 C10 与 C27 历史记录分别为 `20b07893-2e35-4379-9d46-566d92968e50` 和 `12f7d343-3848-4772-946b-34075591e496`。#194 已进入冻结点。两核心模块无缓存重点复验正在执行。

C27 完整全表擦除尚待 #180，已处置的历史标识不进入本轮证据。R0-6 完整历史扫描与双人复核留正式终验。 [#180](https://github.com/yellowpeachxgp/day-in-school/pull/180)

## C26 已验证范围与待验

四款旧小组件 15 张首轮比对记录匹配。Cloud #42 的调度与写入授权证据属于合成 Cloud 环境。Android #187 的完整新版三阶段调度、完整 R0-7 与相关设备验收仍待验。 [#187](https://github.com/yellowpeachxgp/day-in-school/pull/187)
