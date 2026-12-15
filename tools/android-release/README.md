# J28 正式候选和放行记录

两条工作流仅接受在 Android 主线手动发起的首次运行。此目录不包含真实签收文件。验证脚本只读已归档的脱敏记录，不接触生产主机。生产版本由既有发布负责人按发布手册在获准环境回读。

## 归档顺序

1. 冻结 Android 和 Cloud 两个主线完整提交，核对每个 PR 的审阅记录、合并树和风险范围。按 D9 核实实现者与交叉审阅人，保留原始复核意见。冻结版本的双审记录使用下表格式，存放在 Android 仓库验收分支的 `task-notes/campus/acceptance/<tag>/reviews.json`。使用已有验收分支，在签收前保留该分支。不要为了更新验收文件而移动冻结主线。
2. 候选输入中的 `archive_branch` 只填本仓分支短名，`review_sha256` 取上述文件原始字节的 SHA-256。工作流核对双仓主线与各自推送 CI，签名前、创建草稿前均重新取证。候选附件 `CANDIDATE.json` 包含 `reviewSha256`，该文件自身也计入 `SHA256SUMS.txt`。
3. F、F2 分别核对同一草稿的正式 APK 和校验清单，独立保留证据。发布负责人核对部署目录内的 `RELEASE_COMMIT`、健康与就绪、公开入口和回退资料。将三份脱敏记录归为同目录 `acceptance.json`，保留原 `reviews.json` 字节不变。不得在公开仓库上传运行日志原文、真实账号、地址、签名材料或下载凭证。
4. 放行使用这两份文件所在的验收分支、候选运行编号、草稿编号及独立实测的三个摘要。每次检查先解析本仓分支到完整提交，再以该提交读取两个文件。放行摘要 `evidence_sha256` 对应 `acceptance.json` 文件本身，`apk_sha256` 和 `sums_sha256` 分别对应 APK 和 `SHA256SUMS.txt` 原始字节。均用 64 位小写十六进制，保留换行和编码。不要对解析后再序列化的对象取摘要。

## 机器可读字段

|对象|字段及判定|
|---|---|
|两份顶层对象与每条记录|均含 `tag`、`android`、`cloud`。标签与更新说明和构建版本一致，提交使用各自主线的 40 位小写 SHA。|
|每条记录|另含 `recordId`、`executor`、`acceptanceOutcome`、`blockers`、`notes`。记录编号全局唯一，执行者使用原审阅归档中的稳定脱敏编号。只接纳实际结果 `pass`、空阻断数组和非空审阅依据。|
|`reviews.json`|使用 `schemaVersion` 值 `cis-release-reviews/v1`。非空 `implementers` 数组列出涉及的实现者编号，`reviews` 至少含两条完整的独立审阅记录。记录须指向实际核查的变更、风险与结论。|
|`acceptance.json`|使用 `schemaVersion` 值 `cis-release-acceptance/v1`，包含 `reviewSha256` 和三个记录对象 `final`、`second`、`deployment`。|
|`final` 和 `second`|两条各自记录整数 `candidateRunId`、`draftId`，以及 `reviewSha256`、`apkSha256`、`sumsSha256`。必须匹配原双审、候选与独立下载的同包。|
|`final`|阶段 `stage` 为 `F`，`freshInstall`、`upgrade`、`regression`、`permissionsAndPrivacy` 均须为布尔真值。按冻结矩阵填写正整数 `applicable` 和与其相等的 `passed`。|
|`second`|阶段为 `F2`，`reviewedRecordId` 指向本轮 F。须核全量原件并重跑所有高风险项，`allEvidenceReviewed`、`allHighRiskRetested` 均为真。整数 `retested` 为去重重跑行数，至少为适用分母的 20% 向上取整且不超过分母。|
|`deployment`|核对 `service` 为 `cloud-in-school`，`target` 为 `production`，`releaseCommit` 为实际回读的完整提交并与 `cloud` 相同。要求 `health`、`ready`、`publicReadback`、`rollbackVerified` 均为真，依据须可追溯到部署、观察和恢复演练。|

编号每段首字符为英文字母或数字，其后可含点、下划线或连字符，可用斜杠分段，总长最多 128 个字符。比对编号忽略大小写。F 与 F2 必须为不同且未参与实现的人，可以复用符合要求的两名 D9 审阅人。脚本核验记录内容与相互关联，实际人员独立性、原始证据真实性和生产现场由既有责任人核验。平台要求的批准仍按平台规则执行。不配置额外环境或审批凭据。

## 失败处理和回归

- 任何缺件、失配、未决阻断、错误来源、过期主线或读失败均中止。双审记录改变后不得沿用旧清单。只有归档提交变化而两个受检文件字节不变时，按相同内容核验。
- 建标签与公开草稿之间再次核对双主线、候选、签收归档、附件和标签。若已建标后中止，应先保留标签和草稿，核对远端实际状态，不得移动标签、覆盖附件或盲目重试。
- 开发机在冻结检出根目录运行 `node --test --test-concurrency=1 tools/android-release/*.test.mjs`。用例仅使用内存应答和合成数据，禁止把夹具作为实际归档。离线通过不代表真实签名、部署或放行。
