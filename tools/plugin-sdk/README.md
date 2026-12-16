# 安卓扩展 SDK 与接线交接

适用 J14、H02、H03，能力 C22、C28。以下是安卓仓已提供的接口与可复跑步骤。云端命令行、发布者信任接入和设备验收各自需要单独签收。

## 当前手机入口

[公开矩阵](../../core/ui-runtime/src/main/resources/cis-plugin-sdk/android-slot-matrix.json)限定可用槽位和每槽上限。声明和签名格式仍遵循学校包安装器与正式契约。模拟和手机都要检查当前档案、学校、启用状态与实际授权。待审升级只读取仍生效的原版本。

| 槽位 | 页面 | 可用站内目标 |
|---|---|---|
| home.cards | 今日 | parcel.hub、library.seats、library.catalog |
| campus.services | 学校中心 | 无 |
| library.actions | 图书馆选座 | settings.extensions，仅在页面绑定扩展入口时可用 |
| parcel.cards | 快递主页 | 无 |
| parcel.providers | 快递来源 | 无 |
| settings.entries | 设置 | settings.extensions、parcel.hub、library.seats、library.catalog、campus.services |

六槽均可声明 `show_data` 和 `open_url`。前者要求已验签的相对数据路径，后者要求已授予 `network.request` 且目标属于允许的 HTTPS 来源。所有卡片都需要 `ui.slot.render`，命令声明的其他权限也须逐项具备。`open_host_route` 仅按表中目标与本次真实回调的交集执行。缺回调、当前页空操作和旧通用别名都不作为成功。保留槽位 `community.boards` 不参与展示。

| 情形 | 开发工具返回码 | 页面处理 |
|---|---|---|
| 未知或保留槽位 | PLUGIN_SLOT_UNKNOWN | 不挂载卡片 |
| 停用、按钮或卡片超出上限 | PLUGIN_SLOT_UNAVAILABLE | 停用占位或不显示溢出项 |
| 缺少授权 | PLUGIN_PERMISSION_DENIED | 提示检查授权，拒绝派发 |
| 路由越界或未绑定 | PLUGIN_ROUTE_DENIED | 提示从宿主菜单打开 |
| 链接来源不在许可范围 | PLUGIN_ORIGIN_DENIED | 提示来源未获准 |
| 程序文件、缺失数据或非法目标 | PLUGIN_COMMAND_TARGET_INVALID | 提示检查目标或更新扩展 |
| 未声明、重复或不支持的命令 | PLUGIN_COMMAND_UNKNOWN / PLUGIN_COMMAND_UNSUPPORTED | 禁用并说明原因 |

今日和设置的扩展绑定已调用 `VerifiedExtensionSlot`，六个现有页面无需新增全局装配。新增页面回调仍须由宿主提供。安卓模拟入口为 `ExtensionSlotSdk.simulate(contribution, commandName, boundRoutes, cardIndex)`。传入安装器重新验签后由 `ExtensionUiPackageLoader` 产生的卡片，序号按该槽位实际排序从零开始。判定结果不能当作执行凭据。实际点击还会重新验签、核对当前声明、版本、权限和安装状态变化。

## 示例和兼容

[campus-service](campus-service/manifest.json) 是待签名的示例工作目录。只在开发机临时目录复制后操作。使用现有 `dis-plugin sign` 计算清单摘要并签名，然后依次使用 `validate`、`verify`、`pack`。签名身份和独立发布者准入走 H01 的审核流程。不要把示例测试中的临时发布者注册为正式信任根。

安装并启用后，学校中心的“查看借阅指南”显示模拟咨询台、时间和下一步。今日页“查询馆藏”只打开宿主查询页。关掉 `ui.slot.render` 后详情应消失，旧按钮重读应被拒绝。停用、权限复核、升级、回滚、卸载仍使用原插件管理和安装器。

示例保留旧命令名 `ping`，目标改为 `assets/service.txt`。原先指向 `dist/index.mjs` 的旧包可以继续管理，但该按钮只会提示更新。发布者应以新版本重新签名，禁止覆盖已签名的原版本内容。数据文件以纯文本展示，默认最多 600 个字符。

## 云端 SDK 集成交接

本分支没有修改云仓。集成方按以下顺序接入 `packages/plugin-sdk`。

1. 在开发机安卓仓根目录运行 `node tools/plugin-sdk/export-android-sdk.mjs "$CIS_ANDROID_SDK_OUT"`。目标为校园专用区域中尚不存在的子目录，父目录应已存在。将生成的 `android-slot-sdk.mjs` 与 `android-assets.mjs` 一起纳入云端 SDK 的运行时资源。每次发布从同一个安卓提交重新导出并比对两个文件，避免手改副本。
2. 在 `src/templates.mjs` 的默认初始化分支调用 `buildAndroidTemplate(pluginId)`。返回的 `manifestDraft` 和 `artifacts` 可直接交给已有签名打包流程。显式选择的其他模板保持原入口。旧版样例和旧签名包分开处理。
3. 在 `src/simulate-host.mjs` 使用已验签、已安装的活动版本，按可见卡片逐按钮模拟。每项报告保留槽位、卡片和命令标识。没有显式卡片时才按清单 `action_command` 回退。显式卡片解码失败不得回退为可点击操作。
4. 在 `src/index.mjs` 的安卓槽位调用路径中，在 Broker 校验身份、授权和声明后使用下方判定。槽位和实际导航能力必须由宿主上下文提供。拒绝时直接返回错误码和提示。允许的站内目标使用返回的 `route`，不再经过旧的全局路由表。链接和数据仍交原有来源检查和签名产物读取。保留其他宿主的原有边界。

```js
import { simulateAndroidAction } from "./runtime/android/android-slot-sdk.mjs";

const decision = simulateAndroidAction({
  manifest, slotId, cardId, cardIndex, card, commandName,
  status: installation.status,
  grantedPermissions: installation.granted_permissions,
  boundRoutes,
  signedArtifactPaths: Object.keys(artifactMap)
});
```

`card` 为已校验的原始声明式卡片对象。`cardIndex` 是槽内从零开始的位置。`boundRoutes` 是该页面实际绑定的字符串数组，缺省为空。开发工具用 `androidSlots()` 取得各页面的最大能力，图书馆需另测没有扩展入口的情况。适配层只给出判定与目标，不执行插件代码、不返回文件内容，也不代替验签。

## 主线程验证

仅在开发机运行。安卓仓根目录的定向检查如下。

```sh
node --test tools/plugin-sdk/test/*.test.mjs
./gradlew :core:ui-runtime:testDebugUnitTest :feature:today:testDebugUnitTest :feature:settings:testDebugUnitTest
./gradlew :core:ui-runtime:verifyRoborazziDebug
```

关注 `AndroidSlotParityTest`、`CampusServiceSdkTest`、`ExtensionSlotHostIntegrationGuardTest`、`W605PluginEndToEndTest` 和 `W605PluginSlotPolicyUiTest`。开发工具和 Compose 使用同一份独立的[回调预期](test/host-bindings.json)。上架前还需在真实宿主逐槽复核允许和拒绝路径，并用公开 SDK 打包验证安装、授权、撤权、升级、回滚和卸载。模拟数据与隔离测试均不证明学校实际可用。
