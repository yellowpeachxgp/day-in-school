#!/usr/bin/env node
import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import { execFileSync } from "node:child_process";
import { parseJsonStrict } from "./lib/strict-json.mjs";
import { collectSourceUrlRecords, datapackPolicyErrors, describeError } from "./lib/pack-utils.mjs";
import { canonicalizeRfc8785, parseExactCanonicalJson, strictDecodeUtf8 } from "./lib/vendor/rfc8785.mjs";
import { validateDisDatapack } from "./lib/vendor/schema.mjs";

const BT = String.fromCharCode(96);

function usage() {
  console.error("Usage: node tools/datapack-contrib/render-diff.mjs --base <rev> --head <rev> [--data-root data] [--output file] [--summary-output file] [--max-lines-per-item 80]");
}

function parseArgs(argv) {
  const out = { base: null, head: null, dataRoot: "data", output: null, summaryOutput: null, maxLinesPerItem: 80 };
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    const next = () => {
      i += 1;
      if (!argv[i]) throw new Error(arg + " requires a value");
      return argv[i];
    };
    if (arg === "--base") out.base = next();
    else if (arg === "--head") out.head = next();
    else if (arg === "--data-root") out.dataRoot = next();
    else if (arg === "--output") out.output = next();
    else if (arg === "--summary-output") out.summaryOutput = next();
    else if (arg === "--max-lines-per-item") {
      out.maxLinesPerItem = Number(next());
      if (!Number.isInteger(out.maxLinesPerItem) || out.maxLinesPerItem < 10 || out.maxLinesPerItem > 500) throw new Error("--max-lines-per-item must be in [10,500]");
    } else if (arg === "--help" || arg === "-h") {
      usage();
      process.exit(0);
    } else throw new Error("unknown argument: " + arg);
  }
  if (!out.base || !out.head) throw new Error("--base and --head are required");
  return out;
}

const REGEXP_SPECIALS = new Set([...'.*+?^$()[]{}|\\']);
function escapeRegExp(value) {
  return [...value].map((ch) => REGEXP_SPECIALS.has(ch) ? "\\" + ch : ch).join("");
}

function gitShow(revision, filePath) {
  try {
    execFileSync("git", ["cat-file", "-e", revision + ":" + filePath], { encoding: null, maxBuffer: 1024 * 1024 });
  } catch {
    return null;
  }
  // cat-file proved that the object exists. A failure after this point is repository
  // corruption or an execution error, so it must fail closed instead of looking like a deleted file.
  return execFileSync("git", ["show", revision + ":" + filePath], { encoding: null, maxBuffer: 24 * 1024 * 1024 });
}

function listChanges(base, head, dataRoot) {
  const output = execFileSync("git", ["diff", "--name-status", "--no-renames", "-z", base, head, "--", dataRoot], { encoding: "utf8", maxBuffer: 8 * 1024 * 1024 });
  const tokens = output.split("\0");
  if (tokens[tokens.length - 1] === "") tokens.pop();
  const changes = [];
  for (let i = 0; i < tokens.length; i += 2) {
    if (tokens[i] && tokens[i + 1]) changes.push({ status: tokens[i][0], filePath: tokens[i + 1] });
  }
  return changes;
}

function datapackPathParts(filePath, dataRoot) {
  const root = dataRoot.replace(/\/+$/g, "");
  const pattern = new RegExp("^" + escapeRegExp(root) + "/([^/]+)/(sources|packs)/([^/]+\\.json)$");
  const match = pattern.exec(filePath);
  return match ? { school: match[1], area: match[2], fileName: match[3], key: match[1] + "/" + match[3] } : null;
}

function groupChanges(changes, dataRoot) {
  const groups = new Map();
  for (const change of changes) {
    const parts = datapackPathParts(change.filePath, dataRoot);
    if (!parts) continue;
    if (!groups.has(parts.key)) {
      groups.set(parts.key, {
        key: parts.key,
        school: parts.school,
        fileName: parts.fileName,
        source: { path: dataRoot + "/" + parts.school + "/sources/" + parts.fileName, oldStatus: null, newStatus: null },
        artifact: { path: dataRoot + "/" + parts.school + "/packs/" + parts.fileName, oldStatus: null, newStatus: null }
      });
    }
    const target = parts.area === "sources" ? groups.get(parts.key).source : groups.get(parts.key).artifact;
    if (change.status === "A") target.newStatus = "A";
    else if (change.status === "D") target.oldStatus = "D";
    else {
      target.oldStatus = target.oldStatus ?? "M";
      target.newStatus = target.newStatus ?? "M";
    }
  }
  return [...groups.values()].sort((a, b) => a.key.localeCompare(b.key));
}

