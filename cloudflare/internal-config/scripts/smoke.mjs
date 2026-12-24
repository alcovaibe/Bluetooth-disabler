import assert from 'node:assert/strict';
import { validateSettings } from '../src/settings.mjs';

const endpoint = 'https://bluetoothdisable.app/api/test-config';
// Exercise the same client family as Android HttpsURLConnection. A generic
// Node User-Agent may be rejected by Browser Integrity Check before the Worker.
const userAgent = 'Dalvik/2.1.0 (Linux; U; Android 17; SM-S731B Build/AP4A.250205.002)';
let lastStatus;
async function probe(headers = {}) {
  const response = await fetch(endpoint, {
    headers: { 'User-Agent': userAgent, Accept: 'application/json', 'Cache-Control': 'no-store', 'X-Test-Config-Lease-Version': '2', ...headers },
    redirect: 'error', signal: AbortSignal.timeout(15000),
  });
  lastStatus = response.status;
  assert.equal(response.headers.get('cache-control'), 'private, no-store');
  assert.equal(response.headers.get('x-content-type-options'), 'nosniff');
  return { status: response.status, body: await response.json() };
}
async function check() {
  const denied = await probe();
  assert.equal(denied.status, 401);
  assert.deepEqual(denied.body, { error: 'unauthorized' });
  console.log('Live API rejects unauthenticated requests with no-store JSON.');
  const token = process.env.TEST_CONFIG_SMOKE_TOKEN;
  if (token) {
    if (!/^[A-Za-z0-9_-]{43}$/.test(token)) throw new Error();
    const config = JSON.parse(process.env.TEST_CONFIG_SETTINGS_JSON ?? 'null');
    validateSettings(config, []);
    const granted = await probe({ Authorization: `Bearer ${token}` });
    assert.equal(granted.status, 200);
    assert.deepEqual(granted.body, {
      allowLauncherWithoutDeviceOwner: config.allowLauncherWithoutDeviceOwner,
      validForSeconds: config.allowLauncherWithoutDeviceOwner ? config.validForSeconds : 0,
    });
    console.log('Live authenticated response matches the deployed configuration.');
  } else {
    console.log('Authenticated live check skipped: optional TEST_CONFIG_SMOKE_TOKEN is not configured.');
  }
}

let succeeded = false;
for (let attempt = 1; attempt <= 4; attempt++) {
  try {
    await check();
    succeeded = true;
    break;
  } catch {
    // A newly published route/version may not be available on every edge yet.
    if (attempt < 4) await new Promise(resolve => setTimeout(resolve, 3000));
  }
}
if (!succeeded) {
  // Avoid logging request headers, assertion payloads or server responses.
  console.error(`Live API check failed (HTTP ${lastStatus ?? 'unavailable'}): verify route, DNS, security settings and optional smoke-token registration.`);
  process.exitCode = 1;
}
