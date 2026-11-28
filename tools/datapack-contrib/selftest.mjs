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
import { DATAPACK_KINDS, DATAPACK_VERIFICATION_LEVELS, validateDisDatapack } from "./lib/vendor/schema.mjs";
import { assertPublicHttpsTarget, isPubliclyRoutableIp } from "./check-links.mjs";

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
const v6 = (...parts) => parts.join(":");
assert.equal(isPubliclyRoutableIp(v6("", "", "ffff", "7f00", "1")), false, "hex IPv4-mapped loopback must be blocked");
assert.equal(isPubliclyRoutableIp(v6("", "", "ffff", "a9fe", "a9fe")), false, "hex IPv4-mapped cloud metadata must be blocked");
assert.equal(isPubliclyRoutableIp(v6("64", "ff9b", "", "a9fe", "a9fe")), false, "hex NAT64 cloud metadata must be blocked");
assert.equal(isPubliclyRoutableIp(v6("", "", "ffff", "0", "a9fe", "a9fe")), false, "hex IPv4-translated cloud metadata must be blocked");
assert.equal(isPubliclyRoutableIp(v6("2002", "a9fe", "a9fe", "", "")), false, "6to4 cloud metadata must be blocked");
assert.equal(isPubliclyRoutableIp(v6("2001", "0", "", "5601", "5601")), false, "Teredo-inverted cloud metadata must be blocked");
assert.equal(isPubliclyRoutableIp(v6("", "", "ffff", "808", "808")), true, "public IPv4-mapped addresses remain recursive-classified rather than blanket-blocked");
assert.equal(isPubliclyRoutableIp(v6("", "", "ffff", "0", "808", "808")), true, "public IPv4-translated addresses remain recursive-classified");
assert.equal(isPubliclyRoutableIp(v6("64", "ff9b", "", "808", "808")), true, "public NAT64-embedded addresses remain recursive-classified");
assert.equal(isPubliclyRoutableIp(v6("2002", "808", "808", "", "")), true, "public 6to4-embedded addresses remain recursive-classified");
assert.equal(isPubliclyRoutableIp(v6("2001", "0", "", "f7f7", "f7f7")), true, "public Teredo-inverted addresses remain recursive-classified");
const metadataIp = ["169", "254", "169", "254"].join(".");
await assert.rejects(() => assertPublicHttpsTarget("https://[" + v6("", "", "ffff", metadataIp) + "]/"), /non-public IP literal/, "WHATWG-normalized dotted mapped metadata URL must be blocked");
await assert.rejects(() => assertPublicHttpsTarget("https://[" + v6("", "", "ffff", "a9fe", "a9fe") + "]/"), /non-public IP literal/, "hex mapped metadata URL must be blocked");
await assert.rejects(() => assertPublicHttpsTarget("https://[" + v6("64", "ff9b", "", "a9fe", "a9fe") + "]/"), /non-public IP literal/, "hex NAT64 metadata URL must be blocked");
await assert.rejects(() => assertPublicHttpsTarget("https://" + "@example.org/"), /userinfo/, "empty userinfo must be blocked before DNS or network access");
for (const line of fs.readFileSync(path.join(toolRoot, "lib", "vendor", "SHA256SUMS.txt"), "utf8").split(/\r?\n/)) {
  if (!line.trim() || line.startsWith("#")) continue;
  const [expected, name] = line.trim().split(/\s+/);
  const actual = crypto.createHash("sha256").update(fs.readFileSync(path.join(toolRoot, "lib", "vendor", name))).digest("hex");
  assert.equal(actual, expected, "vendored datapack validator drifted: " + name);
}
const repoRoot = path.resolve(toolRoot, "..", "..");
const contractSchema = JSON.parse(fs.readFileSync(path.join(repoRoot, "contracts", "schemas", "dis-datapack-v1.schema.json"), "utf8"));
assert.deepEqual(contractSchema.required, ["format", "packId", "schoolId", "kind", "version", "sources", "verifiedAt", "reviewBy", "maintainers", "items"]);
assert.deepEqual([...DATAPACK_KINDS], contractSchema.properties.kind.enum);
assert.deepEqual([...DATAPACK_VERIFICATION_LEVELS], contractSchema.properties.verificationLevel.enum);
for (const defName of ["procedureGuideItem", "opportunityCatalogItem", "facilityCatalogItem", "indoorGraphItem", "periodPresetItem", "pharmacyCatalogItem"]) {
  assert.ok(contractSchema.$defs[defName], "contract schema missing " + defName);
}

