# tools/ui-token-check

阶段 N 设计 token 与无障碍静态检查脚本（**N-13a**），为 `N-02`–`N-13` 全程提供自动化的 Compose UI 硬编码颜色/尺寸/字号防线与无障碍静态提醒。零外部依赖，Node.js 22+ 可直接运行。

## 运行方式

全仓扫描（默认扫描全部 `feature/*/src/main/**/ui/**/*.kt`，自动排除 `src/test/`、`src/androidTest/`、`src/testFixtures/`）：

```bash
node tools/ui-token-check/check.mjs
# 或使用包装器：
tools/ui-token-check/run

# 全站防漏预设（CI 门禁默认模式）：覆盖全部 feature/*/src/main/**/*.kt（含包根 ImporterScreen.kt
# 及非 /ui/ settings/search/inbox 文件）、app/src/main/**/*.kt（含 MainActivity / OnboardingFlowScreen / ui）、
# core/ui-runtime/src/main/**/*.kt 与 widget/*/src/main/**/*.kt，同时排除 core/designsystem 定义层与测试代码
node tools/ui-token-check/check.mjs --strict-a11y --all-ui --format summary
```

按模块或指定路径严卡（适用于单张 `N-02`–`N-12` PR）：

```bash
# 使用 feature 模块简称（自动解析为 feature/<name>）
node tools/ui-token-check/check.mjs --paths today,timetable,grades

# 指定目录或单个 Kotlin 文件（不含 ui/ 子目录的显式模块/目录如 feature/importer、core/designsystem 会自动扫描其下主源码 .kt）
node tools/ui-token-check/check.mjs --paths feature/importer
node tools/ui-token-check/check.mjs --paths feature/map/src/main/kotlin/cn/edu/haut/campus/feature/map/ui
node tools/ui-token-check/check.mjs --paths feature/today/src/main/kotlin/cn/edu/haut/campus/feature/today/ui/TodayScreen.kt

# 仅输出按模块统计摘要
node tools/ui-token-check/check.mjs --format summary

# 输出结构化 JSON（适用于脚本聚合或门禁报告）
node tools/ui-token-check/check.mjs --format json

# 将无障碍 warning 升级为 error（退出码 1）
node tools/ui-token-check/check.mjs --paths today --strict-a11y

# 仅检查已知布局/形状/边框/阴影 API 上下文中的 .dp（默认 all 检查全部非零 .dp）
node tools/ui-token-check/check.mjs --dp-mode layout-only

# 审计模式：忽略全部 // token-exempt:、// a11y-exempt: 与 // decorative 标注
node tools/ui-token-check/check.mjs --no-exempt
```

退出码约定：
- `0`：无 `error`（默认允许 `warning`，除非启用 `--strict-a11y`）。
- `1`：存在至少 1 条 `error`。
- `2`：参数错误、目标路径不存在/越界/无匹配主源码 `.kt` 文件、目录不可读或内部错误（fail-closed）。

## 检测规则

脚本先经过词法预处理（移除 `//` 行注释、嵌套 `/* ... */` 块注释，屏蔽字符串/原始字符串/字符字面量内部文本，并递归解析普通字符串与三引号原始字符串内的 `${...}` 嵌套引号与跨行模板插值，同时保持 UTF-16 字符索引与行号不变），避免注释、文档字符串、模板插值和 Emoji 导致误报、花括号错位或行号漂移。

