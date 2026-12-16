# tools/secret-scan

只读敏感信息扫描器，为 cis-gate 的 secrets 门禁提供仓库内容检查。脚本无第三方依赖，Node.js 22+ 可直接运行。

## 运行

    node tools/secret-scan/scan.mjs --root .
    node tools/secret-scan/scan.mjs --root . --format json
    node tools/secret-scan/scan.mjs --root . --extra-literal <运行时额外字面量>

退出码：0 表示未发现；1 表示有发现；2 表示扫描器自身、仓库状态或 allowlist 格式错误。文本输出只包含文件、行号、规则名和截断 SHA-256 指纹/长度，不打印命中内容，避免把候选秘密再次写入日志。JSON 输出额外包含 allowlist 使用计数，便于删除失效例外。

## 运行时敏感字面量

扫描器不内置、拼接或编码任何真实开发机账号、地址或 campus 根路径。运行时以下输入会参与匹配，且命中后仍只输出指纹：

- CIS_DEVBOX：解析完整值、authority、host 和用户部分；
- CIS_CAMPUS_ROOT：解析校园根路径；
- CIS_SCAN_LOCAL_LOGIN 由包装器传递自动探测的登录名，短账号也检查。
- CIS_SECRET_SCAN_EXTRA_LITERALS：按换行分隔的额外字面量；
- --extra-literal：可重复传入的额外字面量。

cis-gate 或调用方只能在进程环境/命令行参数中传入这些值，不得把真实值写入仓库。没有运行时输入时，扫描器仍执行通用 IP、user@host、服务器物理路径、Token、私钥、凭据赋值和 .env 检查。/Volumes/... 本机 worktree 路径按 AUTO-007 不属于 D16 秘密，不作为违规扫描目标。

自动采集的登录名由 `local-login` 逐处按字面值检查。默认拦截，包括 `RUN_AS`、配置项、命令参数、用户目录、账号说明及未知写法。只对匹配完整格式的金额字段、组件名、样式用法和数值常量排除误报。同行其他位置继续检查。显式开发机账号、额外字面量、主机名和目录均不使用这些例外。运行时命中不可用白名单豁免。

## 覆盖规则

1. IP 字面量：默认扫描所有非白名单 IPv4/IPv6，包括私网、公网、链路本地等可能指向真实基础设施的地址。默认白名单仅限 unspecified、loopback、RFC 3849/5737 文档地址、组播/保留地址。
2. user@host：扫描带点主机名的 user@host 形态；Kotlin 的 this/return/break/continue 标签语义会排除。合成 URL userinfo 安全测试只允许逐指纹、逐行豁免。
3. Token/Key 格式：GitHub、GitLab、OpenAI/Anthropic 风格、Stripe、Slack、AWS、Google API、JWT、npm、PyPI，以及 URI 内嵌用户名和密码。
4. 凭据赋值：扫描 JSON/YAML 中带引号或不带引号的 password/passwd/pwd/passphrase/passcode/token/cookie/secret/apiKey/accessKey 类键，覆盖 apiToken/csrfToken/loginToken/privateToken 等 token 后缀、YAML list/block/inline 形态和 shell 风格无空格小写或大写 env 赋值；扫描 plain 或 JSON/quoted Authorization: Bearer <值>。模板变量、尖括号占位符、明显拼接片段、matchedToken/mutationToken 和 HTTP set-cookie 清除头不作为命中；这不构成对 password/token/cookie 的目录级或宽泛忽略。
5. 私钥头：PEM 私钥 BEGIN 行和 PGP PRIVATE KEY BLOCK 行。
6. .env：跟踪或未跟踪的 .env、.env.local、.env.production 等文件；.env.example、.env.sample、.env.template 视为安全模板，但其中的真实凭据仍应删除。
7. 服务器物理路径（`server-physical-path`）：扫描指向服务器真实部署或备份目录的绝对路径（`/var/backups/`、`/root/`、`/srv/`、`/opt/` 下含子路径的绝对路径，支持 ASCII 与 Unicode 路径段），防止运维交接或文档泄露主机物理布局；本机 Homebrew 工具链路径须先经 `path.posix.normalize` 规范化后确认仍位于 `/opt/homebrew` 或其子目录下才放行（拦截含 `..` 穿越逃逸的路径）；仅当路径紧接在严格 RFC 3986 `scheme://[userinfo@]host[:port]`（非 `file://`，含 DNS 主机与方括号 IPv6 主机）之后时才按 URL 路径段排除，URL query/fragment 参数与管道符后的服务器路径仍会拦截；相对路径（含 `./`、`~/` 与非 ASCII 目录前缀）、变量模板前缀（如 `${HOME}`）与尖括号占位符不作为命中。
8. 已知的非网络误报会做语义排除，例如 Chrome User-Agent 中的四位版本号、OpenJDK/JDK 版本号、Kotlin 作用域标签。

