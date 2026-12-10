import assert from 'node:assert/strict';
import { readFileSync, existsSync } from 'node:fs';
import test from 'node:test';

test('app repository cannot redeploy the migrated website', () => {
  for (const path of ['docs/pages', 'wrangler.jsonc', '.github/workflows/pages.yml', 'cloudflare/worker.mjs']) {
    assert.equal(existsSync(path), false, path);
  }
});

test('already-installed internal APK endpoint stays unchanged', () => {
  const client = readFileSync('app/src/internal/java/com/pulse/bluetoothdisable/testaccess/TestConfigClient.kt', 'utf8');
  assert.ok(client.includes('https://bluetoothdisable.app/api/test-config'));
  assert.ok(client.includes('Authorization'));
  assert.ok(client.includes('allowLauncherWithoutDeviceOwner'));
  assert.ok(client.includes('validForSeconds'));
});