function parseBuffer(buffer, filePath, exactCanonical) {
  if (!buffer) return { exists: false, valid: false, errors: ["missing"] };
  try {
    const text = strictDecodeUtf8(buffer);
    const value = exactCanonical ? parseExactCanonicalJson(buffer).value : parseJsonStrict(text, filePath);
    const pack = validateDisDatapack(value);
    const canonicalText = canonicalizeRfc8785(value);
    const canonicalBytes = Buffer.from(canonicalText, "utf8");
    const errors = datapackPolicyErrors(value, filePath);
    if (exactCanonical && !canonicalBytes.equals(Buffer.from(buffer))) errors.push("artifact bytes are not exact RFC-8785 canonical bytes");
    return { exists: true, valid: errors.length === 0, value, pack, canonicalText, canonicalBytes, sha256: crypto.createHash("sha256").update(buffer).digest("hex"), errors };
  } catch (error) {
    return { exists: true, valid: false, errors: [describeError(error)], sha256: crypto.createHash("sha256").update(buffer).digest("hex") };
  }
}

function inlineCode(value) {
  const text = String(value);
  const runs = [...text.matchAll(new RegExp(BT + "+", "g"))].map((match) => match[0].length);
  const ticks = BT.repeat(Math.max(1, ...runs) + 1);
  const padded = text.startsWith(" ") || text.endsWith(" ") || text.startsWith(BT) || text.endsWith(BT) ? " " + text + " " : text;
  return ticks + padded + ticks;
}

function clip(text, max = 220) {
  const chars = [...String(text)];
  return chars.length <= max ? chars.join("") : chars.slice(0, max).join("") + "…";
}

function escapeHtmlText(text) {
  return String(text)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

const MARKDOWN_TEXT_SPECIALS = new Set([...'\\`*_{}[]()#+.!|']);
function escapeMarkdownText(text) {
  return [...String(text)].map((ch) => MARKDOWN_TEXT_SPECIALS.has(ch) ? "\\" + ch : ch).join("");
}

/** Single-line, bounded text safe for both Markdown headings and the HTML <summary> context. */
function sanitizeInlineText(value, max = 160) {
  const visible = String(value ?? "")
    .replace(/\r/g, "\\r")
    .replace(/\n/g, "⏎")
    .replace(/\t/g, "⇥")
    .replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/g, "�");
  return escapeMarkdownText(escapeHtmlText(clip(visible, max)));
}

function displayScalar(value) {
  if (value === undefined) return "∅";
  if (value === null) return "null";
  if (typeof value === "string") return inlineCode(clip(value.replace(/\r/g, "\\r").replace(/\n/g, "⏎")));
  if (typeof value === "number" || typeof value === "boolean") return inlineCode(String(value));
  return inlineCode(clip(canonicalizeRfc8785(value), 260));
}

function pushLine(state, line) {
  if (state.count < state.maxLines) state.lines.push(line);
  if (state.count === state.maxLines) state.lines.push("- …（本条目细节已按上限截断；完整 JSON 请查看原始 diff）");
  state.count += 1;
}

function stableKey(item, index) {
  if (item && typeof item === "object" && !Array.isArray(item)) {
    for (const key of ["id", "url", "name", "value", "kind"]) if (typeof item[key] === "string" && item[key]) return key + "=" + item[key];
    if (typeof item.index === "number") return "index=" + item.index;
  }
  return "#" + index;
}

function isObjectLike(value) {
  return value !== null && typeof value === "object";
}

