#!/usr/bin/env node
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { lexKotlin, runCheck, scanKotlinSource } from "./check.mjs";
import { extractModifierChain } from "./lib/kotlin-lex.mjs";

const SCRIPT_DIR = path.dirname(fileURLToPath(import.meta.url));
const CHECK_CLI = path.join(SCRIPT_DIR, "check.mjs");
const RUN_WRAPPER = path.join(SCRIPT_DIR, "run");

let passed = 0;
function test(name, fn) {
  try {
    fn();
    passed += 1;
  } catch (error) {
    console.error("UI_TOKEN_CHECK_TEST_FAIL [" + name + "]: " + (error && error.stack ? error.stack : String(error)));
    process.exit(1);
  }
}

function writeFixtureFiles(root, files) {
  for (const [rel, content] of Object.entries(files)) {
    const abs = path.join(root, rel);
    fs.mkdirSync(path.dirname(abs), { recursive: true });
    fs.writeFileSync(abs, content, "utf8");
  }
}

function runCli(args, extraEnv = {}) {
  try {
    const stdout = execFileSync(process.execPath, [CHECK_CLI, ...args], {
      encoding: "utf8",
      stdio: ["ignore", "pipe", "pipe"],
      env: { ...process.env, ...extraEnv }
    });
    return { rc: 0, stdout, stderr: "" };
  } catch (error) {
    return {
      rc: error.status ?? 2,
      stdout: error.stdout ? String(error.stdout) : "",
      stderr: error.stderr ? String(error.stderr) : ""
    };
  }
}

test("colors: detects Compose hex/numeric/named and android.graphics.Color literals", () => {
  const src = `
package cn.edu.haut.campus.feature.today.ui
import androidx.compose.ui.graphics.Color

@Composable
fun BadColors() {
    val a = Color(0xFF053968)
    val b = Color(0x55_00_00_00)
    val c = Color(255, 128, 0)
    val d = Color(red = 0.5f, green = 0.2f, blue = 0.1f)
    val e = Color.Red
    val f = Color.White.copy(alpha = 0.8f)
    val g = Color.DarkGray
    val h = android.graphics.Color.WHITE
    val i = android.graphics.Color.rgb(241, 245, 249)
    val j = android.graphics.Color.argb(242, 30, 39, 52)
    val k = android.graphics.Color.parseColor("#FF112233")
}
`;
  const { findings } = scanKotlinSource("feature/today/src/main/kotlin/ui/BadColors.kt", src);
  const colorFindings = findings.filter(f => f.rule === "hardcoded-color");
  assert.equal(colorFindings.length, 11, "expected 11 hardcoded color errors, got " + JSON.stringify(colorFindings));
  assert.ok(colorFindings.every(f => f.severity === "error"));
});

test("colors: allows Transparent, Unspecified, theme tokens, dynamic Color(var), HSV helpers, comments & strings", () => {
  const src = `
package cn.edu.haut.campus.feature.settings.ui
import androidx.compose.ui.graphics.Color

@Composable
fun GoodColors(swatchArgb: Long, colorInt: Int, hsv: FloatArray) {
    // Color(0xFF000000) Color.Red 16.dp 12.sp
    /* outer /* nested Color.White 24.dp */ Color(0xFF123456) */
    val doc = "📅 Color(0xFF000000) Color.Blue 12.dp 14.sp"
    val raw = """Color.Black 16.dp 12.sp"""
    val t1 = Color.Transparent
    val t2 = Color.Unspecified
    val t3 = android.graphics.Color.TRANSPARENT
    val dyn1 = Color(swatchArgb)
    val dyn2 = Color(colorInt)
    val dyn3 = MaterialTheme.colorScheme.primary
    android.graphics.Color.colorToHSV(colorInt, hsv)
    val next = android.graphics.Color.HSVToColor(hsv)
    val parsed = android.graphics.Color.parseColor(dynamicHexString)
}
`;
  const { findings } = scanKotlinSource("feature/settings/src/main/kotlin/ui/GoodColors.kt", src);
  assert.equal(findings.length, 0, "expected 0 findings, got " + JSON.stringify(findings));
});

