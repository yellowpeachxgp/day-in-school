# J21 / F05 动态地点与设施

能力 C17、C19。入口为 FacilityRadarRoute，列表和示意地图使用同一份目录、校区、能力、收藏和可订阅筛选。手动计时始终属于本机档案，与设备状态、恢复提醒相互独立。

## 目录与时效

- 内置图谱覆盖工大两个校区。五号楼、南门和自习座位是三个独立编号。初始对应关系取自校园云 packages/place-status/src/index.mjs 中的 createDefaultCampusGraphPlaces。自习座位只定位到楼宇，均须经过在线交集核验。
- 其他学校只接受本校宿主信任根与当前档案验签通过的已安装设施包。读取设置页同一资产 content-packs/trusted-publishers.json。发行者缺失、下架或验签失败时不加载该包，超过复核期或版本无法在线核对时仅供本地参考。不会把所属楼宇的状态套给设备。
- 变更名称而保留稳定编号时，收藏、当前计时和上报历史继续按编号关联。只有明确的同校区同类型映射才能迁移旧本地编号。多义映射不迁移。没有现行目录行的订阅仍可撤销，已结束的计时保留原名称。
- 状态按学校、校区、类型和完整编号求交集。区域查询会漏掉没有报告的登记点，用户选择后再按编号核对。新鲜的云端“暂无上报”允许订阅，本地可见但未核实的地点不能写入。手动刷新、返回有订阅的页面时复核。
- 通行、运行、拥挤和安全依现有契约分别在 2 小时、24 小时、30 分钟和 1 小时后过期。分歧按各状态观测时间单独衰减。只在当前会话保留断网前的聚合，清除报告明细。切换档案或云身份后重新装配。
- 纠错只追加到同一地点同一指标的有效可见报告。快捷选项只填表。网络结果不明时，同会话重试复用原观测时刻。未发送草稿不落盘。
- 恢复提醒使用应用内横幅。已复核的单地点订阅在设备停用或降级后，出现更高版本、更新上报且早于旧故障有效期结束的可用状态时提示一次。分歧自然消失、过期、离线、无订阅或取消后不触发。版本记录在档案协作目录内原子替换，随现有擦除流程清理。此机制不创建系统推送，不会补齐两次查询间所有中间事件。

## 主线程接线

| 接口 | 输入 | 输出与边界 |
|---|---|---|
| FacilityRadarRoute.onNavigateToMap | FacilityMapTarget，含 schoolId、campusId、placeRef、buildingRef、query | 返回 Unit。宿主需复核当前学校和校区，按楼宇编号定位，query 仅作展示提示。未绑定时隐藏地图跳转按钮。 |
| FacilityIndoorAccess.plan | 现有 IndoorRouteGraph、FacilityDirectory、门牌、状态、当前时刻、时区 | 返回 IndoorRoute 或空。雷达已复用五号楼试点资产，排除已知封闭、受限和危险的入口。数据未现场核验，不推定用户所在位置。 |

以下为拟议的上游能力名称，当前未新增契约或端点。

| 缺口 | 输入 | 需要的输出 |
|---|---|---|
| listSubscribablePlaces | schoolId、campusId、catalogVersion、cursor | 完整有效地点与设备编号、类型、所属楼宇、可用指标、版本、旧新编号映射、下架标记和下一页游标。当前只能核对端侧已有编号。 |
| listPlaceStatusChanges | schoolId、subscriptionId、afterRevision、cursor | 结构化事件编号、地点、指标、变更前后状态、变更原因、发生时间、聚合版本和下一页游标。用于补齐离线期间的多次变化，不能解析通知正文代替事件。 |
| submitPlaceCatalogCorrection | schoolId、campusId、placeRef、catalogVersion、位置或设施资料修订、幂等键 | 纠错编号、受理状态及复核结果。当前状态纠错和举报沿用已有接口，不把位置反馈伪装成设备观测。 |

## 验证范围

主线程在开发机运行 :core:facility:test、:core:community:test、:core:campus-graph:test 和 :feature:facilityradar:testDebugUnitTest。另复核界面截图、宿主跳转、两身份实际相反报告、断网重连和设备计时到期。第二校包和客户端回执测试使用合成资料，不构成真实学校或生产验收。