const vectorBytes = fs.readFileSync(path.join(repoRoot, "core", "school-packages", "src", "test", "resources", "datapack-fixtures", "cross-end-vectors.json"));
assert.equal(crypto.createHash("sha256").update(vectorBytes).digest("hex"), "b82b419cd697de3914937ed08b82289c900f0e89494352bfc307da3c27b6c464");
const vectors = JSON.parse(vectorBytes.toString("utf8"));
const procedureFixture = JSON.parse(fs.readFileSync(path.join(repoRoot, "core", "school-packages", "src", "test", "resources", "datapack-fixtures", "valid-procedure.json"), "utf8"));
function opportunityVectorRoot() {
  const root = structuredClone(procedureFixture);
  root.kind = "opportunity-catalog";
  root.items = [{ id: "certification-example", title: "示例证书", category: "certification", requirements: [{ id: "eligible", text: "在校学生" }], materials: [] }];
  return root;
}
function applyVector(root, vectorCase) {
  const copy = structuredClone(root);
  if (vectorCase.target === "root.verifiedAt") copy.verifiedAt = vectorCase.value;
  else if (vectorCase.target === "source.url") copy.sources[0].url = vectorCase.value;
  else if (vectorCase.target === "opportunity.deadlineAt") copy.items[0].deadlineAt = vectorCase.value;
  else if (vectorCase.target === "opportunity.applicationUrl") copy.items[0].applicationUrl = vectorCase.value;
  else throw new Error("unknown cross-end vector target: " + vectorCase.target);
  return copy;
}
assert.ok(vectors.schema_cases.length >= 20);
for (const vectorCase of vectors.schema_cases) {
  const base = vectorCase.target.startsWith("opportunity.") ? opportunityVectorRoot() : procedureFixture;
  let failure = null;
  try {
    validateDisDatapack(applyVector(base, vectorCase));
  } catch (error) {
    failure = error;
  }
  assert.equal(failure === null, vectorCase.valid, vectorCase.name + ": " + (failure?.message || "unexpected acceptance"));
}
console.log("[DATAPACK-SELFTEST] strict-json/canonical/ssrf/vendor-pin/schema-vectors PASS");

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
const userinfoRoot = fs.mkdtempSync(path.join(os.tmpdir(), "cis-dp-userinfo-"));
fs.cpSync(path.join(fixtureRoot, "base", "data"), path.join(userinfoRoot, "data"), { recursive: true });
const userinfoSource = path.join(userinfoRoot, "data", "example", "sources", "example.procedures.json");
const userinfoObject = JSON.parse(fs.readFileSync(userinfoSource, "utf8"));
const userinfoUrl = "https://" + ["contributor", "example.org"].join("@") + "/campus/student-card";
userinfoObject.sources[0].url = userinfoUrl;
userinfoObject.items[0].provenance.sources[0].url = userinfoUrl;
fs.writeFileSync(userinfoSource, JSON.stringify(userinfoObject, null, 2));
negative = runNode(path.join(toolRoot, "validate.mjs"), ["--data-root", path.join(userinfoRoot, "data")], userinfoRoot, false);
assert.notEqual(negative.status, 0);
assert.match(negative.stderr, /userinfo URL is not allowed/);
console.log("[DATAPACK-SELFTEST] userinfo URL policy negative PASS");
console.log("[DATAPACK-SELFTEST] complete item provenance negative PASS");

