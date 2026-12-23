import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import test from 'node:test';
import deployedWorker, { createWorker } from '../src/worker.mjs';
import { MAX_VALID_SECONDS, validateSettings } from '../src/settings.mjs';
import { readFileSync } from 'node:fs';

const token = 'a'.repeat(43); // Synthetic fixture only; never registered in deployed config.
const hash = createHash('sha256').update(token, 'utf8').digest('hex');
const config = { allowLauncherWithoutDeviceOwner: true, validForSeconds: 900 };
const records = [{ sha256: hash, enabled: true }];
const request = (headers = { Authorization: `Bearer ${token}` }, method = 'GET', suffix = '') =>
  new Request(`https://bluetoothdisable.app/api/test-config${suffix}`, { method, headers });

test('existing APK receives exactly its two expected fields', async () => {
  const response = await createWorker(config, records).fetch(request());
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), config);
});

test('missing, malformed, query-only and unknown tokens are denied', async () => {
  const worker = createWorker(config, records);
  for (const headers of [{}, { Authorization: 'Bearer short' }, { Authorization: 'Basic ignored' },
    { Authorization: `Bearer ${'b'.repeat(43)}` }, { Authorization: `Bearer ${token}, other` }]) {
    const response = await worker.fetch(request(headers));
    assert.equal(response.status, 401);
    assert.deepEqual(await response.json(), { error: 'unauthorized' });
  }
  assert.equal((await worker.fetch(request({}, 'GET', `?token=${token}`))).status, 401);
});

test('existing KV digest is reused as SHA-256 of the token text', async () => {
  const response = await createWorker(config, records).fetch(request(undefined, 'GET', '?refresh=1'));
  assert.equal(response.status, 200);
  assert.notEqual(hash, createHash('sha256').update(Buffer.from(token, 'base64url')).digest('hex'));
});

test('revoked and removed tokens are denied', async () => {
  for (const list of [[], [{ sha256: hash, enabled: false }]]) {
    assert.equal((await createWorker(config, list).fetch(request())).status, 401);
  }
});

test('disabled config never issues a lease; re-deploying changes response', async () => {
  const off = createWorker({ ...config, allowLauncherWithoutDeviceOwner: false }, records);
  assert.deepEqual(await (await off.fetch(request())).json(), {
    allowLauncherWithoutDeviceOwner: false, validForSeconds: 0,
  });
  assert.deepEqual(await (await createWorker({ ...config, validForSeconds: 15 }, records).fetch(request())).json(), {
    allowLauncherWithoutDeviceOwner: true, validForSeconds: 15,
  });
});

test('bad flags, leases and unexpected settings fail closed', async () => {
  for (const value of [null, {}, { ...config, allowLauncherWithoutDeviceOwner: 'true' },
    { ...config, extra: 'private' }, ...[undefined, null, 0, -1, MAX_VALID_SECONDS + 1, 1.5, '900'].map(validForSeconds => ({ ...config, validForSeconds }))]) {
    assert.throws(() => validateSettings(value, records));
    const response = await createWorker(value, records).fetch(request());
    assert.equal(response.status, 503);
    assert.deepEqual(await response.json(), { error: 'unavailable' });
  }
});

test('invalid, duplicate, plaintext and coercible token records cannot be deployed', async () => {
  for (const value of [null, {}, [null], [hash], [{ sha256: hash, enabled: 'true' }],
    [{ sha256: hash.toUpperCase(), enabled: true }], [records[0], records[0]],
    [{ ...records[0], token }], [{ sha256: { toString: () => hash }, enabled: true }]]) {
    assert.throws(() => validateSettings(config, value));
  }
});

test('every response is no-store JSON without CORS, credentials or hashes', async () => {
  const worker = createWorker(config, records);
  for (const req of [request(), request({}), request(undefined, 'POST'), request(undefined, 'GET', '/extra')]) {
    const response = await worker.fetch(req);
    assert.equal(response.headers.get('Cache-Control'), 'private, no-store');
    assert.equal(response.headers.get('X-Content-Type-Options'), 'nosniff');
    assert.match(response.headers.get('Content-Type'), /application\/json/);
    assert.equal(response.headers.get('Access-Control-Allow-Origin'), null);
    const body = await response.text();
    assert.ok(!body.includes(token) && !body.includes(hash));
  }
});

