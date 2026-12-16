import assert from 'node:assert/strict';
import test from 'node:test';
import { evidenceFiles, verifyManifest } from './assets.mjs';
import { archiveFixture } from './test-archive.mjs';
import {
  apkName, candidatePath, frozen, packageId, repository, requireCrossReview, requireDigest, requireUpgrade,
  sha256, signingCertificate,
} from './policy.mjs';
import { acceptance, promote } from './promotion.mjs';

// 全部使用合成数据与内存中的发行接口，不接触开发机配置、网络、签名文件或真实工作流。
const android = 'a'.repeat(40);
const input = { archive_branch: 'acc/synthetic', tag_name: 'v1.2.3', android_sha: android, cloud_sha: 'b'.repeat(40) };
const env = {
  GITHUB_EVENT_NAME: 'workflow_dispatch', GITHUB_REF: 'refs/heads/main', GITHUB_REPOSITORY: repository,
  GITHUB_SHA: android, GITHUB_RUN_ATTEMPT: '1', RELEASE_INPUTS: JSON.stringify(input),
};
const properties = 'VERSION_MAJOR=1\nVERSION_MINOR=2\nVERSION_PATCH=3\nVERSION_BUILD=123\nMIN_SDK=31\nTARGET_SDK=36\n';
const notes = '## v1.2.3 更新说明\n\n合成用例';
const meta = { ...frozen(env, android, properties, notes), reviewSha256: sha256('合成双审') };
const name = apkName(meta.tag);
const files = new Map([
  [name, Buffer.from('模拟已签名文件')], ['LICENSE', Buffer.from('合成许可')],
  ['SHA256SUMS.txt', Buffer.from('合成清单')],
]);
const accepted = {
  candidate_run_id: '51', draft_id: '23', apk_sha256: sha256(files.get(name)),
  sums_sha256: sha256(files.get('SHA256SUMS.txt')), evidence_sha256: sha256('独立签收'),
  accepted: true, cloud_verified: true,
};

test('拒绝标签事件、其他分支、重跑、提交漂移、短提交与版本欺骗', () => {
  for (const change of [
    { GITHUB_EVENT_NAME: 'push' }, { GITHUB_REF: 'refs/tags/v1.2.3' }, { GITHUB_REPOSITORY: 'fork/test' },
    { GITHUB_RUN_ATTEMPT: '2' }, { GITHUB_SHA: input.cloud_sha },
    ...[{ cloud_sha: 'abc' }, { tag_name: 'v1.2.3-extra' }, { tag_name: 'v1.2.4' }]
      .map(fields => ({ RELEASE_INPUTS: JSON.stringify({ ...input, ...fields }) })),
  ]) assert.throws(() => frozen({ ...env, ...change }, android, properties, notes));
  assert.throws(() => frozen(env, input.cloud_sha, properties, notes));
  assert.throws(() => frozen(env, android, properties + 'VERSION_BUILD=124', notes));
  assert.throws(() => frozen(env, android, properties, '## v1.2.30 更新说明\n\n错误'));
  const previous = { tag_name: 'v1.2.2', draft: false, prerelease: false };
  requireUpgrade(meta, previous, '122');
  assert.throws(() => requireUpgrade(meta, previous, '123'));
  assert.throws(() => requireUpgrade(meta, { ...previous, tag_name: 'v1.10.0' }, '122'));
});

test('拒绝调试签名、多签、证书漂移和安装包元数据异常', () => {
  const cert = sha256('旧证书');
  const line = 'Signer #1 certificate SHA-256 digest: ' + cert + '\n';
  requireDigest(signingCertificate(line), cert);
  assert.throws(() => requireDigest(signingCertificate(line), sha256('另一张证书')));
  assert.throws(() => signingCertificate(line + 'Signer #1 certificate DN: CN=Android Debug'));
  assert.throws(() => signingCertificate(line + line.replace('#1', '#2')));
  assert.throws(() => signingCertificate(''));
  const fields = {
    'application-id': packageId, 'version-code': '123', 'version-name': '1.2.3',
    'min-sdk': '31', 'target-sdk': '36', debuggable: 'false',
  };
  verifyManifest(meta, name, (_, key) => fields[key]);
  for (const wrong of Object.keys(fields)) {
    assert.throws(() => verifyManifest(meta, name, (_, key) => key === wrong ? 'true' : fields[key]));
  }
});

