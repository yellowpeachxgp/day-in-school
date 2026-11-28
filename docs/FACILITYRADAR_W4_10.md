# W4-10 设施雷达与状态上报（阶段 S）

> Feature ID：C17 / issue #39。本文是开发者边界说明；阶段 N 的视觉打磨只准改 UI 层。

## 范围

- 设施目录来自 W1-07 Campus Graph 的 legacy 迁移快照；W5 数据包 decoder 合入后只能经同一 Campus Graph 接缝合并。
- 云端读写复用 W4-05 core:community 手写契约客户端与 CT-04 place-status 端点；本卡不改 contracts/。
- 本地只保存 Profile 私有的收藏与手动计时文件，放在 W4-05 community cache 的账号摘要分区下，随既有擦除链路删除；不新增 Room 表。

## 诚实状态语义

1. official_realtime_status 在 v1 永远为 false；UI 文案必须写清「用户上报 · 非官方实时」。
2. 当前真相以服务端 CT-04 聚合为准；客户端在页面停留时按各分歧状态自身 latest_observed_at + metric TTL 做本地过期投影，全部过期后显示 UNKNOWN/ALL_EXPIRED，不保留旧状态冒充现状，也不伪造新 aggregation revision。
3. CONTESTED 必须同时展示 divergent_states 中每个仍有效的状态；计数只能标注为云端聚合快照计数（非当前精确值），因为契约不携带每个底层报告的逐一过期分布，客户端不得重算成当前精确计数。禁止多数决或伪共识。云端 bbox 回退必须使用 include_expired=true；已登记但全过期显示 UNKNOWN/ALL_EXPIRED，仍未返回的设施才显式标为「云端未返回/未登记，状态不可核验」。
4. 无近期数据、全部过期、全部被排除都显示未知原因；目录本身存在不等于设施状态已知。
5. 手动计时只是用户自己启动的本地计时骨架；当前不调度系统通知/闹钟，绝不是设备真实剩余时间、排队预测或官方运行数据。

## 写操作边界

- 上报只创建新 OBSERVATION；纠错只创建带 corrects_report_id 的新 CORRECTION，原始上报和历史链不改写、不删除。
- 备注输入必须向用户提示不得填写姓名、学号、电话、宿舍床号、人脸/证件信息或他人隐私。
- 订阅/取消订阅、举报都必须由用户显式点击；举报默认 INCORRECT，审核前不隐藏原上报。订阅创建使用每次逻辑操作唯一的幂等键；失败重试复用同键，取消后重新订阅必须使用新键。
- 写操作使用稳定幂等键，键包含 school/account/profile、动作、目标和内容指纹；不把令牌、学号或 cloud user id 写入本地文件。

## UI 与组合 owner

- feature/facilityradar 提供列表与按坐标相对投影的示意地图；它是状态发现骨架，不宣称精确导航。
- 能力筛选只使用 Campus Graph 显式属性和类型固有用途；未知能力键按原样展示，不编造彩色/双面/支付等事实。
- FacilityRadarRoute 使用 profileId + sessionGeneration 的组合作用域 ViewModelStoreOwner；离开组合立即清理 ViewModel 和在途任务。
- PreviewFixtures 覆盖阶段 S 统一 11 态：LOADING、EMPTY、CONTENT、PARTIAL、STALE、ERROR_RETRYABLE、ERROR_TERMINAL、NEEDS_PERMISSION、NEEDS_LOGIN、OFFLINE、UNSUPPORTED。

## 验证重点

- core:facility：TTL 过期、CONTESTED、official realtime 拒绝、契约解析 fail-closed、收藏/计时 Profile 隔离与损坏 fail-closed。
- feature:facilityradar：11 态 fixtures、ViewModel 分歧/过期/纠错/订阅/举报/收藏/计时、组合 owner 清理。
- 未做真实学校或真机验证，不得标 DEVICE_TESTED / SCHOOL_VERIFIED。
