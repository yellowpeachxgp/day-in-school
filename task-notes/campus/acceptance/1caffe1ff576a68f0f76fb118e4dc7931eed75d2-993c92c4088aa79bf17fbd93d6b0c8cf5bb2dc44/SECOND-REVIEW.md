# 阶段 S §14 第二轮独立终验复核

**§14 结论为不通过。** 首验 Android 标准门禁的 C19 Compose 超时和首验 Cloud 标准门禁的 W4-07 分页失败均为原始退出 1。二验两项实际首轮通过和 AC-35 的恢复分别保留。阶段 N 关闭。

- Android main `1caffe1ff576a68f0f76fb118e4dc7931eed75d2`，源码树 `aa83e9c37891ddc579753d91e769ab8a810bab2f`。
- Cloud main `993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44`，源码树 `2e90c62fa5ac39e7f0566668275c5b355b093a52`。
- 契约树两仓均为 `6a71a3abfe6ec0e760ff8444903e55b3957115d2`，共 91 文件。开始前与结束后两处 main 和二验专属 ref 均精确匹配。结束核对 UTC `2026-11-30T23:15:22Z`。
- 首验原件 [第二轮首验](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/)。二验索引 [35 + 28 条逐项机器记录](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/second-review.jsonl)。

## 独立实跑和原退出

时间为 12 月 1 日北京时间。测试和构建使用 umask 0002，受限证据归档使用 077。

| 范围 | 启动 → 结束 | 原退出与实跑计数 | 原件与命令 |
|---|---|---|---|
| R0-3 严格 Cloud | 07:03:37 → 07:04:26 | 0，48 秒，448/448、契约 10/10、跳过 0。0004–0011 的 8 段真实 PostgreSQL。进程内回环护栏启用，PG 容器、临时对象和迁移收据残留均 0 | [正式门禁命令](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/r0-3/command.txt) · [TAP 与清理](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/r0-3/) |
| Android 八模块，独立覆盖迁移和隐私 | 07:05:45 → 07:13:46 | 0，481 秒，949/949，132 份 JUnit。跳过 0，构建缓存命中 0，单个 Gradle 进程，17 张图相同。C19 回环实际 10 条事件 | [八模块命令](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/android-quick/command.txt) · [JUnit、截图及缓存](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/android-quick/) · [C19 回执](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/c19/) |
| AC-35 Cloud 冷 OCI | 07:13:49 → 07:14:10 | 构建 A/B 0/0，实物启动 0，夹具白名单 0，生命周期首轮 0，残留容器 0 | [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/ac35-cloud/) · [实际执行命令](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/ac35-cloud/executed.sh) |
| R0-6 双仓全史 | 重型窗口前完成 | Android 原退出 1，2,092 提交，7,514/7,514 路径＋对象，534/534 规则事件。Cloud 原退出 1，463 提交，1,562/1,562 路径＋对象，535/535 规则事件 | [正式命令、原退出及匿名归属](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/r0-6/) |

二验全部重型槽于 **07:14:10** 释放。

Android 模块实跑数为 database 352、vault 145、ai 26、ai-android 29、settings 157、campusservices 61、school-packages 141、app 38。C19 两个必需输入均由冻结 Cloud 合成 HTTPS 会话准备，设置页用例实跑，且旧首验的超时 XML 独立可见。

### AC-35 产物与会话

- Cloud 两个空构建槽按同冻结提交归档，B 注入两份签名合成 ZIP，分置三个排除目录。两份 OCI tar 同批 SHA-256 均为 `8a98655cdebc3caf02bc7c4887267da7ab019c33a7671b984c5de51606ad97fd`，manifest 和实际归档逐字节相同。
- 从实际 B 载入 OCI，以只读 rootfs、network none 执行。实际运行加载 2 个参考插件，独立第二发布者走安装、使用、更新审批、停用/重开、回滚、卸载与旧会话隔离，留下 15 条 HTTP 生命周期收据，宿主输入摘要前后一致。[实物生命周期](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/ac35-cloud/runtime-lifecycle.json)。
- Android 同 SHA 的 A/B 冷 Debug APK 各 168,630,830 字节，重读 SHA-256 `dd8ee72544d626a472e3bb654e50f6ff34f888965a213ec8a3c30bf631e10768`。App 的第二发布者生命周期用例由本轮八模块独立执行。[同 SHA 冷 APK 证据](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/prep/same-android-cold-apk.json)。
- 两验窗口各自的 OCI A/B tar 都相等。跨窗口 tar 摘要不同，逐成员对照只有 `index.json` 的 `io.containerd.image.name` 导出注解变化，manifest、配置与层相同。两套原 tar 均独立保留。[跨窗口字节差异](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/ac35-cloud/cross-window-audit.json)。

