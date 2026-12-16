#!/usr/bin/env node
import { execFileSync } from "node:child_process";
import { createHash, createHmac, randomBytes } from "node:crypto";
import { readFileSync } from "node:fs";
import { HistoryEvidenceError, loadHistoryEvidence } from "./history-evidence.mjs";
import { isDotEnvName, isProbablyBinary, parseAllowlist, runtimeSensitiveNeedles, scanLines } from "./scan.mjs";

const RULES_PATH = "tools/secret-scan/scan.mjs";
const ALLOWLIST_PATH = "tools/secret-scan/allowlist.txt";
// 以下冻结版本均已有物理路径检查。运行时账号统一用当前规则，不能恢复旧版漏报。
const LEGACY_SERVER_PATH_RULE_BLOBS = new Set([
  "dd4cad72c0175a5757fa1685e3a661135658a13f",
  "d51ae4870bb08f41cff73b33c9fd4da679684fcc",
  "ec0c6edd4f3f35e28be16a68ebc7d870ef23c79e",
  "75b51af8d0f87be10c1a412ee33f9188b59c7fbc",
  "3d8b0a7d2c1c943b81a2c40bfdd10e06bcc22273"
]);
// 两仓早期共享的 INF-01 规则版本，以及引入 server-physical-path 之前（如阶段 N R2 `cc2b0ffb`）的冻结规则版本。
// 二者扫描规则等价，均不含后续新增的 server-physical-path 规则。
const LEGACY_PRE_SERVER_PATH_RULE_BLOBS = new Set([
  "c6edc33a8218c0b6a5de728e46a08876f7d276c6",
  "343ea3bb04800de452063d713016d91b6bf55198"
]);
const BATCH_BYTES = 16 * 1024 * 1024;
const OID = /^(?:[0-9a-f]{40}|[0-9a-f]{64})$/;
const PATH_DECODER = new TextDecoder("utf-8", { fatal: true, ignoreBOM: true });
const USAGE = "用法：tools/secret-scan/run --history --repo <裸库或工作树> --sha <完整提交 SHA> [--evidence <已审阅证据文件>]";
const CLOSED_CLASSES = new Set(["已登记合成夹具", "已核合成夹具", "二进制结构误报", "依赖版本"]);
const gitEnv = {
  ...process.env,
  GIT_NO_REPLACE_OBJECTS: "1",
  GIT_NO_LAZY_FETCH: "1",
  GIT_ALLOW_PROTOCOL: "",
  GIT_OPTIONAL_LOCKS: "0",
  GIT_TERMINAL_PROMPT: "0"
};
for (const name of ["GIT_DIR", "GIT_COMMON_DIR", "GIT_WORK_TREE", "GIT_NAMESPACE", "GIT_SHALLOW_FILE",
  "GIT_OBJECT_DIRECTORY", "GIT_ALTERNATE_OBJECT_DIRECTORIES", "GIT_GRAFT_FILE"]) {
  delete gitEnv[name];
}

class ScanError extends Error {}

function git(repo, args, failure, options = {}) {
  try {
    return execFileSync("git", ["-C", repo, ...args], {
      env: gitEnv, stdio: ["pipe", "pipe", "pipe"], maxBuffer: BATCH_BYTES, ...options
    });
  } catch {
    // Git 错误可能带有库路径、远端地址或历史文件名。
    throw new ScanError(failure);
  }
}

function gitText(repo, args, failure, options) {
  return git(repo, args, failure, options).toString("utf8").trimEnd();
}

function objectHash(format, type, bytes) {
  return createHash(format).update(type + " " + bytes.length + "\0").update(bytes).digest("hex");
}

function listObjects(repo, sha, oidLength) {
  const oids = gitText(repo, ["rev-list", "--objects", "--no-object-names", "--missing=error", sha, "--"],
    "可达对象枚举失败").split("\n");
  if (oids.some(oid => oid.length !== oidLength || !OID.test(oid)) || new Set(oids).size !== oids.length) {
    throw new ScanError("可达对象清单无效");
  }
  const metadata = gitText(repo, ["cat-file", "--batch-check"], "对象元数据读取失败", {
    input: oids.join("\n") + "\n"
  }).split("\n");
  if (metadata.length !== oids.length) throw new ScanError("对象元数据不完整");
  return metadata.map((row, index) => {
    const [oid, type, length, extra] = row.split(" ");
    const size = Number(length);
    if (oid !== oids[index] || !["commit", "tree", "blob"].includes(type) || extra !== undefined ||
        !/^\d+$/.test(length) || !Number.isSafeInteger(size)) {
      throw new ScanError("对象缺失或类型无效");
    }
    return { oid, type, size };
  });
}

