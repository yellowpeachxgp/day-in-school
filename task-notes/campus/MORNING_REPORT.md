# 阶段 S 晨间报告

> 阶段 S 第二轮终验未达到签收条件。本页交付两轮原件和 neon 清单供核对。

## 12 月 1 日晚交接给 neon

swe-2.1 和 GPT 已停止工作。前序工作总账、W4-07 根因、剩余计划和新版本发布要求见 [neon 接手总览](NEON_TAKEOVER.md)。W4-07 失败已查明原因：测试构造的“篡改游标”只改了 base64url 填充位，约 1/16 概率根本没有改变密文，不是环境问题。修复后，在新的成对 SHA 上重跑第三轮 §14。

## 12 月 1 日续办结果

当前产品基线为 Android c8021ebf76c599f00a8b5c08edb32cbe5f4bacb1、Cloud 14c3b233f760535032dac729c45fcaa59c81b26d。CT-01 的 OpenAPI 已补齐既定的本人共享权限。Cloud #56 和 Android #232 经两位独审、独立现场与列车验证合入。两侧实际契约内外层均退出 0，91 个文件一致。阶段 28 的逐用例 Android 证据来自同 SHA 托管原件，开发机 XML 在同分支后置扫描重建时未保全。 [阶段 28](acceptance/stage-28.md)

C19 回环夹具随 Android #233 合入。开发机入口从指定 Android 提交读取预期主机，准确 Cloud 源码提供合成目录，测试 TLS 工厂在拨号前拒绝直连回退。043 对实际 Cloud 首轮验证 10 条回环请求、C19 实跑 1/1、标准 Android 全量和敏感扫描退出 0。切档挂起、合成域名被生产白名单拒绝和 Android SDK 编译的早期失败均有原始回执。 [C19 #233](https://github.com/yellowpeachxgp/day-in-school/pull/233) · [043 现场原件](campus://artifacts/cis-c19-0368e37c02b2-14c3b233f760-android-full.6u45qndw/)

阶段 29 在 043 后实际主线上使用新开发机入口，Android 全量和敏感扫描首轮退出 0。392 份现场 JUnit 共 2753 项，1379 项实跑、1374 项缓存，零失败、零跳过。双 Lint、双 APK 和 208 张图均通过。C19 设置页实跑 1/1、10 条回环请求，正确主机 TLS 通过，错误主机明确被拒绝。使用阶段 28 同 Cloud SHA 的严格全量和 PostgreSQL 实库回执。 [阶段 29](acceptance/stage-29.md)

正式 §14 仍以两轮不通过结论为准。W4-07 投票分页仍有未修复的首败。Cloud #56 的改动范围为一份 OpenAPI 权限说明。W4-07 的定向返修此前因潜在网络安全风险被自动安全审查拦截。 [第二轮双人终验](acceptance/1caffe1ff576a68f0f76fb118e4dc7931eed75d2-993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44/ACCEPTANCE.md)

## 第二轮正式终验

038 已合入。2026-12-01 06:46（Asia/Shanghai）冻结 Android `1caffe1ff576a68f0f76fb118e4dc7931eed75d2` 和 Cloud `993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44`，按 §14 从 R0 冷回归开始重跑。两位独立验收人均判定不通过。两仓精确提交的托管首轮通过，现场原件及未覆盖项均已归档。接续执行超过一小时目标。 [第二轮双人终验](acceptance/1caffe1ff576a68f0f76fb118e4dc7931eed75d2-993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44/ACCEPTANCE.md) · [neon 交接清单](NEON_HANDOFF.md) [Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46514737254/attempts/1) · [Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46530245928/attempts/1)

### 第二轮首验的现场结果

- AC-35 新 Cloud 提交的两次冷 OCI 构建均退出 0，镜像生命周期首轮退出 0。默认非 root 容器在断网、根和夹具只读的情况下预读 5 件并完成 15 步，独立停用通过，另一发布者的会话可用。 [实际 OCI 和生命周期](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/ac35/cloud/)
- R0-3 的 Cloud 全量首轮 448 项中 447 项通过，W4-07 共同空闲投票分页单测有 1 项失败，外层退出 1，无跳过。Cloud 定向返修早先因潜在网络安全风险被自动安全审查拦截。保留本轮实际失败。 [首轮 Cloud 原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/cloud/)
- R0-1 的 Android 清理退出 0，冷全量在 `:feature:settings:testDebugUnitTest` 退出 1，C19 合成内容包用例等待未信任发布者的安装入口时触发 `ComposeTimeoutException`，未完成后续门禁。第一位最后一个重型槽于北京时间 07:01:44 释放，第二位于 07:03:37 开始。独立只读比对确认，本轮首验归档证书未通过内容包目录默认主机名校验。上一轮同提交与 #221 的原配方按同一主机名校验均通过。首验缺请求事件，实际握手失败尚未直接取证。 [首轮 Android 原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/)

第二位的独立 Cloud 448 项及 10 项契约检查首轮全过，八段实库迁移和清理均过。Android 八模块 949 项首轮零失败、零缓存、零跳过，C19 合成 HTTPS 1/1，17 图一致。独立两份冷 OCI 和生命周期再次首轮通过，最后一项重型在北京时间 07:14:10 释放。两仓首验原始退出均保留为 1。35 项中 8 项证据闭合，I43 的 28 项中 19 项闭合。 [第二独立验收](acceptance/1caffe1ff576a68f0f76fb118e4dc7931eed75d2-993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44/SECOND-REVIEW.md)

### 首轮双人结论

阶段 S 的代码已进入两仓主线。2026-12-01 05:15 冻结 Android `1caffe1ff576a68f0f76fb118e4dc7931eed75d2` 与 Cloud `f74fdbaeff7720de6c7648820b64f38942a9d630`（Asia/Shanghai），§14 两位独立验收者均判不通过，唯一剩余阻断为 AC-35 云端 OCI 在只读挂载上无法读取生命周期夹具。R0-6 两处旧拓扑均已确认是合成 T4 记录。夹具修复已完成两次独立代码审阅，精确修复头的独立严格现场通过 448＋10 项和 8 段真实 PostgreSQL 迁移。修复已随 038 合入，请以上方新冻结对为当前验收。阶段 26 使用首轮已归档的原件。 [冻结终验报告](acceptance/1caffe1ff576a68f0f76fb118e4dc7931eed75d2-f74fdbaeff7720de6c7648820b64f38942a9d630/ACCEPTANCE.md)

## 接续补证