function primitiveArrayDiff(pathExpression, before, after, state) {
  const keyOf = (value) => typeof value + ":" + JSON.stringify(value);
  const oldCounts = new Map();
  const newCounts = new Map();
  for (const value of before) oldCounts.set(keyOf(value), (oldCounts.get(keyOf(value)) ?? 0) + 1);
  for (const value of after) newCounts.set(keyOf(value), (newCounts.get(keyOf(value)) ?? 0) + 1);
  const added = [];
  const removed = [];
  for (const [key, count] of newCounts) {
    const old = oldCounts.get(key) ?? 0;
    for (let i = old; i < count; i += 1) added.push(JSON.parse(key.slice(key.indexOf(":") + 1)));
  }
  for (const [key, count] of oldCounts) {
    const now = newCounts.get(key) ?? 0;
    for (let i = now; i < count; i += 1) removed.push(JSON.parse(key.slice(key.indexOf(":") + 1)));
  }
  if (!added.length && !removed.length) {
    if (before.some((value, index) => !Object.is(value, after[index]))) pushLine(state, "- " + pathExpression + ": 数组顺序变化（元素集合不变）");
    return;
  }
  const render = (label, values) => {
    const shown = values.slice(0, 6).map(displayScalar).join(", ");
    pushLine(state, "- " + pathExpression + ": " + label + " " + values.length + " 项（" + shown + (values.length > 6 ? "，…" : "") + "）");
  };
  if (added.length) render("新增", added);
  if (removed.length) render("移除", removed);
}

function arrayDiff(pathExpression, before, after, state) {
  const primitive = (items) => items.every((item) => item === null || typeof item !== "object");
  if (primitive(before) && primitive(after)) {
    primitiveArrayDiff(pathExpression, before, after, state);
    return;
  }
  const beforeKeys = before.map(stableKey);
  const afterKeys = after.map(stableKey);
  const groupByKey = (items, keys) => {
    const out = new Map();
    items.forEach((item, index) => {
      const key = keys[index];
      if (!out.has(key)) out.set(key, []);
      out.get(key).push({ item, index });
    });
    return out;
  };
  const beforeMap = groupByKey(before, beforeKeys);
  const afterMap = groupByKey(after, afterKeys);
  for (const key of [...new Set([...beforeMap.keys(), ...afterMap.keys()])].sort()) {
    const oldEntries = beforeMap.get(key) ?? [];
    const newEntries = afterMap.get(key) ?? [];
    const childPath = pathExpression + "[" + sanitizeInlineText(key, 80) + "]";
    const shared = Math.min(oldEntries.length, newEntries.length);
    for (let index = 0; index < shared; index += 1) {
      const suffix = oldEntries.length > 1 || newEntries.length > 1 ? "#" + index : "";
      diffAny(childPath + suffix, oldEntries[index].item, newEntries[index].item, state, 0);
    }
    for (let index = shared; index < newEntries.length; index += 1) pushLine(state, "- " + childPath + ": 新增 " + displayScalar(newEntries[index].item));
    for (let index = shared; index < oldEntries.length; index += 1) pushLine(state, "- " + childPath + ": 移除 " + displayScalar(oldEntries[index].item));
  }
  const sameKeyCounts = beforeKeys.length === afterKeys.length && [...new Set(beforeKeys)].every((key) => beforeKeys.filter((candidate) => candidate === key).length === afterKeys.filter((candidate) => candidate === key).length);
  if (sameKeyCounts && beforeKeys.join("\0") !== afterKeys.join("\0")) pushLine(state, "- " + pathExpression + ": 数组顺序变化（对象键集合不变；对 steps/questions 等有序数组必须人工确认）");
  if (before.length !== after.length) pushLine(state, "- " + pathExpression + ": 数组长度 " + before.length + " → " + after.length);
}

function diffAny(pathExpression, before, after, state, depth = 0) {
  if (Object.is(before, after)) return;
  if (depth > 8) {
    pushLine(state, "- " + pathExpression + ": " + displayScalar(before) + " → " + displayScalar(after));
    return;
  }
  if (before === undefined && isObjectLike(after)) before = Array.isArray(after) ? [] : Object.create(null);
  if (after === undefined && isObjectLike(before)) after = Array.isArray(before) ? [] : Object.create(null);
  if (Array.isArray(before) || Array.isArray(after)) {
    if (!Array.isArray(before) || !Array.isArray(after)) pushLine(state, "- " + pathExpression + ": " + displayScalar(before) + " → " + displayScalar(after));
    else arrayDiff(pathExpression, before, after, state);
    return;
  }
  if (isObjectLike(before) && isObjectLike(after)) {
    for (const key of [...new Set([...Object.keys(before), ...Object.keys(after)])].sort()) {
      const safeKey = sanitizeInlineText(key, 80);
      diffAny(pathExpression ? pathExpression + "." + safeKey : safeKey, before[key], after[key], state, depth + 1);
    }
    return;
  }
  pushLine(state, "- " + pathExpression + ": " + displayScalar(before) + " → " + displayScalar(after));
}

