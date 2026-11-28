# feature:selectionsandbox（W3-03）

选课沙盘骨架 UI 与组合边界：

- M3 默认组件，覆盖阶段 S 统一 11 态 PreviewFixtures。
- 页面包含约束编辑、草稿冲突/失效证据、无解解释、本次求解方案、已保存方案与最多 3 个方案对比。
- CourseSandboxRoute 使用 profileId + sessionGeneration 的组合作用域 ViewModelStoreOwner；离开组合即清理 ViewModel、取消求解并关闭会话独占存储。
- VaultCourseSandboxScenarioStore 不新增 Room 表，按 AUTO-041/042 的过渡模式把版本化 canonical JSON 存入既有 blob_store，保存/删除进 journal，随 Profile 擦除；重复保存同一求解签名幂等。
- “导出为草稿”只写本地 :core:selection SelectionDraftStore，仍需用户在学校系统自行操作；本模块没有网络提交入口。

主导航与真实课程目录 Provider 装配不在本切片内；集成方注入 CourseSandboxInput 的 contextProvider、draft store 与 scenario store。
