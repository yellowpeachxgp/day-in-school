import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { generateKeyPairSync, randomBytes } from "node:crypto";
import { once } from "node:events";
import fs from "node:fs";
import http from "node:http";
import https from "node:https";
import net from "node:net";
import path from "node:path";
import { pathToFileURL } from "node:url";

// 只启动隔离的合成供应端，Node 进程应在无部署变量的环境中启动。
assert.equal(process.argv.length, 4, "用法：cloud-loopback.mjs <Cloud 源码目录> <受限运行目录>");
const [cloudRoot, runDir] = process.argv.slice(2);
const cloudApiBaseUrl = fs.readFileSync(path.join(runDir, "android-cloud-origin"), "utf8").trim();
const originMatch = /^https:\/\/([a-z0-9][a-z0-9.-]+)\/?$/.exec(cloudApiBaseUrl);
assert(originMatch !== null, "私有运行目录缺少有效的默认 Cloud HTTPS 地址");
const testTlsHost = originMatch[1];
function fromCloud(...parts) {
  return pathToFileURL(path.join(cloudRoot, ...parts)).href;
}
await import(fromCloud("tests", "helpers", "isolate-test-fetch.mjs"));
const { createCampusCloudApp } = await import(fromCloud("apps", "api", "src", "app.mjs"));
const { canonicalizeRfc8785, signDataPackArtifact, sha256Hex } =
  await import(fromCloud("packages", "datapack", "src", "index.mjs"));

const school = "haut";
const issuer = "https://identity.example.invalid";
const now = Date.now();
const template = JSON.parse(fs.readFileSync(path.join(cloudRoot, "tests/fixtures/datapack/valid-procedure.json")));
const packs = ["trusted", "untrusted"].map((label) => {
  const { publicKey, privateKey } = generateKeyPairSync("ed25519");
  const publicDer = publicKey.export({ type: "spki", format: "der" }).toString("base64");
  const privateDer = privateKey.export({ type: "pkcs8", format: "der" }).toString("base64");
  const model = {
    ...template,
    packId: school + ".c19-" + label,
    sources: [{ url: "https://source.example.invalid/c19", title: "合成来源", retrievedAt: template.verifiedAt }],
    items: [{ ...template.items[0], title: "合成内容 " + label }]
  };
  const bytes = Buffer.from(canonicalizeRfc8785(model));
  const signature = signDataPackArtifact(bytes, privateDer, publicDer);
  return { label, bytes, model, publicDer, signature };
});

const app = createCampusCloudApp({
  requireAdminAccess: false,
  referencePluginSources: [],
  environment: "development",
  identityOptions: { expectedIssuer: issuer, sessionSecret: randomBytes(32).toString("hex") },
  contentPackTrustedKeys: Object.fromEntries(packs.map(({ signature, publicDer }) => [signature.public_key_fingerprint, publicDer]))
});

function actor(label, permission) {
  const user = app.store.findOrCreateCloudUser({
    issuer, subject: "synthetic-" + label, username: label, displayName: label
  });
  if (permission) app.store.grantOperationsSchoolScope(user.id, school, permission, { grantedByRef: "c19-fixture" });
  const session = app.identity.issueDeviceSession(user, label, null, 1, now, "MOBILE_APP");
  return { user, authorization: "Bearer " + session.access_token };
}

const author = actor("c19-author");
const reviewer = actor("c19-reviewer", "content_pack.review");
const publisher = actor("c19-publisher", "content_pack.publish");
const viewer = actor("c19-viewer");
async function operation(actorInfo, operationName, label, url, body, status) {
  const result = await app.inject({
    method: "POST", url,
    headers: { authorization: actorInfo.authorization, "idempotency-key": "c19-" + operationName + "-" + label },
    body, nowMs: now
  });
  assert.equal(result.status, status, "供应端 " + operationName + " " + label + " " + (result.body?.code ?? ""));
  return result.body.data;
}

