import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { api, downloadAsset } from './github.mjs';
import {
  apkName, frozen, isDigest, packageId, repository, requireDigest, requireThat, requireUpgrade,
  sha256, signingCertificate,
} from './policy.mjs';

function command(binary, ...args) {
  const { PATH, HOME, ANDROID_HOME, JAVA_HOME } = process.env;
  const env = { PATH, HOME, ANDROID_HOME, JAVA_HOME, LANG: 'C.UTF-8', TZ: 'UTC' };
  return execFileSync(binary, args, { env, stdio: ['ignore', 'pipe', 'pipe'], maxBuffer: 16 * 1024 * 1024 });
}

export function checkout() {
  return frozen(process.env, command('git', 'rev-parse', 'HEAD').toString().trim(),
    readFileSync('version.properties', 'utf8'), readFileSync('RELEASE_NOTES.md', 'utf8'));
}

export function versionText(meta) {
  return 'VERSION_NAME=' + meta.version + '\nVERSION_CODE=' + meta.code + '\n';
}

function analyze(file, group, field) {
  const analyzer = join(process.env.ANDROID_HOME, 'cmdline-tools/latest/bin/apkanalyzer');
  return command(analyzer, group, field, file).toString().trim();
}

function inspect(file, field) {
  return analyze(file, 'manifest', field);
}

function signature(file) {
  return command(join(process.env.ANDROID_HOME, 'build-tools/36.0.0/apksigner'),
    'verify', '--verbose', '--print-certs', file).toString();
}

export function verifyManifest(meta, file, query = inspect) {
  requireThat(query(file, 'application-id') === packageId &&
    query(file, 'version-code') === String(meta.code) && query(file, 'version-name') === meta.version &&
    query(file, 'min-sdk') === meta.min && query(file, 'target-sdk') === meta.target &&
    query(file, 'debuggable') === 'false', '安装包身份、版本、系统兼容性或调试状态错误');
}

export async function previousRelease(meta, temp) {
  const previous = await api('/releases/latest');
  const asset = previous.assets.find(a => a.name === apkName(previous.tag_name));
  requireThat(asset, '缺少上个正式版安装包');
  const file = join(temp, 'previous.apk');
  writeFileSync(file, await downloadAsset(asset));
  const cert = signingCertificate(signature(file));
  requireThat(inspect(file, 'application-id') === packageId && inspect(file, 'debuggable') === 'false' &&
    'v' + inspect(file, 'version-name') === previous.tag_name, '上个正式版安装包身份异常');
  requireUpgrade(meta, previous, inspect(file, 'version-code'));
  return { tag: previous.tag_name, cert };
}

// 两端从同一冻结树重建证据，绝不重建、重签或修改 APK。
export function assetsFor(meta, file, runId, previous) {
  const apk = readFileSync(file);
  const report = signature(file);
  verifyManifest(meta, file);
  command(join(process.env.ANDROID_HOME, 'build-tools/36.0.0/zipalign'), '-c', '-P', '16', '4', file);
  const entries = new Set(analyze(file, 'files', 'list').split(/\r?\n/).map(entry => entry.trim()));
  requireThat(['/AndroidManifest.xml', '/resources.arsc', '/classes.dex'].every(path => entries.has(path)),
    '安装包缺少清单、资源或程序文件');
  const manifest = inspect(file, 'print');
  requireThat(/\bandroid:allowBackup="false"/.test(manifest) &&
    /\bandroid:usesCleartextTraffic="false"/.test(manifest), '备份或明文传输保护异常');
  const permissions = inspect(file, 'permissions').split(/\r?\n/).sort().join('\n');
  requireThat(permissions.includes('android.permission.INTERNET'), '权限清单不完整');
  return evidenceFiles(meta, apk, runId, previous, report, permissions);
}

export function evidenceFiles(meta, apk, runId, previous, report, permissions) {
  const cert = signingCertificate(report);
  requireDigest(cert, previous.cert);
  for (const required of ['ExpressAssistant-MIT.txt', 'HAUTPocket-MIT.txt']) {
    requireThat(readFileSync(join('licenses', required)).length > 0, '缺少上游许可证');
  }
  const licenses = command('tar', '--sort=name', '--mtime=@0', '--owner=0', '--group=0', '--numeric-owner',
    '--mode=u+rwX,go+rX,go-w', '-czf', '-', 'licenses');
  requireThat(isDigest(meta.reviewSha256), '缺少双审归档摘要');
  const evidence = {
    reviewSha256: meta.reviewSha256,
    repository, runId, android: meta.android, cloud: meta.cloud, tag: meta.tag, previous: previous.tag,
    packageId, versionCode: meta.code, minSdk: meta.min, targetSdk: meta.target,
    certificateSha256: cert, apkSha256: sha256(apk),
  };
  const files = new Map([
    [apkName(meta.tag), apk],
    ['APK_SIGNATURE.txt', Buffer.from(report)],
    ['APK_PERMISSIONS.txt', Buffer.from(permissions + '\n')],
    ['CANDIDATE.json', Buffer.from(JSON.stringify(evidence, null, 2) + '\n')],
    ['SOURCE_COMMIT.txt', Buffer.from(meta.android + '\n')],
    ['VERSION.txt', Buffer.from(versionText(meta))],
    ['LICENSE', readFileSync('LICENSE')],
    ['THIRD_PARTY_NOTICES.md', readFileSync('THIRD_PARTY_NOTICES.md')],
    ['LICENSES.tar.gz', licenses],
    ['RELEASE_NOTES.txt', Buffer.from(meta.notes)],
    ['SOURCE_ARCHIVE_URL.txt', Buffer.from('https://github.com/' + repository + '/archive/' + meta.android + '.tar.gz\n')],
  ]);
  let sums = '';
  for (const [name, bytes] of files) {
    requireThat(bytes.length > 0, '禁止空附件');
    sums += sha256(bytes) + '  ' + name + '\n';
  }
  files.set('SHA256SUMS.txt', Buffer.from(sums));
  return files;
}
