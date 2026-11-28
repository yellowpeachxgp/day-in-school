# feature:opportunities

W5-05 机会中心骨架 UI 与 Android 装配层。

- 目录来自 `core:guide-android` 内置的已验签 HAUT `opportunity-catalog` 草稿包；条目来源仍是公开资料整理的 `UNVERIFIED`，UI 不得写成学校确认。
- 资格判断使用 `core:guide` 三态：符合 / 待核实 / 未满足。成绩证据只标为 `COMPUTED`；用户自证只是线索，不会自动把结果提升为符合。无法从成绩可靠计算的条目保持 `NEEDS_VERIFICATION`。
- 跟踪后的申请进度、材料 checklist（含 validDays 到期）和人工资格修正通过 `GuideProgressStore` 持久化；deadline 只由 `GuideTimelineSource` 投影到 Today Timeline，不伪造提醒时间。
- PreviewFixtures 覆盖加载、错误、空筛选、待核实、计算符合、人工修正、材料过期与申请进度状态矩阵。