test('only GET is accepted, with no mutation route', async () => {
  const worker = createWorker(config, records);
  for (const method of ['POST', 'PUT', 'DELETE', 'HEAD', 'OPTIONS', 'PATCH']) {
    const response = await worker.fetch(request(undefined, method));
    assert.equal(response.status, 405);
    assert.equal(response.headers.get('Allow'), 'GET');
  }
});

test('unexpected paths, hostnames and schemes never serve config or private files', async () => {
  const worker = createWorker(config, records);
  for (const url of ['https://bluetoothdisable.app/', 'https://bluetoothdisable.app/config/tokens.json',
    'https://bluetoothdisable.app/api/%74est-config', 'https://bluetoothdisable.app/api/test-config/extra',
    'https://bluetoothdisable.app/api/test-config-backup', 'http://bluetoothdisable.app/api/test-config',
    'https://other.example/api/test-config']) {
    const response = await worker.fetch(new Request(url, { headers: { Authorization: `Bearer ${token}` } }));
    assert.equal(response.status, 404);
  }
});

test('deployment owns only the API route, with no website assets or KV dependency', () => {
  const wrangler = JSON.parse(readFileSync(new URL('../wrangler.jsonc', import.meta.url), 'utf8'));
  assert.equal(wrangler.name, 'bluetoothdisable-internal-config');
  assert.equal(wrangler.workers_dev, false);
  assert.equal(wrangler.preview_urls, false);
  assert.equal(wrangler.assets, undefined);
  assert.equal(wrangler.kv_namespaces, undefined);
  assert.deepEqual(wrangler.routes, [{
    pattern: 'https://bluetoothdisable.app/api/test-config*', zone_name: 'bluetoothdisable.app',
  }]);
});

const binding = (settings = config, tokens = records) => ({
  TEST_CONFIG_SETTINGS_JSON: JSON.stringify(settings),
  TEST_CONFIG_TOKENS_JSON: JSON.stringify(tokens),
});

test('deployed entrypoint uses only runtime bindings and has no fallback', async () => {
  assert.equal((await deployedWorker.fetch(request({}), {})).status, 401);
  for (const env of [undefined, {}, { TEST_CONFIG_SETTINGS_JSON: '{}' },
    { ...binding(), TEST_CONFIG_TOKENS_JSON: 'invalid json' },
    binding({ ...config, validForSeconds: -1 })]) {
    const response = await deployedWorker.fetch(request(), env);
    assert.equal(response.status, 503);
    assert.deepEqual(await response.json(), { error: 'unavailable' });
  }
  assert.deepEqual(await (await deployedWorker.fetch(request(), binding())).json(), config);
});

test('runtime changes revoke access and disable config without changing source', async () => {
  const env = binding();
  assert.equal((await deployedWorker.fetch(request(), env)).status, 200);
  env.TEST_CONFIG_TOKENS_JSON = JSON.stringify([{ sha256: hash, enabled: false }]);
  assert.equal((await deployedWorker.fetch(request(), env)).status, 401);
  env.TEST_CONFIG_TOKENS_JSON = JSON.stringify(records);
  env.TEST_CONFIG_SETTINGS_JSON = JSON.stringify({ ...config, allowLauncherWithoutDeviceOwner: false });
  assert.deepEqual(await (await deployedWorker.fetch(request(), env)).json(), {
    allowLauncherWithoutDeviceOwner: false, validForSeconds: 0,
  });
});

test('14-day lease is negotiated by new internal clients while old APK stays usable', async () => {
  assert.equal(MAX_VALID_SECONDS, 1209600);
  const longConfig = { ...config, validForSeconds: MAX_VALID_SECONDS };
  const worker = createWorker(longConfig, records);
  const legacy = await worker.fetch(request());
  assert.deepEqual(await legacy.json(), { allowLauncherWithoutDeviceOwner: true, validForSeconds: 900 });
  const modern = await worker.fetch(request({ Authorization: `Bearer ${token}`, 'X-Test-Config-Lease-Version': '2' }));
  assert.deepEqual(await modern.json(), longConfig);
  const future = await worker.fetch(request({ Authorization: `Bearer ${token}`, 'X-Test-Config-Lease-Version': '3' }));
  assert.deepEqual(await future.json(), { allowLauncherWithoutDeviceOwner: true, validForSeconds: 900 });
});
