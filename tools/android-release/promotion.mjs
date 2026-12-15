import {
  apkName, candidatePath, positiveId, repository, requireAssets, requireDigest, requireThat, sha256,
} from './policy.mjs';

export function acceptance(input) {
  requireThat(input.accepted === true && input.cloud_verified === true, '缺少同包验收或国内服务生产核验确认');
  const hashes = [input.apk_sha256, input.sums_sha256, input.evidence_sha256];
  requireThat(new Set(hashes).size === 3 && hashes.every(h => typeof h === 'string' &&
    /^[a-f0-9]{64}$/.test(h) && !/^([a-f0-9])\1+$/.test(h)), '请输入独立核验的三个有效摘要');
  return {
    run: positiveId(input.candidate_run_id), draft: positiveId(input.draft_id),
    apk: input.apk_sha256, sums: input.sums_sha256, evidence: input.evidence_sha256,
  };
}

export function requireCandidate(run, ticket, meta, now = Date.now()) {
  const age = now - Date.parse(run.created_at);
  requireThat(run.id === ticket.run && run.path === candidatePath && run.event === 'workflow_dispatch' &&
    run.run_attempt === 1 && run.repository?.full_name === repository && run.head_repository?.full_name === repository &&
    run.head_branch === 'main' && run.head_sha === meta.android &&
    run.status === 'completed' && run.conclusion === 'success' && age >= 0 && age < 7 * 86400000,
    '候选来源、结论或有效期不符，须重新签名并复验');
}

function requireTag(ref, meta) {
  requireThat(ref.ref === 'refs/tags/' + meta.tag && ref.object?.type === 'commit' && ref.object.sha === meta.android,
    '标签指向异常，停止发行并人工核对');
}

// 仅下载固定草稿编号中的原始字节。第一次写远端之前完成所有签收检查。
// 建标与公开不是原子事务。中途失败须保留现场核查，禁止自动重试、覆盖标签或补传附件。
export async function promote(meta, ticket, { api, downloadAsset, checkGate, verifyApk }) {
  const releasePath = '/releases/' + ticket.draft;
  const tagPath = '/git/ref/tags/' + meta.tag;
  const name = apkName(meta.tag);
  const gate = async () => {
    await checkGate(meta, 'android-publish');
    requireCandidate(await api('/actions/runs/' + ticket.run), ticket, meta);
  };
  await gate();
  const draft = await api(releasePath);
  requireThat(draft.id === ticket.draft && draft.draft === true && draft.tag_name === meta.tag &&
    draft.target_commitish === meta.android, '目标不是指定的未发布草稿');
  const apkAsset = draft.assets.find(asset => asset.name === name);
  requireThat(apkAsset && apkAsset.digest === 'sha256:' + ticket.apk, '草稿缺少已验安装包');
  const apk = await downloadAsset(apkAsset);
  requireDigest(sha256(apk), ticket.apk);
  const files = await verifyApk(apk);
  requireDigest(sha256(files.get('SHA256SUMS.txt')), ticket.sums);
  const assets = requireAssets(draft, meta, files, true);
  for (const [filename, asset] of assets) {
    if (filename !== name) {
      requireDigest(sha256(await downloadAsset(asset)), sha256(files.get(filename)));
    }
  }

  const recheck = async (isDraft, anonymous = false) => {
    const current = await api(releasePath, { anonymous });
    requireThat(current.id === ticket.draft, '发行编号变化');
    const checked = requireAssets(current, meta, files, isDraft);
    for (const [filename, asset] of checked) {
      requireThat(asset.id === assets.get(filename).id, '附件已替换，须重新验收');
    }
  };

  await gate();
  await recheck(true);
  const ref = await api('/git/refs', {
    method: 'POST', json: { ref: 'refs/tags/' + meta.tag, sha: meta.android },
  });
  requireTag(ref, meta);
  await recheck(true);
  requireTag(await api(tagPath), meta);
  await api(releasePath, { method: 'PATCH', json: { draft: false, make_latest: 'true' } });

  // 不带凭据从公开入口重新下载，独立验收人仍须复核安装与更新入口。
  requireTag(await api(tagPath, { anonymous: true }), meta);
  await recheck(false, true);
  requireDigest(sha256(await downloadAsset(apkAsset, true)), ticket.apk);
}
