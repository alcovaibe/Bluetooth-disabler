import assert from 'node:assert/strict';
import test from 'node:test';
import { cleanup, planCleanup } from './cleanup-release-assets.mjs';

const asset = (id, name, count = 0) => ({ id, name, download_count: count, size: 10, state: 'uploaded' });
const release = (id, tag, assets, extras = {}) => ({ id, tag_name: tag, assets, draft: false, prerelease: false, ...extras });
const latest = release(3, 'v1.6.3', [asset(30, 'latest.apk', 5)]);
const old = release(2, 'v1.6.2', [asset(20, 'old.apk', 7), asset(21, 'qr.png')]);
const draft = release(4, 'v1.6.4', [asset(40, 'draft.apk')], { draft: true });
const manifest = { latest: { id: 3, tag: 'v1.6.3' }, releases: [{ id: 2, tag: 'v1.6.2', draft: false, assets: old.assets }] };
const quiet = () => {};

test('plans only old published uploaded assets; preserves Latest and draft', () => {
  assert.deepEqual(planCleanup([old, latest, draft], latest, manifest).map(x => x.asset.id), [20, 21]);
  assert.deepEqual(planCleanup([{...old, assets: []}, latest, draft], latest, manifest), []);
});
test('refuses changed Latest, unknown assets, changed counts and immutable releases', () => {
  assert.throws(() => planCleanup([old, latest], {...latest, id: 4}, manifest), /Latest changed/);
  assert.throws(() => planCleanup([{...old, assets: [asset(25, 'other.apk')]}, latest], latest, manifest), /Unreviewed asset/);
  assert.throws(() => planCleanup([{...old, assets: [asset(20, 'old.apk', 8)]}, latest], latest, manifest), /downloads changed/);
  assert.throws(() => planCleanup([{...old, immutable: true}, latest], latest, manifest), /Immutable/);
  assert.throws(() => planCleanup([old, latest, {...draft, draft: false}], latest, manifest), /Unreviewed release/);
});
test('dry run makes no writes; apply deletes exact asset endpoints and verifies', async () => {
  const releases = structuredClone([old, latest, draft]);
  const deletes = [];
  const api = async (endpoint, method = 'GET') => {
    if (method === 'DELETE') {
      deletes.push(endpoint);
      const id = Number(endpoint.split('/').at(-1));
      releases[0].assets = releases[0].assets.filter(a => a.id !== id);
      return;
    }
    if (endpoint === '/releases/latest') return releases[1];
    if (endpoint.startsWith('/releases?')) return releases;
    if (endpoint === '/releases/2') return releases[0];
    throw new Error('Unexpected request: ' + endpoint);
  };
  await cleanup(api, manifest, { log: quiet });
  assert.deepEqual(deletes, []);
  await cleanup(api, manifest, { apply: true, log: quiet });
  assert.deepEqual(deletes, ['/releases/assets/20', '/releases/assets/21']);
  assert.deepEqual(releases[0].assets, []);
  assert.deepEqual(releases[1], latest);
  assert.deepEqual(releases[2], draft);
  await cleanup(api, manifest, { apply: true, log: quiet });
  assert.equal(deletes.length, 2);
});
test('stops before deletion if Latest changes after planning', async () => {
  let latestCalls = 0;
  const api = async (endpoint, method = 'GET') => {
    assert.equal(method, 'GET');
    if (endpoint === '/releases/latest') return ++latestCalls === 1 ? latest : {...latest, id: 4};
    return [old, latest, draft];
  };
  await assert.rejects(cleanup(api, manifest, { apply: true, log: quiet }), /Latest changed/);
});
