#!/usr/bin/env node
import fs from "node:fs";
import path from "node:path";
import {
  datapackPolicyErrors,
  describeError,
  discoverDatapackFiles,
  parsePrettyDatapackFile
} from "./lib/pack-utils.mjs";

function usage() {
  console.error("Usage: node tools/datapack-contrib/build.mjs [--data-root data] [--check] [data/<school>/sources/<pack>.json ...]");
}

function parseArgs(argv) {
  const out = { dataRoot: "data", check: false, files: [] };
  for (let index = 0; index < argv.length; index += 1) {
    const arg = argv[index];
    if (arg === "--data-root") {
      index += 1;
      if (!argv[index]) throw new Error("--data-root requires a value");
      out.dataRoot = argv[index];
    } else if (arg === "--check") {
      out.check = true;
    } else if (arg === "--help" || arg === "-h") {
      usage();
      process.exit(0);
    } else if (arg.startsWith("--")) {
      throw new Error("unknown argument: " + arg);
    } else {
      out.files.push(arg);
    }
  }
  return out;
}

function atomicWriteBytes(filePath, bytes) {
  fs.mkdirSync(path.dirname(filePath), { recursive: true });
  const tmp = filePath + ".tmp-" + process.pid + "-" + Date.now();
  try {
    fs.writeFileSync(tmp, bytes, { flag: "wx" });
    fs.renameSync(tmp, filePath);
  } finally {
    try { if (fs.existsSync(tmp)) fs.unlinkSync(tmp); } catch { /* best-effort cleanup */ }
  }
}

let args;
try {
  args = parseArgs(process.argv.slice(2));
} catch (error) {
  console.error("[DATAPACK-CONTRIB BUILD FAIL] " + error.message);
  usage();
  process.exit(64);
}

const wanted = new Set(args.files.map((file) => path.resolve(file)));
const groups = discoverDatapackFiles(args.dataRoot).filter((group) => {
  if (!wanted.size) return Boolean(group.sourcePath);
  return group.sourcePath && wanted.has(path.resolve(group.sourcePath));
});

if (wanted.size) {
  const discovered = new Set(groups.map((group) => path.resolve(group.sourcePath)));
  for (const file of wanted) {
    if (!discovered.has(file)) {
      console.error("[DATAPACK-CONTRIB BUILD FAIL] source file is not under " + args.dataRoot + " or does not exist: " + file);
      process.exit(64);
    }
  }
}

const errors = [];
const planned = [];
for (const group of groups) {
  if (!group.sourcePath) continue;
  try {
    const parsed = parsePrettyDatapackFile(group.sourcePath);
    const policyErrors = datapackPolicyErrors(parsed.value, group.sourcePath);
    if (policyErrors.length) {
      errors.push(...policyErrors);
      continue;
    }
    const packPath = path.join(path.resolve(args.dataRoot), group.school, "packs", parsed.pack.packId + ".json");
    if (group.fileName !== parsed.pack.packId + ".json") {
      errors.push(group.sourcePath + ": file name must be <packId>.json; expected '" + parsed.pack.packId + ".json'");
      continue;
    }
    if (group.school !== parsed.pack.schoolId) {
      errors.push(group.sourcePath +": school directory must equal pack schoolId");
      continue;
    }
    planned.push({ group, parsed, packPath });
  } catch (error) {
    errors.push(group.sourcePath + ": " + describeError(error));
  }
}

if (errors.length) {
  console.error("[DATAPACK-CONTRIB BUILD FAIL] validation errors=" + errors.length + "; no artifact was written");
  for (const error of errors) console.error("  - " + error);
  process.exit(1);
}

let changed = 0;
let unchanged = 0;
for (const plan of planned) {
  const existing = fs.existsSync(plan.packPath) ? fs.readFileSync(plan.packPath) : null;
  if (existing && existing.equals(plan.parsed.canonicalBytes)) {
    unchanged += 1;
    console.log("[DATAPACK-CONTRIB BUILD] unchanged " + path.relative(process.cwd(), plan.packPath));
    continue;
  }
  changed += 1;
  if (args.check) {
    console.log("[DATAPACK-CONTRIB BUILD] stale " + path.relative(process.cwd(), plan.packPath));
  } else {
    atomicWriteBytes(plan.packPath, plan.parsed.canonicalBytes);
    console.log("[DATAPACK-CONTRIB BUILD] wrote " + path.relative(process.cwd(), plan.packPath) + " bytes=" + plan.parsed.canonicalBytes.length);
  }
}

if (args.check && changed) {
  console.error("[DATAPACK-CONTRIB BUILD FAIL] stale canonical artifacts=" + changed);
  process.exit(1);
}
console.log("[DATAPACK-CONTRIB BUILD PASS] packs=" + planned.length + " changed=" + changed + " unchanged=" + unchanged + (args.check ? " checkOnly=true" : ""));
