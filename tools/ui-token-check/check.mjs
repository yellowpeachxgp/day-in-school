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

const DP_LITERAL_RE = /(?<![A-Za-z0-9_.])(?:(\(\s*-\s*)(\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?)[fFdD]?\s*\)|(\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?)[fFdD]?)\.dp(?![A-Za-z0-9_])/g;
const SP_LITERAL_RE = /(?<![A-Za-z0-9_.])(?:(\(\s*-\s*)(\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?)[fFdD]?\s*\)|(\d+(?:_\d+)*(?:\.\d+(?:_\d+)*)?)[fFdD]?)\.sp(?![A-Za-z0-9_])/g;

const EXEMPT_COMMENT_RE = /\/\/\s*(token-exempt|a11y-exempt)\s*:(.*)$/i;
const DECORATIVE_COMMENT_RE = /\/\/\s*(?:decorative\b|装饰(?:性|图标)?)/i;

function usage() {
  console.log([
    "Usage: node tools/ui-token-check/check.mjs [options]",
    "",
    "Static checker for Compose UI design tokens (color/dp/sp) and accessibility guardrails",
    "in feature/*/ui/**/*.kt (zero external dependencies, Node.js 22+).",
    "",
    "Options:",
    "  --root <dir>                 Repository root directory (default: repo root)",
    "  --paths <p1,p2,...>          Comma-separated or repeatable paths or feature names",
    "                               (e.g. --paths today,timetable or --paths feature/today)",
    "  --format <text|json|summary> Output format (default: text)",
    "  --strict-a11y                Treat accessibility warnings as errors (exit 1)",
    "  --dp-mode <all|layout-only>  Check all non-zero .dp literals (default: all)",
    "                               or only layout/shape/border/elevation API contexts",
    "  --no-exempt                  Ignore // token-exempt: and // a11y-exempt: annotations",
    "  --max-findings <n>           Limit finding lines in text mode (0 = unlimited)",
    "  -h, --help                   Show this help message",
    "",
    "Exit codes:",
    "  0  No errors (warnings allowed unless --strict-a11y is passed)",
    "  1  One or more errors found",
    "  2  Invalid CLI arguments, missing paths, or runtime error"
  ].join("\n"));
}

