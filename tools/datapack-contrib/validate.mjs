#!/usr/bin/env node
import path from "node:path";
import {
  countItems,
  datapackPolicyErrors,
  describeError,
  discoverDatapackFiles,
  parseCanonicalDatapackFile,
  parsePrettyDatapackFile
} from "./lib/pack-utils.mjs";

function usage() {
  console.error("Usage: node tools/datapack-contrib/validate.mjs [--data-root data]");
}

function parseArgs(argv) {
  const out = { dataRoot: "data" };
  for (let index = 0; index < argv.length; index += 1) {
    const arg = argv[index];
    if (arg === "--data-root") {
      index += 1;
      if (!argv[index]) throw new Error("--data-root requires a value");
      out.dataRoot = argv[index];
    } else if (arg === "--help" || arg === "-h") {
      usage();
      process.exit(0);
    } else {
      throw new Error("unknown argument: " + arg);
    }
  }
  return out;
}

let args;
try {
  args = parseArgs(process.argv.slice(2));
} catch (error) {
  console.error("[DATAPACK-CONTRIB FAIL] " + error.message);
  usage();
  process.exit(64);
}

const groups = discoverDatapackFiles(args.dataRoot);
const errors = [];
let validPairs = 0;
let itemCount = 0;
let sourceUrlCount = 0;

function pushFileError(file, error) {
  errors.push(file + ": " + describeError(error));
}

for (const group of groups) {
  const label = group.school + "/" + group.fileName;
  if (!group.sourcePath) {
    errors.push(label + ": canonical artifact exists without the editable pretty source");
    continue;
  }
  if (!group.packPath) {
    errors.push(label + ": pretty source exists without the generated canonical artifact");
    continue;
  }

  let source = null;
  let artifact = null;
  try {
    source = parsePrettyDatapackFile(group.sourcePath);
  } catch (error) {
    pushFileError(group.sourcePath, error);
  }
  try {
    artifact = parseCanonicalDatapackFile(group.packPath);
  } catch (error) {
    pushFileError(group.packPath, error);
  }
  if (!source || !artifact) continue;

  for (const policyError of datapackPolicyErrors(source.value, group.sourcePath)) errors.push(policyError);

  const pack = source.pack;
  if (group.school !== pack.schoolId) {
    errors.push(group.sourcePath + ": school directory '" + group.school + "' must equal pack schoolId '" + pack.schoolId + "'");
  }
  if (group.fileName !== pack.packId + ".json") {
    errors.push(group.sourcePath +": file name must be <packId>.json; expected '" + pack.packId + ".json' but found '" + group.fileName + "'");
  }
  if (!source.canonicalBytes.equals(artifact.canonicalBytes)) {
    errors.push(label + ": canonical artifact is stale or does not equal RFC8785(parse(pretty source)); regenerate it with build.mjs");
  }

  validPairs += 1;
  itemCount += countItems(source.value);
  sourceUrlCount += Array.isArray(source.value.sources) ? source.value.sources.length : 0;
}

if (errors.length) {
  console.error("[DATAPACK-CONTRIB FAIL] validation errors=" + errors.length);
  for (const error of errors) console.error("  - " + error);
  process.exit(1);
}

console.log(
  "[DATAPACK-CONTRIB PASS] dataRoot=" + path.posix.normalize(args.dataRoot) +
    " packs=" + validPairs +
    " items=" + itemCount +
    " rootSourceUrls=" + sourceUrlCount +
    " exactCanonical=true itemProvenance=complete"
);
