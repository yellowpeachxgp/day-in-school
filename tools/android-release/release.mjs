import { appendFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { assetsFor, checkout, previousRelease } from './assets.mjs';
import { api, checkGate, downloadAsset } from './github.mjs';
import { acceptance, promote, requireCandidate } from './promotion.mjs';

const meta = checkout();
const ticket = acceptance(JSON.parse(process.env.RELEASE_INPUTS));

if (process.argv[2] === 'review') {
  requireCandidate(await api('/actions/runs/' + ticket.run), ticket, meta);
  appendFileSync(process.env.GITHUB_STEP_SUMMARY, [
    '### 待独立审批的同包发行',
    '草稿编号 ' + ticket.draft + '，候选运行编号 ' + ticket.run + '，版本 ' + meta.tag,
    'Android 提交 ' + meta.android, 'Cloud 提交 ' + meta.cloud,
    'APK SHA-256 ' + ticket.apk, '校验清单 SHA-256 ' + ticket.sums,
    '独立签收记录 SHA-256 ' + ticket.evidence,
    '发起人已勾选同包验收与生产核验。审批前须核对候选运行摘要和签收原件，确认没有未通过项。',
  ].join('\n\n') + '\n');
} else if (process.argv[2] === 'publish') {
  await promote(meta, ticket, {
    api, checkGate, downloadAsset,
    async verifyApk(apk) {
      const temp = process.env.RUNNER_TEMP;
      const previous = await previousRelease(meta, temp);
      const file = join(temp, 'signed.apk');
      writeFileSync(file, apk, { flag: 'wx' });
      return assetsFor(meta, file, ticket.run, previous);
    },
  });
  appendFileSync(process.env.GITHUB_STEP_SUMMARY,
    '已公开同一草稿并匿名回读 APK。请独立复核公开附件、签名、安装和应用内更新入口。\n');
} else {
  throw new Error('未知的发行操作');
}
