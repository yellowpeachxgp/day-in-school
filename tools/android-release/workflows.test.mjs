import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import { analyzeYamlSyntax } from '../contract-ci/strict-yaml.mjs';
import { candidatePath } from './policy.mjs';

const read = path => readFileSync(new URL('../../' + path, import.meta.url), 'utf8');
const candidate = read(candidatePath);
const publish = read('.github/workflows/android-release.yml');

function checkFlow(source, first, second) {
  assert.deepEqual(analyzeYamlSyntax(source).errors, []);
  const lines = source.split(/\r?\n/).filter(line => line.trim() && !line.trimStart().startsWith('#'));
  assert.deepEqual(lines.filter(line => /^\S/.test(line)).map(line => line.split(':')[0]),
    ['name', 'run-name', 'on', 'permissions', 'concurrency', 'env', 'jobs']);
  const events = lines.slice(lines.indexOf('on:') + 1, lines.indexOf('permissions:'));
  assert.deepEqual(events.filter(line => /^  \S/.test(line)), ['  workflow_dispatch:']);
  assert.equal(events[1], '    inputs:');
  assert.ok(events.slice(2).every(line => /^      \w+:$|^        (description|required|type|default): /.test(line)));
  const jobs = lines.slice(lines.indexOf('jobs:') + 1);
  assert.deepEqual(jobs.filter(line => /^  \S/.test(line)), ['  ' + first + ':', '  ' + second + ':']);
  assert.match(source, /\npermissions:\n  contents: read\n/);
  assert.match(source, /archive_branch:\n        description: .*\n        type: string\n        required: true/);
  assert.match(source, /group: android-official-release\n  cancel-in-progress: false/);
  assert.match(source, /github\.ref == 'refs\/heads\/main' && github\.sha == inputs\.android_sha/);
  assert.doesNotMatch(source, /continue-on-error|self-hosted|--clobber|\|\| true|softprops\/action-gh-release/);
  assert.equal(lines.filter(line => line.includes('contents: write')).length, 1);
  assert.equal(lines.filter(line => line.trim() === 'persist-credentials: false').length, 2);
  const [before, protectedJob] = source.split('\n  ' + second + ':\n');
  assert.doesNotMatch(before, /contents: write|secrets\./);
  assert.ok(protectedJob.startsWith('    needs: ' + first + '\n'));
  assert.doesNotMatch(source, /^\s*environment\s*:/m);
  assert.match(protectedJob, /contents: write/);
  assert.doesNotMatch(protectedJob, /upload-artifact|\.\/gradlew/);
  for (const line of protectedJob.split('\n').filter(line => line.includes('uses:'))) {
    assert.match(line, /uses: actions\/(checkout|download-artifact)@[0-9a-f]{40}\b/);
  }
  return protectedJob;
}

function checkSigning(source) {
  const signing = checkFlow(source, 'build', 'sign-and-stage');
  assert.match(source, /review_sha256:\n        description: .*\n        type: string\n        required: true/);
  assert.match(source, /cross_reviewed:\n        description: .*D9.*\n        type: boolean\n        required: true\n        default: false/);
  for (const gate of [
    'printVersion', ':core:model:test', ':core:domain:test', ':core:academic-protocols:test',
    ':core:school-packages:test', ':core:academic-plan:test', ':core:selection:test', 'testDebugUnitTest',
    ':app:assembleDebug :app:assembleRelease', 'lintDebug lintRelease',
    'git diff --exit-code HEAD -- core/database/schemas', 'git ls-files --others --exclude-standard core/database/schemas',
    'path: app/build/outputs/apk/release/app-release-unsigned.apk', 'retention-days: 1', 'retention-days: 30',
  ]) assert.ok(source.includes(gate), '丢失质量门禁或制品边界 ' + gate);
  assert.doesNotMatch(source, /app-release\.apk|release\.mjs publish/);
  assert.match(signing, /artifact-ids: .*needs\.build\.outputs\.unsigned_id/);
  const steps = signing.split('\n      - name: ');
  const secretSteps = steps.filter(step => step.includes('secrets.'));
  assert.equal(secretSteps.length, 1);
  assert.doesNotMatch(secretSteps[0], /GH_TOKEN|github\.token|set -x/);
  for (const part of ['umask 077', 'trap ', 'keytool -exportcert', 'previous-cert.sha256', 'apksigner" sign']) {
    assert.ok(secretSteps[0].includes(part));
  }
  assert.ok(signing.indexOf('candidate.mjs preflight') >= 0 &&
    signing.indexOf('candidate.mjs preflight') < signing.indexOf('secrets.') &&
    signing.indexOf('secrets.') < signing.indexOf('candidate.mjs stage'));
  assert.match(signing, /if: always\(\)\n        run: rm -rf/);
}

function checkPublishing(source) {
  const job = checkFlow(source, 'review', 'publish');
  assert.doesNotMatch(source, /secrets\.|SIGNING_|gradle|upload-artifact|candidate\.mjs|apksigner.* sign/);
  assert.match(job, /run: node tools\/android-release\/release\.mjs publish/);
  assert.equal((source.match(/type: boolean\n        default: false/g) ?? []).length, 2);
}

test('受控候选与独立放行均只接受手动主线请求', () => {
  checkSigning(candidate);
  checkPublishing(publish);
  const stage = read('tools/android-release/candidate.mjs');
  assert.match(stage, /draft: true, prerelease: false/);
  assert.match(stage, /requireCrossReview\(input\)/);
  assert.match(stage, /case 'preflight':[\s\S]*?await verifySigningReviews\(meta, meta.reviewSha256, api\)/);
  assert.match(stage, /async function stage\(\)[\s\S]*?await verifySigningReviews[\s\S]*?await api\('\x2freleases'/);
  assert.match(read('tools/android-release/release.mjs'), /await verifyAcceptance\(meta, ticket, api\)/);
  assert.doesNotMatch(read('tools/android-release/github.mjs'), /\/approvals|\/environments/);
  assert.doesNotMatch(stage, /draft: false|PATCH|\/git\/refs/);
});

test('恢复标签触发、签名包上传、移除旧门禁或引入环境依赖都会破坏工作流约束', () => {
  for (const flow of [candidate, publish]) {
    const check = flow === candidate ? checkSigning : checkPublishing;
    assert.throws(() => check(flow.replace('on:\n', 'on:\n  push:\n    tags: ["v*"]\n')));
    assert.throws(() => check(flow.replace('    permissions:', '    environment: blocked\n    permissions:')));
  }
  assert.throws(() => checkSigning(candidate.replace('review_sha256:', 'other_hash:')));
  assert.throws(() => checkPublishing(publish.replace('archive_branch:', 'other_branch:')));
  assert.throws(() => checkSigning(candidate.replace('lintDebug lintRelease', 'lintDebug')));
  assert.throws(() => checkSigning(candidate.replace('app-release-unsigned.apk', 'app-release.apk')));
  assert.throws(() => checkSigning(candidate.replace('candidate.mjs stage', 'release.mjs publish')));
  assert.throws(() => checkSigning(candidate.replace('default: false', 'default: true')));
  assert.throws(() => checkPublishing(publish.replace('default: false', 'default: true')));
});
