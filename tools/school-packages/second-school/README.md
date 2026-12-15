# J18 A06 第二校离线验收与宿主接线

本目录的云杉学院、校区、楼宇、课程和发布者都是合成资料，统一为 UNVERIFIED。无需真实学校账号、线上接口或正式签名。学校包给出本机共享的公开目录，个人课表仍按身份分库存放。

## 使用的文件

| 文件 | 用途 |
|---|---|
| [sample-academy-1.0.0.json](sample-academy-1.0.0.json) | 首版含两个校区、树维协议声明、松林校区旧馆及课表读取声明 |
| [sample-academy-1.1.0.json](sample-academy-1.1.0.json) | 同一学校、同一发布者，校名和示意图更新为新版与新馆，增加未核验的成绩读取声明 |
| [sample-timetable.json](sample-timetable.json) | 仅从导入中心读取的标准离线课表，含一门合成课、18 周和第一节起止时间 |

两个学校包以普通文档从宿主外导入，不预置第二校标识或资料。一次性合成签名的公开校验材料只在 [debug 资源](../../../core/database/src/debug/assets/cis-schools/publishers.json)，没有私钥。正式构建不信任此发行者。若正式发行需要学校包，需另行审核学校资料发布者并由宿主交付相应的公开校验材料，不能从待验文件接收信任根。

## 主线程装配

本分支未修改 MainActivity。原来的学校中心、建档、切换和导入回调已经可用。学校中心在路由中订阅目录。其他页面若还直接使用建会话时的学校快照，在本次身份存续期间可能显示更新前的名称或能力。请由负责全局装配的同事按以下位置接入即时更新。

1. 在 MainActivity.kt 计算 isHautCampus 的组合函数中订阅目录。独立分支在约 395 行，batch43 约 458 行。保留原有擦除状态检查、会话实例和导航限制。

```kotlin
val schoolSnapshot by cn.edu.haut.campus.core.database.InstalledSchoolDirectory.state.collectAsState()
val activeSchool = schoolSnapshot.schoolFor(activeSession)
val isHautCampus = activeSchool.id == SchoolDirectory.HAUT_SCHOOL_ID
```

2. 将三处传入 `activeSchool = activeSession.school` 的参数改为 `activeSchool = activeSchool`。独立分支约 698、809、861 行，batch43 约 780、896、948 行。不要通过复制 ActiveSession 或重建账号协调器触发刷新。
3. 学校中心入口约 513 行，batch43 约 579 行。可显式传 `directory = schoolSnapshot.directory`，保留 `sessions`、`activeSession`、`onSwitchProfile` 以及 `onOpenOfflineImporter = { overlayScreen = "importer" }`。保留 batch 中的切换来源核对。导入器使用当前 repository，非工大只呈现离线文件与文本入口。
4. 保留原来的工大在线服务与同步限制。包内地图只展示签名覆盖的相对位置和本地说明，不注册导航、网络教务、图书馆或水电的真实提供方。九类协议说明来自 ProtocolGatewayRegistry 的只读描述符。

## 主线程验收

使用隔离的调试构建，将三份 JSON 放到设备本地文档目录。初次验收前不应有此学校包。

1. 从学校中心打开“管理离线学校包”，选择首版。核对发布者和范围，取消后搜索“云杉”应为空。再次选包确认后可搜索，详情显示旧馆、离线限制和未核验来源。
2. 在详情创建离线身份，回到列表切换，再打开第二校详情。非本校身份不得看到“为当前身份导入离线课表”。在本校进入导入，检查没有工大登录、网页或示例教室。
3. 选择课表文件，核对差异和校历后保存。应看到合成离线课、松林模拟教室，第一节为 07:55–08:40。切回原身份，原课程与作息完全不变。重启并切回云杉学院，资料和课表仍在。
4. 确认新版后，目录名称、服务说明、主校区示意图及未核验成绩声明同步改变，原身份及课程不变。停用后目录不再列出该校，保留离线身份和课程。停用时回退仍保持停用，重新启用后只显示旧馆与首版能力。
5. 修改包内学校名再试导入，或选错课表文件，均应拒绝激活。未确认、写入失败、切档后的旧确认不得覆盖现有版本。学校包不请求网络权限，不能替换内置学校。

开发机测试模块为 `:core:school-packages`、`:core:database`、`:feature:settings`、`:feature:importer`。重点复跑 SignedSchoolCatalogTest、PackageInstallerTest、SecondSchoolSessionTest、SchoolPackageEntryTest、OfflineSchoolImporterTest 和既有九协议合同回归 NineProtocolMatrixContractTest（`:core:academic-protocols`）。第二校会话回归从文件重建目录后切档，设备冷启动仍需单独验收。

## 资料边界

学校包外壳只接受 manifest、profile、signature。profile 的规范 JSON 字节作为 profile/school.json 交给现有 dis-campus-plugin/v1 验签与文件摘要流程。校区列表第一项是主校区，升级不能改变该标识或时区。预览、确认、重启和回退都重新核验。最大单包 128 KiB，目录最多 32 校、总计不超过 4 MiB，每校只保留当前和上一版。停用和回退不修改身份库。合成包不证明真实学校适配，D05 快递提供方另行验收。
