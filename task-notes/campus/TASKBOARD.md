# 阶段 S 任务板（TASKBOARD）

> 本文件是阶段 S 进度的唯一来源。每次派发、交回、阻塞、PR 创建、合并都必须立即更新，并经 PR 合入。
> 当前快照：2026-11-29 17:16（Asia/Shanghai）。Android main 为 `82a6453059a321376b076b15382366a1868ae5ae`，Cloud main 为 `a95e65138b7ebf663dae330f57a7e63e60d860d5`。#181、#186 已分别完成列车合入，§14 终验尚未启动。

## 10 槽位状态

| 槽位 | 子代理 | 当前任务 | 分支或 PR | 开始时间 | 状态 | 阻塞项 |
|---|---|---|---|---|---|---|
| 1 | Kuhn | W0-11 预约授权、身份隔离和恢复 | PR#187 | 2026-11-29 | 返修中 | 首审阻断需在同一 PR 关闭 |
| 2 | Mill | 资料问答预览绑定、原件确认与图像限制 | PR#173 | 2026-11-29 | 返修中 | 等 #182 先合入 |
| 3 | Zeno | 已有 Moments 路由纳入权威 OpenAPI | 两仓契约 | 2026-11-29 | 进行中 | 双审，同步 Android 副本 |
| 4 | Descartes | 四款小组件的 RemoteViews 截图 | R0-7 | 2026-11-29 | 进行中 | 开发机重录与比对 |
| 5 | Hubble | PostgreSQL 0005–0011 真实回滚和复跑 | 云端 PR#40 | 2026-11-29 | 返修中 | 有界清理和失败收据复审 |
| 6 | Socrates | R0-2 发布旧库与回滚保真 | PR#190 | 2026-11-29 | 返修中 | v0.14.0 v6 变体和完整链回滚复审 |
| 7 | — | #182 独立复验 | PR#182 | 2026-11-29 | 排队 | 双审通过，准备列车 |
| 8 | — | 收件箱、搜索和办事导航整仓门禁和独立复审 | PR#180/#179/#178 | 2026-11-29 | 排队 | #186 已合入 |
| 9 | 集成列车 | #186 已合入，准备 #182 和独立证据 | train/cis-020 | 2026-11-29 | 已完成 | Compose Lint 首轮崩溃已记载，串行现场及列车托管通过 |
| 10 | — | stage-9 复验与 stage-10 联调 | PR#188 | 2026-11-29 | 排队 | stage-9 原始阻断已独立复核，等新 main 复验 |

## 阶段 S 卡片总表