function readObjects(repo, format, entries, visit) {
  let batch = [];
  let bytes = 0;

  function readBatch() {
    if (batch.length === 0) return;
    const output = git(repo, ["cat-file", "--batch"], "对象内容读取失败", {
      input: batch.map(entry => entry.oid).join("\n") + "\n",
      maxBuffer: bytes
    });
    let offset = 0;
    for (const { oid, type, size } of batch) {
      const delimiter = output.indexOf(10, offset);
      const end = delimiter + 1 + size;
      if (delimiter < 0 || output.toString("ascii", offset, delimiter) !== [oid, type, size].join(" ") ||
          output[end] !== 10) {
        throw new ScanError("对象内容不完整");
      }
      const body = output.subarray(delimiter + 1, end);
      if (objectHash(format, type, body) !== oid) throw new ScanError("对象内容与 SHA 不符");
      visit(oid, type, body);
      offset = end + 1;
    }
    if (offset !== output.length) throw new ScanError("对象内容长度不符");
    batch = [];
    bytes = 0;
  }

  for (const entry of entries) {
    const limit = entry.size + entry.oid.length + 32;
    if (bytes + limit > BATCH_BYTES) readBatch();
    batch.push(entry);
    bytes += limit;
  }
  readBatch();
}

function parseTree(body, oidBytes) {
  const entries = [];
  const names = new Set();
  for (let offset = 0; offset < body.length;) {
    const separator = body.indexOf(32, offset);
    const nameEnd = body.indexOf(0, separator + 1);
    const end = nameEnd + 1 + oidBytes;
    if (separator < 0 || nameEnd <= separator + 1 || end > body.length) throw new ScanError("目录对象损坏");
    const mode = body.toString("ascii", offset, separator);
    let name;
    try {
      name = PATH_DECODER.decode(body.subarray(separator + 1, nameEnd));
    } catch {
      throw new ScanError("目录项路径编码无效");
    }
    if (name.includes("/") || name === "." || name === ".." || names.has(name)) {
      throw new ScanError("目录项路径无效");
    }
    names.add(name);
    if (mode === "160000") throw new ScanError("子模块历史需要分别扫描");
    if (mode !== "40000" && mode !== "040000" && mode !== "120000" && !/^100[0-7]{3}$/.test(mode)) {
      throw new ScanError("目录项类型无效");
    }
    entries.push({ mode, name, oid: body.toString("hex", nameEnd + 1, end) });
    offset = end;
  }
  return entries;
}

function parseCommit(body, oidLength) {
  const divider = body.indexOf("\n\n");
  if (divider === -1) throw new ScanError("提交对象头不完整");
  const headers = body.toString("utf8", 0, divider).split("\n");
  const [treeHeader, ...otherHeaders] = headers;
  const tree = treeHeader.slice(5);
  const parents = otherHeaders.filter(line => line.startsWith("parent ")).map(line => line.slice(7));
  if (!treeHeader.startsWith("tree ") || [tree, ...parents].some(oid => oid.length !== oidLength || !OID.test(oid))) {
    throw new ScanError("提交对象引用无效");
  }
  return { tree, parents, message: body.toString("utf8", divider + 2) };
}

function collectRootTrees(sha, commits, coverage) {
  const visited = new Set();
  const roots = new Set();
  const pending = [sha];
  while (pending.length > 0) {
    const oid = pending.pop();
    if (visited.has(oid)) continue;
    const commit = commits.get(oid);
    if (!commit) throw new ScanError("提交父链断裂");
    visited.add(oid);
    roots.add(commit.tree);
    if (commit.parents.length === 0) coverage.rootCommits += 1;
    for (const parent of commit.parents) pending.push(parent);
  }
  if (visited.size !== commits.size) throw new ScanError("提交遍历与原始父链不一致");
  return roots;
}

function collectBlobPaths(roots, trees, blobIds, inspect, coverage) {
  const visited = new Map();
  const inspectedPaths = new Set();
  const inspectedDotenvPaths = new Set();
  const blobPaths = new Map();
  const pending = Array.from(roots, oid => ({ oid, prefix: "" }));
  while (pending.length > 0) {
    const { oid, prefix } = pending.pop();
    const entries = trees.get(oid);
    if (!entries) throw new ScanError("目录对象链断裂");
    if (!visited.has(oid)) visited.set(oid, new Set());
    const prefixes = visited.get(oid);
    if (prefixes.has(prefix)) continue;
    prefixes.add(prefix);
    for (const entry of entries) {
      const file = prefix + entry.name;
      const isTree = entry.mode === "40000" || entry.mode === "040000";
      if (!inspectedPaths.has(file)) {
        inspectedPaths.add(file);
        inspect(file, [file], "路径", false);
      }
      if (isTree) {
        pending.push({ oid: entry.oid, prefix: file + "/" });
        continue;
      }
      if (isDotEnvName(entry.name) && !inspectedDotenvPaths.has(file)) {
        inspectedDotenvPaths.add(file);
        inspect(file, [], "路径", { dotenv: true });
      }
      if (!blobIds.has(entry.oid)) throw new ScanError("文件对象链断裂");
      if (!blobPaths.has(entry.oid)) blobPaths.set(entry.oid, new Set());
      const paths = blobPaths.get(entry.oid);
      if (paths.has(file)) continue;
      paths.add(file);
      coverage.pathObjects += 1;
    }
  }
  if (visited.size !== trees.size || blobPaths.size !== blobIds.size) {
    throw new ScanError("目录遍历与可达对象清单不一致");
  }
  return blobPaths;
}

