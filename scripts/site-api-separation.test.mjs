import assert from 'node:assert/strict';
import { existsSync } from 'node:fs';
import test from 'node:test';

test('app repository cannot redeploy the migrated website', () => {
  for (const path of ['docs/pages', 'wrangler.jsonc', '.github/workflows/pages.yml', 'cloudflare/worker.mjs']) {
    assert.equal(existsSync(path), false, path);
  }
});

test('the retired test configuration has no deployable source or workflow', () => {
  for (const path of ['cloudflare/internal-config', '.github/workflows/test-config.yml', 'app/src/internal']) {
    assert.equal(existsSync(path), false, path);
  }
});
