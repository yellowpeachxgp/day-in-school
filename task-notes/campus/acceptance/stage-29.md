# 阶段 29 实际主线联调（§12.8）

列车 043 合入 #233 后执行。**本轮 C19 联调及指定现场门禁通过。** 阶段 S 的 §14 终验结论仍为不通过，W4-07 修复待完成，阶段 N 保持关闭。

## 实际主线与契约

开跑与收尾均回读 GitHub 和开发机两仓 `main`。[双端回读与托管回执](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/freeze.json)。

| 仓库 | 实际 main | 源码树 | 托管 push A1 |
|---|---|---|---|
| Android | `c8021ebf76c599f00a8b5c08edb32cbe5f4bacb1` | `9a464c4259f3deee67b796e45dc464ddf418d62d` | [46549827816](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46549827816/attempts/1) 通过 |
| Cloud | `14c3b233f760535032dac729c45fcaa59c81b26d` | `b2a9ebd4c65c82b5e50d81a2bab78b2fbbc39adf` | [46547339584](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46547339584/attempts/1) 通过 |

契约 Git 树均为 `c19622a6e25523941948ec102620dc3b1598300c`，共 91 文件。实际 `main contracts` 双仓各执行一次，内层验证、对端字节比对和外层均退出 0。Cloud 内层 TAP 10/10。最初的调度脚本在 Cloud 门禁成功后重复创建证据目录，原退出 1；随后 Android 单独首次执行，Cloud 保留首轮。[Android 契约](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/contracts/day-in-school/) · [Cloud 契约](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/contracts/cloud-in-school/)。

## Android 实际主线首轮

```sh
tools/devbox/cis-c19 main c8021ebf76c599f00a8b5c08edb32cbe5f4bacb1 14c3b233f760535032dac729c45fcaa59c81b26d android-full
```

北京时间 09:05:53 启动唯一重型，09:12:16 释放，09:12:22 完成原件保全。启动前检查 PAUSE 与 24 GiB 可用内存，门禁子进程 umask 0002，归档 077。原包装器先执行当前文件 `secrets`（0），再执行 `android-full`（0，376 秒，单 worker）。归档退出 0。[新工具原始索引](campus://artifacts/cis-c19-c8021ebf76c5-14c3b233f760-android-full.p6lz0es5/) · [场内命令](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/command.txt)。

- JUnit 392 份，合计 2753 项，失败、错误、跳过均 0。21 个测试任务实跑 1379 项，31 个测试任务缓存回放 1374 项。纯 JVM 无缓存第二段、依赖方向和文件行数护栏完成。[JUnit 原件与执行方式](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/junit-index.json) · [任务状态](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/task-execution.json)。
- Debug、Release Lint 各 38 模块均执行，各保全 38 份 Lint XML。Debug APK 和未签名 Release APK 均实际构建并归档。16 项 Roborazzi 比对共 208 张图，新增与变化均 0。[Lint 索引](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/lint-xml-index.json) · [截图索引](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/screenshot-index.json) · [1,072 份原件的 SHA-256 索引](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/native-files.json)。

| APK | 字节 | SHA-256 |
|---|---:|---|
| [debug](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/raw/app/build/outputs/apk/debug/app-debug.apk) | 168630902 | `b6276333c6d08dcbec0a3271b17d414dc6ebe1bb9ea4b737aec276fc6748a34c` |
| [release](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/raw/app/build/outputs/apk/release/app-release-unsigned.apk) | 146456003 | `f13858c62e1b6748aff06cc2d091f409ed1b96bb6c93c659c6227deef38bac4f` |

## C19 设置入口

当前 Android 与 Cloud 主线在回环合成 HTTPS 下执行 `ContentPackSettingsLoopbackTest#installsWithThePackagedPublisherAndRejectsAnotherValidCloudPublisher`，实跑 1/1、零跳过。正常设置入口用打包信任的发布者完成安装，本地仅保留该版本。正确与错误主机名的 TLS 原退出分别为 0 和 1。直连和错目的 CONNECT 被拒绝。共有 10 条 HTTP 200，可信包下载 1 次，不信任发布者在元数据核验时被拒绝，下载 0 次。[本轮 JUnit](campus://artifacts/cis-slot10-stage-29-c8021eb-14c3b23/android/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml) · [TLS 与代理断言](campus://artifacts/cis-c19-c8021ebf76c5-14c3b233f760-android-full.p6lz0es5/fixture-scope.json) · [回环事件原件](campus://artifacts/cis-c19-c8021ebf76c5-14c3b233f760-android-full.p6lz0es5/http-events.txt)。

本轮入口及供应端脚本摘要逐一对齐 #233 作者和独立验证的 `d0182b64ae1060de0d563b6ef21cb9cd2ae112c2`、列车预合成的 `0368e37c02b22e2f7ba7dd5fdc703ced5fffcf15`。三份旧原件各自有原退出 0、TLS 0/1 和 10 条事件，供对照。[#233 作者全量](campus://artifacts/cis-c19-d0182b64ae10-993c92c4088a-android-full.y4unfa2z/) · [#233 独立](campus://artifacts/cis-c19-d0182b64ae10-993c92c4088a-android.e9w6epqy/) · [列车 043 预合成](campus://artifacts/cis-c19-0368e37c02b2-14c3b233f760-android-full.6u45qndw/)。

## Cloud 同 SHA 复用

沿用阶段 28 的同一实际 Cloud `14c3b233f760535032dac729c45fcaa59c81b26d` 严格现场原件，原门禁退出 0（49 秒）。普通全量 448/448、契约 10/10，启用合成回环守卫。真实 PostgreSQL 迁移 0004–0011 共八段，新增 PG 容器残留 0。阶段 29 仅重新执行 Cloud 契约门禁，W4-07 的既有失败记录与修复状态照存。[阶段 28 全量、PG 和清理](campus://artifacts/cis-stage-28.PL0MQrhO/cloud/)。

机读证据为 `task-notes/campus/acceptance/evidence/stage-29.jsonl`。报告草稿待主代理归档及另一位独立审阅者交叉复核。