这是仓库内容门禁，不替代 Git 历史审计、运行时 secret manager 或人工审阅。压缩包、图片等二进制文件不解析；超过 20 MiB 的文本文件按 1 MiB 块分块扫描并输出 warning，单行超过 1 MiB 会以退出码 2 fail-closed，不能用填充绕过门禁。JSON root 与错误中的 campus 根路径会按 CIS_CAMPUS_ROOT 脱敏。

## 白名单

allowlist.txt 是唯一的仓库级例外文件；两个仓库各自维护最小集合，不共用并集。每行格式：

    <rule> <sha256-fingerprint> <path-glob> <line> # owner=<owner> expiry=<YYYY-MM-DD> class=<class> reason=<原因>

fingerprint 是命中值本身的 SHA-256 十六进制摘要；因此白名单文件不需要写入 IP、user@host、Token、密码或 Cookie 原文。line 是精确行号；只有经安全审阅的特殊情况才可使用 *。owner、expiry、class、reason 均为必填元数据，过期或格式错误会使扫描器以退出码 2 fail-closed。

规则：

- 必须使用窄路径 + 窄指纹 + 精确行号；禁止用 ** 全仓豁免，禁止按目录、文件或规则宽泛豁免。
- 只允许 INF-01 前已经存在且经证据确认的合成测试夹具、合成 SSRF 输入、或已公开拓扑/服务地址；真实开发机、真实账号/路径、真实凭据不得豁免。
- class=synthetic-fixture 表示合成测试输入；class=topology-pending-user-review 表示生产或公开服务拓扑例外，必须单独列入用户复核。
- 每条都必须写 owner、expiry 和原因；新增或放宽白名单的 PR 需要按凭据/安全相关变更交叉审阅。
- 路径 glob 中 * 不跨目录，** 可跨目录；即使使用 **，指纹和行范围仍只允许精确命中。
- 如果同一测试文件新增另一个密码、Token、Cookie 或 IP，即使路径相同也会再次失败，必须单独审查并单独加指纹。

## 合成自测

运行：

    node tools/secret-scan/selftest.mjs

自测在临时 git 仓库中生成合成正/负例，不使用 node --test，不访问网络，不写入仓库。覆盖：quoted/unquoted JSON/YAML key、YAML list/block/inline、apiToken/csrfToken/loginToken/privateToken、lowercase/uppercase env、plain 与 JSON/quoted Authorization Bearer、句末 IPv4、压缩 IPv6、服务器物理路径（反引号/引号/中文标点上下文、Homebrew `..` 路径穿越、Unicode 路径段、URL query 参数与无空格管道符后的服务器路径，以及本机 Homebrew/DNS 与 IPv6 URL/`~/` 与变量模板/中文相对前缀/占位符负例）、超过 20 MiB 分块文件、PGP/PEM private key、运行时 extra literal、模板占位符，以及 matchedToken/mutationToken 非凭据负例。期望输出：

    SECRET_SCAN_SELFTEST_PASS positiveFindings=34 negativeFindings=0

## cis-gate 集成

cis-gate 的 secrets 门禁应在检出待测 SHA 后优先执行可执行包装器：

    tools/secret-scan/run

设置 CIS_CAMPUS_ROOT 时，包装器把当前执行账号放入 CIS_SCAN_LOCAL_LOGIN，把主机名追加到 CIS_SECRET_SCAN_EXTRA_LITERALS。两者都只通过进程环境传递。直接手工扫描可使用以下命令。

    node tools/secret-scan/scan.mjs --root .

如需让动态开发机地址、账号或 campus 根路径检测生效，可在执行前仅在进程环境中传入 CIS_DEVBOX、CIS_CAMPUS_ROOT 或 CIS_SECRET_SCAN_EXTRA_LITERALS，或追加 --extra-literal；不得把真实值写入仓库、allowlist、日志或 PR。

## R0-6 可达历史扫描

在开发机的独占目录中，从经过复核的 Android 工具提交运行。分别传入两仓完整裸库或工作树，以及终验记录冻结的完整提交 SHA。以下变量分别指向本次冻结的 Git 对象库和提交。

    tools/secret-scan/run --history --repo "$ANDROID_GIT" --sha "$ANDROID_SHA"
    tools/secret-scan/run --history --repo "$CLOUD_GIT" --sha "$CLOUD_SHA"

