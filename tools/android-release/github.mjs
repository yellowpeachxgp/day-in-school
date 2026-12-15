import { cloudRepository, positiveId, repository, requireThat, sha256 } from './policy.mjs';

// 只访问固定仓库。下载重定向时不向存储服务转发认证头，不打印响应或临时链接。
export function api(path, options) {
  return requestRepo(repository, path, options);
}

// Cloud 是公开仓库，跨仓只读不转发 Android 工作流授权。
function cloudApi(path) {
  return requestRepo(cloudRepository, path, { anonymous: true });
}

async function requestRepo(repo, path, { method = 'GET', json, upload, download, anonymous, allowMissing } = {}) {
  const host = upload ? 'uploads.github.com' : 'api.github.com';
  const headers = { Accept: download ? 'application/octet-stream' : 'application/vnd.github+json' };
  if (!anonymous) {
    requireThat(process.env.GH_TOKEN, '缺少工作流授权');
    headers.Authorization = 'Bearer ' + process.env.GH_TOKEN;
  }
  if (json || upload) headers['Content-Type'] = upload ? 'application/octet-stream' : 'application/json';
  let result;
  try {
    result = await fetch('https://' + host + '/repos/' + repo + path, {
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

async function checkMain(request, repo, workflow, sha) {
  const branch = await request('/git/ref/heads/main');
  requireThat(branch.ref === 'refs/heads/main' && branch.object.type === 'commit' && branch.object.sha === sha,
    repo + ' 主线已变化，须重新冻结和验收');
  const runs = await request('/actions/workflows/' + workflow + '/runs?event=push&branch=main&head_sha=' + sha);
  const latest = runs.workflow_runs[0];
  requireThat(latest?.repository?.full_name === repo && latest.head_repository?.full_name === repo &&
    latest.path === '.github/workflows/' + workflow && latest.event === 'push' && latest.head_branch === 'main' &&
    latest.head_sha === sha && latest.status === 'completed' && latest.conclusion === 'success',
    repo + ' 冻结提交缺少成功的主线持续集成记录');
}

export async function checkGate(meta, {
  request = api, cloud = cloudApi, env = process.env, tagged = false,
} = {}) {
  const runId = positiveId(env.GITHUB_RUN_ID);
  await checkMain(request, repository, 'android-ci.yml', meta.android);
  await checkMain(cloud, cloudRepository, 'ci.yml', meta.cloud);
  if (!tagged) {
    const existing = await request('/git/ref/tags/' + meta.tag, { allowMissing: true });
    requireThat(existing === null, '目标标签已存在，禁止复用或移动');
  }
  return runId;
}
