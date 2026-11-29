# 外部贡献示例 fixture（W5-07）

这是完全虚构的 example 学校数据，只用于 CI 自证「外部贡献者修改 pretty source → 重新生成 canonical artifact → Schema 校验 → 差异渲染」链路。

- base：模拟 PR 合并前已存在的数据包。
- head：模拟外部贡献者 PR 后的数据包。
- example.org 是保留文档域；该 fixture 不声称真实学校事实，所有条目仍为 UNVERIFIED。

selftest 会把 base/head 放入临时 git 仓库形成两个提交并运行 render-diff.mjs，不会访问真实学校系统。
