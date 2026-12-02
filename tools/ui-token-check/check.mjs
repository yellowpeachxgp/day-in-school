#!/usr/bin/env node
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import {
  extractModifierChain,
  findBlockOwnerCall,
  findEnclosingBlock,
  findEnclosingCallContext,
  findMatchingDelimiter,
  lexKotlin,
  matchBackwardDelimiter,
  offsetToLineCol,
  readIdentifierBefore,
  splitTopLevelArgs
} from "./lib/kotlin-lex.mjs";

export { lexKotlin };

const SCRIPT_DIR = path.dirname(fileURLToPath(import.meta.url));
const DEFAULT_ROOT = path.resolve(SCRIPT_DIR, "../..");

const SKIP_DIR_NAMES = new Set([
  ".git", ".gradle", ".idea", ".kotlin", ".cxx", "build", "dist", "node_modules", "out"
]);

const ALL_UI_SCAN_ROOTS = ["app", "core/ui-runtime", "feature", "widget"];

const COMPOSE_NAMED_COLORS = new Set([
  "Red", "Blue", "Gray", "White", "Black", "Green", "Yellow", "Cyan", "Magenta", "LightGray", "DarkGray"
]);

const ANDROID_GRAPHICS_NAMED_COLORS = new Set([
  "WHITE", "BLACK", "RED", "BLUE", "GREEN", "YELLOW", "CYAN", "MAGENTA", "GRAY", "LTGRAY", "DKGRAY"
]);

const BORDER_CALLS = new Set(["BorderStroke", "border", "HorizontalDivider", "VerticalDivider"]);
const BORDER_PARAMS = new Set(["borderWidth", "strokeWidth", "thickness", "dividerThickness"]);
const SHAPE_CALLS = new Set([
  "RoundedCornerShape", "CutCornerShape", "AbsoluteRoundedCornerShape", "AbsoluteCutCornerShape", "CornerSize"
]);
const SHAPE_PARAMS = new Set(["cornerRadius", "topStart", "topEnd", "bottomStart", "bottomEnd"]);
const ELEVATION_CALLS = new Set([
  "shadow", "cardElevation", "elevatedCardElevation", "buttonElevation",
  "floatingActionButtonElevation", "surfaceElevation", "dialogElevation"
]);
const LAYOUT_DP_CALLS = new Set([
  "padding", "PaddingValues", "spacedBy", "size", "width", "height", "defaultMinSize",
  "widthIn", "heightIn", "sizeIn", "requiredSize", "requiredWidth", "requiredHeight",
  "offset", "absoluteOffset", "absolutePadding", "paddingFromBaseline", "Spacer", "XPeachInsetDivider"
]);
const LAYOUT_DP_PARAM_RE = /(?:padding|width|height|size|spacing|gap|offset|radius|margin|inset|blur|elevation|thickness|stroke)/i;

const ICON_BUTTON_CONTAINERS = new Set([
  "IconButton", "FilledIconButton", "OutlinedIconButton", "FilledTonalIconButton",
  "IconToggleButton", "FilledIconToggleButton", "OutlinedIconToggleButton", "FilledTonalIconToggleButton",
  "FloatingActionButton", "SmallFloatingActionButton", "LargeFloatingActionButton", "XPeachIconButton"
]);
const ICON_BUTTON_CALL_RE = new RegExp(
  "(?<![A-Za-z0-9_.])(" + [...ICON_BUTTON_CONTAINERS].join("|") + ")\\s*\\(",
  "g"
);

const LABELED_OR_DECORATIVE_CONTAINERS = new Set([
  "Button", "FilledTonalButton", "OutlinedButton", "TextButton", "ElevatedButton",
  "ExtendedFloatingActionButton", "FilterChip", "AssistChip", "InputChip", "SuggestionChip",
  "ElevatedFilterChip", "ElevatedAssistChip", "ElevatedSuggestionChip",
  "NavigationBarItem", "NavigationRailItem", "NavigationDrawerItem", "Tab", "LeadingIconTab",
  "DropdownMenuItem", "ListItem", "Badge", "BadgedBox", "Snackbar",
  "XPeachActionButton", "XPeachPrimaryButton", "XPeachSecondaryButton", "XPeachTonalButton",
  "XPeachChip", "XPeachBadge", "XPeachStatusBadge", "XPeachTag", "XPeachEmptyState"
]);

const DECORATIVE_SLOT_PARAMS = new Set([
  "leadingIcon", "trailingIcon", "icon", "navigationIcon", "leadingContent", "trailingContent", "badge"
]);

const LOCAL_LAYOUT_CONTAINERS = new Set([
  "Row", "Column", "Box", "Surface", "Card", "ElevatedCard", "OutlinedCard",
  "FlowRow", "FlowColumn", "BoxWithConstraints", "ListItem",
  "XPeachCard", "XPeachGlassCard", "XPeachSectionCard", "XPeachSurfaceCard"
]);

const INTERACTIVE_MODIFIER_RE = /\.(clickable|combinedClickable|toggleable|triStateToggleable|selectable)\s*(?:\(|\{)/g;
const MIN_TOUCH_TARGET_DP = 48;

const DP_LITERAL_RE = /(?<![A-Za-z0-9_.)\]])(?:\(\s*[+-]?\s*(\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?)[fFdD]?\s*\)|(\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?)[fFdD]?)\s*\.\s*dp(?![A-Za-z0-9_])/g;
const SP_LITERAL_RE = /(?<![A-Za-z0-9_.)\]])(?:\(\s*[+-]?\s*(\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?)[fFdD]?\s*\)|(\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?)[fFdD]?)\s*\.\s*sp(?![A-Za-z0-9_])/g;

const EXEMPT_COMMENT_RE = /\/\/\s*(token-exempt|a11y-exempt)\s*:(.*)$/i;
const DECORATIVE_COMMENT_RE = /\/\/\s*(?:decorative\b|装饰(?:性|图标)?)/i;

function parseUnitLiteralNumber(match) {
  const numStr = (match[1] || match[2] || "").replace(/_/g, "");
  return Number.parseFloat(numStr);
}