- INF-00 按原卡补齐开发机六请求同时进入的实证。北京时间 07:50:28.394 至 07:50:33.757，六个轻量请求同批发起，峰值 4 个获锁，2 个排队，最终 6 个退出 0。生产脚本和守卫与两仓所查提交逐字一致，试验使用隔离锁目录。 [现场原件](campus://artifacts/cis-inf00-six-requests.yo474b8h/)
- 核对实际冻结 Android Git 对象，能力矩阵共 35 项，含 C10、C11。原报告记录二者经手工补录，关于冻结 Git 对象只有 33 项的说明已补勘误。后续直接按冻结树导出的矩阵登记。 [第二轮报告](acceptance/1caffe1ff576a68f0f76fb118e4dc7931eed75d2-993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44/ACCEPTANCE.md)
- PROC-001 已补独立内容核对，五对历史 PR 合入时只有一位审阅者的记录保留。CT-01 现行契约遗漏 AUTO-030 已决的本人共享范围。CT-02 至 CT-05 的历史增量和现行证据未发现新增阻断。 [决策记录](DECISIONS.md)

## 基线与验收

接手续办时，GitHub 与开发机裸库的 Android 主分支均为 `61b29b6142ca0718d44777d4033957726aad98ac`，云端主分支均为 `a95e65138b7ebf663dae330f57a7e63e60d860d5`。两仓契约树相同。此次记录是恢复点，两轮终验实际成对提交及报告见上文。

任务卡、PR、现场门禁与合并提交详见 [任务板](TASKBOARD.md)。终验逐项记录 R0-1–7、C01–C28 与 C22 的 I43 验收项，保存到 `acceptance/<android_sha>-<cloud_sha>/ACCEPTANCE.md`。第一位验收者执行全量，第二位逐项复核、重跑至少 7 项，包含规定的隐私、迁移和插件安全项。真机专属验证单列。

## 接续检查点

截至 2026-11-29 15:40，Android 主分支原托管作业因 Maven 429 失败，重跑通过。该作业属于接手续办验证。冻结后的 §14 单独记录首轮结论。

- #181 的两次独立代码审阅完成，开发机精确提交 `2e3143a6880c751ce2e42bcb59e0b5e3ea67e18f` 的 Android 门禁通过，待列车。
- W0-11 的预约接线候选 `bce8d797cce1e54682df7401d523c82fe16d4f52` 已通过开发机 quick、android、secrets，待按 #181 的仓储结构归并。
- #173 的本地出处核对和四张问答截图已经开发机验证，独立复审确认旧出处阻断关闭。它仍需修复模型名称回显并验证空 Profile 导入入口。
- #182 二审检出 Key 副本清理、同一预览重复确认和外部模型标识回显，已返修。需要补设置页及发送预览截图。
- 协作记录和终验模板见 [PR #183](https://github.com/yellowpeachxgp/day-in-school/pull/183)。

## 第一趟列车

`train/cis-019` 是只纳入 #181 的候选。Android 列车提交 `2f5bd520f7f23a4b453af1aff5ec29d804537927` 的源码树与两轮独立审阅覆盖的 PR 头相同。现场 `android-full` 含 19 项 Room 迁移测试，云端 `a95e6513` 运行 373 项测试。两仓契约与敏感信息门禁均通过。列车精确 SHA 的托管作业已通过。#181 合入 Android main `33fae5e14db1343ab73b8fb9aee85fc1e3092b86`，源码树与列车一致，开发机裸库已同步。新 main 的托管作业和 stage-9 独立联调正在验证。 [列车作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46239666780) · [Android #181](https://github.com/yellowpeachxgp/day-in-school/pull/181)

C22 的正式契约补卡已提交两仓 PR，核对示例、CLI 初始模板、共享夹具和六槽权威。成对合入前须两名独立审阅者复核。 [Cloud #39](https://github.com/yellowpeachxgp/cloud-in-school/pull/39) · [Android #184](https://github.com/yellowpeachxgp/day-in-school/pull/184)

## 一小时检查点（16:02）

- 两仓主分支仍是接手时的成对 SHA。首趟 Android 列车的托管作业尚在截图比对，暂未合并 #181。
- W6 首审确认正式示例校验及六个槽位已有证据。AC-02 的 Schema、SDK 和 Android 在跨字段及词法反例上仍需统一，已经回到契约线返修。
- C24 加载截图导致多个分支的 Android 门禁反复阻塞，独立修复卡已在开发机构建。#179 自身 14 张截图比对全过，#178 的办事导航定向验证和四张截图全过，两者仍需整仓门禁。
- #182 已推返修候选。#180 审阅发现确认前预览与业务写入可不一致、重复写入、日期依据和身份回跳缺口，已返修。R0-6 历史扫描入口在准备中。
- 本检查点用于恢复任务。最终成对 SHA、双人终验结论和签收条件尚未形成。

## 历史扫描复核

Android 基线 `61b29b61` 的 1,584 个可达提交和 Cloud 基线 `a95e6513` 的 412 个可达提交已完成预检。核对范围包括 RFC 示例及公开拓扑来源。Cloud 两个历史版本各出现同一个生产运维标识，预检因此记录 R0-6 阻断。用户随后确认标识已停用，批准单列历史风险，仍须扫描最终两仓冻结点的全部可达历史并保留两处原始发现。详细证据保留在开发机脱敏报告中。 [扫描工具 PR](https://github.com/yellowpeachxgp/day-in-school/pull/185) · [RFC 5952 §5](https://www.rfc-editor.org/rfc/rfc5952.html#section-5)

列车 024 后又预扫 Android `f64f441a` 的 1,679 个提交和 Cloud `9822d94b` 的 435 个提交。路径对象分别 5,998/5,998 和 1,415/1,415，完整父链及对象校验均通过。Android 原始 754 次、Cloud 原始 1,148 次，两仓原退出码均为 1。应用既有证据后，Android 待核对拓扑 10 次、来源 4 次，Cloud 待核对拓扑 18 次、来源 186 次。停用标识两处仍计入原始结果。其余待核对项目需独立追溯来源。扫描器未修改，14 个合成自测及快照工作树敏感扫描通过。 [全史工具 #185](https://github.com/yellowpeachxgp/day-in-school/pull/185)

独立复核逐组合计与原报告相符。Android 四次来源中三次已对应合成测试或 PNG 误报。Cloud 的 183 次对应同路径同整行的旧合成证据，另两次来自本地会话测试。两仓还各有一次同一旧 IPv6 夹具命中，公开来源仍需核实。Android 10 次拓扑与 Cloud 单列停用标识之外的 16 次仍在核对，R0-6 预检暂留阻断。

#185 的 `ef1bc1b5` 补录两份精确来源证据，扫描器与旧证据原样保留。共享 IPv6 向量与官方离线示例逐字核对，映射地址属于文档网段。新增证据匹配 Android 3/3、Cloud 186/186，Android 的一个已人工核对合成 BYOK 命中仍保留。两仓附增量证据的原始退出码仍为 1。Android 10 处拓扑及 Cloud 其余 16 处仍须核实来源。 [R0-6 #185](https://github.com/yellowpeachxgp/day-in-school/pull/185) · [RFC 5952 §5](https://www.rfc-editor.org/rfc/rfc5952.html#section-5) · [RFC 5737 §3](https://www.rfc-editor.org/rfc/rfc5737.html#section-3)

独立复核把余下 26 次拓扑分为两个曾真实使用的生产网络标识组共 22 次、两仓各一次链路本地拒绝访问的测试例，以及 Android 两次用途尚未确证的历史注释。用户确认两个新标识组均停用，批准 22 次记录单列历史风险。当前文档安排脱敏，已发表历史、全史扫描和两条未确证注释继续保留并复核。原来批准的一个停用标识及两处命中另列。 [决策记录](DECISIONS.md)

## 后续进度（17:02）

- Android main 为 `33fae5e1`，托管 CI 已全绿。stage-9 的现场 Android 首轮因三处加载态截图卡死而阻断，交叉复核后的证据已开 [PR #188](https://github.com/yellowpeachxgp/day-in-school/pull/188)。
- [截图修复 #186](https://github.com/yellowpeachxgp/day-in-school/pull/186) 两轮独立定向复跑各通过 109 项、44 图零差。列车 `772f1b84` 记录首次 Compose Lint 崩溃和后续串行无缓存整仓通过，待 [同 SHA 托管 CI](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46245344645)。
- [BYOK #182](https://github.com/yellowpeachxgp/day-in-school/pull/182) 经两名独立审阅者确认，等列车。独立审阅发现 [#173](https://github.com/yellowpeachxgp/day-in-school/pull/173) 尚需补同意与当次预览绑定、PDF 或照片的原文确认入口、图片尺寸限制一致性。
- [预约接线 #187](https://github.com/yellowpeachxgp/day-in-school/pull/187) 已按 #181 仓储结构归并并现场通过，首审发现写授权、身份和通知恢复的阻断，已返修。
- [Room 逐版本证据 #190](https://github.com/yellowpeachxgp/day-in-school/pull/190) 现场通过。Cloud [实库迁移 #40](https://github.com/yellowpeachxgp/cloud-in-school/pull/40) 两轮验证均通过，二审要求补容器延迟登记的收尾保护。
- C22 发布的正式校验入口对 72 份夹具三端一致。标准 Schema 单独运行仍有六项差异，复审还发现真实 HTTP 安装入口应在通用解析前校验原文。后者在原卡返修，验收口径保持待决。
- 收件箱、搜索和办事导航的现场定向及各自截图已有回执，整仓依赖 #186 后复跑。四款小组件开始补渲染证据。

## 后续进度（17:16）

- #186 已通过列车托管 CI 并合入 Android main `82a6453059a321376b076b15382366a1868ae5ae`，同 SHA 主分支托管 CI 也通过。Cloud main 保持 `a95e65138b7ebf663dae330f57a7e63e60d860d5`。GitHub 与开发机裸库回读一致。 [主分支作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46246096778)
- stage-9 保留原始截图阻断，待按新成对提交补独立复跑与 stage-10 联调。#179、#178、#180 的候选已可以回到整仓门禁。C28 的既有 Moments HTTP 路由另有专人核对并补入权威 OpenAPI。
- [#190](https://github.com/yellowpeachxgp/day-in-school/pull/190) 的 `a524cc77` 已通过开发机 280 项数据库测试、12 项迁移矩阵、3 项回滚和整仓门禁。v0.14.0 正式发布的 v6 与常规 v6 都走同一条生产迁移链。新头待两位独立审阅者复核。
- 云端 [#40](https://github.com/yellowpeachxgp/cloud-in-school/pull/40) 的 `117df281` 以强制实库模式通过 380 项、零跳过。45 秒容器创建截止及回收收据已实测，托管同 SHA 首跑通过。新头待双审。 [云端托管回执](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46246961920)
- W4-07 托管测试的一项首轮波动仍作为待办。返修派发被自动安全审查拦截，现有失败记录、重跑记录均已保留。
- [#173](https://github.com/yellowpeachxgp/day-in-school/pull/173) 已更新到 `8610e8da`。开发机 36 项专项、七张问答截图和三张共享加载截图通过，待新头双审。
- [#191](https://github.com/yellowpeachxgp/day-in-school/pull/191) 已提交四款小组件的原生 RemoteViews 截图。33 项专项、8 张截图比对通过，证据等级为 `MOCK_TESTED`，待独立审阅及复跑。
- 阶段 9 与 10 联调已派发。BYOK #182 已进入独立门禁，通过后按当前两仓 main 组下一趟列车。全局搜索 #179 已恢复候选归并和开发机整仓验证。

## 后续进度（17:38）

- #182 的旧头缺少 #186。独立整仓重现成绩加载态卡死，退出 143，前置失败保留。AI 三模块独立快测 176 项通过、两图一致、敏感扫描清零。当前正在同步新主线以生成替代候选，列车 021 尚未组建。 [#182](https://github.com/yellowpeachxgp/day-in-school/pull/182)
- #183 精确提交 `dcfdc0d7` 已获独立文档审阅及开发机敏感扫描通过。#188 保留原 stage-9 退出 143，独立复核与敏感扫描均完成。 [#183](https://github.com/yellowpeachxgp/day-in-school/pull/183) · [#188](https://github.com/yellowpeachxgp/day-in-school/pull/188)
- 三阶段预约 #187 的精确提交 `e25b1227` 通过开发机 358 项专项与整仓门禁。合成回归覆盖同 Profile 换号、撤钟、崩溃重放和截止最后一毫秒。待独立双审。 [#187](https://github.com/yellowpeachxgp/day-in-school/pull/187)
- 既有 Moments 路由与认领页已开成对 PR。云端同提交托管通过。Android 的构建与架构作业通过，跨仓哈希比对仍指向旧云端 main。成对审阅及合入后两仓补偿门禁仍待执行。 [Cloud #41](https://github.com/yellowpeachxgp/cloud-in-school/pull/41) · [Android #192](https://github.com/yellowpeachxgp/day-in-school/pull/192)
- 云端 #40 复审发现临时目录会删除待回收收据。修订到 `24fc1280` 后，现场严格实库 380 项零跳过，容器和收据残留为 0，托管首跑通过。新头还需两位独立审阅者与独立门禁。 [Cloud #40](https://github.com/yellowpeachxgp/cloud-in-school/pull/40)
- #191 的八张截图在所测尺寸通过。今日课程和下一节课的 144dp 早期录图裁切，两个 Provider 声明的最小可缩高度均为 110dp。小尺寸证据保留待闭环。 [#191](https://github.com/yellowpeachxgp/day-in-school/pull/191)
- 搜索、收件箱和办事导航已分别返回开发机整仓门禁，阶段联调仍在执行。

## 后续进度（18:01）

- #182 已归并含 #186 的主线，精确新头 `b9cd4e4d` 保留原 21 路径的功能补丁。作者整仓 748 秒通过，含 176 项 AI 和设置测试、5 张图片零差与敏感扫描。槽 7 正独立复跑新头，槽 9 在通过后组织 #182、#183、#188。
- 全局搜索 #179 已更新到 `cad94a20`，开发机首跑 2,285 项、141 张截图全部通过，定向搜索 14 张图零差。待独立复审和整仓复跑。 [#179](https://github.com/yellowpeachxgp/day-in-school/pull/179)
- C28 成对最新头为 Cloud `bdf8d33b`、Android `5c4c2a02`。标准可选认证和 413/503 机器可读错误码已补写。13 份契约、3 份共享校验器一致。云端同提交的前两次整仓均在既有 W4-07 用例失败，第三轮通过，四项新 C28 测试三轮均通过。保留波动事实与 §14 的首跑计分要求。
- #40 独立复审追加发现日志过期清理和错误命令行泄漏风险，已安排把未决回收收据移到专用产物区并脱敏异常。#191 已开始核对真实可缩尺寸及必要的最小修复。

## 阶段 9 与 10 联调

槽 10 使用 Android `82a6453059a321376b076b15382366a1868ae5ae` 和 Cloud `a95e65138b7ebf663dae330f57a7e63e60d860d5`，验证前后回读 GitHub 与开发机主分支一致。Android `android-full` 首次现场执行 2,240 项通过，完成双 Lint 和 Debug、Release APK。Cloud 373 项通过，两仓契约和敏感扫描通过。

阶段 9 旧基线的 143 退出及三处 Loading 卡死仍保留。新基线的三组加载态 44 张截图在全量和定向首跑均零差异。C24 三模块 109 项全过，C25 外观 539 行、依赖检查和开发机脚本哈希通过。C26 的四款小组件、完整 W0-11 三阶段和其它与预约相关的能力仍待逐项核对。阶段联调已由另一名审阅者交叉复核。 [联调报告](https://github.com/yellowpeachxgp/day-in-school/blob/79ab285b4c2da941fcac612d07c589bab0b59a68/task-notes/campus/acceptance/stage-10.md) · [15 条机读证据](https://github.com/yellowpeachxgp/day-in-school/blob/79ab285b4c2da941fcac612d07c589bab0b59a68/task-notes/campus/acceptance/evidence/stage-10.jsonl)

## 后续进度（18:12）

- 收件箱 #180 已更新到 `9c0d81c1`，整仓首跑 1,362 秒通过，六模块快测首跑通过，三张 C09 截图一致，敏感扫描零命中。主分支并入后补丁不变，合并提交正文的基线字段出现编码异常，父提交及 PR 正文已核对完整 SHA。 [#180](https://github.com/yellowpeachxgp/day-in-school/pull/180)
- 搜索 #179 的分支推送托管作业通过，PR 首次作业在 Robolectric 下载 Maven 工件时退出，已发起精确同头的失败作业复跑。两次结果及开发机首轮记录分别保留。 [托管首轮及复跑](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46249938968) · [分支推送作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46249937564)

## 后续进度（18:19）

- 阶段 10 已完成独立交叉复核，报告为 #193。现场 `android-full` 首跑 2,010 秒。整仓 2,240 项来自执行者汇总，保留的专题 XML 可复算，完整 XML 已不可独立复计。四款小组件与 W0-11 仍未覆盖完成。 [Android #193](https://github.com/yellowpeachxgp/day-in-school/pull/193)
- Room #190 首位独立审阅者核对 v0.14.0 的真实 v6 模式与发布标签逐字节一致，认可完整链、回滚和重开，待二审与独立门禁。 [Android #190](https://github.com/yellowpeachxgp/day-in-school/pull/190)
- 办事导航 #178 更新至 `04829b18`，开发机三门首跑通过，定向 167 项和四图零差，#186 的六条路径在 PR 最终差异中为零。待独立审阅、复跑和列车。 [Android #178](https://github.com/yellowpeachxgp/day-in-school/pull/178)
- 云端 #40 的 `a92d31b2` 严格实库 382 项零跳过。独立一审确认持久收据经隔离老化清理仍保留、失败命令路径脱敏，托管同头首跑通过。C28 成对契约的标准认证和机器错误码也通过第一位复审。两项均进入二审。 [Cloud #40](https://github.com/yellowpeachxgp/cloud-in-school/pull/40) · [Cloud #41](https://github.com/yellowpeachxgp/cloud-in-school/pull/41) · [Android #192](https://github.com/yellowpeachxgp/day-in-school/pull/192)
- #187 的独立审阅发现 D1 的既有真实写路径、云端交接时序、换号或擦除后旧回执写回与通知清理四类阻断。Android 原 PR 返修，云端现有执行链需另补默认关闭的授权门禁。 [Android #187](https://github.com/yellowpeachxgp/day-in-school/pull/187)
- #179 独立审阅发现课程期限过滤、并发分页和回填、资料跳转、历史撤销及隐私展示缺口。#180 的冷启动分享与 PDF 临时明文需要返修。#173 的混合 PDF 空白或扫描页确认与会话切换期间的同意检查仍待返修，并等 #182 先合入。

## 后续进度（18:46）

- #182 最新头 `b9cd4e4d` 的独立 Android 门禁已通过，列车 `train/cis-021` 现场头 `e29a3c8f`，按顺序含 #182、#183、#188。整仓与同 SHA 托管仍是合入条件。
- 两位独立审阅者通过 Room #190 和 Cloud #40 的迁移证据。#40 的独立严格首跑 382 项中 8 个实库用例容器启动失败，场地原因待定位。已保留第一轮；#190 的独立 Android 首轮仍在执行。
- #191 更新至 `7b37a8df`。今日课程和下一节课在声明最小尺寸验证核心信息，保留 8 张既有图，新增 7 张紧凑图；48 项专项、Android、敏感扫描与托管 CI 已过。设备真实 Launcher 和拖拽缩放仍待 `DEVICE_TESTED`。 [小组件 PR](https://github.com/yellowpeachxgp/day-in-school/pull/191)
- 云端预约授权防护已开 #42，精确头 `d8fc1a54` 的开发机首跑 394 项零跳过，敏感扫描零发现，托管同头首跑通过。覆盖无授权、撤权及身份切换后的合成写入次数为零，并保留三阶段 Mock、只读和历史回执。待双审和独立复验。 [Cloud #42](https://github.com/yellowpeachxgp/cloud-in-school/pull/42)
- #179 的托管 PR 作业第二轮已通过，C05/C06 的功能和隐私阻断仍在返修。#178 的两个托管首次都在 Robolectric 下载 Maven 工件时失败，PR 作业第二轮待核验。 [搜索复跑](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46249938968) · [办事导航作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46251644732)

## 后续进度（19:00）

- 列车 `e29a3c8f8e454c7021ec86df1b7315d18a5b8413` 的现场 `android-full` 首跑 2,041 秒通过，Cloud 373 项，两仓契约与敏感扫描全绿。#182 独立整仓 1,244 秒通过，21 个路径与原双审补丁一致。两仓 `main` 仍为 Android `82a64530`、Cloud `a95e6513`。 [列车托管作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46254786016)
- R0-3 独立前置首跑因验证员将证据目录权限掩码传给门禁，实库容器无法读迁移文件。恢复默认权限后新隔离分支同 SHA 严格实跑 382/382，PG17 0005–0011 7/7、容器回归 8/8、零残留。首轮失败保留，§14 仍需最终成对 SHA 首跑。
- #190 的独立 Android 实跑 2,252 项、数据库 280 项、零跳过；Room 完整迁移 12/12，既有迁移 15/15。与 Cloud #40 均已完成双审及独立门禁，待列车。
- C28 两位独立审阅者通过成对契约变更。Cloud #41 的精确头独立首跑 380 项、零跳过、内层契约通过；Android #192 正独立执行。作者前两轮 W4-07 失败仍有回执，第三轮同路径覆盖了原日志，仅保留作者记录。
- #191 独立审阅确认 48 项、23 条宿主尺寸、原八图相同与新七图。#178 独立审阅核对 167 项和四图，托管 PR 第二轮通过。#191 在独立整仓门禁，#178 等 BYOK 合入后复核应用入口。
- Cloud #42 首审发现校方会话主体、历史退座与跨窗口重试三类缺口，已退回原 PR。#173 已开始 PDF 全页核对和发送会话世代修复，应用入口等 #182 合入后按顺序接线。

## 列车 021 已合入

合入顺序为 #182 `e4d821968dc6eb82814c26f72c3f87a0c79ed7a3`、#183 `5c5f556ef74a3b18cd72aea4a22fec7649f84162`、#188 `f0145b0cbef627dfa6a229d2e7287143a5b18cbf`。三笔源码树与列车阶段树逐笔相同，三个远端候选分支仍可回读。GitHub 和开发机的 Android `main` 均为 `f0145b0cbef627dfa6a229d2e7287143a5b18cbf`，Cloud `main` 均为 `a95e65138b7ebf663dae330f57a7e63e60d860d5`。同列车托管与 Android 合入后的主线 CI 均首轮全绿，stage-11 联调正在执行。 [列车作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46254786016) · [新主线作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46255882527)

## 后续进度（19:25）

- 列车 022 已开始组车。Cloud 候选 #40 与 #41，Android 候选 #192、#190、#191、#193。候选同仓文件无交叠，小组件、C28 Android 和阶段 10 报告均已获精确头独立现场回执。
- Cloud CI 只在 `main` 推送或目标为 `main` 的 PR 触发。列车需要一张仅供托管 CI 的草稿 PR。成对契约先合云端权威，随后核验 Android 同列车的跨仓作业与两仓主线契约。
- #173 的开发机私有 `49e624b9` 完成全 PDF 页、原件版本和账号会话世代保护，95 项专项与八图一致。其共享 Key 生命周期还需修复，四处宿主入口也等待 #179 写线释放。
- stage-11 基线继续实跑。已发现 Key 在解密后切回调用协程的临界取消场景可能绕过清零。该发现已另开 C10/C27 修复卡，正常设置与预览的实跑证据保留，清零全项仍阻断。

## 后续进度（19:58）

- 阶段 11 在 `f0145b0c` 与 `a95e6513` 上首跑 Android 2,272 项、Cloud 373 项，契约和当前工作树敏感扫描通过。326 份原始 JUnit XML、129 张基线和比对回执已归档。独立复核确认清零取消阻断，C10/C27 整项保持阻断。 [阶段 11](https://github.com/yellowpeachxgp/day-in-school/pull/196)
- 任务板 19:11 快照已经独立审阅及敏感扫描，通过后提交 #195。§14 终验继续待冻结。 [任务板 #195](https://github.com/yellowpeachxgp/day-in-school/pull/195)
- Cloud 列车 022 `b48eefb9` 严格首跑 389/389，PG17 0004–0011 均有回执，Android `68858404` 整仓仍在运行。两仓对端旧哈希比对须在成对合入按 AUTO-024 补偿。
- #179 已恢复只读路径的轻量依赖。Debug APK 为 80,897,249 字节，较上轮减少 83,644,958 字节，包中无 OCR 模型与 ONNX 运行时；2,336 项和 143 图首跑通过。实践课撤销与待排同事务仍在返修。
- #180 已解决 PDF 具名明文及一般冷启动路径。第二次冷启动识别未配置占位档仍阻断，继续同 PR 返修。#187 的旧账号会话在官方手动页面的隔离仍在返修。
- #194 的新清零补丁已验证协程回切与清零，但独立首审发现清除凭据后旧请求仍可派发，正在补单独清除场景。#42 的云端预约防护已双审，仍需独立整仓验证。AC-35 的双端产物前置已派发。

## 列车 022 已成对合入

| 仓库 | PR | 实际合并提交 |
|---|---|---|
| Cloud | #40 | `61731f4c9c6263417e08f6471b5aebefb3a3c7e1` |
| Cloud | #41 | `31be5478ba7fc165b8b710b945502803c00ca290` |
| Android | #192 | `cdbd662d73cb664bf661a1cc4f4afac63cbb813f` |
| Android | #190 | `93385cd44e088a1d8e6a47d19b12a78bcc48b90e` |
| Android | #191 | `0f1d480d1a57ef639f6ab620cb30d9cc954bd50e` |
| Android | #193 | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` |

六笔源码树均与列车逐笔一致。两仓 GitHub 和开发机裸库均指向新成对主线。Android 现场首轮 2,307 项、31 个迁移相关用例和 15 张小组件图通过。Cloud 现场严格首轮 389 项，实际 PG17 7/7、0 跳过、0 相关容器残留。两仓敏感扫描和契约内层通过。

Cloud 托管通过，因工作流只接受目标为 `main` 的 PR，专用验证草稿 #43 的托管 checkout 源码树与列车一致。验证后关闭该草稿，保留分支。Android 首轮唯一失败为比对旧 Cloud `main` 的哈希，为此先合云端权威，再以同列车头的第二次尝试检出云端 `31be5478` 并通过跨仓作业。合入后两仓实际 `main contracts` 通过，13 份契约文件的摘要均为 `e8500cdab1b7bdf253b740a784c4389a10722d58eac9fa313a9ee093311774f5`。 [Cloud 列车托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46260584790) · [Android 列车托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46260576443)

Cloud 与 Android 各自同主线 SHA 的托管 CI 均首轮通过。 [Cloud 主线 CI](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46261539792) · [Android 主线 CI](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46261961992)

## 阶段 12 联调

Fermat 在列车 022 实际成对主线独立首跑。Android 串行无缓存通过 2,307 项，144 张截图、12 条 Room 迁移链用例、双 Lint、双 APK 与架构护栏均通过。Cloud 389 项，真实 PostgreSQL 0005–0011 迁移通过，待核对收据 0。C28 的 182 条活动路由双向校验通过，含 13 条 Moments 路由。12 条预留路由统一返回 501，双边契约扫描退出 0。C26 四款小组件的 15 张图片全匹配，其余 W0-11 仍待闭环。Dirac 已复算 328 份 XML 并交叉复核 21 条机读回执。报告 PR 待独立敏感扫描。 [阶段联调 #197](https://github.com/yellowpeachxgp/day-in-school/pull/197)

## 列车 022 之后的独立检查

- Cloud #42 的双审均对应 `220186912a5d875b6ac01ac1523b5c55743d0b6b`。独立首轮 414/421，归档用的 `umask 077` 误传到门禁，使 PG 容器无法读取 7 个迁移测试的挂载文件。首轮原件保留。恢复默认权限后用新验证分支跑同一 SHA，421/421 通过，两轮授权防护的 18 个主用例、30 个子用例及三阶段调度均通过。作者另有一轮 420/421，唯一失败项为既有 W4-07。证据使用合成学校回执。 [Cloud #42](https://github.com/yellowpeachxgp/cloud-in-school/pull/42)
- AC-35 首轮成对检查在 Android `f0145b0c` 与 Cloud `a95e6513` 进行。Android 两次无缓存构建的 Debug APK SHA-256 同为 `371a233b2a8b9ed71f16027521b9390cd36ec7a5de74d362801afcb775d179e3`。Cloud 两个实际 OCI 的 SHA-256 分别以 `184e4abb` 和 `962f47d9` 开头。外部插件压缩包被两处构建目录复制进镜像，已分派修复。第二发布者的安装、运行、确认升级、回滚、卸载和隔离有合成证据，单独禁用仍需实跑。开发机保留原件 `campus://artifacts/cis-slot10-ac35-f0145b0-a95e651/`，最终冻结对需重做。
- AC-35 云端修复候选 `8d12d28d113aa24905a1feac7e42edef5207f173` 的两个独立无缓存 OCI 归档逐字节相同，均为 62,134,784 字节，SHA-256 同为 `05675991de02c0d75b1aedfe0ee61b48beafacaad04df137ab34de9ca685c2e0`。用实际镜像确认两个参考插件和第二发布者的安装、升级、独立禁用、回滚及卸载，Cloud 389/389。前置候选因空目录残留仍不等，保留两轮原件。现场隔离拦截了 15 次校方外联尝试，先把 #42 的测试回环限制放进列车 023，随后再用最新主线复验镜像候选并开 PR。 [云端镜像候选](https://github.com/yellowpeachxgp/cloud-in-school/tree/fix/cis-w6-ac35-plugin-artifact)
- BYOK #194 的 `0ec7a34e` 首轮 2,318 项通过，含 1,180 个 Android 用例与 1,138 个 JVM 用例。独立复审确认单独撤权后不再入队，另外发现调用方取消时底层队列可能仍派发、响应转换失败时等待未必结束、一次确认可被 HTTP 客户端重发。三项仍在当前 PR 返修。 [Android #194](https://github.com/yellowpeachxgp/day-in-school/pull/194)
- 办事导航 #178 的 `e528d941` 整仓首轮 2,343 项及四图通过。定向首轮 Gradle 进程中断，第二轮同头无缓存通过 167 项，原件均保留。托管贡献工作流首轮访问 11 个公开来源均报错，同头只重跑该作业后，实际 11/11 可达。 [Android #178](https://github.com/yellowpeachxgp/day-in-school/pull/178) · [托管可达性作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46264547296)
- #178 的第一次独立复审确认归并保留办事导航、BYOK 与 #186 的六份加载态文件。第二位审阅发现旧版本全量恢复会接受含新增键的备份，随后严格解码会拒绝整条办事进度，答案、步骤和提醒均不可读。已退回同一 PR。#179 的 `7caaae9f` 把删除最后一条实践课规则和撤销后的待排行恢复纳入同一事务，首轮整仓 2,379 项、14 张搜索图通过，仍待独立复审。 [Android #178](https://github.com/yellowpeachxgp/day-in-school/pull/178) · [Android #179](https://github.com/yellowpeachxgp/day-in-school/pull/179)
- #194 返修后的 `339c4347` 首轮通过 2,323 项，合成用例覆盖实际取消登记、清除及替换重叠、异常回调清零与单次 POST。上一个候选的托管首轮两项失败仍独立留存。新头双审与独立门禁待办。 [Android #194](https://github.com/yellowpeachxgp/day-in-school/pull/194)
- #179 独立复审确认本次待排行与课程撤销同事务，另发现旧待排表单仍可能改写刚恢复的规则、旧快照的主键若被同档其他课程占用可能覆盖其记录。#180 复审确认双冷启动和 PDF 原件保护，发现擦除在更新配置标记前可接纳新分享，后者可能在擦除结束后写回。三个问题分别回到原 PR。 [Android #179](https://github.com/yellowpeachxgp/day-in-school/pull/179) · [Android #180](https://github.com/yellowpeachxgp/day-in-school/pull/180)
- #187 的 `8d1c2688` 首轮整仓 2,360 项，定向 528 项。两条页面和一条仓储合成回归覆盖 B 登录成功或失败先返回、账号与计划流乱序及返回 A 可查本人历史。新头在独立复审。 [Android #187](https://github.com/yellowpeachxgp/day-in-school/pull/187)
- W6-00 在主线 C28 上的开发机候选为 Cloud `2623a6d6`、Android `a496e047`。正式契约入口、SDK、Android 对 72 份原始夹具的判定和错误码一致，12 正例与 60 反例。两份签名示例和四种 CLI 模板通过标准 Schema 校验，六槽与 YAML 一致。两仓 89 份文件逐字节一致，摘要 `c919ca42ec01593a6c0797c4e5995365d18b0886fcf5fa271b57cc7b65e0bf18`。现场 Cloud 394/394，Android 整仓和双边敏感扫描通过。外层契约检查仍在比对旧对端，新候选待 Cloud #42 合入后重新归并和双审。 [Cloud #39](https://github.com/yellowpeachxgp/cloud-in-school/pull/39) · [Android #184](https://github.com/yellowpeachxgp/day-in-school/pull/184)

## 列车 023 已成对合入

| 仓库 | PR | 实际合并提交 |
|---|---|---|
| Cloud | #42 | `9822d94bc46489468b8045274ac7fb9d412a1560` |
| Android | #196 | `7e513e11fa88f271d096397a64e47f5784030a20` |

两笔实际 Git tree 与列车各自相同，GitHub 和开发机裸库一致。Cloud 严格首轮 437 项、实际 PostgreSQL 7/7、零跳过和零相关容器残留，现场与托管均确认 `npm test` 启用回环守卫。Android 串行无缓存首轮 1,979 秒与 2,307 项通过，31 项迁移相关用例、15 张小组件图一致。双仓契约及敏感扫描通过。Cloud 托管采用同树的验证草稿 #44，验证完已关闭草稿并保留分支。 [Cloud 列车托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46267968677) · [Android 列车托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46267958635)

Cloud 实际主线的托管 CI 首轮通过。阶段 13 独立核验已按新成对主线启动。Cloud #42 的回环保护现可作为 W6 契约与实际镜像候选的最新基线。早期 Cloud 托管测试的实际网络访问情况缺少独立记录，后续在实际主线查验回环守卫。 [Cloud 主线托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46268427786)

Android 实际主线也首轮通过。列车 024 选定 Android #194、#195、#197。#194 的双独立审阅检查了发送前注册取消、回调清零和单次 POST。同头第三方整仓 2,323 项通过，29 个任务使用缓存，凭据 Android 模块无缓存另跑 28 项，JVM AI 模块首轮实跑 26 项。两份治理文档的独立敏感扫描各退出 0。 [Android 主线托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46268513903) · [BYOK #194](https://github.com/yellowpeachxgp/day-in-school/pull/194) · [任务板 #195](https://github.com/yellowpeachxgp/day-in-school/pull/195) · [阶段 12 #197](https://github.com/yellowpeachxgp/day-in-school/pull/197)

阶段 13 已在实际主线完成独立首轮。Cloud 437 项，实库迁移与回环守卫通过。18 个预约授权主用例、30 个子用例及三阶段与重启恢复通过，使用合成回执。Android 2,307 项含实跑 1,330、缓存 977，四款旧小组件的 15 张对照图均为实跑。双仓契约与敏感扫描退出 0。C10、C27 仍记录阶段 11 的五项阻断，C26、R0-7 完整 Android 回归等 #187。报告待独立交叉复核。 [阶段 13 #198](https://github.com/yellowpeachxgp/day-in-school/pull/198)

## 当前候选的独立审阅

- #178 的新头 `c30225b6` 保持基础进度 v1 的旧读端可读形状，材料另存并同事务更新。Room v14 合成全量备份恢复后旧解码器仍可读取答案、步骤和提醒，新读端也恢复材料。首轮整仓 2,350 项、定向 174 项、八项兼容专项和四图通过，待两位独立复审。早期候选若生成含内联材料的备份，需用新端恢复并保存对应进度后重新导出。 [Android #178](https://github.com/yellowpeachxgp/day-in-school/pull/178)
- #187 的独立 Android 报告 2,360 项，其中 2,136 项实跑、224 项缓存，三个相关模块共 528 项实际执行。第二位源码审阅仍发现校方登录失败可确认目标绑定、Cloud 换绑后旧绑定计划有短暂显示窗口。两处均退回原卡，本次列车 024 只带三张已完成审阅的 PR。 [Android #187](https://github.com/yellowpeachxgp/day-in-school/pull/187)
- W6-00 前置独立审阅发现 Android 会接收一类 Cloud SDK 和正式契约入口拒绝的非法 Unicode 转义。共享原 72 份的结果一致，这类输入还缺共享用例。AC-02 按用户口径继续补齐三端一致，保留原夹具和裸 Schema 对照。AC-35 已归并正式 Cloud 主线生成新现场头 `4b379fd9`。 [Cloud #39](https://github.com/yellowpeachxgp/cloud-in-school/pull/39) · [Android #184](https://github.com/yellowpeachxgp/day-in-school/pull/184)
- Cloud #45 的 `4b379fd9` 两个独占构建器实际无缓存生成相同 OCI，各 62,138,368 字节，SHA-256 同为 `a68531148e29d3b0ae5bd52de06f6b5e619cbca32a4c9cfc9f5e1c5a92f429af`。实际镜像内两份参考插件可用，第二发布者生命周期及独立禁用通过。Cloud 首轮 436/437，唯一失败为 W4-07，同头整仓复跑 437/437，原件均留存。托管首轮和两仓契约核对通过，待双审与独立现场。 [Cloud #45](https://github.com/yellowpeachxgp/cloud-in-school/pull/45) · [同头托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46269816368)
- 收件箱 #180 新头 `ee5b1116` 把分享接纳与提交接到同一个 Profile 擦除屏障。实际 Activity 合成回归模拟 Room 已清完、配置未复位时进入的新 Intent，留下 0 条目、0 原件。晚到的旧 PDF 许可也无法回写。整仓 1,185 秒和三图通过，待同头双审和独立现场，两个早期候选失败已归档。 [Android #180](https://github.com/yellowpeachxgp/day-in-school/pull/180)

## 列车 024 已合入

| PR | 实际 Android 合并提交 |
|---|---|
| #194 | `6500c89c25c8a0191a7571d7a7d166dac729d152` |
| #195 | `2bac9fb6a53fb7f49bbd153d2057f011c42c9073` |
| #197 | `f64f441a7e902efc0ff028d7c175453854065f01` |

三笔实际源码树与列车逐笔一致，Android 主线已同步开发机，Cloud 主线仍指 `9822d94bc46489468b8045274ac7fb9d412a1560`。列车 Android 首轮 2,323 项、零跳过，测试任务 21 个实跑、27 个缓存、5 个无源。AI 两模块另实跑 54 项且零缓存，Cloud 437 项和实际 PG 7/7 首轮通过。双边契约与敏感扫描退出 0，Android 列车托管首轮通过。现在 #173 可以使用已合入的正式 BYOK 撤权与一次性发送。 [024 列车托管](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46269890538) · [资料问答 #173](https://github.com/yellowpeachxgp/day-in-school/pull/173)

资料问答已在开发机产生归并头 `e3b95b3c`，解决四处宿主冲突并保留 AI 设置与课程问答各自入口，接入正式 BYOK Provider。正在复验实际宿主取消路径和整仓。前置私有候选的 95 项与八图原件保留。 [资料问答 #173](https://github.com/yellowpeachxgp/day-in-school/pull/173)

资料问答公开头已更新为 `f4ff9054`。首轮定向 272 项、无缓存整仓 2,370 项和 152 图通过，含课程问答八图。实际宿主退出验证发出前取消、拒绝旧响应和缓冲清零。原件确认覆盖 PDF 所有物理页及同一版本。双审与独立现场待办。 [资料问答 #173](https://github.com/yellowpeachxgp/day-in-school/pull/173)

资料问答的第一位独立审阅发现旧身份失活与真实 BYOK 提交之间还有时序窗口。常规撤权规则、全页确认和精确引文已复核，发送端的旧身份许可需和实际提交同步排序，已由原卡返修。 [资料问答 #173](https://github.com/yellowpeachxgp/day-in-school/pull/173)

阶段 14 联调在列车 024 实际主线完成。Android 首轮 2,323 项，AI 两模块无缓存重跑 26＋28 项，前一阶段五项 BYOK 阻断均有通过回执。归档 328 份 JUnit、68 份 Lint 与 144 张基线和比对记录，未发现独立渲染 PNG。Cloud 普通首轮 437 项通过，启动时漏传实库强制开关。保留首轮原件后，同头明确启用开关的全量也通过 437 项和实库迁移。C10 合成联调通过，C27 的 BYOK 部分通过，完整擦除仍待 #180。报告待交叉复核，正式 §14 终验仍待两仓最终冻结。 [阶段 14 #199](https://github.com/yellowpeachxgp/day-in-school/pull/199) · [Android 实际主线首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46270845077/attempts/1)

## 22:59 任务闭环进展

- 两仓插件正式契约候选已获双审和独立现场回执。Cloud 442 项，Android 2,310 项，插件解析另用无缓存 JVM 实跑。74 份共享夹具同判同码，12 正、62 反。91 份契约逐字节一致。对旧对端 `main` 的外层各退出 1，列车按 AUTO-024 核对并补偿。 [Cloud #39](https://github.com/yellowpeachxgp/cloud-in-school/pull/39) · [Android #184](https://github.com/yellowpeachxgp/day-in-school/pull/184)
- Cloud #45 双审及第三方实物复验完成。49 秒的严格全量首轮 437 项通过。两个新断网构建器产物逐字节相同，首建 B 实跑第二发布者 15 步，另一会话可继续使用。构建预检定位层失败及 `tar --compare` 的属主差异原件均保留，追踪文件字节和权限单独核对。两端主线冻结后仍重做实际产物。 [Cloud #45](https://github.com/yellowpeachxgp/cloud-in-school/pull/45)
- 核对普通 CI 的第二发布者生命周期。Cloud 现有套件已含独立停用拒绝，Android 的正常用例需补独立停用和再启用断言，已分派扩展既有宿主无写入测试。
- #178 最新 `b15370c0` 保证旧内联材料未编辑时也能直接导出，转换发生在冻结副本，旧 Room v14 恢复保留基础进度。整仓首轮 2,371 项，两次独立审阅通过，现场复验待回执。#179 最新 `1e53c3e6` 的旧表单冲突和旧快照主键归属通过独立审阅，作者首轮 2,405 项，独立现场待安排。 [Android #178](https://github.com/yellowpeachxgp/day-in-school/pull/178) · [Android #179](https://github.com/yellowpeachxgp/day-in-school/pull/179)
- #180 最新候选已消除旧内容回显和写回。复审仍发现擦除已开始、异步取消未到时 Room 可以发起新查询。#187 第二审发现旧解绑回包可能影响新会话，预约页也需在实际发布处复核世代。两项均退回原 PR。 [Android #180](https://github.com/yellowpeachxgp/day-in-school/pull/180) · [Android #187](https://github.com/yellowpeachxgp/day-in-school/pull/187)
- 列车 025 已锁定云端 #39、#45，Android #184、#198、#199、#200。阶段 13、14 报告已经交叉复核并各自通过独立敏感扫描。用户的 R0-6 决定与任务板已提交 #200，保留两仓最终全史原件及风险归并。 [阶段 13 #198](https://github.com/yellowpeachxgp/day-in-school/pull/198) · [阶段 14 #199](https://github.com/yellowpeachxgp/day-in-school/pull/199) · [任务板与历史处置 #200](https://github.com/yellowpeachxgp/day-in-school/pull/200)

## 列车 025 已成对合入

| 仓库 | PR | 实际合并提交 |
|---|---|---|
| Cloud | #39 | `e615d16ce42efc1cc6c63a131d546e1829e2c3db` |
| Cloud | #45 | `7143168400a9614dcae87c11346c8e0ddfa61919` |
| Android | #184 | `2dd786cdd0857d97b843766fee7be834d8a16546` |
| Android | #198 | `fa34f143e83d0d4dba8fcfa95c10cfc082f3c115` |
| Android | #199 | `4e7a9a2e16965bd0389612f93eaf9dd76962f73b` |
| Android | #200 | `992d7b3cf3f9c3662a85d4bdc4a5d79d9400e4d5` |

六笔实际源码树逐项与列车一致，GitHub 与开发机已同步。现场 Cloud 442 项、真 PG 7/7、零跳过与零残留。Android 295 秒、2,326 项、零跳过，22 个测试任务实跑、26 个使用缓存。C22 七个运行时用例实跑读取共享 74 份夹具。双仓首敏感扫描零发现。两列车 91 份契约逐字节一致，目录摘要 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。

Cloud 列车托管实际检出与候选同树，两个实际 Cloud 主线提交各自托管首轮通过。Android 列车托管首轮的非跨仓作业通过，跨仓哈希比对取到旧 Cloud 主线而失败。同一 Android 列车第二轮检出 `7143168400a9614dcae87c11346c8e0ddfa61919`，跨仓通过后合入 Android。Dirac 独立重跑两仓实际 `main contracts`，Android 1 秒、Cloud 2 秒均退出 0，日志各回读准确对端，91 份契约摘要一致。Fermat 已按两仓实际主线启动阶段 15 独立联调。 [Cloud 列车托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46276464675) · [Cloud 实际主线托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46278660466) · [Android 列车跨仓复测](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46276458735/attempts/2)

Android 实际主线托管首轮的契约、架构作业通过。`:feature:degree:testDebugUnitTest` 有 1 项失败，托管报告定位 `DegreeViewModelTest.kt:195`。测试在假仓库已有认定记录时读到尚未清空的 UI 草稿。该作业跳过其后的截图、Lint 和 APK 构建。首轮日志和 JUnit 原件已保存，W3-01 已安排测试同步修复和独立复测。 [Android 实际主线首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46278932957/attempts/1)

## 阶段 15 独立联调

按 025 合入后的两仓实际主线执行。Android 首轮现场 `android-full` 通过 2,326 项，其中 1,500 项实跑、826 项来自缓存，毕业进度失败用例的现场结果来自缓存。Cloud 回环守卫下严格首轮通过 442 项，实 PostgreSQL 迁移与清理通过。双向契约和两仓敏感扫描退出 0。C28 核对 182 条活动路由、13 条 Moments 路由和 12 条统一 501 的保留路由。Android 托管首败使阶段 15 整体仍阻断。 [阶段 15 #204](https://github.com/yellowpeachxgp/day-in-school/pull/204)

C22 的 AC-01、AC-02 正式三端 74 份夹具、AC-03 和 AC-34 均有现场证据。Android 插件专项无缓存实跑 75 项和 49 张截图。明确标注的模拟示例在两端完成加载、渲染、命令判定、提权确认、回滚、卸载。AC-35 已复核旧 Cloud OCI 实物，最终成对提交的双 OCI、Android 冷 APK 和第二发布者安全复验待完成。Android #201 同头无缓存实跑 8 项，第二发布者生命周期输出宿主 Git 树零修改，首次共享缓存锁失败回执随后续成功结果一起保留。 [阶段 15 #204](https://github.com/yellowpeachxgp/day-in-school/pull/204) · [第二发布者 #201](https://github.com/yellowpeachxgp/day-in-school/pull/201)

## 恢复列车 026

#205 只改毕业进度测试，认定和撤销均在公开成功状态发布后断言。作者与独立现场分别无缓存跑过 8 项。合并提交 `1cd8568946c1e1642105d8be0605e09d94958d5e` 与列车 `c588cc2739b3d41645ece14da1204a4f2893536e` 双父及同源码树已核对，并已同步到开发机。原主线托管首败及阶段 15 的阻断维持留档。 [修复 #205](https://github.com/yellowpeachxgp/day-in-school/pull/205) · [旧主线首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46278932957/attempts/1)

Android 列车 `android-full` 首轮 68 秒通过 2,326 项，22 个测试任务实跑、29 个命中缓存，另有 Degree 无缓存 8 项。Cloud 实际同头严格首轮 52 秒通过 442 项，契约 10 项、PG 0005–0011 七段通过，残留容器为零。双向契约及双仓敏感扫描首过。Android 列车托管三作业首过，阶段 16 已按合入后的实际主线启动。 [列车托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46282980357/attempts/1) · [Android 实际主线托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46284211835/attempts/1)

阶段 16 两仓现场全量、双向契约、敏感扫描及实际主线托管首轮通过。Android 2,326 项中 1,141 项实跑、1,185 项来自缓存。Cloud 实跑 442 项和实库迁移。无缓存 C11 相关 325 项，包含全部 8 项 Degree 测试，12 张成绩页图比对一致。核对 App 依赖和生产入口，毕业进度与选课沙盘模块仍未装配。两项各自安排接线和专属基线，共享导航按顺序交接。 [阶段 16 #207](https://github.com/yellowpeachxgp/day-in-school/pull/207)

## 列车 027 实际合入

| 仓库 | PR | 实际合并提交 |
|---|---|---|
| Cloud | #47 | `faefc74654daddaa033408b2871dd46141efabff` |
| Android | #178 | `4562e0e5d86c8e4c259f3432cd18810612bc60b8` |
| Android | #201 | `880354ea19194891095a71c779ded48d313be538` |
| Android | #203 | `380e765bee0679556090c43175afd5babb063a3e` |
| Android | #204 | `bd5bad6cbfd3ef33dc4a99e2fa0f5a17c4096aa3` |
| Android | #185 | `7b9d460cf5219365d27b7cf340b0a0cfbff68143` |
| Android | #206 | `9a9b55e47edc9c3c337c6595aad5908f2e6e9659` |

列车 Android `3524d93f15054f2d206dbcf6d65aba48bf893161` 实跑 320 秒、2,374 项，38 个单测任务实跑、13 个命中缓存，Room 31 项沿用缓存，Roborazzi 148 图一致，双 Lint 各 35 项实跑。Cloud 候选 `e76773210efffc203b3a628bf6a9560b38263d7e` 的严格首轮 54 秒、442 项、实 PostgreSQL 7 段、残留容器零。两仓首轮契约和敏感扫描都通过，实际两仓仍同一契约树。Cloud 托管实际检出 `acc76491c15b3b9ff3e27f69052a8e2cc5fd232a` 与列车同树，临时验证草稿已关闭且分支保留。阶段 17 开始实际主线联调。 [Android 列车首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46286567381/attempts/1) · [Cloud 列车首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46286541443/attempts/1)

阶段 17 已独立复验实际双仓 `main contracts`，Android 与 Cloud 的外层进程和门禁均退出 0，各自读到本轮准确对端。91 个契约文件的一致摘要为 `93def68797911b3fb633f51b713056905b794ffa75a674b7e4789e76f2c96379`。

## 阶段 17 实际主线联调

Android 现场 2,374 项通过，1,399 实跑、975 缓存。Cloud 严格首轮 442 项及 10 项契约通过，实库迁移和清理有回执。C20 的分支、个人清单、地图、提醒、失效和 V14 新旧备份互读保留证据，同头无缓存 129 项，四张办事截图一致。C22 第二发布者的安装、权限确认、启停、回滚与卸载通过，实际宿主 Git 树无变化，冷 APK 和 OCI 仍待。C28 实测 182 条活动、13 条 Moments 与 12 条统一 501 保留路由。 [阶段 17 #211](https://github.com/yellowpeachxgp/day-in-school/pull/211)

两仓实际工作树敏感扫描及 14 个历史工具合成自测通过。阶段报告的 21 条证据经独立逐项核对，同头独立敏感扫描与托管首轮通过。Cloud 测试数由原始日志核算，Android 整仓及 C20 计数核对到归档汇总，原始 XML 未随该阶段归档。 [阶段 17 #211](https://github.com/yellowpeachxgp/day-in-school/pull/211)

两仓可达历史预检原始退出均为 1。各新增一条命中，分别来自 Android #203 和 Cloud #47 脱敏产生的新文档对象，同路径同一行保留了原有链路本地合成负例。独立核对后继续保留原始命中与退出 1。用户批准单列历史风险的范围是四组 26 次。 [Android 脱敏 #203](https://github.com/yellowpeachxgp/day-in-school/pull/203) · [Cloud 脱敏 #47](https://github.com/yellowpeachxgp/cloud-in-school/pull/47) · [风险台账 #210](https://github.com/yellowpeachxgp/day-in-school/pull/210)

## 列车 028 与阶段 18

Android #209 合入 `c54d064421e584a71f443c3270f4fbfef0788498`，树为 `440ff2b21851e923dc3444fd914795a43f8bbb15`。阶段 16 报告 #207 随后合入 `6cf7c99427732a4276ec92346f570d863b271e3e`，树为 `50f58abfb5914e0b538c167c6fc698b7e2ffaad1`。两笔父链逐步核对，第二父均为对应受审提交。实际主线镜像均已回读。 [毕业进度 #209](https://github.com/yellowpeachxgp/day-in-school/pull/209) · [阶段 16 #207](https://github.com/yellowpeachxgp/day-in-school/pull/207)

列车的六项现场和三项 Android 托管作业首轮通过。Android 无缓存全量 1,777 秒，2,383 项通过、31 项 Room 迁移、156 张截图、两套 Lint 和 APK 均实跑。毕业进度用生产入口和两个合成档案的磁盘库验证学分 5→7→5、依据回查和切档旧回调零写。Cloud 实际旧头严格全量 442 项、追加 10 项契约及七段实库迁移通过，残留容器为零。 [列车托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46294399717/attempts/1)

阶段 18 在实际主线再核两仓契约和敏感扫描。Android 整仓 2,383 项中 1,171 实跑、1,212 缓存。C11 五模块无缓存实跑 342 项、8 张毕业图和 12 张成绩图比对一致，归档从原件复点 341 份 JUnit XML 和双 Lint 各 35 份报告。Cloud 严格回环 442 项及契约 10 项通过，七笔 PostgreSQL 实库迁移及清理有原件。阶段报告 25 条证据独立交叉复核通过，报告提交的独立扫描和托管首轮通过。 [阶段 18 #215](https://github.com/yellowpeachxgp/day-in-school/pull/215)

## 列车 029 与阶段 19

实际 Android #179 为 `da2cd8b622ac2994a16aa309b09ee7bb363c8a62`，#210 为 `05d5ade35bede44549d47d4130d6f1840213129f`，#211 为 `4d673bf32409f67986d3f1214d8812e0b0111569`。第一父逐笔连接，第二父精确对应 PR，三个源码树均与列车一致，逐笔已同步开发机。 [搜索与历史 #179](https://github.com/yellowpeachxgp/day-in-school/pull/179) · [风险台账 #210](https://github.com/yellowpeachxgp/day-in-school/pull/210) · [阶段 17 #211](https://github.com/yellowpeachxgp/day-in-school/pull/211)

七项现场与三项托管均首过。Android 整仓 2,465 项，1,195 实跑、1,270 缓存，170 张图一致，双 Lint 各 36 项实跑并实际打包双 APK。C05/C06 九模块 735 项无缓存通过，搜索 14 张、毕业 8 张、成绩 12 张实比一致，核对生产搜索接线和 Debug APK。Cloud 严格首轮 442 项、10 项契约、七段实库和残留零通过。 [列车首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46298607198/attempts/1)

阶段 19 在两仓实际主线上重新验证，Android 整仓 2,465 项中 1,146 实跑、1,319 缓存。C05、C06、C11 无缓存专项 600 项通过，搜索 14 张、办事 4 张实际截图一致。自动化双档案落库链、整机点击和外部 URI 留待正式验证。Cloud 严格回环 442 项、10 项契约、七笔实库迁移及清理通过。32 条 JSONL 及 44 个现场引用已独立核对。文档的托管首轮与独立 secrets 均通过，待列车。 [阶段 19 报告](https://github.com/yellowpeachxgp/day-in-school/pull/219) · [报告首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46302512628/attempts/1)

历史预检使用相同的 534 条证据，前后原始退出均为 1。独立复核确认，新增的十三次中十二次落在 11 张搜索截图的有效 PNG 压缩区，一次来自课表单测的本地操作键。原有两次分别来自毕业截图的压缩区和旧 Key 清除单测中的字面量。现行 Android、Cloud 主线精确查找均无该值。依用户指示归入交接待核，历史来源仍未确认。用户此前批准的历史风险范围为四组 26 次。 [风险台账 #210](https://github.com/yellowpeachxgp/day-in-school/pull/210)

## 列车 030 首轮停点

Cloud 候选 `a649e923e20331c315cfde0be8bfca5582d4df1a` 的严格门禁 442/442、契约 10/10、实库 8 段与清理首过，AC-43 空目录教程八条命令通过。Android 报告候选 `b32585258e2087d62874dddf0b738f7a2e87b623` 的全量门禁 322 秒退出 1，求解器冷态未能在原预算内证明最优解。首轮 2,372 项中 1,053 项实跑、1,319 项缓存，一项失败。双 Lint 各 36 份 XML 和双 APK 已归档。两仓候选保留，实际主线未变化，已开求解器性能返修。 [Cloud #50](https://github.com/yellowpeachxgp/cloud-in-school/pull/50) · [阶段 18 报告 #215](https://github.com/yellowpeachxgp/day-in-school/pull/215)

031 按 §12.5 重新组车，只纳入 Cloud #50，配对实际 Android 主线 `4d673bf3`。Android 全量首轮 93 秒退出 0，S50 实跑，2,465 项中 1,146 实跑、1,319 缓存。Cloud 现场 442/442、契约 10/10、实库八段首过。实际合入双父和源码树与列车记录一致，开发机镜像已回读，实际 Cloud 托管首轮通过。030 首败原样保留。 [列车 Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46445014774/attempts/1) · [实际 Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46446567504/attempts/1)

求解器候选 `563123448539ded1afa73a62447dafa8f663e09e` 把学分边界改为每门课算一次，原 1900 ms 与两秒门槛保留。独立源码审阅、现场 21/21、三族 S50 实跑、扫描和 PR 托管首轮均通过。独立 Sparse 冷态为 329.100 ms，结果完成前五解证明。不同执行窗口负载有差异。032 纳入该候选与阶段 18、19 报告以及任务板更新。 [求解器 #222](https://github.com/yellowpeachxgp/day-in-school/pull/222) · [PR 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46444717259/attempts/1)

032 Android 全量首轮 57 秒退出 0，2,465 项中 1,146 实跑、1,319 缓存。求解器 21 项实跑，Room 迁移 31/31，双 Lint 和 APK 均过。Cloud 442 项、10 项契约、八笔实库迁移及清理通过。两仓 91 个契约文件逐字一致，敏感扫描零发现。实际 #222 为 `277243b9`、#215 为 `0f2a2178`、#218 为 `eb6b8f9d`、#219 为 `334196b1`，双父、四棵源码树及逐笔开发机镜像均核对。 [032 托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46452359451/attempts/1)

阶段 21 在实际两仓验证了上述源码树和托管首轮。求解器 21 项在同一全场无缓存段通过，Sparse 冷态 339.172 ms，无解样本生成最小冲突集。正常沙盘 App 随 #212 单独入车。 [阶段 21 报告](https://github.com/yellowpeachxgp/day-in-school/pull/224)

## 列车 033 验证

Android 候选 `4c952f4f11d70179c81cbf31cab4a0720ab4714d` 的首次全量在复用 Gradle 进程时遇到 Compose Lint 类加载异常，57 秒退出 1。单次 Gradle 进程完整运行 409 秒退出 0，异常所在 Release Lint 已实跑。有一条 HTTPS 夹具因缺合成输入条件未选，#221 精确独立回环及迁移擦除原件已经覆盖此路径，正式冻结轮次应提前配置此输入。Cloud 候选 `c6b5732c07e2e0e63088d1f748b0b945b08237d5` 的严格 443 项、10 项契约、八段实库及清理首过，托管首轮成功。两个候选的 91 份契约逐字一致。 [Cloud 托管首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46463369370/attempts/1) · [Android 托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46464608699/attempts/1)

Android 托管首轮的全模块构建和架构通过，跨仓作业因旧 Cloud 主线的 `cloud-v1.yaml` 摘要差异退出 1。依 AUTO-024，先合 Cloud #51 为 `045f778a`，再合 Android #220 为 `103d7c38`、#217 为 `3246da21`、#216 为 `5646402f`、#221 为 `14af8ea7`、#223 为 `794bc0cb`。六个实际提交的双父、树及镜像均核对。阶段 22 已完成两实际主线的契约与正常 C19 回环补验。 [跨仓首轮作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46464608699/job/142009777892)

## 阶段 22 与列车 034 的原始记录

阶段 22 的实际 Android 首轮全部通过。2,521 项分为实跑 1,305 项和缓存 1,216 项，零失败、零跳过。C19 的正常设置页安装以合成 HTTPS 实跑通过，C14 群组核心实跑 63/63。Cloud 的 443 项测试、10 项契约检查、八笔实际 PostgreSQL 迁移及清理均通过。双方现场契约内外层均退出 0，91 份契约逐字一致，两仓扫描零命中。实际主线两轮托管均为各自首轮通过。 [阶段 22 报告](https://github.com/yellowpeachxgp/day-in-school/pull/225) · [Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46468807583/attempts/1) · [Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46468616964/attempts/1)

034 Android 候选 `5603c5160782d9db3c2e328d38bee51ac856fcd3` 首次现场 608 秒退出 1，归档 113 份 JUnit。两项既有课表并发用例分别到达原设 2 秒和 10 秒超时，候选与实际基线的对应源码相同。同 Cloud SHA 直接复用阶段 22 的严格验证回执，Android 候选的独立契约及扫描门禁退出 0。随后同头用单次 Gradle 进程完整运行 873 秒退出 0，两项原用例实跑分别为 1.278 秒和 5.563 秒，原时限保留。原件为 `campus://artifacts/train-cis-034/`。

034 候选的托管首轮三项通过。Android #212 合入为 `1b1a69293f7d5c5df42c55494afc71a48b3fbfab`，#214 为 `6cebfb95b60ab9d79cc5f9e3d4c7e3ccd51bc8cd`，#224 为 `4d7f2d4b1bf937ef134c19fa42eaa5d72df72832`。三个实际提交的双父及源码树均与候选一致，已逐笔写入开发机。Cloud 主线保持同一验证提交。 [034 托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46476968636/attempts/1)

## 阶段 23 实际双仓联调

Android `4d7f2d4b` 的标准全量首轮退出 0。2,546 项中实跑 1,317 项、缓存 1,229 项，零失败、零跳过。正常课表入口实跑通过，沙盘无缓存复验 21/21，11 张基线无差异。设置签名 ZIP 实跑 7/7，内容包合成 HTTPS 实跑 1/1。两仓 91 个契约文件逐字一致，两侧正式契约内外层退出 0。Cloud `045f778a` 复用阶段 22 的严格现场、实库迁移、清理和托管首轮原件。 [阶段 23 证据报告](https://github.com/yellowpeachxgp/day-in-school/pull/227) · [实际 Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46480203797/attempts/1)

## 列车 035 验证与实际合入

候选 `2ac508423536c25477e37fd1105c0d997094504f` 的开发机标准全量用时 559 秒，2,615 项零失败、零跳过。C19 合成 HTTPS 实跑 1/1，Android 契约和扫描均退出 0。#180 合为 `b4c3e6207837c88a1b7f1c1bc1f90c39e11443e6`，#226 合为 `a95e9ffeb8f3263ad8122908f2ac7c6b1dfbcdb4`，#225 合为 `40a89ba742cd1a812908f3fc7c0f375f27ad4b19`。三笔实际双父及源码树与候选相同，已逐笔同步开发机。 [035 托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46483946030/attempts/1)

预约撤权 Cloud 候选 `32e4c2b1a5a2581801ae18a9b0d660500ab08be3` 已准备，严格现场首轮有 1 项既有用例失败。同头整仓复验 447/447、契约 10/10、PG 8/8 均过，清理残留为零。验证草稿托管首轮通过，实际检出源码树与候选一致，首轮现场原件单独保留。 [Cloud 托管首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46486397982/attempts/1)

## 阶段 24 实际双仓联调

Android `40a89ba7` 首轮标准全量退出 0。2,615 项中实跑 1,361 项、缓存 1,254 项，零失败、零跳过。正常分享与收件箱宿主实跑 14/14，内容包 HTTPS 实跑 1/1。改课确认、原件授权、Room 擦除和共同空闲两档案列表／详情使用同树 035 候选的实跑原件，记录中单列缓存来源。两仓契约逐字一致，现场内外层均退出 0。两仓托管首轮通过，Cloud 复用同提交已有严格现场与实库回执。 [阶段 24 报告](https://github.com/yellowpeachxgp/day-in-school/pull/228) · [实际 Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46487402413/attempts/1)

## 列车 036 的现场首轮与两条 PR 托管原件

036 候选 `bc7503b5543e597b83f9a5f43401a7ac4a11be63` 在 `:app:mergeDexRelease` 报 Java 堆耗尽，212 秒退出 1。首轮保留 248 份 JUnit XML 和进程内存回执。C13 正常应用入口实跑 2/2，内容包合成 HTTPS 实跑 1/1。契约及扫描退出 0，两仓 91 份契约一致。标准全量在原每槽 10 GiB 约束下以单 worker 完整复验，716 秒退出 0。2,670 项零失败、零跳过，未签名 Release APK 已生成。两段实际 Gradle 堆为 3 GiB，重型步骤峰值约 9.05 GiB。 [036 托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46498322719/attempts/1) · 原件为 `campus://artifacts/train-cis-036/`。

#173 的 PR 托管首轮一条课程归档用例在 Room 读探针达到原 5 秒限时，同头推送首轮三项均过。#187 的推送首轮有六条回跳与擦除界面等待断言失败，同头 PR 托管首轮通过。保留两条异常首轮，按对应提交和触发事件记录。 [#173 PR 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46490858261/attempts/1) · [#173 推送首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46490854140/attempts/1) · [#187 推送首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46491842063/attempts/1) · [#187 PR 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46491853695/attempts/1)

036 的托管首轮三项通过。Android #173 合为 `b8e9a8b020c38188fe3399ed8c1c7af47440530a`，#227 合为 `bc3fbcbca874cf72f36db43b5804244e761f8e36`。实际双父、两棵源码树与候选一致，逐笔同步开发机。阶段 25 复验正常问答。 [036 托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46498322719/attempts/1)

## 阶段 25 实际双仓联调

Android `bc3fbcbc` 首次标准全量退出 0。2,670 项中实跑 1,363、缓存 1,307，零失败、零跳过。课程问答正常宿主实跑 2/2，AI 核心实跑 26/26，C19 合成 HTTPS 实跑 1/1。8 张问答图无差异。预览批准前零传输、原件批准前零正文、档案隔离和原文／模型补充标记已按本轮或同产品树原件分别核对。两仓契约内外层均退出 0，91 份文件一致。实际 Android 托管首轮成功，Cloud 沿用同头严格现场与实库回执。 [阶段 25 报告](https://github.com/yellowpeachxgp/day-in-school/pull/229) · [实际 Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46501725941/attempts/1)

## 列车 037 候选现场

Android 候选 `3b7794e5cd1b69090d3b2c57110d9d9a98b3037b` 首次标准全量用时 1,958 秒，退出 0。2,753 项中实跑 2,526、缓存 227，零失败、零跳过。C19 合成 HTTPS 1/1，迁移 32/32。两种 Lint、Debug 与未签名 Release APK 均过。两段单 worker，现场执行仍处于 10 GiB 槽位限制内。Cloud 候选 `32e4c2b1` 使用已归档的严格全量复验与同源码树的托管首轮，原现场首轮单列。双方候选 91 份契约逐字一致。Android 托管跨仓作业曾读取旧 Cloud `045f778a`，比对仅差 `cloud-v1.yaml`，按 AUTO-024 保留原始失败。 [Android 托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46509663671/attempts/1) · [Cloud 托管首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46486397982/attempts/1)

## 列车 037 实际合入及终验冻结

Cloud #48 合为 `f74fdbaeff7720de6c7648820b64f38942a9d630`。Android #208 合为 `f2cc8fb23e095ead5263132345bcf26237d1b80d`，#187 合为 `1222214faea55aaf8582c9525f318f03107debbb`，#228 合为 `1caffe1ff576a68f0f76fb118e4dc7931eed75d2`。四笔的实际双父和源码树与候选一致，GitHub 与开发机镜像逐笔同步。Android 候选托管首轮的全模块作业和架构护栏通过，唯一跨仓失配来自旧 Cloud 权威文件。成对合入按 AUTO-024 执行。第二轮只补跑原差异作业，实际检出新 Cloud 主线，91 份契约一致，内层校验通过。Cloud 实际冻结提交托管首轮通过。 [候选跨仓补验](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46509663671/attempts/2) · [Cloud 冻结托管首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46514550871/attempts/1)

## 冻结首验已取得的回执

R0-3 的 Cloud 正式严格首轮为 447 项测试、10 项契约检查全过。PostgreSQL 0004–0011 八段实库通过，残留零。两仓实际冻结提交的托管首轮均通过。 [Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46514737254/attempts/1) · [Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46514550871/attempts/1)

R0-6 两仓全史原始退出均为 1。按同口径比对阶段 19，Android 净增 76 次，68 次为三个匿名路径的七个合成夹具对象，8 次为六个 PNG 的可解码 IDAT 压缩字节范围。30 个文档路径／对象和 292 条提交说明的定向关联无新增命中。Cloud 净增 1 次，为进程内自动化测试的固定合成请求。四组获准单列的 26 次、以前闭环的误报和提交与旧 BYOK 来源待核分别列账。 双人最终判定以冻结验收文件为准。 [Android 文本证据](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-6/android-code-text/source-provenance.json) · [PNG 证据](campus://artifacts/cis-r06-final-png-review.kg4kL8/) · [Cloud 合成证据](campus://artifacts/cis-r06-final-cloud-delta-review.nXr8r7/)

## 首轮双人终验与夹具修复

首验在冻结对上完成 Android 冷全量，2,753 项零失败、零跳过，双 APK 和 C19 设置页均实跑。AC-35 的 APK A/B 和 OCI A/B 各自二进制摘要一致。OCI 第二发行者生命周期首轮因非 root 测试容器读夹具失败，同镜像的权限诊断通过，首轮不通过记录保留。首验记录两仓各一组旧拓扑待核。第二人逐对象复核两处，确认是 T4 本地合成负例在 Android #203 和 Cloud #47 后继文档中的重复。原负例的输入与拦截结果逐字保留，四组 26 次的用户批准范围按原记录单列。第二人独立重跑七项，完成全部 35 项及 I43 28 项逐项核对，结论同为不通过，唯一阻断为 AC-35。 [T4 精确上下文证据](campus://artifacts/cis-r06-final-t4-context.4h119zd_/) [首验报告原件](campus://artifacts/cis-final-s-first.5o3x1pfi3z/reports/7fb1c4348dd0874dbcb597f63362f370c76367a7/) · [AC-35 原件](campus://artifacts/cis-final-s-first.5o3x1pfi3z/ac35/)

Cloud #55 只改两份验收测试文件。作者及独立严格现场均为 448＋10 项零失败、零跳过，PG 八段与清理均通过。非 root 镜像只读测试输入实际预读五件并完成十五步。同镜像的权限反例在生命周期前失败。作者曾将耐久快照卷一并设为只读，首轮退出 1，标准错误未找到。成功驱动沿用原运行时数据卷。Epicurus、Carson 独立审阅精确头，正常 PR 托管首轮已通过。 [Cloud #55](https://github.com/yellowpeachxgp/cloud-in-school/pull/55) · [托管首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46529056120/attempts/1)

## 冻结前的阶段 S 补齐记录

| 能力 | 当前事项 |
|---|---|
| C05 变更历史与 C06 全局搜索 | #179 已实际合入，实践课撤销与待排恢复具备事务一致性与归属校验，支持资料正文定位和只读跳转。阶段 19 已复验，证据按上节所列范围留档。旧头退出 143 和继承来源作业的首败及同头复跑均保留 |
| C09 通知收件箱 | #180 新头 `ab6855c5` 已解决四处 App 和设置冲突，标准 Android 和扫描首过，App 26/26、收件箱 14/14、确认 12/12，七张图一致。托管 PR 首轮通过，推送首轮 25/26，唯一失败在启动夹具的合成暂停点之前，修复后新头 `7187a2dd` 的两路托管首轮及两位独审、独立 App 26/26 均过，已合为 `b4c3e620`，阶段 24 核实际主线 |
| C10 BYOK 与 C27 隐私 | #182 和 #194 已合入。阶段 14 对 C10 与 C27 的 BYOK 分项通过合成联调，C27 的收件箱普通入口读侧隔离已随 #180 合入，阶段 24 核该入口和按档擦除 |
| C11 毕业进度 | #209 的正常入口已合入，阶段 18 的实际主线五模块无缓存 342 项、两档合成库和 20 张毕业及成绩图已独立核对。029 的整仓与专项继续运行了该入口回归 |
| C12 选课沙盘 | #212 新头 `6786f599` 已合入实际 `4d673bf3` 至候选，唯一冲突是 MainActivity 的导入行，搜索、毕业、办事和沙盘入口均保留。标准 Android 和 secrets 首过，Sparse 基准冷态 373.480 ms。前置 155 项无缓存及 11 图保留，Epicurus 独审通过，Ptolemy 的标准场和沙盘 20 项通过，同头托管首轮通过，已合为 `1b1a6929`，阶段 23 联调 |
| C13 资料问答 | Mill 遭遇代理服务限额后由 Feynman 接续。#173 新头 `bfd54629` 保留五处入口归并与 PDF 全页确认回归，已双审通过。现场两轮复用 Gradle 进程的 Lint 失败均保留，单次进程第三轮 273 秒通过。Secrets 扫描 1805 项零发现，GitHub 与开发机头一致。同头托管首轮已过，新公开 `d73482e5` 完成五处共用入口归并及两位独立增量审阅。作者首次标准门禁 621 秒通过，问答 71 项、收件箱 17 项、C19 1 项通过。独立现场 2670 项零失败、零跳过。已合为 `b8e9a8b0`，阶段 25 核实际入口 |
| C14 群组 | #217 已合为 `3246da21`。组队与宿舍的发码、限次、同校加入、名单和退出保留。旧缓存去除非本档身份字段，独立 63 项及两个托管首轮均过，阶段 22 已核实际主线 |
| C15 共同空闲 | 云端 #51 和 Android 契约 #220 已成对合入。现有正常入口接共享、投票、撤回及个人时间流。调课事件投影保留原会期，双审及配对字节校验已过。正常页面提示 #226 已开，两档案实跑、独审、独立现场和两路托管首轮齐全，已合为 `a95e9ffe` |
| C17 设施雷达 | #216 已合为 `5646402f`。拒绝续排时按档案和轮次转入唯一 WorkManager 任务，独立定向 43/43、11 张图、两托管首轮通过。实体机提醒抵达时刻和功耗由用户验证 |
| C19 内容数据包 | #221 已合为 `14af8ea7`，Room v15。独立实际 Settings 合成 HTTPS 安装通过，未信版本零下载，数据库 287/287 核 14→15、目标档擦除后零行。正式目录公钥由部署配置提供。模拟贡献 #213 的 PR 三项首过。阶段 22 按合成输入配置实跑正常设置页 |
| C20 办事导航 | #178 已合入 027，实际主线阶段 17 确认分支、个人清单、地图、提醒、失效与新旧备份互读，无缓存专项 129 项和四图匹配 |
| C22 插件 | 三端正式契约、Cloud 镜像及第二发布者生命周期已合入。AC-33 Android #214 已接普通入口导入签名包，`d396259a` 修复了切档时主动关闭阻塞读取、拒绝同版本异内容和按签名摘要确认，最新头 `61cf0aa4` 已过两位独审和独立现场，合为 `6cebfb95`。托管首轮因依赖返回 HTTP 429 失败，同头第二轮通过，两轮均留档。AC-43 Cloud #50 独立从空目录实跑八命令及严格 Cloud 442 项通过，托管旧用例首败和同头第二轮均留存。最终成对提交须重做实物和全部步骤 |
| C25 架构 | #181 已合并，stage-9 复验与 stage-10 已通过开发机和交叉复核 |
| C26 既有功能 | 四款小组件和 Cloud #42 已进入主线。Cloud #48、Android #208 和客户端 #187 均完成独审及现场。#187 的回跳与擦除 9 项在同头开发机和 PR 托管实跑通过，推送首轮的六条界面等待失败单列。已随 037 合入，冻结终验继续核实际预约链 |
| R0 / C28 | 冷构建、逐版迁移、历史扫描、运行路由与契约证据 |

#180 托管推送首轮在 `InboxShareColdStartTest.kt:497` 等待 `configuredAccessChanges` 关闭时超时，原始日志和 JUnit 已归档。同头 PR 的跨仓作业另见旧 Android 副本与最新 Cloud 契约哈希差异。实际双仓主线的契约一致性由 025 合后独立验证。 [#180 托管推送首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46279681379/attempts/1) · [#180 PR 托管首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46279675891/attempts/1)

#179 合并现行主线后相对 `9a9b55e4` 没有数据包变更。推送工作流首次对继承的办事来源取链接失败，日志已归档。失败作业同 SHA 第二次通过。 [来源首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46289685981/attempts/1) · [来源第二轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46289685981/attempts/2)

两仓契约源头为 Cloud。Android 使用同步副本。校团委名录列出计算机服务社，校方公告确认其公开开展电脑义务维修。项目公开说明提供 QQ 群入口。用户批准采用明确标注的模拟示例做 AC-34，仍须按两端加载、渲染、`open_url`、权限升级确认、回滚、卸载留完整证据。 [校团委名录](https://youth.haut.edu.cn/info/1038/13154.htm) · [校方活动公告](https://dxq.haut.edu.cn/info/1022/2433.htm) · [项目公开说明](https://github.com/yellowpeachxgp/day-in-school)

## 决策与用户待办

- 用户已批准 AC-02 以 SDK、Android 解析器与正式契约入口对共享夹具的判定和错误码一致为准，并批准 AC-34 采用模拟示例。正式终验按批准口径实跑。标准 JSON Schema 单独运行的六项词法与宿主上下文差异保留原始对照。 [决策记录](DECISIONS.md)
- 用户于 11 月 30 日 02:21 批准用明确标注的模拟外部贡献 PR 验收 W5-07。核查当时的 172 条 PR，外部作者和来自 fork 的 PR 均为零。虚构学校的样例始终为待核验。草稿 #213 的开发机校验和真实 PR 流水线三作业均首过，IANA 链接返回 200，差异和来源两份上传产物已核对。Android 的推送和 PR 检查均首过，数据流水线的首次推送有两项基线计算退出 1，原件已保留。草稿验毕已关闭，样例分支保有全部证据。 [模拟草稿 #213](https://github.com/yellowpeachxgp/day-in-school/pull/213) · [实际 PR 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46295694091/attempts/1) · [推送首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46295648105/attempts/1) · [IANA 示例域说明](https://www.iana.org/help/example-domains)
- 用户依次确认 R0-6 的四组历史标识均已停用，批准将共 26 次已知命中单列。最先三组 24 次随 #200、#206 入主线，最后两处书目查询旧注释的停用及单列决定已独立复核。保留原始扫描与 Git 历史，冻结后完整复扫。 [任务板与决策 #206](https://github.com/yellowpeachxgp/day-in-school/pull/206) · [补录决定 #210](https://github.com/yellowpeachxgp/day-in-school/pull/210)
- 当前文件脱敏两仓已随 027 合入。Android 3 文件 9 处，包含两处旧书目查询注释占位。Cloud 5 文档 12 处。两仓新头对脱敏目标的精确命中为零。Cloud 作者门禁保留权限掩码误用于迁移工作树的首败和已知用例波动的次败，第三轮 442 项与实库迁移通过。两仓独立审阅、现场复验、同头托管首轮均通过。 [Android 脱敏 #203](https://github.com/yellowpeachxgp/day-in-school/pull/203) · [Cloud 脱敏 #47](https://github.com/yellowpeachxgp/cloud-in-school/pull/47)
- 第二位代理独立确认旧书目查询注释描述 DNS 和地址族回退，当前配置及可执行代码无字面量引用。用户在 01:33 确认标识已停用并批准两处单列。 [Android 脱敏 #203](https://github.com/yellowpeachxgp/day-in-school/pull/203)
- 图书馆公开指南证实馆藏书目检索服务，无法据此确认两条旧注释中标识的历史用途或停用情况。 [图书馆 CADAL 指南](https://lib.haut.edu.cn/info/1149/9085.htm) · [馆方统一身份认证说明](https://lib.haut.edu.cn/info/1504/9915.htm)
- 自主决策记录见 [DECISIONS.md](DECISIONS.md)。其中 PROC-001 记录历史 CT-01 至 CT-05 的审阅人数偏差。
- 保留 [issue 回复草稿](issue-replies.md) 待确认，核对首批公开数据包草稿和 OCR、天气数据源许可。
- 设备专属测试、第二所学校及正式发布由用户按总体规划 §16 决定。

## 交接给 neon

见 [neon 交接清单](NEON_HANDOFF.md) 的画面入口、状态接口、PreviewFixtures 与截图基线索引。开发机脚本和资源状态详见 [DEVBOX.md](DEVBOX.md)。阶段 N 的开工条件为双人终验全部通过且用户签收。
