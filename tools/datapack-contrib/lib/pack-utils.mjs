import fs from "node:fs";
import path from "node:path";
import { parseJsonStrict } from "./strict-json.mjs";
import {
  canonicalizeRfc8785,
  parseExactCanonicalJson,
  strictDecodeUtf8
} from "./vendor/rfc8785.mjs";
import { validateDisDatapack } from "./vendor/schema.mjs";

export const DATAPACK_FILE_PATTERN = /^data\/[^/]+\/(sources|packs)\/[^/]+\.json$/;

export function posixPath(value) {
  return value.split(path.sep).join("/");
}

export function isDatapackSourcePath(value) {
  return /^data\/[^/]+\/sources\/[^/]+\.json$/.test(posixPath(value));
}

export function isDatapackPackPath(value) {
  return /^data\/[^/]+\/packs\/[^/]+\.json$/.test(posixPath(value));
}

function listJsonFiles(dir) {
  if (!fs.existsSync(dir)) return new Map();
  const out = new Map();
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (!entry.isFile() || entry.name.startsWith(".") || !entry.name.endsWith(".json")) continue;
    out.set(entry.name, path.join(dir, entry.name));
  }
  return out;
}

/** Discover data/<school>/{sources,packs}/<packId>.json pairs without scanning unrelated trees. */
export function discoverDatapackFiles(dataRoot = "data") {
  const root = path.resolve(dataRoot);
  if (!fs.existsSync(root)) return [];
  const groups = [];
  for (const schoolEntry of fs.readdirSync(root, { withFileTypes: true })) {
    if (!schoolEntry.isDirectory() || schoolEntry.name.startsWith(".")) continue;
    const schoolDir = path.join(root, schoolEntry.name);
    const sources = listJsonFiles(path.join(schoolDir, "sources"));
    const packs = listJsonFiles(path.join(schoolDir, "packs"));
    const names = new Set([...sources.keys(), ...packs.keys()]);
    for (const name of [...names].sort()) {
      groups.push({
        school: schoolEntry.name,
        fileName: name,
        sourcePath: sources.get(name) ?? null,
        packPath: packs.get(name) ?? null
      });
    }
  }
  return groups.sort((a, b) => (a.school + "/" + a.fileName).localeCompare(b.school + "/" + b.fileName));
}

export function readExactUtf8(filePath) {
  const bytes = fs.readFileSync(filePath);
  return { bytes, text: strictDecodeUtf8(bytes) };
}

export function describeError(error) {
  if (!error) return "unknown error";
  const detail = error.detail ? " detail=" + JSON.stringify(error.detail) : "";
  return (error.code ? error.code + ": " : "") + error.message + detail;
}

export function parsePrettyDatapackFile(filePath) {
  const { bytes, text } = readExactUtf8(filePath);
  const value = parseJsonStrict(text, filePath);
  const validated = validateDisDatapack(value);
  const canonicalText = canonicalizeRfc8785(value);
  return {
    filePath,
    bytes,
    text,
    value,
    pack: validated,
    canonicalText,
    canonicalBytes: Buffer.from(canonicalText, "utf8")
  };
}

export function parseCanonicalDatapackFile(filePath) {
  const bytes = fs.readFileSync(filePath);
  const parsed = parseExactCanonicalJson(bytes);
  const validated = validateDisDatapack(parsed.value);
  return {
    filePath,
    bytes,
    text: parsed.canonicalText,
    value: parsed.value,
    pack: validated,
    canonicalText: parsed.canonicalText,
    canonicalBytes: parsed.canonicalBytes
  };
}

function walkStrings(value, pathExpression, visit) {
  if (typeof value === "string") {
    visit(value, pathExpression);
    return;
  }
  if (Array.isArray(value)) {
    value.forEach((item, index) => walkStrings(item, pathExpression + "[" + index + "]", visit));
    return;
  }
  if (value !== null && typeof value === "object") {
    for (const key of Object.keys(value)) {
      walkStrings(key, pathExpression + ".<key>", visit);
      walkStrings(value[key], pathExpression + "." + key, visit);
    }
  }
}

