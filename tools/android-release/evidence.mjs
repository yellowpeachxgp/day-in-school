import { requireDigest, requireThat, sha256 } from './policy.mjs';

// 归档只读。先将本仓分支解析为完整提交，两份记录必须来自同一棵树。
// 不接受外部网址、调用者提供的文件路径或在运行器上执行归档内容。
async function archiveReader(meta, request) {
  const branch = meta.archiveBranch;
  requireThat(typeof branch === 'string' && branch.length <= 200 && !branch.includes('..') &&
    branch.split('/').every(part => /^[a-zA-Z0-9_-][a-zA-Z0-9_.-]*$/.test(part)),
    '请提供本仓验收归档分支');
  const ref = await request('/git/ref/heads/' + branch);
  const commit = ref.object?.sha;
  requireThat(ref.ref === 'refs/heads/' + branch && ref.object?.type === 'commit' &&
    typeof commit === 'string' && /^[a-f0-9]{40}$/.test(commit), '无法锁定验收归档提交');
  async function read(file, digest) {
    const path = 'task-notes/campus/acceptance/' + meta.tag + '/' + file;
    const item = await request('/contents/' + path + '?ref=' + commit);
    requireThat(item.type === 'file' && item.path === path && item.encoding === 'base64' &&
      typeof item.content === 'string' && item.size > 0 && item.size <= 1024 * 1024, '验收归档文件不可用');
    const bytes = Buffer.from(item.content, 'base64');
    requireThat(bytes.length === item.size, '归档读取不完整');
    requireDigest(sha256(bytes), digest);
    try {
      return JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(bytes));
    } catch {
      throw new Error('验收归档格式无效');
    }
  }
  return { commit, read };
}

function requirePair(record, meta) {
  requireThat(record?.tag === meta.tag && record.android === meta.android && record.cloud === meta.cloud,
    '验收记录与版本或冻结的双仓提交不符');
}

function identity(id) {
  // 仅使用稳定的脱敏编号，禁止借大小写或首尾空白重复计人。
  requireThat(typeof id === 'string' && id.length <= 128 &&
    id.split('/').every(part => /^[A-Za-z0-9][A-Za-z0-9._-]*$/.test(part)),
    '缺少可追溯的人员或记录编号');
  return id.toLowerCase();
}

function requireRecord(record, meta, seen) {
  requirePair(record, meta);
  const id = identity(record.recordId);
  requireThat(!seen.has(id) && record.acceptanceOutcome === 'pass' &&
    Array.isArray(record.blockers) && record.blockers.length === 0 &&
    typeof record.notes === 'string' && record.notes.trim(), '归档记录重复、缺审阅依据或仍有阻断');
  seen.add(id);
  return identity(record.executor);
}

function requireIndependent(records, meta, implementers, seen) {
  requireThat(Array.isArray(records) && records.length >= 2, '缺少两位独立复核人的归档');
  const people = new Set(implementers);
  for (const record of records) {
    const person = requireRecord(record, meta, seen);
    requireThat(!people.has(person), '参与实现者或同一人不能重复签收');
    people.add(person);
  }
}

function requireReviews(document, meta, seen) {
  requirePair(document, meta);
  requireThat(document.schemaVersion === 'cis-release-reviews/v1' &&
    Array.isArray(document.implementers) && document.implementers.length > 0, '缺少 D9 实现人员清单');
  const implementers = document.implementers.map(identity);
  requireIndependent(document.reviews, meta, implementers, seen);
  return implementers;
}

export async function verifySigningReviews(meta, digest, request) {
  const archive = await archiveReader(meta, request);
  requireReviews(await archive.read('reviews.json', digest), meta, new Set());
  return archive.commit;
}

function requireSamePackage(record, ticket, reviewSha256) {
  requireThat(record.candidateRunId === ticket.run && record.draftId === ticket.draft &&
    record.reviewSha256 === reviewSha256, '签收记录与候选运行、草稿或双审归档不符');
  requireDigest(record.apkSha256, ticket.apk);
  requireDigest(record.sumsSha256, ticket.sums);
}

export async function verifyAcceptance(meta, ticket, request) {
  const archive = await archiveReader(meta, request);
  const report = await archive.read('acceptance.json', ticket.evidence);
  requirePair(report, meta);
  requireThat(report.schemaVersion === 'cis-release-acceptance/v1', '签收记录版本无效');
  const seen = new Set();
  const reviews = await archive.read('reviews.json', report.reviewSha256);
  const implementers = requireReviews(reviews, meta, seen);

  const { final, second, deployment } = report;
  requireIndependent([final, second], meta, implementers, seen);
  for (const record of [final, second]) requireSamePackage(record, ticket, report.reviewSha256);
  requireThat(final.stage === 'F' && second.stage === 'F2' && second.reviewedRecordId === final.recordId &&
    final.freshInstall === true && final.upgrade === true && final.regression === true &&
    final.permissionsAndPrivacy === true && second.allEvidenceReviewed === true &&
    second.allHighRiskRetested === true && Number.isSafeInteger(final.applicable) && final.applicable > 0 &&
    final.passed === final.applicable && Number.isSafeInteger(second.retested) &&
    second.retested >= Math.ceil(final.applicable / 5) && second.retested <= final.applicable,
    '缺少完整同包验收或 F2 独立复核');

  // 生产侧由既有发布负责人核验。健康接口的应用版本不能代替实际部署提交。
  requireRecord(deployment, meta, seen);
  requireThat(deployment.service === 'cloud-in-school' && deployment.target === 'production' &&
    deployment.releaseCommit === meta.cloud && deployment.health === true && deployment.ready === true &&
    deployment.publicReadback === true && deployment.rollbackVerified === true,
    '国内 Cloud 部署回读与冻结提交不一致或未完成核验');
  return { commit: archive.commit, reviewSha256: report.reviewSha256 };
}
