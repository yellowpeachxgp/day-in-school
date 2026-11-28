#!/usr/bin/env node
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { execFileSync, spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import crypto from "node:crypto";
import { parseJsonStrict } from "./lib/strict-json.mjs";
import { canonicalizeRfc8785 } from "./lib/vendor/rfc8785.mjs";
import { isPubliclyRoutableIp } from "./check-links.mjs";

const toolRoot = path.dirname(fileURLToPath(import.meta.url));
const fixtureRoot = path.join(toolRoot, "fixtures", "external-contribution");

function runNode(script, args, cwd, expectZero = true) {
  const result = spawnSync(process.execPath, [script, ...args], { cwd, encoding: "utf8", maxBuffer: 8 * 1024 * 1024 });
  if (expectZero && result.status !== 0) {
    throw new Error(script + " failed\nstdout:\n" + result.stdout + "\nstderr:\n" + result.stderr);
  }
  return result;
}

function git(cwd, args) {
  return execFileSync("git", args, { cwd, encoding: "utf8", maxBuffer: 4 * 1024 * 1024 }).trim();
}

assert.throws(() => parseJsonStrict('{"a":1,"a":2}', "duplicate-fixture"), /duplicate object key/);
assert.throws(() => parseJsonStrict('{"a":1}' + "\\" + "n", "trailing-fixture"), /trailing characters/);
assert.equal(canonicalizeRfc8785({ b: 1, a: [true, null, "x"] }), '{"a":[true,null,"x"],"b":1}');
assert.equal(isPubliclyRoutableIp(["10", "0", "0", "8"].join(".")), false);
assert.equal(isPubliclyRoutableIp(["192", "168", "1", "1"].join(".")), false);
assert.equal(isPubliclyRoutableIp(["8", "8", "8", "8"].join(".")), true);
for (const line of fs.readFileSync(path.join(toolRoot, "lib", "vendor", "SHA256SUMS.txt"), "utf8").split(/\r?\n/)) {
  if (!line.trim() || line.startsWith("#")) continue;
  const [expected, name] = line.trim().split(/\s+/);
  const actual = crypto.createHash("sha256").update(fs.readFileSync(path.join(toolRoot, "lib", "vendor", name))).digest("hex");
  assert.equal(actual, expected, "vendored datapack validator drifted: " + name);
}
console.log("[DATAPACK-SELFTEST] strict-json/canonical/ssrf/vendor-pin PASS");

for (const side of ["base", "head"]) {
  const dataRoot = path.join(fixtureRoot, side, "data");
  runNode(path.join(toolRoot, "validate.mjs"), ["--data-root", dataRoot], fixtureRoot);
  runNode(path.join(toolRoot, "build.mjs"), ["--data-root", dataRoot, "--check"], fixtureRoot);
}
console.log("[DATAPACK-SELFTEST] external-contribution fixtures validate/build PASS");

const badRoot = fs.mkdtempSync(path.join(os.tmpdir(), "cis-dp-bad-"));
fs.cpSync(path.join(fixtureRoot, "base", "data"), path.join(badRoot, "data"), { recursive: true });
fs.appendFileSync(path.join(badRoot, "data", "example", "packs", "example.procedures.json"), "\n");
let negative = runNode(path.join(toolRoot, "validate.mjs"), ["--data-root", path.join(badRoot, "data")], badRoot, false);
assert.notEqual(negative.status, 0);
assert.match(negative.stderr, /exact RFC-8785 canonical|stale/);
console.log("[DATAPACK-SELFTEST] non-canonical artifact negative PASS");

const policyRoot = fs.mkdtempSync(path.join(os.tmpdir(), "cis-dp-policy-"));
fs.cpSync(path.join(fixtureRoot, "base", "data"), path.join(policyRoot, "data"), { recursive: true });
const policySource = path.join(policyRoot, "data", "example", "sources", "example.procedures.json");
const policyObject = JSON.parse(fs.readFileSync(policySource, "utf8"));
delete policyObject.items[0].provenance.verificationLevel;
fs.writeFileSync(policySource, JSON.stringify(policyObject, null, 2));
negative = runNode(path.join(toolRoot, "validate.mjs"), ["--data-root", path.join(policyRoot, "data")], policyRoot, false);
assert.notEqual(negative.status, 0);
assert.match(negative.stderr, /provenance.verificationLevel is required/);
console.log("[DATAPACK-SELFTEST] complete item provenance negative PASS");

const repo = fs.mkdtempSync(path.join(os.tmpdir(), "cis-dp-pr-sim-"));
fs.cpSync(path.join(fixtureRoot, "base", "data"), path.join(repo, "data"), { recursive: true });
git(repo, ["init", "-q"]);
git(repo, ["add", "data"]);
git(repo, ["-c", "user.name=datapack-selftest", "-c", "user.email=selftest@localhost", "commit", "-qm", "base datapack"]);
fs.rmSync(path.join(repo, "data"), { recursive: true, force: true });
fs.cpSync(path.join(fixtureRoot, "head", "data"), path.join(repo, "data"), { recursive: true });
git(repo, ["add", "-A", "data"]);
git(repo, ["-c", "user.name=datapack-selftest", "-c", "user.email=selftest@localhost", "commit", "-qm", "external contribution"]);
const baseRev = git(repo, ["rev-parse", "HEAD~1"]);
const headRev = git(repo, ["rev-parse", "HEAD"]);
const reportPath = path.join(repo, "datapack-diff.md");
runNode(path.join(toolRoot, "render-diff.mjs"), ["--base", baseRev, "--head", headRev, "--data-root", "data", "--output", reportPath], repo);
const report = fs.readFileSync(reportPath, "utf8");
for (const needle of [
  "dis-datapack 贡献差异渲染",
  "example.procedures",
  "2026.11.1 → 2026.11.2",
  "新增来源：<https://example.org/campus/student-card-update>",
  "调整后的校园卡服务窗口",
  "exact canonical：一致 → 一致",
  "校园卡挂失说明"
]) {
  assert.ok(report.includes(needle), "rendered report must include " + needle);
}
console.log("[DATAPACK-SELFTEST] simulated external contribution PR diff rendering PASS");
console.log("[DATAPACK-SELFTEST PASS] all contribution pipeline self-checks passed");