| 规则 ID | 默认级别 | `--strict-a11y` | 类别 | 检查内容与建议替代 |
|---|---|---|---|---|
| `hardcoded-color` | `error` | `error` | `color` | Compose `Color(0x...)` / `Color(数字...)`、命名颜色常量 `Color.Red/Blue/Gray/White/Black/Green/Yellow/Cyan/Magenta/LightGray/DarkGray`；`android.graphics.Color` 命名常量（`WHITE`/`BLACK` 等）及字面量 `rgb(...)`/`argb(...)`/`parseColor("...")`。**允许**：`Color.Transparent`、`Color.Unspecified`、`android.graphics.Color.TRANSPARENT`、运行时动态色值 `Color(swatchArgb)` 及 `colorToHSV`/`HSVToColor`。请改用 `MaterialTheme.colorScheme` 或设计颜色 token。 |
| `hardcoded-dp-border` | `error` | `error` | `dimension` | `BorderStroke`、`.border`、`HorizontalDivider`、`VerticalDivider`、`borderWidth`、`strokeWidth`、`thickness` 上下文中的非零 `.dp` 字面量（含 `1.dp`、`0.8.dp`、`(1).dp` 等），应改用 `BorderTokens`。 |
| `hardcoded-dp-shape` | `error` | `error` | `dimension` | `RoundedCornerShape`、`CutCornerShape`、`AbsoluteRoundedCornerShape`、`CornerSize`、`cornerRadius` 等形状上下文中的非零 `.dp` 字面量，应改用 `MaterialTheme.shapes` / `ShapeTokens`。 |
| `hardcoded-dp-elevation` | `error` | `error` | `dimension` | `shadowElevation`、`tonalElevation`、`defaultElevation`、`.shadow`、`cardElevation` 等阴影上下文中的非零 `.dp` 字面量，应改用 `ElevationTokens`。 |
| `hardcoded-dp` | `error` | `error` | `dimension` | `padding`、`PaddingValues`、`spacedBy`、`size`、`width`、`height`、`defaultMinSize`、`widthIn`、`heightIn`、`offset`、`Spacer` 等布局/尺寸及其他非零 `.dp` 字面量（支持 `(16).dp` 及空白/注释分隔，**允许 `0.dp`**），应改用 `SpacingTokens` / `SizeTokens`。 |
| `hardcoded-sp` | `error` | `error` | `typography` | 字号、行高、字距等 `数字.sp` 字面量（含 `(14).sp` 及空白/注释分隔），应改用 `MaterialTheme.typography` / `TypographyTokens`。 |
| `a11y-missing-content-description` | `warning` | `error` | `a11y` | `Icon(...)` / `Image(...)`（含位置参数 `null`）或 `XPeachIconButton` 传入 `contentDescription = null`，且处于图标按钮/可点击元素内，或处于无同级 `Text`、无 `semantics(mergeDescendants = true)`/`clearAndSetSemantics`、非带标签按钮/输入装饰槽位的孤立上下文中。 |
| `a11y-small-touch-target` | `warning` | `error` | `a11y` | 含 `.clickable`/`.combinedClickable`/`.toggleable`/`.triStateToggleable`/`.selectable` 的 `Modifier` 链（或 `IconButton`/`IconToggleButton`/`FloatingActionButton`/`XPeachIconButton` 的 `modifier`）显式将宽或高限制为 `< 48.dp`（含 `widthIn`/`heightIn`/`sizeIn` 上限截断与 `required*` 覆盖），且未配合 `minimumInteractiveComponentSize()` 或双轴均 `>= 48.dp` 的 `defaultMinSize`/`sizeIn`/`widthIn+heightIn` 保护。 |
| `invalid-token-exempt` | `error` | `error` | `exempt` | 写了 `// token-exempt:` 或 `// a11y-exempt:` 但未填写原因说明，拒绝豁免并报错。 |

> 嵌套上下文采用最内层调用帧优先判定：例如 `.border(1.dp, color, RoundedCornerShape(8.dp))` 中，`1.dp` 归类为 `hardcoded-dp-border`，`8.dp` 归类为 `hardcoded-dp-shape`。

## 行内豁免规范

极少数无法用标准 token 表达的合理例外（如 PDF 纸张白底、地图 Canvas 动态缩放像素标尺等）可在同行尾注释、紧邻上一行独立注释，或多行 `Icon(`/`XPeachIconButton(` 调用行及其紧邻上一行独立注释中标注：

- 设计 token 豁免：`// token-exempt: <必填原因>`（仅豁免 `color`/`dimension`/`typography`，**不会**顺带豁免无障碍告警）。
- 无障碍豁免：`// a11y-exempt: <必填原因>`（仅豁免 `a11y`，**不会**豁免颜色/尺寸/字号错误）。
- 纯装饰图标也可标注：`// decorative` 或 `// 装饰图标`（**仅适用于非交互的孤立装饰图标**，禁止用于 `IconButton`、`XPeachIconButton` 或带 `.clickable` 等可交互修饰符的 `Icon`）。

所有已豁免条目（含 `// decorative`）都会统计在报告的 `exempt` 计数与 JSON 的 `exemptions` 列表中，便于 PR 审阅核对，亦可用 `--no-exempt` 全量复审。

## 自测

在 `<devbox>` 使用 campus-local Node 22 运行零依赖自测套件（覆盖正例、反例、模板词法、双轴触控热区、豁免隔离、Emoji 行号、CLI fail-closed 路径过滤与 `run` 包装器冒烟测试）：

```bash
node tools/ui-token-check/check.test.mjs
```

期望输出：

```text
UI_TOKEN_CHECK_SELFTEST_PASS tests=15
```

## 全仓现状基线盘点（只读快照）