export function parseArgs(argv) {
  const options = {
    root: DEFAULT_ROOT,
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
  for (const campusRoot of candidates) {
    if (value === campusRoot) return "<campus-root>";
    if (value.startsWith(campusRoot + "/")) return "<campus-root>" + value.slice(campusRoot.length);
  }
  return value;
}

export function isDefaultFeatureUiFile(relPosixPath) {
  if (!relPosixPath.endsWith(".kt")) return false;
  if (!/^feature\/[^/]+\/(?:.+\/)?ui\/.+\.kt$/.test(relPosixPath)) return false;
  if (/\/src\/(?:test|androidTest|testFixtures)\//.test(relPosixPath)) return false;
  return true;
}

export function extractModuleName(relPosixPath) {
  const match = relPosixPath.match(/^feature\/([^/]+)\//);
  if (match) return "feature/" + match[1];
  const top = relPosixPath.split("/")[0];
  return top || "(root)";
}

function walkKotlinFiles(root, relativeDir, predicate, out) {
  const absoluteDir = relativeDir ? path.join(root, relativeDir) : root;
  let entries;
  try {
    entries = fs.readdirSync(absoluteDir, { withFileTypes: true });
  } catch {
    return;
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

export function resolveTargetFiles(root, requestedPaths) {
  const resolved = new Set();
  if (!requestedPaths || requestedPaths.length === 0) {
    const featureDir = path.join(root, "feature");
    if (fs.existsSync(featureDir)) {
      walkKotlinFiles(root, "feature", isDefaultFeatureUiFile, resolved);
    }
    return [...resolved].sort();
  }

  for (const rawInput of requestedPaths) {
    const cleaned = rawInput.replace(/\/+$/, "");
    let candidateAbs = path.resolve(root, cleaned);
    if (!fs.existsSync(candidateAbs) && !cleaned.includes("/")) {
      const featureShortcut = path.resolve(root, "feature", cleaned);
      if (fs.existsSync(featureShortcut)) candidateAbs = featureShortcut;
    }
    if (!fs.existsSync(candidateAbs)) {
      throw new Error("Path does not exist: " + rawInput);
    }
    const rel = toPosixPath(path.relative(root, candidateAbs));
    if (rel.startsWith("..") || path.isAbsolute(rel)) {
      throw new Error("Path escapes repository root: " + rawInput);
    }
    const stat = fs.statSync(candidateAbs);
    if (stat.isFile()) {
      if (!rel.endsWith(".kt")) {
        throw new Error("Explicit file path is not a Kotlin (.kt) file: " + rawInput);
      }
      resolved.add(rel);
    } else if (stat.isDirectory()) {
      const alreadyInsideUi = /(?:^|\/)ui(?:$|\/)/.test(rel);
      const predicate = alreadyInsideUi
        ? fileRel => !/\/src\/(?:test|androidTest|testFixtures)\//.test(fileRel)
        : fileRel => isDefaultFeatureUiFile(fileRel);
      walkKotlinFiles(root, rel, predicate, resolved);
    }
  }
  return [...resolved].sort();
}

function checkExemption(lex, line, category) {
  const candidates = [line];
  if (line > 1 && lex.commentOnlyLines.has(line - 1)) {
    candidates.push(line - 1);
  }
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
      return { exempt: false, invalid: true, line: candidateLine, tag };
    }
    return { exempt: true, invalid: false, line: candidateLine, tag, reason };
  }
  return { exempt: false, invalid: false };
}

function hasDecorativeComment(lex, line) {
  const current = lex.lineComments.get(line);
  if (current && DECORATIVE_COMMENT_RE.test(current)) return true;
  if (line > 1 && lex.commentOnlyLines.has(line - 1)) {
    const prev = lex.lineComments.get(line - 1);
    if (prev && DECORATIVE_COMMENT_RE.test(prev)) return true;
  }
  return false;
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
  const { code } = lex;

  for (const match of code.matchAll(DP_LITERAL_RE)) {
    const numStr = (match[2] || match[3] || "").replace(/_/g, "");
    const value = Number.parseFloat(numStr);
    if (!Number.isFinite(value) || value === 0) continue;
    const classification = classifyDpContext(code, match.index);
    if (options.dpMode === "layout-only" && !classification.inKnownLayoutContext) continue;
    emit({
      offset: match.index,
      severity: "error",
      category: "dimension",
      rule: classification.rule,
      match: match[0],
      hint: classification.hint
    });
  }

  for (const match of code.matchAll(SP_LITERAL_RE)) {
    const numStr = (match[2] || match[3] || "").replace(/_/g, "");
    const value = Number.parseFloat(numStr);
    if (!Number.isFinite(value)) continue;
    emit({
      offset: match.index,
      severity: "error",
      category: "typography",
      rule: "hardcoded-sp",
      match: match[0],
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

function isFunctionBodyBlock(code, blockOpen) {
  const lookback = code.slice(Math.max(0, blockOpen - 200), blockOpen);
  return /\bfun\s+[A-Za-z_][A-Za-z0-9_<>,\s?.]*\([^)]*\)\s*(?::\s*[^{=]+)?\s*$/.test(lookback);
}

function hasTextSiblingInBlock(blockContent, excludeStart, excludeEnd) {
  const siblings = blockContent.slice(0, excludeStart) + "\n" + blockContent.slice(excludeEnd);
  return /(?<![A-Za-z0-9_])(?:Text|BasicText|SelectionContainer|XPeachText|XPeachBadge|XPeachTag|XPeachSectionTitle)\s*\(/.test(siblings);
}

function findSmallTouchTargetDp(modifierChain) {
  if (/\.minimumInteractiveComponentSize\s*\(/.test(modifierChain)) return null;
  for (const guard of modifierChain.matchAll(/\.(?:defaultMinSize|sizeIn)\s*\(([^)]*)\)/g)) {
    const nums = [...guard[1].matchAll(DP_LITERAL_RE)]
      .map(m => Number.parseFloat((m[2] || m[3] || "").replace(/_/g, "")))
      .filter(Number.isFinite);
    if (nums.length > 0 && nums.every(n => n >= MIN_TOUCH_TARGET_DP)) return null;
  }
  for (const m of modifierChain.matchAll(/\.(size|width|height|requiredSize|requiredWidth|requiredHeight)\s*\(/g)) {
    const openParen = m.index + m[0].length - 1;
    const closeParen = findMatchingDelimiter(modifierChain, openParen, "(", ")");
    if (closeParen < 0) continue;
    for (const dpMatch of modifierChain.slice(openParen + 1, closeParen).matchAll(DP_LITERAL_RE)) {
      const value = Number.parseFloat((dpMatch[2] || dpMatch[3] || "").replace(/_/g, ""));
      if (Number.isFinite(value) && value > 0 && value < MIN_TOUCH_TARGET_DP) {
        return { modifier: m[1], dpText: dpMatch[0], value };
      }
    }
  }
  return null;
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
    const reportLine = offsetToLineCol(lex.lineStarts, reportOffset).line;
    if (hasDecorativeComment(lex, callLine) || hasDecorativeComment(lex, reportLine)) continue;

    const selfInteractive = /\.(?:clickable|combinedClickable|toggleable|selectable)\b/.test(argText);
    const selfSemantics = hasSemanticsDescription(argText);
    if (selfInteractive && !selfSemantics) {
      emit({
        offset: reportOffset,
        severity,
        category: "a11y",
        rule: "a11y-missing-content-description",
        match: match[1] + "(..., contentDescription = null)",
        hint: "可交互的 " + match[1] + " 缺少 contentDescription，TalkBack 无法播报操作含义"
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
          severity,
          category: "a11y",
          rule: "a11y-missing-content-description",
          match: owner.callName + " -> " + match[1] + "(contentDescription = null)",
          hint: owner.callName + " 内的 " + match[1] + " 缺少 contentDescription，请补充无障碍操作文案"
        });
      }
      continue;
    }

    if (hasTextSibling) continue;
    if (owner.callArgs && hasSemanticsDescription(owner.callArgs)) continue;
    if (owner.callName && LABELED_OR_DECORATIVE_CONTAINERS.has(owner.callName)) continue;
    if (owner.paramName && DECORATIVE_SLOT_PARAMS.has(owner.paramName)) continue;

    const parentBlock = findEnclosingBlock(code, block.open);
    if (parentBlock && !isFunctionBodyBlock(code, parentBlock.open)) {
      const parentOwner = findBlockOwnerCall(code, parentBlock.open);
      const parentBody = code.slice(parentBlock.open + 1, parentBlock.close);
      if (parentOwner.callName && LOCAL_LAYOUT_CONTAINERS.has(parentOwner.callName)) {
        if (hasTextSiblingInBlock(parentBody, block.open - (parentBlock.open + 1), block.close + 1 - (parentBlock.open + 1))) continue;
      }
      if (parentOwner.callArgs && hasSemanticsDescription(parentOwner.callArgs)) continue;
      if (parentOwner.callName && LABELED_OR_DECORATIVE_CONTAINERS.has(parentOwner.callName)) continue;
      if (parentOwner.paramName && DECORATIVE_SLOT_PARAMS.has(parentOwner.paramName)) continue;
    }

    emit({
      offset: reportOffset,
      severity,
      category: "a11y",
      rule: "a11y-missing-content-description",
      match: match[1] + "(contentDescription = null)",
      hint: "独立 " + match[1] + " 未提供 contentDescription 且无同级文字/语义合并容器；若确为装饰元素请标注 // decorative 或 // a11y-exempt: <原因>"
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

  // 3. IconButton / XPeachIconButton checks (small touch target or null contentDescription)
  const iconBtnRe = /(?<![A-Za-z0-9_.])(IconButton|FilledIconButton|OutlinedIconButton|FilledTonalIconButton|IconToggleButton|XPeachIconButton)\s*\(/g;
  for (const match of code.matchAll(iconBtnRe)) {
    const callStart = match.index;
    if (/\bfun\s+$/.test(code.slice(Math.max(0, callStart - 16), callStart))) continue;
    const openParen = match.index + match[0].length - 1;
    const closeParen = findMatchingDelimiter(code, openParen, "(", ")");
    if (closeParen < 0) continue;
    const argText = code.slice(openParen + 1, closeParen);

    if (match[1] === "XPeachIconButton" && /\bcontentDescription\s*=\s*null(?![A-Za-z0-9_])/.test(argText)) {
      const cdMatch = argText.match(/\bcontentDescription\s*=\s*null(?![A-Za-z0-9_])/);
      const reportOffset = cdMatch ? openParen + 1 + cdMatch.index : callStart;
      const reportLine = offsetToLineCol(lex.lineStarts, reportOffset).line;
      if (!hasDecorativeComment(lex, reportLine) && !hasSemanticsDescription(argText)) {
        emit({
          offset: reportOffset,
          severity,
          category: "a11y",
          rule: "a11y-missing-content-description",
          match: "XPeachIconButton(contentDescription = null)",
          hint: "XPeachIconButton 缺少 contentDescription，TalkBack 无法播报按钮操作语义"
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
      const exemption = checkExemption(lex, line, item.category);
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
    paths: rawOptions.paths || [],
    strictA11y: Boolean(rawOptions.strictA11y),
    dpMode: rawOptions.dpMode || "all",
    noExempt: Boolean(rawOptions.noExempt)
  };
  if (!fs.existsSync(options.root)) {
    throw new Error("Root directory does not exist: " + redactPathForOutput(options.root));
  }

  const files = resolveTargetFiles(options.root, options.paths);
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

if (process.argv[1] && fs.realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    main();
  } catch (error) {
    console.error("UI_TOKEN_CHECK_ERROR " + (error && error.message ? error.message : String(error)));
    process.exitCode = 2;
  }
}
