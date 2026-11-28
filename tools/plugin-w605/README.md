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
4. 整文件不一致时构建第三份对照 A2 只作诊断：A/A2 已不一致的 entry 说明构建
   噪声，稳定却在注入插件后变化的 entry 说明插件干扰；两者都不能放行，因为
   AC-35 要求 Debug APK SHA-256 完全相等，内容级相等不得降级冒充通过。
5. 全程 untracked 源文件全覆盖审计（`git status --porcelain -uall`）：tree A 必须
   保持纯净，tree B 只能出现注入 zip。
6. 生产源码零特例扫描：clean 对照树与**被审分支 checkout** 的 `*/src/main/`
   都不得出现插件/发布者 id；只扫 clean 树会是空转，因为 clean main 本来就不含本分支。

A==B（整文件 SHA-256 相等）证明的是封闭实验边界内的事实：注入的插件 zip
不进入、也不影响宿主 Debug APK 构建输入与产物。它必须与运行时分区非干扰测试、
被审分支生产源码零特例扫描一起阅读，才支撑「第三方插件经公开签名安装链作为
运行时数据进入宿主，而不需要修改宿主」的结论；不把它单独夸大成完整证明。

## 运行时非干扰证据（PluginRuntimeNonInterferenceTest）

门禁内单元测试证明另一半：第二发布者插件全生命周期只写临时 Profile 分区，
宿主源码树零写入（全量 untracked 审计前后一致）。它明确不是零修改证明本身。

## 执行环境与写入边界

- 设计执行环境只有 devbox；本机 Mac 不执行 Gradle/证明构建。脚本自身只是 bash/python/git，
  但两次（必要时三次）APK 构建必须走 campus 构建槽与 `cis-gradle` 资源护栏。
- `--evidence-dir` 为必填；campus 验收还应显式传入 `--work-dir`，二者都应位于 campus 专用
  build/artifacts 区域；脚本在其中创建并清理 git worktree，写出 APK、逐 entry 比较报告和
  `zero-host-proof-evidence.json`；运行日志由调用方用 tee/重定向捕获，不是脚本主动写文件。
  不写入被审分支源码树；tree A 全量 untracked 审计必须为空，
  tree B 只允许注入 zip。
- 若省略 `--work-dir`，脚本会在系统临时目录创建一次性 worktree；这不改变证据结论，但
  campus 验收应使用 campus-root 内目录以便清理和审计。

## 执行

```bash
tools/plugin-w605/zero-host-proof.sh \
  --main-sha <不含 W6-05 的 main 提交> \
  --plugin-dir <含插件 zip 的目录> \
  --evidence-dir <证据输出目录> \
  --work-dir <campus-build-scratch目录>
```

证据：`zero-host-proof-evidence.json`、两端 APK、逐 entry 比较报告。
