# 阶段 S 任务板（TASKBOARD）

> 本文件是阶段 S 进度的唯一来源。每次派发、交回、阻塞、PR 创建、合并都必须立即更新，并经 PR 合入。
>
> 2026-12-01 21:50（Asia/Shanghai）交接：swe-2.1 与 GPT 的工作已结束，两仓没有在途阶段 S PR。用户指示 neon 接手剩余计划、回归和新版本发布，见 [neon 接手总览](NEON_TAKEOVER.md)。
>
> 2026-12-01 05:15（Asia/Shanghai）。阶段 S 代码已合入两仓并冻结终验。Android main `1caffe1ff576a68f0f76fb118e4dc7931eed75d2`，Cloud main `f74fdbaeff7720de6c7648820b64f38942a9d630`。037 四笔已逐笔校验双父、源码树与开发机镜像。§14 与阶段 26 使用冻结对的首轮原件。首轮双人均判不通过，二验核对 35 项中的 34 项通过，唯一剩余阻断为 AC-35 OCI 生命周期夹具权限，R0-6 两处合成 T4 来源已核实。038 只纳 Cloud #55 的验收夹具修复，实合为 `993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44`。新终验对使用同一 Android，2026-12-01 06:46（Asia/Shanghai）冻结。

## 10 槽位状态

| 槽位 | 子代理 | 当前任务 | 分支或 PR | 开始时间 | 状态 | 阻塞项 |
|---|---|---|---|---|---|---|
| 1 | Kuhn | 预约回跳与档案原子待办清除 | PR#187 | 2026-12-01 | 已实际合入 | 同头两独审、现场与 PR 托管齐，推送首败单列 |
| 2 | Feynman | C19 开发机夹具和正式入口 | PR#233 | 2026-12-01 | 已实际合入 | 作者全量 2753 项零失败、零跳过，合并 c8021ebf |
| 3 | Rawls | INF-00 六请求实证、C19 独立门禁 | qa/cis-c19-fixture-host-d0182b64 | 2026-12-01 | 已交回 | 六请求通过。独立 Android 首轮 385 秒退出 0，C19 1/1、10 条回环、零跳过 |
| 4 | Carson | PROC-001 内容补审、C19 源码复审 | CT-01 至 CT-05、PR#233 | 2026-12-01 | 已交回 | 两项新修复精确头均独审通过，历史合入单审仍待用户复核 |
| 5 | Rawls | 037 Cloud 候选和 #187 独立现场 | train/cis-037、PR#187 | 2026-12-01 | 已实际合入 | Cloud 原件按各轮归档，#187 唯一内容包无输入跳过单列 |
| 6 | Volta | CT-01 本人共享契约对齐 | Cloud #56、Android #232 | 2026-12-01 | 已实际合入 | Cloud 14c3b233、Android f11349dd，91 份契约一致 |
| 7 | — | — | — | — | 空闲 | 运行时并发最多六槽，已完成者释放 |
| 8 | — | — | — | — | 空闲 | 依照热点文件归属按需重开 |
| 9 | Dalton | 042 两仓契约与 043 C19 修复 | train/cis-042、train/cis-043 | 2026-12-01 | 已实际合入 | 042 首轮旧 Cloud 差异照存。补验同头检出新 Cloud，043 现场及托管首轮通过 |
| 10 | Fermat、Ptolemy | 阶段 28、29 实际主线联调 | 042、043 | 2026-12-01 | 实测完成 | 阶段 28、29 的实际主线契约和标准门禁纳入归档。阶段 29 C19实跑 1/1、零跳过。正式 §14 仍待 W4-07 修复 |

## 阶段 S 卡片总表