function itemMap(value) {
  const out = new Map();
  const duplicates = [];
  for (const item of Array.isArray(value?.items) ? value.items : []) {
    if (!item || typeof item.id !== "string") continue;
    if (out.has(item.id)) duplicates.push(item.id);
    else out.set(item.id, item);
  }
  return { map: out, duplicates };
}

function itemLabel(item) {
  if (!item) return "∅";
  const type = item.category || item.facilityType || item.itemType || item.nodeKind || null;
  return sanitizeInlineText((item.id || "<no-id>") + " — " + (item.title || "<no-title>") + (type ? " — type=" + type : ""), 160);
}

function renderItemDiffLines(before, after, maxLines) {
  const state = { lines: [], count: 0, maxLines };
  diffAny("item", before, after, state);
  return state.lines;
}

function sourceUrlMap(value) {
  const out = new Map();
  for (const record of collectSourceUrlRecords(value, "diff")) {
    if (!out.has(record.url)) out.set(record.url, { url: record.url, title: record.title, retrievedAt: record.retrievedAt, count: 0 });
    const entry = out.get(record.url);
    entry.count += 1;
    if (!entry.title && record.title) entry.title = record.title;
    if (!entry.retrievedAt && record.retrievedAt) entry.retrievedAt = record.retrievedAt;
  }
  return out;
}

function renderSourceUrlDiff(beforeValue, afterValue) {
  const before = sourceUrlMap(beforeValue);
  const after = sourceUrlMap(afterValue);
  const lines = [];
  for (const url of [...after.keys()].filter((url) => !before.has(url)).sort()) lines.push("- 新增来源：<" + url + ">（引用 " + after.get(url).count + " 处）");
  for (const url of [...before.keys()].filter((url) => !after.has(url)).sort()) lines.push("- 移除来源：<" + url + ">（原引用 " + before.get(url).count + " 处）");
  for (const url of [...before.keys()].filter((url) => after.has(url)).sort()) {
    const oldEntry = before.get(url);
    const newEntry = after.get(url);
    const changes = [];
    if (oldEntry.title !== newEntry.title) changes.push("title " + displayScalar(oldEntry.title) + " → " + displayScalar(newEntry.title));
    if (oldEntry.retrievedAt !== newEntry.retrievedAt) changes.push("retrievedAt " + inlineCode(oldEntry.retrievedAt) + " → " + inlineCode(newEntry.retrievedAt));
    if (oldEntry.count !== newEntry.count) changes.push("引用数 " + oldEntry.count + " → " + newEntry.count);
    if (changes.length) lines.push("- 来源元数据变化：<" + url + ">；" + changes.join("；"));
  }
  return lines;
}

function consistencyOf(sourceAnalysis, artifactAnalysis) {
  if (!sourceAnalysis?.exists || !artifactAnalysis?.exists) return "缺失";
  if (!sourceAnalysis.valid || !artifactAnalysis.valid) return "无效";
  return sourceAnalysis.canonicalBytes.equals(artifactAnalysis.canonicalBytes) ? "一致" : "不一致";
}

function shortHash(analysis) {
  return analysis?.sha256 ? analysis.sha256.slice(0, 12) : "—";
}

function tableCell(value) {
  return String(value).replace(/\|/g, "\\|").replace(/\n/g, "<br>");
}

function statusWord(status) {
  return { A: "新增", D: "删除", M: "修改" }[status] || "未变";
}

function analyzeSide(revision, group) {
  return {
    source: parseBuffer(gitShow(revision, group.source.path), group.source.path, false),
    artifact: parseBuffer(gitShow(revision, group.artifact.path), group.artifact.path, true)
  };
}