const repo = fs.mkdtempSync(path.join(os.tmpdir(), "cis-dp-pr-sim-"));
fs.cpSync(path.join(fixtureRoot, "base", "data"), path.join(repo, "data"), { recursive: true });
git(repo, ["init", "-q"]);
git(repo, ["-c", "user.name=datapack-selftest", "-c", "user.email=selftest@localhost", "commit", "-q", "--allow-empty", "-m", "empty baseline"]);
const emptyRev = git(repo, ["rev-parse", "HEAD"]);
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
const additionReportPath = path.join(repo, "datapack-addition-diff.md");
runNode(path.join(toolRoot, "render-diff.mjs"), ["--base", emptyRev, "--head", baseRev, "--data-root", "data", "--output", additionReportPath], repo);
const additionReport = fs.readFileSync(additionReportPath, "utf8");
for (const needle of [
  "新增条目（1）",
  "校园卡补办（外部贡献示例）",
  "新增来源：<https://example.org/campus/student-card>",
  "exact canonical：缺失 → 一致"
]) {
  assert.ok(additionReport.includes(needle), "added-pack report must include " + needle);
}
const injectionSource = path.join(repo, "data", "example", "sources", "example.procedures.json");
const injectionObject = JSON.parse(fs.readFileSync(injectionSource, "utf8"));
const injectedItem = structuredClone(injectionObject.items[0]);
injectedItem.id = "student-card-reissue-injection-copy";
injectedItem.title = "校园卡补办\n## 伪造章节\n- [x] 伪造勾选<details><script>alert(1)</script></details>" + "长".repeat(70);
injectedItem.materials[0].name = "身份证明\n## 伪造数组章节<details><script>alert(2)</script></details>";
injectionObject.items.push(injectedItem);
fs.writeFileSync(injectionSource, JSON.stringify(injectionObject, null, 2));
runNode(path.join(toolRoot, "build.mjs"), ["--data-root", "data"], repo);
git(repo, ["add", "-A", "data"]);
git(repo, ["-c", "user.name=datapack-selftest", "-c", "user.email=selftest@localhost", "commit", "-qm", "injection regression"]);
const injectionRev = git(repo, ["rev-parse", "HEAD"]);
const injectionReportPath = path.join(repo, "datapack-injection-diff.md");
runNode(path.join(toolRoot, "render-diff.mjs"), ["--base", baseRev, "--head", injectionRev, "--data-root", "data", "--output", injectionReportPath], repo);
const injectionReport = fs.readFileSync(injectionReportPath, "utf8");
const summaryLine = injectionReport.split("\n").find((line) => line.startsWith("<details><summary>"));
assert.ok(summaryLine, "injected item must render inside a details summary");
assert.ok(summaryLine.includes("⏎"), "itemLabel newlines must be visible escapes rather than raw line breaks");
assert.ok(!summaryLine.includes("<script>"), "itemLabel must not contain raw HTML script markup");
assert.ok(summaryLine.includes("&lt;script&gt;"), "itemLabel HTML must be entity-escaped");
assert.ok(summaryLine.includes("\\#\\# 伪造章节"), "itemLabel Markdown heading markers must be escaped");
assert.ok(summaryLine.includes("\\[x\\]"), "itemLabel checkbox brackets must be escaped");
assert.ok(summaryLine.includes("…"), "long itemLabel must be clipped");
const arrayPathLine = injectionReport.split("\n").find((line) => line.includes("伪造数组章节"));
assert.ok(arrayPathLine, "material name injection must be visible in a sanitized diff path");
assert.ok(arrayPathLine.includes("身份证明⏎"), "array key newlines must be visible escapes rather than raw line breaks");
const renderedArrayPath = arrayPathLine.split(": 新增")[0];
assert.ok(!renderedArrayPath.includes("<script>"), "array key path must not contain raw HTML script markup");
assert.ok(renderedArrayPath.includes("&lt;script&gt;"), "array key path HTML must be entity-escaped");
console.log("[DATAPACK-SELFTEST] render itemLabel injection negative PASS");
console.log("[DATAPACK-SELFTEST] simulated external contribution PR diff rendering PASS");
console.log("[DATAPACK-SELFTEST PASS] all contribution pipeline self-checks passed");