test('正式清单覆盖同一 APK、双仓来源、权限、签名、说明、许可与所有附件', () => {
  const previous = { tag: 'v1.2.2', cert: sha256('旧证书') };
  const signature = 'Signer #1 certificate SHA-256 digest: ' + previous.cert + '\n';
  const generate = (snapshot, prev = previous) =>
    evidenceFiles(snapshot, files.get(name), 51, prev, signature, 'android.permission.INTERNET');
  const bundle = generate(meta);
  const checksums = bundle.get('SHA256SUMS.txt');
  assert.deepEqual([...bundle.keys()].sort(), [
    name, 'APK_SIGNATURE.txt', 'APK_PERMISSIONS.txt', 'CANDIDATE.json', 'SOURCE_COMMIT.txt', 'VERSION.txt',
    'LICENSE', 'THIRD_PARTY_NOTICES.md', 'LICENSES.tar.gz', 'RELEASE_NOTES.txt', 'SOURCE_ARCHIVE_URL.txt', 'SHA256SUMS.txt',
  ].sort());
  assert.deepEqual(bundle, generate(meta));
  assert.equal(bundle.get('SOURCE_COMMIT.txt').toString(), android + '\n');
  assert.equal(JSON.parse(bundle.get('CANDIDATE.json')).cloud, input.cloud_sha);
  assert.equal(JSON.parse(bundle.get('CANDIDATE.json')).reviewSha256, meta.reviewSha256);
  assert.throws(() => generate({ ...meta, reviewSha256: undefined }));
  assert.notDeepEqual(generate({ ...meta, reviewSha256: sha256('另一份审阅') }).get('SHA256SUMS.txt'), checksums);
  assert.equal(JSON.parse(bundle.get('CANDIDATE.json')).apkSha256, accepted.apk_sha256);
  assert.equal(bundle.get('RELEASE_NOTES.txt').toString(), notes);
  const lines = checksums.toString().trimEnd().split('\n');
  assert.equal(lines.length, bundle.size - 1);
  for (const [filename, bytes] of bundle) {
    if (filename !== 'SHA256SUMS.txt') assert.ok(lines.includes(sha256(bytes) + '  ' + filename));
  }
  assert.notDeepEqual(generate({ ...meta, cloud: android }).get('SHA256SUMS.txt'), checksums);
  assert.throws(() => generate(meta, { ...previous, cert: sha256('替换证书') }));
});

test('生产、同包、证据、编号等签收输入缺一不可', () => {
  for (const field of Object.keys(accepted)) assert.throws(() => acceptance({ ...accepted, [field]: undefined }));
  for (const fields of [
    { accepted: 'true' }, { cloud_verified: false }, { draft_id: '../23' }, { candidate_run_id: '0' },
    { evidence_sha256: accepted.apk_sha256 }, { apk_sha256: '0'.repeat(64) },
  ]) assert.throws(() => acceptance({ ...accepted, ...fields }));
});

test('签名前必须明确确认两人已交叉审阅，不把缺省值或字符串当作通过', () => {
  for (const value of [false, undefined, null, 'true', 1]) {
    assert.throws(() => requireCrossReview({ cross_reviewed: value }), /交叉审阅/);
  }
  requireCrossReview({ cross_reviewed: true });
});

