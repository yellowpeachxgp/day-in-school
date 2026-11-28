# W1-03b 全局搜索与实体变更历史（阶段 S）

> Feature ID：C05 / C06 / #42。本文是开发者边界说明；阶段 N 的视觉打磨只准改 UI 层。

## 范围

- `:feature:search` 提供全局搜索页：复用 Vault `CampusSearch`/Room FTS，搜索课程、考试、成绩、个人日程、课程资料及资料页级正文索引。
- 结果卡片显示命中渠道、学期/时间、deeplink 登记状态与定位语义；课程/考试/成绩/日程可跳回宿主现有课表、学业、今天页面。
- 实体变更历史抽屉复用 `ChangeJournal.history`：按发生顺序展示创建/修改/删除/恢复、操作者、时间、变更路径与 before/after CanonicalJson 摘录。
- 课程、成绩、考试、个人日程支持显式确认后的 `ChangeJournal.revert`；其他类型只读历史，不伪造可恢复快照。
- `SearchQuery` 增加可选 `termId` 与 Vault 文档时间字段范围过滤；没有该字段的索引行不会被时间筛选误报。
- Room FTS 查询先在确定 SQL 顺序下扫描全部候选并按证据 channel 分桶，再稳定分页；不得先按 updatedAt LIMIT 再内存重排。totalCount 只计逻辑命中，nextOffset 必须单调前进。
- 课程资料页级投影只把正文纳入 FTS；title/alias/code 命中统一归并到父材料。页级结果必须同时具备正文证据和合法 pageIndex 才能显示页码，缺失时隐藏/标未知，绝不默认第 1 页。

## 隐私与写操作边界

- 搜索和 journal 都只读取当前 Profile 的本机 Vault；不触发网络、云同步或学校账号访问。
- UI/ViewModel 不直接接触 DAO、outbox 或 `CampusRepository` facade 写能力；feature 装配只接收 `CampusSearch` 与 `ChangeJournal` 只读/审计接口。
- journal before/after 由 core:vault invariant 禁止携带凭据、Cookie 与秘密字段；UI 只展示摘录并保留完整审计在本机数据库。
- 撤销是真实写入，必须经一次点击加确认对话框；结果永远以新 journal 记录表达，不改写或删除旧历史。

## 组合与生命周期

- `GlobalSearchRoute` 使用 profileId + sessionGeneration 派生组合作用域 `ViewModelStoreOwner`；离开组合立即清理 ViewModel、搜索协程与 journal Flow 订阅。
- 宿主入口在当前「我的 → 全局搜索」；MainActivity 只追加 overlay 接线，不新增业务逻辑。
- PreviewFixtures 覆盖阶段 S 统一 11 态：LOADING、EMPTY、CONTENT、PARTIAL、STALE、ERROR_RETRYABLE、ERROR_TERMINAL、NEEDS_PERMISSION、NEEDS_LOGIN、OFFLINE、UNSUPPORTED。

## 已知骨架边界

- 课程资料页命中会精确显示页码/正文位置与资料实体，但 W3-04 的课程空间尚未接入宿主导航；本卡不虚报跳转，只提供诚实提示和 journal 定位。后续接线只需向 `GlobalSearchRoute` 传入 `onNavigateToKnowledge`。
- 跳转到课表/学业/今天目前是宿主级定位；课程或考试行级高亮需要对应 feature 提供公开定位接缝，不能在本卡强行扩大热点文件。
- 打开页面会对已注册的课程/成绩/考试/个人日程 contributor 做幂等 upsert 回填；它不删除 search_docs，因此不会抹掉课程资料等未注册贡献者文档，也不是全量索引重建。每行回填以快照起点时间做原子并发 guard，已有更新索引时放弃旧快照而不回写；全量重建仍必须由各领域 contributor 完整登记后单独设计。
- 未做真机或真实学校账号验证，不得标 DEVICE_TESTED / SCHOOL_VERIFIED。

## 测试入口

- quick `:feature:search`：11 态 fixtures、组合 owner、ViewModel 查询/筛选/分页/历史/撤销显式动作。
- quick `:core:vault`：SearchQuery termId 与文档时间列过滤、混合 channel 排序、>500 稳定分页、资料页正文证据/pageIndex、backfill 并发 guard，以及既有中文 FTS 验收。
- android：全模块单测、Lint、Debug 构建、依赖方向与文件行数门禁。
- secrets：仓库敏感信息扫描。