function readRules(repo, sha, format, report) {
  const rules = gitText(repo, ["rev-parse", "--verify", sha + ":" + RULES_PATH], "冻结规则缺失");
  const localRules = objectHash(format, "blob", readFileSync(new URL("./scan.mjs", import.meta.url)));
  const isLegacyPreServerPath = rules !== localRules && LEGACY_PRE_SERVER_PATH_RULE_BLOBS.has(rules);
  if (rules !== localRules && !LEGACY_SERVER_PATH_RULE_BLOBS.has(rules) && !isLegacyPreServerPath) {
    throw new ScanError("冻结规则版本不匹配");
  }
  const allowlistOid = gitText(repo, ["rev-parse", "--verify", sha + ":" + ALLOWLIST_PATH], "冻结白名单缺失");
  report.rules = { source: rules, allowlist: allowlistOid };
  let entries;
  try {
    entries = parseAllowlist(gitText(repo, ["cat-file", "blob", allowlistOid], "冻结白名单无法读取"));
  } catch (error) {
    if (error instanceof ScanError) throw error;
    throw new ScanError("冻结白名单无效或已过期");
  }
  if (entries.some(entry => !entry.line || /[*?]/.test(entry.pathGlob))) {
    throw new ScanError("冻结白名单必须精确到路径和行");
  }
  return { entries, excludeServerPhysicalPath: isLegacyPreServerPath };
}

function verifyRegisteredLine(repo, baseline, format) {
  const sources = new Map();
  let entries;
  return ({ file, line, rule, value, sourceLine, classification }) => {
    entries ??= readRules(repo, baseline, format, {}).entries;
    const hash = createHash("sha256").update(value).digest("hex");
    if (!entries.some(entry => entry.classification === classification &&
        entry.rule === rule && entry.hash === hash && entry.pathGlob === file && entry.line === line)) return false;
    if (!sources.has(file)) {
      const body = git(repo, ["cat-file", "blob", baseline + ":" + file], "冻结登记锚点无法读取");
      sources.set(file, body.toString("utf8").split(/\r?\n/));
    }
    return sources.get(file)[line - 1] === sourceLine;
  };
}

function makeInspector(allowlist, findings, evidence, registeredProof, { excludeServerPhysicalPath = false } = {}) {
  const configuredKey = process.env.CIS_SECRET_SCAN_HISTORY_KEY;
  if (configuredKey !== undefined && !/^[0-9a-fA-F]{64}$/.test(configuredKey)) {
    throw new ScanError("指纹密钥格式无效");
  }
  const key = configuredKey === undefined ? randomBytes(32) : Buffer.from(configuredKey, "hex");
  const runtimeNeedles = runtimeSensitiveNeedles([]);
  const runtimeRules = new Set(runtimeNeedles.map(needle => needle.rule));

  return function inspect(file, lines, scope, { dotenv = false, object, body } = {}) {
    const valuesByRuleAndLine = new Map();
    function onMatch(rule, value, line, entry) {
      if (excludeServerPhysicalPath && rule === "server-physical-path") return;
      const ruleAndLine = rule + "\0" + line;
      if (!valuesByRuleAndLine.has(ruleAndLine)) valuesByRuleAndLine.set(ruleAndLine, new Set());
      const values = valuesByRuleAndLine.get(ruleAndLine);
      const digest = createHmac("sha256", key).update(rule + "\0" + value).digest("hex");
      if (values.has(digest)) return;
      values.add(digest);
      const fingerprint = digest.slice(0, 16);
      const reviewed = object && evidence?.classify({
        scope, file, object, line, rule, ordinal: values.size, value, sourceLine: lines[line - 1], body, registeredProof
      });
      let classification = "待复核";
      if (runtimeRules.has(rule)) classification = "运行时字面值匹配";
      else if (entry?.classification === "synthetic-fixture") classification = "已登记合成夹具";
      else if (reviewed) classification = reviewed;
      else if (entry?.classification === "topology-pending-user-review") classification = "拓扑待复核";
      const group = [scope, rule, classification, fingerprint].join("\0");
      if (!findings.has(group)) findings.set(group, { scope, rule, classification, fingerprint, count: 0 });
      findings.get(group).count += 1;
    }
    if (dotenv) onMatch("dotenv-file", file.split("/").at(-1), 0);
    scanLines(lines, scope === "路径" ? 0 : 1, {
      file, allowlist: scope === "文件" ? allowlist : [], onMatch, runtimeNeedles,
      yamlState: { pending: false, indent: 0 }
    });
  };
}