export function findUnsafeControlCharacters(value) {
  const findings = [];
  walkStrings(value, "$", (text, where) => {
    for (const ch of text) {
      const code = ch.codePointAt(0);
      if ((code < 0x20 && ch !== "\n" && ch !== "\r" && ch !== "\t") || code === 0x7f) {
        findings.push(where + " contains U+" + code.toString(16).padStart(4, "0").toUpperCase());
        return;
      }
    }
  });
  return findings;
}

/** Locate HTTPS strings carrying any authority userinfo, including the empty-userinfo form https://@host/. */
export function findUserinfoUrls(value) {
  const findings = [];
  walkStrings(value, "$", (text, where) => {
    if (!text.startsWith("https://")) return;
    const rest = text.slice("https://".length);
    let authorityEnd = rest.length;
    for (let index = 0; index < rest.length; index += 1) {
      const ch = rest[index];
      if (ch === "/" || ch === "?" || ch === "#") {
        authorityEnd = index;
        break;
      }
    }
    if (rest.slice(0, authorityEnd).includes("@")) findings.push(where);
  });
  return findings;
}

/** Contribution-policy checks that are intentionally stricter than the wire schema. */
export function datapackPolicyErrors(value, label) {
  const errors = [];
  const push = (message) => errors.push(label + ": " + message);
  if (!value || typeof value !== "object") return [label +": datapack root must be an object"];
  if (typeof value.packId === "string" && typeof value.schoolId === "string") {
    const first = value.packId.split(".", 1)[0];
    if (first !== value.schoolId) push("packId first dot-separated segment must equal schoolId");
  }
  if (typeof value.verifiedAt === "string" && typeof value.reviewBy === "string" && value.reviewBy < value.verifiedAt) {
    push("root reviewBy must not be earlier than verifiedAt");
  }
  const ids = new Map();
  const items = Array.isArray(value.items) ? value.items : [];
  items.forEach((item, index) => {
    const where = "items[" + index + "]" + (item && typeof item.id === "string" ? " (" + item.id + ")" : "");
    if (item && typeof item.id === "string") {
      if (ids.has(item.id)) push("duplicate item id " + item.id + " at items[" + ids.get(item.id) + "] and items[" + index + "]");
      else ids.set(item.id, index);
    }
    const provenance = item && typeof item === "object" ? item.provenance : undefined;
    if (!provenance || typeof provenance !== "object") {
      push(where + " must carry complete item-level provenance");
      return;
    }
    for (const key of ["sources", "verifiedAt", "reviewBy", "verificationLevel"]) {
      if (!Object.prototype.hasOwnProperty.call(provenance, key)) {
        push(where + ".provenance." + key + " is required by the data contribution policy");
      }
    }
    if (typeof provenance.verifiedAt === "string" && typeof provenance.reviewBy === "string" && provenance.reviewBy < provenance.verifiedAt) {
      push(where + ".provenance.reviewBy must not be earlier than verifiedAt");
    }
  });
  for (const finding of findUserinfoUrls(value)) push("userinfo URL is not allowed in public contribution data: " + finding);
  for (const finding of findUnsafeControlCharacters(value)) push("unsafe control character: " + finding);
  return errors;
}

export function countItems(value) {
  return value && Array.isArray(value.items) ? value.items.length : 0;
}

export function collectSourceUrlRecords(value, filePath = "<memory>") {
  const records = [];
  const add = (source, where) => {
    if (source && typeof source.url === "string") {
      records.push({ url: source.url, title: source.title ?? "", retrievedAt: source.retrievedAt ?? "", filePath, where });
    }
  };
  (Array.isArray(value?.sources) ? value.sources : []).forEach((source, index) => add(source, "sources[" + index + "]"));
  (Array.isArray(value?.items) ? value.items : []).forEach((item, itemIndex) => {
    const itemId = item && typeof item.id === "string" ? item.id : "items[" + itemIndex + "]";
    const sources = item?.provenance && Array.isArray(item.provenance.sources) ? item.provenance.sources : [];
    sources.forEach((source, sourceIndex) => add(source, "items[" + itemIndex + "](" + itemId + ").provenance.sources[" + sourceIndex + "]"));
  });
  return records;
}
