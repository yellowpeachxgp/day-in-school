# UCR-003：旧版 Cloud 404 Route-not-found / 501 优雅降级与 E2EE 启用前探活

- **编号**：UCR-003
- **类型**：阶段 N 状态层修订（遵循 `MASTER_PLAN.md` §15，不修改 `feature/*/ui/**`、`core/designsystem/**`、`contracts/**` 与 Room schema）
- **审阅要求**：按 `MASTER_PLAN.md` §15 与 D9 要求，需 **2 位独立审阅者** 交叉审阅，待阶段 S 第三轮终验签收后合入
- **涉及模块**：`core/community`、`feature/teamtime`、`feature/dorm`、`feature/facilityradar`、`core/vault`、`core/school-packages`、`core/database`（仅非 schema/DAO 的 `ContentPackCatalogRepository.kt`）、`feature/settings`

---

## 1. 背景与问题定义

生产 Cloud 只读核查确认两项旧版服务端行为特征：

1. 旧版 Cloud 缺失新路由时，统一返回 HTTP `404`，JSON 错误码 `code = "NOT_FOUND"`，错误信息以 `"Route not found: "` 开头（形如 `"Route not found: GET /api/v1/..."`）；
2. 旧版 Cloud 的 `POST /api/v1/me/consents` 会忽略请求体中的 `purpose` 字段并误写预约授权记录。

在旧版或尚未开启对应功能的 Cloud 环境下，客户端此前存在两类问题：
- W4 社区三端（组队找时间、宿舍协作、设施雷达）与 W5 内容包目录会将 `404 Route not found:` 或 `501` 暴露为英文报错、普通失败态或陈旧缓存回退；
- W4-12 E2EE 同步在 `enable(...)` 流程中直接生成/导入本地密钥、持久化 `deviceId` 并调用 `POST /api/v1/me/consents`，在旧版 Cloud 上会污染预约授权记录并在本地残留无用密钥与设备状态。

---

## 2. 精确修改范围

本变更严格限定于客户端网络适配器、同步客户端与 ViewModel 状态映射层：

1. **W4 社区客户端（`core/community/CommunityClient.kt`）**：
   - 保留 403/404 权威缓存失效逻辑（并扩展至 501，确保能力关闭时绝不回退 STALE 缓存或事后复活旧快照）；
   - 在完成缓存失效之后、进入 `serverUnavailable` 之前，若响应为 HTTP `501` 或「HTTP `404` 且 `code == "NOT_FOUND"` 且 `message` 以 `"Route not found:"` 开头」，映射为 `CommunityResult.NotEnabled`；
   - `parseErrorBody` 补充顶层 `message` 回退，兼容嵌套 `error.message` 与顶层 `message` 两种错误信封；
   - 严禁把业务级 `GROUP_NOT_FOUND`、`PLACE_NOT_FOUND`、空体 404 或非 `"Route not found:"` 前缀的 `NOT_FOUND` 误判为 `NotEnabled`。

2. **W4 社区三端状态映射**：
   - **组队找时间（`TeamTimeViewModel.kt`）**：`CommunityResult.NotEnabled` 统一映射为 `TeamTimeStatus.UNSUPPORTED` 及纯中文提示 `"社区协作能力尚未启用；组队找时间不可用"`；`pollReadMessage` 对 `NotEnabled` 补充纯中文说明；
   - **宿舍协作（`CommunityDormCollaborationAdapter.kt` / `DormViewModel.kt`）**：`CommunityResult.NotEnabled` 与 `501`/`FEATURE_NOT_ENABLED` 映射为 `DormCollaborationException(DormErrorKind.UNSUPPORTED, "当前云端暂未启用宿舍协作能力", retryable = false)`，再由 `DormViewModel` 映射为 `DormScreenStatus.UNSUPPORTED`，不暴露英文 `Route not found` 或内部方法名 `listGroups`；
   - **设施雷达（`FacilityRadarRepository.kt` / `FacilityRadarViewModel.kt`）**：`404 Route not found:` / `501` 在客户端直接映射为 `CommunityResult.NotEnabled`，不触发 `PLACE_NOT_FOUND` 专用的 bbox 回退请求；`FacilityRadarViewModel` 映射为 `FacilityRadarStatus.UNSUPPORTED` 及纯中文提示 `"设施状态能力未开启"`；业务级 `404 PLACE_NOT_FOUND` 100% 保持原 bbox 回退行为。