| 卡 | 内容 | 仓库 | 依赖 | 编号分配 | 能力 | 状态 | 子代理 | 分支 | PR | 结果 SHA | 合并 SHA | 阻断项 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| INF-00 | 开发机就绪：Android SDK、`cis-gate` / `cis-gradle` 脚本、裸库、缓存、内存守护、构建槽 | 两仓 `tools/devbox/` | — | — | C25 | 已合并 | s1b-inf00fix | feat/cis-inf-00-devbox-clean | Android PR#53；cloud PR#6 | Android 4dccda9；cloud 8493b2f | Android f18915f；cloud d4fb93c | stage-1 联调验收 PR#59 已合并（`d68ddca`） |
| INF-01 | 治理：计划入库、两仓 `AGENTS.md`、任务板 / 决策记录 / DEVBOX、敏感信息扫描、基线记录（原 W0-01） | 两仓 | — | — | C25 | 已合并 | s2b-inf01fin | feat/cis-inf-01-governance-clean2 | Android PR#57；cloud PR#7 | Android 50201c8c；cloud d38c59e | Android 04d4424；cloud 5480f0d | — |
| INF-02 | 契约收敛：统一两份 `contracts/`、同步脚本、两仓 CI 一致性检查（D15）；扩充插件契约事实源基础设施（I43 §4 阶段0） | 两仓 | INF-01 | — | C28 C22 | 已合并 | s-inf02 | feat/cis-inf-02-contract-convergence | Android PR#68；cloud PR#9 | — | Android 7503ce0；cloud 0ba12fc | — |
| R01 | FTS4 ICU 中文分词在 API 31–36 的可用性；不可用时的二元切分方案 | — | INF-00 | — | — | 已合并 | s8d-w008prep | docs/cis-r01-fts-research | PR#60 | — | b3f15cf | — |
| R02 | 端侧 OCR 选型：不依赖 GMS、许可证、包体、中文准确率 | — | — | — | — | 已合并 | s6-r02 | docs/cis-r02-ocr-research | PR#54 | — | 02e5c48 | — |
| R03 | 天气数据源：免 Key 或 BYOK、许可证、配额、署名要求 | — | — | — | — | 已合并 | s7-r03 | docs/cis-r03-weather-research | PR#52 | — | 8c5d554 | — |
| R04 | 求解器方案与基准（50 个候选教学班 < 2 秒） | — | — | — | — | 已合并 | s5-r04 | docs/cis-r04-solver-research | PR#55 | — | 5a810e7 | — |
| R05 | 巨型文件拆分映射：`CampusRepository` 方法 → 8 个 Repository；各 Screen 的拆分清单 | — | — | — | — | 已合并 | s3-r05 | docs/cis-r05-repo-map | PR#49 | — | 9e90a49 | — |
| R06 | Room v10 现状、迁移链和擦除链路清单（`ProfileDataWiper` 注册点） | — | — | — | — | 已合并 | s4-r06 | docs/cis-r06-room-wipe | PR#50 | — | a44017b | — |
| W0-02 | #24 实况进度条 | Android | INF-00 | — | C01 | 已合并 | s6b-w002finish | feat/cis-w0-02-live-progress | PR#65 | — | 0e83b78 | — |
| W0-03 | #12 学期上下文与提示条 | Android | W0-05 | — | C02 | 已合并 | — | — | PR#177 | — | f99191fb | — |
| W0-04 | #22 / #8 / #15 节次与作息方案、实践课多日排课 | Android | W0-05 | Room v11 | C03 | 已合并 | m-w004 等 | feat/cis-w0-04-schedule-schemes | PR#130 | — | eed7eeac | — |
| W0-05 | 拆分 `CampusRepository`；AUTO-019 分批 | Android | INF-00、R05 | — | C25 | 全部切片已合并 | — | feat/cis-w0-05-final-compression | 收官 PR#181 | 2e3143a6 | 33fae5e1（收官；前切片见 PR#69/#82/#93/#100/#106/#112/#117/#119/#121/#126/#127） | 两独立审阅、现场 android-full 与列车托管通过。stage-9 原首轮阻断见 PR#188 |
| W0-06a/b/c/d | 拆分 Grades/Map/Settings/Today·Timetable 为 Route·State·UI | Android | W0-07、R05 | — | C25 | 已合并 | m-w006ttfix5 | feat/cis-w0-06d | PR#89/#94/#92/#104 | — | 6f26b71c / 56a80cfc / f3d857f8 / 1a192962 | — |
| W0-07 | 测试与架构护栏：Roborazzi、依赖方向检查、文件行数门禁 | Android | INF-00 | — | C25 | 已合并：a b754cc4（PR#61）；b 338e5c3（PR#81）；c ba548cb+b1b81b2（PR#76/#79，cloud b3126b8） | s1-w007 等 | feat/cis-w0-07-guardrails 等 | PR#61/#76/#79/#81 | — | 见左 | — |
| W0-08 | 云端 `app.mjs` 拆成路由表，与 OpenAPI 双向比对 | 云端 | INF-00 | — | C28 | 已合并 | s2-w008 | feat/cis-w0-08-router-split | cloud PR#8 | — | cloud dc990d6 | — |
| W0-09 | 已修复 issue 的回复草稿（D13，`high`） | — | — | — | — | 已合并 | s8-w009 | docs/cis-w0-09-issue-replies | PR#47 | — | 062d17d | D13：仅草稿，待用户确认 |
| W0-10 | 已修复 issue 的回归测试补齐（#5 #6 #7 #10 #13 #14 #16 #17 #19） | Android | W0-07 | — | C26 | 已合并：切片1-4（PR#88/#97/#101/#107） | s-w010 等 | test/cis-w0-10-* | — | — | 见各 PR | — |
| W0-11 | 预约窗口语义与三阶段持久调度接线 | Android | — | — | C26 | a 切片已合并，接线归并后首审阻断 | Kuhn | feat/cis-w0-11-remainder | PR#70（a）/PR#187 | 5782abb4 | d3432d8（a） | 真实校方写授权、身份隔离、稳定通知与恢复 |
| W1-00 | 统一实体引用类型（shared kernel refs 微卡） | Android | INF-00 | — | C04 C05 | 已合并 | s2c-w102a | feat/cis-w1-00-kernel-refs | PR#62 | — | e46f02e | — |
| W1-01 | `:core:events` 与 outbox 协议 | Android | INF-00 | — | C05 | 已合并：a e27732c（PR#64）；b（PR#85） | m-w101bfix 等 | feat/cis-w1-01b-domain-events | PR#64/#85 | — | 942fd3bc（b） | — |
| W1-02a | `:core:timeline` 核心（纯 JVM，含 ICS 导出） | Android | INF-00 | — | C04 | 已合并 | s-w102a | feat/cis-w1-02a-timeline | PR#71 | — | 18925c0 | — |
| W1-02b | Timeline 首批 Source：课程、考试、实践课、个人日程 | Android | W1-02a、W0-04 | — | C04 | 已合并 | m-w102b | feat/cis-w1-02b-timeline-sources | PR#136 | — | e8cacae6 | — |
| W1-03 | `:core:vault`：journal、FTS、outbox 落库、`personal_events`、`blob_store` | Android | W1-01、W0-05、R01、R06 | Room v12 | C05 C06 C27 | 已合并（核心）；骨架见 W1-03b | m-w103c 等 | feat/cis-w1-03-vault | PR#133 | — | a1144164 | AUTO-035 切分 |
| W1-03b | 全局搜索与历史抽屉骨架 | Android | W1-03 | — | C05 C06 | 候选可复验，待整仓门禁 | — | feat/cis-w1-03b-vault-ui | PR#179 | 335b5d7d（开发机） | — | 跨 500 条搜索回归和 14 张截图通过，#186 后复跑整仓 |
| W1-04 | 备份与恢复 `dis-backup/v1` | Android | W1-03 | — | C07 C27 | 已合并 | m-w104 等 | feat/cis-w1-04-backup | PR#144 | — | 7cae54f2 | — |
| W1-05 | Today、Timetable、小组件改为读取 Timeline（截图不变） | Android | W1-02b、W0-06a | — | C04 C26 | 已合并 | m-w105ttrev | feat/cis-w1-05b-timetable-timeline | PR#151/#157/#164 | — | 188f7384 / 31502629 / 61b29b61 | — |
| W1-07 | `:core:campus-graph`：统一楼宇、教室、设施、入口、流程实体，迁入现有目录数据 | Android | W0-05 | — | C17 C20 C23 | 已合并 | m-w107b 等 | feat/cis-w1-07-campus-graph | PR#135 | — | 56fd280f | — |
| W2-01 | `:core:automation` 引擎核心（规则、SPI、去重、试运行、运行记录模型） | Android | W1-01、W1-02a | — | C08 | 已合并 | m-w201 等 | feat/cis-w2-01-automation-core | PR#105 | — | b39940eb | Devin 2 项 lease/确认语义留 W2-02 硬验收 |
| W2-02 | 内置触发器、条件与动作，Android 调度与 outbox 消费 | Android | W2-01、W1-03 | Room v13 | C08 | 已合并 | m-w202 等 | feat/cis-w2-02-automation-runtime | PR#145 | — | ccc3ecac | — |
| W2-03 | 4 个规则模板与 `WeatherProvider` SPI | Android | W2-02、R03 | — | C08 | 已合并 | m-w203 等 | feat/cis-w2-03-rule-templates | PR#148 | — | 2dc95f7d | MET ToS 复核属用户待办 |
| W2-04 | `:core:textextract`：端侧 OCR 与 PDF 文本抽取 | Android | R02、INF-00 | — | C09 | 已合并 | s7-w204 等 | feat/cis-w2-04-textextract | PR#78 | — | cddfb54 | — |
| W2-05 | `:core:inbox`：分享入口、相对日期、规则解析器、指纹去重、改课预览与应用 | Android | W1-02b、W1-03、W2-04 | Room v14 | C09 | 切片一已合并，切片二首审阻断并返修 | — | feat/cis-w2-05b-inbox-ui | PR#155/#180 | — | 438fa000（切片一） | 确认与写入一致、幂等、相对日期、身份世代、原件回看 |
| W2-06 | `:core:ai` BYOK 通道（§6.8） | Android | W1-04 | — | C10 C27 | 切片一已合并，切片二已双审通过，待独立复验和列车 | — | feat/cis-w2-06b-byok-ui | PR#150/#182 | 13a3bf9c | ccda0234（切片一） | 密钥清零、预览消费与两张截图已在开发机验证 |
| W2-07 | 收件箱的 AI 解析器（可选路径，需预览和单次同意） | Android | W2-05、W2-06 | — | C09 C10 | 已合并 | m-w207 | feat/cis-w2-07-ai-parser | PR#176 | be2a4495（quick/android/secrets） | e8c96e92 | — |
| W3-01 | 培养方案导入、`DegreeAuditor`、人工认定、依据追踪 | Android | W0-05 | Room v15（过渡 AUTO-042） | C11 | 已合并 | m-w301fix3 | feat/cis-w3-01-degree-audit | PR#153 | — | 80ba1503 | — |
| W3-02 | `:core:solver` 与 `TravelTimeMatrix`、无解解释 | Android | R04、W1-02a | — | C12 | 已合并 | w302-solver 等 | feat/cis-w3-02-solver | PR#87 | — | 240eb54 | — |
| W3-03 | 选课沙盘：求解器 ↔ 选课草稿 ↔ 培养方案 | Android | W3-01、W3-02 | — | C12 | 已合并 | — | — | PR#169 | — | 7fafa2df | — |
| W3-04 | `:core:knowledge`：资料归档、关联课程与教学周、全文搜索、作业截止 | Android | W1-03、W2-04、W1-02b | Room v16（过渡 AUTO-041） | C13 | 已合并 | m-w304 等 | feat/cis-w3-04-knowledge | PR#142 | — | 6658d50c | — |
| W3-05 | 复习排程（求解器复用） | Android | W3-02、W3-04 | — | C13 | 已合并 | m-w305 等 | feat/cis-w3-05-review-scheduler | PR#149 | — | 0282a63e | — |
| W3-06 | 课程资料问答（BYOK，答案附出处） | Android | W3-04、W2-06 | — | C13 C10 | 出处判定已复审，当前入口与同意流程返修 | — | feat/cis-w3-06-knowledge-qa | PR#173 | 4237b316 | — | 五张截图通过。补预览标识、确认入口、图像上限，依赖 #182 |
| CT-01 | 群组、邀请、成员 | 两仓 contracts | INF-02 | — | C14 C28 | 已合并 | ct01-contract 等 | feat/cis-ct-01-group-contract | cloud PR#12；Android PR#95 | — | cloud 9ba3a2f；Android 43d58a6 | 11 端点已随 W4-01 翻 active |
| CT-02 | 忙闲块与投票 | 两仓 contracts | CT-01 | — | C15 C28 | 已合并 | m-ct02 等 | feat/cis-ct-02-availability-contract | cloud PR#14；Android PR#99 | — | cloud a0d9cd4；Android 2b951004 | 忙闲和投票实现已随 W4-02 合入，补充投票列表见 W4-07。 |
| CT-03 | 账本、值日、报修 | 两仓 contracts | CT-01 | — | C16 C28 | 已合并 | m-ct03b 等 | feat/cis-ct-03-dorm-contract | cloud PR#16；Android PR#108 | — | cloud 6808fba；Android 95e6650f | 对应运行时实现见 W4-03。 |
| CT-04 | 地点状态 | 两仓 contracts | INF-02 | — | C17 C28 | 已合并 | m-ct04b 等 | feat/cis-ct-04-place-status-contract | cloud PR#20；Android PR#115 | — | cloud 53990f9；Android a7a6eaa1 | 9 端点已随 W4-04 翻 active |
| CT-05 | 论坛与私信保留端点（501） | 两仓 contracts | INF-02 | — | C18 C28 | 已合并 | m-ct05 等 | feat/cis-ct-05-ugc-reserved-contract | cloud PR#22；Android PR#120 | — | cloud fa320ac；Android 55293ada | 12 端点 reserved |
| CT-06 | 内容包 | 两仓 contracts | INF-02 | — | C19 C28 | 已合并 | m-ct06c 等 | feat/cis-ct-06-content-pack-contract | cloud PR#27；Android PR#134 | — | cloud 7102e2d；Android 1d1eadf1 | 对应运行时实现与 Android 契约同步见 W5-02。 |
| CT-07 | E2EE 同步块 | 两仓 contracts | INF-02 | — | C07 C28 | 已合并 | m-ct07 等 | feat/cis-ct-07-e2ee-sync-contract | cloud PR#28；Android PR#138 | — | cloud a23357c；Android 530d73d7 | 7 端点已随 W4-11 翻 active |
| W4-01 | `packages/community` | 云端 | CT-01、W0-08 | SQL 0005 | C14 | 已合并 | m-w401 等 | feat/cis-w4-01-community | cloud PR#15；Android PR#116 | — | cloud 8ce6ae1；Android 3cf03876 | — |
| W4-02 | `packages/availability` | 云端 | CT-02、W4-01 | SQL 0006 | C15 | 已合并 | m-w402c 等 | feat/cis-w4-02-availability | cloud PR#25；Android PR#129 | — | cloud 89dea7b；Android c1a51169 | — |
| W4-03 | `packages/ledger`（只记账） | 云端 | CT-03、W4-01 | SQL 0007 | C16 | 已合并 | m-w403c 等 | feat/cis-w4-03-ledger | cloud PR#26；Android PR#132 | — | cloud 4d8da4d；Android 4937fcbf | — |
| W4-04 | `packages/place-status` | 云端 | CT-04、W0-08 | SQL 0008 | C17 | 已合并 | m-w404b 等 | feat/cis-w4-04-place-status | cloud PR#23；Android PR#123 | — | cloud e7a9477；Android 51a389e5 | — |
| W4-05 | Android `:core:community` 客户端、本地缓存、注册擦除链路 | Android | CT-04、W0-05 | Room v17（暂缓 AUTO-037） | C14 C27 | 已合并 | m-w405b 等 | feat/cis-w4-05-community-client | PR#137 | — | c00243fb | — |
| W4-06 | 论坛与私信接口预留：云端 501、Android `DisabledForumPort` | 两仓 | CT-05、W0-08、W4-05 | — | C18 | 已合并 | m-w406 等 | feat/cis-w4-06-forum-reservation | cloud PR#34；Android PR#158 | — | cloud c78f55a；Android 6386fb8e | — |
| W4-07 | 组队找时间（#33） | Android | W4-05、W1-02b | — | C15 | 已合并 | m-ct-polls | feat/cis-ct-polls | Android PR#160/#162/#166/#172；云端 PR#35/#38 | — | Android ce57686e；云端 81258e4 | — |
| W4-08 | 宿舍协作（#37） | Android | W4-05、W4-09 | — | C16 | 已合并 | — | — | PR#165 | — | 4e3452c2 | — |
| W4-09 | `:core:ledger` 纯 JVM 分摊算法（与云端语义一致） | Android | INF-00 | — | C16 | 已合并 | s3-w409 | feat/cis-w4-09-ledger | PR#63 | — | 8aadb4d | — |
| W4-10 | 设施雷达与状态上报（#39） | Android | W4-05、W1-07 | — | C17 | 已合并 | — | — | PR#167 | — | 6b4df6aa | — |
| W4-11 | `packages/sync` E2EE 块存储 | 云端 | CT-07、W0-08 | SQL 0010 | C07 | 已合并 | m-w411 等 | feat/cis-w4-11-sync | cloud PR#32；Android PR#147 | — | cloud 2a3f938；Android 9c9d4ddb | — |
| W4-12 | Android 跨设备同步客户端 | Android | W1-04、W4-11 | — | C07 | 已合并 | m-w412 等 | feat/cis-w4-12-sync-client | PR#152 | — | 478dbe87 | — |
| W5-01 | `dis-datapack/v1` Schema、加载器、签名 | 两仓 | W1-07、INF-02 | Room v18（过渡 AUTO-040） | C19 | 已合并 | m-w501 等 | feat/cis-w5-01-datapack | cloud PR#29；Android PR#140 | — | cloud 44b14e6；Android b896a5ff | — |
| W5-02 | `packages/content-catalog` | 云端 | CT-06、W5-01 | SQL 0009 | C19 | 已合并 | m-w502 等 | feat/cis-w5-02-content-catalog | cloud PR#33；Android PR#156 | — | cloud ff0e72d；Android 735483ea | — |
| W5-03 | `:core:guide` FlowRunner | Android | W5-01、W1-02b | — | C20 C21 | 已合并 | m-w503fix | feat/cis-w5-03-guide-flowrunner | PR#159 | — | 0a6eae9c | — |
| W5-04 | 办事流程导航（#38） | Android | W5-03 | — | C20 | 返修候选定向验证通过，等待整仓门禁 | — | feat/cis-w5-04-procedure-guide | PR#178 | 308c4225（临时测试头） | — | C20 五模块 quick 与四张截图通过，#186 已合入，归并后复跑整仓 |
| W5-05 | 考证、竞赛与奖助中心（#41） | Android | W5-03、W3-01 | — | C21 | 已合并 | — | — | PR#170 | — | 84c9bbee | — |
| W5-06 | 首批数据包草稿：10 个高频事项、机会目录、设施目录（只用公开来源，一律 `UNVERIFIED`，D1） | 数据 | W5-01 | — | C19 | 已合并 | — | — | PR#163 | — | a6da7cbe | 公开源草稿为 UNVERIFIED，待人工核对 |
| W5-07 | 贡献流水线：Schema 校验、链接检查、差异渲染 | 两仓 | W5-01 | — | C19 | 已合并 | — | — | PR#175 | — | a90d83fc | — |
| W6-HOTFIX | 插件安全热修：S1 升级权限确认、S2 回滚收权、S3 Android 手填入口隐藏或禁用、S5 公钥放行使参考插件恢复加载（I43） | 两仓 | INF-01 | 无迁移 | C22 | 已合并 | s-w6hotfix | feat/cis-w6-hotfix-plugin-safety | Android PR#77；cloud PR#10 | — | Android 4fc3207；cloud cddd2e5 | — |
| W6-00 | 插件规范收敛：统一运行时 snake_case `dis-extension/v2`、6 个槽位、host API 矩阵、共享夹具、示例可加载与诚实文档 | 两仓 | INF-02 | — | C22 C28 | 运行时切片已合并，契约补卡双审后返修 | m-w600b 等 | feat/cis-w6-00-plugin-spec | 云端 PR#13/#39；Android PR#98/#184 | 云端 82d09f73；Android 4a2ba369 | cloud ada9806；Android 63cc901f | AC-01/03 与正式入口共享夹具通过复核。AC-02 独立 Schema 六例偏差待决，实际 HTTP 入口返修待双审 |
| W6-01a | 插件安全底座 | 两仓 | W6-00、W0-08、W0-06c | SQL 0011；Room v19 预留 | C22 | 已合并 | m-w601a 等 | feat/cis-w6-01a-plugin-security | cloud PR#19；Android PR#114 | — | cloud 925c0df；Android 490e85de | 双独立审阅通过 |
| W6-01b | 插件开发者工具：keygen / pack / simulate / doctor、三种 init 模板与从零到上架指南 | 两仓 | W6-00 | — | C22 | 已合并 | m-w601b 等 | feat/cis-w6-01b-plugin-tools | cloud PR#18；Android PR#111 | — | cloud e8d6e5f；Android ae91fff6 | — |
| W6-02 | `:core:ui-runtime` 声明式渲染器、6 个槽位接入与插件管理页（阶段2） | Android | W6-01a | — | C22 | 已合并 | m-w602 等 | feat/cis-w6-02-ui-runtime | PR#131 | — | b2160486 | — |
| W6-03 | 室内路网数据包与室外到室内衔接（试点 1 栋楼，#35） | Android | W1-07、W5-01 | — | C23 | 已合并 | m-w603b | feat/cis-w6-03-indoor-nav | PR#171 | — | fb357ddd | — |
| W6-04 | 一日回放与两套课表通勤对比（#44 轻量） | Android | W1-02b、W3-02 | — | C24 | 已合并 | — | — | PR#174 | — | e0edaafb | — |
| W6-05 | 官方「计算机服务社维修预约」与非官方示例插件全流程、零修改宿主与失败安全验收（阶段2） | 两仓 | W6-01a、W6-02 | — | C22 | 已合并 | m-w605fin | feat/cis-w6-05-plugin-e2e | Android PR#168；云端 PR#37 | Android f529e48c；云端 d6728845 | Android 2fe27062；云端 a95e651 | 模拟预约示例与 C22 字面要求的对应仍须终验核对 |
| C24 截图测试稳态 | 地图回放、成绩、宿舍加载帧固定 | Android | — | — | C24 C25 | 已合并 | Peirce | test/cis-c24-replay-loading-clock | PR#186 | 1b300154 | 82a64530 | 待 stage-9/10 独立验证 |
| C28 Moments | 为既有运行时补齐 OpenAPI 和契约测试 | 两仓 | INF-02 | — | C28 | 进行中 | Zeno | — | — | — | — | 以 Cloud 权威契约同步 |
| R0-2 | 逐版本 Room 历史保真与回滚 | Android | — | 无新迁移 | C26 | 二审返修 | Socrates | — | PR#190 | c1aafd5e | — | v0.14.0 v6 实际模式与完整链内回滚 |
| R0-3 | 实库覆盖 SQL 0005–0011 上行、下行与重复 | 云端 | — | 无新迁移 | C28 | 独立复审返修 | Hubble | — | 云端 PR#40 | c0f2a6b4 | — | 容器清理有界性和失败收据 |
| R0-6 | 历史扫描 | 两仓 | — | — | C27 | 阻断 | — | — | PR#185（草稿） | 64ab9bc7 | — | 云端可达历史含两处实际生产运维标识，D8 保留历史，等待用户决定 |
| R0-7 | 四款小组件与三阶段预约完整链 | Android | — | — | C26 | 进行中 | Descartes | — | — | — | — | 小组件截图在制，预约依赖 #187 |