| 卡 | 内容 | 仓库 | 依赖 | 编号分配 | 能力 | 状态 | 子代理 | 分支 | PR | 结果 SHA | 合并 SHA | 阻断项 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| INF-00 | 开发机就绪：Android SDK、`cis-gate` / `cis-gradle` 脚本、裸库、缓存、内存守护、构建槽 | 两仓 `tools/devbox/` | — | — | C25 | 已合并 | s1b-inf00fix | feat/cis-inf-00-devbox-clean | Android PR#53；cloud PR#6 | Android 4dccda9；cloud 8493b2f | Android f18915f；cloud d4fb93c | 阶段 1 联调报告合入。12 月 1 日独立验证同批 6 个轻量请求，峰值 4 个获锁，2 个排队，6 个退出 0。 [回执](campus://artifacts/cis-inf00-six-requests.yo474b8h/) |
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
| W0-11 | 预约窗口与三阶段持久接线 | Android | — | 无新迁移 | C26 | 预约客户端与受保护退出已实际合入 | Kuhn、Dirac | feat/cis-w0-11-remainder | PR#70/#187、Android #208、Cloud #48 | 878672cd | d3432d8／1222214f | 回跳与按档原子待办清除已双审和现场。037 安卓首轮 2753 零失败、零跳过，冻结核实际预约链 |
| W1-00 | 统一实体引用类型（shared kernel refs 微卡） | Android | INF-00 | — | C04 C05 | 已合并 | s2c-w102a | feat/cis-w1-00-kernel-refs | PR#62 | — | e46f02e | — |
| W1-01 | `:core:events` 与 outbox 协议 | Android | INF-00 | — | C05 | 已合并：a e27732c（PR#64）；b（PR#85） | m-w101bfix 等 | feat/cis-w1-01b-domain-events | PR#64/#85 | — | 942fd3bc（b） | — |
| W1-02a | `:core:timeline` 核心（纯 JVM，含 ICS 导出） | Android | INF-00 | — | C04 | 已合并 | s-w102a | feat/cis-w1-02a-timeline | PR#71 | — | 18925c0 | — |
| W1-02b | Timeline 首批 Source：课程、考试、实践课、个人日程 | Android | W1-02a、W0-04 | — | C04 | 已合并 | m-w102b | feat/cis-w1-02b-timeline-sources | PR#136 | — | e8cacae6 | — |
| W1-03 | `:core:vault`：journal、FTS、outbox 落库、`personal_events`、`blob_store` | Android | W1-01、W0-05、R01、R06 | Room v12 | C05 C06 C27 | 已合并（核心）；骨架见 W1-03b | m-w103c 等 | feat/cis-w1-03-vault | PR#133 | — | a1144164 | AUTO-035 切分 |
| W1-03b | 全局搜索与历史抽屉骨架 | Android | W1-03 | — | C05 C06 | 029 已合入，阶段 19 联调中 | Confucius、Carson、Ptolemy | feat/cis-w1-03b-vault-ui | PR#179 | e53aa443 | da2cd8b6 | 独立 738 与 2456 均无缓存，列车再实跑 735 项，原来源作业首败留档 |
| W1-04 | 备份与恢复 `dis-backup/v1` | Android | W1-03 | — | C07 C27 | 已合并 | m-w104 等 | feat/cis-w1-04-backup | PR#144 | — | 7cae54f2 | — |
| W1-05 | Today、Timetable、小组件改为读取 Timeline（截图不变） | Android | W1-02b、W0-06a | — | C04 C26 | 已合并 | m-w105ttrev | feat/cis-w1-05b-timetable-timeline | PR#151/#157/#164 | — | 188f7384 / 31502629 / 61b29b61 | — |
| W1-07 | `:core:campus-graph`：统一楼宇、教室、设施、入口、流程实体，迁入现有目录数据 | Android | W0-05 | — | C17 C20 C23 | 已合并 | m-w107b 等 | feat/cis-w1-07-campus-graph | PR#135 | — | 56fd280f | — |
| W2-01 | `:core:automation` 引擎核心（规则、SPI、去重、试运行、运行记录模型） | Android | W1-01、W1-02a | — | C08 | 已合并 | m-w201 等 | feat/cis-w2-01-automation-core | PR#105 | — | b39940eb | Devin 2 项 lease/确认语义留 W2-02 硬验收 |
| W2-02 | 内置触发器、条件与动作，Android 调度与 outbox 消费 | Android | W2-01、W1-03 | Room v13 | C08 | 已合并 | m-w202 等 | feat/cis-w2-02-automation-runtime | PR#145 | — | ccc3ecac | — |
| W2-03 | 4 个规则模板与 `WeatherProvider` SPI | Android | W2-02、R03 | — | C08 | 已合并 | m-w203 等 | feat/cis-w2-03-rule-templates | PR#148 | — | 2dc95f7d | MET ToS 复核属用户待办 |
| W2-04 | `:core:textextract`：端侧 OCR 与 PDF 文本抽取 | Android | R02、INF-00 | — | C09 | 已合并 | s7-w204 等 | feat/cis-w2-04-textextract | PR#78 | — | cddfb54 | — |
| W2-05 | `:core:inbox` 分享、相对日期、指纹、改课预览与应用 | Android | W1-02b、W1-03、W2-04 | Room v14 | C09 C27 | 收件箱切片均已实际合入 | Popper、Epicurus | feat/cis-w2-05b-inbox-ui | PR#155/#180 | 7187a2dd | 438fa000／b4c3e620 | 两独审和独立门禁齐，035 候选全场 2615 零失败、零跳过，阶段 24 正常分享与宿主 14/14 实跑通过 |
| W2-06 | `:core:ai` BYOK 通道（§6.8） | Android | W1-04 | — | C10 C27 | 两切片及撤权补丁已合 | — | feat/cis-w2-06b-byok-ui | PR#150/#182/#194 | b9cd4e4d / 339c4347 | ccda0234 / e4d82196 / 6500c89c | stage-11 作受阻记录，已合补丁在 stage-14 验证 |
| W2-07 | 收件箱的 AI 解析器（可选路径，需预览和单次同意） | Android | W2-05、W2-06 | — | C09 C10 | 已合并 | m-w207 | feat/cis-w2-07-ai-parser | PR#176 | be2a4495（quick/android/secrets） | e8c96e92 | — |
| W3-01 | 培养方案导入、`DegreeAuditor`、人工认定、依据追踪 | Android | W0-05 | 未消耗（AUTO-042） | C11 | 028 已合，阶段 18 独立复核通过 | Popper、Confucius | feat/cis-w3-01-degree-host | PR#153/#205/#209 | af69b7f2 | 80ba1503／1cd85689／c54d0644 | 正常学业入口，两档磁盘库认定 5→7→5，阶段无缓存 342 项和 20 图 |
| W3-02 | `:core:solver` 与 `TravelTimeMatrix`、无解解释 | Android | R04、W1-02a | — | C12 | 已合并 | w302-solver 等 | feat/cis-w3-02-solver | PR#87 | — | 240eb54 | — |
| W3-03 | 选课沙盘：求解器 ↔ 选课草稿 ↔ 培养方案 | Android | W3-01、W3-02 | — | C12 | 正常入口已实际合入 | Feynman | feat/cis-w3-03-sandbox-host | PR#169／#212 | 6786f599 | 7fafa2df／1b1a6929 | 独立标准场和正常沙盘 20 项、托管首轮均通过，阶段 23 正常入口实跑，沙盘 21 项无缓存通过、11 图无差异 |
| W3-04 | `:core:knowledge`：资料归档、关联课程与教学周、全文搜索、作业截止 | Android | W1-03、W2-04、W1-02b | Room v16（过渡 AUTO-041） | C13 | 已合并 | m-w304 等 | feat/cis-w3-04-knowledge | PR#142 | — | 6658d50c | — |
| W3-05 | 复习排程（求解器复用） | Android | W3-02、W3-04 | — | C13 | 已合并 | m-w305 等 | feat/cis-w3-05-review-scheduler | PR#149 | — | 0282a63e | — |
| W3-06 | 课程资料问答（BYOK，答案附出处） | Android | W3-04、W2-06 | — | C13 C10 | 资料问答已实际合入 | Feynman 接替 Mill，Carson、Volta 独审 | feat/cis-w3-06-knowledge-qa | PR#173 | d73482e5 | b8e9a8b0 | 同头独立 2670 零跳过，036 Release 复验及托管首轮通过。旧 PR 读探针限时和 036 DEX 首败留档，阶段 25 正常问答宿主 2/2、AI 核心 26/26 实跑，8 图无差异 |
| CT-01 | 群组、邀请、成员 | 两仓 contracts | INF-02 | — | C14 C28 | 已合并 | ct01-contract 等 | feat/cis-ct-01-group-contract | cloud PR#12；Android PR#95 | — | cloud 9ba3a2f；Android 43d58a6 | 11 端点已随 W4-01 翻 active |
| CT-02 | 忙闲块与投票 | 两仓 contracts | CT-01 | — | C15 C28 | 已合并 | m-ct02 等 | feat/cis-ct-02-availability-contract | cloud PR#14；Android PR#99 | — | cloud a0d9cd4；Android 2b951004 | 忙闲和投票实现已随 W4-02 合入，补充投票列表见 W4-07。 |
| CT-03 | 账本、值日、报修 | 两仓 contracts | CT-01 | — | C16 C28 | 已合并 | m-ct03b 等 | feat/cis-ct-03-dorm-contract | cloud PR#16；Android PR#108 | — | cloud 6808fba；Android 95e6650f | 对应运行时实现见 W4-03。 |
| CT-04 | 地点状态 | 两仓 contracts | INF-02 | — | C17 C28 | 已合并 | m-ct04b 等 | feat/cis-ct-04-place-status-contract | cloud PR#20；Android PR#115 | — | cloud 53990f9；Android a7a6eaa1 | 9 端点已随 W4-04 翻 active |
| CT-05 | 论坛与私信保留端点（501） | 两仓 contracts | INF-02 | — | C18 C28 | 已合并 | m-ct05 等 | feat/cis-ct-05-ugc-reserved-contract | cloud PR#22；Android PR#120 | — | cloud fa320ac；Android 55293ada | 12 端点 reserved |
| CT-01 本人共享补正 | 对齐 AUTO-030 的角色管理和本人忙闲共享说明 | 两仓契约 | CT-01、AUTO-030 | — | C14 C15 C28 | 已实际成对合入 | Volta；Carson 与 Epicurus 独审 | fix/cis-ct01-sharing-contract | Cloud #56、Android #232 | Cloud f67ab1f9；Android 50b9c420 | Cloud 14c3b233；Android f11349dd | 实际 91 份契约一致，双仓契约门禁与托管首轮通过。 [阶段 28](acceptance/stage-28.md) |
| CT-06 | 内容包 | 两仓 contracts | INF-02 | — | C19 C28 | 已合并 | m-ct06c 等 | feat/cis-ct-06-content-pack-contract | cloud PR#27；Android PR#134 | — | cloud 7102e2d；Android 1d1eadf1 | 对应运行时实现与 Android 契约同步见 W5-02。 |
| CT-07 | E2EE 同步块 | 两仓 contracts | INF-02 | — | C07 C28 | 已合并 | m-ct07 等 | feat/cis-ct-07-e2ee-sync-contract | cloud PR#28；Android PR#138 | — | cloud a23357c；Android 530d73d7 | 7 端点已随 W4-11 翻 active |
| W4-01 | `packages/community` | 云端 | CT-01、W0-08 | SQL 0005 | C14 | 已合并 | m-w401 等 | feat/cis-w4-01-community | cloud PR#15；Android PR#116 | — | cloud 8ce6ae1；Android 3cf03876 | — |
| W4-02 | `packages/availability` | 云端 | CT-02、W4-01 | SQL 0006 | C15 | 已合并 | m-w402c 等 | feat/cis-w4-02-availability | cloud PR#25；Android PR#129 | — | cloud 89dea7b；Android c1a51169 | — |
| W4-03 | `packages/ledger`（只记账） | 云端 | CT-03、W4-01 | SQL 0007 | C16 | 已合并 | m-w403c 等 | feat/cis-w4-03-ledger | cloud PR#26；Android PR#132 | — | cloud 4d8da4d；Android 4937fcbf | — |
| W4-04 | `packages/place-status` | 云端 | CT-04、W0-08 | SQL 0008 | C17 | 已合并 | m-w404b 等 | feat/cis-w4-04-place-status | cloud PR#23；Android PR#123 | — | cloud e7a9477；Android 51a389e5 | — |
| W4-05 | Android `:core:community` 客户端、本地缓存、注册擦除链路 | Android | CT-04、W0-05 | Room v17（暂缓 AUTO-037） | C14 C27 | 正常群组入口已合，阶段 22 通过 | Confucius | feat/cis-w4-05-community-client | PR#137／#217 | 38ed27c7 | c00243fb；3246da21 | 阶段 22 群组核心 63/63 实跑。成员资料沿用 AUTO-038 不落地缓存 |
| W4-06 | 论坛与私信接口预留：云端 501、Android `DisabledForumPort` | 两仓 | CT-05、W0-08、W4-05 | — | C18 | 已合并 | m-w406 等 | feat/cis-w4-06-forum-reservation | cloud PR#34；Android PR#158 | — | cloud c78f55a；Android 6386fb8e | — |
| W4-07 | 组队找时间（#33） | Android | W4-05、W1-02b | — | C15 | 冲突契约与正常提示已实际合入 | Volta（云端）、Confucius（Android） | feat/cis-ct-polls | Android PR#160/#162/#166/#172/#220/#226；Cloud PR#35/#38/#51 | 0a9e22a7（Android 提示） | Android ce57686e／103d7c38／a95e9ffe，Cloud 81258e4／045f778a | 正常两合成档案、定向 23 项、三张图和独立现场，阶段 24 核正常列表／详情及原会期，来自同树候选实跑的对应缓存 |
| W4-08 | 宿舍协作（#37） | Android | W4-05、W4-09 | — | C16 | 已合并 | — | — | PR#165 | — | 4e3452c2 | — |
| W4-09 | `:core:ledger` 纯 JVM 分摊算法（与云端语义一致） | Android | INF-00 | — | C16 | 已合并 | s3-w409 | feat/cis-w4-09-ledger | PR#63 | — | 8aadb4d | — |
| W4-10 | 设施雷达与状态上报（#39） | Android | W4-05、W1-07 | — | C17 | 设施提醒已合 | Rawls | — | PR#167／#216 | 7d16a21e | 6b4df6aa；5646402f | 定向 43 项含调度 3 项，两托管首轮和 11 图；实际通知时间与功耗待设备核验 |
| W4-11 | `packages/sync` E2EE 块存储 | 云端 | CT-07、W0-08 | SQL 0010 | C07 | 已合并 | m-w411 等 | feat/cis-w4-11-sync | cloud PR#32；Android PR#147 | — | cloud 2a3f938；Android 9c9d4ddb | — |
| W4-12 | Android 跨设备同步客户端 | Android | W1-04、W4-11 | — | C07 | 已合并 | m-w412 等 | feat/cis-w4-12-sync-client | PR#152 | — | 478dbe87 | — |
| W5-01 | `dis-datapack/v1` Schema、加载器、签名 | 两仓 | W1-07、INF-02 | Room 15（AUTO-049） | C19 | Schema、签名和 Android 安装登记均已合 | Dirac | feat/cis-w5-01-datapack | Cloud PR#29；Android PR#140/#221 | — | cloud 44b14e6；Android b896a5ff；Android 安装登记 14af8ea7 | 实际阶段 22 正常 Settings HTTPS 安装通过，未受信版本零下载。安装登记随 Room v15 到位 |
| W5-02 | `packages/content-catalog` | 云端 | CT-06、W5-01 | SQL 0009；Room 14→15 | C19 | 云目录与 Android 消费已合，阶段 22 实跑 | Dirac（Android） | feat/cis-w5-02-content-catalog | Cloud PR#33；Android PR#156/#221 | — | Cloud ff0e72d；Android 735483ea／14af8ea7 | 合成 HTTPS 的正常设置入口实跑，签名、下载、下架与按档擦除已有开发机原件 |
| W5-03 | `:core:guide` FlowRunner | Android | W5-01、W1-02b | — | C20 C21 | 已合并 | m-w503fix | feat/cis-w5-03-guide-flowrunner | PR#159 | — | 0a6eae9c | — |
| W5-04 | 办事流程导航（#38） | Android | W5-03 | — | C20 | 027 已合并 | Halley、Dirac、Volta | feat/cis-w5-04-procedure-guide | PR#178 | b15370c0 | 4562e0e5 | 旧内联无需编辑可导出，保留四图及相关 203 实跑，待阶段 17 |
| W5-05 | 考证、竞赛与奖助中心（#41） | Android | W5-03、W3-01 | — | C21 | 已合并 | — | — | PR#170 | — | 84c9bbee | — |
| W5-06 | 首批数据包草稿：10 个高频事项、机会目录、设施目录（只用公开来源，一律 `UNVERIFIED`，D1） | 数据 | W5-01 | — | C19 | 已合并 | — | — | PR#163 | — | a6da7cbe | 公开源草稿为 UNVERIFIED，待人工核对 |
| W5-07 | 贡献流水线：Schema 校验、链接检查、差异渲染 | 两仓 | W5-01 | — | C19 | 流水线已合，批准的模拟 PR 首验通过 | — | — | PR#175／模拟 PR#213 | 3c70e25e（模拟） | a90d83fc | 真实 PR 三项首过，IANA 200，产物已持有。首次推送浅拉取导致共同祖先计算失败单列 |
| W6-HOTFIX | 插件安全热修：S1 升级权限确认、S2 回滚收权、S3 Android 手填入口隐藏或禁用、S5 公钥放行使参考插件恢复加载（I43） | 两仓 | INF-01 | 无迁移 | C22 | 已合并 | s-w6hotfix | feat/cis-w6-hotfix-plugin-safety | Android PR#77；cloud PR#10 | — | Android 4fc3207；cloud cddd2e5 | — |
| W6-00 | 统一正式插件契约、原始JSON一致性及六槽矩阵 | 两仓 | INF-02 | — | C22 C28 | 025 成对已合 | Zeno、Dirac、Rawls | feat/cis-w6-contract-surface | Cloud PR#39；Android PR#184 | Cloud e4db8533；Android dec9b396 | Cloud e615d16c；Android 2dd786cd | 按用户批准正式入口三端74项，91契约逐字，裸Schema六例单列 |
| W6-01a | 插件安全底座 | 两仓 | W6-00、W0-08、W0-06c | SQL 0011；Room v19 预留 | C22 | 已合并 | m-w601a 等 | feat/cis-w6-01a-plugin-security | cloud PR#19；Android PR#114 | — | cloud 925c0df；Android 490e85de | 双独立审阅通过 |
| W6-01b | 插件开发者工具：keygen / pack / simulate / doctor、三种 init 模板与从零到上架指南 | 两仓 | W6-00 | — | C22 | 工具及空目录教程已合入 | Dirac、Epicurus、Ptolemy | feat/cis-w6-01b-plugin-tools | Cloud #18/#50、Android #111 | 9ae2b88f（Cloud） | Cloud e8d6e5f／73fb582f；Android ae91fff6 | AC-43 独立八条命令通过，实际主线托管首轮成功，候选首败与同头复跑分别归档 |
| W6-02 | `:core:ui-runtime` 声明式渲染器、6 个槽位接入与插件管理页（阶段2） | Android | W6-01a | — | C22 | 渲染、六槽与签名管理已实际合入 | Volta、Rawls、Carson | feat/cis-w6-02-ui-runtime | PR#131／#214 | 61cf0aa4 | b2160486／6cebfb95 | 双审、独立标准和 034 候选托管首轮通过。旧依赖 HTTP 429 保留，阶段 23 设置入口 7/7 实跑通过 |
| W6-03 | 室内路网数据包与室外到室内衔接（试点 1 栋楼，#35） | Android | W1-07、W5-01 | — | C23 | 已合并 | m-w603b | feat/cis-w6-03-indoor-nav | PR#171 | — | fb357ddd | — |
| W6-04 | 一日回放与两套课表通勤对比（#44 轻量） | Android | W1-02b、W3-02 | — | C24 | 已合并 | — | — | PR#174 | — | e0edaafb | — |
| W6-05 | 官方「计算机服务社维修预约」与非官方示例插件全流程、零修改宿主与失败安全验收（阶段2） | 两仓 | W6-01a、W6-02 | — | C22 | 已合并 | m-w605fin | feat/cis-w6-05-plugin-e2e | Android PR#168；云端 PR#37 | Android f529e48c；云端 d6728845 | Android 2fe27062；云端 a95e651 | 用户批准 AC-34 用明确模拟示例验证完整流程。AC-35 Android 前置 APK 相等，Cloud #45 的两份 OCI 实建一致待独立复验。最终冻结对重跑 |
| C24 截图测试稳态 | 地图回放、成绩、宿舍加载帧固定 | Android | — | — | C24 C25 | 已合并，stage-9/10 新基线复验通过 | Peirce | test/cis-c24-replay-loading-clock | PR#186 | 1b300154 | 82a64530 | 旧 143 保留，当前 44 图逐像素一致 |
| C28 Moments | 既有校园动态及认领页运行契约 | 两仓 | INF-02 | — | C28 | 成对已合并 | Zeno | feat/cis-ct-moments | Cloud PR#41 与 Android PR#192 | Cloud bdf8d33b 与 Android 5c4c2a02 | Cloud 31be5478 / Android cdbd662d | 同列车跨仓托管补跑及两侧 main 契约通过 |
| R0-2 | 逐版本 Room 历史保真与回滚 | Android | — | 无新迁移 | C26 | 证据已合并 | Socrates | test/cis-r0-2-room-chain | PR#190 | a524cc77 | 93385cd4 | 独立复跑 280 项数据库与 12 项链，最终 §14 待办 |
| R0-3 | 实库覆盖 SQL 0005–0011 上行、下行与重复 | 云端 | — | 无新迁移 | C28 | 证据已合并 | Hubble | test/cis-r0-3-plugin-migration | Cloud PR#40 | a92d31b2 | 61731f4c | 列车实现实库7/7，保留环境权限失败前置证据，阶段12及最终 §14 待办 |
| R0-6 | 历史扫描、来源核对及当前文件脱敏 | 两仓 | — | — | C27 | 全史原始退出均 1，首验留两组旧拓扑待匹配 | Feynman、Rawls、Dirac、Schrodinger | test/cis-r0-6-history-secrets | Android #185/#203/#206/#210、Cloud #47 | ef1bc1b5 | Android 7b9d460c／380e765b／9a9b55e4，Cloud faefc746 | 四组 26 次按用户批准单列。冻结后 Android 净增 76 次已核 PNG 与合成夹具，Cloud 净增 1 次合成夹具。旧 BYOK 来源随交接 |
| R0-7 | 四款小组件与三阶段预约完整链 | Android | — | — | C26 | 小组件与预约已实际合入 | Descartes | test/cis-r0-7-widget-snapshots | PR#191/#187 | 7b37a8df/8d1c2688 | 0f1d480d／1222214f | 冻结对执行 R0-7，现场新区分实跑和缓存，真机项待用户实际核验 |
| W0-11 云端 | 三阶段真实写与历史退座授权统一 | 云端 | — | 无新迁移 | C26 R0-7 | 列车 023 已合并 | Feynman、Ptolemy | feat/cis-w0-11-cloud-write-guard | Cloud PR#42 | 22018691 | 9822d94b | 两种首轮失败留证，实际新 main 阶段 13 严格 437 项、回环与三阶段实跑 |
| W0-11 撤权契约 | 普通换号的家族退出与明确全局解绑前置条件 | 两仓 | W0-11 | 无 SQL 变化 | C26 C28 | Cloud 权威和 Android 镜像已实际成对合入 | Dirac、Epicurus | fix/cis-w0-11-session-bound-logout | Cloud PR#48、Android PR#208 | b823034d／1490ee95 | Cloud f74fdbae／Android f2cc8fb2 | 两候选契约 91 份逐字一致。旧对端外层原件保留，合后同头补验 |
| stage-9 | 旧联调失败证据 | Android 文档 | #181 | — | C24 C25 | 已合并 | Nietzsche、Gauss | acc/cis-stage-9 | PR#188 | d06d45ac | f0145b0c | 旧 143 保留，新基线复跑见 stage-10 |
| stage-10 | 阶段 9 复验与阶段 10 联调 | Android 文档 | #186 | — | C24 C25 C26 | 证据已合并 | Ptolemy、Volta | acc/cis-stage-10 | PR#193 | 79ab285b | 32cc8e38 | 44 图与 C24/C25 通过；C26 部分，整仓总计数来源详正文 |
| BYOK 清零 | 清理回切时的内存副本与撤权后旧请求 | Android | #182 | 无新迁移 | C10 C27 | 列车 024 已合并 | Mill、Carson、Volta | fix/cis-byok-key-material-cancellation | PR#194 | 339c4347 | 6500c89c | 双审、独立整仓和两模块无缓存 54 项通过，首轮 Maven 限流留存 |
| stage-11 | BYOK 设置合入后的联调证据 | Android 文档 | 列车021 | — | C10 C24 C25 C26 C27 | 列车 023 已合并 | Ptolemy、Dirac | acc/cis-stage-11 | PR#196 | 9ffe4cac | 7e513e11 | 收录 22 条回执。C10、C27 整项阻断；C26 部分 |
| stage-12 | 列车 022 四款小组件、迁移与 C28 联调 | Android 文档 | 列车022 | — | C26 C28 | 列车 024 已合并 | Fermat、Dirac | acc/cis-stage-12 | PR#197 | 7f7ffe0e | f64f441a | 无缓存 Android 2,307 与 144 图，Cloud 389 项，C26 部分 |
| stage-13 | 列车 023 预约隔离与三阶段云端回归 | Android 文档 | 列车023 | — | C26 R0-7 | 025 已合并 | Fermat、Epicurus | acc/cis-stage-13 | PR#198 | 0cca642d | fa34f143 | Cloud 437 与 18主30子，Android仍待#187 |
| stage-14 | 列车 024 的 BYOK 撤权与送出边界 | Android 文档 | 列车024 | — | C10 C27 | 025 已合并 | Ptolemy、Dirac | acc/cis-stage-14 | PR#199 | 60babd6d | 4e7a9a2e | C10合成通过，C27五项恢复，完整擦除待 #180 |
| stage-15 | 列车 025 合入后的双仓联调 | Android 文档 | 列车025 | — | C22 C28 | 报告 027 已合，首败保留 | Fermat、Volta、Ptolemy | acc/cis-stage-15 | PR#204 | d09437fb | bd5bad6c | 2326／442，实际双契约、AC02 74 项、AC34 合成通过。Android 托管失败见报告 |
| stage-16 | 恢复列车 026 实际联调 | Android 文档 | 列车026 | — | C11 | 028 已合入 | Fermat、Feynman、Schrodinger | acc/cis-stage-16 | PR#207 | babcc070 | 6cf7c994 | 实际双首绿，325 项无缓存与 12 张成绩页图，C11 正常入口另卡 |
| stage-17 | 列车 027 合后实际联调 | Android 文档 | 列车027 | — | C20 C22 C27 C28 | 029 已合入 | Fermat、Rawls、Carson | acc/cis-stage-17 | PR#211 | 4772994c | 4d673bf3 | C20 无缓存 129 及四图，C22 生命周期已实跑，匿名历史增量已独立溯源 |
| stage-18 | 列车 028 实际双仓联调 | Android 文档 | 列车028 | — | C11 | 已合入 | Fermat、Epicurus、Ptolemy | acc/cis-stage-18 | PR#215 | 8bdc4197 | 0f2a2178 | 25 条记录，342 项无缓存、20 图、原始 XML 及托管首轮均核对 |
| stage-19 | 列车 029 实际双仓联调 | Android 文档 | 列车029 | — | C05 C06 | 已合入 | Fermat | acc/cis-stage-19 | [报告](acceptance/stage-19.md) | — | 334196b1 | 核对实际 Android 4d673bf3、Cloud faefc746 |
| W6-05 后续 | 第二发布者实际镜像与 Android 停用 CI | 两仓 | W6-05 | — | C22 | 已成对合并 | Feynman、Zeno、Carson、Schrodinger | fix/cis-w6-ac35-plugin-artifact | Cloud PR#45 / Android PR#201 | 4b379fd9 / 6b1bf557 | Cloud 71431684／Android 880354ea | OCI 双产物一致，Android 安装器停用再启用无缓存通过，首轮共享缓存锁回执留存 |
| W6-05 终验夹具 | AC-35 非 root 容器的合成输入装配 | Cloud | W6-05、037 | — | C22 | 已实际合入 | Volta、Epicurus、Carson、Rawls | fix/cis-ac35-fixture-permissions | [Cloud #55](https://github.com/yellowpeachxgp/cloud-in-school/pull/55) | 3f2f791a | 993c92c4 | 448＋10、实库 8/8，非 root 正反验证均达预期。候选及实际托管首轮通过，阶段 27 双人复核，AC-35 实际两轮均通过 |
| W4-07 终验阻断 | Cloud 共同空闲投票分页 | Cloud | W4-07 | — | R0-3、C15 | 根因已定位，交 neon 修复 | neon | — | — | `993c92c4` | — | 正常全量 447/448，1 失败、0 跳过。测试只改游标最后一个 base64url 字符来构造篡改，但 278 字节明文的密文末字符只差在填充位，Node 解码后字节相同，约 1/16 概率被误判为未篡改。修复方案是在 `decodeBase64UrlSegment` 中拒绝非规范编码，见 [neon 接手总览 §3](NEON_TAKEOVER.md)。原始首验证据保留。 [本轮原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/cloud/) |
| C19 首验夹具修复 | 内容包设置页合成 HTTPS 回环 | Android | W5-02 | — | R0-1、C19 | 夹具修复已实际合入 | Feynman、Carson、Rawls、Dalton | fix/cis-c19-fixture-host | [#233](https://github.com/yellowpeachxgp/day-in-school/pull/233) | d0182b64 | c8021ebf | 原首验超时证据保留。作者和独立现场实跑 1/1，043 用新实际 Cloud，现场与托管首轮通过。阶段 29 实际主线全量退出 0，C19 实跑 1/1。 [阶段 29](acceptance/stage-29.md) |

## 终验准备

- GitHub 和开发机裸库两仓主分支一致。列车 022 Cloud 实际合并 #40 `61731f4c`、#41 `31be5478`；Android #192 `cdbd662d`、#190 `93385cd4`、#191 `0f1d480d`、#193 `32cc8e38`。六笔源码树与列车逐笔一致。
- AUTO-024 的同 Android 列车跨仓作业确认检出新 Cloud main，当前两仓 main `contracts` 实跑匹配。Cloud 和 Android 的 022 主线同 SHA 托管均首轮通过，阶段 12 已交叉归档。
- 023 Cloud #42 `9822d94b` 和 Android #196 `7e513e11` 同列车树合入，双主线托管首轮绿。阶段 13 已独立实跑。
- 024 Android #194 `6500c89c`、#195 `2bac9fb6` 和 #197 `f64f441a` 按验证顺序合；Cloud 同一正式主线。列车 Android 2,323 项及 AI 两模块另跑 54 项，Cloud 437 项及两仓契约通过。当前 stage-14 实跑。
- R0-1 等最终成对 SHA 做清洁构建。前置 Lint、截图、Maven 与文件权限失败按各 SHA 留存。§14.3 按正式终验首轮状态判定。
- R0-6 初始成对提交共扫 Android 1,584 个和云端 412 个。公开拓扑与 RFC 示例已辨明，云端两个历史版本的一停用标识获用户确认，原命中单列。D8 保留历史，两仓冻结全史仍需双人复核。
- W4-07 托管及现场均曾出现偶发首轮失败，针对用例的返修派发被自动安全审查拦截。保留作者回执及可取得的原始证据。
- 用户批准 C22 的 AC-02 按正式契约入口三端一致、AC-34 采用模拟示例。AC-35 的安卓实物前置和云端候选实物对照已过，须按终验冻结对重新取证。该条为首轮冻结前的检查点。

- 025 已实际合入 Cloud #39/#45、Android #184/#198/#199/#200，源码树逐笔映射一致。两仓实际主线契约门禁均退出 0，共 91 个文件逐字节相同。Cloud 实际主线托管首轮通过。Android 实际主线托管首轮一项毕业进度单测失败，保留日志和 JUnit，已派 W3-01 测试时序修复。 [Android 首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46278932957/attempts/1) · [Cloud 首轮](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46278660466/attempts/1)
- R0-6 两次用户决定共同覆盖三个停用历史标识组及24条命中；Android两个未确证注释、新发现及最终全史扫描继续按原门槛。
- 恢复列车 026 实际合入 #205 为 `1cd85689`。两仓实际托管首轮通过，旧主线归档保留。 [Android 实际主线](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46284211835/attempts/1)
- 027 实际合入 Cloud #47 `faefc746`，Android #178 `4562e0e5`、#201 `880354ea`、#203 `380e765b`、#204 `bd5bad6c`、#185 `7b9d460c`、#206 `9a9b55e4`。双仓列车现场首轮及托管首轮通过，实际两仓同一契约树。 [Android 列车](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46286567381/attempts/1) · [Cloud 列车](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46286541443/attempts/1)

- 028 实际合入 #209 为 `c54d0644`，#207 为 `6cf7c994`，树与列车逐笔一致。阶段 18 的 C11 342 项和 20 图已独立核对。 [028 列车首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46294399717/attempts/1) · [阶段 18 #215](https://github.com/yellowpeachxgp/day-in-school/pull/215)
- 029 实际合入 #179 `da2cd8b6`、#210 `05d5ade3`、#211 `4d673bf3`，逐笔源码树与列车相同。现场 2465 项、735 项无缓存专项及 170 图通过。 [029 列车首轮](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46298607198/attempts/1)

## 更新规则

1. 「依赖」中的卡合入 `main` 前，后续卡不得开工；例外必须写入 `DECISIONS.md`。
2. PR 创建后填入 PR 链接；开发机门禁通过后填结果 SHA；主代理合并后填合并 SHA。
3. 损坏、阻塞或返工必须写明具体条件；等待构建槽、CI 或依赖不算空闲。
4. 本表只覆盖阶段 S；阶段 N 在阶段 S 终验签收后再建表。
