# 阶段 28 联调记录

按 §12.8 验 042 合入后的 C14、C15、C28。两实际主线标准门禁、AUTO-024 双契约及托管首轮均通过，后续由另一位交叉复核。

| 仓库 | 实际 main SHA | 源码树 |
|---|---|---|
| Android #232 | `f11349dd49a93d6b5e4115a77de5e68be4fa028c` | `e3ed9afdb4ed5c35d524637a71101377de4fbb7f` |
| Cloud #56 | `14c3b233f760535032dac729c45fcaa59c81b26d` | `b2a9ebd4c65c82b5e50d81a2bab78b2fbbc39adf` |

GitHub 和开发机在开跑及收尾回读一致。实际两笔 merge 的父链、源码树与 042 对应候选一致。每仓本次相对第一父均只更改 `contracts/openapi/cloud-v1.yaml`。 [冻结回读](campus://artifacts/cis-stage-28.PL0MQrhO/freeze/) [042 列车](campus://artifacts/train-cis-042/)

## AUTO-024 与托管记录

- 开发机首轮 `cis-gate day-in-school main contracts` 和 `cis-gate cloud-in-school main contracts` 的内外层均退出 0，各耗时 1 秒，原日志互指表内确切 SHA。Cloud 权威与 Android 副本契约树 `c19622a6e25523941948ec102620dc3b1598300c`，91 文件字节一致，排序清单摘要 `1124c9dbe84406c3a0906f360b72e9795d73c7ac55642234bbd9a5f55328318a`。 [双门禁和清单](campus://artifacts/cis-stage-28.PL0MQrhO/contracts/)
- Android 042 候选 `528fb7e6511931407a50a4fb153908f86edd1e3c` 的托管 A1 仅跨仓作业失败。当时读取旧 Cloud `993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44`，差异为上述一个 OpenAPI 文件。A2 保持同头，仅补跑跨仓作业，读取当前实际 Cloud `14c3b233f760535032dac729c45fcaa59c81b26d`，91 文件字节一致。 [候选 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46546717797/attempts/1) [候选 A2](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46546717797/attempts/2) [精确对照](campus://artifacts/cis-stage-28.PL0MQrhO/contracts/candidate-hosted.json)
- Cloud #56 PR 首轮成功。两实际 main 的 push A1 也分别成功。 [Cloud #56 A1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46543666160/attempts/1) [Cloud 实际 A1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46547339584/attempts/1) [Android 实际 A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46547572888/attempts/1)

## 现场标准门禁

- Cloud `CIS_REQUIRE_POSTGRES_MIGRATIONS=1 "$CIS_CAMPUS_ROOT/bin/cis-gate" cloud-in-school acc/cis-stage-28 cloud` 退出 0，49 秒。Node 回环 guard 预加载，448 项单测／集成测试和 10 项契约检查均过，零失败、零跳过。实库 PG 0004–0011 各段过，新增容器残留 0。W4-07 仅在普通全量中运行并通过。 [Cloud 原始 TAP 与清理](campus://artifacts/cis-stage-28.PL0MQrhO/cloud/)
- Android `env -u CIS_C19_LOOPBACK_RECEIPT -u ORG_GRADLE_PROJECT_cisContentPackTestPublisherKeysFile GRADLE_OPTS='-Dorg.gradle.daemon=false -Dorg.gradle.parallel=false -Dorg.gradle.workers.max=1' "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school acc/cis-stage-28 android-full` 退出 0，203 秒。第一段 Gradle 3640 个任务中 2103 实跑、1537 命中缓存。第二段 81 个任务中 19 实跑、62 已最新。双 Lint 和 Debug／Release APK 任务均完成。 `:core:community:test`、`:core:timeline:test` 实跑，`:feature:teamtime:testDebugUnitTest`、`:feature:dorm:testDebugUnitTest`、`:feature:settings:testDebugUnitTest` 命中缓存。 [实际 Android 原门禁与参数](campus://artifacts/cis-stage-28.PL0MQrhO/android/)
- 两个重型门禁串行，均通过校园 PAUSE 和 24 GiB 可用内存检查。Cloud 与 Android 分别于 2026-12-01 00:48:36、00:51:59 UTC 释放。两工作树 `secrets` 均退出 0、零发现。 [两仓扫描原件](campus://artifacts/cis-stage-28.PL0MQrhO/secrets/)

## C14 群组、成员和邀请码

- 实际 Cloud TAP #31–33、#36–37 通过，覆盖正常建组、成员角色与所有权转移、邀请码接纳与回放、使用次数、过期／撤销、成员退出和跨学校隔离。 [实际 Cloud TAP](campus://artifacts/cis-stage-28.PL0MQrhO/cloud/gate.log)
- Android 实际同头托管原件中，`GroupMembershipPortTest` 3/3、`GroupSnapshotPrivacyTest` 4/4、`TeamTimeGroupControlsTest` 3/3。质量包含成员名册／邀请与过期邀请两项截图比对记录。 [成员端口 XML](campus://artifacts/cis-stage-28.PL0MQrhO/android/hosted-main-a1/raw/core/community/build/test-results/test/TEST-cn.edu.haut.campus.core.community.GroupMembershipPortTest.xml) [快照隐私 XML](campus://artifacts/cis-stage-28.PL0MQrhO/android/hosted-main-a1/raw/core/community/build/test-results/test/TEST-cn.edu.haut.campus.core.community.GroupSnapshotPrivacyTest.xml) [群组控件 XML](campus://artifacts/cis-stage-28.PL0MQrhO/android/hosted-main-a1/raw/feature/teamtime/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.teamtime.TeamTimeGroupControlsTest.xml) [托管质量包](campus://artifacts/cis-stage-28.PL0MQrhO/android/hosted-main-a1/android-quality-reports.zip)

## C15 忙闲共享与撤回

- 实际 Cloud TAP #2、#3、#39 通过。忙闲只对外投影忙闲块与可用性，原始块隐藏。活跃成员本人可设置共享级别。OWNER 和 ADMIN 也只能设置本人的共享级别。组合提交须分别获得角色和共享授权，拒绝时角色保持原值。退出、归档和自行撤回清除已共享的块。 [实际 Cloud TAP](campus://artifacts/cis-stage-28.PL0MQrhO/cloud/gate.log) [成员写入实现](https://github.com/yellowpeachxgp/cloud-in-school/blob/14c3b233f760535032dac729c45fcaa59c81b26d/packages/community/src/index.mjs#L808)
- 源码核对显示，已撤回且未启用共享时，撤回逻辑保留持久记录原 `withdrawn_at`。同一幂等键回放旧回执。该时间细节以固定 SHA 源码核对支撑，普通全量提供撤回和清块用例。Android 实际同头托管 `BusyFreeCalculatorTest` 9/9、`TeamTimeViewModelTest` 7/7。 [既有时间分支](https://github.com/yellowpeachxgp/cloud-in-school/blob/14c3b233f760535032dac729c45fcaa59c81b26d/packages/availability/src/index.mjs#L441-L486) [忙闲计算 XML](campus://artifacts/cis-stage-28.PL0MQrhO/android/hosted-main-a1/raw/core/timeline/build/test-results/test/TEST-cn.edu.haut.campus.core.timeline.BusyFreeCalculatorTest.xml) [共同空闲 XML](campus://artifacts/cis-stage-28.PL0MQrhO/android/hosted-main-a1/raw/feature/teamtime/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.teamtime.TeamTimeViewModelTest.xml)

## C28 授权契约与运行时双向对照

- 授权正文描述 `group.member.manage` 对其他活跃成员的角色管理范围和所有权约束，并明确本人 `sharing_level` 与组合更新的独立授权。这与当前成员实现及真实 TAP #33、#39 一致。实际运行时、路由清单、OpenAPI 双向对照为 182 个活动路由、0 个 planned。12 个保留端点统一返回 501 `FEATURE_NOT_ENABLED`。Moments 13 项。 [授权文字差异](campus://artifacts/cis-stage-28.PL0MQrhO/contracts/cloud/authorized-text.diff) [实际路由及保留端点 TAP](campus://artifacts/cis-stage-28.PL0MQrhO/cloud/gate.log)

## 证据边界

- 此次先跑 `secrets` 再复制 Android 原 XML，前者重建同一工作树，首轮开发机逐用例 XML 未保全。实际开发机首轮日志、任务缓存统计、内外层退出原样保留。逐用例结果使用实际同头托管质量包，同树列车原件分别标注。 [开发机原件边界](campus://artifacts/cis-stage-28.PL0MQrhO/android/native-report-boundary.md) [实际同头托管质量包](campus://artifacts/cis-stage-28.PL0MQrhO/android/hosted-main-a1/)
- 本轮旧环境未提供 C19 合成回环输入，Settings 任务命中缓存。实际同头 Android A1 与 042 同树现场各有 `ContentPackSettingsLoopbackTest` 1 项跳过的 XML。C19 不计入本轮三项覆盖。 [实际 A1 XML](campus://artifacts/cis-stage-28.PL0MQrhO/android/hosted-main-a1/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml) [042 同树现场 XML](campus://artifacts/train-cis-042/android-full/C19/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml)

机读记录见 `evidence/stage-28.jsonl`。本报告属于阶段联调。
