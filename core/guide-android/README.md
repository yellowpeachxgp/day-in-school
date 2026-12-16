# core:guide-android

W5-04/W5-05 的 Android 运行时接缝，不替代 `core:guide` 的纯 JVM 规则层。

- `EmbeddedHautOpportunityPack` / `EmbeddedHautProcedurePack`：只加载编译进本模块的 HAUT 机会/办事流程 canonical artifact；artifact 与 detached Ed25519 签名分离存放，运行时仍用各自宿主固定 trust root 完整执行 `DisDatapackLoader.verify` 与 `GuidePackageLoader.loadVerified`。签名证明的是宿主内置维护 artifact 的完整性；条目来源仍全部是 `UNVERIFIED`，不得解释为学校确认。
- `VaultGuideProgressStore` 用既有 `blob_store` 存放严格 v1 基础记录与单独的 `dis-guide-procedure-materials/v1` 材料记录。材料记录以基础内容 SHA-256 绑定到 Profile、流程、定义与修订，两份记录同事务更新与清理，随同一个备份分类原子导出和恢复。旧 v14 恢复链路可读取基础的答案、步骤和提醒。新版仅合并唯一匹配的材料记录，并兼容候选曾写入的内联材料，下次保存转为分开存放。Profile 擦除沿用 `blob_store` 的既有清理链路。 正常备份导出在冻结归档中识别并拆分旧内联记录，未编辑的旧进度也可生成旧端可读的备份。源库只读。结构损坏、归属不符或同修订材料冲突会使导出停止。
- `GuideAndroidRuntimeRegistry`：按同一 `HautDatabase` 共享 store/runtime，使办事导航、机会中心与 Today Timeline 看到同一份进度，不跨 Profile 合并。

一次性签名私钥未写入仓库、构建脚本或日志；宿主只固定 raw public key。后续动态包仍必须走 W5-02 content-catalog 的独立发布信任根，不能把本嵌入调试/草稿包信任根扩张成通用发布根。

## J19 / G03 存储和网页入口

`GuidePersonalRecordCodec` 使用单独的 `application/dis-guide-personal+json`，与基础进度共用归属和事务。仅恢复唯一匹配本次基础摘要的记录。旧版读取原有进度字段，无法编辑新增记录。降级前应保留完整备份，旧版写回会改变基础摘要。档案擦除沿用原有的 `blob_store` 清理链路。

机会材料有额外有效期时，准备时间随个人记录扩展 `dis-guide-personal/v2` 保存。旧版只能看到普通勾选。已有候选记录在导出副本中转换，源库保持原样。合并恢复后，同一最高修订若还原出多份不同申请，保留所有原件并拒绝续写该项，其他项目仍可使用。

`GuideWebActions` 只在用户点按后把网页交给系统，或将指定文本复制到剪贴板。系统接受跳转与页面可访问性应分别验收。模拟用例只检查分发地址、复制内容和异常处理。
