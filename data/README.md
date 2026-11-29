# 校园公开数据草稿区

本目录存放按学校与主题组织的 `dis-datapack/v1` 数据草稿。当前仅有 HAUT 首批草稿，全部条目按 D1 标记为 `UNVERIFIED`，等待人工逐条对照公开来源复核；它们不是校方确认数据，也不代表实时库存、开放时间、资格结果或办理承诺。

## 目录约定

- `haut/sources/`：人类可读、适合 PR diff 审阅的草稿源文件。文件本身是完整 datapack 的 pretty JSON 表达。
- `haut/packs/`：与同名单一源文件语义完全相同的 RFC 8785 canonical JSON artifact，供 W5-01 loader / 后续签名与内容目录流程使用。
- 修改数据时只编辑 `sources/`，再重新生成 `packs/`；不要手工编辑 canonical artifact。
- 每条 item 必须带自己的 `provenance.sources`、`verifiedAt`、`reviewBy` 与 `verificationLevel`。无法从公开来源确认的字段省略，不编造。

W5-07 已提供正式贡献流水线：修改数据时先编辑 sources/，运行 node tools/datapack-contrib/build.mjs 重新生成 packs/，再用 validate.mjs、check-links.mjs 与 CI 的差异渲染 artifact 做核对；详细步骤见根目录 CONTRIBUTING.md 和 tools/datapack-contrib/README.md.