## 终验准备

- GitHub 和开发机裸库两仓主分支一致。Android `82a64530` 的托管 CI 已通过，#181 和 #186 与各自列车源码树一致。Cloud main 为 `a95e6513`。
- R0-1 清洁构建等待最终成对 SHA。前置 Lint 和截图卡死的失败均保留。正式终验按 §14.3 记录首轮状态，重试仍计入失败。
- R0-6 初始成对提交共扫 Android 1,584 个和云端 412 个。公开网络拓扑与 RFC 示例已辨明。实际生产运维标识待用户决定，通过条件仍然阻断。
- W4-07 的云端一条托管测试首次偶发失败。返修派发被自动安全审查拦截，原始失败和重跑结果均保留。
- C22 的 AC-02 Schema 口径、AC-34 正式 HTTPS 报名页、AC-35 双端产物证明仍待结论。终验尚未启动。

## 更新规则

1. 「依赖」中的卡合入 `main` 前，后续卡不得开工；例外必须写入 `DECISIONS.md`。
2. PR 创建后填入 PR 链接；开发机门禁通过后填结果 SHA；主代理合并后填合并 SHA。
3. 损坏、阻塞或返工必须写明具体条件；等待构建槽、CI 或依赖不算空闲。
4. 本表只覆盖阶段 S；阶段 N 在阶段 S 终验签收后再建表。
