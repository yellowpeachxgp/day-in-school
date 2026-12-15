import assert from 'node:assert/strict';
import { sha256 } from './policy.mjs';

// 只为离线测试构造内存应答，不写归档文件，也不提供生成正式签收记录的入口。
export function archiveFixture(meta, ticket) {
  const commit = 'c'.repeat(40);
  const pair = { tag: meta.tag, android: meta.android, cloud: meta.cloud };
  const bytes = obj => Buffer.from(JSON.stringify(obj, null, 2) + '\n');
  const record = (recordId, executor) => ({
    ...pair, recordId, executor, acceptanceOutcome: 'pass', blockers: [], notes: '合成检验记录 ' + recordId,
  });
  const reviews = {
    schemaVersion: 'cis-release-reviews/v1', ...pair, implementers: ['fixture-author'],
    reviews: [record('r1', 'fixture-review-1'), record('r2', 'fixture-review-2')],
  };
  const reviewHash = () => sha256(bytes(reviews));
  const subject = {
    candidateRunId: ticket.run, draftId: ticket.draft, apkSha256: ticket.apk, sumsSha256: ticket.sums,
    reviewSha256: reviewHash(),
  };
  const report = {
    schemaVersion: 'cis-release-acceptance/v1', ...pair, reviewSha256: subject.reviewSha256,
    final: {
      ...record('final', 'fixture-f'), ...subject, stage: 'F',
      freshInstall: true, upgrade: true, regression: true, permissionsAndPrivacy: true,
      applicable: 11, passed: 11,
    },
    second: {
      ...record('second', 'fixture-f2'), ...subject, stage: 'F2', reviewedRecordId: 'final',
      allEvidenceReviewed: true, allHighRiskRetested: true, retested: 3,
    },
    deployment: {
      ...record('deploy', 'fixture-deploy'), service: 'cloud-in-school', target: 'production',
      releaseCommit: meta.cloud, health: true, ready: true, publicReadback: true, rollbackVerified: true,
    },
  };
  const reportHash = () => sha256(bytes(report));
  async function read(path) {
    if (path === '/git/ref/heads/' + meta.archiveBranch) {
      return { ref: 'refs/heads/' + meta.archiveBranch, object: { type: 'commit', sha: commit } };
    }
    const base = 'task-notes/campus/acceptance/' + meta.tag + '/';
    for (const [name, obj] of [['reviews.json', reviews], ['acceptance.json', report]]) {
      if (path !== '/contents/' + base + name + '?ref=' + commit) continue;
      const data = bytes(obj);
      return { path: base + name, content: data.toString('base64'), size: data.length, type: 'file', encoding: 'base64' };
    }
    assert.fail('意外的归档请求');
  }
  return { read, commit, reviews, report, reviewHash, reportHash };
}
