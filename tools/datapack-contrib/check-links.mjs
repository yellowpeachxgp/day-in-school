#!/usr/bin/env node
import fs from "node:fs";
import path from "node:path";
import dns from "node:dns/promises";
import net from "node:net";
import { fileURLToPath } from "node:url";
import {
  collectSourceUrlRecords,
  describeError,
  discoverDatapackFiles,
  parsePrettyDatapackFile
} from "./lib/pack-utils.mjs";

const DEFAULT_TIMEOUT_MS = 12000;
const DEFAULT_CONCURRENCY = 4;
const DEFAULT_RETRIES = 2;
const MAX_REDIRECTS = 5;

function usage() {
  console.error("Usage: node tools/datapack-contrib/check-links.mjs [--data-root data] [--files-from file] [--timeout-ms 12000] [--concurrency 4] [--retries 2] [--json-output file] [data/<school>/sources/<pack>.json ...]");
}

function positiveInteger(value, name, min, max) {
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed < min || parsed > max) throw new Error(name + " must be an integer in [" + min + ", " + max + "]");
  return parsed;
}

function parseArgs(argv) {
  const out = {
    dataRoot: "data",
    filesFrom: null,
    timeoutMs: DEFAULT_TIMEOUT_MS,
    concurrency: DEFAULT_CONCURRENCY,
    retries: DEFAULT_RETRIES,
    jsonOutput: null,
    files: []
  };
  for (let index = 0; index < argv.length; index += 1) {
    const arg = argv[index];
    const next = () => {
      index += 1;
      if (!argv[index]) throw new Error(arg + " requires a value");
      return argv[index];
    };
    if (arg === "--data-root") out.dataRoot = next();
    else if (arg === "--files-from") out.filesFrom = next();
    else if (arg === "--timeout-ms") out.timeoutMs = positiveInteger(next(), arg, 1000, 60000);
    else if (arg === "--concurrency") out.concurrency = positiveInteger(next(), arg, 1, 12);
    else if (arg === "--retries") out.retries = positiveInteger(next(), arg, 0, 5);
    else if (arg === "--json-output") out.jsonOutput = next();
    else if (arg === "--help" || arg === "-h") { usage(); process.exit(0); }
    else if (arg.startsWith("--")) throw new Error("unknown argument: " + arg);
    else out.files.push(arg);
  }
  return out;
}

function parseIpv4(ip) {
  const parts = ip.split(".");
  if (parts.length !== 4 || parts.some((part) => !/^[0-9]{1,3}$/.test(part))) return null;
  const numbers = parts.map(Number);
  return numbers.every((part) => part <= 255) ? numbers : null;
}

function parseIpv6Piece(piece) {
  if (piece.includes(".")) {
    const ipv4 = parseIpv4(piece);
    if (!ipv4) return null;
    return [(ipv4[0] << 8) | ipv4[1], (ipv4[2] << 8) | ipv4[3]];
  }
  if (!/^[0-9A-Fa-f]{1,4}$/.test(piece)) return null;
  return [Number.parseInt(piece, 16)];
}

function parseIpv6Side(side) {
  if (side === "") return [];
  const groups = [];
  for (const piece of side.split(":")) {
    const parsed = parseIpv6Piece(piece);
    if (!parsed) return null;
    groups.push(...parsed);
  }
  return groups;
}

/** Expand an RFC 3986 IPv6 literal into eight 16-bit groups; input is already net.isIP validated by callers. */
function expandIpv6Groups(ip) {
  const input = ip.replace(/^\[|\]$/g, "").toLowerCase();
  if (!input || input.includes("%")) return null;
  const firstCompression = input.indexOf("::");
  if (firstCompression >= 0) {
    if (firstCompression !== input.lastIndexOf("::")) return null;
    const left = parseIpv6Side(input.slice(0, firstCompression));
    const right = parseIpv6Side(input.slice(firstCompression + 2));
    if (!left || !right || left.length + right.length > 7) return null;
    return [...left, ...Array(8 - left.length - right.length).fill(0), ...right];
  }
  const groups = parseIpv6Side(input);
  return groups && groups.length === 8 ? groups : null;
}

function ipv4At(groups, index) {
  return [
    (groups[index] >> 8) & 0xff,
    groups[index] & 0xff,
    (groups[index + 1] >> 8) & 0xff,
    groups[index + 1] & 0xff
  ];
}