function fixture(assemble) {
  const bot = { login: 'github-actions[bot]' };
  const repo = { full_name: repository };
  const run = {
    id: 51, run_attempt: 1, path: candidatePath, event: 'workflow_dispatch',
    head_sha: android, head_branch: 'main', repository: repo, head_repository: repo,
    status: 'completed', conclusion: 'success', created_at: new Date().toISOString(),
  };
  const archive = archiveFixture(meta, { run: 51, draft: 23, apk: accepted.apk_sha256, sums: accepted.sums_sha256 });
  const candidateFiles = assemble ? assemble(archive.reviewHash()) : files;
  const sums = sha256(candidateFiles.get('SHA256SUMS.txt'));
  archive.report.final.sumsSha256 = sums;
  archive.report.second.sumsSha256 = sums;
  const draft = {
    id: 23, draft: true, prerelease: false, tag_name: meta.tag, target_commitish: android,
    name: meta.title, body: notes, author: bot,
    assets: [...candidateFiles].map(([filename, bytes], i) => ({
      id: i + 1, uploader: bot, name: filename, digest: 'sha256:' + sha256(bytes), size: bytes.length, state: 'uploaded',
    })),
  };
  const ref = { ref: 'refs/tags/' + meta.tag, object: { type: 'commit', sha: android } };
  const writes = [];
  const reads = [];
  const handlers = {
    async api(path, options = {}) {
      if (options.method) {
        writes.push([options.method, path, options.json]);
        if (path === '/git/refs') return structuredClone(ref);
        if (path === '/releases/23') draft.draft = false;
        else assert.fail('意外的写操作');
      }
      if (path === '/actions/runs/51') return structuredClone(run);
      if (path === '/releases/23') return structuredClone(draft);
      if (path === '/git/ref/tags/' + meta.tag) return structuredClone(ref);
      return archive.read(path);
    },
    async checkGate(snapshot) {
      assert.equal(snapshot, meta);
    },
    async downloadAsset(asset, anonymous = false) {
      reads.push([asset.name, anonymous]);
      return candidateFiles.get(asset.name);
    },
    async verifyApk(bytes, reviewSha256) {
      assert.equal(reviewSha256, archive.reviewHash());
      assert.deepEqual(bytes, files.get(name));
      return assemble ? assemble(reviewSha256) : files;
    },
  };
  const evidence_sha256 = archive.reportHash();
  const execute = (overrides = {}) => promote(meta, acceptance({ ...accepted, sums_sha256: sums, evidence_sha256, ...overrides }), handlers);
  return { run, draft, ref, handlers, writes, reads, execute, archive };
}

test('只新建冻结标签和公开原草稿，逐件读回并匿名重下原 APK', async () => {
  const f = fixture();
  await f.execute();
  assert.deepEqual(f.writes, [
    ['POST', '/git/refs', { ref: f.ref.ref, sha: android }],
    ['PATCH', '/releases/23', { draft: false, make_latest: 'true' }],
  ]);
  assert.deepEqual(f.reads, [...files.keys()].map(key => [key, false]).concat([[name, true]]));
});

test('冻结提交和同包证据仍一致时，超过七天也应完整复验并可放行', async () => {
  const f = fixture();
  f.run.created_at = new Date(0).toISOString();
  await f.execute();
  assert.equal(f.writes.length, 2);
  assert.deepEqual(f.reads.at(-1), [name, true]);
});

test('候选来源伪造、重跑、失败、附件漂移或签收不符均保持零写入', async () => {
  for (const tamper of [
    f => { f.run.path = '.github/workflows/android-ci.yml'; },
    f => { f.run.head_sha = input.cloud_sha; }, f => { f.run.event = 'pull_request'; },
    f => { f.run.head_repository = { full_name: 'fork/test' }; }, f => { f.run.run_attempt = 2; },
    f => { f.run.conclusion = 'failure'; },
    f => { f.draft.draft = false; }, f => { f.draft.target_commitish = input.cloud_sha; },
    f => { f.draft.body = '篡改'; }, f => { f.draft.assets.splice(1, 1); },
    f => { f.draft.assets.push({ name: 'debug.apk' }); }, f => { f.draft.assets[1].state = 'starter'; },
    f => { f.draft.assets[1].digest = 'sha256:' + sha256('被替换'); },
    f => { f.handlers.downloadAsset = async () => Buffer.from('下载被替换'); },
    f => { f.handlers.verifyApk = async () => { throw new Error('验签未通过'); }; },
  ]) {
    const f = fixture();
    tamper(f);
    await assert.rejects(f.execute());
    assert.deepEqual(f.writes, []);
  }
  for (const field of ['apk_sha256', 'sums_sha256', 'evidence_sha256']) {
    const f = fixture();
    await assert.rejects(f.execute({ [field]: sha256('其他版本') }));
    assert.deepEqual(f.writes, []);
  }
});

