# feature:procedures

W5-04 办事流程导航骨架 UI 与 Android 装配层（#38 / C20）。

- 目录来自 `core:guide-android` 内置并已验签的 HAUT `procedure-guide` 草稿包；所有条目仍是公开资料整理的 `UNVERIFIED`，UI 不得写成学校确认或办理承诺。
- 个人路径只由 `core:guide` FlowRunner 根据声明式问答分支求出；信息不足时停止在问题处，不猜测后续路径。进度按 Account/Profile scope 隔离并经 `GuideProgressStore` 持久化。
- 用户登记、改期或取消提醒后，Today 的选中日期实时显示相应的步骤和时间。仅展示用户登记的计划时间。
- 办理地点通过 Campus Graph 的稳定 `placeRef` 聚焦对应校区或楼宇。地图会话中的定位独立于用户保存的校区偏好。
- 来源复核状态根据学校时区日期更新。设备无法打开来源时可填写本地纠错草稿，由用户决定是否提交。
- 医疗费报销清单在普通转外分支标明转诊证明为必需材料，在急诊分支显示该分支适用的材料。
- PreviewFixtures 覆盖加载、错误、不支持学校、空搜索、未跟踪、分支待回答、进行中、已排提醒、已完成、来源待复核、定义变更冻结、排期与反馈对话框等状态矩阵。
- 开发机 `cis-gate android` 比对分支待回答、普通转外、急诊和来源待复核的 Roborazzi 基线。