function zeroGroups(groups, start, endExclusive) {
  for (let index = start; index < endExclusive; index += 1) {
    if (groups[index] !== 0) return false;
  }
  return true;
}

/** Return every IPv4 address embedded by the transition/translation forms understood by this validator. */
function embeddedIpv4Candidates(ip) {
  const groups = expandIpv6Groups(ip);
  if (!groups) return [];
  const candidates = [];
  const push = (parts) => {
    const key = parts.join(".");
    if (!candidates.some((candidate) => candidate.join(".") === key)) candidates.push(parts);
  };
  // Deprecated compatible /96 and mapped IPv4 transition forms both keep IPv4 in the final 32 bits.
  if (zeroGroups(groups, 0, 6)) push(ipv4At(groups, 6));
  if (zeroGroups(groups, 0, 5) && groups[5] === 0xffff) push(ipv4At(groups, 6));
  // IPv4-translated transition form writes the same final 32 bits after a zero group.
  if (zeroGroups(groups, 0, 4) && groups[4] === 0xffff && groups[5] === 0) push(ipv4At(groups, 6));
  // Well-known NAT64 /96 prefix.
  if (groups[0] === 0x0064 && groups[1] === 0xff9b && zeroGroups(groups, 2, 6)) push(ipv4At(groups, 6));
  // 6to4 embeds the IPv4 endpoint in bits 16..47.
  if (groups[0] === 0x2002) push(ipv4At(groups, 1));
  // ISATAP interface identifiers embed IPv4 after their marker group.
  if ((groups[4] === 0x0000 || groups[4] === 0x0200) && groups[5] === 0x5efe) push(ipv4At(groups, 6));
  // Teredo stores the client IPv4 in the final 32 bits inverted.
  if (groups[0] === 0x2001 && groups[1] === 0x0000) push(ipv4At(groups, 6).map((part) => part ^ 0xff));
  return candidates;
}

export function isPubliclyRoutableIp(ip) {
  const kind = net.isIP(ip);
  if (kind === 4) {
    const parts = parseIpv4(ip);
    if (!parts) return false;
    const [a, b] = parts;
    if (a === 0 || a === 10 || a === 127 || a >= 224) return false;
    if (a === 100 && b >= 64 && b <= 127) return false;
    if (a === 169 && b === 254) return false;
    if (a === 172 && b >= 16 && b <= 31) return false;
    if (a === 192 && b === 168) return false;
    if (a === 192 && b === 0) return false;
    if (a === 192 && b === 88) return false;
    if (a === 198 && (b === 18 || b === 19)) return false;
    // Documentation-only ranges must never be accepted as evidence sources.
    if (a === 192 && b === 0 && parts[2] === 2) return false;
    if (a === 198 && b === 51 && parts[2] === 100) return false;
    if (a === 203 && b === 0 && parts[2] === 113) return false;
    return true;
  }
  if (kind === 6) {
    const groups = expandIpv6Groups(ip);
    if (!groups) return false;
    if (groups.every((group) => group === 0)) return false;
    if (zeroGroups(groups, 0, 7) && groups[7] === 1) return false;
    if ((groups[0] & 0xfe00) === 0xfc00) return false;
    if ((groups[0] & 0xffc0) === 0xfe80) return false;
    if (groups[0] === 0x2001 && groups[1] === 0x0db8) return false;
    const embedded = embeddedIpv4Candidates(ip);
    if (embedded.length) {
      return embedded.every((parts) => isPubliclyRoutableIp(parts.join(".")));
    }
    return true;
  }
  return false;
}

function hostIsObviouslyLocal(host) {
  return host === "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".lan");
}

