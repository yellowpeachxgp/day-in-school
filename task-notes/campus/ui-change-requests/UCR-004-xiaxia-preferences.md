# UCR-004 夏夏界面与动效的档案偏好

涉及 N-01、N-02e、N-13 和能力 C25、C26。[Android #323](https://github.com/yellowpeachxgp/day-in-school/pull/323) 已包含候选实现，此单补记状态层变更请求。按总体规划 §15 和 D9，待两名未参与实现的审阅者独立核对。未签收，未合并。

## 需求和范围

用户希望切换页面、重启应用后仍能使用自己搭配的外观、套系和单项。原有基础主题和壁纸不能表达逐控件选择。请求为每个档案保存一份独立的搭配，不更改原有偏好含义、云端契约、备份格式和数据库表。

## 请求的接口与状态

- `core/model` 提供 `XiaxiaMix` 和本地白名单 `XiaxiaCatalog`。值包含外观、套系、分类覆盖、减少动画、保留原配色。未知版本回退为默认，已知版本的未知来源或错误分类忽略。
- `core/database` 的 `AppPreferencesState.xiaxia` 默认沿用现状。`AppPreferencesStore` 通过档案 DataStore 的 `xiaxia_mix_v1` 单键读写，`CampusServicesRepository.setXiaxiaMix` 委托该存储。应用默认搭配删除该键，擦除档案时随同一存储清空。
- `feature/settings` 的 `SettingsThemeUiAction.setXiaxiaMix` 为挂起动作，`SettingsThemeViewModel` 调用上述仓储。编辑和试用留在页面。只有用户应用时提交一次，成功后显示反馈，失败保留草稿供重试。取消协程不报告成功。引导、滑杆、计时和收藏继续用原业务接口。
- `app` 从当前档案偏好流恢复主题。禁止把试用内容、搜索词、金额上下限或账号信息编入搭配。切换档案、进程重建和擦除后的行为需与原档案生命周期一致。

## 复核与恢复

1. 用 `XiaxiaMixTest`、`XiaxiaPreferencesTest` 复核目录、序列化、旧偏好、新存储实例重读、双档案和擦除。
2. 用 `XiaxiaStudioTest`、`XiaxiaSliderTest` 检查试用、取消、保存失败、重试及双端数据不进入偏好。另核对实际档案切换期间的编辑与保存，单独记录未验证项。
3. 恢复原有搭配并应用可删除该键。代码回退需同时移除状态消费者，旧版本忽略新增键。没有迁移或服务端回滚步骤。

本记录不补签先前流程。审阅应注明所核对的提交、证据、结论和是否仍有阻塞。
