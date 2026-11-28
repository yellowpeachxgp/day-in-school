# Android 零修改宿主证据（W6-05）

`verify-android` 在 devbox `android` 门禁完成 Debug APK 构建后执行：

1. 记录 `git rev-parse HEAD^{tree}`、tracked diff 和 `app-debug.apk` 的 SHA-256；
2. 只重跑 `W605PluginEndToEndTest`（签名安装 → 渲染模型 → 命令 → 升级 → 回滚 → 卸载与反例）；
3. 再次计算同一组值，任何变化都会让门禁失败。

输出中的 `CIS_PLUGIN_ZERO_HOST_ANDROID_PROOF` 是 AC-35 Android 侧证据。它不做插件特例、不修改宿主源码或 APK；tracked diff 检查用于弥补 `HEAD^{tree}` 本身不能发现工作区篡改的盲区。