test("dimensions: classifies border/shape/elevation/layout dp accurately and allows 0.dp", () => {
  const src = `
package cn.edu.haut.campus.feature.timetable.ui
import androidx.compose.ui.unit.dp

@Composable
fun DimensionCases(selected: Boolean) {
    val zero1 = 0.dp
    val zero2 = 0.0.dp
    val zero3 = 0f.dp
    val zero4 = (-0).dp
    val tokenPad = SpacingTokens.Md
    val border1 = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    val border2 = BorderStroke(
        width = if (selected) 1.5.dp else 0.8.dp,
        color = MaterialTheme.colorScheme.outline
    )
    val div = HorizontalDivider(thickness = 1.dp)
    val shape1 = RoundedCornerShape(12.dp)
    val shape2 = CutCornerShape(topStart = 8.dp)
    val card = Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .offset(x = (-4).dp, y = 2.dp)
            .widthIn(max = 280.dp)
    ) {
        val rawGap = 10.dp
        val px = 6f.dp.toPx()
    }
}
`;
  const allResult = scanKotlinSource("feature/timetable/src/main/kotlin/ui/DimensionCases.kt", src, { dpMode: "all" });
  const byRule = new Map();
  for (const f of allResult.findings) byRule.set(f.rule, (byRule.get(f.rule) || 0) + 1);

  assert.equal(byRule.get("hardcoded-dp-border"), 5, "expected 5 border dp findings (1.dp, 1.5.dp, 0.8.dp, 1.dp divider, 1.dp .border)");
  assert.equal(byRule.get("hardcoded-dp-shape"), 3, "expected 3 shape dp findings including RoundedCornerShape inside .border()");
  assert.equal(byRule.get("hardcoded-dp-elevation"), 1, "expected 1 elevation dp finding");
  assert.equal(byRule.get("hardcoded-dp"), 7, "expected 7 layout/general dp findings (16, 8, -4, 2, 280, 10, 6f)");

  const layoutOnlyResult = scanKotlinSource("feature/timetable/src/main/kotlin/ui/DimensionCases.kt", src, { dpMode: "layout-only" });
  const layoutDpFindings = layoutOnlyResult.findings.filter(f => f.rule === "hardcoded-dp");
  assert.equal(layoutDpFindings.length, 5, "layout-only mode should exclude standalone rawGap/px outside layout APIs");
});

test("typography: flags hardcoded .sp literals including float and negative values", () => {
  const src = `
package cn.edu.haut.campus.feature.today.ui
import androidx.compose.ui.unit.sp

@Composable
fun BadTypography() {
    Text(
        text = "Hi",
        fontSize = 14.sp,
        lineHeight = 18.5.sp,
        letterSpacing = (-0.5).sp
    )
    val px = 11f.sp.toPx()
    Text(text = "Good", style = MaterialTheme.typography.bodyMedium)
}
`;
  const { findings } = scanKotlinSource("feature/today/src/main/kotlin/ui/BadTypography.kt", src);
  const spFindings = findings.filter(f => f.rule === "hardcoded-sp");
  assert.equal(spFindings.length, 4, "expected 4 sp errors, got " + JSON.stringify(spFindings));
});

test("exemptions: honors valid // token-exempt: reasons, rejects empty reasons, isolates a11y-exempt, respects --no-exempt", () => {
  const src = `
package cn.edu.haut.campus.feature.map.ui

@Composable
fun ExemptCases() {
    // token-exempt: Canvas 地图缩放像素标尺
    val scale = 12.sp.toPx()
    val whitePaper = android.graphics.Color.WHITE // token-exempt: PDF 页面纸张白底
    val emptyReason = 16.dp // token-exempt:
    val wrongTag = 20.dp // a11y-exempt: 仅允许豁免无障碍，不得豁免 dp
    Box {
        Image(painter = p, contentDescription = null) // a11y-exempt: 纯装饰背景图
    }
}
`;
  const normal = scanKotlinSource("feature/map/src/main/kotlin/ui/ExemptCases.kt", src);
  assert.equal(normal.exemptions.length, 3, "expected 3 valid exemptions (2 token + 1 a11y)");
  assert.ok(normal.findings.some(f => f.rule === "invalid-token-exempt"), "empty reason must emit invalid-token-exempt");
  assert.equal(normal.findings.filter(f => f.rule === "hardcoded-dp").length, 2, "empty reason and wrong a11y-exempt tag must both keep hardcoded-dp");
  assert.equal(normal.findings.filter(f => f.category === "a11y").length, 0, "valid a11y-exempt must suppress a11y warning");

  const audit = scanKotlinSource("feature/map/src/main/kotlin/ui/ExemptCases.kt", src, { noExempt: true });
  assert.equal(audit.exemptions.length, 0, "--no-exempt should record 0 exemptions");
  assert.equal(audit.findings.filter(f => f.category !== "exempt").length, 5, "--no-exempt should surface all 4 token literals + 1 a11y warning");
});