export async function assertPublicHttpsTarget(rawUrl) {
  let parsed;
  try {
    parsed = new URL(rawUrl);
  } catch {
    throw new Error("URL is not parseable");
  }
  if (parsed.protocol !== "https:") throw new Error("redirect target must remain HTTPS");
  const afterProtocol = rawUrl.slice(rawUrl.indexOf("://") + 3);
  let authorityEnd = afterProtocol.length;
  for (let index = 0; index < afterProtocol.length; index += 1) {
    if (afterProtocol[index] === "/" || afterProtocol[index] === "?" || afterProtocol[index] === "#") {
      authorityEnd = index;
      break;
    }
  }
  if (parsed.username || parsed.password || afterProtocol.slice(0, authorityEnd).includes("@")) throw new Error("URL userinfo is not allowed");
  const host = parsed.hostname.replace(/^\[|\]$/g, "").replace(/\.$/, "").toLowerCase();
  if (!host || hostIsObviouslyLocal(host)) throw new Error("local/internal hostnames are not allowed in link checks");
  const literalKind = net.isIP(host);
  if (literalKind) {
    if (!isPubliclyRoutableIp(host)) throw new Error("non-public IP literal is not allowed: " + host);
    return;
  }
  let addresses;
  try {
    addresses = await dns.lookup(host, { all: true, verbatim: true });
  } catch (error) {
    throw new Error("DNS resolution failed: " + error.message);
  }
  if (!addresses.length) throw new Error("DNS resolution returned no addresses");
  const blocked = addresses.filter((entry) => !isPubliclyRoutableIp(entry.address));
  if (blocked.length) {
    throw new Error("DNS resolves to a private/reserved address (" + blocked.map((entry) => entry.address).join(",") + "); public-source reachability cannot be trusted");
  }
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function fetchNoRedirect(rawUrl, timeoutMs) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  const started = Date.now();
  try {
    const response = await fetch(rawUrl, {
      method: "GET",
      redirect: "manual",
      signal: controller.signal,
      headers: {
        "user-agent": "day-in-school-datapack-link-check/1.0 (+https://github.com/yellowpeachxgp/day-in-school)",
        "accept": "text/html,application/xhtml+xml,application/xml,application/json;q=0.9,*/*;q=0.8"
      }
    });
    try {
      if (response.body) await response.body.cancel();
    } catch { /* response body cancellation is best-effort */ }
    return {
      ok: true,
      status: response.status,
      location: response.headers.get("location"),
      durationMs: Date.now() - started
    };
  } catch (error) {
    return {
      ok: false,
      error: error.name === "AbortError" ? "timeout after " + timeoutMs + "ms" : error.message,
      durationMs: Date.now() - started
    };
  } finally {
    clearTimeout(timer);
  }
}

async function fetchFollowingPublicRedirects(rawUrl, timeoutMs) {
  let current = rawUrl;
  for (let redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount += 1) {
    try {
      await assertPublicHttpsTarget(current);
    } catch (error) {
      return { ok: false, error: error.message, finalUrl: current, redirectCount, deterministic: true };
    }
    const response = await fetchNoRedirect(current, timeoutMs);
    if (!response.ok) return { ...response, finalUrl: current, redirectCount };
    const isRedirect = [301, 302, 303, 307, 308].includes(response.status);
    if (!isRedirect) return { ...response, finalUrl: current, redirectCount };
    if (!response.location) {
      return { ok: false, error: "redirect status " + response.status + " without Location", finalUrl: current, redirectCount, status: response.status };
    }
    try {
      current = new URL(response.location, current).toString();
    } catch {
      return { ok: false, error: "redirect Location is not parseable", finalUrl: current, redirectCount, status: response.status };
    }
  }
  return { ok: false, error: "too many redirects (>" + MAX_REDIRECTS + ")", finalUrl: rawUrl, redirectCount: MAX_REDIRECTS + 1 };
}

function retryable(result) {
  if (result?.deterministic) return false;
  if (!result.ok && !result.status) return true;
  return result.status === 408 || result.status === 425 || result.status === 429 || (result.status >= 500 && result.status <= 599);
}

async function checkOne(record, options) {
  let last = null;
  let attempts = 0;
  for (let attempt = 0; attempt <= options.retries; attempt += 1) {
    if (attempt) await sleep(400 * attempt);
    attempts += 1;
    last = await fetchFollowingPublicRedirects(record.url, options.timeoutMs);
    if (last.ok && last.status >= 200 && last.status <= 299) {
      return {
        url: record.url,
        ok: true,
        status: last.status,
        finalUrl: last.finalUrl,
        redirectCount: last.redirectCount,
        durationMs: last.durationMs,
        attempts: attempt + 1,
        locations: record.locations
      };
    }
    if (!retryable(last)) break;
  }
  const statusText = last?.status ? "HTTP " + last.status : (last?.error || "network failure");
  let detail = statusText;
  if (last?.status === 401 || last?.status === 403) detail += " (public sources must be readable without authentication or bot blocking)";
  if (last?.status === 404 || last?.status === 410) detail += " (source not found)";
  return {
    url: record.url,
    ok: false,
    status: last?.status ?? null,
    finalUrl: last?.finalUrl ?? record.url,
    redirectCount: last?.redirectCount ?? 0,
    durationMs: last?.durationMs ?? 0,
    attempts,
    error: detail,
    locations: record.locations
  };
}