工具读取从指定 SHA 可达的全部提交、目录和 blob，校验对象 SHA 与原始父链。覆盖全部根提交、合并的所有父提交、合并时写入的文件、历史路径、符号链接目标字面值和提交说明。文件按路径和 blob 去重，保留文件类型与行级规则。二进制 blob 也读取并匹配可直接解码的字面值，单列其路径对象数。压缩、加密或其他嵌套内容需要另行解析，Git 提交身份头和冻结 SHA 之外的引用不在本卡扫描口径内。

扫描使用指定提交中的各仓白名单，并按冻结提交所记录的 `tools/secret-scan/scan.mjs` 对象 ID 执行对应规则口径：历史入口接受当前版本及已包含 `server-physical-path` 的五个旧版本（`dd4cad72`、`d51ae487`、`ec0c6edd`、`75b51af8`、`3d8b0a7d`），均按完整对象 ID 核对。运行时登录名始终使用当前检查。历史入口也兼容引入 `server-physical-path` 之前的两个等价旧冻结规则版本（早期 INF-01 基线 `c6edc33a8218c0b6a5de728e46a08876f7d276c6` 与阶段 N R2 基线 `343ea3bb04800de452063d713016d91b6bf55198`），扫描旧规则冻结快照时自动排除后续新增的 `server-physical-path` 规则，避免以新规则污染旧快照；其余未知规则版本仍以退出码 2 失败。未附历史证据时，只有规则、值摘要、精确路径和行号都吻合的已登记合成夹具才按夹具统计。历史移行、复制到其他路径、待复核拓扑、运行时字面值匹配和其余候选均需复核。浅克隆、缺失或损坏对象、外部子模块引用、规则版本不匹配、范围过宽或过期白名单均使扫描失败。

JSON 报告包含冻结 SHA、规则与白名单对象 ID、根提交及可达提交数、目录与 blob 数、路径对象数、完成扫描的路径对象数，以及按规则、类型和指纹归并的命中次数。每次执行默认生成随机密钥，以 HMAC-SHA-256 截取 16 位十六进制字符作为指纹。需要跨重跑比对时，由验收者在私有进程环境中提供同一随机 32 字节密钥的十六进制值（CIS_SECRET_SCAN_HISTORY_KEY）。报告不含路径、匹配值、原文、密钥或 Git 原始诊断。退出码 0 表示覆盖完成且所有命中均已闭环。退出码 1 表示覆盖完成但存在待复核项。退出码 2 表示输入、覆盖或证据核对失败。

在开发机的本卡分支上，可为 secrets 门禁进程设置 CIS_SECRET_SCAN_HISTORY_SELFTEST=1，由门禁先执行工作树与历史扫描合成自测。自测只创建临时 Git 仓库，覆盖根及合并父链、历史删除、路径与行级白名单、截短指纹、多版本冻结规则（当前版本捕获 `server-physical-path`、旧规则版本兼容并跳过 `server-physical-path`、未知规则版本 fail-closed 退出 2）、浅克隆与对象缺失。

### 审阅过的历史证据

可在历史命令末尾追加 `--evidence <证据 JSON>`。独立验收者先审阅证据文件，再在开发机用它重跑。每条记录精确绑定仓库历史基线、相对路径、完整 blob 标识、行号、规则和同行不同值的出现序号。同一 blob 出现在其他路径，或同一路径出现新 blob，均独立匹配。证据只供历史入口使用，工作树门禁仍使用原白名单。

本次成对快照的证据位于 `tools/secret-scan/history-evidence/`。Android 和 Cloud 分别使用 `day-in-school.json` 和 `cloud-in-school.json`。两份文件都保留公开拓扑的待复核状态。

证据文件的 `baseline` 必须在扫描 SHA 的父链上。登记夹具移行还会逐项核对该基线的白名单值摘要、规则、原路径、原行号及完整源码行。二进制证据记录经过结构核对的字节区间及命中字节位置，重跑时核对位置和长度。文件只保存证据位置与说明，报告保存 HMAC 截短指纹及证据文件摘要。

JSON 的 `proofs` 给出证据类型和理由，`paths` 以精确路径组织事件。每个事件依次为对象标识、行号、规则、出现序号和证据编号。文件事件使用 blob。提交说明的依赖版本使用提交对象与范围 `commit-message`。登记移行和公开拓扑再附冻结行号，二进制再附字节区间数组，每项依次是命中偏移、命中长度、数据区起点和排他的终点。二进制重跑解析 ONNX 张量或 PNG 数据块并逐个核对命中字节范围。证据重复、基线不可达、冻结登记核对失败或证据未匹配会退出 2。已确认的合成夹具、数值或压缩数据和依赖版本按具体事件闭环。公开拓扑沿用冻结白名单的用户复核要求，和其余候选一起继续使扫描退出 1。
