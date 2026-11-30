# 阶段二十五独立联调验收

范围为 MASTER_PLAN §12.8 槽 10，列车 036 实合后的 C13、C10 及标准门禁的 C19 回环。问答资料、档案、发行者、公钥和模型传输均使用测试夹具。

## 实际配对和契约

| 仓库 | GitHub 与开发机实际 main | 源码 Git 树 |
|---|---|---|
| Android | `bc3fbcbca874cf72f36db43b5804244e761f8e36` | `e619de6f7ec7fb89ba082a3e50b20b2943a0ffc4` |
| Cloud | `045f778a63b255fffb69e4265653f3245e4aab90` | `eefc1b0dbd0d584967c26d6e110cc76fe00f65da` |

Android 依序实合 #173 `b8e9a8b020c38188fe3399ed8c1c7af47440530a`、#227 `bc3fbcbca874cf72f36db43b5804244e761f8e36`。逐笔双父已回读，源码树与 036 对应候选相同。#173 实合树等于 PR 头 `d73482e5ecb108d7afbc85f882b3a3e691392845` 的树 `be19065d7ef70d48cbb038fcb862960e9ec2f0fd`，#227 只新增阶段 23 报告与索引。 [实际合入回执](campus://artifacts/cis-stage-25.t4tyqdqhip/pair/actual-merges.txt) · [候选逐笔树](campus://artifacts/cis-stage-25.t4tyqdqhip/pair/tree-compare.txt)

