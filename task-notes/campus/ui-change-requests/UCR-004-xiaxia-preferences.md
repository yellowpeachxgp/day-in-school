# UCR-004 夏夏界面与动效的档案偏好

涉及 N-01、N-02a1（今日卡片）、N-02e（主题设置）、N-13 和能力 C01、C25、C26。关联 [Android #323](https://github.com/yellowpeachxgp/day-in-school/pull/323)。按[总体规划 §15](../../../docs/roadmap/MASTER_PLAN.md#15-阶段-n交给-neond4) 补记候选分支实际涉及的状态层变更。第 026 轮由独立状态层修订席 W01 处理。基线 `481bdf3` 两席均未签收，后续提交仍需按 D9 对同一冻结提交独立双审。本记录不代表变更已同步到公开 PR、获批或合并。

## 需求和范围

用户希望切换页面、重启应用后仍能使用自己搭配的外观、套系和单项。原有基础主题和壁纸不能表达逐控件选择。请求为每个档案保存一份独立的搭配，不更改原有偏好含义、云端契约、备份格式和数据库表。

## 请求的接口与状态

- `core/model` 提供 `XiaxiaMix` 和本地白名单 `XiaxiaCatalog`。值包含外观、套系、分类覆盖、减少动画、保留原配色。未知版本回退为默认，已知版本的未知来源或错误分类忽略。
- `core/database` 的 `AppPreferencesState.xiaxia` 默认沿用现状。`AppPreferencesStore` 通过档案 DataStore 的 `xiaxia_mix_v1` 单键读写，`CampusServicesRepository.setXiaxiaMix` 委托该存储。应用默认搭配删除该键，擦除档案时随同一存储清空。
- `feature/settings` 的主题页只用偏好流显示摘要。首读失败可重试。打开自由搭配时暂停重复点击，按会话锁、擦除屏障的顺序，从同一份档案偏好取得搭配初值和写入令牌。即使页面摘要滞后，弹窗也只用令牌携带的初值。
- 编辑和试用留在页面。只有应用时才调用挂起动作 `SettingsThemeUiAction.setXiaxiaMix`，提交时复核会话和擦除世代。临时保存故障保留草稿和原令牌以便重试。会话或擦除世代失效时丢弃草稿，提示重新打开。取消协程不报告成功。引导、滑杆、计时和收藏继续用原业务接口。
- `app` 从当前档案偏好流恢复主题。禁止把试用内容、搜索词、金额上下限或账号信息编入搭配。切换档案、进程重建和擦除后的行为需与原档案生命周期一致。

## 今日与设置共用的首页卡片布局

今日和主题设置可以编辑同一份布局。首次读取前、读取失败时和档案不可访问时，页面不能拿默认值覆盖已有选择。两页继续使用原有布局键，恢复默认只移除布局键，不重置夏夏搭配。

- `HomeCardLayout` 只比较顺序、隐藏与整行显示三个字段。`withHomeCardWipeState` 先观察擦除状态，允许访问后重新订阅偏好，在同一帧传递偏好和擦除状态。读取失败时清除就绪标记与布局擦除快照，递增读取代次。手动重试读回相同值也不能复用失败前的编辑，擦除后同值同理。
- N-02a1 的 `TodayUiState` 记录 `preferencesLoaded`、`preferencesReadFailed`、`preferencesReadEpoch`、`layoutWipeState` 和独立的 `cardLayoutFeedback`。`TodayCardEdit` 在打开时冻结原布局、读取代次和擦除快照。`RetryPreferences` 重订阅，`CardEditExpired` 提示重开，`DismissCardLayoutFeedback` 只清布局提示。`CommitHomeCardLayout` 同时承接保存与恢复默认。
- 第 026 轮针对同一 `TodayViewModel` 内连续提交。默认 A 上保存 B 后立即重开并恢复 A，第二次操作先完成时，单比原值仍会放行迟到的 B。让 `layoutAttempt` 同时约束放行和回执，沿用档案、会话世代、读取代次和擦除状态校验。新操作失败也不回放尚未获准的旧操作。已获准的事务继续完成，若实际布局已变，新操作按原值冲突处理。
- N-02e 的 `SettingsThemeUiState` 记录就绪、失败、`readEpoch` 和 `layoutWipeState`。`SettingsThemeViewModel.commitHomeCardLayout` 以点击来源帧和当前会话实例复核原值及代次。`acceptsLayoutFeedback` 允许本次保存引起布局变化，仍拒绝失效来源。路由按宿主和最近点击筛选成功、冲突和 I/O 失败回执。该筛选本身不保证设置页写入顺序，也不证明长页提示可见。

## 事务、取消和回执

- `CampusServicesRepository.commitHomeCardLayout` 将擦除快照、原布局、新布局（空值表示恢复默认）和有效性检查交给 `AppPreferencesStore`。在 `ProfileDataWiper` 的访问屏障内按代次和持久化擦除阶段复核。DataStore 转换中再次检查调用者是否活跃、来源是否有效、实际布局是否仍匹配。拒绝时不改键并返回失败，I/O 异常单独提示。今日成功清除本页布局错误，不清其他业务横幅。
- 进入屏障不等于已获准修改。布局转换前取消须拒绝写入。已放行后等待本地事务退出再释放屏障，取消不能当作成功回执。夏夏搭配另用 `XiaxiaMixWriteToken` 持有会话实例、擦除代次与初值，在会话锁和擦除屏障内完成已接纳的本地编辑。两条路径的授权时点不同。

## 应用根偏好与引导

`MainActivity` 按当前会话及可访问的擦除状态管理 `PreferenceRead`。首读或更新失败时收起内容、保护窗口，手动重试创建新读取，忽略旧读取和过期重试，取消继续传播。擦除进行中仅保留已挂载内容所需的读取，成功后重新取快照。主题和 `OnboardingFlowScreen` 共用根层已就绪的偏好，引导不再用默认值另起订阅。根层恢复只覆盖该订阅，设置页其他独立收集器的异常仍须另验。

## 第 027 轮设置分区的偏好恢复

W01 在 `017d1dbf` 用真实应用宿主、离线档案和受控偏好流复现。15 项中 13 项失败，五个分区在首读失败和更新中断时仍呈现操作，另有加载、切档重试入口和取消缺口。两项共同中断通过根层恢复断言。根首读失败时设置页尚未挂载，共同中断分别指根更新同时遇到分区首读或分区更新失败。

- 更新、首页、教务、数据和网络各持有一个 `SettingsPreferencesReader`。沿用 `SettingsUiMatrix` 的加载、内容和错误状态，增加 `preferenceAttempt` 区分重读。拿到有效值前不挂载该分区的编辑内容。分区失败清空其偏好，手动重试只订阅该分区，重复点击或旧失败的重试无效。取消继续传播，不展示读取错误。
- 首页仍在会话作用域收集。按档案会话和擦除快照检查发射及重试。清除期间保留已挂载的清除操作，根层负责重新挂载。更新读取失效时取消旧线路工作，网络和更新等回调核对点击来源。本轮不改变主题分区、擦除实现、根宿主及存储事务。
- 按 `RootPreferencesRecoveryTest.settings*` 同条件复验并扩大设置、会话、擦除和宿主回归。若回退该修订，应一并核对五个分区和矩阵，避免单独留下依赖新状态的回调。冻结提交另行双审。

## 复核与恢复

1. 用 `XiaxiaMixTest`、`XiaxiaPreferencesTest` 复核目录、序列化、旧偏好、新存储实例重读、双档案和擦除。
2. 用 `XiaxiaStudioTest`、`XiaxiaSliderTest` 检查试用、取消、保存失败、重试及双端数据不进入偏好。另核对实际档案切换期间的编辑与保存，单独记录未验证项。
3. 用 `TodayViewModelDurableWriteTest` 检查重读、擦除、同值、正反顺序、失败回执及事务转换前后。第 026 轮测试提交 `60e044b` 在开发机 JDK 21 定向运行 `layoutOrder*`，7 项中 5 项复现错误顺序，正常顺序和已放行事务两项通过。修订后需对新提交同条件复验。
4. 用 `ProfilePreferencesWipeTest`、`XiaxiaStudioTest`、`RootPreferencesRecoveryTest` 和 `XiaxiaProfileHostTest` 分别检查擦除与取消、设置来源帧和回执、根层恢复及档案切换。另验完整设置宿主、同会话多个搭配令牌、今日同数字世代重建和真机无障碍。上述项目列作复核范围，不能据此签收。
5. 恢复原有搭配并应用可删除该键。代码回退需同时核对两页状态、共享提交接口和根层快照消费者，保留原布局与其他偏好。单独撤销第 026 轮顺序校验会重新暴露倒序写入。旧版本忽略新增键，没有迁移或服务端回滚步骤。

本记录不补签先前流程。审阅应注明所核对的提交、证据、结论和是否仍有阻塞。