### R0-6 匿名归属

- 两仓扫描器规则、白名单及匿名分组与上轮独立核查相同。Cloud 新可达对象为两份验收帮助器，净新增待分类 0。原退出分别归档，不重试求绿。[二验归属摘要](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/r0-6/comparison.json)。
- 用户批准停用的四组 26 次作为已决历史风险单列。阶段 17 同一合成负例，阶段 19 独立核过的 PNG、课表和 Cloud 进程内合成请求分别保留。两处 T4 与已批准组各自独立，后继文档保留合成负例上下文。旧 BYOK 历史来源按已决范围留交接。[上一对独立全史归属](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/r0-6/) · [T4 上下文原件](campus://artifacts/cis-r06-final-t4-context.4h119zd_/)。

## 首验中断范围

首验 Android clean 退出 0，现场 android-full 退出 1。137 份 JUnit 共 838 项，837 过、1 超时、0 跳过。纯 JVM 后段未启动，双 Lint 与 Debug/Release APK 无完成原件；六张早期比对有摘要，完整 Roborazzi 校验缺证。Cloud 普通门禁 447/448，8 段 PG 测试仍有 TAP，普通门禁内部 contract:check 未进入，两次独立正式 contracts 原退出 0/0。首验 AC-35 冷构建与实物运行原退出 0。

按已固定用例索引，首验缺 122 个不同 Android 见证，在 63 条中共引用 160 次。下表的缺口统计用 Gradle 执行记录核对，首验排入命令清单的模块仅表示计划。二验补到的原件与首验缺口分列。[首验失败及范围原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/first-readback/)。

## 35 项回归与能力

逐项判定中 8 条本轮证据闭合，27 条有首验实际失败或必需证据缺口。缺口按本轮执行范围归档。每个原始测试名、命令、JUnit/TAP 和截图指针可按编号在机器记录查找。

| 编号 | 本轮判定 | 首验覆盖及中断范围 | 二验实做或复核 |
|---|---|---|---|
| R0-1 | 不通过 | android-full 1；C19 超时，双 Lint、双 APK、纯 JVM 后段及完整比对缺证 | 首验 clean 0，android-full 1。ContentPackSettingsLoopbackTest 超时，双 Lint、两类 APK、纯 JVM 后段与完整截图比对未到执行点。二验八模块结果用于本轮专项。 [原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/gate.log) |
| R0-2 | 通过 | v4 起点至 v15 及 v6 发布版/重开共 13 项；原件另核保真和回滚 | v4–v14 各起点、正式旧 v6、v15 重开 13 项，另核保真逐表摘要、事务中断回滚、重复打开。 Android 20 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/android-quick/command.txt) |
| R0-3 | 不通过 | 索引见证 Android 0/0，Cloud 7/7；W4-07 实败；普通门禁内契约段未到 | 首验普通严格 Cloud 447/448，W4-07 分页失败，普通门禁内的 contract:check 未进入。二验全量及契约段首轮 0。 Cloud 10 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/r0-3/command.txt) |
| R0-4 | 通过 | 索引见证 Android 0/0，Cloud 3/3；两个正式 contracts 0/0 | 两首验正式 contracts 原退出 0/0。二验重新回读相同契约树和 91 文件，Cloud TAP 核对保留端点返回 501。 Cloud 3 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/prep/freeze.json) |
| R0-5 | 通过 | 两份真实 main 托管 push A1 成功 | 最终双 main 的精确 push 托管流水线首次尝试均成功。 [原件](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46514737254) |
| R0-6 | 通过 | 双全史原退出 1/1，匿名已决归属 | 两独立全史均保留原退出 1。匿名分组及规则与已审原件一致，待分类净新增 0。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/r0-6/android/) |
| R0-7 | 不通过 | 索引见证 Android 9/13，Cloud 6/6；缺 4 个（:core:academic-protocols:test, :core:school-packages:test, :widget:common:testDebugUnitTest） | 首验缺四款小组件完整图与连锁快照、九协议完整合同，二验专项覆盖的学校包/预约不补齐这两块。 Android 16 见证，Cloud 6 见证。 [原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/gate.log) |
| C01 | 通过 | 索引见证 Android 3/3，Cloud 0/0 | 冻结首验课中进度和节拍会话原件可定位。 |
| C02 | 通过 | 索引见证 Android 3/3，Cloud 0/0 | 冻结首验学期自动推进、手动锁定和考试学期过滤原件齐全。 Android 2 见证。 |
| C03 | 不通过 | 索引见证 Android 2/4，Cloud 0/0；缺 2 个（:core:domain:test, :core:vault:testDebugUnitTest） | 首验缺用户时段编辑等已固定见证。二验补到数据库迁移/用户覆盖的部分场景。 Android 2 见证。 |
| C04 | 不通过 | 索引见证 Android 2/8，Cloud 0/0；缺 6 个（:core:timeline:test, :widget:common:testDebugUnitTest） | 统一投影、ICS 去重和小组件快照见证有缺口。 |
| C05 | 不通过 | 索引见证 Android 1/5，Cloud 0/0；缺 4 个（:core:domain:test, :core:vault:testDebugUnitTest） | 二验覆盖审计流水和撤销相关数据库见证，当前双窗口仍缺跨旧功能回归见证。 Android 4 见证。 |
| C06 | 不通过 | 索引见证 Android 0/5，Cloud 0/0；缺 5 个（:core:vault:testDebugUnitTest, :feature:search:testDebugUnitTest） | 二验有部分搜索数据/入口见证；首验缺实际全局搜索页面、会话和路由见证。 Android 2 见证。 |
| C07 | 不通过 | 索引见证 Android 1/7，Cloud 4/4；缺 6 个（:core:guide-android:testDebugUnitTest, :core:vault:testDebugUnitTest） | 二验专项通过，合成备份清空恢复、坏输入和 E2EE 等直接断言实跑。首验缺 Vault 恢复和 E2EE 客户端任务。 Android 20 见证，Cloud 4 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/android-quick/command.txt) |
| C08 | 不通过 | 索引见证 Android 0/7，Cloud 0/0；缺 7 个（:core:automation-android:testDebugUnitTest, :core:automation:test, :feature:automation:testDebugUnitTest） | 首验缺自动化引擎、模板、外发箱、过时数据和编辑器见证。 |
| C09 | 不通过 | 索引见证 Android 2/9，Cloud 0/0；缺 7 个（:core:inbox-android:testDebugUnitTest, :core:inbox:test, :feature:inbox:testDebugUnitTest） | 首验及二验已覆盖的分享接缝与擦除之外，缺导入、抽取、确认和更新的 Android 见证。 Android 2 见证。 |
| C10 | 不通过 | 索引见证 Android 2/7，Cloud 0/0；缺 5 个（:core:ai-android:testDebugUnitTest, :core:ai:test, :core:inbox-ai:test, :core:knowledge:testDebugUnitTest） | 二验专项通过，默认关闭、禁止自动化、按身份加密、预览同意、撤销清零和低层真实客户端竞态均实跑。首验缺 AI 核心/端侧任务。 Android 37 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/android-quick/command.txt) |
| C11 | 不通过 | 索引见证 Android 1/7，Cloud 0/0；缺 6 个（:core:academic-plan:test, :core:degree:testDebugUnitTest, :feature:degree:testDebugUnitTest） | 首验仅定位到已固定的部分数据见证，毕业进度 UI、算法和依据链仍无当前执行原件。 Android 1 见证。 |
| C12 | 不通过 | 索引见证 Android 1/8，Cloud 0/0；缺 7 个（:core:selectionsandbox:test, :core:solver:test, :feature:selectionsandbox:testDebugUnitTest） | 沙盘正常入口及求解/无解夹具未覆盖，未用旧场补证。 Android 1 见证。 |
| C13 | 不通过 | 索引见证 Android 1/11，Cloud 0/0；缺 10 个（:core:knowledge:testDebugUnitTest, :feature:knowledge:testDebugUnitTest） | 当前窗口没有课程资料问答、权限会话、发送前预览跨层和资料原件等完整见证。 Android 1 见证。 |
| C14 | 不通过 | 索引见证 Android 1/5，Cloud 7/7；缺 4 个（:core:community:test, :feature:dorm:testDebugUnitTest, :feature:teamtime:testDebugUnitTest） | Cloud 群组用例可复核；Android 群组快照、加入控制及各入口见证缺失。 Android 1 见证，Cloud 7 见证。 |
| C15 | 不通过 | 索引见证 Android 0/6，Cloud 7/7；缺 6 个（:core:timeline:test, :feature:teamtime:testDebugUnitTest） | 首验普通 Cloud 的分页测试实际失败；Android 共同时间、调课提示与旧计划见证亦有缺口。 Cloud 7 见证。 [原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/cloud/gate.tap.log) |
| C16 | 不通过 | 索引见证 Android 0/4，Cloud 4/4；缺 4 个（:feature:dorm:testDebugUnitTest） | Cloud 账本和确认用例可复核；Android 记账、金额、重新确认和会话见证有缺口。 Cloud 4 见证。 |
| C17 | 不通过 | 索引见证 Android 0/7，Cloud 1/1；缺 7 个（:core:facility:test, :feature:facilityradar:testDebugUnitTest） | Cloud 相关用例在原件，Android 地图筛选、类型过期及提醒见证未覆盖。 Cloud 1 见证。 |
| C18 | 不通过 | 索引见证 Android 0/2，Cloud 3/3；缺 2 个（:core:community:test） | 两次 Cloud 保留端点原件可复核；首验 Android 默认关闭/无入口的固定契约护栏未覆盖。 Cloud 3 见证。 |
| C19 | 不通过 | 索引见证 Android 2/4，Cloud 7/7；缺 2 个（:core:school-packages:test）；C19 loopback 原始超时 | 首验实际 ContentPackSettingsLoopbackTest 超时。二验同一入口通过，实际合成 HTTPS 请求有独立回执。 Android 11 见证，Cloud 7 见证。 [原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml) |
| C20 | 不通过 | 索引见证 Android 1/7，Cloud 0/0；缺 6 个（:core:guide-android:testDebugUnitTest, :feature:procedures:testDebugUnitTest） | 首验缺办事页面、材料进度、地图跳转、失效来源和条件分支的 Android 见证。 |
| C21 | 不通过 | 索引见证 Android 0/6，Cloud 0/0；缺 6 个（:core:guide-android:testDebugUnitTest, :core:guide:test, :feature:opportunities:testDebugUnitTest） | 首验缺机会清单、资格规则及进度的 Android 见证。 |
| C22 | 不通过 | 索引见证 Android 2/4，Cloud 5/5；缺 2 个（:core:school-packages:test, :core:ui-runtime:testDebugUnitTest） | AC-35 恢复；阶段 1 已逐条复核。插件渲染、六槽、官方示例和失败安全的当前 Android 全套见证缺失，按 I43 28 条附表逐项判断。 Android 22 见证，Cloud 14 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/ac35-cloud/evidence.jsonl) |
| C23 | 不通过 | 索引见证 Android 1/4，Cloud 0/0；缺 3 个（:core:campus-graph:test） | 试点包、跨层路线图与旧图迁移的 Android 见证有缺口。 |
| C24 | 通过 | 索引见证 Android 4/4，Cloud 0/0 | 冻结首验一日回放和两课表对比固定见证可定位。 |
| C25 | 不通过 | 标准全量中止，完整工程护栏无绿灯原件 | 本轮未取得 android-full 全部专项的成功回执，行数/依赖/脚本的正式现场组合没有闭合。 [原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/gate.log) |
| C26 | 不通过 | 索引见证 Android 15/24，Cloud 7/7；缺 9 个（:core:academic-protocols:test, :core:domain:test, :core:school-packages:test, :widget:common:testDebugUnitTest） | Cloud W0-11 与二验 Android 合成调度/绑定有原件，R0-7、四小组件及 W0-10/旧用例集合仍缺证。 Android 21 见证，Cloud 7 见证。 [原件](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/gate.log) |
| C27 | 不通过 | 索引见证 Android 7/10，Cloud 7/7；缺 3 个（:core:ai:test, :core:vault:testDebugUnitTest, :feature:inbox:testDebugUnitTest） | 二验专项通过，已覆盖各实际擦除链、账号缓存隔离、凭据/Cookie/AI Key 的备份/日志护栏及 Cloud 物理删除。首验相应 Vault、AI 见证未执行。 Android 46 见证，Cloud 7 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/android-quick/command.txt) |
| C28 | 通过 | 索引见证 Android 0/0，Cloud 7/7 | 两条契约门禁和新树一致证据齐全，双向路由与错误码、幂等、授权以及示例的 TAP 可定位。 Cloud 7 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/r0-3/tap-cases.jsonl) |

