# 第三方开源组件与外部参考声明 (Third-Party Notices)

本项目「日在校园 (Day in School / HAUT Campus Assistant)」采用 [Apache License, Version 2.0](LICENSE) 许可证开源。

---

## 1. HAUTPocket 归属与改编声明

- **上游仓库**：[rainthink-vanilla/HAUTPocket](https://github.com/rainthink-vanilla/HAUTPocket)
- **锁定提交**：`aa83d6f7200ebde4a816e91191f19d9990563362`（对应版本 `v1.0.1`）
- **开源许可**：MIT License（Copyright (c) 2026 HAUTPocket contributors，完整原文保存在 [`licenses/HAUTPocket-MIT.txt`](licenses/HAUTPocket-MIT.txt)）

本项目在 Apache-2.0 许可下，对 HAUTPocket（MIT 许可）的部分代码、前端脚本与协议适配逻辑进行了移植、重构或参考，以融入本项目的 Room + DataStore + Jetpack Compose 多模块架构。具体涉及范围如下：

1. **宿舍水电查询、历史采样与手工抄表**：
   - 参考并改编 `WanxiaoClient.kt`、`DailyElectricity.kt`、`AccountVault.kt`、`Models.kt`（表计与读数计算）及 `UsageLineChart.kt`，用于实现完美校园「智能水电」只读查询（`customercode=43`）、Android Keystore 账号加密、WorkManager 周期电量采样及手工抄表净耗量计算。
2. **图书馆馆藏检索**：
   - 参考并改编 `CatalogActivity.kt`、`CatalogScreen.kt`、`CatalogSnapshot.kt`、`LibraryPageDesign.kt` 及 `assets/catalog-snapshot.js`、`assets/catalog-design.js`、`assets/catalog-design.css`，用于通过学校官方馆藏移动站点（`libspace.haut.edu.cn`）提取公开书目与馆藏状态并在原生界面展示。
3. **图书馆座位预约与学校网页共享会话**：
   - 参考并改编 `OfficialWebActivity.kt`、`OfficialWebSession.kt`、`OfficialServices.kt` 及 `assets/library-design.js`、`assets/library-design.css`，用于内嵌官方选座 H5（`wslib.haut.edu.cn`）展示增强、学校统一身份认证（`mapp.haut.edu.cn`）登录回跳与私有 WebView Cookie/DOM Storage 会话持久化。
4. **专注计时与完成提醒**：
   - 参考并改编 `FocusCompletion.kt`、`FocusReminders.kt`、`FocusDelivery.kt`，用于实现专注倒计时、基于 `expectedEnd` 的幂等完成入账、系统 `AlarmManager` 提醒与 10 秒后台送达测试诊断。
5. **课表文件互通与教务网页显示修复**：
   - 参考并改编 `TimetableFile.kt`、`TimetableExport.kt`、`ScheduleParser.kt`、`ScheduleImport.kt`、`CourseBlocks.kt` 及 `assets/teaching-layout.js`，用于兼容 `univ-timetable/v1`（`.md` / `.json`）课表导入导出、"第N周"周次解析以及正方 N9 课表页（`/jwglxt/kbcx/xskbcxZccx_cxXskbcxIndex.html`）WebView 0 高度白屏修复。

### 明确不复制的美术资源、标识与签名材料声明

上游 HAUTPocket 的 `THIRD_PARTY_NOTICES.md` 已说明其应用图标原图（`artwork/launcher.jpg`）包含第三方插画与河南工业大学校徽，且 MIT 代码许可不授予第三方美术作品或校徽的使用权。因此，**本项目严格不复制、不引入、不分发以下任何内容**：

- 上游仓库中的任何应用图标、启动图与插画资源（`artwork/launcher.jpg`、`app/src/main/res/drawable-nodpi/ic_launcher_artwork.png`、`app/src/main/res/mipmap-anydpi/ic_launcher.xml` 及 `tools/generate-launcher-icons.ps1`）；
- 任何河南工业大学校徽、视觉标识或第三方插画；
- 任何馆藏图书封面图片文件（运行期仅在用户检索时按官方页面返回结果实时加载公开 HTTPS 封面链接，不在源码树或安装包内打包任何图书封面）；
- 上游仓库中的发行证书与签名轮换材料（`signing/lineage.bin`、`signing/release-certificate.pem` 及相关签名脚本）。

详细的源文件级映射与复用方式见 [`docs/HAUTPOCKET_MIGRATION_PROVENANCE.md`](docs/HAUTPOCKET_MIGRATION_PROVENANCE.md)。

---

## 2. HAUTPocket 上游致谢与传递声明

根据 HAUTPocket 仓库的 `THIRD_PARTY_NOTICES.md`，其涉及的上游项目与声明如下：

### 2.1 ZZUPocket
- **来源**：<https://github.com/3beuml/ZZUPocket>（参考提交 `5d2b2e6e2e0871922f424436a1785fade4cdae4d`）
- **版权与许可**：Copyright (c) 2026 3beuml，MIT License。
- **说明**：HAUTPocket 参考了 ZZUPocket 将课表、宿舍用电与校园服务集成为离线优先校园助手的产品思路及部分构建配置；河南工业大学相关业务代码为独立实现，不含郑州大学凭据、接口或房间目录。

### 2.2 Univ Timetable（大学课表互通契约）
- **来源**：<https://github.com/rainthink-vanilla/univ-timetable>
- **版权与许可**：Copyright (c) 2026 rainthink-vanilla，MIT License。
- **说明**：提供 `univ-timetable/v1` 课表文件格式约定（JSON 与 Markdown 课程明细表）。Kotlin 端解析与导出器基于该格式约定独立实现。

```text
MIT License

Copyright (c) 2026 3beuml
Copyright (c) 2026 rainthink-vanilla
Copyright (c) 2026 HAUTPocket contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## 3. 核心开源依赖与许可证

| 组件 | 许可证 | 版权归属 |
| --- | --- | --- |
| Kotlin Standard Library & Coroutines | Apache-2.0 | JetBrains s.r.o. |
| Android Jetpack (Compose, Room, DataStore, Navigation, WorkManager, Lifecycle, Webkit) | Apache-2.0 | Google LLC / The Android Open Source Project |
| Compose Material 3 与 Material 图标 | Apache-2.0 | Google LLC |
| Coil (Image Loading, Optional/Library Cover) | Apache-2.0 | Coil Contributors |
| Jsoup (HTML/DOM Parser, Optional) | MIT | Jonathan Hedley |
| JUnit 4 | EPL-1.0 | JUnit Team |
| Gradle Wrapper | Apache-2.0 | Gradle Inc. |

---

界面光学效果参考 [Glass-HQ/liquid-glass](https://github.com/Glass-HQ/liquid-glass) 的折射与高光设计，详见 [LiquidGlassOptics.kt](core/designsystem/src/main/kotlin/cn/edu/haut/campus/core/designsystem/LiquidGlassOptics.kt)。网络传输使用 [OkHttp](https://github.com/square/okhttp) 和 [Okio](https://github.com/square/okio)。[Robolectric](https://github.com/robolectric/robolectric)、[Roborazzi](https://github.com/takahirom/roborazzi) 和 [JSON-java](https://github.com/stleary/JSON-java) 用于测试。表中的 [Coil](https://github.com/coil-kt/coil) 与 [Jsoup](https://github.com/jhy/jsoup) 是历史可选组件，当前依赖清单未直接引用。

## 4. 外部公开协议与资料参考说明（非代码复制声明）

1. **教务系统接口与字段事实（`yusixian/AISchedule_myparser`、`openschoolcn/zfn_api`）**：
   - 仅参考河南工业大学正方教务系统（`jwglxt.haut.edu.cn`）公开的课表查询路径（`/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151`、`/jwglxt/kbcx/xskbcx_cxXsKb.html?gnmkdm=N2151`）与 JSON 字段名称（`kbList/kcmc/xqj/zcd/jc/jcs/cdmc/xm/xqmc`）。由于相关参考仓库未声明开源许可证或采用不同技术栈，本项目**未复制**其任何解析器源码。
2. **完美校园智能水电接口事实（`DragonYH/astrbot_plugin_wanxiao_electricity`、`JustaSage/ZCST_FEE_Bot`、`zuwei522/perfect-campus_electricity-alert`）**：
   - 仅参考公开记录的完美校园水电接口地址（`https://xqh5.17wanxiao.com/smartWaterAndElectricityService/SWAEServlet`）、方法名（`getbindroom`、`h5_getstuindexpage`）、请求/响应字段（`existflag`、`roomlist`、`roomverify`、`modlist`、`devicename/odd/todayuse/sumbuy/status`）以及河南工业大学历史租户代码 `customercode=43`（当前有效性需真实账户实测验证）。本项目**未复制**上述任何 GPL/AGPL 或未授权项目的源代码。
3. **河南工业大学校方公开通知与网页入口**：
   - 包括信息管理中心关于云上工大与统一身份认证的公开说明（`https://xxb.haut.edu.cn/`）、图书馆关于空间预约入口调整的通知（`https://lib.haut.edu.cn/info/1162/12015.htm`）、移动馆藏检索站点（`https://libspace.haut.edu.cn/`）及选座 H5 站点（`https://wslib.haut.edu.cn/`）。所有网页交互均在应用内受域名白名单限制的官方 WebView 会话中由用户本人完成认证，不内置或硬编码任何会话令牌。
4. **河南工业大学国际教育学院公开文件（`https://sie.haut.edu.cn/info/1189/7545.htm`）**：
   - 仅用于区分国际学生 5.0 绩点办法与普通本科生绩点规则，不将其作为普通本科默认 GPA 公式。
5. **河南工业大学莲花街校区地图参考（`https://www.haut.edu.cn/info/1120/1030.htm`）**：
   - 该通知用于人工核对建筑与方位。客户端另使用[校方 GIS](https://gis.haut.edu.cn/cmipsh5/#/) 在线图层和[室内路网派生资料](https://github.com/yellowpeachxgp/day-in-school/blob/v0.22.0/data/haut/INDOOR_B_T5_DERIVATION.md)，街道底图与导航使用[高德地图](https://lbs.amap.com/)，备用底图数据 © [OpenStreetMap 贡献者](https://www.openstreetmap.org/copyright)。

---

## 5. ExpressAssistant（Parcel Hub 快递聚合中心）归属、改编与合规声明

- **上游仓库**：[Halo0sama/ExpressAssistant](https://github.com/Halo0sama/ExpressAssistant)
- **锁定提交**：`b892565502d381a58a5a2c57e6d9068e07648c7a`（对应版本 `v0.7.2`）
- **开源许可**：MIT License（Copyright (c) 2026 Halo0sama，完整原文保存在 [`licenses/ExpressAssistant-MIT.txt`](licenses/ExpressAssistant-MIT.txt)）

本项目在 Apache-2.0 许可下，对 `Halo0sama/ExpressAssistant`（MIT 许可）的领域模型、多平台快递发现与去重合并策略、取件码与预计送达时间（ETA）规则解析、日报汇总及可选 AI 快递助手工具理念进行了架构重构与参考，客户端实现见 `:core:campusservices`、`:core:database` 及 `:feature:settings`，云端实现见 `packages/parcel-hub`。

### 明确重构与不复制的高风险及品牌材料声明

1. **安全与隐私重构**：
   - 不复制上游 `Store.kt` 中以明文 `SharedPreferences` 存储平台 Cookie、Token 及 AI Key 的实现；全部改为 Android Keystore AES-GCM 加密凭据仓与多 Profile 隔离的 Room 数据库。
   - 不复制 `XiaomiLoginActivity.java` 中的 `WebView.setWebContentsDebuggingEnabled(true)` 及 Cookie/手机号明文日志输出；不复制 `CookieManager.removeAllCookies` 跨平台清空全局会话的做法。
   - 不复制默认暴露在 `127.0.0.1:8765` 的无鉴权明文 `LocalApiServer.kt` 及 `Shizuku` 依赖。
2. **授权与商业边界**：
   - 小米账号不能作为京东、淘宝/菜鸟或拼多多的统一授权票据；各来源账号独立授权、独立撤销。
   - 任何未经官方消费者 API 明确授权的私有协议或网页抓取路径均由 [`docs/parcel/PROVIDER_AUTHORITY_MATRIX.md`](docs/parcel/PROVIDER_AUTHORITY_MATRIX.md) 严格门禁控制（默认 `RESEARCH_ONLY` / `MANUAL_ONLY` / `MOCK_READY`），绝不作为商业生产服务默认开启，也不上传至 Campus Cloud 或 XPEACH SSO。
3. **品牌与美术资产隔离**：
   - 不复制上游“云雀 / Lark”品牌名称、应用图标或 XML 布局资源；全部使用本项目原生 Jetpack Compose Bento 设计系统独立实现。
   - 详细的逐文件来源映射见 [`docs/provenance/PARCEL_HUB_UPSTREAM.md`](docs/provenance/PARCEL_HUB_UPSTREAM.md)。

---

## 6. 端侧文本抽取（OCR 与 PDF）组件声明

W2-04/W3-06 起，课程资料文本索引与问答组合会携带 `:core:textextract`。该模块只做端侧离线抽取，不引入 GMS、不引入 OpenCV，也不把图片或文本上传给学校/云端；BYOK 问答是否发送摘录始终由用户逐次预览和同意决定。

| 组件 | 固定版本 / 来源 | 许可证 | 打包与使用方式 |
| --- | --- | --- | --- |
| PaddleOCR PP-OCRv6_tiny detection ONNX | HuggingFace `PaddlePaddle/PP-OCRv6_tiny_det_onnx` revision `2ba1506c0380b8f0b03dd142459aac66d4421f6c` | Apache-2.0 | bundled asset `ppocrv6_tiny_det.onnx`；SHA-256 `193bab7a04fca699a6c82e6abb5b81bdb28177f0abd4062552b04908dafb19f8` |
| PaddleOCR PP-OCRv6_tiny recognition ONNX | HuggingFace `PaddlePaddle/PP-OCRv6_tiny_rec_onnx` revision `2612ab37152ae0a677521bae4e1e3d4fb4cf7c30` | Apache-2.0 | bundled asset `ppocrv6_tiny_rec.onnx`；SHA-256 `9ef676d6ed3c88256a2d92c640c44f25b0c40947e111b14b8be8f594091563e6` |
| PaddleOCR 图像预处理、DB 后处理、unclip、透视裁剪与 CTC 解码参考实现 | PaddleOCR deploy/ppocr-android（PaddlePaddle Authors） | Apache-2.0 | 不使用 OpenCV；相关语义以纯 Kotlin/Android 重写并保留源码内版权注释 |
| ONNX Runtime Android | Maven `com.microsoft.onnxruntime:onnxruntime-android:1.21.1` | MIT | Android 端侧推理运行时；懒初始化，未使用 OCR 时不加载模型或 native session |
| PdfBox-Android | Maven `com.tom-roush:pdfbox-android` 2.0.27 patch 0 | 主代码 Apache-2.0；捆绑 LiberationSans 字体 SIL OFL 1.1，另含 Adobe Glyph List、Unicode Bidi Mirroring、TwelveMonkeys 等上游通知 | 只用于未加密 PDF 嵌入文本与坐标抽取；BouncyCastle 加密/签名传递依赖已排除 |
| ONNX Runtime JVM | Maven `com.microsoft.onnxruntime:onnxruntime:1.21.1` | MIT | 仅 testImplementation 用于开发机 JVM 单测，不进入 APK |

许可证全文与上游通知保存在 `core/textextract/licenses/`：Apache-2.0 见 [`Apache-2.0.txt`](core/textextract/licenses/Apache-2.0.txt)，MIT 见 [`MIT.txt`](core/textextract/licenses/MIT.txt)，PdfBox 完整 LICENSE/捆绑组件条款见 [`PdfBox-LICENSE-and-bundled-licenses.txt`](core/textextract/licenses/PdfBox-LICENSE-and-bundled-licenses.txt)，NOTICE 见 [`PdfBox-NOTICE.txt`](core/textextract/licenses/PdfBox-NOTICE.txt)，组件矩阵见 [`THIRD_PARTY.md`](core/textextract/licenses/THIRD_PARTY.md)。

包体边界：W2-04 已实测 universal Debug 接入会显著增加 APK（主要来自四 ABI ONNX Runtime native 库）。阶段 S 按 D12 不构建、签名或部署生产 Release；当前组合只在开发/内部 Debug 形态保留全部 ABI 以维护 Android 12–16 与模拟器覆盖，并通过懒初始化避免未使用 OCR 时的运行时内存/加载成本。任何 Release、分发或 ABI 裁剪决策都必须在单独包体专项中重新评估，不得把当前 Debug 组合视为生产包体批准。


## 7. 设计参考与天气数据

经典现代主题参考 [Flutter](https://github.com/flutter/flutter) 控件设计，图标采用 [Material Icons](https://github.com/google/material-design-icons)。天气数据署名为 Data from MET Norway，详见[数据许可](https://api.met.no/doc/License)。其余组件与工具来源见 [README](README.md#上游项目与鸣谢)。
