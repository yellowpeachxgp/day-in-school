# datapack-contrib：dis-datapack 数据贡献流水线（W5-07 / C19）

> 这是**数据贡献工作流**，不是 Android 或云端运行时功能。它服务于 data/ 目录中的公开来源数据草稿：贡献者只编辑 pretty source，工具生成 canonical artifact，并在 PR 中自动完成 Schema 校验、链接存活检查和差异渲染。

## 目录形态

    data/<schoolId>/sources/<packId>.json   # 人类编辑的 pretty JSON，唯一手写来源
    data/<schoolId>/packs/<packId>.json     # RFC 8785 exact canonical artifact，只由 build.mjs 生成

约束：

- 文件名必须等于 <packId>.json，目录名必须等于 artifact 的 schoolId。
- 每个 item 必须自带完整 provenance.sources / verifiedAt / reviewBy / verificationLevel；代理整理或未经独立复核的数据保持 UNVERIFIED。
- 无法从公开来源确认的字段省略，不编造；公开页面无法匿名读取的 URL 不能当作公开来源。
- canonical artifact 的 UTF-8 字节必须正好等于 RFC8785(parse(pretty source))；不要手改 packs/。

## 命令

    # 修改 sources 后重新生成 canonical artifact（原子写入）
    node tools/datapack-contrib/build.mjs

    # 只检查，不写文件；CI 的 validate 使用同一逻辑
    node tools/datapack-contrib/build.mjs --check

    # Schema + 贡献策略 + source↔canonical exact-byte 一致性
    node tools/datapack-contrib/validate.mjs

    # 检查全部 source URL；也可以传入变更过的 source 文件缩小范围
    node tools/datapack-contrib/check-links.mjs
    node tools/datapack-contrib/check-links.mjs data/haut/sources/haut.procedures.json

    # 对两个 git 修订渲染人工核对视图
    node tools/datapack-contrib/render-diff.mjs --base origin/main --head HEAD --output build/datapack-diff.md

    # 本地完整静态门禁：语法、fixture 自证、真实 data/ 校验
    node tools/datapack-contrib/selftest.mjs
    tools/datapack-contrib/run

以上命令只依赖 Node.js ≥22 内置模块，不需要 npm install，也不要求贡献者构建 Android。

## 校验语义

validate.mjs fail-closed：

1. pretty source 必须是严格 UTF-8/JSON；重复 key、尾随垃圾、坏 escape、非有限数字直接失败。
2. 复用 W5-01 云端 packages/datapack 逐字节复制的手工 Schema 镜像校验六类 datapack item；vendor 文件摘要在 lib/vendor/SHA256SUMS.txt 中钉住，selftest 会防漂移。
3. canonical artifact 必须自身 exact-canonical 且与 pretty source 生成字节完全一致。
4. 检查 packId/schoolId/文件名/目录、item id 重复、reviewBy >= verifiedAt、item 级完整 provenance、危险控制字符；任何 HTTPS 字符串携带 userinfo（包括空 userinfo）都按贡献策略拒绝。

check-links.mjs 只检查 sources 中声明的公开来源 URL：

- GET 请求跟随最多 5 次重定向；最终必须仍是 HTTPS 且目标为公网地址。
- 私网、loopback、link-local、保留/文档 IP、.local/.internal/.lan 主机名以及解析到这些地址的域名失败；IPv4-mapped/IPv4-translated/NAT64/6to4/ISATAP/Teredo 等 IPv6 内嵌 IPv4 会递归按同一 IPv4 私网规则判定，避免把链接检查变成 SSRF。DNS 预检无法完全消除 rebinding 竞态，因此该检查只能运行在无秘密的 GitHub 托管 runner/开发机校园隔离环境，不得改挂自托管公开仓库 runner。
- 2xx 通过；401/403 视为「不是可匿名读取的公开来源」；404/410、DNS/TLS/超时和 5xx 失败。429/5xx/网络错误有有限重试。
- 并发默认 4、单请求超时 12 秒；不携带 Cookie、Token 或用户账号。

render-diff.mjs 只读 git 对象，输出 Markdown：总览、source↔canonical 一致性、artifact SHA-256、元数据变化、来源 URL 增删、item 新增/移除/逐字段修改。报告是人工核对辅助，不代表内容已被校方或维护者核验。

## CI 行为

.github/workflows/datapack-contrib.yml 在 data/、本工具或文档变化时运行三个作业：

1. schema-canonical：执行 tools/datapack-contrib/run，包含外部贡献模拟 fixture 的 base/head 双提交差异渲染自证。
2. diff-render：对 PR base..head 渲染 Markdown，写入 GitHub Step Summary，并上传完整 datapack-contribution-review artifact。
3. source-links：只对 diff 修改且仍存在的 data/*/sources/*.json 检查 URL；未修改 source 时显式跳过。结果上传 datapack-link-check artifact。

## 安全与诚实边界

- 本工具不签名、不发布、不下架，也不修改 content-catalog；维护者签名和云端发布仍属 W5-02 运营流程。
- 本工具不访问学校账号、不登录、不绕过验证码或访问控制；401/403 不会重试成“可用”。
- UNVERIFIED 不因 CI 绿灯升级。链接可达只证明当时可匿名取得响应，不证明页面仍支持该事实陈述。
- fixture 中的 example 学校完全虚构，仅用于流水线自证。
