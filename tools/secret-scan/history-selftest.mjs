import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { createHash, createHmac, randomBytes } from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { crc32, deflateSync } from "node:zlib";
import { binaryProofVerifier } from "./history-binary.mjs";

const fixtureDir = fs.mkdtempSync(path.join(os.tmpdir(), "cis-history-selftest-"));
const repo = path.join(fixtureDir, "repo");
const rules = "tools/secret-scan/scan.mjs";
const allowlist = "tools/secret-scan/allowlist.txt";
const LOGIN_CONTEXT_BLOB = "d51ae4870bb08f41cff73b33c9fd4da679684fcc";
const LEGACY_RULES_BLOB = "343ea3bb04800de452063d713016d91b6bf55198";
const key = randomBytes(32).toString("hex");
const values = ["root", "side", "merge", "exact", "message", "binary", "link", "old-rules", "topology", "scope-first", "scope-second"]
  .map(label => "cis-history-fixture-" + label + "-" + randomBytes(8).toString("hex"));
const [rootValue, sideValue, mergeValue, exactValue, messageValue, binaryValue, linkValue, oldValue, topologyValue,
  scopeFirst, scopeSecond] = values;
const pathValue = ["ghp", "_", randomBytes(15).toString("hex")].join("");
const extraValue = "cis-history-extra-" + randomBytes(8).toString("hex");
const fixtureVersion = [7, 21, 41, 52].join(".");
const serverPathValue = ["", "opt", "cis-history-fixture-" + randomBytes(6).toString("hex"), "app"].join("/");
const gitEnv = { ...process.env, GIT_ALLOW_PROTOCOL: "file", GIT_CONFIG_NOSYSTEM: "1", GIT_CONFIG_GLOBAL: "/dev/null" };

function git(directory, ...args) {
  return execFileSync("git", ["-C", directory, ...args], {
    env: gitEnv, stdio: ["ignore", "pipe", "pipe"], encoding: "utf8"
  }).trim();
}

function blobSha1(bytes) {
  return createHash("sha1").update("blob " + bytes.length + "\0").update(bytes).digest("hex");
}