基线快照对应 `origin/main` 提交 `62a51c7f`，在 `<devbox>` 上使用 Node `v22.23.5` 执行 `./tools/ui-token-check/run --format summary` 得到：

- **扫描范围**：16 个含 `ui/` 子目录的 feature 模块，共 **98** 个主源码 `.kt` 文件（自动排除 `src/test/` 下 2 个 UI 单测文件；注：`feature/importer` 尚无 `ui/` 子目录，使用 `--paths importer` 可直接扫描包根 `ImporterScreen.kt`，实测 1 文件 `errors=68`、`dp=68(2/16/0/50)`）。
- **总体基线**：`errors=2806`（`color=181`、`dp=2601`、`sp=24`）、`warnings=10`（`a11y=10`）、`exempt=0`。

| 模块 | 文件数 | Error 合计 | 硬编码颜色 | 硬编码 `.dp`（总计：border/shape/elev/layout） | 硬编码 `.sp` | 无障碍 Warning |
|---|---:|---:|---:|---|---:|---:|
| `feature/automation` | 1 | 36 | 0 | 36 (0/0/0/36) | 0 | 0 |
| `feature/degree` | 1 | 27 | 0 | 27 (0/0/0/27) | 0 | 0 |
| `feature/dorm` | 6 | 60 | 0 | 60 (1/6/0/53) | 0 | 0 |
| `feature/facilityradar` | 1 | 42 | 4 | 38 (0/3/0/35) | 0 | 1 |
| `feature/grades` | 6 | 112 | 0 | 112 (0/4/0/108) | 0 | 0 |
| `feature/inbox` | 3 | 50 | 1 | 49 (0/8/0/41) | 0 | 0 |
| `feature/knowledge` | 4 | 39 | 0 | 39 (3/0/0/36) | 0 | 0 |
| `feature/map` | 16 | 440 | 135 | 298 (5/36/6/251) | 7 | 1 |
| `feature/opportunities` | 1 | 27 | 0 | 27 (0/2/0/25) | 0 | 0 |
| `feature/procedures` | 2 | 48 | 0 | 48 (0/5/0/43) | 0 | 0 |
| `feature/search` | 2 | 33 | 0 | 33 (1/0/0/32) | 0 | 0 |
| `feature/selectionsandbox` | 1 | 40 | 0 | 40 (0/0/0/40) | 0 | 0 |
| `feature/settings` | 30 | 1371 | 41 | 1326 (29/241/0/1056) | 4 | 3 |
| `feature/teamtime` | 2 | 41 | 0 | 41 (0/0/0/41) | 0 | 0 |
| `feature/timetable` | 10 | 246 | 0 | 233 (7/69/0/157) | 13 | 3 |
| `feature/today` | 12 | 194 | 0 | 194 (4/29/0/161) | 0 | 2 |
| **合计** | **98** | **2806** | **181** | **2601 (50/403/6/2142)** | **24** | **10** |

### 基线中检出的 10 项无障碍静态提醒（供 N-02–N-13 参考）

1. `feature/facilityradar/.../ui/FacilityRadarScreen.kt:221` — `a11y-small-touch-target` (`.clickable + .size(18.dp)`)
2. `feature/map/.../ui/indoor/BuildingIndoorMapDialog.kt:487` — `a11y-small-touch-target` (`.clickable + .width(42.dp)`)
3. `feature/settings/.../library/catalog/ui/LibraryCatalogScreen.kt:864` — `a11y-missing-content-description` (`Image(contentDescription = null)`)
4. `feature/settings/.../library/catalog/ui/LibraryCatalogScreen.kt:871` — `a11y-missing-content-description` (`Icon(contentDescription = null)`)
5. `feature/settings/.../root/academic/ui/SettingsAcademicSection.kt:336` — `a11y-small-touch-target` (`IconButton(modifier = Modifier.size(32.dp))`)
6. `feature/timetable/.../ui/TimetableEditingDialogs.kt:259` — `a11y-small-touch-target` (`.clickable + .size(28.dp)`)
7. `feature/timetable/.../ui/TimetableEditingDialogs.kt:642` — `a11y-small-touch-target` (`.clickable + .size(28.dp)`)
8. `feature/timetable/.../ui/TimetableScreen.kt:846` — `a11y-small-touch-target` (`.clickable + .width(34.dp)`)
9. `feature/today/.../ui/TodayWeekSelector.kt:122` — `a11y-small-touch-target` (`.clickable + .width(34.dp)`)
10. `feature/today/.../ui/TodayWeekSelector.kt:228` — `a11y-small-touch-target` (`.clickable + .width(34.dp)`)