function scan(repo, sha, report, findings, evidenceFile) {
  const shallow = gitText(repo, ["rev-parse", "--is-shallow-repository"], "无法确认仓库完整性");
  if (shallow === "true") throw new ScanError("浅克隆");
  if (shallow !== "false") throw new ScanError("无法确认仓库完整性");
  const format = gitText(repo, ["rev-parse", "--show-object-format"], "对象格式无法读取");
  if (!["sha1", "sha256"].includes(format) || sha.length !== (format === "sha1" ? 40 : 64)) {
    throw new ScanError("提交 SHA 与仓库对象格式不符");
  }
  if (gitText(repo, ["cat-file", "-t", sha], "冻结提交无法读取") !== "commit") {
    throw new ScanError("冻结 SHA 必须指向提交");
  }
  const evidence = evidenceFile ? loadHistoryEvidence(evidenceFile, sha.length) : undefined;
  if (evidence) report.evidence = evidence.summary;
  const registeredProof = evidence && verifyRegisteredLine(repo, evidence.summary.baseline, format);
  const { entries: allowlistEntries, excludeServerPhysicalPath } = readRules(repo, sha, format, report);
  const inspect = makeInspector(allowlistEntries, findings, evidence, registeredProof, { excludeServerPhysicalPath });
  const entries = listObjects(repo, sha, sha.length);
  const blobs = entries.filter(entry => entry.type === "blob");
  const commits = new Map();
  const trees = new Map();
  const coverage = report.coverage;
  readObjects(repo, format, entries.filter(entry => entry.type !== "blob"), (oid, type, body) => {
    if (type === "tree") {
      trees.set(oid, parseTree(body, sha.length / 2));
      coverage.trees += 1;
    } else {
      const { tree, parents, message } = parseCommit(body, sha.length);
      commits.set(oid, { tree, parents });
      inspect("", message.split(/\r?\n/), "提交说明", { object: oid });
      coverage.commits += 1;
    }
  });
  const roots = collectRootTrees(sha, commits, coverage);
  if (evidence && !commits.has(evidence.summary.baseline)) throw new ScanError("历史证据基线不在扫描父链");
  const pathsByBlob = collectBlobPaths(roots, trees, new Set(blobs.map(entry => entry.oid)), inspect, coverage);
  readObjects(repo, format, blobs, (oid, _type, body) => {
    const paths = pathsByBlob.get(oid);
    const lines = body.toString("utf8").split(/\r?\n/);
    if (isProbablyBinary(body)) coverage.binaryPathObjects += paths.size;
    for (const file of paths) {
      inspect(file, lines, "文件", { object: oid, body });
      coverage.scannedPathObjects += 1;
    }
    coverage.blobs += 1;
  });
  evidence?.finish();
}

const args = process.argv.slice(2);
if (args.length === 1 && ["--help", "-h"].includes(args[0])) {
  console.log(USAGE);
} else {
  const report = {
    sha: null, status: "扫描失败",
    coverage: { commits: 0, rootCommits: 0, trees: 0, blobs: 0, pathObjects: 0, scannedPathObjects: 0, binaryPathObjects: 0 }
  };
  const findings = new Map();
  try {
    const hasEvidence = args.length === 6 && args[4] === "--evidence" && args[5];
    if ((args.length !== 4 && !hasEvidence) || args[0] !== "--repo" || !args[1] || args[2] !== "--sha" || !OID.test(args[3])) {
      throw new ScanError(USAGE);
    }
    report.sha = args[3];
    scan(args[1], report.sha, report, findings, args[5]);
    const needsReview = [...findings.values()].some(finding => !CLOSED_CLASSES.has(finding.classification));
    report.status = needsReview ? "需复核" : "通过";
    process.exitCode = Number(needsReview);
  } catch (error) {
    report.error = error instanceof ScanError || error instanceof HistoryEvidenceError ? error.message : "扫描器内部错误";
    process.exitCode = 2;
  }
  report.findings = [...findings.values()].sort((a, b) =>
    a.classification.localeCompare(b.classification) || a.rule.localeCompare(b.rule) ||
    a.fingerprint.localeCompare(b.fingerprint));
  console.log(JSON.stringify(report));
}
