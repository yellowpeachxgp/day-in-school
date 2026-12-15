import { positiveId, repository, requireApproval, requireThat, sha256 } from './policy.mjs';

// 只访问固定仓库。下载重定向时不向存储服务转发认证头，不打印响应或临时链接。
export async function api(path, { method = 'GET', json, upload, download, anonymous, allowMissing } = {}) {
  const host = upload ? 'uploads.github.com' : 'api.github.com';
  const headers = { Accept: download ? 'application/octet-stream' : 'application/vnd.github+json' };
  if (!anonymous) {
    requireThat(process.env.GH_TOKEN, '缺少工作流授权');
    headers.Authorization = 'Bearer ' + process.env.GH_TOKEN;
  }
  if (json || upload) headers['Content-Type'] = upload ? 'application/octet-stream' : 'application/json';
  let result;
  try {
    result = await fetch('https://' + host + '/repos/' + repository + path, {
      method, headers, body: upload ?? JSON.stringify(json), redirect: 'manual',
    });
    if (download && result.status === 302) {
      const url = new URL(result.headers.get('location'));
      requireThat(url.protocol === 'https:' && url.hostname.endsWith('.githubusercontent.com'), '拒绝未知制品地址');
      result = await fetch(url, { redirect: 'error' });
    }
  } catch {
    throw new Error('发行请求失败，请先核对服务端状态');
  }
  if (allowMissing && result.status === 404) return null;
  requireThat(result.ok, '发行接口未成功，状态码 ' + result.status);
  return download ? Buffer.from(await result.arrayBuffer()) : result.json();
}

export async function downloadAsset(asset, anonymous = false) {
  const bytes = await api('/releases/assets/' + positiveId(asset.id), { download: true, anonymous });
  requireThat(asset.state === 'uploaded' && bytes.length > 0 && bytes.length === asset.size &&
    asset.digest === 'sha256:' + sha256(bytes), '下载内容与远端摘要不符');
  return bytes;
}

export async function checkGate(meta, environment, request = api, env = process.env) {
  const runId = positiveId(env.GITHUB_RUN_ID);
  const reviews = await request('/actions/runs/' + runId + '/approvals');
  requireApproval(reviews, environment, env.GITHUB_ACTOR);
  const branch = await request('/git/ref/heads/main');
  requireThat(branch.object.sha === meta.android, '主线已变化，须重新冻结和验收');
  const existing = await request('/git/ref/tags/' + meta.tag, { allowMissing: true });
  requireThat(existing === null, '目标标签已存在，禁止复用或移动');
  const runs = await request('/actions/workflows/android-ci.yml/runs?event=push&branch=main&head_sha=' + meta.android);
  const latest = runs.workflow_runs[0];
  requireThat(latest?.head_sha === meta.android && latest.status === 'completed' && latest.conclusion === 'success',
    '冻结提交缺少成功的主线持续集成记录');
  return runId;
}
