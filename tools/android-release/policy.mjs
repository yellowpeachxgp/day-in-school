import { createHash } from 'node:crypto';

export const repository = 'yellowpeachxgp/day-in-school';
export const cloudRepository = repository.split('/')[0] + '/cloud-in-school';
export const candidatePath = '.github/workflows/android-release-candidate.yml';
export const packageId = 'cn.edu.haut.campus';
export const sha256 = data => createHash('sha256').update(data).digest('hex');
export const apkName = tag => 'day-in-school-' + tag + '-release.apk';
const versionPattern = /^v(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$/;
const commitPattern = /^[a-f0-9]{40}$/;
const hashPattern = /^[a-f0-9]{64}$/;

export function requireThat(ok, message) {
  if (!ok) throw new Error(message);
}

export function positiveId(id) {
  requireThat(/^[1-9]\d*$/.test(String(id)) && Number.isSafeInteger(Number(id)), '编号无效');
  return Number(id);
}

export function frozen(env, head, properties, notes) {
  const input = JSON.parse(env.RELEASE_INPUTS);
  requireThat(env.GITHUB_EVENT_NAME === 'workflow_dispatch' && env.GITHUB_REF === 'refs/heads/main' &&
    env.GITHUB_REPOSITORY === repository && env.GITHUB_RUN_ATTEMPT === '1', '仅接受本仓主线新发起的手动运行');
  requireThat(typeof input.android_sha === 'string' && commitPattern.test(input.android_sha) &&
    input.android_sha === env.GITHUB_SHA && input.android_sha === head &&
    typeof input.cloud_sha === 'string' && commitPattern.test(input.cloud_sha), '成对冻结提交无效或与检出不符');
  const value = key => {
    const lines = properties.split(/\r?\n/).filter(line => line.startsWith(key + '='));
    const number = lines[0]?.slice(key.length + 1);
    requireThat(lines.length === 1 && /^(0|[1-9]\d*)$/.test(number), '版本配置无效或重复');
    return number;
  };
  const version = ['VERSION_MAJOR', 'VERSION_MINOR', 'VERSION_PATCH'].map(value).join('.');
  const code = positiveId(value('VERSION_BUILD'));
  requireThat(versionPattern.test(input.tag_name) && input.tag_name === 'v' + version &&
    notes.startsWith('## ' + input.tag_name + ' ') && notes.trim().includes('\n'), '版本、标签或更新说明不一致');
  return {
    archiveBranch: input.archive_branch, tag: input.tag_name, android: head, cloud: input.cloud_sha, version, code,
    min: value('MIN_SDK'), target: value('TARGET_SDK'), notes,
    title: '日在校园 ' + input.tag_name + '（Android 12–16）',
  };
}

export function requireUpgrade(meta, previous, oldCode) {
  requireThat(previous.draft === false && previous.prerelease === false && versionPattern.test(previous.tag_name),
    '找不到可信的上一个正式发行版');
  const old = previous.tag_name.slice(1).split('.').map(Number);
  const next = meta.version.split('.').map(Number);
  const changed = old.findIndex((component, i) => component !== next[i]);
  requireThat(changed >= 0 && next[changed] > old[changed] && meta.code > positiveId(oldCode),
    '版本名称和版本号均须高于上一个正式版');
}

// D9 的独立性及审阅结论由主线程核对原件，工作流只记录发起人确认，不代替审阅。
export function requireCrossReview(input) {
  requireThat(input.cross_reviewed === true, '请先完成并归档两人独立交叉审阅');
}

export function signingCertificate(report) {
  const matches = [...report.matchAll(/^Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})\r?$/gim)];
  requireThat(matches.length === 1 && !/CN\s*=\s*Android Debug/i.test(report), '签名证书数量错误或使用调试证书');
  return matches[0][1].toLowerCase();
}

export function isDigest(value) {
  return typeof value === 'string' && hashPattern.test(value);
}

export function requireDigest(actual, expected) {
  requireThat(isDigest(expected) && actual === expected, '制品或签收摘要不匹配');
}

export function requireAssets(release, meta, expected, draft) {
  requireThat(release.draft === draft && release.prerelease === false && release.tag_name === meta.tag &&
    release.target_commitish === meta.android && release.name === meta.title &&
    release.body?.replaceAll('\r\n', '\n').trimEnd() === meta.notes.trimEnd() &&
    release.author?.login === 'github-actions[bot]', '发行身份、状态或说明错误');
  const assets = new Map(release.assets.map(asset => [asset.name, asset]));
  requireThat(assets.size === expected.size && release.assets.length === expected.size, '发行附件缺失、重复或混入额外文件');
  for (const [name, bytes] of expected) {
    const asset = assets.get(name);
    requireThat(asset?.state === 'uploaded' && asset.size === bytes.length && bytes.length > 0 &&
      asset.uploader?.login === 'github-actions[bot]' && asset.digest === 'sha256:' + sha256(bytes),
      '发行附件上传不完整或摘要不一致');
    positiveId(asset.id);
  }
  return assets;
}