function renderGroup(group, before, after, maxLinesPerItem) {
  const lines = [];
  const pack = after.source.pack ?? before.source.pack ?? {};
  const title = pack.packId ?? group.fileName.replace(/\.json$/, "");
  lines.push("## " + inlineCode(title) + "（" + inlineCode(group.key) + "）");
  lines.push("");
  lines.push("- 文件：source " + statusWord(group.source.newStatus ?? group.source.oldStatus) + "；canonical artifact " + statusWord(group.artifact.newStatus ?? group.artifact.oldStatus));
  lines.push("- kind/version：" + inlineCode(pack.kind ?? "<invalid>") + " / " + inlineCode((before.source.pack?.version ?? "—") + " → " + (after.source.pack?.version ?? "—")));
  lines.push("- exact canonical：" + consistencyOf(before.source, before.artifact) + " → " + consistencyOf(after.source, after.artifact) + "；artifact sha256 " + inlineCode(shortHash(before.artifact)) + " → " + inlineCode(shortHash(after.artifact)));
  lines.push("");
  for (const [sideName, side] of [["base", before], ["head", after]]) {
    for (const [areaName, analysis] of [["source", side.source], ["artifact", side.artifact]]) {
      if (analysis.exists && analysis.errors.length) {
        lines.push("### " + sideName + " " + areaName + " 校验问题");
        lines.push(...analysis.errors.slice(0, 12).map((error) => "- " + error));
        if (analysis.errors.length > 12) lines.push("- …（另有 " + (analysis.errors.length - 12) + " 项）");
        lines.push("");
      }
    }
  }
  const beforeComparable = before.source.value ?? (!before.source.exists ? { items: [] } : null);
  const afterComparable = after.source.value ?? (!after.source.exists ? { items: [] } : null);
  if (!beforeComparable || !afterComparable) {
    lines.push("本包任一端已存在的 source 无法解析；请结合原始 diff 人工核对。新增或删除包的缺失侧会按空 items 渲染，但损坏文件不会静默视为空。");
    lines.push("");
    return lines.join("\n");
  }
  lines.push("### 元数据变化");
  const metadataState = { lines: [], count: 0, maxLines: 120 };
  for (const key of ["format", "packId", "schoolId", "kind", "version", "sources", "verifiedAt", "reviewBy", "maintainers", "verificationLevel"]) diffAny(key, beforeComparable[key], afterComparable[key], metadataState);
  lines.push(...(metadataState.lines.length ? metadataState.lines : ["- 无元数据变化"]));
  lines.push("");
  lines.push("### 来源链接变化");
  const urlLines = renderSourceUrlDiff(beforeComparable, afterComparable);
  lines.push(...(urlLines.length ? urlLines : ["- 无来源 URL 增删或元数据变化"]));
  lines.push("");
  const beforeItems = itemMap(beforeComparable);
  const afterItems = itemMap(afterComparable);
  const added = [...afterItems.map.keys()].filter((id) => !beforeItems.map.has(id)).sort();
  const removed = [...beforeItems.map.keys()].filter((id) => !afterItems.map.has(id)).sort();
  const changed = [...afterItems.map.keys()].filter((id) => beforeItems.map.has(id) && canonicalizeRfc8785(beforeItems.map.get(id)) !== canonicalizeRfc8785(afterItems.map.get(id))).sort();
  lines.push("### 条目变化（新增 " + added.length + " / 移除 " + removed.length + " / 修改 " + changed.length + "）");
  if (beforeItems.duplicates.length || afterItems.duplicates.length) lines.push("- ⚠️ item id 重复：base " + inlineCode(beforeItems.duplicates.join(",") || "无") + "；head " + inlineCode(afterItems.duplicates.join(",") || "无"));
  if (!added.length && !removed.length && !changed.length) lines.push("- 无 item 语义变化");
  const section = (heading, ids, itemFor, beforeFor, afterFor, collapsible) => {
    if (!ids.length) return;
    lines.push("");
    lines.push("#### " + heading + "（" + ids.length + "）");
    for (const id of ids) {
      const body = renderItemDiffLines(beforeFor(id), afterFor(id), maxLinesPerItem);
      if (collapsible) {
        lines.push("<details><summary>" + itemLabel(itemFor(id)) + "</summary>");
        lines.push("");
        lines.push(...body);
        lines.push("");
        lines.push("</details>");
      } else {
        lines.push("##### " + itemLabel(itemFor(id)));
        lines.push(...body);
      }
    }
  };
  section("新增条目", added, (id) => afterItems.map.get(id), () => undefined, (id) => afterItems.map.get(id), true);
  section("移除条目", removed, (id) => beforeItems.map.get(id), (id) => beforeItems.map.get(id), () => undefined, true);
  section("修改条目", changed, (id) => afterItems.map.get(id), (id) => beforeItems.map.get(id), (id) => afterItems.map.get(id), false);
  lines.push("");
  return lines.join("\n");
}

