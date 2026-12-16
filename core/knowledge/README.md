# core:knowledge — 课程知识空间与复习排程（W3-04/W3-05）

## 范围

- 课程资料（课件、PDF、照片、笔记、作业）按课程与教学周归档。
- 复用 W2-04 TextExtractPort 做 PDF 嵌入文本与图片 OCR。抽取结果初始为 UNCONFIRMED，正文保存在 Vault，用户核对确认后才进入知识检索与问答。
- PDF 核对从当前 Vault 版本的原件读取物理页数，每页均需查看原件并标记已核对。扫描和空白页标示未提取到可索引文字，确认时再次校验原件版本与摘要。
- 复用 W1-03 blob_store、search_docs/search_fts、personal_events 与 entity_journal；不新建 Room 表。
- 作业截止写成 TimelineKind.TASK_DUE / TimelineTimeSemantics.DEADLINE，由统一 Timeline 投影读取。
- 支持课程包 zip 导出（manifest、原始资料、抽取 JSON）。
- W3-05：按课程、考试/任务截止与掌握度，把复习任务以间隔重复方式排入 Timeline 空闲块；漏做块保留为 MISSED 历史并重排。

## 本地持久化

沿用 AUTO-041 的存储决策，课程资料、复习计划和自测统计复用当前档案的 Vault。

1. metadata 是小型 canonical JSON，经 versioned-knowledge-document/v1 信封写入既有 blob_store；
2. 原始文件与抽取 payload 是不可变 blob；原始字节在 blob_store 使用 application/octet-stream 作为内容身份，导入方声明的 MIME 只保存在 metadata，避免同字节跨课程/标签冲突；大 blob 读取经 SQLite substr 分块，绕开 CursorWindow 单行上限。metadata 只保存 blobId/SHA-256/统计，实体 journal 不塞大正文；
3. course_materials 逻辑实体类型为 COURSE_MATERIAL，页级搜索投影为 COURSE_MATERIAL_PAGE；review_tasks 逻辑实体使用既有 REVIEW_ITEM；
4. 有学期的新资料按课程和学期区分，同学期的旧记录仍沿用原始标识。`review-task/v1` 的可选 `quiz` 保存题目页行、作答次数、答错次数和最近是否正确，旧文档可直接读取。

这不是 DataStore 草案，也不是内存 mock：数据真实落在 W1-03 Vault 表内，并受既有 ProfileDataWiper 对 personal_events/entity_journal/domain_outbox/search_docs/search_fts/blob_store 的全量擦除覆盖。由于未新增表，本卡无需也无法单独注册新表擦除项。

## 组合入口

KnowledgeRuntimeFactory.create(database, scope, textExtractor) 返回 KnowledgeRepository。应用层只需要注入当前 profile 的 HautDatabase、精确 SchoolAccountScope 与 W2-04 抽取端口。repository 实现 AutoCloseable；若门面早于账号库销毁，集成方必须 close 以释放 W1-03 outbox 的 Room invalidation observer。课程操作和文件选择器由 [课程空间](../../feature/knowledge/README.md) 管理。

## 搜索定位

已确认的抽取正文按页切分并写入 FTS。知识空间查询也会根据当前资料快照过滤旧版留下的待确认正文页。搜索命中后重新读取行级 payload，返回零基 pageIndex、lineIndex 与 PDF point/图片像素 bounds。UI 展示时转换为一基页码，笔记使用 TEXT_LINE 坐标。

## W3-05 复习排程

`TimelineReviewScheduler` 是编排入口：调用方显式传入 scope、排程窗口、校区时区/`SlotConstraints`、统一 `TimelineService` 与 `KnowledgeRepository`。排程窗口最多 62 天； tentative 事件在复习排程中一律保守按占用处理。

1. **间隔重复**：`dis-spaced-repetition/v1` 按有效掌握度选择阶梯：低掌握度 0/1/3/7 天，中等 0/2/6 或 0/3/8 天，高掌握度 0/7 天；每个漏做块使有效掌握度额外降低 10 点。`estimatedMinutes` 视为本轮总投入，按实际轮次均分并向上取整到 30 分钟。
2. **求解器复用**：每个任务的完整多次复习序列先合成候选方案，再编码为 W3-02 `TimetableSolver` 的 offering 候选。求解器统一处理跨任务互斥与固定 Timeline 占用，结果再经 `ScheduleVerifier` 独立校验；校验失败 fail-closed，不写新排程。
3. **冲突语义**：课程、考试、个人日程和既有复习块都通过 Timeline busy interval 参与精确空闲计算；候选再投影到 30 分钟教学网格做独立硬约束验证。考试 deadline 通过 COURSE link 或考试标题与课程名精确匹配识别；任务 `dueAt` 与未来考试取最早者。
4. **Timeline 集成**：`ReviewTask.schedule` 仍是 blob_store 中的权威状态；`upsertReviewTask` 把 PLANNED/DONE/MISSED 块投影为 `personal_events` 的 `REVIEW_BLOCK`，与任务写入共享 Vault writeGroup。撤销任务写入时派生事件按既有因果撤销一起恢复/删除。
5. **重排与幂等**：重跑只替换未来 PLANNED 块；DONE/MISSED 历史块保留，且历史块不占 32 个未来 PLANNED 块配额，连续漏做仍可重排。过期未完成块先落库为 MISSED 并增加 lapseCount，再生成替代块，因此「重新安排不丢任务」。相同实际系列/序号/start/end 下重跑复用原 planRevision 与 TimelineEventId；targetStart 的时钟漂移本身不改变身份，也不制造重复 personal_events。

课程空间通过 `CourseReviewPlan` 限定学期和待做任务。传入已选择的考试 ID 后，仅该考试参与截止计算，其他考试仍保留时间占用。空集合表示不绑定考试。无解且存在无法替换的未来时段时，保留原有计划。

## W3-06 课程资料问答（BYOK）

`KnowledgeQaService` 先在本机 FTS/行级 payload 中检索证据并生成 `KnowledgeQaPreparation`，再经 W2-06 `AiProviderPort` 预览与单次 consent 发送；它不会接触或保存 Key。答案协议要求模型只引用 E1..En，客户端只接受 `USER_CONFIRMED` 抽取证据中的 ID；无效、编造或 UNCONFIRMED 引用一律丢弃，相关句子保守标为「模型补充」。证据保留零基 pageIndex/lineIndex，UI 展示时才转成一基页/行。

问答入口按 Profile 注入 `KnowledgeRuntimeFactory`、懒加载 TextExtractPort 与 `AiAndroidService`。组合销毁时关闭仓储与抽取资源。用户可选择文件归档，也可按课程查看待确认项，在本机逐页对照原件与抽取行。`setExtractionConfirmed` 在事务内核对当时显示的资料版本并更新索引。照片入口与 OCR 引擎使用同一份像素预算。

发送和取消事件携带当前界面显示的预览标识。ViewModel 在锁内校验和领取一次待发快照，随后才签发当次同意。已确认原文的引用仍须逐字匹配该次预览中的单条本地抽取行。
