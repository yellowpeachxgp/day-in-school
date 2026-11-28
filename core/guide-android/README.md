# core:guide-android

W5-04/W5-05 的 Android 运行时接缝，不替代 `core:guide` 的纯 JVM 规则层。

- `EmbeddedHautOpportunityPack` / `EmbeddedHautProcedurePack`：只加载编译进本模块的 HAUT 机会/办事流程 canonical artifact；artifact 与 detached Ed25519 签名分离存放，运行时仍用各自宿主固定 trust root 完整执行 `DisDatapackLoader.verify` 与 `GuidePackageLoader.loadVerified`。签名证明的是宿主内置维护 artifact 的完整性；条目来源仍全部是 `UNVERIFIED`，不得解释为学校确认。
- `VaultGuideProgressStore`：把 `dis-guide-progress/v1` 快照存入既有 `blob_store` owner 分区，不新增 Room 版本；`blob_store` 已在备份与全量擦除链路内。每次修订写入新内容寻址 blob 并清理同一 owner 的旧 blob，读取多个崩溃残留时按 revision 确定性选最新。
- `GuideAndroidRuntimeRegistry`：按同一 `HautDatabase` 共享 store/runtime，使办事导航、机会中心与 Today Timeline 看到同一份进度，不跨 Profile 合并。

一次性签名私钥未写入仓库、构建脚本或日志；宿主只固定 raw public key。后续动态包仍必须走 W5-02 content-catalog 的独立发布信任根，不能把本嵌入调试/草稿包信任根扩张成通用发布根。
