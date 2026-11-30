# 内容包发行者公钥

发布方应核对学校范围和 Cloud 内容目录里对应发行者的 Ed25519 公钥指纹，并将审核后的**公钥**写入工作树之外的 JSON。JSON 顶层是学校 ID 到公钥 Base64 数组的映射。每校可配置 1–8 把公钥，接受 raw Ed25519 和 X.509/SPKI 公钥编码。Cloud 的 `trusted_keys` 按指纹索引，Android 按授权学校分组，维护者应逐项核对同一把公钥。

常规宿主构建通过 Gradle 属性 `cisContentPackPublisherKeysFile` 传入该 JSON 的绝对路径。可用环境变量 `ORG_GRADLE_PROJECT_cisContentPackPublisherKeysFile` 传入。Settings 模块在各变体合并资产时校验公钥格式，并把结果装入 `content-packs/trusted-publishers.json`。配置文件缺失、格式不合法或含不支持的键时，显式配置的构建会失败。省略构建属性时打包空映射，当前档案仍可看目录。

开发机回环用例通过 `cisContentPackTestPublisherKeysFile` 传入合成供应端生成的公钥映射。该属性仅用于 Debug，正式公钥属性的优先级更高。测试程序 `src/test/fixtures/content-packs/cloud-loopback.mjs` 在隔离环境读取已冻结的 Cloud 源码、受限临时目录和宿主默认 TLS 主机名三个参数，现场生成合成版本和测试证书。把该目录下的 `receipt.json` 通过 `CIS_C19_LOOPBACK_RECEIPT` 交给开发机的 Settings 门禁，测试从实际设置入口经过 Cloud 目录、详情、二进制读取、宿主验签和 Room 安装。回执只供回环测试进程使用。