function aggregateRecords(records) {
  const byUrl = new Map();
  for (const record of records) {
    const key = record.url;
    if (!byUrl.has(key)) byUrl.set(key, { url: key, locations: [] });
    byUrl.get(key).locations.push({ filePath: record.filePath, where: record.where, title: record.title, retrievedAt: record.retrievedAt });
  }
  return [...byUrl.values()].sort((a, b) => a.url.localeCompare(b.url));
}

async function runPool(items, concurrency, worker) {
  const results = new Array(items.length);
  let cursor = 0;
  async function lane() {
    for (;;) {
      const index = cursor;
      cursor += 1;
      if (index >= items.length) return;
      results[index] = await worker(items[index]);
    }
  }
  await Promise.all(Array.from({ length: Math.min(concurrency, items.length) }, lane));
  return results;
}

function isDirectRun() {
  try {
    return Boolean(process.argv[1]) && fs.realpathSync(process.argv[1]) === fs.realpathSync(fileURLToPath(import.meta.url));
  } catch {
    return false;
  }
}

if (isDirectRun()) {
let args;
try {
  args = parseArgs(process.argv.slice(2));
} catch (error) {
  console.error("[DATAPACK-LINKS FAIL] " + error.message);
  usage();
  process.exit(64);
}

if (args.filesFrom) {
  const extra = fs.readFileSync(args.filesFrom, "utf8").split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
  args.files.push(...extra);
}

let sourceFiles = args.files;
if (!sourceFiles.length) {
  sourceFiles = discoverDatapackFiles(args.dataRoot).map((group) => group.sourcePath).filter(Boolean);
}
sourceFiles = [...new Set(sourceFiles)].sort();

const records = [];
const parseErrors = [];
for (const file of sourceFiles) {
  try {
    const parsed = parsePrettyDatapackFile(file);
    records.push(...collectSourceUrlRecords(parsed.value, file));
  } catch (error) {
    parseErrors.push(file + ": " + describeError(error));
  }
}

if (parseErrors.length) {
  console.error("[DATAPACK-LINKS FAIL] unable to parse source files:");
  for (const error of parseErrors) console.error("  - " + error);
  process.exit(1);
}

const unique = aggregateRecords(records);
console.log("[DATAPACK-LINKS] files=" + sourceFiles.length + " uniqueSourceUrls=" + unique.length + " concurrency=" + args.concurrency + " timeoutMs=" + args.timeoutMs);
const results = await runPool(unique, args.concurrency, (record) => checkOne(record, args));
for (const result of results) {
  if (result.ok) {
    const redirect = result.finalUrl !== result.url ? " final=" + result.finalUrl : "";
    console.log("[DATAPACK-LINKS PASS] " + result.url + " status=" + result.status + " ms=" + result.durationMs + redirect);
  } else {
    console.error("[DATAPACK-LINKS FAIL] " + result.url + " " + result.error);
    for (const location of result.locations.slice(0, 5)) console.error("    at " + location.filePath + " " + location.where);
    if (result.locations.length > 5) console.error("    ... " + (result.locations.length - 5) + " more reference(s)");
  }
}

const failed = results.filter((result) => !result.ok);
if (args.jsonOutput) {
  fs.mkdirSync(path.dirname(args.jsonOutput), { recursive: true });
  fs.writeFileSync(args.jsonOutput, JSON.stringify({ generatedAt: new Date().toISOString(), total: results.length, failed: failed.length, results }, null, 2) + "\n");
}
if (failed.length) {
  console.error("[DATAPACK-LINKS FAIL] unreachable=" + failed.length + " total=" + results.length);
  process.exit(1);
}
console.log("[DATAPACK-LINKS PASS] reachable=" + results.length + " total=" + results.length);
}