// 不依赖本机有完整父链。合成旧规则只作冻结夹具，使用前严格核对对象摘要。
function loginContextRules() {
  const current = fs.readFileSync(new URL("./scan.mjs", import.meta.url), "utf8");
  const previous = current
    .replace("hasLoginContext(line, login, file)", "hasLoginContext(line, login)")
    .replace("hasLoginContext(line, needle.value, context.file)", "hasLoginContext(line, needle.value)")
    .replace(/^  if \(!needle \|\| \(needle\.length < 4 .*$/m, "  if (needle.length < 4) return;")
    .replace(/^    if \(!isBusinessLoginOccurrence\(.*\n/m, "")
    .replace("pos = line.indexOf(login, pos + 1);", "pos = line.indexOf(login, pos + login.length);")
    .replace(/^\/\/ 自动登录名默认逐字拦截[\s\S]*?^function scanIpLine\(/m, "function scanIpLine(");
  assert.equal(blobSha1(Buffer.from(previous)), LOGIN_CONTEXT_BLOB, "无法构造旧登录名规则");
  return previous;
}

function beforeLoginContext() {
  const previous = loginContextRules()
    .replace(/^  add\(process.env.CIS_SCAN_LOCAL_LOGIN, "local-login"\);\n/m, "")
    .replace(/^\/\/ 自动发现的本机登录名[\s\S]*?^function scanIpLine\(/m, "function scanIpLine(")
    .replace('needle.rule === "local-login" ? hasLoginContext(line, needle.value) : ', "");
  assert.equal(blobSha1(Buffer.from(previous)), "dd4cad72c0175a5757fa1685e3a661135658a13f");
  return previous;
}

function loadLegacyRulesBlob() {
  const selfRepo = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
  try {
    const bytes = execFileSync("git", ["-C", selfRepo, "cat-file", "blob", LEGACY_RULES_BLOB], {
      env: gitEnv, stdio: ["ignore", "pipe", "pipe"]
    });
    if (blobSha1(bytes) === LEGACY_RULES_BLOB) return bytes;
  } catch {
    // 浅克隆或非 Git 环境下由当前 scan.mjs 去除 server-physical-path 增量还原。
  }
  const stripped = beforeLoginContext()
    .replace(/^const SERVER_PHYSICAL_PATH_RE = .*\n/m, "")
    .replace(/^function isAllowedLocalToolPath\([\s\S]*?^function addRuntimeNeedle\(/m, "function addRuntimeNeedle(")
    .replace(/^  scanServerPaths\(context\);\n/m, "");
  const fallback = Buffer.from(stripped, "utf8");
  assert.equal(blobSha1(fallback), LEGACY_RULES_BLOB, "无法构造旧冻结规则 blob");
  return fallback;
}

function write(file, body) {
  const target = path.join(repo, file);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, body);
}

function assignment(value) {
  return "password" + " = " + JSON.stringify(value) + "\n";
}

function allowEntry(value, file, line, classification = "synthetic-fixture") {
  const hash = createHash("sha256").update(value).digest("hex");
  const expiry = new Date(Date.now() + 86400 * 1000).toISOString().slice(0, 10);
  return ["sensitive-assignment", hash, file, line].join(" ") +
    " # owner=R0-6 expiry=" + expiry + " class=" + classification + " reason=现场生成的合成对照\n";
}

function commit(message) {
  git(repo, "add", "--all");
  git(repo, "commit", "--quiet", "-m", message);
  return git(repo, "rev-parse", "HEAD");
}

function scan(directory, sha, code, error, evidence, login = "") {
  const script = fileURLToPath(new URL("./history.mjs", import.meta.url));
  const args = [script, "--repo", directory, "--sha", sha];
  if (evidence) args.push("--evidence", evidence);
  const result = spawnSync(process.execPath, args, {
    env: {
      ...process.env, CIS_SECRET_SCAN_HISTORY_KEY: key, CIS_SECRET_SCAN_EXTRA_LITERALS: extraValue,
      CIS_CAMPUS_ROOT: "", CIS_DEVBOX: "", CIS_SCAN_LOCAL_LOGIN: login
    }, encoding: "utf8"
  });
  assert.equal(result.status, code, "历史扫描退出码不符");
  assert.equal(result.stderr, "", "历史扫描输出了标准错误");
  for (const sample of [...values, pathValue, extraValue, fixtureVersion, serverPathValue, fixtureDir, "removed-only.txt", "side-only.txt"]) {
    assert.ok(!result.stdout.includes(sample), "报告泄露了夹具原文、文件名或路径");
  }
  const json = JSON.parse(result.stdout);
  if (error) assert.match(json.error, error, "失败类型不符");
  return json;
}

function hits(report, rule, value, classification = "待复核", scope = "文件") {
  const fingerprint = createHmac("sha256", Buffer.from(key, "hex")).update(rule + "\0" + value).digest("hex").slice(0, 16);
  return report.findings.find(finding =>
    finding.rule === rule && finding.fingerprint === fingerprint &&
    finding.classification === classification && finding.scope === scope)?.count ?? 0;
}

function withObjectParked(oid, test) {
  const file = path.join(repo, ".git", "objects", oid.slice(0, 2), oid.slice(2));
  fs.renameSync(file, file + ".fixture");
  try {
    test(file);
  } finally {
    fs.renameSync(file + ".fixture", file);
  }
}

function pngChunk(type, bytes) {
  const chunk = Buffer.alloc(bytes.length + 12);
  chunk.writeUInt32BE(bytes.length);
  chunk.write(type, 4, "ascii");
  bytes.copy(chunk, 8);
  chunk.writeUInt32BE(crc32(chunk.subarray(4, -4)), chunk.length - 4);
  return chunk;
}

function verifyPngProof() {
  const value = [172, 29, 101, 17].join(".");
  const pixel = Buffer.from(value, "utf8");
  const signature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  const header = Buffer.alloc(13);
  header.writeUInt32BE(pixel.length);
  header.writeUInt32BE(1, 4);
  header[8] = 8;
  const imageHeader = pngChunk("IHDR", header);
  const metadata = pngChunk("tEXt", Buffer.concat([Buffer.from("样例\0"), pixel, Buffer.from("\n")]));
  const payload = deflateSync(Buffer.concat([Buffer.from([0]), pixel]), { level: 0 });
  const data = pngChunk("IDAT", payload);
  const image = Buffer.concat([signature, imageHeader, metadata, data, pngChunk("IEND", Buffer.alloc(0))]);
  const verify = binaryProofVerifier();
  const lineOf = offset => image.subarray(0, offset).reduce((n, byte) => n + Number(byte === 10), 1);
  const imageStart = signature.length + imageHeader.length + metadata.length + 8;
  const imageHit = imageStart + payload.indexOf(pixel);
  assert.ok(verify("png-idat", image, lineOf(imageHit), value,
    [[imageHit, pixel.length, imageStart, imageStart + payload.length]]), "图像压缩数据应通过结构核对");
  const metadataStart = signature.length + imageHeader.length + 8;
  const metadataHit = image.indexOf(pixel);
  assert.ok(!verify("png-idat", image, lineOf(metadataHit), value,
    [[metadataHit, pixel.length, metadataStart, metadataStart + metadata.length - 12]]), "图像元数据仍应报警");
}

try {
  fs.mkdirSync(repo);
  git(repo, "init", "--quiet", "--initial-branch=main");
  git(repo, "config", "user.name", "R0-6 合成测试");
  git(repo, "config", "user.email", "fixture" + "@" + "example.invalid");
  write(rules, fs.readFileSync(new URL("./scan.mjs", import.meta.url)));
  write(allowlist, allowEntry(exactValue, "shared.yml", 1));
  const fixedBlob = "password" + ": " + exactValue + "\n";
  write("shared.yml", fixedBlob);
  const clean = commit("合成基线");
  const cleanReport = scan(repo, clean, 0);
  assert.equal(cleanReport.status, "通过");
  assert.equal(hits(cleanReport, "sensitive-assignment", exactValue, "已登记合成夹具"), 1);

  write("removed-only.txt", assignment(rootValue));
  write(".env", "");
  write("shared.yml", "\n" + fixedBlob);
  const oldest = commit(assignment(messageValue));
  const oldBlob = git(repo, "rev-parse", oldest + ":removed-only.txt");
  git(repo, "branch", "side", oldest);

  fs.unlinkSync(path.join(repo, "removed-only.txt"));
  fs.unlinkSync(path.join(repo, ".env"));
  write("shared.yml", fixedBlob);
  write("copied.yml", fixedBlob);
  write("copied.txt", fixedBlob);
  write(pathValue + ".txt", extraValue + "\n");
  write("binary.bin", Buffer.concat([Buffer.from([0, 0]), Buffer.from(assignment(binaryValue))]));
  fs.symlinkSync(assignment(linkValue).trim(), path.join(repo, "dangling-link"));
  const main = commit("从主线移除历史文件并复制同一对象");

  git(repo, "switch", "--quiet", "side");
  write("side-only.txt", assignment(sideValue));
  const side = commit("旁支独有内容");
  git(repo, "switch", "--quiet", "main");
  git(repo, "merge", "--quiet", "--no-ff", "--no-commit", "-s", "ours", "side");
  write("merge-only.txt", assignment(mergeValue));
  write("topology.txt", assignment(topologyValue));
  write(allowlist, allowEntry(exactValue, "shared.yml", 1) +
    allowEntry(topologyValue, "topology.txt", 1, "topology-pending-user-review"));
  const frozen = commit("合并两个父提交并写入合并独有内容");
  write(allowlist, allowEntry(oldValue, "other.txt", "*"));
  const newer = commit("写入只用于失败用例的宽泛白名单");
  git(repo, "replace", side, main);

  const report = scan(repo, frozen, 1);
  assert.equal(report.coverage.commits, 5, "必须遍历根提交和合并的全部父链");
  assert.equal(report.coverage.rootCommits, 1, "必须遍历真实根提交");
  assert.equal(report.coverage.pathObjects, 15, "必须按路径和 blob 去重");
  assert.equal(report.coverage.scannedPathObjects, report.coverage.pathObjects);
  assert.equal(report.coverage.binaryPathObjects, 1);
  for (const sample of [rootValue, sideValue, mergeValue, binaryValue, linkValue]) {
    assert.equal(hits(report, "sensitive-assignment", sample), 1, "缺少历史文件命中");
  }
  assert.equal(hits(report, "sensitive-assignment", messageValue, "待复核", "提交说明"), 1);
  assert.equal(hits(report, "sensitive-assignment", exactValue), 2, "异路径或移行应分别匹配");
  assert.equal(hits(report, "sensitive-assignment", exactValue, "已登记合成夹具"), 1);
  assert.equal(hits(report, "sensitive-assignment", topologyValue, "拓扑待复核"), 1);
  assert.equal(report.findings.find(finding => finding.rule === "dotenv-file")?.count, 1);
  assert.equal(hits(report, "github-token", pathValue, "待复核", "路径"), 1);
  assert.equal(hits(report, "extra-literal", extraValue, "运行时字面值匹配"), 1);
  scan(repo, newer, 2, /冻结白名单必须精确/);

  git(repo, "clone", "--quiet", "--no-local", "--depth=1", repo, path.join(fixtureDir, "shallow"));
  scan(path.join(fixtureDir, "shallow"), newer, 2, /浅克隆/);
  withObjectParked(oldBlob, () => scan(repo, frozen, 2, /对象.*(?:失败|缺失)/));
  withObjectParked(clean, () => scan(repo, frozen, 2, /(?:对象枚举失败|父链断裂)/));
  withObjectParked(oldBlob, file => {
    fs.writeFileSync(file, deflateSync(Buffer.from("blob 4\0fake")));
    scan(repo, frozen, 2, /对象(?:内容|元数据|枚举)/);
  });
  scan(repo, "HEAD", 2, /完整提交 SHA/);

  git(repo, "switch", "--quiet", "-c", "review-scope", frozen);
  const sameLine = assignment(scopeFirst).trimEnd() + "; " + assignment(scopeSecond);
  write("scoped-test.txt", sameLine);
  write("production/identical.txt", sameLine);
  const identical = commit("复制同一对象到另一条路径");
  const scopedBlob = git(repo, "rev-parse", identical + ":scoped-test.txt");
  write("scoped-test.txt", sameLine + "\n");
  write("production/version.txt", fixtureVersion + "\n");
  const edited = commit("模拟依赖版本 " + fixtureVersion);
  const movedBlob = git(repo, "rev-parse", oldest + ":shared.yml");
  const topologyBlob = git(repo, "rev-parse", frozen + ":topology.txt");
  const manifest = path.join(fixtureDir, "history-evidence.json");
  const evidence = {
    version: 1,
    baseline: frozen,
    proofs: [
      { id: "fixture", kind: "local-fixture", description: "此合成自测写入首个字面值" },
      { id: "shift", kind: "registered-line", description: "此合成自测将登记行移动到第二行" },
      { id: "topology", kind: "public-topology", description: "此合成自测验证拓扑仍需复核" },
      { id: "version", kind: "dependency-version", description: "模拟依赖版本只证实提交说明中的坐标" }
    ],
    paths: [
      { path: "scoped-test.txt", events: [[scopedBlob, 1, "sensitive-assignment", 1, "fixture"]] },
      { path: "shared.yml", events: [[movedBlob, 2, "sensitive-assignment", 1, "shift", 1]] },
      { scope: "commit-message", events: [[edited, 1, "ip-literal", 1, "version"]] }
    ]
  };
  fs.writeFileSync(manifest, JSON.stringify(evidence));
  const scopedReport = scan(repo, edited, 1, undefined, manifest);
  assert.equal(scopedReport.evidence.matched, 3);
  assert.equal(hits(scopedReport, "sensitive-assignment", scopeFirst, "已核合成夹具"), 1);
  assert.equal(hits(scopedReport, "sensitive-assignment", scopeFirst), 2, "生产路径和新对象仍应报警");
  assert.equal(hits(scopedReport, "sensitive-assignment", scopeSecond), 3, "同一行的第二个值仍应报警");
  assert.equal(hits(scopedReport, "sensitive-assignment", exactValue), 1, "异路径登记值仍应报警");
  assert.equal(hits(scopedReport, "ip-literal", fixtureVersion, "依赖版本", "提交说明"), 1);
  assert.equal(hits(scopedReport, "ip-literal", fixtureVersion), 1, "提交说明的同值仍应在文件中报警");

  evidence.paths[1].events[0][5] = 2;
  fs.writeFileSync(manifest, JSON.stringify(evidence));
  scan(repo, edited, 2, /历史事件与冻结登记证据不符/, manifest);
  evidence.paths[1].events[0][5] = 1;
  evidence.paths[0].path = "absent.txt";
  fs.writeFileSync(manifest, JSON.stringify(evidence));
  scan(repo, edited, 2, /存在未匹配的历史证据/, manifest);
  evidence.paths[0].path = "production/*";
  fs.writeFileSync(manifest, JSON.stringify(evidence));
  scan(repo, edited, 2, /历史证据格式无效/, manifest);
  evidence.paths[0].path = "scoped-test.txt";
  evidence.paths.push({ path: "topology.txt", events: [[topologyBlob, 1, "sensitive-assignment", 1, "topology", 1]] });
  fs.writeFileSync(manifest, JSON.stringify(evidence));
  scan(repo, edited, 2, /历史证据格式无效/, manifest);
  verifyPngProof();

  git(repo, "switch", "--quiet", "-c", "rules-compat", clean);
  write("deploy-path.txt", "DEPLOY_DIR=\"" + serverPathValue + "\"\n");
  const currentRulesCommit = commit("当前规则版本引入服务器物理路径");
  const currentRulesReport = scan(repo, currentRulesCommit, 1);
  assert.equal(currentRulesReport.status, "需复核");
  assert.equal(hits(currentRulesReport, "server-physical-path", serverPathValue), 1, "当前规则版本应捕获 server-physical-path");
  assert.equal(hits(currentRulesReport, "sensitive-assignment", exactValue, "已登记合成夹具"), 1);

  const login = "orchard";
  write("launch.conf", "RUN_AS=" + login + "\n");
  write(rules, loginContextRules());
  const loginReport = scan(repo, commit("核验旧登录名规则的冻结快照"), 1, null, null, login);
  assert.equal(loginReport.rules.source, LOGIN_CONTEXT_BLOB);
  assert.equal(hits(loginReport, "server-physical-path", serverPathValue), 1);
  assert.equal(hits(loginReport, "local-login", login, "运行时字面值匹配"), 1, "冻结规则不得回退登录名检查");

  write(rules, beforeLoginContext());
  const previousReport = scan(repo, commit("核验已有物理路径规则的上一版"), 1);
  assert.equal(hits(previousReport, "server-physical-path", serverPathValue), 1);
  write(rules, loadLegacyRulesBlob());
  const legacyRulesClean = commit("切换为引入 server-physical-path 之前的冻结规则版本");
  const legacyCleanReport = scan(repo, legacyRulesClean, 0);
  assert.equal(legacyCleanReport.status, "通过");
  assert.equal(legacyCleanReport.rules.source, LEGACY_RULES_BLOB, "报告应记录旧冻结规则对象 ID");
  assert.equal(hits(legacyCleanReport, "server-physical-path", serverPathValue), 0, "旧规则版本应跳过 server-physical-path");
  assert.equal(hits(legacyCleanReport, "sensitive-assignment", exactValue, "已登记合成夹具"), 1);

  write("legacy-secret.txt", assignment(oldValue));
  const legacyWithSecret = commit("旧规则版本仍应捕获既有敏感赋值规则");
  const legacySecretReport = scan(repo, legacyWithSecret, 1);
  assert.equal(legacySecretReport.status, "需复核");
  assert.equal(hits(legacySecretReport, "server-physical-path", serverPathValue), 0, "旧规则版本仍应跳过 server-physical-path");
  assert.equal(hits(legacySecretReport, "sensitive-assignment", oldValue), 1, "旧规则版本仍应捕获其他既有规则");

  write(rules, "// unknown frozen rules version\n");
  const unknownRulesCommit = commit("写入未知冻结规则版本");
  scan(repo, unknownRulesCommit, 2, /冻结规则版本不匹配/);

  console.log("R0_6_HISTORY_SELFTEST_PASS cases=20 commits=5 pathObjects=15");
} catch (error) {
  const detail = error.code === "ERR_ASSERTION" ? error.message : "合成夹具执行失败";
  console.error("R0_6_HISTORY_SELFTEST_FAIL " + detail);
  process.exitCode = 1;
} finally {
  fs.rmSync(fixtureDir, { recursive: true, force: true });
}
