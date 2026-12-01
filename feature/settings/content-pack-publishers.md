# 内容包发行者公钥

发布方应核对学校范围和 Cloud 内容目录里对应发行者的 Ed25519 公钥指纹，并将审核后的**公钥**写入工作树之外的 JSON。JSON 顶层是学校 ID 到公钥 Base64 数组的映射。每校可配置 1–8 把公钥，接受 raw Ed25519 和 X.509/SPKI 公钥编码。Cloud 的 `trusted_keys` 按指纹索引，Android 按授权学校分组，维护者应逐项核对同一把公钥。

常规宿主构建通过 Gradle 属性 `cisContentPackPublisherKeysFile` 传入该 JSON 的绝对路径。可用环境变量 `ORG_GRADLE_PROJECT_cisContentPackPublisherKeysFile` 传入。Settings 模块在各变体合并资产时校验公钥格式，并把结果装入 `content-packs/trusted-publishers.json`。配置文件缺失、格式不合法或含不支持的键时，显式配置的构建会失败。省略构建属性时打包空映射，当前档案仍可看目录。

开发机从选定的 Android 提交运行 C19 入口，并传入两仓完整 SHA。分支应由调用方独占且已推到开发机。以下命令在开发机执行。

```bash
git --git-dir="$CIS_CAMPUS_ROOT/repos/day-in-school.git" show "$android_sha:tools/devbox/cis-c19" |
  python3 - "$branch" "$android_sha" "$cloud_sha" quick
```

`quick` 使用标准 Settings 模块门禁。改用 `android` 或 `android-full` 先运行 `secrets`，最后执行对应标准 Android 门禁。这使同头检出保留全量 JUnit、Lint、APK 和截图原件，具体检出位置见归档的 `android-checkout.txt`。构建使用校园门禁的资源锁和单个 Gradle worker。入口将合成公钥映射交给 Debug 资产，将短期身份回执交给隔离测试档案，并核验 Settings 回环用例实际执行 1 项且零跳过。入口从精确 Android 提交的 `NetworkProxyConfig.DEFAULT_CLOUD_API_BASE_URL` 生成临时证书，使用封闭回环代理实测主机名匹配、错主机拒绝，以及代理拒绝其它目标。入口输出本次受限归档的位置，归档含成对 SHA、脚本摘要、TLS 回执、HTTP 事件、JUnit 和退出码。

收到中断时，已启动的标准门禁先持锁收尾。入口先归档真实门禁退出码、精确检出位置和已生成的 C19 JUnit，再记录信号退出码和回收本次合成供应端。
