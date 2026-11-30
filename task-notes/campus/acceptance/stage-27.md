# 阶段 27 联调记录

列车 038 后按 §12.8 复用第二轮 §14 的首次原件。开跑及收尾 GitHub、开发机均回读 Android `1caffe1ff576a68f0f76fb118e4dc7931eed75d2` 和 Cloud `993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44`。源码树为 `aa83e9c37891ddc579753d91e769ab8a810bab2f`、`2e90c62fa5ac39e7f0566668275c5b355b093a52`，Cloud #55 的两份测试工具文件与候选树一致。 [冻结回执](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/freeze/) [038 列车原件](campus://artifacts/train-cis-038/7a587f05dcad449f0924a8f05d0c56bd63dbb8d6/)

- Android 冷清退出 0。标准首轮退出 1，耗时 549 秒，838 项 JUnit 中 1 失败、0 跳过，137 份 XML。失败为 `ContentPackSettingsLoopbackTest#installsWithThePackagedPublisherAndRejectsAnotherValidCloudPublisher`，随后未执行双 Lint、双 APK、完整截图比对及第二阶段纯 JVM 门禁。 [真实入口 JUnit](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/raw/feature/settings/build/test-results/testDebugUnitTest/TEST-cn.edu.haut.campus.feature.settings.contentpack.ContentPackSettingsLoopbackTest.xml) [Android 原门禁](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/)
- Cloud 严格首轮退出 1，448 项中 447 通过，W4-07 投票分页唯一失败。真实 PG 0004–0011 检查全过、容器残留 0。该标准调用未执行后置 `contract:check`。 [严测 TAP 与清理](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/cloud/)
- C22 的 #55 专用夹具用例通过。新 Cloud 双冷 OCI 均退出 0，二进制 SHA-256 `6476e61d87936acb1c180306bda508263a06ba5069dccd922fb65aa40d70856b`。原镜像默认非 root、断网、根和夹具只读。首圈预读 5/5、15 步退出 0、独立停用与另一发布者可用，容器和可写匿名卷均清理。Android `PluginRuntimeNonInterferenceTest` 1/1，包含第二发布者的安装、渲染、升级、停用、回滚和卸载。另核验复用同 SHA 的双冷 APK 实物、签名和签名夹具，完整 I43 Android 覆盖按未执行项目分列。 [新冷 OCI 和容器回执](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/ac35/cloud/) [双 APK 同 SHA 复核](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/ac35/android/)
- 两实际 `main contracts` 分别退出 0，确切互指。Cloud 权威和 Android 副本的契约 Git 树 `6a71a3abfe6ec0e760ff8444903e55b3957115d2`，91 文件字节一致。工作树扫描 0/0，两仓全史原始退出 1/1，归组与前轮相同。实际托管 A1 两侧均通过。 [双契约](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/contracts/) [Android A1](https://github.com/yellowpeachxgp/day-in-school/actions/runs/46514737254/attempts/1) [Cloud A1](https://github.com/yellowpeachxgp/cloud-in-school/actions/runs/46530245928/attempts/1)
- 最后重型槽于 2026-11-30 23:01:44 UTC（北京时间 12 月 1 日 07:01:44）释放。本轮首验不通过。 [重型退出回执](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/released.utc)

本轮包装改用了另一合成主机名。Rawls 独立离线核对确认本轮归档证书无法通过内容目录默认主机名校验。上轮同 Android SHA 的成功原件和 #221 原配方均通过该校验，两份成功原件的配方摘要及 10 条 HTTP 200 事件一致。本轮原始回执仅有夹具就绪标记，缺配方摘要和请求事件。实际握手失败及额外时序尚未确认，C19 标准首轮仍为失败。 [本轮合成证书](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/c19/tls-cert.pem) [上轮 C19 回执](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/c19/) [#221 原配方](campus://artifacts/cis-w5-02-c19-publisher.android.njIExUXM/)

逐项第二轮首验及两个机读索引位于同一报告提交。阶段 27 索引为 `evidence/stage-27.jsonl`。

## 下次 C19 预检

下次按 #221 的现有合成启动器与已核脚本摘要配置。用冻结 Cloud 源码和独占临时目录生成回执，使用当前 Android 目录默认主机名生成合成证书，启动 Gradle 前做证书主机名校验。将回执与合成公钥输入绑定到相应构建任务，供应端持续到门禁结束。启动、成功、失败各保留离线校验、配方摘要及请求事件回执，私有夹具目录隔离保存。

```sh
openssl x509 -in "$CERT_FILE" -noout -checkhost "$EXPECTED_HOST"
```

按主机名匹配输出判读。两份已通过的证书和首败证书均有原件。 [上一轮证书](campus://artifacts/cis-final-s-first.5o3x1pfi3z/android/c19/tls-cert.pem) · [#221 同配方证书](campus://artifacts/cis-stage-22.vZBQTSrR/android/c19/tls-cert.pem) · [本轮首验归档证书](campus://artifacts/cis-final-s-round2-first.CB1uFhCS/android/c19/tls-cert.pem)

## 第二位复核

第二位复核本轮 Android 和 Cloud 首验原件，并独立实跑七项。两次冷 OCI 与实际生命周期均通过，Android 八模块和严格 Cloud 独立门禁也通过。首验两个退出 1 及未覆盖范围保留，阶段 27 结论为不通过。 [独立终验及阶段联调复核](1caffe1ff576a68f0f76fb118e4dc7931eed75d2-993c92c4088aa79bf17fbd93d6b0c8cf5bb2dc44/SECOND-REVIEW.md)