test('签收后附件被同名替换即停止，建标冲突或指向异常绝不公开', async () => {
  for (const phase of ['验后', '建标冲突', '建标后', '指向错误']) {
    const f = fixture();
    const original = f.handlers.api;
    let draftReads = 0;
    f.handlers.api = async (path, options) => {
      if (path === '/releases/23' && ++draftReads === 2 && phase === '验后') f.draft.assets[0].id += 8;
      if (path === '/git/refs' && phase === '建标冲突') throw new Error('标签已存在');
      const result = await original(path, options);
      if (path === '/git/refs' && phase === '建标后') f.draft.assets[0].id += 8;
      if (path === '/git/refs' && phase === '指向错误') f.ref.object.sha = input.cloud_sha;
      return result;
    };
    await assert.rejects(f.execute());
    assert.equal(f.draft.draft, true);
    assert.equal(f.writes.length, ['验后', '建标冲突'].includes(phase) ? 0 : 1);
  }
});

test('公开回读不一致须报告失败，不重复写入、不尝试覆盖', async () => {
  const f = fixture();
  const read = f.handlers.downloadAsset;
  f.handlers.downloadAsset = (asset, anonymous) => anonymous ? Buffer.from('公开内容不符') : read(asset);
  await assert.rejects(f.execute(), /摘要/);
  assert.equal(f.writes.length, 2);
});

test('放行前重读归档，双审、部署或同包证据有误不得写标签', async () => {
  for (const edit of [
    a => { a.report.deployment.releaseCommit = android; },
    a => { a.report.second.apkSha256 = sha256('另一份安装包'); },
    a => { a.reviews.reviews[0].executor = a.reviews.implementers[0]; },
  ]) {
    const f = fixture();
    edit(f.archive);
    await assert.rejects(f.execute({ evidence_sha256: f.archive.reportHash() }));
    assert.deepEqual(f.writes, []);
  }
});

test('制品核对期间或建标后签收记录改变即停止，不公开也不覆盖', async () => {
  for (const afterTag of [false, true]) {
    const f = fixture();
    const original = f.handlers.api;
    let checked = 0;
    f.handlers.api = async (path, options) => {
      if (path.includes('/acceptance.json?') && ++checked === (afterTag ? 3 : 2)) {
        f.archive.report.second.notes = '归档已换版';
      }
      return original(path, options);
    };
    await assert.rejects(f.execute(), /摘要不匹配/);
    assert.equal(f.draft.draft, true);
    assert.equal(f.writes.length, afterTag ? 1 : 0);
  }
});

test('归档改成另一份合格双审后，即使重算签收摘要也不能沿用旧包清单', async () => {
  const previous = { tag: 'v1.2.2', cert: sha256('合成上版证书') };
  const assemble = reviewSha256 => evidenceFiles({ ...meta, reviewSha256 }, files.get(name), 51,
    previous, 'Signer #1 certificate SHA-256 digest: ' + previous.cert + '\n', 'android.permission.INTERNET');
  const valid = fixture(assemble);
  await valid.execute();
  assert.equal(valid.writes.length, 2);

  const f = fixture(assemble);
  f.archive.reviews.reviews[0].notes = '换成另一次复核结论';
  const { report } = f.archive;
  report.reviewSha256 = report.final.reviewSha256 = report.second.reviewSha256 = f.archive.reviewHash();
  await assert.rejects(f.execute({ evidence_sha256: f.archive.reportHash() }), /摘要不匹配/);
  assert.deepEqual(f.writes, []);
});

test('建标后最后一次复核发现主线或 Cloud 变化则草稿保持私有', async () => {
  const f = fixture();
  const phases = [];
  f.handlers.checkGate = async (_, { tagged }) => {
    phases.push(tagged);
    if (tagged) throw new Error('冻结主线已改变');
  };
  await assert.rejects(f.execute(), /冻结主线已改变/);
  assert.deepEqual(phases, [false, false, true]);
  assert.deepEqual(f.writes.map(([method]) => method), ['POST']);
  assert.equal(f.draft.draft, true);
});
