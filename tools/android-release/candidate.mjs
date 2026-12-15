import { appendFileSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { assetsFor, checkout, previousRelease, verifyManifest, versionText } from './assets.mjs';
import { api, checkGate } from './github.mjs';
import { apkName, positiveId, requireAssets, requireDigest, requireThat, sha256 } from './policy.mjs';

const meta = checkout();
const temp = process.env.RUNNER_TEMP;

async function stage() {
  const runId = await checkGate(meta, 'android-signing');
  const previous = await previousRelease(meta, temp);
  const files = assetsFor(meta, join(temp, 'signed.apk'), runId, previous);
  // 只建未公开草稿。失败保留现场，不改写、不补传其他草稿或已发布版本。
  const draft = await api('/releases', {
    method: 'POST',
    json: {
      tag_name: meta.tag, target_commitish: meta.android, draft: true, prerelease: false,
      name: meta.title, body: meta.notes, generate_release_notes: false,
    },
  });
  const id = positiveId(draft.id);
  requireAssets(draft, meta, new Map(), true);
  for (const [name, bytes] of files) {
    await api('/releases/' + id + '/assets?name=' + encodeURIComponent(name), { method: 'POST', upload: bytes });
  }
  const staged = await api('/releases/' + id);
  requireAssets(staged, meta, files, true);
  await checkGate(meta, 'android-signing');
  appendFileSync(process.env.GITHUB_STEP_SUMMARY, [
    '### 待独立验收的签名草稿',
    '草稿编号 ' + id + '，候选运行编号 ' + runId + '，版本 ' + meta.tag,
    'Android 提交 ' + meta.android, 'Cloud 提交 ' + meta.cloud,
    'APK SHA-256 ' + sha256(files.get(apkName(meta.tag))),
    '校验清单 SHA-256 ' + sha256(files.get('SHA256SUMS.txt')),
    '请在七天内下载私有草稿并独立核对以上摘要、证书、资源、权限、隐私、新装和覆盖升级。',
    '待回归、独立复核和国内服务生产核验签收后，方可手动放行同包。过期或重建须重新验收。',
  ].join('\n\n') + '\n');
}

switch (process.argv[2]) {
  case 'version':
    requireThat(readFileSync(join(temp, 'version.txt'), 'utf8') === versionText(meta), '实际构建版本与配置不一致');
    break;
  case 'preflight': {
    await checkGate(meta, 'android-signing');
    const unsigned = join(temp, 'unsigned/app-release-unsigned.apk');
    requireDigest(sha256(readFileSync(unsigned)), process.env.UNSIGNED_SHA256);
    verifyManifest(meta, unsigned);
    const previous = await previousRelease(meta, temp);
    writeFileSync(join(temp, 'previous-cert.sha256'), previous.cert, { flag: 'wx' });
    break;
  }
  case 'stage':
    await stage();
    break;
  default:
    throw new Error('未知的候选操作');
}
