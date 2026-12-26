# 阶段 S 签收与阶段 N 任务板（TASKBOARD）

## 2026-12-26 v0.22.1 进度复核

- Android 准备提交为 `98a78e1007c5b0fd8495a7b552e343e40e513baf`，Cloud 配对提交为 `19a67e491b915f89aa5b106a176d423a09937088`。两边本次都只补版本相关的来源、许可和组件说明，Android 另外更新 `version.properties` 与 `RELEASE_NOTES.md` 到 `0.22.1 / 2201`，没有新增产品代码。
- Android 分支 `codex/cis-v0221` 已推送到远端并创建草稿 [PR #321](https://github.com/yellowpeachxgp/day-in-school/pull/321)。Cloud 分支已存在并对应草稿 [PR #71](https://github.com/yellowpeachxgp/cloud-in-school/pull/71)。Cloud 托管 CI 运行 `49800333496` 成功；两边当前都未合并，尚未完成独立交叉审阅。
- Android 托管 CI 首次运行的单测阶段有 1 项失败（`CourseSpaceAppNavigationTest.slideSearchOpensOwningCourseForBatchExportAndRechecksRevisionOnReturn`，81 项中 1 项），未改代码直接重跑后，PR 运行 `51948936772` attempt 2 与 push 运行 `51948932091` attempt 2 均成功，PR 当前状态为 `CLEAN`。
- Android 与 Cloud 的 `git diff --check` 均通过。Android 的直接 secret-scan 受本机 Node `spawnSync git EPERM` 限制，使用同一扫描器和同一 `git ls-files` 清单完成等价只读复核，Android 为 `files=2397 / tracked=3044 / findings=0 / warnings=0`，Cloud 为 `files=365 / tracked=366 / findings=0 / warnings=0`。
- 按 D5 未在本机运行 Gradle、模拟器或测试门禁。当前只存在 `v0.22.0` 标签，未创建 `v0.22.1` 标签或 Release，也未部署生产。
- 发行前阻塞保持不变：双仓需冻结成对提交并完成开发机门禁、独立审阅、同包 F/F2、真机升级、真实学校账号、生产加密备份恢复和最终签收。此前任务板记录的真实学校、真机和生产恢复缺口仍然有效。
- 本次只提交任务板复核记录。工作树中的 `AGENTS.md` 交接规则是用户加入的未提交改动，保持不变。

## 2026-12-16 正式发布与历史分支整理

- [v0.22.0](https://github.com/yellowpeachxgp/day-in-school/releases/tag/v0.22.0) 已按项目负责人决定由社区试用转为正式发布，标签对应 `d78297765`，签名安装包与试用版一致。云端生产为 `0c64eca0`。同包 F/F2、真实学校与真机升级仍未签收。下文是历史检查快照。
- Android #2、#4 和 Cloud #1 按现行架构处理冲突，保留历史并移植仍适用的独立变更。旧版授权、凭据上传、预约写入、计费、迁移与全局社区停用方案均不覆盖现行实现。
- #300 仅提取验收记录和截图工具，保留 #319 的版本及测试隔离。#213 样例存放于验收资料目录。归并后的改动属于下一版，已发布文件不变。

## 2026-12-16 12:41 主线与内部安装包复核

Android 主线 `c4634dd1b` 的[最终托管运行](https://github.com/yellowpeachxgp/day-in-school/actions/runs/49715927135)三项成功。云端主线为 `0c64eca0`。本次合入 Android 28 项、云端 9 项。组合验证 [#300](https://github.com/yellowpeachxgp/day-in-school/pull/300) 不直接合入。原始工作目录均已快进。最后两次 Android 合并后开发机关闭 SSH 连接，未确认镜像同步，仅核实本地和 GitHub 主线。

内部包对应 `84b6de99afa72d161cbb2802d4f3512692a9ece0`。逐文件比较 Android 主线，仅三份校园协作记录和工具 `tools/ci/ScreenshotReview.java` 有差异。应用、测试、构建配置及契约一致，安装包来自组合提交。开发机 android-full 135 秒通过，组合托管检查通过。常规 3,978 条中 3,977 条通过，设置回环 1 条按环境跳过。同一组合提交与云端主线单独运行该项通过，10 次 HTTP 交互。日志 v2-batch90-android-full.log、v2-c19pair90.log。未签名发布构建摘要 `1a79592dd215e266d2d7d11dbe4dc49b1a9cb38f8426dea14f10465712fa5c2c`。

已复核跨周补课冲突、动态并发删除、地图模拟入口、分批导出和课件文件名定位。开发机和托管历史失败包括构建守护进程退出、设置页跨线程异常及问答等待超时。复跑通过，偶发问题仍需跟踪。独立发布者需要宿主配置签发公钥。学习通仅处理本人提供的摘录，自动同步未验证。

### 暂未签收

- 765 项业务的 3,060 条四轮记录仍待签收。自动化用例不替代业务验收。
- 最后一次检查开发机时无连接设备、无模拟器和可用的 KVM 权限。真机升级、真实学校账号和正式同包独立验收均未完成。
- 本轮只验证隔离服务和合成数据恢复。未做生产加密备份恢复、生产切换、实际扣退费、真实预约或学校写入。未正式签名、上架或发送工单回复。

## 2026-12-16 09:33 主线 15aa59fa1 与内部验收 26e3627fb

收件箱 #302、校园目录 #303、毕业核算和选课 #304 均通过独立审阅、开发机及合入前托管检查，依次合入 b03bb8341、c2f197161、15aa59fa1。合并树均与预检一致。已复核迟到回包、残缺缓存、跨开课编号满员替补及原始编号互斥。

组合提交 26e3627fb8068a9fa959214a1723f65b185d2285 开发机 android-full 170 秒通过，含 Debug、未签名发布构建、截图和 Lint。3,966 项记录中 3,965 项通过，跳过的设置用例用同一提交与云端 0c64eca0 单独跑通，10 次 HTTP 交互。较上一包增加 3 项，未删除用例。原始日志 v2-batch81-android-full.log 和 v2-c19pair81.log。未签名构建 SHA-256 为 554a4c8f022ef4a04ff2dde27e2bfcc15c6c00fed30449ea62823082e7b999e3。

与主线相比，464 个差异文件中 340 个和独立分支一致，65 个有组合差异，59 个未匹配独立增量。合计包含 100 张截图。真机、真实学校账号、生产加密备份恢复与四轮签收仍未闭环。未正式签发、切换生产或公开分发。

## 2026-12-16 08:26 主线 123181daa

办事 #292 已通过独立复核和托管构建，合入后双父为 d932575b2、e16f63f91。合并结果与预检树 4db94f86f33eacfb38c1f82e21e731a5e5e392d5 一致。与组合版本 c4ee5e539 相差 564 个文件，其中 445 个与单独分支文件一致，61 个需核对组合差异，58 个未匹配到单独分支改动。文件统计不能作为验收比例。云端主线复核为 0c64eca0。

## 2026-12-16 08:19 联合复验 c4ee5e539

- #294 设施地图、#295 组队回读、#301 依赖预取、#293 宿舍和 #296 自动化已按合并提交进入 Android 主线，逐一核对双父和树。主线 7c16779ee 托管成功，后续合并结果单列。#301 首次托管出现设置页 Room 回调跨线程异常，原提交复跑通过，尚未证实根因消除。
- 宿舍逐项核对原请求与入账回执，矛盾时保留原编号。自动化新增授权不追溯旧事件，跨用例独立建档。办事限时勾选不暴露给旧版基础记录，同修订冲突保留原件并停止覆盖，尚无手动合并界面。各项修复均经两名未参与对应修改的审阅者复核。开发机独立门禁分别耗时 101、107、236 秒。
- 组合分支 #300 仅供验证。首次构建守护进程退出，同一提交单工作线程重跑 android-full 669 秒通过。常规 3,963 条记录，3,962 条通过，1 条环境限定跳过。与 912a1647e 比对新增 8 项，无缺项。配对云端 0c64eca0 单独运行设置回环，1 项通过，10 次 HTTP 交互。日志 v2-batch76-android-full.log 和 v2-c19pair75.log。未签名发布包摘要 ba6a864bb2bcad0be043809bec79b904a246b53ce8807c787ff761905c684da9。
- 只用于独立设备和合成数据。未做正式签名、生产备份恢复或切换，真机、学校账号和四轮人工验收仍未签收。

## 2026-12-16 07:25 独立分支记录

以 31f4fc68 为基线，以下独立草稿均已核对开发机敏感信息检查和 Android 门禁，耗时指 Android 门禁。自动化前两次守护进程退出，保留失败日志。同一提交用单工作线程、关闭并行及常驻进程后通过。投票详情 GET_GROUP_POLL 没有启用离线缓存。#301 的限流隔离脚本也已单独复跑通过。

| 草稿 | 提交 | 内容 | 耗时秒 |
|---|---|---|---:|
| #292 | 083fed5e1 | 办事回放与提醒 | 250 |
| #293 | d0d769499 | 宿舍账目待核对恢复 | 86 |
| #294 | 6e8a8c38b | 设施与地图 | 89 |
| #295 | 9b9439645 | 组队投票回读 | 82 |
| #296 | f23375bf1 | 自动化与通勤提醒 | 150 |
| #301 | f96e8a3de | 测试依赖限流切换 | 37 |

上述均待托管结果和最终独立复核。#300 仅做组合验证。主线与组合提交请分别核对，生产状态未改变。

## 2026-12-16 07:21 组合复验 912a1647e

宿舍手工记账提交前按用户和群组锁定原请求编号，丢失回执后沿用原请求，跨页面核账前禁止改名单重提。d0d769499 独立门禁通过。本次还补了通勤延迟触发、开课倒计时、去重和链接到期测试。组合包的通勤实现与上一包相同。

开发机 android-full 耗时 113 秒，包含截图验证、两类构建和 Lint。敏感信息检查通过。常规 3,955 项中 3,954 项通过，设置回环一项跳过。同一提交和云端 0c64eca0 单独运行 C19，通过 1 项，10 次 HTTP 交互。证据为 v2-batch69-android-full.log 和 v2-c19pair69.log。组合分支仅作验证，不能直接合入。尚无真机、校方账号、生产切换或正式签发结论。

## 2026-12-16 07:05 主线与验收包复核

Android #297 后的主线检查已通过。#299 值班与目录契约合入 80997b30，#298 快递启动清洗回归合入 31f4fc68，已逐一核对双父提交、预合并树和开发机镜像。两项合入前的托管检查均通过，合入后主线检查另记。云端主线为 0c64eca0。

[组合验证 #300](https://github.com/yellowpeachxgp/day-in-school/pull/300) 的 2cf393c3b 在 UTC 和上海时区复验选课初始化，托管两次构建分别耗时 30 分 19 秒和 29 分 38 秒，架构护栏与实际报价契约均通过。此分支仅用于验证。内部 APK 与云端归档已重验 SHA-256。内部包相对 Android 31f4fc68 有 779 个文件差异，不能用组合结果代签独立分支、主线或正式发布。

## 2026-12-16 05:09 主线与组合验收

Android #290 已合入 e52bf5e8，#291 已合入 aae2dea4。两次合并均核对了父提交和源树。#290 的推送运行被后续提交取代。#291 合入前两次托管门禁通过，主线运行 49644919881 暴露 D01 自建站名首尾空格与启动清洗竞态，保留失败原件。1c0f87c4a 在写入测试样本前严格等待初始化，保留整行回读断言，开发机和双审通过。未以旧版托管通过替代当前主线。

Cloud 主线在 73f79e6 之后依次合入 #68 9f8f74b、#67 f5e249f、#64 bcfebec，已核对合并双父和文件树。Android #297 配对 #64，91 个文件一致。没有切换生产。

| 任务 | 实际结果 | 后续 |
|---|---|---|
| H05 J23 #65 #69 | 扩展主线上的排班 b831120、内容 e96ced3 分别通过 638、627 项业务和各 10 项契约。首次数据库容器超时已记录，按收据恢复并串行复验，未残留测试容器 | 配对移动端合入与主线复验 |
| J11 J18 J20 J25 | 6cd0ed2cf 定向 1,149 项通过，单独 C19 1 项通过。对 b5b11b6 的 92 份契约字节一致 | 第二校只用合成包。现场位置、设备可用性、学校服务未签收 |
| J17 J19 J21 J22 | #292 办事、#293 宿舍、#294 设施、#295 组队、#296 自动化分别建草稿 | 另核对办事时间流、均摊名单变更拦截、设施到楼宇入口等最新提交，原草稿不能代表增量 |
| J28 全量回归 | f1adb12b8 通过 Android 和纯 JVM 构建测试，架构检查发现云端请求文件超过上限。d7b6f1a3d 拆出同包数据类，未放宽门禁 | 最新组合 8d0682ffd 验证中，组合不用于直接发布 |

四轮终验、真机、生产恢复和同包发行尚未完成。不得将中间候选的测试数相加作为最终覆盖数。

## 2026-12-16 04:20 交付进度

| 工作 | 门禁与审阅 | 下一步 |
|---|---|---|
| #290 f00e5e48 | 统一退座凭据核实，两位代理同意合入。开发机完整构建、截图、扫描和契约通过，复跑 3,630 项通过、1 项回环单独通过 | 核对两条托管任务和主线 |
| #66 账单 | 6f322a7 双审、开发机 556 项业务和 10 项契约、托管检查通过。合入 73f79e6，已确认双父、文件树及主线 CI | 历史部分退还仍留人工核对。未向外部钱包写入 |
| #64 扩展、#65 排班 | 0f311e7、e1f8fda 分别通过 589、571 项业务及各 10 项契约，组合 a6463f7 与 Android 633b5365 的 92 个契约文件一致 | 复核撤权、交接、双端旧版兼容。不能提前仅更新安卓副本 |
| #67 总览、#68 审计 | 70c6c65、dc3cf27 分别通过 565、563 项业务及各 10 项契约 | 缺少真实派发证据的失败必须继续区分，审计已新增跨月回读的独立断言 |
| 内容及目录 | 247a362 新增校区和更新条件，七项业务失败 | 核实到期缓存、覆盖、故障恢复及真实管理入口。移动端不能给空列表补默认竞赛 |
| J11、J17、J19 | 组合 2335a77e 已过安卓主构建，纯 JVM 发现自建档口被误过滤。08292991 已修，保留停业规则。机会中心保留换版前证书，待合并回归 | 开发机进程意外退出时保留原日志，以新运行标识重跑 |
| 其余在途 | 第二校、快递、地图、情景模拟、个人历史与独立权限验收继续按卡推进 | 测试包与代理截图不替代真实学校或真机验收 |

候选未切换生产、未创建发行标签或发布。沿用上一记录的工单公开操作边界。

## 2026-12-16 03:35 全量交付进展

| 工作 | 已有证据 | 尚缺 |
|---|---|---|
| J05 J07 H05 云端主线 | #61 214d265、#62 08e8215、#63 ce38516 已合入，现场业务分别 543、548、549 项及各 10 项契约通过 | 生产仍用旧包。恢复演练仅合成数据。本人支持能力不含跨账号代查 |
| J04–06 Android #290 | c32cd419 完整现场门禁通过。7e739e2f 追加三项修正，与 ce38516 的 C19 回环 1 项通过、10 次 HTTP 交互 | 重新完整构建、托管检查与双审 |
| J14 J23 云端 #64、#65 | e42266f 与 09b47e9 组合为 49efcca，579 项业务和 10 项契约通过。与 Android 99bfac74 的 92 个契约文件一致 | 扩展回退、安装状态读回与排班历史擦除待修，新增接口后重新配对 |
| J17 J21 J23 组合 | 99bfac74 的设置、设施、社区、组队定向及敏感信息检查通过。已修正群组类型导入和停用按钮可见性回归 | 跨设备、设备计时、另一校及真实身份待验。组合树只用于验证 |
| H05 运营 | 1798287 的 555 项业务和 10 项契约通过 | 任务终态、人工处理统计、退座证据及事件筛选需修正。审计、财务和内容职责仍待独立验收 |

声明、截图、接口对齐和单测均不直接签收实际业务。没有启动生产切换、发布、代签到、真实账务操作或公开工单回复。


## 2026-12-16 02:27 组合验证进展

主线基线仍为 Android 71036f79、Cloud e3f411b9。#290、#61 保持草稿，早期门禁记录不适用于后续改动。已将新增 #289 纳入主项，759 个回归主项、115 个专项及四轮复核清单尚未签收。未切换生产或发布客户端。

| 槽位 | 卡与分支（未另注时为 codex/cis-v2- 前缀） | 现场证据及下一步 |
|---|---|---|
| 主线程 | codex/cis-1215-s1day、codex/cis-1215-s1cloud，契约与同步、组合门禁 | 6984fbdd 和 7cbf88d 的 91 份契约逐字节一致，与对侧旧主线仍有差异；变更过期报价回执后需再次成对检查 |
| 1、3 | chaoxing、automation | 仅本人可见待办与截止提醒，四模板真实数据接线 |
| 2、4 | A01 A02 B03 B07 教务、擦除与提醒 | 7 项提醒失败源于测试档案复用。8d43a94d 数据库与提醒复跑通过，后续教务提交 b3305fa4 重跑中 |
| 5、8 | today、study | 查看学期与目标学期、选周和重叠课程、课程空间与一周复习 |
| 6、9 | H05 C03 财务、预约与恢复 | 3d9c35d 云端 512 项、契约 10 项通过。d898564 退款严格刷盘改动须重跑。C03 缺父计划意图旧夹具已修 |
| 7、10 | support、platform | 账号支持撤权、设备回读及发行证据绑定复核 |
| 集成 | batch 纳入 map、guide、team、inbox 等，cbatch 纳入 support、recovery | 3e802818 的 11 个 Android 模块定向通过；4dcac11 云端 506 项和契约 10 项通过。恢复工具 d76429f 两项故障回归通过，生产演练待做 |

独立审阅发现的跨云账号运单、擦除中教务回写、财务撤权、部分退款、停止持久性和发布审批证据均按阻断处理。所有新提交需要独立复核。先前组合仅用于验证，不得直接发布。保留失败日志与所有分支，修复后按新提交复验。其余进阶愿望、真实设备和未完成的后台职责继续保留。

## 2026-12-16 单次交付 v2 开工记录

已收到继续全量执行指示。第一阶段候选 Android #290（3e3efcd1）与 Cloud #61（1f2eb8d）待审阅、托管检查及顺序合入。双仓现场门禁均通过，Android 3562 项通过，另 1 项在同一对提交的 C19 联调实跑通过。Cloud 484 项与契约 10 项通过。生产未变更。

| 槽 | 当前范围 | 下一步 |
|---|---|---|
| 1–4 | 两仓第一阶段交叉审阅 | 消除阻断，继续个人数据、教务、插件及后台 |
| 5 | J20、J25 地图与回放 | 跨校、路线与楼层回归 |
| 6 | J22 组队日程 | 多人确认与本机补写 |
| 7 | J19 办事和机会 | 来源精度、申请及待办 |
| 8 | J16 收件箱 | 扫描原件、重试与可选 AI |
| 9 | J28 受控发行流程 | 发布前验证签名候选，主线程协调集成 |
| 10 | 独立质量复核 | 旅程与门禁缺口 |

未签收事项包括后台扩展及账号支持真实入口、设备证据、全量愿望、两轮回归和最终独立验收。新增 #289 学习通需求已登记，仅核对个人可见事项和提醒，不自动完成课程。下文为历史轮次记录。
> 本文件是阶段 S（已签收归档）与阶段 N（neon 接续执行）进度的唯一来源。每次派发、交回、阻塞、PR 创建、合并都必须立即更新，并经 PR 合入。
>
> 2026-12-05（Asia/Shanghai）**`v0.21.0` 发版后收尾治理、双仓 `secret-scan` 强化与工单执行进展（`USER-2026-12-05-POST-V0210`、`AUTO-054`）**：按用户对发版后 3 项收尾建议的确认指示「全部继续推进呗」推进完成阶段性收口：① 已清理两仓 5 条已合并临时远端分支及失效跟踪引用 `origin/pr-280`；完成 PR `#280` 历史提交 `8380c3fc` 暴露评估（确认仅含生产机备份/部署物理目录路径，零密码/Token/私钥/IP/账号，主线工作树已由 `519e54ff` 全脱敏），按 `AUTO-054` 严守 D8/D12 不改写 `main` 历史、不删改已发布 `v0.21.0` 标签；② 双仓 `tools/secret-scan` 路径门禁强化 PR 已全部合入并清理合并分支：新增 `server-physical-path` 规则封堵 `/var/backups`、`/root`、`/srv`、`/opt`（排除经 `path.posix.normalize` 规范化后的本机 Homebrew 路径及严格 RFC 3986 非 `file://` URL authority）并完成 ReDoS 线性裁剪修复（`trimTrailingDotsAndSlashes`，100 KB 耗时降至毫秒级），Android `history.mjs` 显式区分新旧规则版本以维持 R2 冻结快照 `cc2b0ffb` 等可复跑；Android [#286](https://github.com/yellowpeachxgp/day-in-school/pull/286)（最终 Head `c11e8423` → D8 Merge SHA `e9b9ad38ef1aa542262edd364cb0ae26e9babaf4`）通过 `<devbox>` `secrets`/自测/`history-selftest`（`cases=18`）/旧快照 `cc2b0ffb` 复跑/`8380c3fc` 6/6 拦截、托管 CI 4/4 与 D9 独立双审 `APPROVE` 合入，[Cloud #60](https://github.com/yellowpeachxgp/cloud-in-school/pull/60)（最终 Head `0bf9fbb8` → D8 Merge SHA `e3f411b9874b8e2350a8c67083f5e0b2b84cf84c`）通过 `<devbox>` `secrets`/自测/`cloud`（449/449 + PG 0004–0011 + `contract:check` 10/10）、托管 CI 2/2 与 D9 独立双审 `APPROVE` 合入，两仓 `main` 的 `tools/secret-scan/scan.mjs` 逐字节一致（blob SHA `dd4cad72c0175a5757fa1685e3a661135658a13f`，28,882 B）；③ 按 `USER-2026-12-05-POST-V0210` 与 `issue-replies.md` 已审草稿完成前 36 条历史 issue 的 GitHub 执行（新建 12 个自定义标签、完成 36 条公开回复与打标、按保守边界关闭 `#14`/`#17`/`#189` `completed` 与 `#20`/`#46` `not planned` 共 5 项、保留 31 项开启，完整审计摘要与评论链接见 `issue-replies.md` §6.1）；④ 对 `v0.21.0` 发布后新增的 4 条 issue（`#282`–`#285`）完成源码调研与 D13 回复草稿落盘（`issue-replies.md` §8，严守 D13 未执行任何 GitHub 公开写操作），随纯文档 PR [#287](https://github.com/yellowpeachxgp/day-in-school/pull/287)（`docs/cis-post-v0210-governance-and-triage`）同步归档至 `DECISIONS.md`、`issue-replies.md` 与 `TASKBOARD.md`。
>
> 2026-12-03 05:45（Asia/Shanghai）**Cloud 生产升级至 `cdd1b50a`、Android `v0.21.0` 正式签名发布并完成 11 项资产与证书一致性核验、Cloud PR `#59`/`#58` 合并全绿，已到达用户设定的停止点（待用户签收）**：在用户授权下，生产 Cloud 已由 Opus 于 `2026-12-03 04:57（+08）` 从 `ee8687d` 升级至 `cloud-in-school` `main` `cdd1b50a03d19cd93a4ee88cdab3d82eb996d138`（见 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md)，备份/版本目录以 `<prod-backup-dir>` / `<prod-release-dir>` / `<prod-deploy-root>` / `<prod-deploy-tarball>` 脱敏留证）；neon 于 `2026-12-02T21:08:03Z`（UTC）完成公网只读复核，确认 `GET /readyz` 返回 200 `READY_OK`（`0001_initial_campus_cloud`–`0011_plugin_security_foundation` 共 11 项迁移齐备、`redis_buffer.connected=true`）、`GET /api/v1/boards` 返回 501 `FEATURE_NOT_ENABLED`、`GET /api/v1/openapi.json` 显示 `registered_operations=182`（194 操作含 reserved 路由），且交接后全程未再触碰生产 Cloud。Android 仓方面，初版晨间交付报告与终态任务板已随 [#279](https://github.com/yellowpeachxgp/day-in-school/pull/279)（Head `171810fa` → D8 合并 SHA `4a48f040`）合入；发版 PR [#280](https://github.com/yellowpeachxgp/day-in-school/pull/280)（`release/v0.21.0`，Head `519e54ff` → D8 合并 SHA `50e8e8ff`）升级 `version.properties` 至 `0.21.0 / versionCode 2100`、更新 `RELEASE_NOTES.md` 并归档脱敏版 `v0.21.0-HANDOFF.md`，通过 `<devbox>` `android-full`（255s）与 `secrets`（0 findings）、托管 CI 4/4 全绿（[Run 46972906798](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46972906798)）及独立审阅 APPROVE 后合入，合入后 `main` push CI（[Run 46975092507](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975092507)）全绿；在 `50e8e8ff` 上创建附注标签 `v0.21.0`（Tag 对象 SHA `36e69ff7`），首跑 Run [46975221214](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975221214) 因 Robolectric Maven Central 瞬态 `HttpURLConnection` `IOException` 失败，严守红线未删 tag 重打，改用 `workflow_dispatch`（`tag_name=v0.21.0`）触发 [Run 46975933281](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975933281)（5m48s）全部步骤成功；[日在校园 v0.21.0（Android 12–16）](https://github.com/yellowpeachxgp/day-in-school/releases/tag/v0.21.0)（`isDraft=false`、`isPrerelease=false`、`publishedAt=2026-12-02T21:40:47Z`）全部 11 项资产齐全，实下载 `shasum -a 256 -c SHA256SUMS.txt` 双 APK 全 `OK`，`APK_SIGNATURE.txt` 核验 APK Signature Scheme v3、1 signer、RSA 2048 无 `CN=Android Debug`、证书 SHA-256 `5fbc46c4e19804ccb1b1fc795f29c91dd3fbbc590ed3509d3fb66cac4dcdd7e8` 与 `v0.20.23` 逐字节一致。Cloud 仓同步完成两项零运行代码变更的收尾维护 PR：[Cloud #59](https://github.com/yellowpeachxgp/cloud-in-school/pull/59)（测试时钟冻结修复，合并 SHA `62f9663a`）与 [Cloud #58](https://github.com/yellowpeachxgp/cloud-in-school/pull/58)（`docs/OPERATIONS.md` 0001–0011 迁移清单与脱敏运维/回滚补齐，合并 SHA `1a6524b3`），合入后 `cloud-in-school` `main` 托管 CI（[Run 46975284852](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46975284852)，1m0s）全绿（生产 Cloud 保持运行 `cdd1b50a` 未再变动）。本纯文档归档 PR（`docs/cis-v0210-release-record`）按 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) §2 第 6 步完成最终记录，全程继续严守 D13（零 GitHub issue 公开写操作）、不再触碰生产 Cloud、不推送 `v0.21.0` 以外标签与 D16 脱敏红线。
>
> 2026-12-02 18:10（Asia/Shanghai）**阶段 N 全量收口、R2 双人独立终验 100% 一致「全部通过」，`v0.21.0` 按 `AUTO-051` 暂停待用户部署 Cloud 后放行**：Wave 2 台账与 36 条草稿同步（[#274](https://github.com/yellowpeachxgp/day-in-school/pull/274) `db356b26`）与 Wave 3 `N-13c`（[#275](https://github.com/yellowpeachxgp/day-in-school/pull/275) `cc144a85`，全站无障碍深度收口、`ui-token-check --all-ui` CI 硬化、`file-line-gate/baseline.txt` 清零至 5 条阶段 S 非 UI 条目）均以 D8 merge commit 合入 `main`。阶段 N 第一轮终验（`cc144a85` / `cdd1b50a`，[#276](https://github.com/yellowpeachxgp/day-in-school/pull/276) `c29577c7`）所有产品/界面/CI 全绿，按零容错原则诚实拦截唯一阻断 `R0-6`（阶段 N 新增 204 张 PNG 的 `IDAT` 像素区碰撞未登记，0 源码命中/0 秘密泄漏）；经 [#277](https://github.com/yellowpeachxgp/day-in-school/pull/277)（`cc2b0ffb`）编程校验 CRC-32 补录 358 条 `image-data` 历史证据彻底闭环。随后**阶段 N 第二轮双人独立终验**（冻结对 Android `cc2b0ffb` / Cloud `cdd1b50a`，[#278](https://github.com/yellowpeachxgp/day-in-school/pull/278) 合并 SHA `0a04443e`）由 Primary 与 Secondary **100% 一致判定「全部通过」**（R0 7/7、454 XML / 3,458 单测 `0/0/0`、`0 FROM-CACHE`、43/43 迁移含 `V02023→V15` 10/10、Cloud 449/449 + PG 8/8、双仓 `contracts` 91/91、两仓托管 Attempt 1 双绿、两仓全史 `netNewOpen=0/0`、`file-line-gate` `0/0/0`、C01–C28 28/28、I43 28/28 含跨人逐字节一致双冷 OCI `e902c229...` & 双冷 APK `c5c0a395...`、界面与性能专项 6/6 含 `ui-token-check` 481/956 全 `0/0/0` 与 21 模块 630 PNG 0 diff）。同期于 `2026-12-02T10:00:33Z`（UTC）对生产 Cloud 执行最终公开只读复核，确认仍停留于 `ee8687d`（`/readyz` 仅迁移 `0001..0004`、`/api/v1/boards` 404、`openapi_ops=97`、`has_logout_precond=false`）。至此全部开发与双人终验已完工，[阶段 N 晨间交付报告](MORNING_REPORT_N.md) 与 [v0.21.0 发版说明草稿](release/v0.21.0-release-notes-draft.md) 已归档待合入，当前停在「**阶段 N 终验全部通过，`v0.21.0` 按 `AUTO-051` 暂停待用户签收并先部署 Cloud 后放行**」状态（零 Cloud 生产部署、零 `v*` 标签、零 GitHub issue 公开写操作）。
>
> 2026-12-01 21:50（Asia/Shanghai）交接：swe-2.1 与 GPT 的工作已结束，两仓没有在途阶段 S PR。用户指示 neon 接手剩余计划、回归和新版本发布，见 [neon 接手总览](NEON_TAKEOVER.md)。
>
> 2026-12-02 09:15（Asia/Shanghai）Wave 2 全量合入、3 项 CI 根治收口与 Wave 3 启动：`stage-31` 联调验收报告 PR（[#270](https://github.com/yellowpeachxgp/day-in-school/pull/270)，合并 SHA `115cccdb`）、阶段 N Wave 2 全部 9 张 UI 卡片（`N-08` `#261` `cba82ad3`、`N-09` `#262` `9d40ed8a`、`N-10` `#263` `40b9cc9f`、`N-12` `#264` `20e984fa`、`N-11` `#269` `60fb0e61`、`N-02b` `#267` `65664145`、`N-06` `#266` `374b583e`、`N-07` `#268` `05c2edbc`、`N-03` `#272` `3eba3abe`）以及 3 项测试稳定性/CI 根治卡（`#265` `919114d3`、`#271` `77b2b79e`、`#273` `a0c8cfd7`）均已以 D8 双父 merge commit 合入 Android `main`（最新 SHA `3eba3abe`），Cloud `main` 冻结于 `cdd1b50a`。至此 Wave 0 + Wave 1 + Wave 2 全部业务与界面精修卡已收口（`MainActivity.kt` 压至 993 行、`OnboardingFlowScreen.kt` 压至 482 行、`SettingsAcademicSection.kt` 压至 488 行），当前正式进入 **Wave 3 `N-13c`（全站无障碍收口、全仓 `ui-token-check` 0/0 终验与 `file-line-gate/baseline.txt` 收紧）与阶段 N 双人终验**。同期于 `2026-12-02T01:08:18Z` 对生产 Cloud 执行公开只读 GET 复核，确认仍停留于 `ee8687d`（`migrations_applied` 仅 `0001..0004`、`registered_operations: 97`、`/api/v1/boards` 返回 404、`has_logout_precond: false`），继续维持 `AUTO-051` 暂停 `v0.21.0` 打标闸门。
>
> 2026-12-02 07:20（Asia/Shanghai）Wave 1 全量合入、`stage-31` 联调验收与 Wave 2 全面推进：`stage-30` 文档 PR（[#252](https://github.com/yellowpeachxgp/day-in-school/pull/252)，合并 SHA `f833cba9`）与阶段 N Wave 1 全部 9 张 UI 卡片（`N-04b` `#251` `54106af4`、`N-05` `#253` `30554d7f`、`N-02e` `#254` `5c9ef2eb`、`N-02a1` `#255` `78ac93ae`、`N-02c` `#256` `463e0a80`、`N-02a2` `#257` `7979d961`、`N-02s` `#258` `43a12f36`、`N-02d` `#260` `2b4cd19a`、`N-04a` `#259` `bd01f8bb`）均已以 D8 双父 merge commit 合入 Android `main`（冻结 SHA `bd01f8bb`），Cloud `main` 冻结于 `cdd1b50a`。阶段 31（[stage-31](acceptance/stage-31/ACCEPTANCE.md)）在 `<devbox>` 对冻结对 `bd01f8bb` / `cdd1b50a` 完成全量联调验收：`android-full`（57 模块 3,114 项、38+38 Lint、双 APK、`dep-check` PASSED、`file-line-gate` **FAILED 0 / WARNING 0**）、单 worker 无缓存 22 模块单测 + 21 模块 Roborazzi（394 用例校验 393 张黄金图零差异、`V02023UpgradeToV15MigrationTest` 10/10）、`cis-c19`（1/1 零跳过）、双仓 `contracts`（91/91 零漂移）与 `secrets`（0 findings）全部实测通过；`ui-token-check --strict-a11y --no-exempt` 核验 Wave 1 全部 106 个 `/ui/` 文件（及触碰全部 130 个主源码 `.kt` 文件）0 err / 0 warn / 0 exempt，全仓默认 `/ui/` 从 `2,884` 降至 `740`（净降 74.34%），含扩展剩 `932` 100% 落在 Wave 2 预期范围（Android `bd01f8bb` 托管 push `46764783006` 因后续 `main` 推进并发取消单列留证）。Wave 2 全部 9 卡（`N-02b`、`N-03`、`N-06`、`N-07`、`N-08`、`N-09`、`N-10`、`N-11`、`N-12`）已全面推进，槽 10 归档 `stage-31` 文档 PR。
>
> 2026-12-02 05:10（Asia/Shanghai）波次 0 正式合入与 Wave 1 展开：第四轮 §14 双人终验（[#249](https://github.com/yellowpeachxgp/day-in-school/pull/249)，合并 SHA `c836fa7c`）、阶段 N 任务板建表（[#250](https://github.com/yellowpeachxgp/day-in-school/pull/250)，合并 SHA `19c50665`）与波次 0 集成列车 `train/cis-049` 全部 10 个前置 PR（`#236` `a5fb3c3b`、`#237` `00cc7345`、`#238` `2e63e348`、`#239` `b4b2316d`、`#242` `fc0e7d0e`、`#240` `8d65ea7f`、`#246` `cf22a892`、`#243` `f360df27`、`#244` `a45c3417`、`#245` `8614be31`）已全部以 D8 双父 merge commit 合入 Android `main`（`8614be31`），Cloud `main` 冻结于 `cdd1b50a`。阶段 30（[stage-30](acceptance/stage-30.md)）在 `<devbox>` 对 `8614be31` / `cdd1b50a` 完成全部主线联调门禁与波次 0 单 worker 无缓存实跑核验（`android-full` / `cloud` / 双仓 `contracts` / 双仓 `secrets` / `cis-c19` / `ui-token-check` 全过；Android `8614be31` 托管 push Attempt 1 `46740991107` 因 Maven Central HTTP 429 限流下载 Robolectric SDK 16 jar 失败单列留证）。Wave 1 全部 9 路 UI 分支已基于 `8614be31` 派发至槽 1–9，槽 10 归档 `stage-30` 文档 PR（已合入 `#252`）。
>
> 2026-12-02（Asia/Shanghai）阶段 S 正式签收与阶段 N 开工：Cloud W4-07 分页游标规范编码修复已通过独立审阅并实际合入（[Cloud #57](https://github.com/yellowpeachxgp/cloud-in-school/pull/57)，合并 SHA `cdd1b50a`）。第三轮 §14 终验（Android `3d82ff5c` / Cloud `cdd1b50a`）首验因 C12 切档 15s `ComposeTimeoutException` 未通过并归档（[#241](https://github.com/yellowpeachxgp/day-in-school/pull/241)，合并 SHA `87ba842a`）；随后 C12/C11 切档阻断修复（[#247](https://github.com/yellowpeachxgp/day-in-school/pull/247)，合并 SHA `37b51d5c`）与测试死锁/忙等修复（[#248](https://github.com/yellowpeachxgp/day-in-school/pull/248)，合并 SHA `d1bcbf6c`）依次合入 `main`。第四轮 §14 双人终验（冻结对 Android `d1bcbf6c` / Cloud `cdd1b50a`）由两位独立验收人 100% 一致通过（[#249](https://github.com/yellowpeachxgp/day-in-school/pull/249)，合并 SHA `c836fa7c`）。依 `USER-2026-12-01-NEON-TAKEOVER` 正式签收阶段 S 并进入阶段 N。
>
> 2026-12-01 05:15（Asia/Shanghai）。阶段 S 代码已合入两仓并冻结终验。Android main `1caffe1ff576a68f0f76fb118e4dc7931eed75d2`，Cloud main `f74fdbaeff7720de6c7648820b64f38942a9d630`。037 四笔已逐笔校验双父、源码树与开发机镜像。§14 与阶段 26 使用冻结对的首轮原件。首轮双人均判不通过，二验核对 35 项中的 34 项通过，唯一剩余阻断为 AC-35 OCI 生命周期夹具权限，R0-6 两处合成 T4 来源已核实。038 只纳 Cloud #55 的验收夹具修复，实合为 `993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44`。新终验对使用同一 Android，2026-12-01 06:46（Asia/Shanghai）冻结。

## 10 槽位状态

| 槽位 | 子代理 | 当前任务 | 分支或 PR | 开始时间 | 状态 | 阻塞项 |
|---|---|---|---|---|---|---|
| 1 | neon-w3-n13c（`xhigh`） | Wave 3 `N-13c` 全站无障碍收口、全仓 `ui-token-check --all-ui` CI 硬化与 `baseline.txt` 清零（D9 双审） | `feat/cis-n13c-a11y-baseline-closure` / [#275](https://github.com/yellowpeachxgp/day-in-school/pull/275) | 2026-12-02 | 已合并（`cc144a85`） | 待命（Wave 3 已清盘） |
| 2 | neon-w2-n11（`xhigh`） | `N-11` 室内导航与一日回放视觉/无障碍/截图基线 | `feat/cis-n11-map-indoor-day-replay` / [#269](https://github.com/yellowpeachxgp/day-in-school/pull/269) | 2026-12-02 | 已合并（`60fb0e61`） | 待命（阶段 N 已全部收口） |
| 3 | neon-w2-n03（`xhigh`） | `N-03` `#24` 教务设置项、`#12` 学期提示条精修与 `#22` 双弹窗 | `feat/cis-n03-academic-term-period-matrix` / [#272](https://github.com/yellowpeachxgp/day-in-school/pull/272) | 2026-12-02 | 已合并（`3eba3abe`） | 待命（阶段 N 已全部收口） |
| 4 | neon-w2-n06（`xhigh`） | `N-06` 收件箱 `UCR-002` 对照高亮、补日期防误落盘与截图迁移 | `feat/cis-n06-inbox-ui` / [#266](https://github.com/yellowpeachxgp/day-in-school/pull/266) | 2026-12-02 | 已合并（`374b583e`） | 待命（阶段 N 已全部收口） |
| 5 | neon-w2-n08（`xhigh`） | `N-08` 毕业进度、选课沙盘与课程空间/知识问答 UI | `feat/cis-n08-degree-sandbox-knowledge-ui` / [#261](https://github.com/yellowpeachxgp/day-in-school/pull/261) | 2026-12-02 | 已合并（`cba82ad3`） | 待命（阶段 N 已全部收口） |
| 6 | neon-w2-n09（`xhigh`） | `N-09` 组队找时间、宿舍协作与设施雷达 UI（含 `UCR-003`） | `feat/cis-n09-teamtime-dorm-facilityradar-ui` / [#262](https://github.com/yellowpeachxgp/day-in-school/pull/262) | 2026-12-02 | 已合并（`9d40ed8a`） | 待命（阶段 N 已全部收口） |
| 7 | neon-w2-n10（`high`） | `N-10` 办事导航与机会中心 UI 精修与首套截图基线 | `feat/cis-n10-procedures-opportunities-ui` / [#263](https://github.com/yellowpeachxgp/day-in-school/pull/263) | 2026-12-02 | 已合并（`40b9cc9f`） | 待命（阶段 N 已全部收口） |
| 8 | neon-w2-n12（`xhigh`） | `N-12` 插件管理页与声明式卡片渲染视觉规范（D9 双审） | `feat/cis-n12-plugin-and-uiruntime-ui` / [#264](https://github.com/yellowpeachxgp/day-in-school/pull/264) | 2026-12-02 | 已合并（`20e984fa`） | 待命（阶段 N 已全部收口） |
| 9 | neon-doc-closeout（`xhigh`） | `v0.21.0` 发版归档收口：按 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) §2 第 6 步同步 `TASKBOARD.md` 与 `MORNING_REPORT_N.md`（前序 [#279](https://github.com/yellowpeachxgp/day-in-school/pull/279) `4a48f040`、[#280](https://github.com/yellowpeachxgp/day-in-school/pull/280) `50e8e8ff`、`v0.21.0` 正式发布与 Cloud [#59](https://github.com/yellowpeachxgp/cloud-in-school/pull/59)/[#58](https://github.com/yellowpeachxgp/cloud-in-school/pull/58) 均已完成） | `docs/cis-v0210-release-record` | 2026-12-03 | 待审阅合并（纯文档发版归档 PR） | 已到达用户设定的停止点（待用户签收）；严守 D13/D16 与交接后不再触碰生产 Cloud |
| 10 | neon-slot10（`xhigh`） | 阶段 N R1（[#276](https://github.com/yellowpeachxgp/day-in-school/pull/276)）与 R2 双人独立终验（[#278](https://github.com/yellowpeachxgp/day-in-school/pull/278) `0a04443e`，Primary + Secondary 100% 一致全部通过） | `docs/cis-stage-n-r2-final-acceptance` / [#278](https://github.com/yellowpeachxgp/day-in-school/pull/278) | 2026-12-02 | 已合并（双人终验全部通过） | 待命（阶段 N 双人终验已闭环；生产 Cloud 已升级至 `cdd1b50a`，Android `v0.21.0` 已正式签名发布并核验完成，待用户签收） |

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
| W4-07 终验阻断 | Cloud 共同空闲投票分页游标规范 base64url 编码校验与测试稳定性 | Cloud | W4-07 | 无迁移 | R0-3、C15、C28 | 已实际合入 | neon（独立审阅 APPROVE） | fix/cis-w4-07-cursor-canonical | [Cloud #57](https://github.com/yellowpeachxgp/cloud-in-school/pull/57) | 9028bbbf | cdd1b50a | 在 `packages/availability/src/index.mjs` 的 `decodeBase64UrlSegment` 中拒绝非规范编码并补齐填充位确定性用例，不改 `contracts/`；Cloud 全量 449/449 零失败零跳过。原始第二轮首败原件保留。 [本轮原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/cloud/) |
| C19 首验夹具修复 | 内容包设置页合成 HTTPS 回环 | Android | W5-02 | — | R0-1、C19 | 夹具修复已实际合入 | Feynman、Carson、Rawls、Dalton | fix/cis-c19-fixture-host | [#233](https://github.com/yellowpeachxgp/day-in-school/pull/233) | d0182b64 | c8021ebf | 原首验超时证据保留。作者和独立现场实跑 1/1，043 用新实际 Cloud，现场与托管首轮通过。阶段 29 实际主线全量退出 0，C19 实跑 1/1。 [阶段 29](acceptance/stage-29.md) |
| 阶段 S 第三轮终验 | 冻结对 Android `3d82ff5c` / Cloud `cdd1b50a` 的 §14 零容错终验首验失败归档 | 两仓文档 | Cloud #57、#233 | — | R0、C01–C28 | 已实际合入（首验不通过归档） | neon（独立复审 APPROVE） | docs/cis-s-final-r3-acceptance | [#241](https://github.com/yellowpeachxgp/day-in-school/pull/241) | e991a2fe | 87ba842a | 按 §14.3 零容错判不通过：Cloud R0-3 449/449、R0-4、R0-5、R0-6、AC-35 双冷 OCI & 双冷 APK、AC-43 全通过；唯一实败为 `:app:testDebugUnitTest` `CourseSandboxAppNavigationTest#timetableEntryRunsOfflineSandboxAndOnlyRestoresDraftInItsProfile` 15s `ComposeTimeoutException`，已由 `#247` 根治。 |
| C12 切档阻断修复 | `XPeachBottomDock` Tab 无障碍语义补齐、C12/C11 切档导航回归竞态根治与跨档状态作用域收紧 | Android | 阶段 S 第三轮终验（#241） | 无迁移 | C12、C11 | 已实际合入 | neon（独立双审 APPROVE） | fix/cis-c12-sandbox-profile-switch | [#247](https://github.com/yellowpeachxgp/day-in-school/pull/247) | b15c4549 | 37b51d5c | 为 `XPeachBottomDock` 补齐 `Role.Tab`/`selected`/`OnClick` 语义与 `dockTestTag`，修复 `.pointerInput` 中断复位与 `HautCampusRootApp` 按 `(profileId, generation)` 绑定状态，消除原始坐标触摸绕过与 `DegreeAppNavigationTest` 同源竞态。 |
| 终验前置测试死锁修复 | 根治 `CourseArchiveCommitTest` AB-BA 死锁与课表/今日页耐用写测试忙等饿死（纯测试 3 文件） | Android | #247 | 无迁移 | C13、C04、C26 | 已实际合入 | neon（独立审阅 APPROVE） | fix/cis-test-deadlock-busywait | [#248](https://github.com/yellowpeachxgp/day-in-school/pull/248) | 626a9376 | d1bcbf6c | 仅改 3 个 JVM 单元测试文件，零生产代码/契约/Schema 变更：`CourseArchiveCommitTest` 读线程池升至 2 线程并改 `MutableStateFlow` 消除死锁与异常，`Timetable/TodayViewModelDurableWriteTest` 去除 `while (...) yield()` 100% CPU 忙等；双仓冻结 `main` 托管 CI 均 Attempt 1 全绿。 |
| 阶段 S 第四轮终验 | 冻结对 Android `d1bcbf6c` / Cloud `cdd1b50a` 的 §14 零容错双人终验与机读证据归档 | 两仓文档 | #247、#248、Cloud #57 | — | R0、C01–C28 | 已合并（双人 100% 一致通过，阶段 S 正式签收） | neon（双独立终验一致通过） | docs/cis-s-final-r4-acceptance | [#249](https://github.com/yellowpeachxgp/day-in-school/pull/249) | e9023ed9 | c836fa7c | 首验（`cafbd100`）与二验（`e9023ed9`）对 R0 7/7、C01–C28 28/28、I43 28/28 零失败零跳过零 `FROM-CACHE` 100% 一致通过（Android 2,755 项 / 208 图、Cloud 449/449 + PG 0004–0011 8/8、AC-35 双冷 OCI & 双冷 APK 逐字节一致、AC-43 8 步通过）；5 类真机/真校限定项单列 `DEVICE_TESTED 待用户`；依 `USER-2026-12-01-NEON-TAKEOVER` 正式签收阶段 S 并进入阶段 N。 [终验报告](acceptance/d1bcbf6c410c248017b5cddd64c76ab35518e7e1-cdd1b50a03d19cd93a4ee88cdab3d82eb996d138/ACCEPTANCE.md) |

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

## 阶段 N 卡片总表（neon）

> 执行依据：`docs/roadmap/MASTER_PLAN.md` §15、`docs/roadmap/AGENT_TASK_CARDS.md`（N-01–N-13）、`task-notes/campus/NEON_TAKEOVER.md` §4–§5 及 `DECISIONS.md`（`USER-2026-12-01-NEON-TAKEOVER`、`AUTO-051`–`AUTO-053`）。  
> 收口状态：阶段 S 第四轮 §14 双人终验（`d1bcbf6c` / `cdd1b50a`，PR `#249` `c836fa7c`）已签收归档；阶段 N 波次 0（`#250` + `train/cis-049` 10 PR + `stage-30` `#252`）、Wave 1 全部 9 PR + `stage-31` `#270`、Wave 2 全部 9 PR + 3 项 CI 根治卡（`#265/#271/#273`）、文档同步 PR `#274`、Wave 3 `N-13c`（`#275` `cc144a85`）、阶段 N R1 诚实不通过归档（`#276`）、PNG CRC-32 历史证据补录（`#277` `cc2b0ffb`）、**阶段 N R2 双人独立终验（`#278` `0a04443e`，Primary + Secondary 100% 一致「全部通过」）**、初版晨间交付报告（`#279` `4a48f040`）与 `v0.21.0` 发版 PR（`#280` `50e8e8ff`）均已以 D8 双父 merge commit 合入 Android `main`；用户授权后生产 Cloud 已由 Opus 升级至 `cdd1b50a` 并经 neon 公网只读复核确认，Android `v0.21.0`（Tag SHA `36e69ff7`）已通过 Run [46975933281](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975933281) 正式签名发布并核验 11/11 资产与证书逐字节一致，Cloud 收尾维护 PR `#59`（`62f9663a`）与 `#58`（`1a6524b3`）亦已合入且 `main` 托管 CI（Run `46975284852`）全绿（生产 Cloud 保持运行 `cdd1b50a` 未再变动）。当前已到达用户设定的停止点，停在待用户签收状态（详见 [MORNING_REPORT_N.md](MORNING_REPORT_N.md)）。全程严守 D5、D8、D9、D13、D16 与 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) 交接红线。

| 卡 | 内容 | 仓库 | 依赖 | 编号分配 | 能力 | 状态 | 子代理 | 分支 | PR | 结果 SHA | 合并 SHA | 阻断项 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 阶段 N 任务板建表 | `[W0/治理]` 签收阶段 S 第四轮双人终验，建表阶段 N 任务板并记录 `AUTO-051`–`AUTO-053` | Android 文档 | `#249` | — | C25 | 已合并 | neon | docs/cis-stage-n-taskboard-init | [#250](https://github.com/yellowpeachxgp/day-in-school/pull/250) | 2184dd2a | 19c50665 | 前置于波次 0 10 PR 合入 `main` |
| N-13a | `[W0]` 阶段 N 设计 token 与无障碍静态检查脚本（`tools/ui-token-check/`，5 文件；默认 98 `/ui/` 实测 2,816 strict err / 2,806+10w；含扩展 12 文件共 3,110 err / 10w） | Android `tools/` | 阶段 S 第四轮签收 | — | C25 | 已合并 | neon（独立复审 APPROVE） | feat/cis-n13a-ui-token-check | [#236](https://github.com/yellowpeachxgp/day-in-school/pull/236) | 610226dd | a5fb3c3b | Wave 0 顺序 1（`train/cis-049`）；stage-30 Node 22 自测 14/14 通过 |
| D13 回复草稿（v0.21.0） | `[W0/D13]` 补全 `v0.21.0` 候选基线全部 36 条 OPEN GitHub issue 回复草稿（`task-notes/campus/issue-replies.md`） | Android 文档 | 阶段 S 第四轮签收 | — | — | 已合并 | neon（独立审阅 APPROVE） | docs/cis-issue-replies-v0210 | [#237](https://github.com/yellowpeachxgp/day-in-school/pull/237) | 3376e39c | 00cc7345 | Wave 0 顺序 2（`train/cis-049`）；严格遵守 D13：仅草稿，stage-30 核验 36/36 OPEN issue 集合 100% 匹配，用户确认前严禁执行公开写操作 |
| v0.20.23 Room 10→15 专项测试 | `[W0/发版门禁]` 线上已发布版 `v0.20.23`（`0ca750f3`，Room v10）覆盖升级至 Room v15 无损迁移专项测试 | Android | 阶段 S 第四轮签收 | 无新迁移（仅 `src/test/**`） | R0-2 C26 C27 | 已合并 | neon（D9 迁移类双审全通） | test/cis-v02023-room10-to-15-upgrade | [#238](https://github.com/yellowpeachxgp/day-in-school/pull/238) | 7ed42b1d | 2e63e348 | Wave 0 顺序 3（`train/cis-049`）；不改 `HautDatabase.kt` 与 `schemas/**`；stage-30 单 worker 实跑 `V02023UpgradeToV15MigrationTest` 10/10 全通 |
| 构建依赖对齐（1/2） | `[W0]` 11 个业务模块 `build.gradle.kts` 补齐 Roborazzi、Compose UI 测试、`forkEvery = 10` 与 `:core:designsystem` | Android | 阶段 S 第四轮签收 | — | C25 | 已合并 | neon（独立复审 APPROVE） | chore/cis-stage-n-roborazzi-test-deps | [#239](https://github.com/yellowpeachxgp/day-in-school/pull/239) | 5acbf737 | b4b2316d | Wave 0 顺序 4（`train/cis-049`）；与 `#242` 零重叠；PR 正文 D16 脱敏阻断已关闭 |
| 构建依赖对齐（2/2） | `[W0]` 其余 6 个业务模块 `build.gradle.kts` 补齐测试依赖与 `forkEvery = 10`（17/17 `feature/*` 全对齐） | Android | 阶段 S 第四轮签收 | — | C25 | 已合并 | neon（独立审阅 APPROVE） | chore/cis-stage-n-build-deps-part2 | [#242](https://github.com/yellowpeachxgp/day-in-school/pull/242) | a50fb4e7 | fc0e7d0e | Wave 0 顺序 5（`train/cis-049`）；stage-30 核验 17/17 `feature/*` 与 21/21 `verifyRoborazziDebug` 全部对齐实跑通过 |
| UCR-001 / UCR-002 | `[W0]` §15 状态层修订：UCR-001（`AutomationUiState.latestDryRun` + `ClearDryRun`）与 UCR-002（`InboxProposalUiModel.sourceSpans` 透传） | Android | 阶段 S 第四轮签收 | 无迁移 | C08 C09 | 已合并 | neon（§15 D9 双审全通） | feat/cis-ucr-001-002-state-layer | [#240](https://github.com/yellowpeachxgp/day-in-school/pull/240) | a268f489 | 8d65ea7f | Wave 0 顺序 6（`train/cis-049`）；stage-30 实跑 12/12 + 5/5 全通；已解锁 `N-05`、`N-06` |
| UCR-003 | `[W0]` §15 状态层修订：旧版 Cloud `404 Route not found:` / `501` 优雅降级（W4 三端 + W5 内容包目录）与 W4-12 E2EE 启用前只读探活（`GET /api/v1/sync/devices`） | Android | 阶段 S 第四轮签收 | 无迁移 | C07 C14 C15 C16 C17 C19 | 已合并 | neon（§15 D9 双审全通） | feat/cis-ucr-003-cloud-graceful-degrade | [#246](https://github.com/yellowpeachxgp/day-in-school/pull/246) | 08e98890 | cf22a892 | Wave 0 顺序 7（`train/cis-049`）；严格保留 W0-11 fail-closed（`AUTO-047`、`AUTO-051`）；stage-30 全套 UCR-003 测试实跑通过；已解锁 `N-04a`、`N-02e`、`N-09` |
| N-01 | `[W0]` 设计 token 与组件库：拆分 `HautTheme.kt`（2,992→396 行）为 tokens / theme / components；统一 `ProvenanceBadge`（7+1）、`CampusStateView`（9+1）与 `CampusPreviewHarness`（18 PNG） | Android | 阶段 S 第四轮签收、`N-13a` | — | C25 | 已合并 | neon（独立双审全通） | feat/cis-n01-designsystem-tokens | [#243](https://github.com/yellowpeachxgp/day-in-school/pull/243) | d5470e43 | f360df27 | Wave 0 顺序 8（`train/cis-049`）；stage-30 单 worker 实跑 13+18+8 全通；已解锁 Wave 1/2 |
| 阶段 N 性能基准 | `[W0/终验基准]` 新增 JVM/Robolectric 首帧组合、长列表多帧滑动、主题/200% 字号切换重组性能基准测试 | Android | 阶段 S 第四轮签收 | — | C25 | 已合并 | neon（独立审阅 APPROVE） | test/cis-stage-n-perf-benchmark | [#244](https://github.com/yellowpeachxgp/day-in-school/pull/244) | f0752dcd | a45c3417 | Wave 0 顺序 9（`train/cis-049`）；stage-30 单 worker 实跑 4/4（10 指标），诚实标明 `ENV=devbox-robolectric-jvm`；Macrobenchmark 列 `DEVICE_TESTED` 待用户（`AUTO-053`） |
| N-13b | `[W0]` 五款桌面小组件 + 切档占位深色模式修复、48dp 热区无障碍语义与浅/深/200% Roborazzi 基线补齐（`widget/*` 独立收口） | Android | 阶段 S 第四轮签收 | — | C26 | 已合并 | neon（独立复审 APPROVE） | feat/cis-n13b-widgets-a11y-dark | [#245](https://github.com/yellowpeachxgp/day-in-school/pull/245) | 5f4accd2 | 8614be31 | Wave 0 顺序 10（`train/cis-049`）；stage-30 单 worker 实跑 9+8+15+23 与 30 图零回归；桌面拖拽/真机字号列 `DEVICE_TESTED` 待用户 |
| stage-30 | `[W0/联调验收]` 波次 0 集成列车 `train/cis-049` 合入后 `main` 全量联调验收（`8614be31` / `cdd1b50a`） | 两仓文档 | 波次 0 10 PR、`#249`、`#250` | — | R0-2 C07–C09 C14–C17 C19 C25–C28 | 已合并 | neon-slot10（`xhigh`） | docs/cis-stage-30-acceptance | [#252](https://github.com/yellowpeachxgp/day-in-school/pull/252) | 2c890150 | f833cba9 | `<devbox>` `android-full`（2,881 项、38+38 Lint、双 APK）、单 worker 无缓存 21 模块 Roborazzi（241 图 0 diff）、`cis-c19`（1/1 零跳过）、`cloud`（449+10）、双仓 `contracts`/`secrets` 与 `ui-token-check` 全通；Android 托管 A1 `46740991107` 因 Maven 429 失败单列。 [stage-30](acceptance/stage-30.md) |
| N-04b | `[W1]` 导入器（`feature/importer` 拆分至 `ui/`、Token 化与浅/深/200% 三套截图基线补全，1→5 `/ui/` 文件，68→0 err） | Android | Wave 0（`N-01`、`N-13a`、`#239/#242`） | — | C04 C25 C26 | 已合并 | neon-w1-n04b（`high`） | feat/cis-n04b-importer-ui | [#251](https://github.com/yellowpeachxgp/day-in-school/pull/251) | 79d1dc84 | 54106af4 | 包根 `ImporterScreen.kt`（21 行）保持签名 100% 兼容；stage-31 无缓存实跑 Roborazzi 15/15 + 语义 7/7；`ui-token-check` 0/0/0 |
| N-05 | `[W1]` 自动化：可视化规则编辑器、模板库、`UCR-001` 试运行结构化结果面板、运行记录（1→10 `/ui/` 文件，36→0 err） | Android | Wave 0（`N-01`、`UCR-001`、`N-13a`、`#239/#242`） | — | C08 | 已合并 | neon-w1-n05（`xhigh`） | feat/cis-n05-automation-ui | [#253](https://github.com/yellowpeachxgp/day-in-school/pull/253) | 328c9fc8 | 30554d7f | 消费 `latestDryRun` + `ClearDryRun` 并挂 `ProvenanceBadge(SIMULATED)`；stage-31 无缓存实跑 Roborazzi 18/18 + 语义 12/12；`ui-token-check` 0/0/0 |
| N-02e | `[W1]` 设置二级页全集（网络/主题/数据/更新 + 云账号 + 快递 + 专注 + 内容包含 `UCR-003` Unsupported 态；`ParcelHubScreen.kt` 1,468→415 行；328→0 err） | Android | Wave 0（`N-01`、`UCR-003`、`N-13a`、`#239/#242`） | — | C19 C25 C26 | 已合并 | neon-w1-n02e（`xhigh`） | feat/cis-n02e-settings-secondary-pages | [#254](https://github.com/yellowpeachxgp/day-in-school/pull/254) | 08af8c05 | 5c9ef2eb | `ContentPackCatalogScreen` 接入 `CampusViewState.Unsupported` 且 0/0/0；`CloudBrowserLogin` 签名完好；stage-31 无缓存实跑 21+4+5 全通 |
| N-02a1 | `[W1]` 今日与课表主视图 UI（`N-02a` 拆分前半；`today` 12 文件 + `timetable` 主视图 8 文件，清零 5 条 a11y 警告，零触碰 `#22` 双弹窗） | Android | Wave 0（`N-01`、`N-13a`、`#239/#242`） | — | C01 C04 C25 C26 | 已合并 | neon-w1-n02a1（`xhigh`） | feat/cis-n02a1-today-timetable-ui | [#255](https://github.com/yellowpeachxgp/day-in-school/pull/255) | e5a8091f | 78ac93ae | stage-31 无缓存实跑 Today 11+8+7 与 Timetable 11+8+5 全通；已解锁 `N-03` |
| N-02c | `[W1]` 设置校园生活服务（图书馆馆藏与选座 / 空教室 / 宿舍电费 / 学校中心；`AutomatedLibrarySeatBookingWorkbench.kt` 1,521→523 行；361 err/2w→0/0） | Android | Wave 0（`N-01`、`N-13a`、`#239/#242`） | — | C19 C25 C26 | 已合并 | neon-w1-n02c（`xhigh`） | feat/cis-n02c-settings-campus-services | [#256](https://github.com/yellowpeachxgp/day-in-school/pull/256) | 9fa1a738 | 463e0a80 | 模拟演练标注 `SIMULATED`（守 D1）；清零 `LibraryCatalogScreen` 2 条 a11y；stage-31 无缓存实跑 18+5 全通；促成 `file-line-gate` WARNING 清零 |
| N-02a2 | `[W1]` 学业与校园地图户外 UI（`N-02a` 拆分后半；`CampusMapScreenContent.kt` 1,684→106 行，抽离 `GradesTermMismatchBanner.kt` 119 行，零触碰室内/回放） | Android | Wave 0（`N-01`、`N-13a`、`#239/#242`） | — | C02 C25 C26 | 已合并 | neon-w1-n02a2（`xhigh`） | feat/cis-n02a2-grades-map-outdoor-ui | [#257](https://github.com/yellowpeachxgp/day-in-school/pull/257) | aa9d9b59 | 7979d961 | stage-31 无缓存实跑 Grades 12+9+7 与 MapOutdoor 14+5 全通；促成 `file-line-gate` WARNING 清零；已解锁 `N-03` 与 `N-11` |
| N-02s | `[W1]` 设置主页与根壳（`SettingsScreen` 481 行、`root/home/ui`、`ProfileComponents`、`SyncHistoryDialog`，136→0 err） | Android | Wave 0（`N-01`、`N-13a`、`#239/#242`） | — | C05 C25 C26 | 已合并 | neon-w1-n02s（`xhigh`） | feat/cis-n02s-settings-root-home | [#258](https://github.com/yellowpeachxgp/day-in-school/pull/258) | ca92ffc5 | 43a12f36 | 独占 `strings_settings_root.xml`；stage-31 无缓存实跑 12+6 全通；`ui-token-check` 0/0/0 |
| N-02d | `[W1]` 设置校园社区集市与动态（`hub/ui` + `moments/ui`，412→0 err） | Android | Wave 0（`N-01`、`N-13a`、`#239/#242`） | — | C18 C25 C26 | 已合并 | neon-w1-n02d（`xhigh`） | feat/cis-n02d-settings-community-moments | [#260](https://github.com/yellowpeachxgp/day-in-school/pull/260) | 165f4c27 | 2b4cd19a | 严守 D2（`feature/**/ui/` 零 `CommunityForumPort`/`DisabledForumPort` 入口）；stage-31 无缓存实跑 12+7 全通 |
| N-04a | `[W1]` 全局搜索、变更历史抽屉与加密备份恢复向导（`feature/search` 含 `SearchMaterialRoute` + `settings/root/backup` 含 `UCR-003` 降级态，69→0 err） | Android | Wave 0（`N-01`、`UCR-003`、`N-13a`、`#239/#242`） | — | C05 C06 C07 C27 | 已合并 | neon-w1-n04a（`xhigh`） | feat/cis-n04a-search-and-backup-ui | [#259](https://github.com/yellowpeachxgp/day-in-school/pull/259) | 6f8bf4b5 | bd01f8bb | 接入 `CampusViewState.Unsupported` 与 `CampusStateView`；stage-31 无缓存实跑 Search 14+8+7 与 Backup 3+9+8 全通；守 D3/D16 |
| stage-31 | `[W1/联调验收]` Wave 1 全部 9 卡合入后 `main` 全量联调验收（`bd01f8bb` / `cdd1b50a`） | 两仓文档 | Wave 1 9 卡、`#252` | — | R0-2 C01 C02 C04–C08 C18 C19 C25–C28 | 已合并 | neon-slot10（`xhigh`） | docs/cis-stage-31-acceptance | [#270](https://github.com/yellowpeachxgp/day-in-school/pull/270) | 0be3b092 | 115cccdb | `<devbox>` `android-full`（57 模块 3,114 项、38+38 Lint、双 APK、`file-line-gate` FAILED 0/WARNING 0）、单 worker 无缓存 22 模块单测 + 21 模块 Roborazzi（394 用例 / 393 图 0 diff、`V02023UpgradeToV15MigrationTest` 10/10）、`cis-c19`（1/1 零跳过）、双仓 `contracts`（91/91）/`secrets`（0 findings）与 Wave 1 106 `/ui/`（130 主源码）`ui-token-check` 0/0/0 全通；托管 `46764783006` 并发取消单列。 [stage-31](acceptance/stage-31/ACCEPTANCE.md) |
| CI 根治（Today 并发冷读） | `[W2/CI根治]` 根治 `TodayViewModelDurableWriteTest` 清理核对候选后的 DataStore 并发冷读超时（纯测试 1 文件） | Android | Wave 1 合入 | 无迁移 | C04 C25 | 已合并 | neon | test/cis-today-durable-write-flake-fix | [#265](https://github.com/yellowpeachxgp/day-in-school/pull/265) | e0ba6118 | 919114d3 | 仅改 `TodayViewModelDurableWriteTest.kt`，消除 DataStore 并发冷读偶发超时 |
| N-08 | `[W2A]` 毕业进度看板与「查看依据」、选课沙盘与方案对比、课程空间与复习计划/知识问答（`degree` + `selectionsandbox` + `knowledge`，6 文件，106 err） | Android | Wave 1 合入 | — | C10 C11 C12 C13 | 已合并 | neon-w2-n08（槽 5，`xhigh`） | feat/cis-n08-degree-sandbox-knowledge-ui | [#261](https://github.com/yellowpeachxgp/day-in-school/pull/261) | 0e32f7c4 | cba82ad3 | 独占 3 模块 `strings_*.xml`；隔离毕业进度 `LazyColumn` 键空间并区分原文引文与模型补充（D1/D3） |
| N-09 | `[W2A]` 组队找时间、宿舍空间（账本、值日、报修）、设施雷达地图图层（含 `UCR-003` Unsupported 降级态，9 文件，143 err / 1w） | Android | Wave 1、`UCR-003` | — | C14 C15 C16 C17 | 已合并 | neon-w2-n09（槽 6，`xhigh`） | feat/cis-n09-teamtime-dorm-facilityradar-ui | [#262](https://github.com/yellowpeachxgp/day-in-school/pull/262) | ead21e46 | 9d40ed8a | 独占 3 模块 `strings_*.xml`；清零 `FacilityRadarScreen` 18dp 热区，分歧态并列展示，补齐 `UCR-003` 降级基线 |
| N-10 | `[W2A]` 办事导航与机会中心（`feature/procedures` + `feature/opportunities`，3 文件，75 err） | Android | Wave 1 合入 | — | C20 C21 | 已合并 | neon-w2-n10（槽 7，`high`） | feat/cis-n10-procedures-opportunities-ui | [#263](https://github.com/yellowpeachxgp/day-in-school/pull/263) | 5ba68d69 | 40b9cc9f | 独占 2 模块 `strings_*.xml`；补齐 `Opportunities` 首套截图基线，修复错误态动作与搜索聚焦，守 D1 三态标示 |
| N-12 | `[W2A]` 插件管理页与声明式卡片渲染视觉规范（`core/ui-runtime` + `feature/settings/plugin`，按 #43 扩充，4 文件，53 err） | Android | Wave 1 合入 | — | C22 | 已合并 | neon-w2-n12（槽 8，`xhigh`，D9 双审） | feat/cis-n12-plugin-and-uiruntime-ui | [#264](https://github.com/yellowpeachxgp/day-in-school/pull/264) | f95ec72b | 20e984fa | 独占 `strings_settings_plugin.xml` / `strings_ui_runtime.xml`；保留 49 图硬锁与 I43 护栏，通过 200% 矮视口弹窗滚动验证 |
| N-11 | `[W2A]` 室内导航与一日回放（`feature/map/ui/indoor` + `replay/ui`，9 文件，195 err / 1w） | Android | Wave 1（`N-02a2`） | — | C23 C24 | 已合并 | neon-w2-n11（槽 2，`xhigh`） | feat/cis-n11-map-indoor-day-replay | [#269](https://github.com/yellowpeachxgp/day-in-school/pull/269) | 49ad545c | 60fb0e61 | 独占 `strings_map_indoor_replay.xml`；清零 `BuildingIndoorMapDialog` 42dp 热区与裸 `"UNVERIFIED"`（改 `ProvenanceBadge`）并录制基线 |
| N-02b | `[W2A]` App 宿主壳层（`MainActivity` 1,487→993 行，抽离 `XPeachBottomDock` 与浮层）与新手引导拆分（`OnboardingFlowScreen` 1,727→482 行；2 文件，159 err） | Android | Wave 1 合入 | — | C25 C26 | 已合并 | neon-w2-n02b（槽 1，`xhigh`，D9 双审） | feat/cis-n02b-app-shell-onboarding | [#267](https://github.com/yellowpeachxgp/day-in-school/pull/267) | 693db66d | 65664145 | 独占 `strings_app_shell.xml`；未碰 `InboxScreenScreenshotTest`、`AppGraph` 与 `baseline.txt`；已解锁 `N-13c` 移除 `OnboardingFlowScreen` 旧基线条目 |
| N-06 | `[W2A]` 收件箱：`UCR-002` 原文与抽取对照高亮、逐字段修正、补充日期、`InboxShareReceiverActivity` 清理 + 迁移清理 `:app` 旧 `InboxScreenScreenshotTest`（4 文件，53 err） | Android | Wave 1、`UCR-002` | — | C09 | 已合并 | neon-w2-n06（槽 4，`xhigh`） | feat/cis-n06-inbox-ui | [#266](https://github.com/yellowpeachxgp/day-in-school/pull/266) | f299298b | 374b583e | 完成 `:app` 旧收件箱截图测试与 3 PNG 迁移；修正跨日凌晨区间与归一化 token 精确匹配；缺原日期禁猜测落盘 |
| CI 根治（选课沙盘跨线程竞态） | `[W2/CI根治]` 根治 `CourseSandboxAppNavigationTest` 的 `SnapshotStateObserver` 跨线程竞态（纯测试 1 文件） | Android | `#266` | 无迁移 | C12 C25 | 已合并 | neon | test/cis-sandbox-nav-flake-fix | [#271](https://github.com/yellowpeachxgp/day-in-school/pull/271) | b199adc8 | 77b2b79e | 仅改 `CourseSandboxAppNavigationTest.kt`，消除 Robolectric 下跨线程快照观测竞态 |
| CI 根治（SecureKey 快照隔离） | `[W2/CI根治]` 根治 `SecureKeyInputTest` 污染 Robolectric Compose 快照调度导致的 `AppNotIdleException`（纯测试 1 文件） | Android | `#271` | 无迁移 | C10 C25 | 已合并 | neon | test/cis-settings-securekey-snapshot-isolation-fix | [#273](https://github.com/yellowpeachxgp/day-in-school/pull/273) | 4adab425 | a0c8cfd7 | 仅改 `SecureKeyInputTest.kt`，隔离 Compose 快照调度避免污染后续设置模块测试 |
| N-07 | `[W2B]` AI 服务配置页与发送预览页（`feature/settings/ai/ui`，3 文件，20 err） | Android | Wave 1 合入、`#273` | — | C10 C27 | 已合并 | neon-w2-n07（槽 9，`xhigh`，D9 双审） | feat/cis-n07-ai-service-ui | [#268](https://github.com/yellowpeachxgp/day-in-school/pull/268) | 4012a8c9 | 05c2edbc | 独占 `strings_settings_ai.xml` 与 `AiServiceScreenTest.kt`；严守 D3（HTTPS、发送前预览、不泄露/不播报 Key） |
| N-03 | `[W2A]` `#24` 教务设置项（`SettingsAcademicSection.kt` 1,283→488 行）、`#12` 学期提示条精修（`GradesTermMismatchBanner.kt`）与 `#22` 节次编辑器/实践课排课矩阵（3+1 文件，125 err / 1w） | Android | Wave 1（`N-02a1`/`N-02a2`） | — | C01 C02 C03 | 已合并 | neon-w2-n03（槽 3，`xhigh`） | feat/cis-n03-academic-term-period-matrix | [#272](https://github.com/yellowpeachxgp/day-in-school/pull/272) | 5820cbcb | 3eba3abe | 独占 3 份 `strings_*_n03/academic.xml`；实现批量平移与 TalkBack 步进/调序按钮，录制 `#22` 7 张 + `#24` 6 张 Roborazzi 基线；Wave 2 全部收官 |
| Wave 2 文档同步与草稿校准 | `[W2/文档]` 同步 Wave 2 全量合入台账并按实码逐项校准 `issue-replies.md` 全部 36 条 OPEN issue 回复草稿（D13 仅草稿） | Android 文档 | Wave 2 全量合入（`3eba3abe`） | — | C25 | 已合并 | neon | docs/cis-stage-n-wave2-sync-and-replies | [#274](https://github.com/yellowpeachxgp/day-in-school/pull/274) | 3a537aa0 | db356b26 | 校准 `#12`/`#22`/`#24`/`#31`/`#36`/`#37`/`#39`/`#42`/`#43` 实码入口与降级口径；零 GitHub 公开写操作 |
| N-13c | `[W3]` 全站无障碍深度收口（`XPeachIconButton`/`XPeachFeedbackBanner`/`XPeachSearchField` 48dp 热区 + 4 主题 WCAG AA 守护）、`ui-token-check --all-ui` CI 硬化、`baseline.txt` 清零收紧（16→5 条非 UI）、清理 `SettingsThemeRouteSection` 142 行死 import 与同步 11 模块 196 张基线 | Android | Wave 1 + Wave 2 + `N-13b` 全部已合入（`3eba3abe`） | — | C25 C26 | 已合并 | neon-w3-n13c（槽 1 单槽独占，`xhigh`，D9 双审） | feat/cis-n13c-a11y-baseline-closure | [#275](https://github.com/yellowpeachxgp/day-in-school/pull/275) | a46e41ec | cc144a85 | `ui-token-check` 自测 15/15、`--all-ui` 481 文件 & 非设计系统 956 文件（含 `--no-exempt`）全 `0/0/0`；`file-line-gate` 1,672 文件 `FAILED 0 / WARNING 0 / INFO 0` |
| 阶段 N 第一轮终验 | `[W3/R1 终验]` 冻结成对 SHA `cc144a85` / `cdd1b50a` 的零容错首验报告与机读证据归档 | 两仓文档 | `N-13c`（`#275`） | — | R0、C01–C28 | 已合并（诚实不通过归档） | neon（独立首验） | docs/cis-stage-n-final-acceptance | [#276](https://github.com/yellowpeachxgp/day-in-school/pull/276) | 1bf819a0 | c29577c7 | 业务/界面/性能/CI 全绿，唯一阻断 `R0-6` 阶段 N 新增 204 张 PNG 的 `IDAT` 证据未登记（净增 +90 组 / +358 次，0 源码命中/0 秘密泄漏），已由 `#277` 闭环。 [R1 报告](acceptance/cc144a85-cdd1b50a/ACCEPTANCE.md) |
| R0-6 阶段 N PNG 证据补录 | `[W3/证据闭环]` 编程校验 204 张阶段 N 新增 PNG（243 blob）CRC-32 与 `IDAT` 偏移区间，补录 358 条 `image-data` 历史证据（531→889 条） | Android `tools/` | `#276` | 无迁移 | C25 C27 | 已合并 | neon（D9 双审全通） | chore/cis-secret-scan-stage-n-png-evidence | [#277](https://github.com/yellowpeachxgp/day-in-school/pull/277) | a6e09e37 | cc2b0ffb | 纯证据文件变更（零产品/测试/PNG 修改），使 `R0-6` 相对 R4 基线同密钥逐指纹 `netNewOpenGroups=0, netNewOpenCount=0` |
| 阶段 N 第二轮双人终验 | `[W3/R2 双人终验]` 冻结成对 SHA `cc2b0ffb` / `cdd1b50a` 从 R0 全量冷重跑 + 双人独立复核（Primary + Secondary）与机读证据归档 | 两仓文档 | `#277`（`cc2b0ffb`） | — | R0、C01–C28 | 已合并（**双人 100% 一致全部通过**） | neon（双独立终验一致通过） | docs/cis-stage-n-r2-final-acceptance | [#278](https://github.com/yellowpeachxgp/day-in-school/pull/278) | d4085c95 | 0a04443e | R0 7/7（454 XML / 3,458 单测 `0/0/0`、`0 FROM-CACHE`、43/43 迁移含 `V02023` 10/10、Cloud 449/449 + PG 8/8、双仓 `contracts` 91/91、两仓托管 A1 双绿、两仓全史 `0/0`、`file-line-gate` `0/0/0`）、C01–C28 28/28、I43 28/28（跨人逐字节一致双冷 OCI `e902c229...` & 双冷 APK `c5c0a395...`）、界面与性能 6/6（`ui-token-check` 481/956 全 `0/0/0`、21 模块 630 PNG 0 diff、32 套件 348 语义、12 组双人视觉抽检、10 项性能对比 `ENV=devbox-robolectric-jvm`）全通；真机 6 大类单列 `DEVICE_TESTED 待用户`。 [首验](acceptance/cc2b0ffb-cdd1b50a/ACCEPTANCE.md) · [复核](acceptance/cc2b0ffb-cdd1b50a/SECOND-REVIEW.md) |
| 阶段 N 晨间交付报告与发版草稿 | `[W3/收口]` 编写初版最终 `MORNING_REPORT_N.md`、同步终态 `TASKBOARD.md` 并校准归档面向用户的 `v0.21.0-release-notes-draft.md` | Android 文档 | `#278`（`0a04443e`） | — | C25 | 已合并 | neon-doc-closeout | docs/cis-morning-report-n | [#279](https://github.com/yellowpeachxgp/day-in-school/pull/279) | 171810fa | 4a48f040 | 纯文档 3 文件 PR，过 `<devbox>` `secrets`（0 findings）后以 D8 `--merge` 合入 |
| v0.21.0 发版闸门 | `[W3/发版]` 升级 `version.properties`（`0.21.0` / `versionCode 2100`）、更新 `RELEASE_NOTES.md` 顶部发版说明并归档脱敏版 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md)；Cloud 生产升级至 `cdd1b50a` 后合入、打标并正式签名发布 | Android | 阶段 N R2 双人终验全通（`#278`）、`#238`、Cloud 生产升级 `cdd1b50a` 复核确认 | — | R0-2 C26 | **已发布（正式签名 Release 已核验）** | Opus（Cloud 生产部署与 PR 创建） / neon（复核、合入、打标与 Release 核验） | release/v0.21.0 | [#280](https://github.com/yellowpeachxgp/day-in-school/pull/280) | 519e54ff | 50e8e8ff | 生产 Cloud 已于 `2026-12-03 04:57 (+08)` 从 `ee8687d` 升级至 `cdd1b50a`（neon 于 `2026-12-02T21:08:03Z` 公网只读复核 `/readyz` 200 `READY_OK` 11 迁移齐备 & `redis_buffer.connected=true`、`/api/v1/boards` 501 `FEATURE_NOT_ENABLED`、`/api/v1/openapi.json` `registered_operations=182` / 194 ops）；PR `#280` 过 `<devbox>` `android-full`（255s）与 `secrets`（0 findings）、托管 CI 4/4（[Run 46972906798](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46972906798)）及独立审阅 APPROVE 以 `--merge` 合入，合后 `main` push CI（[Run 46975092507](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975092507)）全绿；附注 tag `v0.21.0`（`36e69ff7` → `50e8e8ff`），首跑 [Run 46975221214](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975221214) 因 Robolectric Maven Central 瞬态 `HttpURLConnection` `IOException` 失败未删 tag，改 `workflow_dispatch`（`tag_name=v0.21.0`）触发 [Run 46975933281](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46975933281)（5m48s）全绿；[Release v0.21.0](https://github.com/yellowpeachxgp/day-in-school/releases/tag/v0.21.0)（`2026-12-02T21:40:47Z`）11/11 资产齐全，双 APK `shasum -a 256 -c SHA256SUMS.txt` 全 `OK`，`APK_SIGNATURE.txt` 核验 Scheme v3、1 signer、RSA 2048 无 `CN=Android Debug`、证书 SHA-256 `5fbc46c4e19804ccb1b1fc795f29c91dd3fbbc590ed3509d3fb66cac4dcdd7e8` 与 `v0.20.23` 逐字节一致 |
| Cloud 测试时钟冻结修复 | `[W3/Cloud 收尾]` 纯测试修复 `tests/future-plan-flow.test.mjs`（`+12/-8`，冻结模拟时钟避免随真实日期超 7 天过期，零弱化业务断言、零改动生产代码与契约） | Cloud | [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) §1 | 无迁移 | C26 C28 | 已合并 | neon（独立审阅 APPROVE） | test/cis-future-plan-flow-clock-fix | [Cloud #59](https://github.com/yellowpeachxgp/cloud-in-school/pull/59) | 3c016ed6 | 62f9663a | `<devbox>` `CIS_REQUIRE_POSTGRES_MIGRATIONS=1` `cloud` 449/449 + PG 0004–0011 8/8 + `contract:check` 10/10 全绿、`secrets` 0 命中、独立审阅 APPROVE、托管 CI 全绿后以 D8 `--merge` 合入；不触碰生产 Cloud（生产维持 `cdd1b50a`） |
| Cloud 运维文档 0011 补齐 | `[W3/Cloud 收尾]` 补齐 `docs/OPERATIONS.md` 的 SQL 0001–0011（22 文件）迁移清单、`/readyz` 核验、`RELEASE_COMMIT`、四服务说明与脱敏升级/回滚红线 | Cloud 文档 | `Cloud #59`、[v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) §1 | — | C28 | 已合并 | neon（独立审阅 APPROVE） | docs/cis-operations-0011-update | [Cloud #58](https://github.com/yellowpeachxgp/cloud-in-school/pull/58) | cbf1bc56 | 1a6524b3 | `<devbox>` `secrets` 0 命中、于 `#59` 合入后以 D8 `--merge` 合入；合入后 `cloud-in-school` `main`（`1a6524b3`）托管 CI（[Run 46975284852](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46975284852)，1m0s）全绿；两 PR 均为纯测试与文档变更、生产 Cloud 维持 `cdd1b50a` 未再变动 |
| v0.21.0 发版归档收口 | `[W3/发版归档]` 按 [v0.21.0-HANDOFF.md](release/v0.21.0-HANDOFF.md) §2 第 6 步同步 `TASKBOARD.md` 与 `MORNING_REPORT_N.md`（归档 Cloud `cdd1b50a` 生产核验、Android `#279`/`#280`、`v0.21.0` Release 11 项资产/签名证书一致与 Cloud `#59`/`#58`） | Android 文档 | `#280`（`50e8e8ff`）、`v0.21.0` Release、`Cloud #59`/`#58` | — | C25 | 已合并 | neon-doc-closeout | docs/cis-v0210-release-record | [#281](https://github.com/yellowpeachxgp/day-in-school/pull/281) | 3186e738 | 01c6f8a2 | 纯文档 2 文件收口，经 `<devbox>` `secrets`（0 findings）后以 D8 `--merge` 合入；严守 D13/D16 与交接后不再触碰生产 Cloud |
| 发版后分支清理与 `8380c3fc` 安全评估 | `[发版后收尾]` 清理两仓 5 条已合并临时远端分支及 `origin/pr-280` 失效跟踪引用；核查 `#280` 历史提交 `8380c3fc` 暴露面并记录 `AUTO-054`（严守 D8/D12，不改写 `main` 历史与 `v0.21.0` 标签） | 两仓 | `#281`（`01c6f8a2`）、`USER-2026-12-05-POST-V0210` | — | C25 C27 | 已完成 | 主代理 | — | — | — | — | 确认 `8380c3fc` 仅含生产机物理目录路径，零密码/Token/私钥/IP/账号，主线工作树已由 `519e54ff` 全脱敏；结论写入 `DECISIONS.md` `AUTO-054` |
| 双仓 `secret-scan` 路径门禁强化 | `[发版后安全加固]` 双仓 `tools/secret-scan/scan.mjs` 新增 `server-physical-path` 规则（封堵 `/var/backups`、`/root`、`/srv`、`/opt`，排除规范化本机 Homebrew 路径与非 `file://` URL authority）及 ReDoS 线性裁剪修复（`trimTrailingDotsAndSlashes`，100 KB 耗时降至毫秒级），两仓 `main` `scan.mjs` 逐字节一致（blob SHA `dd4cad72c0175a5757fa1685e3a661135658a13f`，28,882 B）；Android `history.mjs` 显式区分新旧规则版本以维持 R2 冻结快照 `cc2b0ffb` 等可复跑 | 两仓 `tools/` | `AUTO-054`、`USER-2026-12-05-POST-V0210` | 无迁移 | C25 C27 | 已双仓合并 | 安全门禁与工具子代理 | 两仓 `chore/cis-secret-scan-server-paths`（已清理） | Android [#286](https://github.com/yellowpeachxgp/day-in-school/pull/286)；[Cloud #60](https://github.com/yellowpeachxgp/cloud-in-school/pull/60) | Android `c11e8423`；Cloud `0bf9fbb8` | Android `e9b9ad38ef1aa542262edd364cb0ae26e9babaf4`；Cloud `e3f411b9874b8e2350a8c67083f5e0b2b84cf84c` | Android `#286` 过 `<devbox>` `secrets`/自测/`history-selftest`（`cases=18`）/旧快照 `cc2b0ffb` 复跑/`8380c3fc` 6/6 拦截、托管 CI 4/4 与 D9 独立双审 `APPROVE`；Cloud `#60` 过 `<devbox>` `secrets`/自测/`cloud`（449/449 + PG 0004–0011 + `contract:check` 10/10）、托管 CI 2/2 与 D9 独立双审 `APPROVE`；双仓以 D8 `--merge` 合入且合并分支已清理 |
| 前 36 条已审 issue 公开执行（D13） | `[发版后工单执行]` 按用户确认 `USER-2026-12-05-POST-V0210` 执行 `issue-replies.md` 前 36 条已审草稿：新建 12 个自定义标签、完成 36 条公开回复与打标、按保守边界关闭 `#14`/`#17`/`#189`（`completed`）与 `#20`/`#46`（`not planned`）共 5 项、31 项保持开启 | Android GitHub Issues | `#281`（`01c6f8a2`）、`USER-2026-12-05-POST-V0210` | — | C25 | 已完成 | 主代理 | — | — | — | — | 全部 36 条公开评论链接与最终状态审计归档至 `issue-replies.md` §6.1；对新增 `#282`–`#285` 严格零写操作 |
| 发版后治理决策与 `#282`–`#285` D13 调研草稿 | `[发版后文档]` 同步更新 `DECISIONS.md`（`AUTO-054` / `USER-2026-12-05-POST-V0210`）、`issue-replies.md`（36 条执行审计摘要 §6.1 + `#282`–`#285` 源码核查与 D13 草稿 §8）及 `TASKBOARD.md` 发版后收尾台账（含 `#286` / Cloud `#60` 已合入终态） | Android 文档 | `#281`（`01c6f8a2`）、`#286`（`e9b9ad38`）、`Cloud #60`（`e3f411b9`）、`USER-2026-12-05-POST-V0210` | — | C25 | 待审阅合并（纯文档 PR） | 安全门禁与工具子代理 | `docs/cis-post-v0210-governance-and-triage` | [#287](https://github.com/yellowpeachxgp/day-in-school/pull/287) | — | — | 纯文档 3 文件 PR，已同步 `#286` / Cloud `#60` 合入终态并经新版 `scan.mjs`（blob `dd4cad72...`）只读复核 0 findings（推送后经 `<devbox>` `secrets` 门禁校验）；未对 `#282`–`#285` 执行任何 GitHub issue 公开写操作，待用户按 D13 确认 |

## 更新规则

1. 「依赖」中的卡合入 `main` 前，后续卡不得开工；例外必须写入 `DECISIONS.md`。
2. PR 创建后填入 PR 链接；开发机门禁通过后填结果 SHA；主代理合并后填合并 SHA。
3. 损坏、阻塞或返工必须写明具体条件；等待构建槽、CI 或依赖不算空闲。
4. 本任务板同时覆盖阶段 S（第四轮 §14 双人终验已通过并依 `USER-2026-12-01-NEON-TAKEOVER` 正式签收归档）与阶段 N（`N-01`–`N-13c`、UCR 与发版门禁）；严格遵守 D4 与列车合并顺序。
