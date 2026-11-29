# 阶段联调验收 stage-13

## 冻结点与父链

2026-11-29 UTC，槽 10 独立验收列车 023 合入后的实际主线。启动前回读两仓 GitHub 与开发机 `main`，各自一致。开发机 `acc/cis-stage-13` 在首轮固定为下表两条实际主线提交。机读原始证据见 [stage-13.jsonl](evidence/stage-13.jsonl)。

| 仓库 | 冻结 `main` | 第一父 | 第二父（PR 精确头） | 合并源码树 |
|---|---|---|---|---|
| Android | `7e513e11fa88f271d096397a64e47f5784030a20` | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | `9ffe4cacbffa9a988e764d4332b205574cc0d413` · [#196](https://github.com/yellowpeachxgp/day-in-school/pull/196) | `e3fb88c79e4b0d35636c1f0b65aa30870710c53b` |
| Cloud | `9822d94bc46489468b8045274ac7fb9d412a1560` | `31be5478ba7fc165b8b710b945502803c00ca290` | `220186912a5d875b6ac01ac1523b5c55743d0b6b` · [#42](https://github.com/yellowpeachxgp/cloud-in-school/pull/42) | `0323099af70cc6d33375b4e4a4d0459f6a06454a` |

第二父自身的 Git tree 分别为 `24bb2dd0ac42e78d7ad8341d3fa04c29737486a6`（Android）和 `5072dfcd6a928b691e5a300774d5d5051a66e5b1`（Cloud）。上表源码树来自实际合并提交。Android 第一父与合并提交之间的改动仅为 [stage-11.md](stage-11.md) 及其 [证据索引](evidence/stage-11.jsonl)。

门禁进程沿用开发机默认 `umask 0002`。原件归档使用 `umask 0077`，归档后才重建相应构建目录运行下一门禁。原始记录保存在校园验收产物目录。

## 双向契约与 Cloud 首跑

| 门禁参数 | 首跑 UTC | 实际退出码 / 耗时 | 原件 |
|---|---|---|---|
| `day-in-school acc/cis-stage-13 contracts` | 13:42:18 | 0 / 1 秒 | `campus://artifacts/cis-stage-13/7e513e11fa88f271d096397a64e47f5784030a20/contracts/` |
| `cloud-in-school acc/cis-stage-13 contracts` | 13:42:18 | 0 / 1 秒 | `campus://artifacts/cis-stage-13/9822d94bc46489468b8045274ac7fb9d412a1560/contracts/` |
| `cloud-in-school acc/cis-stage-13 cloud` | 13:42:48 | 0 / 53 秒 | `campus://artifacts/cis-stage-13/9822d94bc46489468b8045274ac7fb9d412a1560/cloud/` |
| `cloud-in-school acc/cis-stage-13 secrets` | 13:44:32 | 0 / 1 秒 | `campus://artifacts/cis-stage-13/9822d94bc46489468b8045274ac7fb9d412a1560/secrets/` |

双向契约日志确认实际对端 `main` 恰为冻结表中的另一提交。两仓权威目录和同步副本各有 13 个文件，Git 树均为 `84e8c885b0c1c07d812b6b7c9aa8752398c0a82b`，排序字节清单的 `tree_sha256` 均为 `e8500cdab1b7bdf253b740a784c4389a10722d58eac9fa313a9ee093311774f5`。Cloud 实跑覆盖 182 条 active 双向一致、13 条 Moments 路由及 12 条 reserved 的统一 `501 FEATURE_NOT_ENABLED`。

Cloud 首轮 437 项全部通过，失败、取消、跳过和待办均为 0。运行时 TAP 日志保留了 `npm test` 执行命令，明确在 Node 测试启动前加载回环 guard。

```text
node --import ./tests/helpers/isolate-test-fetch.mjs --test --test-concurrency=4 tests/*.test.mjs
```

预加载模块的默认 `fetch` 只接受回环目的地，并阻断自动跟随重定向。校方授权策略、身份、历次会话与学校回执均由合成夹具提供，适配层场景也使用隔离测试。Cloud 首轮 `contract:check` 随门禁完成。Cloud 工作树扫描 309 个文件，0 命中、0 警告。

R0-3 打开 `CIS_REQUIRE_POSTGRES_MIGRATIONS=1`，使用验收专用临时目录。PostgreSQL 0005–0011 共七个迁移在 TAP 262–268 上行、下行、重跑验证通过，八项容器收尾用例通过。归档后验收分支的新版和旧版待核对收据文件各为 0，专用临时目录已清理。

## W0-11 Cloud 调度、授权与恢复

| 实际在 Cloud 全量中执行的测试 | 首跑 TAP | 主要断言 |
|---|---|---|
| `booking-write-authorization.test.mjs` | 10–27 的 18 个主用例及 30 个子用例通过 | 默认无校方写许可、审批缺项、同人审批或错绑时保持 `MOCK_ONLY`，三阶段只读。FIRE、手动重跑及历史退座均走相应拒绝逻辑。 |
| `triple-schedule.test.mjs` | 381–384 三阶段核心 4 项及 387–390 绑定与撤权 4 项通过 | 按任意合规 T 执行 T−30 初检、T−5 复检、T 执行，拒绝窗外目标。超时进入待回查，旧授权世代及撤权竞态不会写入。 |
| `queued-plan-execution.test.mjs` | 277–281 共 5 项通过 | 合成凭据续签、服务重启、准点扫描和超时权威回查。 |
| `reservation-fault-injection.test.mjs` | 290–310 共 21 项通过 | 已落盘的派发意图可恢复并避免重复写入。主体换号及换回后旧计划仍失效。停止父计划会约束已续排的子任务并保留既有回执。 |

拒绝断言覆盖缺当前学校许可、主体缺失或冲突、初检后撤权或到期、跨窗口及截止后重试。许可不足时记录 `SCHOOL_PERMISSION_REQUIRED`，发起方身份无法核对时记录 `SCHOOL_AUTH_EXPIRED`，合成写适配器、订单及财务副作用均为零。已派发后的超时与撤权场景保留真实来源意义上的合成回执，恢复以回查对账，避免新增派发。窗口下界和最后合法毫秒依据当前合成授权正常放行。

原始 Cloud TAP、guard 命令、退出码和归档摘要见 `campus://artifacts/cis-stage-13/9822d94bc46489468b8045274ac7fb9d412a1560/cloud/9822d94bc46489468b8045274ac7fb9d412a1560-cloud.log`。

## 两仓主线托管历史与本轮首跑

四条均为实际 `main` 的 `push` 工作流，结论为 `success`，`run_attempt=1`。本轮按两个冻结 SHA 核对第一次运行及其全部作业状态。

| 冻结范围 | Android 托管 | Cloud 托管 |
|---|---|---|
| 本轮实际冻结对 | [46268513903 第一次](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46268513903/attempts/1)，3/3 作业通过 | [46268427786 第一次](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46268427786/attempts/1)，1/1 作业通过 |
| 第一父历史对 | [46261961992 第一次](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46261961992/attempts/1)，`32cc8e3872af694fdffd8e01d07f7598ae0c248a` | [46261539792 第一次](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46261539792/attempts/1)，`31be5478ba7fc165b8b710b945502803c00ca290` |

## C10 与 C27 的主线阻断

#196 的阶段 11 报告定位了临时解密材料在协程切回取消时的清零问题。工作树追到 `AndroidAiKeyStore.kt` 的 blob，阶段 11 的 `f0145b0cbef627dfa6a229d2e7287143a5b18cbf` 和本轮冻结点均为 `c901773040dd80021e5f2e2776b0880184c21287`。#194 精确头 `339c4347124a6f0e564a85e31e2db7a38d6adcce` 当次仍开启且未进入本轮主线祖先，候选修复待列车。

| 主线保留的阻断验收点 | 冻结点状态 |
|---|---|
| 调用方单独取消、客户端尚未派发及临时密钥清零 | 阶段 11 既有取消清零阻断仍在，候选补齐真实客户端未派发覆盖 |
| 取消与 Profile 清除或替换重叠 | 候选的撤权排序及旧调用拒绝证据待主线验收 |
| 响应读取、转换或关闭失败 | 候选的完成等待者与清零回归待主线验收 |
| 合法 HTTP 错误响应映射 | 候选的异常处理兼容性证据待主线验收 |
| 同一次确认仅一次提交，且请求体不可重放 | 候选的单次确认回归待主线验收 |

C10 与 C27 整项保持阻断，C27 全表擦除仍待验。阶段 13 仅沿用合成夹具的常规门禁。 [#196 阶段 11](https://github.com/yellowpeachxgp/day-in-school/pull/196) · [#194 候选](https://github.com/yellowpeachxgp/day-in-school/pull/194)

C26 与 R0-7 仍缺 Android #187 的完整调度回归，`8d1c2688ef90ca9bb91dfe36c935e125092992b2` 未包含在本轮冻结点。Cloud W0-11 的上述证据限于隔离环境。最新真机表现和真实学校系统待验。 [#187](https://github.com/yellowpeachxgp/day-in-school/pull/187)
