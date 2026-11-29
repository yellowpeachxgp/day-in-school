import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { binaryProofVerifier } from "./history-binary.mjs";

const LOCATOR_RULES = ["ip-literal", "ip-literal-v6", "user-at-host"];
const FIXTURE_RULES = [...LOCATOR_RULES, "sensitive-assignment", "jwt", "authorization-bearer", "uri-with-credentials"];
const PROOF_KINDS = new Map([
  ["registered-line", { classification: "已核合成夹具", registration: "synthetic-fixture", rules: FIXTURE_RULES }],
  ["local-fixture", { classification: "已核合成夹具", rules: FIXTURE_RULES }],
  ["onnx-raw-data", { classification: "二进制结构误报", rules: LOCATOR_RULES, extension: ".onnx" }],
  ["png-idat", { classification: "二进制结构误报", rules: LOCATOR_RULES, extension: ".png" }],
  ["dependency-version", { classification: "依赖版本", rules: ["ip-literal"] }],
  ["public-topology", { classification: "公开拓扑待复核", registration: "topology-pending-user-review", rules: LOCATOR_RULES }]
]);

export class HistoryEvidenceError extends Error {}

function requireEvidence(condition, message = "历史证据格式无效") {
  if (!condition) throw new HistoryEvidenceError(message);
}

function eventKey(scope, file, object, line, rule, ordinal) {
  return [scope, file, object, line, rule, ordinal].join("\0");
}

function positiveInteger(value) {
  return Number.isSafeInteger(value) && value > 0;
}

function validRange(span) {
  if (!Array.isArray(span) || span.length !== 4 || !span.every(Number.isSafeInteger)) return false;
  const [offset, length, start, end] = span;
  return start >= 0 && offset >= start && length > 0 && offset + length <= end;
}

function readEvidence(file) {
  try {
    const bytes = readFileSync(file);
    return { document: JSON.parse(bytes), digest: createHash("sha256").update(bytes).digest("hex") };
  } catch {
    throw new HistoryEvidenceError("历史证据文件无法读取或解析");
  }
}

export function loadHistoryEvidence(file, oidLength) {
  const { document, digest } = readEvidence(file);
  const isOid = value => typeof value === "string" && value.length === oidLength && /^[0-9a-f]+$/.test(value);
  requireEvidence(document?.version === 1 && isOid(document.baseline) &&
    Array.isArray(document.proofs) && Array.isArray(document.paths));
  const proofs = new Map();
  for (const proof of document.proofs) {
    requireEvidence(proof && typeof proof.id === "string" && /^[a-z][a-z0-9-]*$/.test(proof.id) && !proofs.has(proof.id) &&
      PROOF_KINDS.has(proof.kind) && typeof proof.description === "string" && proof.description.trim().length > 0);
    proofs.set(proof.id, { kind: proof.kind, ...PROOF_KINDS.get(proof.kind) });
  }

  const events = new Map();
  const paths = new Set();
  for (const group of document.paths) {
    requireEvidence(group && Array.isArray(group.events) && group.events.length > 0);
    const isCommit = group.scope === "commit-message";
    const file = isCommit ? "" : group.path;
    const scope = isCommit ? "提交说明" : "文件";
    const validPath = typeof file === "string" && !/[\u0000*?]/.test(file) &&
      file.split("/").every(segment => segment && segment !== "." && segment !== "..");
    requireEvidence((isCommit ? group.path === undefined : group.scope === undefined && validPath) && !paths.has(file));
    paths.add(file);
    for (const event of group.events) {
      requireEvidence(Array.isArray(event) && (event.length === 5 || event.length === 6));
      const [object, line, rule, ordinal, proofId, detail] = event;
      const proof = proofs.get(proofId);
      requireEvidence(isOid(object) && positiveInteger(line) && positiveInteger(ordinal) && proof?.rules.includes(rule) &&
        (!isCommit || proof.kind === "dependency-version"));
      if (proof.registration) requireEvidence(positiveInteger(detail));
      else if (proof.extension) {
        requireEvidence(file.endsWith(proof.extension) &&
          Array.isArray(detail) && detail.length > 0 && detail.every(validRange));
      } else requireEvidence(detail === undefined);
      const key = eventKey(scope, file, object, line, rule, ordinal);
      requireEvidence(!events.has(key), "历史证据事件重复");
      events.set(key, { proof, detail, used: false });
    }
  }
  requireEvidence(events.size > 0);
  const summary = { baseline: document.baseline, digest, events: events.size, matched: 0 };
  const verifyBinaryProof = binaryProofVerifier();
  return {
    summary,
    classify({ scope, file, object, line, rule, ordinal, value, sourceLine, body, registeredProof }) {
      const event = events.get(eventKey(scope, file, object, line, rule, ordinal));
      if (!event) return undefined;
      const { proof, detail } = event;
      if (proof.registration) {
        requireEvidence(registeredProof({ file, line: detail, rule, value, sourceLine, classification: proof.registration }),
          "历史事件与冻结登记证据不符");
      } else if (proof.extension) {
        requireEvidence(verifyBinaryProof(proof.kind, body, line, value, detail), "二进制命中位置与结构证据不符");
      }
      requireEvidence(!event.used, "同一历史证据匹配多次");
      event.used = true;
      summary.matched += 1;
      return proof.classification;
    },
    finish() {
      requireEvidence(summary.matched === summary.events, "存在未匹配的历史证据");
    }
  };
}
