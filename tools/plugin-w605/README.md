# W6-05 零修改宿主严格证明（Android）

## 为什么废弃 HEAD^{tree} 自证

旧证明在同一提交内比较测试执行前后的 `git rev-parse HEAD^{tree}` 与 APK SHA-256。
它没有证明力：插件夹具与宿主支持代码本就在同一棵树里，树哈希在测试前后不变
是同义反复，无法说明「安装运行第三方插件不需要修改宿主」。

## 严格证明方法论（zero-host-proof.sh）

1. 从不含 W6-05 的 main 提交检出两份干净源码（tree A / tree B）。
2. tree B 注入第三方插件 zip（仓库根 examples/、app 模块内、ui-runtime 模块内
   三个代表性位置）；tree A 保持纯净。
3. 两树分别以 `--no-build-cache` 独立构建 `:app:assembleDebug`——每个任务都真实
   执行，缓存命中不能冒充相等——逐 entry 比较两个 APK（compare-apk.py）。
4. 整文件不一致时构建第三份对照 A2：A 与 A2 之间已不一致的 entry 属于构建噪声；
   在对照中稳定却仅在注入插件后变化的 entry 才是插件干扰，出现即判 FAIL。
5. 全程 untracked 源文件全覆盖审计（`git status --porcelain -uall`）：tree A 必须
   保持纯净，tree B 只能出现注入 zip。
6. 生产源码零特例扫描：clean 树 `*/src/main/` 内不得出现插件/发布者 id。

A==B（或全部内容 entry 相等）即证明：插件包文件的存在不影响宿主二进制；
插件是纯粹运行时数据，经公开签名安装链进入运行时数据分区。

## 运行时非干扰证据（PluginRuntimeNonInterferenceTest）

门禁内单元测试证明另一半：第二发布者插件全生命周期只写临时 Profile 分区，
宿主源码树零写入（全量 untracked 审计前后一致）。它明确不是零修改证明本身。

## 执行

```bash
tools/plugin-w605/zero-host-proof.sh \
  --main-sha <不含 W6-05 的 main 提交> \
  --plugin-dir <含插件 zip 的目录> \
  --evidence-dir <证据输出目录>
```

证据：`zero-host-proof-evidence.json`、两端 APK、逐 entry 比较报告。