function usage() {
  console.log([
    "Usage: node tools/ui-token-check/check.mjs [options]",
    "",
    "Static checker for Compose UI design tokens (color/dp/sp) and accessibility guardrails",
    "in feature/*/ui/**/*.kt (zero external dependencies, Node.js 22+).",
    "",
    "Options:",
    "  --root <dir>                 Repository root directory (default: repo root)",
    "  --all-ui                     Scan full UI preset: feature/*/src/main/**/*.kt (incl. non-/ui/",
    "                               root screens/routes/sections), app/src/main/**/*.kt,",
    "                               core/ui-runtime/src/main/**/*.kt, and widget/*/src/main/**/*.kt",
    "  --paths <p1,p2,...>          Comma-separated or repeatable paths or feature names",
    "                               (e.g. --paths today,timetable or --paths feature/today;",
    "                               cannot be combined with --all-ui)",
    "  --format <text|json|summary> Output format (default: text)",
    "  --strict-a11y                Treat accessibility warnings as errors (exit 1)",
    "  --dp-mode <all|layout-only>  Check all non-zero .dp literals (default: all)",
    "                               or only layout/shape/border/elevation API contexts",
    "  --no-exempt                  Ignore // token-exempt:, // a11y-exempt:, and // decorative annotations",
    "  --max-findings <n>           Limit finding lines in text mode (0 = unlimited)",
    "  -h, --help                   Show this help message",
    "",
    "Exit codes:",
    "  0  No errors (warnings allowed unless --strict-a11y is passed)",
    "  1  One or more errors found",
    "  2  Invalid CLI arguments, missing/empty/escaping paths, or runtime error"
  ].join("\n"));
}

export function parseArgs(argv) {
  const options = {
    root: DEFAULT_ROOT,
    allUi: false,
    paths: [],
    format: "text",
    strictA11y: false,
    dpMode: "all",
    noExempt: false,
    maxFindings: 0,
    help: false
  };
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if (arg === "--help" || arg === "-h") {
      options.help = true;
    } else if (arg === "--all-ui") {
      options.allUi = true;
    } else if (arg === "--root") {
      i += 1;
      if (!argv[i]) throw new Error("--root requires a value");
      options.root = path.resolve(argv[i]);
    } else if (arg === "--paths" || arg === "--path") {
      i += 1;
      if (!argv[i]) throw new Error(arg + " requires a value");
      const parts = argv[i].split(",").map(item => item.trim()).filter(Boolean);
      if (parts.length === 0) throw new Error(arg + " requires at least one non-empty path");
      options.paths.push(...parts);
    } else if (arg === "--format") {
      i += 1;
      if (!argv[i] || !["text", "json", "summary"].includes(argv[i])) {
        throw new Error("--format must be text, json, or summary");
      }
      options.format = argv[i];
    } else if (arg === "--strict-a11y") {
      options.strictA11y = true;
    } else if (arg === "--dp-mode") {
      i += 1;
      if (!argv[i] || !["all", "layout-only"].includes(argv[i])) {
        throw new Error("--dp-mode must be all or layout-only");
      }
      options.dpMode = argv[i];
    } else if (arg === "--no-exempt") {
      options.noExempt = true;
    } else if (arg === "--max-findings") {
      i += 1;
      if (!argv[i] || !/^\d+$/.test(argv[i])) {
        throw new Error("--max-findings must be a non-negative integer");
      }
      options.maxFindings = Number.parseInt(argv[i], 10);
    } else {
      throw new Error("Unknown argument: " + arg);
    }
  }
  if (options.allUi && options.paths.length > 0) {
    throw new Error("Cannot combine --all-ui with --paths");
  }
  return options;
}

function toPosixPath(filePath) {
  return filePath.split(path.sep).join("/");
}

function redactPathForOutput(value) {
  const configuredRoot = (process.env.CIS_CAMPUS_ROOT || "").trim().replace(/\/+$/, "");
  if (!configuredRoot) return value;
  const candidates = [configuredRoot];
  try {
    const canonicalRoot = fs.realpathSync(configuredRoot).replace(/\/+$/, "");
    if (!candidates.includes(canonicalRoot)) candidates.push(canonicalRoot);
  } catch {
    // Keep configured spelling when canonicalization is unavailable.
  }
  candidates.sort((a, b) => b.length - a.length);
  let output = String(value);
  for (const campusRoot of candidates) {
    if (output === campusRoot) return "<campus-root>";
    if (output.includes(campusRoot)) {
      output = output.split(campusRoot).join("<campus-root>");
    }
  }
  return output;
}

