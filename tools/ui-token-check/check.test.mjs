#!/usr/bin/env node
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { runCheck, scanKotlinSource } from "./check.mjs";

const SCRIPT_DIR = path.dirname(fileURLToPath(import.meta.url));
const CHECK_CLI = path.join(SCRIPT_DIR, "check.mjs");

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

console.log("UI_TOKEN_CHECK_SELFTEST_PASS tests=" + passed);
