# 阶段联调验收 stage-12

## 冻结点与合并链

| 项目 | 现场证据 |
|---|---|
| 验收角色 | 2026-11-29 UTC，槽 10 独立执行，交叉复核待主代理安排 |
| Android 主线 | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` |
| Cloud 主线 | `31be5478ba7fc165b8b710b945502803c00ca290` |
| Android Git tree | `abbb9b05b2f041e1a970ece5b9f230bab0cc29b9`，与 `train/cis-022` 的 `688584048d107df07cf9380e79eef362b94fef73` 一致 |
| 证据索引 | [stage-12.jsonl](evidence/stage-12.jsonl) |

启动前逐仓核对 GitHub 和开发机裸库 `main`，四个引用与冻结点一致。Android 首父链从 `f0145b0cbef627dfa6a229d2e7287143a5b18cbf` 依次包含以下双父合并。开发机两仓 `acc/cis-stage-12` 分支固定到各自冻结点。

| PR | 合并 SHA | 验收范围 |
|---|---|---|
| [Android #192](https://github.com/yellowpeachxgp/day-in-school/pull/192) | `cdbd662d73cb664bf661a1cc4f4afac63cbb813f` | C28 权威契约同步 |
| [Android #190](https://github.com/yellowpeachxgp/day-in-school/pull/190) | `93385cd44e088a1d8e6a47d19b12a78bcc48b90e` | R0-2 旧库迁移保真 |
| [Android #191](https://github.com/yellowpeachxgp/day-in-school/pull/191) | `0f1d480d1a57ef639f6ab620cb30d9cc954bd50e` | R0-7 / C26 四款旧小组件截图 |
| [Android #193](https://github.com/yellowpeachxgp/day-in-school/pull/193) | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | stage-9 原始失败和 stage-10 复验证据 |
| [Cloud #41](https://github.com/yellowpeachxgp/cloud-in-school/pull/41) | `31be5478ba7fc165b8b710b945502803c00ca290` | C28 权威契约与运行时对照 |

#193 的报告和索引已包含在本轮 Android 冻结提交。[stage-10 报告](stage-10.md)记录此前的版本对、stage-9 退出 143 与三个 Loading 用例的复验。[stage-10 机读证据](evidence/stage-10.jsonl)

## AUTO-024 主线双向补偿

| 开发机命令参数 | 精确执行 SHA | 对端主线精确 SHA | 开始 UTC | 实际退出码 / 耗时 |
|---|---|---|---|---|
| `day-in-school main contracts` | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | `31be5478ba7fc165b8b710b945502803c00ca290` | 12:24:10 | 0 / 7 秒 |
| `cloud-in-school main contracts` | `31be5478ba7fc165b8b710b945502803c00ca290` | `32cc8e3872af694fdffd8e01d07f7598ae0c248a` | 12:24:10 | 0 / 0 秒 |

两个 `cis-gate` 进程的实际退出码与门禁摘要均为 0。日志分别确认 `contracts match` 及上表对端提交。完整日志、摘要和资源采样在重新使用构建目录前已归档。

- Android 原始日志 `<campus-root>/logs/day-in-school/main/32cc8e3872af694fdffd8e01d07f7598ae0c248a-contracts.log`，归档 `campus://artifacts/cis-stage-12/32cc8e3872af694fdffd8e01d07f7598ae0c248a/main-contracts/`
- Cloud 原始日志 `<campus-root>/logs/cloud-in-school/main/31be5478ba7fc165b8b710b945502803c00ca290-contracts.log`，归档 `campus://artifacts/cis-stage-12/31be5478ba7fc165b8b710b945502803c00ca290/main-contracts/`

## R0-3 云端全量与真实 PostgreSQL 迁移

| 门禁 | 执行 SHA | 首轮开始 UTC | 实际退出码 / 耗时 | 归档 |
|---|---|---|---|---|
| `cloud-in-school acc/cis-stage-12 cloud` | `31be5478ba7fc165b8b710b945502803c00ca290` | 12:25:51 | 0 / 59 秒 | `campus://artifacts/cis-stage-12/31be5478ba7fc165b8b710b945502803c00ca290/cloud/` |
| `cloud-in-school acc/cis-stage-12 secrets` | `31be5478ba7fc165b8b710b945502803c00ca290` | 12:28:01 | 0 / 2 秒 | `campus://artifacts/cis-stage-12/31be5478ba7fc165b8b710b945502803c00ca290/secrets/` |

Cloud TAP 389 项通过，失败、取消、跳过和待办均为 0。`npm ci` 在当前无包依赖、无锁文件的仓库由门禁记录为无需执行，`npm run contract:check` 完成。工作树 secrets 扫描 305 个文件，0 命中、0 警告。

宿主默认 `umask 0002`，`CIS_REQUIRE_POSTGRES_MIGRATIONS=1`，独占 `TMPDIR` 按权限 0700 建立。迁移容器测试包含正常、迟到创建、回执缺失、受控中止、同名异主及脚本失败后的清理断言。该验收分支在 campus artifacts 与旧 logs 收据目录的待核对文件各为 0。门禁结束后单独清理了本轮 TMPDIR 中的合成测试临时文件。

实际 PostgreSQL 验收为 TAP 244–250，依次对应 0005–0011。包括上行、下行、再次执行、已有行保留及 0011 双向中断后的事务保真。TAP 251–258 复验容器生命周期和回收。测试输入均为隔离的合成数据。原始 TAP 和 summary 位于 `campus://artifacts/cis-stage-12/31be5478ba7fc165b8b710b945502803c00ca290/cloud/`。

## C28 运行时契约与托管补偿

- 现场 TAP 39–42、51、150–153 覆盖运行时到 OpenAPI 和端点清单双向一致、Moments 12 条 JSON 路由及 1 条认领 HTML 路由、认领页响应和隐私投影、认证分支及错误响应。现场计数为 182 条 active、12 条 reserved、13 条 Moments。TAP 10–11 验证 12 条预留操作都返回 `501 FEATURE_NOT_ENABLED`，同时保持无审计或 outbox 副作用。
- Cloud `contracts/` 为权威，Android 为同步副本。两边各 13 个文件，Git 树均为 `84e8c885b0c1c07d812b6b7c9aa8752398c0a82b`。从准确提交的文件字节生成排序清单后，两边 `tree_sha256` 均为 `e8500cdab1b7bdf253b740a784c4389a10722d58eac9fa313a9ee093311774f5`。
- Cloud 主线同头托管通过。Android 列车 `688584048d107df07cf9380e79eef362b94fef73` 的第一次跨仓任务读取的 Cloud `main` 为 `a95e65138b7ebf663dae330f57a7e63e60d860d5`，权威契约哈希比对失败。同一 Android 提交第二次作业通过，日志记录本轮 Cloud SHA 与同一 `tree_sha256`。 [Cloud 主线托管](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46261539792) · [列车首轮跨仓](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46260576443/job/141339076389) · [同头第二轮跨仓](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46260576443/job/141342645176)
- Android 主线 `32cc8e3872af694fdffd8e01d07f7598ae0c248a` 的托管跨仓契约作业也通过，记录相同 Cloud SHA 与契约摘要。 [Android 主线跨仓作业](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46261961992/job/141343450082)
