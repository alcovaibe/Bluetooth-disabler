import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const REPO = 'alcovaibe/Bluetooth-disabler';
const API = 'https://api.github.com/repos/' + REPO;
const apk = asset => /\.apk$/i.test(asset.name) && asset.state === 'uploaded';

export function checkLatest(latest, manifest) {
  if (latest.id !== manifest.latest.id || latest.tag_name !== manifest.latest.tag ||
      latest.draft || latest.prerelease || !latest.assets.some(apk)) {
    throw new Error('Latest changed or has no uploaded APK; refresh the reviewed manifest first');
  }
}

export function planCleanup(releases, latest, manifest) {
  checkLatest(latest, manifest);
  const known = new Map(manifest.releases.map(release => [release.id, release]));
  const plan = [];
  for (const release of releases) {
    if (release.draft || release.id === latest.id) continue;
    const record = known.get(release.id);
    if (!record || record.tag !== release.tag_name || record.draft !== false) {
      throw new Error('Unreviewed release: ' + release.tag_name);
    }
    if (release.immutable && release.assets.length) throw new Error('Immutable release: ' + release.tag_name);
    const expected = new Map(record.assets.map(asset => [asset.id, asset]));
    for (const asset of release.assets) {
      const snapshot = expected.get(asset.id);
      if (!snapshot || snapshot.name !== asset.name || snapshot.size !== asset.size || snapshot.state !== asset.state) {
        throw new Error('Unreviewed asset: ' + release.tag_name + '/' + asset.name);
      }
      if (apk(asset) && snapshot.download_count !== asset.download_count) {
        throw new Error('APK downloads changed: ' + release.tag_name + '/' + asset.name + '; refresh the archive before deleting');
      }
      plan.push({ releaseId: release.id, tag: release.tag_name, asset });
    }
  }
  for (const record of manifest.releases) {
    if (!releases.some(release => release.id === record.id && !release.draft)) {
      throw new Error('Reviewed release missing or unpublished: ' + record.tag);
    }
  }
  return plan;
}

export async function cleanup(api, manifest, { apply = false, log = console.log } = {}) {
  const latest = await api('/releases/latest');
  const releases = [];
  for (let page = 1; page <= 100; page++) {
    const batch = await api('/releases?per_page=100&page=' + page);
    if (!Array.isArray(batch)) throw new Error('Invalid release list');
    releases.push(...batch);
    if (batch.length < 100) break;
    if (page === 100) throw new Error('Incomplete release list');
  }
  const plan = planCleanup(releases, latest, manifest);
  log((apply ? 'Deleting' : 'Would delete') + ' ' + plan.length + ' release assets; retaining Latest and drafts');
  for (const item of plan) log(item.tag + ': ' + item.asset.name + ' (' + item.asset.size + ' bytes)');
  if (!apply) return plan;
  for (const item of plan) {
    // Recheck the stable release and the exact asset immediately before each
    // irreversible deletion. Never call DELETE on a release or a tag.
    checkLatest(await api('/releases/latest'), manifest);
    const release = await api('/releases/' + item.releaseId);
    if (release.id !== item.releaseId || release.tag_name !== item.tag || release.draft || release.immutable ||
        release.id === manifest.latest.id) throw new Error('Release changed: ' + item.tag);
    const current = release.assets.find(asset => asset.id === item.asset.id);
    if (!current) continue; // Already removed; safe to resume.
    if (current.name !== item.asset.name || current.size !== item.asset.size || current.state !== item.asset.state ||
        (apk(current) && current.download_count !== item.asset.download_count)) {
      throw new Error('Asset changed before deletion: ' + item.tag + '/' + current.name);
    }
    await api('/releases/assets/' + current.id, 'DELETE');
  }
  // Confirm all reviewed published releases are empty and Latest is still protected.
  checkLatest(await api('/releases/latest'), manifest);
  for (const record of manifest.releases) {
    const release = await api('/releases/' + record.id);
    if (release.id !== record.id || release.tag_name !== record.tag || release.draft || release.assets.length) {
      throw new Error('Cleanup verification failed: ' + record.tag);
    }
  }
  log('Verified: reviewed releases remain present with no uploaded assets.');
  return plan;
}

async function githubApi(endpoint, method = 'GET') {
  const token = process.env.GITHUB_TOKEN;
  if (!token || process.env.GITHUB_REPOSITORY !== REPO || process.env.GITHUB_REF !== 'refs/heads/main') {
    throw new Error('Cleanup is restricted to the original repository main branch');
  }
  const response = await fetch(API + endpoint, {
    method,
    headers: {
      Authorization: 'Bearer ' + token,
      Accept: 'application/vnd.github+json',
      'X-GitHub-Api-Version': '2022-11-28',
      'User-Agent': 'BluetoothDisable-release-cleanup',
    },
    redirect: 'error',
    signal: AbortSignal.timeout(20000),
  });
  if (!response.ok) throw new Error(method + ' ' + endpoint + ': HTTP ' + response.status);
  if (method === 'DELETE') {
    if (response.status !== 204) throw new Error('Unexpected DELETE status: ' + response.status);
    return;
  }
  return response.json();
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const manifest = JSON.parse(await readFile(new URL('./retired-release-assets.json', import.meta.url), 'utf8'));
  await cleanup(githubApi, manifest, { apply: process.argv.includes('--apply') });
}
