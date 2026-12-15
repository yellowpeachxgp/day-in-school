import { appendFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { assetsFor, checkout, previousRelease } from './assets.mjs';
import { api, checkGate, downloadAsset } from './github.mjs';
import { verifyAcceptance } from './evidence.mjs';
import { acceptance, promote, requireCandidate } from './promotion.mjs';

const meta = checkout();
const ticket = acceptance(JSON.parse(process.env.RELEASE_INPUTS));

if (process.argv[2] === 'review') {
  await checkGate(meta);
  const receipt = await verifyAcceptance(meta, ticket, api);
  requireCandidate(await api('/actions/runs/' + ticket.run), ticket, meta);
  appendFileSync(process.env.GITHUB_STEP_SUMMARY, [
    '### 同包发行签收核对',
    '草稿编号 ' + ticket.draft + '，候选运行编号 ' + ticket.run + '，版本 ' + meta.tag,
    'Android 提交 ' + meta.android, 'Cloud 提交 ' + meta.cloud,
    'APK SHA-256 ' + ticket.apk, '校验清单 SHA-256 ' + ticket.sums,
    '归档提交 ' + receipt.commit + '，双审 SHA-256 ' + receipt.reviewSha256,
    '独立签收记录 SHA-256 ' + ticket.evidence,
    '发起人已确认双人交叉审阅、同包验收与生产核验。以下流程将复验草稿和全部附件。',
  ].join('\n\n') + '\n');
} else if (process.argv[2] === 'publish') {
  await promote(meta, ticket, {
    api, checkGate, downloadAsset,
    async verifyApk(apk, reviewSha256) {
      const temp = process.env.RUNNER_TEMP;
      const previous = await previousRelease(meta, temp);
      const file = join(temp, 'signed.apk');
      writeFileSync(file, apk, { flag: 'wx' });
      return assetsFor({ ...meta, reviewSha256 }, file, ticket.run, previous);
    },
  });
  appendFileSync(process.env.GITHUB_STEP_SUMMARY,
    '已公开同一草稿并匿名回读 APK。请独立复核公开附件、签名、安装和应用内更新入口。\n');
} else {
  throw new Error('未知的发行操作');
}