test("a11y: flags missing contentDescription in interactive/standalone contexts without false positives on decorative icons", () => {
  const src = `
package cn.edu.haut.campus.feature.today.ui

@Composable
fun A11yIconCases() {
    // Positive 1: IconButton with null contentDescription (named)
    IconButton(onClick = {}) {
        Icon(Icons.Default.Close, contentDescription = null)
    }
    // Positive 2: IconButton with positional null
    IconButton(onClick = {}) {
        Icon(Icons.Default.Delete, null)
    }
    // Positive 3: Clickable Icon itself with null contentDescription
    Icon(
        imageVector = Icons.Default.Star,
        contentDescription = null,
        modifier = Modifier.clickable {}
    )
    // Positive 4: XPeachIconButton with null contentDescription
    XPeachIconButton(
        icon = Icons.Default.Add,
        contentDescription = null,
        onClick = {}
    )
    // Positive 5: Standalone Image without sibling Text or merged semantics
    Box {
        Image(painter = painter, contentDescription = null)
    }

    // Negative 1: Decorative icon next to Text in Row
    Row {
        Icon(Icons.Default.Warning, contentDescription = null)
        Text("网络未连接")
    }
    // Negative 2: Icon inside labeled Button
    Button(onClick = {}) {
        Icon(Icons.Default.Add, contentDescription = null)
        Text("新增")
    }
    // Negative 3: leadingIcon slot in OutlinedTextField
    OutlinedTextField(
        value = "",
        onValueChange = {},
        leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = null)
        }
    )
    // Negative 4: Container with merged semantics
    Box(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(Icons.Default.Info, contentDescription = null)
    }
    // Negative 5: Explicitly marked decorative
    Box {
        Icon(Icons.Default.AutoAwesome, contentDescription = null) // decorative
    }
    // Negative 6: IconButton with proper contentDescription
    IconButton(onClick = {}) {
        Icon(Icons.Default.Share, contentDescription = "分享")
    }
}
`;
  const warnResult = scanKotlinSource("feature/today/src/main/kotlin/ui/A11yIconCases.kt", src, { strictA11y: false });
  const a11yFindings = warnResult.findings.filter(f => f.rule === "a11y-missing-content-description");
  assert.equal(a11yFindings.length, 5, "expected exactly 5 a11y-missing-content-description findings, got " + JSON.stringify(a11yFindings));
  assert.ok(a11yFindings.every(f => f.severity === "warning"), "default mode must report a11y findings as warnings");

  const strictResult = scanKotlinSource("feature/today/src/main/kotlin/ui/A11yIconCases.kt", src, { strictA11y: true });
  const strictFindings = strictResult.findings.filter(f => f.rule === "a11y-missing-content-description");
  assert.equal(strictFindings.length, 5);
  assert.ok(strictFindings.every(f => f.severity === "error"), "--strict-a11y must promote a11y findings to errors");
});

test("a11y: flags small touch targets (<48.dp) on interactive modifiers/IconButton while ignoring compliant targets", () => {
  const src = `
package cn.edu.haut.campus.feature.today.ui

@Composable
fun TouchTargetCases() {
    // Positive 1: size before clickable
    Box(
        modifier = Modifier
            .size(32.dp) // token-exempt: fixture
            .clickable { }
    )
    // Positive 2: clickable before height
    Box(
        modifier = Modifier
            .clickable { }
            .height(28.dp) // token-exempt: fixture
    )
    // Positive 3: IconButton explicitly shrunk below 48.dp
    IconButton(
        onClick = {},
        modifier = Modifier.size(36.dp) // token-exempt: fixture
    ) {
        Icon(Icons.Default.Add, contentDescription = "新增")
    }

    // Negative 1: >= 48.dp touch target
    Box(
        modifier = Modifier
            .size(48.dp) // token-exempt: fixture
            .clickable { }
    )
    // Negative 2: minimumInteractiveComponentSize guard
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(24.dp) // token-exempt: fixture
            .clickable { }
    )
    // Negative 3: inner icon size inside clickable Row (not on the clickable modifier chain)
    Row(modifier = Modifier.fillMaxWidth().clickable { }) {
        Icon(
            Icons.Default.Info,
            contentDescription = null,
            modifier = Modifier.size(16.dp) // token-exempt: fixture
        )
        Text("详情")
    }
}
`;
  const result = scanKotlinSource("feature/today/src/main/kotlin/ui/TouchTargetCases.kt", src);
  const smallFindings = result.findings.filter(f => f.rule === "a11y-small-touch-target");
  assert.equal(smallFindings.length, 3, "expected 3 a11y-small-touch-target findings, got " + JSON.stringify(smallFindings));
});

test("emoji safety: UTF-16 offset mapping keeps exact line & column after non-BMP emojis", () => {
  const src = [
    'val title = "📅 今日课表 🎓🔥"',
    'val bad = Color(0xFF123456)'
  ].join("\n");
  const { findings } = scanKotlinSource("feature/today/src/main/kotlin/ui/EmojiLine.kt", src);
  assert.equal(findings.length, 1);
  assert.equal(findings[0].line, 2);
  assert.equal(findings[0].column, 11);
  assert.equal(findings[0].match, "Color(0xFF123456)");
});