## I43 28 项

有本轮闭合原件 19 条，有首验缺口或双端覆盖不足 9 条。AC-11–24 逐条核安全断言。AC-20–22 的 Android 原验收护栏或 JUnit 缺席，二验实跑结果单列。AC-35 产物和双方第二发布者生命周期的本轮证据闭合。

| 编号 | 本轮判定 | 首验覆盖及中断范围 | 二验实做或复核 |
|---|---|---|---|
| AC-01 | 通过 | 索引见证 Android 0/0，Cloud 2/2 | 两个示例和 CLI 模板 Schema 当前 Cloud 契约/测试原件。 Cloud 4 见证。 |
| AC-02 | 不通过 | 索引见证 Android 0/1，Cloud 2/2；缺 1 个（:core:school-packages:test） | 二验 Android 解析器与当前 Cloud SDK/Schema 同一夹具可对照；首验未执行该 Android 模块。 Android 7 见证，Cloud 4 见证。 |
| AC-03 | 不通过 | 索引见证 Android 1/2，Cloud 1/1；缺 1 个（:core:school-packages:test） | 二验核六槽的 Android SDK/矩阵用例；首验 Android 纯 JVM 固定对比未运行。 Android 4 见证，Cloud 2 见证。 |
| AC-04 | 通过 | 索引见证 Android 0/0，Cloud 3/3 | Cloud 两内置参考插件及移除公钥的错误报告均有本轮原件。 Cloud 3 见证。 |
| AC-05 | 通过 | 索引见证 Android 0/0，Cloud 1/1 | CLI、槽位和权限文档与代码的本轮脚本断言。 Cloud 2 见证。 |
| AC-11 | 通过 | 索引见证 Android 1/2，Cloud 1/1；缺 1 个（:core:ui-runtime:testDebugUnitTest） | 同一 Cloud 升级中待权限确认、授予量和生效版本两人均实到；Android 对应安装/本地回归见专项。 Android 3 见证，Cloud 1 见证。 |
| AC-12 | 通过 | 索引见证 Android 1/2，Cloud 2/2；缺 1 个（:core:ui-runtime:testDebugUnitTest） | 同一 Cloud 回滚后的权限收缩有两份原件；Android 专项另有安装回滚断言。 Android 3 见证，Cloud 2 见证。 |
| AC-13 | 通过 | 索引见证 Android 1/3，Cloud 2/2；缺 2 个（:core:ui-runtime:testDebugUnitTest） | Cloud 单项撤权与网络调用 403 有两份原件；第一窗口 Android 声明命令附带见证未跑。 Android 2 见证，Cloud 2 见证。 |
| AC-14 | 通过 | 索引见证 Android 0/2，Cloud 1/1；缺 2 个（:core:ui-runtime:testDebugUnitTest） | Cloud 跨用户和跨校拒绝有两份原件；首验 Android 扩展运行时跨账号附带见证缺失。 Android 1 见证，Cloud 1 见证。 |
| AC-15 | 通过 | 索引见证 Android 0/2，Cloud 1/1；缺 2 个（:core:school-packages:test） | Cloud 新 app 实例重连数据库后安装、授权、公钥固定仍在。二验另核 Android 包与持久状态见证。 Android 3 见证，Cloud 1 见证。 |
| AC-16 | 通过 | 索引见证 Android 0/3，Cloud 3/3；缺 3 个（:core:school-packages:test） | Cloud 生产未知发布者与私钥边界两份实际证据，二验也核 Android 发布者及签名生产入口。 Android 5 见证，Cloud 3 见证。 |
| AC-17 | 通过 | 索引见证 Android 0/2，Cloud 1/1；缺 2 个（:core:ui-runtime:testDebugUnitTest） | Cloud 命令不支持、无 payload 回显、非允许 origin 拒绝两份原件；当前 Android 扩展渲染运行时见证另缺。 Cloud 1 见证。 |
| AC-18 | 通过 | 索引见证 Android 0/2，Cloud 1/1；缺 2 个（:core:ui-runtime:testDebugUnitTest） | Cloud 故障自动隔离、审计和 kill switch 两份原件；Android 运行时压力与槽位见证缺失。 Cloud 1 见证。 |
| AC-19 | 通过 | 索引见证 Android 1/3，Cloud 1/1；缺 2 个（:core:school-packages:test, :core:ui-runtime:testDebugUnitTest） | Cloud 卸载清授权/存储/缓存、重装隔离有两份原件，二验 Android 卸载擦除另有实跑。 Android 5 见证，Cloud 1 见证。 |
| AC-20 | 不通过 | 索引见证 Android 1/2，Cloud 0/0；缺 1 个（:core:school-packages:test） | 首验有 App/设置手工安装入口护栏；二验有生产写入调用路径护栏。首验 core:school-packages 该护栏原件缺失。 Android 4 见证。 |
| AC-21 | 不通过 | 索引见证 Android 0/3，Cloud 0/0；缺 3 个（:core:school-packages:test） | 二验实际验证六类非法包、错误类型和安装数据不变；首验未执行此 Android 判定模块。 Android 4 见证。 |
| AC-22 | 不通过 | 索引见证 Android 0/3，Cloud 0/0；缺 3 个（:core:school-packages:test） | 二验实际中途写入故障、旧版继续可用、无半成品；首验缺此 Android JUnit。 Android 3 见证。 |
| AC-23 | 通过 | 索引见证 Android 2/2，Cloud 0/0 | 两份 Android 实际身份擦除，插件安装/授权/存储/缓存均为零。 Android 3 见证。 |
| AC-24 | 通过 | 索引见证 Android 0/0，Cloud 1/1 | 两份 Cloud CLI 空目录私钥卫生和路径越界拒绝原件。 Cloud 1 见证。 |
| AC-31 | 不通过 | 索引见证 Android 0/3，Cloud 0/0；缺 3 个（:core:ui-runtime:testDebugUnitTest） | 当前双窗口无完整 Android PreviewFixtures/浅深色/200%/未知节点截图。 |
| AC-32 | 不通过 | 索引见证 Android 1/3，Cloud 0/0；缺 2 个（:core:ui-runtime:testDebugUnitTest） | 当前双窗口无六槽 × 四态快照全套。 Android 1 见证。 |
| AC-33 | 通过 | 索引见证 Android 3/3，Cloud 0/0 | 管理页发布者、权限、撤权、停用、回滚、卸载及升级差异的 Android 原件已对照。 Android 12 见证。 |
| AC-34 | 不通过 | 索引见证 Android 0/2，Cloud 1/1；缺 2 个（:core:ui-runtime:testDebugUnitTest） | Cloud 官方示例端到端实跑；Android 官方完整渲染、路由、升级回滚链原件有缺口。 Cloud 1 见证。 |
| AC-35 | 通过 | 索引见证 Android 1/2，Cloud 1/1；缺 1 个（:core:ui-runtime:testDebugUnitTest）；冷 OCI A/B 和首次实物运行均 0；冷 APK 单列同 SHA 核对 | 新 Cloud 两次独立冷构建同批 tar/manifest 相等，首次实际生命周期 0；两端第二发布者生命周期及同 SHA Android 冷 APK A/B 按批准范围齐全。 Android 1 见证，Cloud 1 见证。 [原件](campus://artifacts/cis-slot10-final-r2-1caffe1-993c92c/ac35-cloud/executed.sh) |
| AC-36 | 不通过 | 索引见证 Android 0/2，Cloud 1/1；缺 2 个（:core:ui-runtime:testDebugUnitTest） | Cloud 拒绝路径实跑，Android 验签/回滚有二验专项原件；首验的两端整体失败安全断言未齐。 Android 3 见证，Cloud 1 见证。 |
| AC-41 | 通过 | 索引见证 Android 0/0，Cloud 3/3 | 当前 Cloud 三模板离线模拟、六槽和两类负例原件。 Cloud 3 见证。 |
| AC-42 | 通过 | 索引见证 Android 1/2，Cloud 1/1；缺 1 个（:core:school-packages:test） | 当前 Cloud 实际安装和 Android 安装官方 pack ZIP 的原件。 Android 2 见证，Cloud 1 见证。 |
| AC-43 | 通过 | 索引见证 Android 0/0，Cloud 1/1 | 当前 Cloud 从空目录按照教程运行 CLI 的 TAP。 Cloud 1 见证。 |

## 真机项

`DEVICE_TESTED 待用户`。真机通知外观、TalkBack、200% 字号实际渲染、厂商 ROM 的后台限制各自待验。软件截图和合成通知调度保留在各自附件。

上一冻结对的 AC-35 首败仍保留。[上一轮独立原件](campus://artifacts/cis-slot10-final-1caffe1-f74fdba/)。