for (const { label, bytes, model, signature } of packs) {
  const created = await operation(author, "submit", label, "/api/v1/content-pack-submissions", {
    artifact_format: model.format, kind: model.kind, school_id: school, pack_id: model.packId, version: model.version,
    artifact_encoding: "base64", artifact_sha256: sha256Hex(bytes), artifact_base64: bytes.toString("base64"),
    contribution_reference: "https://source.example.invalid/c19/" + label,
    provenance: {
      sources: model.sources.map(({ url, title, retrievedAt }) => ({ url, title, retrieved_at: retrievedAt })),
      verified_at: model.verifiedAt, review_by: model.reviewBy, maintainers: model.maintainers,
      verification_level: model.verificationLevel
    }
  }, 201);
  await operation(reviewer, "review", label,
    "/api/v1/admin/content-pack-submissions/" + created.submission_id + "/review",
    { action: "APPROVE", review_note: "合成审阅" }, 200);
  await operation(publisher, "publish", label, "/api/v1/admin/content-packs",
    { submission_id: created.submission_id, signature, release_note: "合成发布" }, 201);
}

const certificate = path.join(runDir, "tls-cert.pem");
const privateFile = path.join(runDir, "tls-local.pem");
try {
  execFileSync("openssl", ["req", "-x509", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:P-256", "-nodes", "-days", "1",
    "-subj", "/CN=" + testTlsHost, "-addext", "subjectAltName=DNS:" + testTlsHost, "-keyout", privateFile, "-out", certificate],
  { stdio: "ignore" });
} catch {
  throw new Error("合成供应端生成临时证书失败");
}
const serve = app.createHttpServer().listeners("request")[0];
const loopback = "127.0.0.1";
const root = "/api/v1/content-packs";
const eventFile = path.join(runDir, "http-events.txt");
const server = https.createServer({ key: fs.readFileSync(privateFile), cert: fs.readFileSync(certificate) }, (req, res) => {
  const pathname = new URL(req.url, "https://localhost").pathname;
  if (req.method !== "GET" || (pathname !== root && !pathname.startsWith(root + "/"))) {
    res.writeHead(404).end();
    return;
  }
  res.on("finish", () => fs.appendFileSync(eventFile, res.statusCode + " " + pathname + "\n", { mode: 0o600 }));
  void serve(req, res);
});
fs.unlinkSync(privateFile);
server.listen(0, loopback);
await once(server, "listening");

// CONNECT 永远转发给同一回环监听器，不使用请求携带的主机或端口。
const proxy = http.createServer((_req, res) => res.writeHead(405).end());
proxy.on("connect", (req, socket, head) => {
  if (req.url !== testTlsHost + ":443") {
    socket.end("HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n");
    return;
  }
  const target = net.connect(server.address().port, loopback);
  target.once("connect", () => {
    socket.write("HTTP/1.1 200 Connection Established\r\n\r\n");
    if (head.length) target.write(head);
    socket.pipe(target);
    target.pipe(socket);
  });
  socket.on("error", () => target.destroy());
  target.on("error", () => socket.destroy());
  socket.on("close", () => target.destroy());
  target.on("close", () => socket.destroy());
});
proxy.listen(0, loopback);
await once(proxy, "listening");

const trusted = packs[0];
fs.writeFileSync(path.join(runDir, "publisher-keys.json"), JSON.stringify({ [school]: [trusted.publicDer] }), { mode: 0o600 });
fs.writeFileSync(path.join(runDir, "receipt.json"), JSON.stringify({
  cloudApiBaseUrl, serverAddress: server.address().address,
  proxyAddress: proxy.address().address, proxyPort: proxy.address().port,
  schoolId: school, issuer, cloudUserId: viewer.user.id, subject: "synthetic-c19-viewer",
  bearer: viewer.authorization.slice("Bearer ".length),
  trustedPack: trusted.model.packId, untrustedPack: packs[1].model.packId, version: trusted.model.version,
  title: trusted.model.items[0].title
}), { mode: 0o600 });