两侧实际 `main contracts` 各 1 秒，外层及内层全部退出 0。日志点名对端实际 SHA，Cloud 权威与 Android 镜像 91 文件一致，契约树 `5c79b2254edc49804c5c986cd595f4d5edce27a7`。 [Android 契约](campus://artifacts/cis-stage-25.t4tyqdqhip/android-main-contracts.log) · [Cloud 契约](campus://artifacts/cis-stage-25.t4tyqdqhip/cloud-main-contracts.log)

## Cloud 同头原件

复用阶段 22 的严格回环测试 443/443、契约 10/10、实库 PostgreSQL 0004–0011 八版、清理和工作树扫描。测试零失败、零跳过，临时目录移除，PG 容器残留 0，328 文件扫描零命中、零警告。Cloud 实际同头托管 A1 通过。 [严格 TAP](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/gate.tap.log) · [清理回执](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/pg-residue.txt) · [扫描](campus://artifacts/cis-stage-22.vZBQTSrR/cloud/secrets/gate.log) · [Cloud A1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46468616964/attempts/1)

## Android 标准现场首轮

冻结引用 `acc/cis-stage-25`。按 036 恢复回执使用 `GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1'`。原 `cis-gradle` 保留 Gradle `-Xmx3g` 和每槽 10 GiB 守护，实际日志记录两次单次进程。测试 `umask 0002`，受限归档 `077`。标准 `android-full` 内外层退出 0，338 秒。 [参数回执](campus://artifacts/cis-stage-25.t4tyqdqhip/android/gradle-request.txt) · [首轮门禁](campus://artifacts/cis-stage-25.t4tyqdqhip/android/gate.log)

386 份 JUnit 共 2670 项，1363 实跑、1307 缓存，零失败、零错误、零跳过。主段 2111 个任务执行、1529 个缓存，纯 JVM 段 19 个测试任务实跑、62 个 up-to-date。双 Lint、双 APK、Roborazzi 和架构门禁通过，本轮 Release Dex 命中缓存。保留的 6 份相关 Lint XML 均无 Error 或 Fatal。Android 工作树 `secrets` 退出 0，1896 文件零命中、零警告。 [JUnit 与任务模式](campus://artifacts/cis-stage-25.t4tyqdqhip/android/xml-summary.json) · [扫描](campus://artifacts/cis-stage-25.t4tyqdqhip/android/secrets/gate.log)

## C13 正常课程问答与原件

- `KnowledgeQaCompositionOwnerTest` 本轮实跑 2/2，核准正常 Settings／MainActivity 的 `knowledge_qa` overlay 接线。宿主从当前活动档案装配仓库、数据库、问答服务和会话受控 Provider。Compose 路由与会话用例本轮 `FROM-CACHE`，逐项匹配 #173 同产品树首轮实跑 1/1 和 1/1。恢复同世代新会话时丢弃旧页面，只有新档案的问题可预览、同意和发送。 [宿主接线](campus://artifacts/cis-stage-25.t4tyqdqhip/android/raw/app/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.KnowledgeQaCompositionOwnerTest.xml) · [路由交互](campus://artifacts/cis-w3-06-knowledge-qa-d73482e5ecb108d7afbc85f882b3a3e691392845/junit/feature/knowledge/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.knowledge.KnowledgeQaRouteSessionTest.xml) · [会话切换](campus://artifacts/cis-w3-06-knowledge-qa-d73482e5ecb108d7afbc85f882b3a3e691392845/junit/feature/knowledge/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.knowledge.AccountKnowledgeQaSessionTest.xml)
- `KnowledgeQaServiceTest` 14 项本轮缓存，#173 同产品树首轮实跑 14/14。可引用的依据须是同次预览内已确认的连续逐字原文，标题及页行取本地资料。改写、无效引用及纯文本回退标「模型补充」。PDF 正文在同一 Vault 原件版本的显式批准前为零。原件页渲染的 2 项保留本轮缓存和 036 同树回执。 [来源及原件门控](campus://artifacts/cis-w3-06-knowledge-qa-d73482e5ecb108d7afbc85f882b3a3e691392845/junit/core/knowledge/testDebugUnitTest/TEST-cn.edu.haut.campus.core.knowledge.KnowledgeQaServiceTest.xml) · [原件页 JUnit](campus://artifacts/cis-stage-25.t4tyqdqhip/android/raw/feature/knowledge/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.knowledge.CourseMaterialOriginalPageTest.xml)
- 8 个问答 Roborazzi 场景本轮缓存，#173 同产品树原始实跑匹配。当前比对 8 张均 unchanged，原 PNG 留档，包含原文与模型补充、本地出处、发送预览、待核与原件逐页确认。 [本轮比较](campus://artifacts/cis-stage-25.t4tyqdqhip/android/raw/feature/knowledge/build/test-results/roborazzi/debug/results-summary.json) · [原 PNG](campus://artifacts/cis-stage-25.t4tyqdqhip/android/baselines/feature/knowledge/src/test/roborazzi/debug/) · [原文与模型补充图](campus://artifacts/cis-stage-25.t4tyqdqhip/android/baselines/feature/knowledge/src/test/roborazzi/debug/cn.edu.haut.campus.feature.knowledge.KnowledgeQaScreenRoborazziTest.verifiedQuoteAndModelSupplement.png) · [预览与当次同意图](campus://artifacts/cis-stage-25.t4tyqdqhip/android/baselines/feature/knowledge/src/test/roborazzi/debug/cn.edu.haut.campus.feature.knowledge.KnowledgeQaScreenRoborazziTest.previewShowsOutboundTextAndSingleConsent.png)

## C10 预览同意与档案隔离

`:core:ai:test` 本轮实跑 26/26，Provider 用例确认无同意、伪造同意、默认关闭和跨档附件拒绝在传输前发生。无同意时不会读取附件正文；批准后当次同意至多一次 POST。问答 ViewModel 16 项本轮缓存，#173 同产品树原件实跑 16/16，覆盖预览前和拒绝旧回调零请求、资料拒绝批准不索引、切档收回批准，以及迟到结果无法写回旧页面。Android 密钥库 26 项与隐私护栏 3 项是本轮和 036 的同树缓存证据。 [Provider 实跑](campus://artifacts/cis-stage-25.t4tyqdqhip/android/raw/core/ai/build/test-results/test/TEST-cn.edu.haut.campus.core.ai.OpenAiCompatibleProviderTest.xml) · [ViewModel 原始实跑](campus://artifacts/cis-w3-06-knowledge-qa-d73482e5ecb108d7afbc85f882b3a3e691392845/junit/feature/knowledge/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.knowledge.KnowledgeQaViewModelTest.xml) · [密钥库当前缓存](campus://artifacts/cis-stage-25.t4tyqdqhip/android/raw/core/ai-android/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.core.ai.android.AndroidAiKeyStoreTest.xml) · [逐套件来源](campus://artifacts/cis-stage-25.t4tyqdqhip/pair/knowledge-evidence.json)

## C19 回环

同阶段 24 配方从实际 Cloud SHA 重新生成合成回执和公钥映射，首轮前两项输入就绪。普通 Settings 内容包 HTTPS 用例实跑 1/1、零跳过。受信版本下载验签并入库，另一发行者停在详情。 [本轮 JUnit](campus://artifacts/cis-stage-25.t4tyqdqhip/android/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml) · [本轮请求原件](campus://artifacts/cis-stage-25.t4tyqdqhip/android/c19/) · [阶段 24 配方摘要](campus://artifacts/cis-stage-24.4eeh7qfeo4/android/c19/preflight.txt)

## 036 候选原轮次

候选 `bc7503b5543e597b83f9a5f43401a7ac4a11be63` 现场首轮退出 1，`:app:mergeDexRelease` 的 Java 堆耗尽原件保留。同一候选以单 worker、关闭项目并行和单次进程恢复，现场退出 0，原 Release Dex 任务执行。036 候选托管 A1 三项通过。 [现场首败](campus://artifacts/train-cis-036/day-in-school/first/) · [同头低并行恢复](campus://artifacts/train-cis-036/day-in-school/memory-recheck/) · [候选 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46498322719/attempts/1)

## Android 实际托管首轮

实际 `main` push A1 `46501725941` 的头是 `bc3fbcbca874cf72f36db43b5804244e761f8e36`。跨仓、架构及全量三项均成功，Roborazzi、双 Lint、Debug 和未签名 Release APK 通过。 [实际 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46501725941/attempts/1) · [测试、截图与质量原件](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46501725941/artifacts/15418409565)

机读索引 `evidence/stage-25.jsonl` 共 23 条。待另一位交叉复核。
