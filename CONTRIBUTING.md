# Contributing

欢迎贡献。本仓库阶段 S 的核心协作约束见根目录 [AGENTS.md](AGENTS.md) 与 [SYSTEM_CONTRACT.md](SYSTEM_CONTRACT.md)；本文件只补充外部贡献者最常接触的数据贡献流程。

## 数据贡献：data/ 公开来源数据包

data/ 存放 dis-datapack/v1 草稿。贡献者**只编辑**：

    data/<schoolId>/sources/<packId>.json

然后用流水线重新生成：

    data/<schoolId>/packs/<packId>.json

### 事实与来源要求

1. 只使用公开网页或可匿名访问的公开资料；不要登录学校系统、绕过验证码、使用他人账号或抓取非公开数据。
2. 每条 item 必须带自己的 provenance.sources、verifiedAt、reviewBy、verificationLevel。
3. 未经人工独立核对的数据保持 UNVERIFIED；CI 绿灯、链接可达或格式正确都不是事实核验，不得升级验证等级。
4. 公开来源没有写明的字段请省略，不要猜测办公时间、房间号、材料、费用、实时库存、资格结果或办理承诺。
5. 来源 URL 必须可匿名 HTTPS 访问；401/403、需要校园网/登录/机器人验证的页面不能作为公开来源。
6. 年度通知中的日期只作为该年度事实，不外推成固定规则。

### 修改步骤

    # 1. 编辑 data/<schoolId>/sources/<packId>.json

    # 2. 重新生成 canonical artifact
    node tools/datapack-contrib/build.mjs

    # 3. 本地校验（Node.js ≥22，无需 npm install）
    node tools/datapack-contrib/validate.mjs
    node tools/datapack-contrib/check-links.mjs data/<schoolId>/sources/<packId>.json

    # 4. 提交 PR 前可查看人工核对视图
    node tools/datapack-contrib/render-diff.mjs --base origin/main --head HEAD --output /tmp/datapack-diff.md

请把 sources/ 与重新生成的 packs/ 放在同一个 PR。不要手工编辑 canonical artifact。PR CI 会自动执行：

- 严格 JSON、datapack Schema、贡献策略和 exact canonical 一致性；
- 外部贡献模拟 fixture 的端到端自证；
- 变更 source URL 的公开可达性；
- 面向维护者人工复核的 Markdown 差异渲染 artifact。

详细工具语义、安全边界和故障排查见 [tools/datapack-contrib/README.md](tools/datapack-contrib/README.md)。

## 其他贡献

- 运行时功能、云端 API、契约和插件安全不适用本数据流程；请按 AGENTS.md 的任务卡、契约先行和审阅规则执行。
- 不要在 PR、日志、issue 或文档中写入真实开发机地址、账号、Token、Cookie、私钥或非公开个人信息。
