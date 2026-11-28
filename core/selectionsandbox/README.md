# core:selectionsandbox（W3-03）

选课沙盘纯 JVM 领域桥：

- 输入 :core:selection 的候选课程目录与选课草稿；草稿中显式固定的教学班是该 offering 的唯一候选并作为必选约束求解。
- 调用 :core:solver 做多方案求解；无解时使用 QuickXplain 的用户级约束解释，并用 SelectionConflictAnalyzer 给出草稿两两冲突明细。
- 对照 W3-01 AuditReport.gaps：只按课程代码或名称精确匹配，一门课的学分估算只计入一个最直接缺口，不做模糊匹配或学校认定。
- 展开统一教学周网格，产出早八、空档、通勤、每日负担、容量/周次未知证据，供多方案比较。
- CourseSandboxScenario 可 canonical JSON 往返，并可导出为本地 SelectionDraft；导出绝不触发任何教务提交。

结构化地点必须通过 SandboxLocationResolver 显式提供；无法确认校区/楼栋时保持未知，不得猜测可达。
CourseSandboxScenarioStore 是保存边界，生产持久化由 feature 侧 Vault 实现承担。