test("CLI & path filtering: scans feature/**/ui/*.kt, skips src/test, supports --paths, JSON, strict-a11y, and redacts CIS_CAMPUS_ROOT", () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), "cis-ui-token-check-test-"));
  try {
    writeFixtureFiles(tmpRoot, {
      "feature/today/src/main/kotlin/cn/edu/haut/campus/feature/today/ui/TodayScreen.kt": [
        "package cn.edu.haut.campus.feature.today.ui",
        "val c = Color(0xFF123456)",
        "val p = Modifier.padding(16.dp)"
      ].join("\n"),
      "feature/today/src/test/kotlin/cn/edu/haut/campus/feature/today/ui/TodayUiTest.kt": [
        "package cn.edu.haut.campus.feature.today.ui",
        "val testOnly = Color(0xFF000000)"
      ].join("\n"),
      "feature/today/src/main/kotlin/cn/edu/haut/campus/feature/today/state/TodayState.kt": [
        "package cn.edu.haut.campus.feature.today.state",
        "val notUi = Color(0xFF000000)"
      ].join("\n"),
      "feature/grades/src/main/kotlin/cn/edu/haut/campus/feature/grades/ui/GradesScreen.kt": [
        "package cn.edu.haut.campus.feature.grades.ui",
        "@Composable fun Clean() {",
        "    IconButton(onClick = {}) { Icon(Icons.Default.Info, contentDescription = null) }",
        "}"
      ].join("\n")
    });

    // 1. Full scan finds only the 2 main UI files (skips src/test and state/)
    const full = runCheck({ root: tmpRoot });
    assert.equal(full.scannedFiles, 2);
    assert.equal(full.summary.errors, 2);
    assert.equal(full.summary.warnings, 1);

    // 2. --paths shortcut "grades" has 0 errors, 1 warning -> exit 0 without --strict-a11y
    const gradesWarn = runCli(["--root", tmpRoot, "--paths", "grades", "--format", "json"], {
      CIS_CAMPUS_ROOT: tmpRoot
    });
    assert.equal(gradesWarn.rc, 0, "warnings alone should exit 0; stderr=" + gradesWarn.stderr);
    const gradesJson = JSON.parse(gradesWarn.stdout);
    assert.equal(gradesJson.root, "<campus-root>", "CIS_CAMPUS_ROOT must be redacted in JSON output");
    assert.equal(gradesJson.scannedFiles, 1);
    assert.equal(gradesJson.summary.warnings, 1);

    // 3. --paths grades --strict-a11y -> exit 1
    const gradesStrict = runCli(["--root", tmpRoot, "--paths", "grades", "--strict-a11y", "--format", "summary"]);
    assert.equal(gradesStrict.rc, 1, "--strict-a11y must exit 1 on a11y warning");
    assert.match(gradesStrict.stdout, /UI_TOKEN_CHECK_FAIL/);

    // 4. --paths today -> exit 1 with 2 errors
    const todayFail = runCli(["--root", tmpRoot, "--paths", "today", "--format", "json"]);
    assert.equal(todayFail.rc, 1);
    assert.equal(JSON.parse(todayFail.stdout).summary.errors, 2);

    // 5. Missing path -> fail-closed exit 2
    const missing = runCli(["--root", tmpRoot, "--paths", "does-not-exist"]);
    assert.equal(missing.rc, 2, "missing path must fail-closed with exit code 2");
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test("lexer: handles nested quotes, multi-line ${...} templates, raw string templates, and AutomatedLibrarySeatBookingWorkbench reproduction", () => {
  const src = `
package cn.edu.haut.campus.feature.settings.library.seat.ui

@Composable
fun TemplateCases(ok: Boolean, u: String?, roomLabel: String, selectedSeatNames: List<String>) {
    val nested = "状态：\${if (ok) "16.dp" else "8.dp"}"
    val withUrl = "URL：\${u ?: "https://example.com"}"
    val afterUrl = Color.Red
    val escaped = "\\\${24.dp}"
    val interpolatedCode = "size=\${16.dp} color=\${Color.Blue}"
    val rawTemplate = """
        text \${if (ok) "14.dp" else """18.dp"""}
        literal dollar \${'$'}
        real dp \${12.dp}
    """.trimIndent()

    // Exact pattern from AutomatedLibrarySeatBookingWorkbench.kt:1155-1158
    computedScheduleResult.fold(
        onSuccess = { calc ->
            Text(
                text = "已选：\$targetDate · \${roomLabel.ifBlank { "未选自习室" }} · \${
                    if (selectedSeatNames.isEmpty()) "未选座位" else "\${selectedSeatNames.joinToString("、")}号座"
                }",
                style = MaterialTheme.typography.labelMedium
            )
            IconButton(onClick = {}) {
                Icon(Icons.Default.Refresh, contentDescription = null)
            }
            Row {
                Icon(Icons.Default.Info, contentDescription = null)
                Text("正常兄弟文本")
            }
        }
    )
}
`;
  const lex = lexKotlin(src);
  const openBraces = (lex.code.match(/\{/g) || []).length;
  const closeBraces = (lex.code.match(/\}/g) || []).length;
  assert.equal(openBraces, closeBraces, "lexed code must preserve balanced braces across multi-line template interpolations");

  const { findings } = scanKotlinSource(
    "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/library/seat/ui/TemplateCases.kt",
    src
  );
  const colors = findings.filter(f => f.rule === "hardcoded-color");
  const dps = findings.filter(f => f.category === "dimension");
  const a11y = findings.filter(f => f.rule === "a11y-missing-content-description");

  assert.equal(colors.length, 2, "expected Color.Red after URL template and Color.Blue inside template, got " + JSON.stringify(colors));
  assert.equal(dps.length, 2, "expected only 16.dp (regular template) and 12.dp (raw template), got " + JSON.stringify(dps));
  assert.equal(a11y.length, 1, "expected only IconButton icon after multi-line template to warn, got " + JSON.stringify(a11y));
  assert.match(a11y[0].match, /^IconButton -> Icon/);
});

test("dimensions & typography: detects parenthesized positive literals and whitespace/comment-separated .dp/.sp without false positives on calls", () => {
  const src = `
package cn.edu.haut.campus.feature.today.ui

@Composable
fun LiteralEdgeCases() {
    val a = (16).dp
    val b = (+12).dp
    val c = 18 /* note */ .dp
    val d = 20 .dp
    val e = (14).sp
    val f = 15 /* note */ .sp
    val okZero = (0).dp
    val okCall = calc(16).dp
    val okIndexed = builders[0](16).dp
}
`;
  const { findings } = scanKotlinSource("feature/today/src/main/kotlin/ui/LiteralEdgeCases.kt", src);
  const dps = findings.filter(f => f.category === "dimension");
  const sps = findings.filter(f => f.category === "typography");
  assert.equal(dps.length, 4, "expected 4 dp errors ((16).dp, (+12).dp, 18 /* note */ .dp, 20 .dp), got " + JSON.stringify(dps));
  assert.equal(sps.length, 2, "expected 2 sp errors ((14).sp, 15 /* note */ .sp), got " + JSON.stringify(sps));
});

test("a11y: enforces two-axis touch target guard, detects max caps, covers all IconButton/FAB types, and isolates modifier chains across lines", () => {
  const src = `
package cn.edu.haut.campus.feature.today.ui

@Composable
fun TouchTargetEdgeCases(modifier: Modifier = Modifier) {
    // Positive 1: maxWidth is an upper bound, NOT a min guard
    Box(modifier = Modifier.sizeIn(maxWidth = 280.dp).size(24.dp).clickable {}) // token-exempt: fixture
    // Positive 2: single-axis defaultMinSize(minHeight=48.dp) must not waive narrow width
    Box(modifier = Modifier.defaultMinSize(minHeight = 48.dp).width(24.dp).clickable {}) // token-exempt: fixture
    // Positive 3: single-axis defaultMinSize(minHeight=48.dp) must not waive .size(24.dp)
    Box(modifier = Modifier.defaultMinSize(minHeight = 48.dp).size(24.dp).clickable {}) // token-exempt: fixture
    // Positive 4-6: explicit upper-bound caps below 48.dp
    Box(modifier = Modifier.widthIn(max = 32.dp).clickable {}) // token-exempt: fixture
    Box(modifier = Modifier.heightIn(max = 32.dp).clickable {}) // token-exempt: fixture
    Box(modifier = Modifier.sizeIn(maxWidth = 32.dp).clickable {}) // token-exempt: fixture
    // Positive 7: upper-bound cap below 48.dp still fails even with minWidth/minHeight >= 48.dp
    Box(modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp, maxHeight = 36.dp).clickable {}) // token-exempt: fixture
    // Positive 8: requiredSize overrides defaultMinSize
    Box(modifier = Modifier.defaultMinSize(48.dp, 48.dp).requiredSize(32.dp).clickable {}) // token-exempt: fixture
    // Positive 9-10: IconToggleButton & FloatingActionButton families covered
    FilledIconToggleButton(checked = true, onCheckedChange = {}, modifier = Modifier.size(36.dp)) {} // token-exempt: fixture
    FloatingActionButton(onClick = {}, modifier = Modifier.size(36.dp)) {} // token-exempt: fixture

    // Negative 1: both axes guarded by defaultMinSize
    Box(modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).size(24.dp).clickable {}) // token-exempt: fixture
    // Negative 2: both axes guarded by widthIn + heightIn
    Box(modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp).size(24.dp).clickable {}) // token-exempt: fixture
    // Negative 3: sizeIn with min >= 48 and max >= 48
    Box(modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp, maxWidth = 280.dp).clickable {}) // token-exempt: fixture
    // Negative 4 & 5: modifier parameter without "=" must NOT swallow previous statement across newline
    Spacer(Modifier.height(12.dp)) // token-exempt: fixture
    Box(
        modifier.clickable {}
    )
    Spacer(Modifier.height(12.dp)) // token-exempt: fixture
    Box(
        modifier
            .padding(8.dp) // token-exempt: fixture
            .clickable {}
    )
}
`;
  const { findings } = scanKotlinSource("feature/today/src/main/kotlin/ui/TouchTargetEdgeCases.kt", src);
  const smallFindings = findings.filter(f => f.rule === "a11y-small-touch-target");
  assert.equal(smallFindings.length, 10, "expected exactly 10 a11y-small-touch-target findings, got " + JSON.stringify(smallFindings));

  // Direct unit check on extractModifierChain boundary isolation
  const snippet = "Spacer(Modifier.height(12.dp))\nmodifier\n    .clickable {}";
  const dotIdx = snippet.indexOf(".clickable");
  const chain = extractModifierChain(snippet, dotIdx, dotIdx + ".clickable ".length);
  assert.ok(!chain.includes("Spacer"), "extractModifierChain must not swallow previous statement: " + chain);
  assert.ok(chain.startsWith("modifier"), "extractModifierChain should start at receiver identifier: " + chain);
});

test("a11y exemptions & decorative: blocks decorative bypass on interactive icons, audits decorative under --no-exempt, supports multi-line a11y-exempt, isolates token-exempt, and handles long/lambda signatures", () => {
  const src = `
package cn.edu.haut.campus.feature.today.ui

@Composable
fun LongSignatureA11yHost(
    primaryTitleLabel: String,
    secondarySubtitleLabel: String,
    auxiliaryDescriptionText: String,
    isSelectionHighlighted: Boolean,
    onPrimaryCardClick: () -> Unit = {},
    onSecondaryActionInvoke: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Text("页面标题")
    // Positive 1: standalone icon inside long-signature composable must NOT treat function-body sibling Text as local container Text
    Box {
        Icon(Icons.Default.Info, contentDescription = null)
    }
    // Positive 2: // decorative must NOT bypass IconButton
    IconButton(onClick = {}) {
        Icon(Icons.Default.Close, contentDescription = null) // decorative
    }
    // Positive 3: // decorative must NOT bypass clickable Icon
    Icon(
        imageVector = Icons.Default.Star,
        contentDescription = null, // decorative
        modifier = Modifier.clickable {}
    )
    // Positive 4: // decorative must NOT bypass XPeachIconButton
    XPeachIconButton(
        icon = Icons.Default.Add,
        contentDescription = null, // decorative
        onClick = {}
    )
    // Positive 5: // decorative must NOT bypass Icon inside nested Box of IconButton
    IconButton(onClick = {}) {
        Box {
            Icon(Icons.Default.Edit, contentDescription = null) // decorative
        }
    }
    // Positive 6: reverse isolation — // token-exempt: must NOT waive a11y
    Box {
        Image(painter = painter, contentDescription = null) // token-exempt: 不得豁免无障碍
    }

    // Exempt 1: multi-line Icon with // a11y-exempt: above Icon(
    Box {
        // a11y-exempt: 卡片装饰角标由外层语义播报
        Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null
        )
    }
    // Exempt 2: multi-line XPeachIconButton with // a11y-exempt: above XPeachIconButton(
    // a11y-exempt: 演示骨架占位图标按钮
    XPeachIconButton(
        icon = Icons.Default.Settings,
        contentDescription = null,
        onClick = {}
    )
    // Exempt 3: non-interactive decorative Icon recorded in exemptions & auditable via --no-exempt
    Box {
        Icon(Icons.Default.Sparkles, contentDescription = null) // decorative
    }
}
`;
  const normal = scanKotlinSource("feature/today/src/main/kotlin/ui/LongSignatureA11yHost.kt", src);
  const normalA11y = normal.findings.filter(f => f.rule === "a11y-missing-content-description");
  assert.equal(normalA11y.length, 6, "expected 6 unwaived a11y warnings in normal mode, got " + JSON.stringify(normalA11y));
  assert.equal(normal.exemptions.length, 3, "expected 3 recorded a11y/decorative exemptions, got " + JSON.stringify(normal.exemptions));

  const audit = scanKotlinSource("feature/today/src/main/kotlin/ui/LongSignatureA11yHost.kt", src, { noExempt: true });
  const auditA11y = audit.findings.filter(f => f.rule === "a11y-missing-content-description");
  assert.equal(audit.exemptions.length, 0, "--no-exempt must record 0 exemptions");
  assert.equal(auditA11y.length, 9, "--no-exempt must audit all 9 a11y cases including // decorative, got " + JSON.stringify(auditA11y));
});

test("CLI fail-closed, explicit non-ui paths, symlink CLI entry, and tools/ui-token-check/run wrapper smoke", () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), "cis-ui-token-check-p1-"));
  const outsideDir = fs.mkdtempSync(path.join(os.tmpdir(), "cis-ui-token-check-outside-"));
  const symlinkDir = fs.mkdtempSync(path.join(os.tmpdir(), "cis-ui-token-check-link-"));
  let unreadableDir = null;
  try {
    writeFixtureFiles(tmpRoot, {
      "feature/importer/src/main/kotlin/cn/edu/haut/campus/feature/importer/ImporterScreen.kt": [
        "package cn.edu.haut.campus.feature.importer",
        "val c = Color(0xFF112233)"
      ].join("\n"),
      "core/designsystem/src/main/kotlin/cn/edu/haut/campus/core/designsystem/Sample.kt": [
        "package cn.edu.haut.campus.core.designsystem",
        "val pad = 16.dp"
      ].join("\n"),
      "docs/README.md": "# No Kotlin files here\n"
    });
    writeFixtureFiles(outsideDir, {
      "Outside.kt": "val c = Color(0xFF000000)\n"
    });
    fs.symlinkSync(outsideDir, path.join(tmpRoot, "escape-link"));

    // 1. Explicit module without ui/ subdir (feature/importer) scans main-source .kt instead of 0 files
    const importerShort = runCli(["--root", tmpRoot, "--paths", "importer", "--format", "json"]);
    assert.equal(importerShort.rc, 1, "importer shortcut must detect color error");
    assert.equal(JSON.parse(importerShort.stdout).scannedFiles, 1);

    const importerFull = runCli(["--root", tmpRoot, "--paths", "feature/importer", "--format", "json"]);
    assert.equal(importerFull.rc, 1, "feature/importer must detect color error");
    assert.equal(JSON.parse(importerFull.stdout).scannedFiles, 1);

    // 2. Explicit non-feature module without ui/ subdir (core/designsystem) scans main-source .kt
    const coreDs = runCli(["--root", tmpRoot, "--paths", "core/designsystem", "--format", "json"]);
    assert.equal(coreDs.rc, 1, "core/designsystem must detect dp error");
    assert.equal(JSON.parse(coreDs.stdout).scannedFiles, 1);

    // 3. Explicit directory containing 0 Kotlin files must fail-closed with exit code 2
    const emptyDocs = runCli(["--root", tmpRoot, "--paths", "docs"]);
    assert.equal(emptyDocs.rc, 2, "directory with 0 Kotlin files must fail-closed (exit 2)");
    assert.match(emptyDocs.stderr, /No Kotlin source files matched/);

    // 4. Root "/" / "///" / "../" / symlink escape must fail-closed with exit code 2
    for (const escaping of ["/", "///", "../outside", "escape-link"]) {
      const res = runCli(["--root", tmpRoot, "--paths", escaping]);
      assert.equal(res.rc, 2, "escaping path " + escaping + " must exit 2");
      assert.match(res.stderr, /Path escapes repository root/, "expected escape error for " + escaping + ", got " + res.stderr);
    }

    // 5. Unreadable directory must not be swallowed (skip only when running as root)
    if (typeof process.getuid === "function" && process.getuid() !== 0) {
      unreadableDir = path.join(tmpRoot, "feature", "locked", "src", "main", "kotlin", "ui");
      fs.mkdirSync(unreadableDir, { recursive: true });
      fs.chmodSync(unreadableDir, 0o000);
      const lockedRes = runCli(["--root", tmpRoot, "--paths", "feature/locked"]);
      assert.equal(lockedRes.rc, 2, "unreadable directory must fail-closed with exit 2");
      assert.match(lockedRes.stderr, /Failed to read directory/);
    }

    // 6. Invoking check.mjs through a symlink must still trigger CLI entrypoint
    const cliSymlink = path.join(symlinkDir, "check-link.mjs");
    fs.symlinkSync(CHECK_CLI, cliSymlink);
    const linkStdout = execFileSync(process.execPath, [cliSymlink, "--help"], { encoding: "utf8" });
    assert.match(linkStdout, /Usage: node tools\/ui-token-check\/check\.mjs/);

    // 7. Wrapper script tools/ui-token-check/run smoke test
    const wrapperEnv = {
      ...process.env,
      PATH: path.dirname(process.execPath) + path.delimiter + (process.env.PATH || "")
    };
    const wrapperHelp = execFileSync(RUN_WRAPPER, ["--help"], { encoding: "utf8", env: wrapperEnv });
    assert.match(wrapperHelp, /Usage: node tools\/ui-token-check\/check\.mjs/);
    let wrapperRc = 0;
    let wrapperOut = "";
    try {
      wrapperOut = execFileSync(RUN_WRAPPER, ["--root", tmpRoot, "--paths", "importer", "--format", "summary"], {
        encoding: "utf8",
        stdio: ["ignore", "pipe", "pipe"],
        env: wrapperEnv
      });
    } catch (error) {
      wrapperRc = error.status ?? 2;
      wrapperOut = error.stdout ? String(error.stdout) : "";
    }
    assert.equal(wrapperRc, 1, "run wrapper should exit 1 on importer error");
    assert.match(wrapperOut, /UI_TOKEN_CHECK_FAIL files=1 errors=1/);
  } finally {
    if (unreadableDir) {
      try { fs.chmodSync(unreadableDir, 0o755); } catch {}
    }
    fs.rmSync(tmpRoot, { recursive: true, force: true });
    fs.rmSync(outsideDir, { recursive: true, force: true });
    fs.rmSync(symlinkDir, { recursive: true, force: true });
  }
});

