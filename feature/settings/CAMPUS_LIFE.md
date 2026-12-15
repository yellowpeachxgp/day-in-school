# J11 校园基本生活接线与回归

## 已接入的业务页

- D03 首页在既有卡片顺序、手工隐藏集合之上叠加学校能力和服务开关。重新开启不会写回或覆盖手工隐藏记录。水电、馆藏、选座、专注、空教室、社团入口在创建工作台之前再核对会话。未适配学校保留手工表计与本地专注。线上服务关闭不会代用户取消已有预约。
- D04 “查询电费”只读本人已绑定的完美校园房间，本页临时显示。持续采样需单独点击，旧的传输许可不能单独触发请求。按北京时间日间至少间隔一小时，23 点后最短 15 分钟，实际调度取决于系统与前台恢复。房间集合变化后停止跟踪并清理在线记录，重新绑定需再次确认。失败缓存和无效单位不触发低余额。未提供校园卡消费功能。
- 医院目录沿用 202 条转录值，支持药名和规格组合检索。按条目展示原图页、时间与署名，当前库存、价格及原图准确性未核实。更正使用现有问题反馈页，不自动发帖。
- 餐厅按校区及课表推荐，无课时使用用户明确选择的校区。评分及价格区分样例与本人记录。已停业餐厅不进入推荐、评价选择或活跃聚合，保留历史记录。没有实时营业接口。
- 空教室按校区名录、日期、周次、节次与个人课表展示，区分无课表依据、过期学期和当前筛选无候选。楼层只按名录编号推测。未核实开放时间、全校占用或近期报告。
- 馆藏按实际查询词、字段及页号续查，失败保留前页。空列表、损坏响应和超时分别处理，旧详情不会覆盖新书。专注按会话、世代和截止时间复核，重启时由现有引擎完成到期判断。
- 社团支持计算机服务社旧地点检索，当前参考地点为学生宿舍 F01 W111。旧别名不改写现址和历史。目录刷新核对来源、学校与会话，反馈群和频道不取招新配置。运营人、失效切换和投诉响应仍需运营确认。
- 图标从现有应用组件读取预览，切换后检查互斥结果。品牌已有工大蓝、旧偏好、暗色和自定义主题回归，未覆盖用户选择。桌面实际刷新、升级表现、图标素材授权和真实学校数据均未验收。

## 主线程接线

| 位置 | 输入与输出 | 需要的动作 |
| --- | --- | --- |
| 五主页面、搜索、快捷方式和组件生成 | 当前档案的 AppPreferencesState、HomeCardModule、repository.supportsHautServices → canOpenCampusLife 返回布尔值 | 生成列表前过滤，点击时核对档案与世代并复判。关闭时提示数据设置重开，未适配时引导本校渠道。不可将计算出的隐藏集合写回布局。首页用 effectiveHiddenHomeCards。 |
| 宿主水电工作调度 | 活动会话、开关、明确采样授权变更 → 安排或取消对应档案及世代的周期任务 | 现有宿主在会话激活时预先登记周期检查。单次查询不创建任务；业务层拒绝缺少授权的实际采样。若要求系统队列也完全移除，需接授权变更通知到 UtilitySamplingWorker.cancelPeriodicWork 和 schedulePeriodicWork。 |
| G01 地图 | 学校与校区、起终点、楼层、偏好和请求序号 → 匹配的路线或无可用数据 | 本轮按要求未改地图。地图负责人核对外校无图、两校区切换、旧引导立即清空及弱网逆序返回。 |
| 业务数据补齐 | 校区、场地、采集及有效时间、来源、状态 → 对应条目或明确未知 | 后续由内容负责人提供真实开放时间、教室占用、现场报告、餐厅营业变更及药品原图复核材料。 |

## 主线程开发机门禁

- core:campusservices、core:database 覆盖 UtilityTrackingConsentTest、DormElectricityNotificationSubsystemTest、CampusLifeAccessTest、LibraryCatalogEnvelopeTest、CampusClubVenueNormalizationTest 和 Issue19OfficialChannelsParseRegressionTest。
- core:domain、feature:today 覆盖 CampusLifeDirectoryTest、FocusSessionEngineTest、DiningPriceLabelTest 和现有校区、自习室、药品、餐厅回归。
- feature:settings 覆盖 DormQueryModeTest、LibraryCatalogPagingTest、CampusDirectoryDisplayTest、CampusIconPreviewTest、SettingsCampusServicesSemanticsTest 和 SettingsCommunityMomentsSemanticsTest。
- app、core:designsystem 覆盖 LauncherIconAliasReconcilerTest、MainActivityLaunchIntentGuardTest、HautBlueThemeSchemeTest 和 HautBlueIssue14RegressionTest。桌面证据和截图差异由主线程在开发机核对，本轮不改截图基线。
