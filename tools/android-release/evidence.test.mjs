import assert from 'node:assert/strict';
import test from 'node:test';
import { verifyAcceptance, verifySigningReviews } from './evidence.mjs';
import { checkGate } from './github.mjs';
import { cloudRepository, repository, sha256 } from './policy.mjs';
import { archiveFixture } from './test-archive.mjs';

const meta = { tag: 'v1.2.3', android: 'a'.repeat(40), cloud: 'b'.repeat(40), archiveBranch: 'acc/synthetic' };
const ticket = { run: 51, draft: 23, apk: sha256('合成包'), sums: sha256('合成清单') };
const other = 'd'.repeat(40);
const archive = () => archiveFixture(meta, ticket);
const verify = (a, evidence = a.reportHash(), read = a.read) =>
  verifyAcceptance(meta, { ...ticket, evidence }, read);

test('签名前逐项核对 D9，终验与复核可复用未参与实现的两位审阅人', async () => {
  const a = archive();
  assert.equal(await verifySigningReviews(meta, a.reviewHash(), a.read), a.commit);
  a.report.final.executor = a.reviews.reviews[0].executor;
  a.report.second.executor = a.reviews.reviews[1].executor;
  assert.deepEqual(await verify(a), { commit: a.commit, reviewSha256: a.reviewHash() });
});

test('即使重算摘要也拒绝单审、自审、别名大小写重复、记录复用、未决项和对错提交', async () => {
  for (const change of [
    d => d.reviews.pop(), d => { d.implementers = []; },
    d => { d.tag = 'v1.2.4'; }, d => { d.cloud = other; },
    d => { d.reviews[0].android = other; }, d => { d.reviews[1].cloud = other; },
    d => { d.reviews[1].recordId = d.reviews[0].recordId; },
    d => { d.reviews[0].executor = d.implementers[0]; },
    d => { d.reviews[1].executor = d.reviews[0].executor.toUpperCase(); },
    d => { d.reviews[1].acceptanceOutcome = 'blocked'; }, d => d.reviews[1].blockers.push('未关闭'),
    d => { d.reviews[1].notes = '  '; }, d => { delete d.reviews[0].blockers; },
  ]) {
    const a = archive();
    change(a.reviews);
    await assert.rejects(verifySigningReviews(meta, a.reviewHash(), a.read), undefined, String(change));
  }
});

test('拒绝换包、跨草稿、错版部署、缺少同包验收和复核不足，不能靠新摘要放行', async () => {
  for (const edit of [
    r => { r.schemaVersion = '旧版'; }, r => { r.android = other; }, r => { r.cloud = other; },
    r => { r.reviewSha256 = sha256('未归档'); }, r => { delete r.deployment; },
    r => { r.deployment.releaseCommit = other; }, r => { r.deployment.cloud = other; },
    r => { r.deployment.target = 'staging'; }, r => { r.deployment.service = '其他服务'; },
    r => { r.deployment.acceptanceOutcome = 'fail'; },
    ...['health', 'ready', 'publicReadback', 'rollbackVerified'].map(k => r => { r.deployment[k] = false; }),
    r => { r.second.executor = r.final.executor; }, r => { r.second.executor = 'fixture-author'; },
    r => { r.second.reviewedRecordId = 'other'; }, r => { r.second.recordId = 'r1'; },
    r => { r.final.applicable = 0; r.final.passed = 0; }, r => { r.final.passed = 10; },
    r => { r.second.retested = 2; }, r => { r.second.retested = 12; },
    r => { r.second.allHighRiskRetested = false; }, r => { r.second.allEvidenceReviewed = false; },
    ...['upgrade', 'regression', 'freshInstall', 'permissionsAndPrivacy'].map(k => r => { delete r.final[k]; }),
    ...['final', 'second'].flatMap(stage => [
      r => { r[stage].android = other; }, r => { r[stage].cloud = other; },
      r => { r[stage].apkSha256 = sha256('另一次构建'); }, r => { r[stage].sumsSha256 = ticket.apk; },
      r => { r[stage].draftId++; }, r => { r[stage].candidateRunId++; },
      r => { r[stage].reviewSha256 = sha256('另一轮双审'); }, r => { r[stage].acceptanceOutcome = 'not-run'; },
    ]),
  ]) {
    const a = archive();
    edit(a.report);
    await assert.rejects(verify(a), undefined, String(edit));
  }
});

test('归档须在本仓，固定提交读原始字节，拒绝路径混淆、重写、缺件和截断', async () => {
  const a = archive();
  const digest = a.reportHash();
  for (const branch of [undefined, 'acc/../main', 'acc/other?ref=main', '/main', 'a//b']) {
    await assert.rejects(verifySigningReviews({ ...meta, archiveBranch: branch }, a.reviewHash(), a.read), /归档分支/);
  }
  for (const mutate of [
    o => { o.encoding = 'none'; }, o => { o.path = 'other'; }, o => { o.size++; },
    o => { o.type = 'dir'; }, o => { o.content = ''; },
  ]) {
    await assert.rejects(verify(a, digest, async path => {
      const result = await a.read(path);
      if (path.startsWith('/contents/')) mutate(result);
      return result;
    }));
  }
  a.report.deployment.notes = '被替换';
  await assert.rejects(verify(a, digest), /摘要不匹配/);
  a.reviews.reviews[0].notes = '另一次审阅';
  await assert.rejects(verify(a), /摘要不匹配/);
});

test('双仓分别核主线、工作流与推送事件，禁止替用其他提交、失败或跳过的运行', async () => {
  function client(repo, filename, sha, change = {}) {
    return async path => {
      if (path === '/git/ref/tags/' + meta.tag) return null;
      if (path === '/git/ref/heads/main') {
        return { ref: 'refs/heads/main', object: { type: 'commit', sha: change.head ?? sha } };
      }
      assert.equal(path, '/actions/workflows/' + filename + '/runs?event=push&branch=main&head_sha=' + sha);
      const source = { full_name: repo };
      return { workflow_runs: [{
        repository: source, head_repository: source, head_branch: 'main', event: 'push',
        path: '.github/workflows/' + filename, head_sha: sha, status: 'completed', conclusion: 'success',
        ...change,
      }] };
    };
  }
  const run = (day, cloud) => checkGate(meta, {
    request: client(repository, 'android-ci.yml', meta.android, day),
    cloud: client(cloudRepository, 'ci.yml', meta.cloud, cloud), env: { GITHUB_RUN_ID: '51' },
  });
  assert.equal(await run(), 51);
  for (const change of [
    { head: other }, { head_sha: other }, { event: 'pull_request' }, { head_branch: 'other' },
    { path: 'other.yml' }, { conclusion: 'cancelled' }, { conclusion: 'skipped' },
    { head_repository: { full_name: 'other/repo' } }, { status: 'in_progress' },
  ]) {
    await assert.rejects(run(change));
    await assert.rejects(run(undefined, change));
  }
  const request = client(repository, 'android-ci.yml', meta.android);
  await assert.rejects(checkGate(meta, {
    request: path => path.includes('/tags/') ? {} : request(path),
    cloud: client(cloudRepository, 'ci.yml', meta.cloud), env: { GITHUB_RUN_ID: '51' },
  }), /标签已存在/);
});