3. **W4-12 E2EE 同步（`E2eeSyncModels.kt`、`E2eeSyncCloudApi.kt`、`E2eeSyncClient.kt`、`E2eeSyncClientFactory.kt`、`BackupCenterViewModel.kt`）**：
   - `E2eeSyncApiException` 增加 `rawMessage` 与 `isFeatureUnsupported`（匹配 `httpStatus == 501` 或 `httpStatus == 404 && errorCode == "NOT_FOUND" && rawMessage.startsWith("Route not found:")`），并修正 `uncertainOutcome` 排除 `isFeatureUnsupported`（501 不再被误判为不确定提交）；新增 `E2eeSyncUnsupportedException`；
   - `HttpE2eeSyncApi.request` 的错误解析复用 `optNullableString` 支持嵌套 `error.code`/`error.message`（含显式 JSON `null` 容错）及顶层 `code`/`message`；
   - `E2eeSyncClient.enable(...)` 在任何密钥生成/导入、本地 `stateStore.save(deviceId)` 或 `POST /api/v1/me/consents` 调用之前，**先执行只读探测 `GET /api/v1/sync/devices`**；一旦返回 `501` 或 `404 Route not found:`，立即抛出 `E2eeSyncUnsupportedException` 中止流程，保证密钥零生成、状态零落盘、`POST /api/v1/me/consents` 调用次数严格为 `0`；对 `401`/`500`/`IOException` 保持原有语义且绝不误判为 `Unsupported`；
   - `E2eeSyncClientFactory.createForTesting` 标注 `@VisibleForTesting(otherwise = VisibleForTesting.NONE)` 防止生产代码误用；
   - `BackupCenterViewModel` 将 `E2eeSyncUnsupportedException` 与 `E2eeSyncApiException.isFeatureUnsupported` 统一映射为 `SettingsUiMatrix.Unsupported`、`serviceAvailable = false` 与中文提示 `"当前云端暂未启用端到端同步"`，禁用「开启同步」入口、阻断 `openSyncConsent()` 误导弹窗，并在 `refreshSyncStatus()` 确认 `unsupported` 时同步收口此前已打开的 `consentDialog`。

4. **W5 内容包目录（`DataPackCatalogModels.kt`、`DataPackCatalogClient.kt`、`ContentPackCatalogRepository.kt`）**：
   - `CatalogFailure` 新增枚举值 `UNSUPPORTED("当前云端暂未启用内容包目录")`；
   - `DataPackCatalogClient.requireOk` 仅将 HTTP `501` 或 JSON `404`（`code == "NOT_FOUND"` 且 `message` 以 `"Route not found:"` 开头）映射为 `CatalogFailure.UNSUPPORTED`；
   - 空体 `404`、非 JSON `404`、单包缺版本 `404 CONTENT_PACK_NOT_FOUND` 及其他非 `"Route not found:"` 的 `404` 全部保留为 `CatalogFailure.NOT_FOUND`；
   - `ContentPackCatalogRepository.readInstalled()`（`core/database` 非 Room schema/DAO/实体文件）将 `CatalogFailure.UNSUPPORTED` 纳入陈旧只读回退集合 `setOf(CatalogFailure.UNAVAILABLE, CatalogFailure.NOT_FOUND, CatalogFailure.UNSUPPORTED)`：云端返回 `501` 或旧版 `404 Route not found:` 时，已安装且未下架的可信包仍可经完整摘要、Ed25519 签名、发行者信任根与元数据核验以 `stale = true` 只读打开，而 `AUTH_REQUIRED`/`ACCESS_DENIED`/`SESSION_CHANGED`/`RETIRED`/`UNTRUSTED_PUBLISHER`/`INVALID_ARTIFACT` 仍严格 fail-closed；`refresh()` 与 `install()` 继续返回/抛出 `CatalogFailure.UNSUPPORTED`；
   - `ContentPackCatalogScreen` 自动消费 `CatalogFailure.UNSUPPORTED`，展示纯中文「当前云端暂未启用内容包目录」，且既有 `ContentPackCatalogIntegrationTest` 5 项原用例零修改 100% 通过。

---

## 3. 向后兼容性与安全边界

### 3.1 向后兼容与向前演进
- **连接旧版 Cloud 时**：W4 三端、E2EE 同步、内容包目录均展示清晰的中文「未启用/不可用（UNSUPPORTED）」状态，绝不泄漏英文 `Route not found`，绝不产生无意义重试或错误写入；已安装且可信的内容包仍可本地验签以 `stale = true` 只读打开；
- **Cloud 升级启用对应端点后**：客户端无需发版或额外配置，只读探活与常规请求返回 `200` 后自动恢复完整功能；
- **业务错误零退化**：所有契约内业务级 404（`GROUP_NOT_FOUND`、`PLACE_NOT_FOUND`、`SYNC_DEVICE_NOT_FOUND`、`CONTENT_PACK_NOT_FOUND`、空体 404）均维持原有错误码、缓存清理和回退逻辑。