function summaryRow(group, before, after) {
  const pack = after.source.pack ?? before.source.pack ?? {};
  const beforeCount = Array.isArray(before.source.value?.items) ? before.source.value.items.length : "—";
  const afterCount = Array.isArray(after.source.value?.items) ? after.source.value.items.length : "—";
  return "| " + tableCell(pack.packId ?? group.key) + " | " + tableCell(pack.kind ?? "无效") + " | " + tableCell((before.source.pack?.version ?? "—") + " → " + (after.source.pack?.version ?? "—")) + " | " + tableCell(beforeCount + " → " + afterCount) + " | " + tableCell(consistencyOf(before.source, before.artifact) + " → " + consistencyOf(after.source, after.artifact)) + " | " + tableCell(shortHash(before.artifact) + " → " + shortHash(after.artifact)) + " |";
}

function renderReport(base, head, dataRoot, maxLinesPerItem) {
  const allChanges = listChanges(base, head, dataRoot);
  const groups = groupChanges(allChanges, dataRoot);
  const rendered = [];
  const rows = [];
  for (const group of groups) {
    const before = analyzeSide(base, group);
    const after = analyzeSide(head, group);
    rows.push(summaryRow(group, before, after));
    rendered.push(renderGroup(group, before, after, maxLinesPerItem));
  }
  const lines = [];
  lines.push("# dis-datapack 贡献差异渲染");
  lines.push("");
  lines.push("> 本报告把 pretty source 与 canonical artifact 的 PR diff 转换为人工核对视图。它只帮助核对来源、字段和完整性；**自动渲染通过不代表事实已被校方或维护者核验**。");
  lines.push("");
  lines.push("- base：" + inlineCode(base));
  lines.push("- head：" + inlineCode(head));
  lines.push("- dataRoot：" + inlineCode(dataRoot));
  lines.push("- 变化的数据包：" + groups.length + "；原始数据文件变化：" + allChanges.length);
  lines.push("");
  if (!groups.length) {
    lines.push("本 diff 没有触及 " + inlineCode(dataRoot + "/<school>/{sources,packs}/*.json") + " 数据包文件。");
    return lines.join("\n") + "\n";
  }
  lines.push("## 总览");
  lines.push("");
  lines.push("| 包 | kind | 版本 | items | source↔canonical | artifact sha256（前 12 位） |");
  lines.push("|---|---|---|---|---|---|");
  lines.push(...rows);
  lines.push("");
  lines.push(...rendered);
  return lines.join("\n").replace(/\n{3,}/g, "\n\n") + "\n";
}

function truncateForSummary(markdown, maxChars = 60000) {
  if (markdown.length <= maxChars) return markdown;
  return markdown.slice(0, maxChars) + "\n\n> 摘要已截断；完整差异渲染请下载 CI artifact datapack-contribution-review。\n";
}

let args;
try {
  args = parseArgs(process.argv.slice(2));
} catch (error) {
  console.error("[DATAPACK-DIFF FAIL] " + error.message);
  usage();
  process.exit(64);
}

try {
  const markdown = renderReport(args.base, args.head, args.dataRoot, args.maxLinesPerItem);
  if (args.output) {
    fs.mkdirSync(path.dirname(args.output), { recursive: true });
    fs.writeFileSync(args.output, markdown);
  }
  if (args.summaryOutput) {
    fs.mkdirSync(path.dirname(args.summaryOutput), { recursive: true });
    fs.writeFileSync(args.summaryOutput, truncateForSummary(markdown));
  }
  if (!args.output && !args.summaryOutput) process.stdout.write(markdown);
  console.error("[DATAPACK-DIFF PASS] base=" + args.base + " head=" + args.head + " dataRoot=" + args.dataRoot);
} catch (error) {
  console.error("[DATAPACK-DIFF FAIL] " + describeError(error));
  process.exit(1);
}
