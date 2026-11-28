# feature:procedures

W5-04 办事流程导航骨架 UI 与 Android 装配层（#38 / C20）。

- 目录来自 `core:guide-android` 内置并已验签的 HAUT `procedure-guide` 草稿包；所有条目仍是公开资料整理的 `UNVERIFIED`，UI 不得写成学校确认或办理承诺。
- 个人路径只由 `core:guide` FlowRunner 根据声明式问答分支求出；信息不足时停止在问题处，不猜测后续路径。进度按 Account/Profile scope 隔离并经 `GuideProgressStore` 持久化。
- 用户显式登记的预约、提交或后续查询时间通过 `GuideTimelineSource` 进入 Today Timeline；数据包没有结构化 deadline 时 UI 明确说明，不伪造截止提醒。
- 办理地点通过 Campus Graph 稳定 `placeRef` 解析到主地图搜索；校区级地点只打开校区地图，不伪造楼宇。
- 反馈只生成可复制的数据纠错草稿并引导用户走贡献流程；不自动上传、不代替用户创建 issue/PR。
- PreviewFixtures 覆盖加载、错误、不支持学校、空搜索、未跟踪、分支待回答、进行中、已排提醒、已完成、来源待复核、定义变更冻结、排期与反馈对话框等状态矩阵。