### 3.2 严格保留 W0-11 Fail-Closed 边界（AUTO-047）
- 本次变更 **严禁且完全未触碰** W0-11 相关文件（`CloudLogoutClient.kt`、`CloudIdentityRepository.kt`）、`contracts/**`、Room schema/DAO/实体（`HautDatabase.kt`、`core/database/schemas/**`、全部 `*Dao.kt` 与 `*Entity.kt`）、`core/designsystem/**`、`feature/*/ui/**`、`feature/automation/**`、`feature/inbox/**` 与云端代码（`core/database` 仅修改非 schema/DAO 的 `ContentPackCatalogRepository.kt` 只读回退集合并补充独立回归测试）；
- 按 `AUTO-047` 契约决策，新 Android 的明确全局解绑必须继续保持 **fail-closed**：在服务端未提供前置条件或持久提交点复核失败时，必须显式失败且零业务写入，绝不允许套用本 UCR 的「优雅降级为不可用」或静默跳过云端退出。

---

## 4. 确定性单元测试证明

全部 5 条路径均补充了端到端（HTTP 传输层 → Client → Adapter/Repository → ViewModel/Screen）确定性单测：

| 路径 | 测试文件 | 核心断言 |
|---|---|---|
| W4 通用客户端 | `core/community/.../CommunityClientTest.kt` | `404 Route not found:`（嵌套/扁平 JSON）与 `501 FEATURE_NOT_ENABLED` 先清缓存再返回 `NotEnabled`，后续离线不复活；`GROUP_NOT_FOUND`/`PLACE_NOT_FOUND`/非 Route 404/空体 404 保持 `Failure` |
| W4-07 组队找时间 | `feature/teamtime/.../CommunityTeamTimeRepositoryTest.kt`、`TeamTimeViewModelTest.kt` | 旧版 `404 Route not found:` 与 `501` 经真实客户端映射至 `TeamTimeStatus.UNSUPPORTED` 且中文提示不含英文 `Route not found`；`GROUP_NOT_FOUND` 保持 `Failure` |
| W4-08 宿舍协作 | `feature/dorm/.../CommunityDormCollaborationAdapterTest.kt`、`DormViewModelTest.kt` | 旧版 `404 Route not found:` 与 `501` 映射为 `DormScreenStatus.UNSUPPORTED` 及 `"当前云端暂未启用宿舍协作能力"`，不含 `Route not found`/`listGroups`；`GROUP_NOT_FOUND` 保持服务端失败并清缓存 |
| W4-09 设施雷达 | `feature/facilityradar/.../FacilityRadarRepositoryTest.kt`、`FacilityRadarViewModelTest.kt` | 旧版 `404 Route not found:` 与 `501` 直接返回 `NotEnabled` 且请求数为 `1`（不触发 bbox 回退），ViewModel 落入中文 `UNSUPPORTED`；既有 `PLACE_NOT_FOUND` bbox 回退单测不变通过 |
| W4-12 E2EE 同步 | `core/vault/.../HttpE2eeSyncApiTest.kt`、`E2eeSyncClientLifecycleTest.kt`、`feature/settings/.../BackupCenterViewModelTest.kt` | `enable`（新建空间与加入空间）必先发起 `GET /api/v1/sync/devices`；遇 `404 Route not found:`（含嵌套 JSON `null` 回退）或 `501` 立即抛 `E2eeSyncUnsupportedException`，**`POST /api/v1/me/consents` 调用次数严格为 `0`**、零密钥生成、零状态落盘；遇 `401`/`500`/`IOException` 不误判 `Unsupported` 且 `POST /api/v1/me/consents` 为 `0`、零密钥落盘；`BackupCenterViewModel` 落入 `SettingsUiMatrix.Unsupported`、`serviceAvailable = false`、禁用同意弹窗并在 `refreshSyncStatus` 确认不支持时同步收口已打开的 `consentDialog` |
| W5 内容包目录 | `core/school-packages/.../DataPackCatalogClientTest.kt`、`core/database/.../ContentPackCatalogUnsupportedFallbackTest.kt`、`feature/settings/.../ContentPackSettingsEntryTest.kt` | `501` 与 JSON `404 Route not found:` 映射为 `CatalogFailure.UNSUPPORTED`（`"当前云端暂未启用内容包目录"`）；空体 404 / 非 JSON 404 / 缺包 404 保留 `NOT_FOUND`；已安装可信包在 `501` / 旧版 `404 Route not found:` 下 `refresh()` 报 `UNSUPPORTED` 且 `stale = true`、`readInstalled()` 仍经完整验签以 `stale = true` 打开（信任根/摘要签名/下架/鉴权/会话变化维持 fail-closed）、`install()` 仍报 `UNSUPPORTED`；既有 `ContentPackCatalogIntegrationTest` 5 项原用例零修改 100% 通过 |

---

## 5. 门禁验证计划

所有构建、测试与安全扫描均在 `<devbox>` 上通过标准门禁执行：
- `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school feat/cis-ucr-003-cloud-graceful-degrade android`
- `ssh "$CIS_DEVBOX" "$CIS_CAMPUS_ROOT/bin/cis-gate" day-in-school feat/cis-ucr-003-cloud-graceful-degrade secrets`