test("CLI --all-ui preset: covers feature ui + non-/ui/ root screens + app + core/ui-runtime + widget, skips core/designsystem & tests, fails closed on conflict/empty", () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), "cis-ui-token-check-all-ui-"));
  const emptyRoot = fs.mkdtempSync(path.join(os.tmpdir(), "cis-ui-token-check-all-ui-empty-"));
  try {
    writeFixtureFiles(tmpRoot, {
      "feature/today/src/main/kotlin/cn/edu/haut/campus/feature/today/ui/TodayScreen.kt":
        "package cn.edu.haut.campus.feature.today.ui\nval ok = 0.dp\n",
      "feature/importer/src/main/kotlin/cn/edu/haut/campus/feature/importer/ui/ImporterChild.kt":
        "package cn.edu.haut.campus.feature.importer.ui\nval ok = 0.dp\n",
      "feature/importer/src/main/kotlin/cn/edu/haut/campus/feature/importer/ImporterScreen.kt":
        "package cn.edu.haut.campus.feature.importer\nval leakRoot = 12.dp\n",
      "app/src/main/kotlin/cn/edu/haut/campus/MainActivity.kt":
        "package cn.edu.haut.campus\nval leakApp = Color.Red\n",
      "app/src/main/kotlin/cn/edu/haut/campus/ui/CampusBottomDock.kt":
        "package cn.edu.haut.campus.ui\nval okDock = 0.dp\n",
      "core/ui-runtime/src/main/kotlin/cn/edu/haut/campus/core/uiruntime/ExtensionSlotHost.kt":
        "package cn.edu.haut.campus.core.uiruntime\nval leakRuntime = 14.sp\n",
      "widget/today/src/main/kotlin/cn/edu/haut/campus/widget/today/TodayAppWidgetProvider.kt":
        "package cn.edu.haut.campus.widget.today\nval leakWidget = Color(0xFF123456)\n",
      "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/root/backup/BackupCenterSection.kt":
        "package cn.edu.haut.campus.feature.settings.root.backup\nval leakNonUi = 8.dp\n",
      // Must be excluded by --all-ui:
      "core/designsystem/src/main/kotlin/cn/edu/haut/campus/core/designsystem/tokens/ColorTokens.kt":
        "package cn.edu.haut.campus.core.designsystem.tokens\nval brand = Color(0xFF053968)\n",
      "core/database/src/main/kotlin/cn/edu/haut/campus/core/database/CampusRepository.kt":
        "package cn.edu.haut.campus.core.database\nval nonUiCore = Color(0xFF000000)\n",
      "app/src/test/kotlin/cn/edu/haut/campus/MainActivityTest.kt":
        "package cn.edu.haut.campus\nval testOnly = Color.Red\n"
    });

    // 1. Default scan only covers feature/*/ui (2 files, misses ImporterScreen.kt & extended UI)
    const defaultReport = runCheck({ root: tmpRoot, strictA11y: true });
    assert.equal(defaultReport.scannedFiles, 2);
    assert.equal(defaultReport.summary.errors, 0);

    // 2. --all-ui catches all 8 UI files and all 5 leaks while excluding designsystem/database/test
    const allUiCli = runCli(["--root", tmpRoot, "--all-ui", "--strict-a11y", "--format", "json"]);
    assert.equal(allUiCli.rc, 1, "--all-ui must exit 1 when extended UI leaks exist");
    const allUiJson = JSON.parse(allUiCli.stdout);
    assert.equal(allUiJson.options.allUi, true);
    assert.equal(allUiJson.scannedFiles, 8, "expected 8 UI files across feature/app/ui-runtime/widget");
    assert.equal(allUiJson.summary.errors, 5, "expected 5 errors (importer root, app, ui-runtime, widget, settings backup)");
    assert.ok(allUiJson.summary.byModule["core/ui-runtime"], "summary should distinguish core/ui-runtime module");
    assert.ok(allUiJson.summary.byModule["widget/today"], "summary should distinguish widget/today module");

    // 3. Combining --all-ui and --paths must fail-closed with exit code 2
    const conflictCli = runCli(["--root", tmpRoot, "--all-ui", "--paths", "today"]);
    assert.equal(conflictCli.rc, 2, "combining --all-ui and --paths must exit 2");
    assert.match(conflictCli.stderr, /Cannot combine --all-ui with --paths/);

    // 4. Empty repository under --all-ui must fail-closed with exit code 2
    const emptyCli = runCli(["--root", emptyRoot, "--all-ui"]);
    assert.equal(emptyCli.rc, 2, "empty --all-ui root must fail-closed with exit 2");
    assert.match(emptyCli.stderr, /No Kotlin source files matched --all-ui preset/);
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
    fs.rmSync(emptyRoot, { recursive: true, force: true });
  }
});

console.log("UI_TOKEN_CHECK_SELFTEST_PASS tests=" + passed);