function isMainSourceKotlinFile(relPosixPath) {
  if (!relPosixPath.endsWith(".kt")) return false;
  if (/\/src\/(?:test|androidTest|testFixtures)\//.test(relPosixPath)) return false;
  return true;
}

export function isDefaultFeatureUiFile(relPosixPath) {
  if (!isMainSourceKotlinFile(relPosixPath)) return false;
  if (!/^feature\/[^/]+\/(?:.+\/)?ui\/.+\.kt$/.test(relPosixPath)) return false;
  return true;
}

export function isAllUiSourceFile(relPosixPath) {
  if (!isMainSourceKotlinFile(relPosixPath)) return false;
  return (
    /^feature\/[^/]+\/src\/main\/.+\.kt$/.test(relPosixPath) ||
    /^app\/src\/main\/.+\.kt$/.test(relPosixPath) ||
    /^core\/ui-runtime\/src\/main\/.+\.kt$/.test(relPosixPath) ||
    /^widget\/[^/]+\/src\/main\/.+\.kt$/.test(relPosixPath)
  );
}

export function extractModuleName(relPosixPath) {
  const featureMatch = relPosixPath.match(/^feature\/([^/]+)\//);
  if (featureMatch) return "feature/" + featureMatch[1];
  const subModuleMatch = relPosixPath.match(/^(core|widget)\/([^/]+)\//);
  if (subModuleMatch) return subModuleMatch[1] + "/" + subModuleMatch[2];
  const top = relPosixPath.split("/")[0];
  return top || "(root)";
}

function isEscapingRelativePath(relPosix) {
  return relPosix === ".." || relPosix.startsWith("../") || path.isAbsolute(relPosix);
}

function walkKotlinFiles(root, relativeDir, predicate, out) {
  const absoluteDir = relativeDir ? path.join(root, relativeDir) : root;
  let entries;
  try {
    entries = fs.readdirSync(absoluteDir, { withFileTypes: true });
  } catch (error) {
    const code = error && error.code ? error.code : "IO_ERROR";
    throw new Error("Failed to read directory (" + code + "): " + redactPathForOutput(absoluteDir));
  }
  for (const entry of entries) {
    if (entry.isDirectory()) {
      if (SKIP_DIR_NAMES.has(entry.name)) continue;
      const nextRel = relativeDir ? relativeDir + "/" + entry.name : entry.name;
      walkKotlinFiles(root, nextRel, predicate, out);
    } else if (entry.isFile() && entry.name.endsWith(".kt")) {
      const fileRel = relativeDir ? relativeDir + "/" + entry.name : entry.name;
      if (predicate(fileRel)) out.add(fileRel);
    }
  }
}

export function resolveTargetFiles(root, requestedPaths, extraOptions = {}) {
  const resolvedRoot = path.resolve(root);
  const allUi = Boolean(extraOptions && extraOptions.allUi);
  let realRoot = resolvedRoot;
  try {
    realRoot = fs.realpathSync(resolvedRoot);
  } catch {
    // Fallback to resolvedRoot if canonicalization is unavailable.
  }

  const resolved = new Set();
  if (allUi) {
    if (requestedPaths && requestedPaths.length > 0) {
      throw new Error("Cannot combine --all-ui with --paths");
    }
    for (const scanRoot of ALL_UI_SCAN_ROOTS) {
      const candidateDir = path.join(resolvedRoot, scanRoot);
      if (fs.existsSync(candidateDir) && fs.statSync(candidateDir).isDirectory()) {
        walkKotlinFiles(resolvedRoot, scanRoot, isAllUiSourceFile, resolved);
      }
    }
    if (resolved.size === 0) {
      throw new Error("No Kotlin source files matched --all-ui preset");
    }
    return [...resolved].sort();
  }

  if (!requestedPaths || requestedPaths.length === 0) {
    const featureDir = path.join(resolvedRoot, "feature");
    if (fs.existsSync(featureDir)) {
      walkKotlinFiles(resolvedRoot, "feature", isDefaultFeatureUiFile, resolved);
    }
    return [...resolved].sort();
  }

  for (const rawInput of requestedPaths) {
    const trimmed = String(rawInput || "").trim();
    if (!trimmed) {
      throw new Error("Empty path in --paths");
    }

    // Resolve BEFORE stripping trailing slashes so "/" or "///" never collapse to "".
    let candidateAbs = path.resolve(resolvedRoot, trimmed);
    const trimmedNoTrailing = trimmed.replace(/\/+$/, "");
    const canTryFeatureShortcut =
      !path.isAbsolute(trimmed) &&
      trimmedNoTrailing.length > 0 &&
      trimmedNoTrailing !== "." &&
      trimmedNoTrailing !== ".." &&
      !trimmedNoTrailing.includes("/") &&
      !trimmedNoTrailing.includes("\\");

    if (canTryFeatureShortcut && !fs.existsSync(candidateAbs)) {
      const featureShortcut = path.resolve(resolvedRoot, "feature", trimmedNoTrailing);
      if (fs.existsSync(featureShortcut)) candidateAbs = featureShortcut;
    }

    const rel = toPosixPath(path.relative(resolvedRoot, candidateAbs));
    if (isEscapingRelativePath(rel)) {
      throw new Error("Path escapes repository root: " + rawInput);
    }

    if (!fs.existsSync(candidateAbs)) {
      throw new Error("Path does not exist: " + rawInput);
    }

    const realCandidate = fs.realpathSync(candidateAbs);
    const realRel = toPosixPath(path.relative(realRoot, realCandidate));
    if (isEscapingRelativePath(realRel)) {
      throw new Error("Path escapes repository root: " + rawInput);
    }

    const stat = fs.statSync(candidateAbs);
    if (stat.isFile()) {
      if (!rel.endsWith(".kt")) {
        throw new Error("Explicit file path is not a Kotlin (.kt) file: " + rawInput);
      }
      resolved.add(rel);
    } else if (stat.isDirectory()) {
      const dirMatches = new Set();
      const alreadyInsideUi = /(?:^|\/)ui(?:$|\/)/.test(rel);
      if (alreadyInsideUi) {
        walkKotlinFiles(resolvedRoot, rel, isMainSourceKotlinFile, dirMatches);
      } else {
        // Prefer standard feature/*/ui/**/*.kt when present (e.g. --paths today skips state/).
        // If an explicit directory has no ui/ subpackage (e.g. feature/importer or core/designsystem),
        // fall back to scanning all main-source .kt files directly under that directory.
        walkKotlinFiles(resolvedRoot, rel, isDefaultFeatureUiFile, dirMatches);
        if (dirMatches.size === 0) {
          walkKotlinFiles(resolvedRoot, rel, isMainSourceKotlinFile, dirMatches);
        }
      }
      if (dirMatches.size === 0) {
        throw new Error(
          "No Kotlin source files matched explicit --paths target: " + rawInput +
          " (pass a directory containing main-source .kt files or an explicit .kt file path)"
        );
      }
      for (const fileRel of dirMatches) resolved.add(fileRel);
    }
  }
  return [...resolved].sort();
}

function collectCommentCandidateLines(lex, baseLines) {
  const candidates = [];
  const seen = new Set();
  for (const line of baseLines) {
    if (!line || line < 1) continue;
    if (!seen.has(line)) {
      seen.add(line);
      candidates.push(line);
    }
    if (line > 1 && lex.commentOnlyLines.has(line - 1) && !seen.has(line - 1)) {
      seen.add(line - 1);
      candidates.push(line - 1);
    }
  }
  return candidates;
}

function checkExemption(lex, baseLines, category) {
  const candidates = collectCommentCandidateLines(lex, baseLines);
  let invalidMatch = null;
  for (const candidateLine of candidates) {
    const comment = lex.lineComments.get(candidateLine);
    if (!comment) continue;
    const match = comment.match(EXEMPT_COMMENT_RE);
    if (!match) continue;
    const tag = match[1].toLowerCase();
    const reason = match[2].trim();
    if (tag === "a11y-exempt" && category !== "a11y") continue;
    if (tag === "token-exempt" && category === "a11y") continue;
    if (!reason) {
      if (!invalidMatch) invalidMatch = { exempt: false, invalid: true, line: candidateLine, tag };
      continue;
    }
    return { exempt: true, invalid: false, line: candidateLine, tag, reason };
  }
  return invalidMatch || { exempt: false, invalid: false };
}

function findDecorativeComment(lex, baseLines) {
  const candidates = collectCommentCandidateLines(lex, baseLines);
  for (const candidateLine of candidates) {
    const comment = lex.lineComments.get(candidateLine);
    if (comment && DECORATIVE_COMMENT_RE.test(comment)) {
      return { line: candidateLine, reason: comment.replace(/^\/\/\s*/, "").trim() || "decorative" };
    }
  }
  return null;
}

function classifyDpContext(code, offset) {
  const { frames, calls, params } = findEnclosingCallContext(code, offset, 4);

  // Innermost call/parameter frame takes precedence (e.g. .border(1.dp, color, RoundedCornerShape(8.dp))
  // classifies 1.dp as hardcoded-dp-border and 8.dp as hardcoded-dp-shape).
  for (const frame of frames) {
    if ((frame.call && SHAPE_CALLS.has(frame.call)) || (frame.param && SHAPE_PARAMS.has(frame.param))) {
      return {
        rule: "hardcoded-dp-shape",
        inKnownLayoutContext: true,
        hint: "圆角尺寸请使用 MaterialTheme.shapes / ShapeTokens"
      };
    }
    if ((frame.call && BORDER_CALLS.has(frame.call)) || (frame.param && BORDER_PARAMS.has(frame.param))) {
      return {
        rule: "hardcoded-dp-border",
        inKnownLayoutContext: true,
        hint: "边框/描边宽度请使用 BorderTokens（如 hairline / thin / medium）"
      };
    }
    if ((frame.call && ELEVATION_CALLS.has(frame.call)) || (frame.param && /elevation/i.test(frame.param))) {
      return {
        rule: "hardcoded-dp-elevation",
        inKnownLayoutContext: true,
        hint: "阴影高度请使用 ElevationTokens"
      };
    }
    if (frame.call && LAYOUT_DP_CALLS.has(frame.call)) {
      return {
        rule: "hardcoded-dp",
        inKnownLayoutContext: true,
        hint: "布局/尺寸字面量请使用 SpacingTokens / SizeTokens（特殊情况可加 // token-exempt: <原因>）"
      };
    }
  }

  const inKnownLayoutContext =
    calls.some(c => LAYOUT_DP_CALLS.has(c)) ||
    params.some(p => LAYOUT_DP_PARAM_RE.test(p));

  return {
    rule: "hardcoded-dp",
    inKnownLayoutContext,
    hint: "布局/尺寸字面量请使用 SpacingTokens / SizeTokens（特殊情况可加 // token-exempt: <原因>）"
  };
}

function isLiteralColorConstructorArg(argText) {
  const trimmed = argText.trim();
  if (!trimmed) return false;
  if (/\b0[xX][0-9a-fA-F_]+[uUlL]*\b/.test(trimmed)) return true;
  for (const rawArg of splitTopLevelArgs(trimmed)) {
    const cleaned = rawArg.trim().replace(/^[A-Za-z_][A-Za-z0-9_]*\s*=\s*/, "").trim();
    if (cleaned && /^[+-]?\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?[fFdDlLuU]*$/.test(cleaned)) {
      return true;
    }
  }
  return false;
}

function isColorQualifierAllowed(code, colorStart) {
  if (colorStart === 0) return true;
  const prev = code[colorStart - 1];
  if (prev !== ".") return !/[A-Za-z0-9_]/.test(prev);
  const qualifier = readIdentifierBefore(code, colorStart - 1).full;
  return qualifier === "androidx.compose.ui.graphics" || qualifier === "android.graphics";
}

function scanColors(lex, emit) {
  const { code, source } = lex;

  // 1. Compose Color(0x...) / Color(red = ..., ...)
  for (const match of code.matchAll(/(?<![A-Za-z0-9_])Color\s*\(/g)) {
    const colorStart = match.index;
    if (!isColorQualifierAllowed(code, colorStart)) continue;
    if (/\bfun\s+$/.test(code.slice(Math.max(0, colorStart - 12), colorStart))) continue;
    const openParen = match.index + match[0].length - 1;
    const closeParen = findMatchingDelimiter(code, openParen, "(", ")");
    if (closeParen < 0) continue;
    if (!isLiteralColorConstructorArg(code.slice(openParen + 1, closeParen))) continue;
    emit({
      offset: colorStart,
      severity: "error",
      category: "color",
      rule: "hardcoded-color",
      match: source.slice(colorStart, closeParen + 1).replace(/\s+/g, " "),
      hint: "硬编码颜色请替换为 MaterialTheme.colorScheme 或设计颜色 token"
    });
  }

  // 2. Compose Color.Red/White/... and android.graphics.Color.WHITE/... (Transparent & Unspecified allowed)
  for (const match of code.matchAll(/(?<![A-Za-z0-9_])Color\.([A-Za-z_][A-Za-z0-9_]*)(?![A-Za-z0-9_])/g)) {
    const colorStart = match.index;
    if (!isColorQualifierAllowed(code, colorStart)) continue;
    const name = match[1];
    if (name === "Transparent" || name === "Unspecified" || name === "TRANSPARENT") continue;
    if (COMPOSE_NAMED_COLORS.has(name) || ANDROID_GRAPHICS_NAMED_COLORS.has(name)) {
      emit({
        offset: colorStart,
        severity: "error",
        category: "color",
        rule: "hardcoded-color",
        match: match[0],
        hint: "硬编码颜色常量请替换为 MaterialTheme.colorScheme 或设计颜色 token（仅允许 Color.Transparent / Color.Unspecified）"
      });
    }
  }

  // 3. android.graphics.Color.rgb(...) / argb(...) / parseColor("...")
  for (const match of code.matchAll(/(?<![A-Za-z0-9_])(?:android\.graphics\.)?Color\.(rgb|argb|parseColor)\s*\(/g)) {
    const colorStart = match.index;
    const isQualified = match[0].startsWith("android.graphics.");
    if (isQualified) {
      if (colorStart > 0 && /[A-Za-z0-9_.]/.test(code[colorStart - 1])) continue;
    } else if (!isColorQualifierAllowed(code, colorStart)) {
      continue;
    }
    const fnName = match[1];
    const openParen = match.index + match[0].length - 1;
    const closeParen = findMatchingDelimiter(code, openParen, "(", ")");
    if (closeParen < 0) continue;
    const argText = code.slice(openParen + 1, closeParen).trim();
    const isHardcoded = fnName === "parseColor" ? /^"/.test(argText) : isLiteralColorConstructorArg(argText);
    if (!isHardcoded) continue;
    emit({
      offset: colorStart,
      severity: "error",
      category: "color",
      rule: "hardcoded-color",
      match: source.slice(colorStart, closeParen + 1).replace(/\s+/g, " "),
      hint: "android.graphics.Color 字面量请改为从 MaterialTheme.colorScheme / 设计 token 取 toArgb()"
    });
  }
}

function scanDimensionsAndTypography(lex, options, emit) {
  const { code, source } = lex;

  for (const match of code.matchAll(DP_LITERAL_RE)) {
    const value = parseUnitLiteralNumber(match);
    if (!Number.isFinite(value) || value === 0) continue;
    const classification = classifyDpContext(code, match.index);
    if (options.dpMode === "layout-only" && !classification.inKnownLayoutContext) continue;
    emit({
      offset: match.index,
      severity: "error",
      category: "dimension",
      rule: classification.rule,
      match: source.slice(match.index, match.index + match[0].length).replace(/\s+/g, " "),
      hint: classification.hint
    });
  }

  for (const match of code.matchAll(SP_LITERAL_RE)) {
    const value = parseUnitLiteralNumber(match);
    if (!Number.isFinite(value)) continue;
    emit({
      offset: match.index,
      severity: "error",
      category: "typography",
      rule: "hardcoded-sp",
      match: source.slice(match.index, match.index + match[0].length).replace(/\s+/g, " "),
      hint: "硬编码字号/行高请使用 MaterialTheme.typography / TypographyTokens"
    });
  }
}

function hasNullContentDescription(argText) {
  if (/\bcontentDescription\s*=\s*null(?![A-Za-z0-9_])/.test(argText)) return true;
  if (/\bcontentDescription\s*=/.test(argText)) return false;
  const args = splitTopLevelArgs(argText);
  if (args.length < 2) return false;
  const second = args[1].trim();
  if (/^[A-Za-z_][A-Za-z0-9_]*\s*=/.test(second)) return false;
  return second === "null";
}

function hasSemanticsDescription(text) {
  return /\b(?:semantics\s*\(\s*mergeDescendants\s*=\s*true|clearAndSetSemantics\b|contentDescription\s*=\s*(?=\S)(?!null(?![A-Za-z0-9_])))/.test(text);
}

function isFunctionHeaderBeforeParen(code, openParen) {
  let i = openParen - 1;
  while (i >= 0 && /\s/.test(code[i])) i -= 1;
  if (i < 0 || !/[A-Za-z0-9_`]/.test(code[i])) return false;

  // Skip function name and optional receiver type (e.g. RowScope.MyRow or List<T>.MyBar)
  while (i >= 0 && /[A-Za-z0-9_.?<>`*]/.test(code[i])) {
    if (code[i] === ">") {
      const openAngle = matchBackwardDelimiter(code, i, "<", ">");
      if (openAngle < 0) return false;
      i = openAngle - 1;
    } else {
      i -= 1;
    }
  }
  while (i >= 0 && /\s/.test(code[i])) i -= 1;

  // Skip optional generic parameter declaration <T, U> between `fun` and function name
  if (i >= 0 && code[i] === ">") {
    const openAngle = matchBackwardDelimiter(code, i, "<", ">");
    if (openAngle < 0) return false;
    i = openAngle - 1;
    while (i >= 0 && /\s/.test(code[i])) i -= 1;
  }

  const start = i - 2;
  if (start < 0 || code.slice(start, i + 1) !== "fun") return false;
  if (start > 0 && /[A-Za-z0-9_]/.test(code[start - 1])) return false;
  return true;
}

function isFunctionBodyBlock(code, blockOpen) {
  let i = blockOpen - 1;
  while (i >= 0 && /\s/.test(code[i])) i -= 1;
  if (i < 0) return false;

  // Case 1: `fun Foo(...) {` (no explicit return type)
  if (code[i] === ")") {
    const openParen = matchBackwardDelimiter(code, i, "(", ")");
    if (openParen < 0) return false;
    return isFunctionHeaderBeforeParen(code, openParen);
  }

  // Case 2: `fun Foo(...): ReturnType [where ...] {`
  let paren = 0;
  let angle = 0;
  let bracket = 0;
  for (; i >= 0; i -= 1) {
    const ch = code[i];
    if (ch === ")") paren += 1;
    else if (ch === "(") {
      if (paren > 0) paren -= 1;
      else return false;
    } else if (ch === ">") angle += 1;
    else if (ch === "<") {
      if (angle > 0) angle -= 1;
      else return false;
    } else if (ch === "]") bracket += 1;
    else if (ch === "[") {
      if (bracket > 0) bracket -= 1;
      else return false;
    } else if (paren === 0 && angle === 0 && bracket === 0) {
      if (ch === "{" || ch === "}" || ch === ";" || ch === "=") return false;
      if (ch === ":") {
        let j = i - 1;
        while (j >= 0 && /\s/.test(code[j])) j -= 1;
        if (j >= 0 && code[j] === ")") {
          const openParen = matchBackwardDelimiter(code, j, "(", ")");
          if (openParen >= 0 && isFunctionHeaderBeforeParen(code, openParen)) {
            return true;
          }
        }
      }
    }
  }
  return false;
}

function hasTextSiblingInBlock(blockContent, excludeStart, excludeEnd) {
  const siblings = blockContent.slice(0, excludeStart) + "\n" + blockContent.slice(excludeEnd);
  return /(?<![A-Za-z0-9_])(?:Text|BasicText|SelectionContainer|XPeachText|XPeachBadge|XPeachTag|XPeachSectionTitle)\s*\(/.test(siblings);
}

function extractDpValues(expr) {
  const out = [];
  for (const m of expr.matchAll(DP_LITERAL_RE)) {
    const value = parseUnitLiteralNumber(m);
    if (Number.isFinite(value)) {
      out.push({ text: m[0].replace(/\s+/g, " "), value });
    }
  }
  return out;
}

function parseCallArgumentsWithNames(argText, positionalNames) {
  const parsed = [];
  let sawNamed = false;
  let positionalIndex = 0;
  for (const rawArg of splitTopLevelArgs(argText)) {
    const trimmed = rawArg.trim();
    if (!trimmed) continue;
    const namedMatch = trimmed.match(/^([A-Za-z_][A-Za-z0-9_]*)\s*=(?!=)([\s\S]*)$/);
    if (namedMatch) {
      sawNamed = true;
      parsed.push({ name: namedMatch[1], expr: namedMatch[2] });
    } else {
      const name = !sawNamed && positionalIndex < positionalNames.length ? positionalNames[positionalIndex] : null;
      positionalIndex += 1;
      parsed.push({ name, expr: trimmed });
    }
  }
  return parsed;
}

function isMinThresholdSatisfied(expr) {
  const dps = extractDpValues(expr);
  return dps.length > 0 && dps.every(item => item.value >= MIN_TOUCH_TARGET_DP);
}

function findFirstSmallDp(expr) {
  for (const item of extractDpValues(expr)) {
    if (item.value > 0 && item.value < MIN_TOUCH_TARGET_DP) {
      return item;
    }
  }
  return null;
}

function findSmallTouchTargetDp(modifierChain) {
  if (/\.minimumInteractiveComponentSize\s*\(/.test(modifierChain)) return null;

  let widthMinGuarded = false;
  let heightMinGuarded = false;
  let maxCapViolation = null;
  let requiredSizeViolation = null;
  let fixedSizeViolation = null;

  const sizeModRe = /\.(defaultMinSize|sizeIn|widthIn|heightIn|size|width|height|requiredSize|requiredWidth|requiredHeight)\s*\(/g;
  for (const m of modifierChain.matchAll(sizeModRe)) {
    const modName = m[1];
    const openParen = m.index + m[0].length - 1;
    const closeParen = findMatchingDelimiter(modifierChain, openParen, "(", ")");
    if (closeParen < 0) continue;
    const argText = modifierChain.slice(openParen + 1, closeParen);

    if (modName === "defaultMinSize") {
      for (const arg of parseCallArgumentsWithNames(argText, ["minWidth", "minHeight"])) {
        if (arg.name === "minWidth" && isMinThresholdSatisfied(arg.expr)) widthMinGuarded = true;
        if (arg.name === "minHeight" && isMinThresholdSatisfied(arg.expr)) heightMinGuarded = true;
      }
      continue;
    }

    if (modName === "sizeIn") {
      for (const arg of parseCallArgumentsWithNames(argText, ["minWidth", "minHeight", "maxWidth", "maxHeight"])) {
        if (arg.name === "minWidth" && isMinThresholdSatisfied(arg.expr)) widthMinGuarded = true;
        else if (arg.name === "minHeight" && isMinThresholdSatisfied(arg.expr)) heightMinGuarded = true;
        else if ((arg.name === "maxWidth" || arg.name === "maxHeight") && !maxCapViolation) {
          const small = findFirstSmallDp(arg.expr);
          if (small) {
            maxCapViolation = { modifier: modName, dpText: arg.name + " = " + small.text, value: small.value };
          }
        }
      }
      continue;
    }

    if (modName === "widthIn" || modName === "heightIn") {
      for (const arg of parseCallArgumentsWithNames(argText, ["min", "max"])) {
        if (arg.name === "min" && isMinThresholdSatisfied(arg.expr)) {
          if (modName === "widthIn") widthMinGuarded = true;
          else heightMinGuarded = true;
        } else if (arg.name === "max" && !maxCapViolation) {
          const small = findFirstSmallDp(arg.expr);
          if (small) {
            maxCapViolation = { modifier: modName, dpText: "max = " + small.text, value: small.value };
          }
        }
      }
      continue;
    }

    const small = findFirstSmallDp(argText);
    if (!small) continue;
    if (modName === "requiredSize" || modName === "requiredWidth" || modName === "requiredHeight") {
      if (!requiredSizeViolation) {
        requiredSizeViolation = { modifier: modName, dpText: small.text, value: small.value };
      }
    } else if (!fixedSizeViolation) {
      fixedSizeViolation = { modifier: modName, dpText: small.text, value: small.value };
    }
  }

  // Explicit upper-bound cap (<48.dp) or required* override always shrinks the touch target.
  if (maxCapViolation) return maxCapViolation;
  if (requiredSizeViolation) return requiredSizeViolation;

  // Only waive fixed size/width/height < 48.dp when BOTH axes declare >= 48.dp min bounds.
  if (widthMinGuarded && heightMinGuarded) return null;
  return fixedSizeViolation;
}

function scanAccessibility(lex, options, emit) {
  const { code } = lex;
  const severity = options.strictA11y ? "error" : "warning";

  // 1. Icon(...) / Image(...) with contentDescription = null
  for (const match of code.matchAll(/(?<![A-Za-z0-9_.])(Icon|Image)\s*\(/g)) {
    const callStart = match.index;
    if (/\b(?:fun|class|interface|object)\s+$/.test(code.slice(Math.max(0, callStart - 16), callStart))) continue;
    const openParen = match.index + match[0].length - 1;
    const closeParen = findMatchingDelimiter(code, openParen, "(", ")");
    if (closeParen < 0) continue;
    const argText = code.slice(openParen + 1, closeParen);
    if (!hasNullContentDescription(argText)) continue;

    const callLine = offsetToLineCol(lex.lineStarts, callStart).line;
    const cdMatch = argText.match(/\bcontentDescription\s*=\s*null(?![A-Za-z0-9_])/);
    const reportOffset = cdMatch ? openParen + 1 + cdMatch.index : callStart;

    const selfInteractive = /\.(?:clickable|combinedClickable|toggleable|triStateToggleable|selectable)\b/.test(argText);
    const selfSemantics = hasSemanticsDescription(argText);
    if (selfInteractive && !selfSemantics) {
      emit({
        offset: reportOffset,
        contextLine: callLine,
        severity,
        category: "a11y",
        rule: "a11y-missing-content-description",
        match: match[1] + "(..., contentDescription = null)",
        hint: "可交互的 " + match[1] + " 缺少 contentDescription，TalkBack 无法播报操作含义（不可使用 // decorative 绕过）"
      });
      continue;
    }

    const block = findEnclosingBlock(code, callStart);
    if (!block) continue;
    const owner = findBlockOwnerCall(code, block.open);
    const blockBody = code.slice(block.open + 1, block.close);
    const blockIsFn = isFunctionBodyBlock(code, block.open);
    const hasTextSibling = !blockIsFn && hasTextSiblingInBlock(blockBody, callStart - (block.open + 1), closeParen + 1 - (block.open + 1));

    if (owner.callName && ICON_BUTTON_CONTAINERS.has(owner.callName)) {
      if (!hasTextSibling && !hasSemanticsDescription(owner.callArgs) && !selfSemantics) {
        emit({
          offset: reportOffset,
          contextLine: callLine,
          severity,
          category: "a11y",
          rule: "a11y-missing-content-description",
          match: owner.callName + " -> " + match[1] + "(contentDescription = null)",
          hint: owner.callName + " 内的 " + match[1] + " 缺少 contentDescription，请补充无障碍操作文案（不可使用 // decorative 绕过）"
        });
      }
      continue;
    }

    if (hasTextSibling) continue;
    if (owner.callArgs && hasSemanticsDescription(owner.callArgs)) continue;
    if (owner.callName && LABELED_OR_DECORATIVE_CONTAINERS.has(owner.callName)) continue;
    if (owner.paramName && DECORATIVE_SLOT_PARAMS.has(owner.paramName)) continue;

    let insideIconButtonAncestor = false;
    const parentBlock = findEnclosingBlock(code, block.open);
    if (parentBlock && !isFunctionBodyBlock(code, parentBlock.open)) {
      const parentOwner = findBlockOwnerCall(code, parentBlock.open);
      const parentBody = code.slice(parentBlock.open + 1, parentBlock.close);
      if (parentOwner.callName && ICON_BUTTON_CONTAINERS.has(parentOwner.callName)) {
        if (!hasSemanticsDescription(parentOwner.callArgs) && !selfSemantics &&
            !hasTextSiblingInBlock(parentBody, block.open - (parentBlock.open + 1), block.close + 1 - (parentBlock.open + 1))) {
          insideIconButtonAncestor = true;
        } else {
          continue;
        }
      }
      if (!insideIconButtonAncestor) {
        if (parentOwner.callName && LOCAL_LAYOUT_CONTAINERS.has(parentOwner.callName)) {
          if (hasTextSiblingInBlock(parentBody, block.open - (parentBlock.open + 1), block.close + 1 - (parentBlock.open + 1))) continue;
        }
        if (parentOwner.callArgs && hasSemanticsDescription(parentOwner.callArgs)) continue;
        if (parentOwner.callName && LABELED_OR_DECORATIVE_CONTAINERS.has(parentOwner.callName)) continue;
        if (parentOwner.paramName && DECORATIVE_SLOT_PARAMS.has(parentOwner.paramName)) continue;
      }
    }

    emit({
      offset: reportOffset,
      contextLine: callLine,
      allowDecorative: !insideIconButtonAncestor,
      severity,
      category: "a11y",
      rule: "a11y-missing-content-description",
      match: match[1] + "(contentDescription = null)",
      hint: insideIconButtonAncestor
        ? "图标按钮内的 " + match[1] + " 缺少 contentDescription，请补充无障碍操作文案（不可使用 // decorative 绕过）"
        : "独立 " + match[1] + " 未提供 contentDescription 且无同级文字/语义合并容器；若确为装饰元素请标注 // decorative 或 // a11y-exempt: <原因>"
    });
  }

  // 2. Small touch target on clickable/toggleable/selectable Modifier chains
  for (const match of code.matchAll(INTERACTIVE_MODIFIER_RE)) {
    const chain = extractModifierChain(code, match.index, match.index + match[0].length - 1);
    const small = findSmallTouchTargetDp(chain);
    if (!small) continue;
    emit({
      offset: match.index,
      severity,
      category: "a11y",
      rule: "a11y-small-touch-target",
      match: "." + match[1] + " + ." + small.modifier + "(" + small.dpText + ")",
      hint: "可交互组件尺寸小于 48.dp（当前 " + small.dpText + "），建议扩大触控热区至 >= 48.dp 或配合 minimumInteractiveComponentSize()"
    });
  }

  // 3. IconButton / IconToggleButton / FloatingActionButton / XPeachIconButton checks
  for (const match of code.matchAll(ICON_BUTTON_CALL_RE)) {
    const callStart = match.index;
    if (/\bfun\s+$/.test(code.slice(Math.max(0, callStart - 16), callStart))) continue;
    const openParen = match.index + match[0].length - 1;
    const closeParen = findMatchingDelimiter(code, openParen, "(", ")");
    if (closeParen < 0) continue;
    const argText = code.slice(openParen + 1, closeParen);
    const callLine = offsetToLineCol(lex.lineStarts, callStart).line;

    if (match[1] === "XPeachIconButton" && /\bcontentDescription\s*=\s*null(?![A-Za-z0-9_])/.test(argText)) {
      const cdMatch = argText.match(/\bcontentDescription\s*=\s*null(?![A-Za-z0-9_])/);
      const reportOffset = cdMatch ? openParen + 1 + cdMatch.index : callStart;
      if (!hasSemanticsDescription(argText)) {
        emit({
          offset: reportOffset,
          contextLine: callLine,
          severity,
          category: "a11y",
          rule: "a11y-missing-content-description",
          match: "XPeachIconButton(contentDescription = null)",
          hint: "XPeachIconButton 缺少 contentDescription，TalkBack 无法播报按钮操作语义（不可使用 // decorative 绕过）"
        });
      }
    }

    const modMatch = argText.match(/\bmodifier\s*=/);
    if (!modMatch) continue;
    const modStart = openParen + 1 + modMatch.index + modMatch[0].length;
    const firstArg = splitTopLevelArgs(argText.slice(modMatch.index + modMatch[0].length))[0] || "";
    const small = findSmallTouchTargetDp(firstArg);
    if (!small) continue;
    emit({
      offset: modStart,
      contextLine: callLine,
      severity,
      category: "a11y",
      rule: "a11y-small-touch-target",
      match: match[1] + "(modifier = ... ." + small.modifier + "(" + small.dpText + "))",
      hint: match[1] + " 显式尺寸小于 48.dp（当前 " + small.dpText + "），请确保触控热区 >= 48.dp"
    });
  }
}

export function scanKotlinSource(filePath, source, rawOptions = {}) {
  const options = {
    strictA11y: Boolean(rawOptions.strictA11y),
    dpMode: rawOptions.dpMode || "all",
    noExempt: Boolean(rawOptions.noExempt)
  };
  const lex = lexKotlin(source);
  const moduleName = extractModuleName(filePath);
  const findings = [];
  const exemptions = [];
  const seenFindings = new Set();
  const seenInvalidExempts = new Set();

  function emit(item) {
    const { line, column } = offsetToLineCol(lex.lineStarts, item.offset);
    if (lex.importOrPackageLines.has(line)) return;

    if (!options.noExempt) {
      const checkLines = item.contextLine && item.contextLine !== line ? [line, item.contextLine] : [line];
      const exemption = checkExemption(lex, checkLines, item.category);
      if (exemption.invalid) {
        const key = filePath + ":" + exemption.line;
        if (!seenInvalidExempts.has(key)) {
          seenInvalidExempts.add(key);
          findings.push({
            file: filePath,
            module: moduleName,
            line: exemption.line,
            column: 1,
            severity: "error",
            category: "exempt",
            rule: "invalid-token-exempt",
            match: "// " + exemption.tag + ":",
            snippet: (lex.rawLines[exemption.line - 1] || "").trim(),
            hint: "豁免注释必须写明原因，例如：// " + exemption.tag + ": Canvas 地图标注像素字号"
          });
        }
      } else if (exemption.exempt) {
        exemptions.push({ file: filePath, module: moduleName, line, rule: item.rule, reason: exemption.reason });
        return;
      } else if (item.allowDecorative) {
        const decorative = findDecorativeComment(lex, checkLines);
        if (decorative) {
          exemptions.push({ file: filePath, module: moduleName, line, rule: item.rule, reason: decorative.reason });
          return;
        }
      }
    }

    const dedupeKey = [line, column, item.rule, item.match].join("\0");
    if (seenFindings.has(dedupeKey)) return;
    seenFindings.add(dedupeKey);

    findings.push({
      file: filePath,
      module: moduleName,
      line,
      column,
      severity: item.severity,
      category: item.category,
      rule: item.rule,
      match: item.match,
      snippet: (lex.rawLines[line - 1] || "").trim(),
      hint: item.hint
    });
  }

  scanColors(lex, emit);
  scanDimensionsAndTypography(lex, options, emit);
  scanAccessibility(lex, options, emit);

  findings.sort((a, b) => a.line - b.line || a.column - b.column || a.rule.localeCompare(b.rule));
  return { findings, exemptions };
}

function emptyModuleStats() {
  return {
    files: 0, errors: 0, warnings: 0, exempt: 0,
    color: 0, dimension: 0, dpBorder: 0, dpShape: 0, dpElevation: 0, dpLayout: 0, typography: 0, a11y: 0
  };
}

export function runCheck(rawOptions = {}) {
  const options = {
    root: path.resolve(rawOptions.root || DEFAULT_ROOT),
    allUi: Boolean(rawOptions.allUi),
    paths: rawOptions.paths || [],
    strictA11y: Boolean(rawOptions.strictA11y),
    dpMode: rawOptions.dpMode || "all",
    noExempt: Boolean(rawOptions.noExempt)
  };
  if (!fs.existsSync(options.root)) {
    throw new Error("Root directory does not exist: " + redactPathForOutput(options.root));
  }

  const files = resolveTargetFiles(options.root, options.paths, { allUi: options.allUi });
  const findings = [];
  const exemptions = [];
  const byModule = {};
  const byRule = {};
  const byCategory = { color: 0, dimension: 0, typography: 0, a11y: 0, exempt: 0 };

  for (const relFile of files) {
    const moduleName = extractModuleName(relFile);
    if (!byModule[moduleName]) byModule[moduleName] = emptyModuleStats();
    byModule[moduleName].files += 1;

    const source = fs.readFileSync(path.join(options.root, relFile), "utf8");
    const result = scanKotlinSource(relFile, source, options);

    for (const finding of result.findings) {
      findings.push(finding);
      byRule[finding.rule] = (byRule[finding.rule] || 0) + 1;
      byCategory[finding.category] = (byCategory[finding.category] || 0) + 1;

      const modStats = byModule[moduleName];
      if (finding.severity === "error") modStats.errors += 1;
      else modStats.warnings += 1;

      if (finding.category === "color") modStats.color += 1;
      else if (finding.category === "dimension") {
        modStats.dimension += 1;
        if (finding.rule === "hardcoded-dp-border") modStats.dpBorder += 1;
        else if (finding.rule === "hardcoded-dp-shape") modStats.dpShape += 1;
        else if (finding.rule === "hardcoded-dp-elevation") modStats.dpElevation += 1;
        else modStats.dpLayout += 1;
      } else if (finding.category === "typography") modStats.typography += 1;
      else if (finding.category === "a11y") modStats.a11y += 1;
    }

    for (const ex of result.exemptions) {
      exemptions.push(ex);
      byModule[moduleName].exempt += 1;
    }
  }

  findings.sort((a, b) => a.file.localeCompare(b.file) || a.line - b.line || a.column - b.column);
  const errors = findings.filter(f => f.severity === "error").length;
  const warnings = findings.filter(f => f.severity === "warning").length;

  return {
    ok: errors === 0,
    root: redactPathForOutput(options.root),
    options: {
      allUi: options.allUi,
      paths: options.paths,
      strictA11y: options.strictA11y,
      dpMode: options.dpMode,
      noExempt: options.noExempt
    },
    scannedFiles: files.length,
    summary: { errors, warnings, exempt: exemptions.length, byCategory, byRule, byModule },
    findings,
    exemptions
  };
}

function formatTextReport(report, options) {
  const lines = [];
  if (options.format === "text") {
    const limit = options.maxFindings > 0 ? options.maxFindings : report.findings.length;
    const shown = report.findings.slice(0, limit);
    for (const finding of shown) {
      const level = finding.severity === "error" ? "ERROR" : "WARN ";
      lines.push(
        "[" + level + "] " +
        finding.file + ":" + finding.line + ":" + finding.column + " " +
        finding.rule + " (" + finding.match + ") | " + finding.snippet
      );
    }
    if (report.findings.length > shown.length) {
      lines.push("... truncated " + (report.findings.length - shown.length) + " more findings (use --max-findings 0 or --format json for full list)");
    }
  }

  const modules = Object.keys(report.summary.byModule).sort();
  if (modules.length > 0) {
    lines.push("");
    lines.push("Module Summary:");
    lines.push("  module | files | errors | warnings | color | dp(total:border/shape/elev/layout) | sp | a11y | exempt");
    for (const mod of modules) {
      const s = report.summary.byModule[mod];
      lines.push(
        "  " + mod + " | " + s.files + " | " + s.errors + " | " + s.warnings + " | " + s.color +
        " | " + s.dimension + "(" + s.dpBorder + "/" + s.dpShape + "/" + s.dpElevation + "/" + s.dpLayout + ")" +
        " | " + s.typography + " | " + s.a11y + " | " + s.exempt
      );
    }
  }

  const status = report.ok ? "UI_TOKEN_CHECK_PASS" : "UI_TOKEN_CHECK_FAIL";
  const cat = report.summary.byCategory;
  lines.push("");
  lines.push(
    status +
    " files=" + report.scannedFiles +
    " errors=" + report.summary.errors +
    " warnings=" + report.summary.warnings +
    " exempt=" + report.summary.exempt +
    " color=" + cat.color +
    " dp=" + cat.dimension +
    " sp=" + cat.typography +
    " a11y=" + cat.a11y
  );
  return lines.join("\n");
}

function main() {
  const options = parseArgs(process.argv.slice(2));
  if (options.help) {
    usage();
    return;
  }
  const report = runCheck(options);
  if (options.format === "json") {
    console.log(JSON.stringify(report, null, 2));
  } else {
    console.log(formatTextReport(report, options));
  }
  process.exitCode = report.ok ? 0 : 1;
}

function isDirectCliInvocation() {
  if (!process.argv[1]) return false;
  try {
    return fs.realpathSync(process.argv[1]) === fs.realpathSync(fileURLToPath(import.meta.url));
  } catch {
    return false;
  }
}

if (isDirectCliInvocation()) {
  try {
    main();
  } catch (error) {
    const message = error && error.message ? error.message : String(error);
    console.error("UI_TOKEN_CHECK_ERROR " + redactPathForOutput(message));
    process.exitCode = 2;
  }
}
