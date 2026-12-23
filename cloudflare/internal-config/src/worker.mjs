import { MAX_VALID_SECONDS, validateSettings } from './settings.mjs';

export const ENDPOINT = 'https://bluetoothdisable.app/api/test-config';

function json(body, status = 200) {
  return Response.json(body, { status, headers: {
    'Cache-Control': 'private, no-store',
    'X-Content-Type-Options': 'nosniff',
  } });
}

function workerWithSettings(loadSettings) {
  return {
    async fetch(request, env) {
      const url = new URL(request.url);
      if (url.protocol !== 'https:' || url.hostname !== 'bluetoothdisable.app' ||
          url.pathname !== '/api/test-config') return json({ error: 'not_found' }, 404);
      if (request.method !== 'GET') {
        const response = json({ error: 'method_not_allowed' }, 405);
        response.headers.set('Allow', 'GET');
        return response;
      }
      const match = /^Bearer ([A-Za-z0-9_-]{43})$/.exec(request.headers.get('Authorization') ?? '');
      if (!match) return json({ error: 'unauthorized' }, 401);
      try {
        const { settings, records } = loadSettings(env);
        validateSettings(settings, records);
        const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(match[1]));
        const hash = Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, '0')).join('');
        if (!records.some(record => record.enabled === true && record.sha256 === hash)) {
          return json({ error: 'unauthorized' }, 401);
        }
        return json({
          allowLauncherWithoutDeviceOwner: settings.allowLauncherWithoutDeviceOwner,
          validForSeconds: settings.allowLauncherWithoutDeviceOwner
            ? Math.min(settings.validForSeconds, request.headers.get('X-Test-Config-Lease-Version') === '2' ? MAX_VALID_SECONDS : 900)
            : 0,
        });
      } catch {
        // No exception payloads, requests, tokens or hashes are written to logs.
        return json({ error: 'unavailable' }, 503);
      }
    },
  };
}

// Fixture injection is deliberately separate from the deployed entrypoint.
export function createWorker(settings, records) {
  return workerWithSettings(() => ({ settings, records }));
}

// Real configuration is read only from Cloudflare secret text bindings.
// No default permitted token, checked-in data or build-time secret import.
export function readRuntimeSettings(env) {
  const settings = env?.TEST_CONFIG_SETTINGS_JSON;
  const records = env?.TEST_CONFIG_TOKENS_JSON;
  if (typeof settings !== 'string' || typeof records !== 'string') {
    throw new Error('Missing test configuration.');
  }
  return { settings: JSON.parse(settings), records: JSON.parse(records) };
}

export default workerWithSettings(readRuntimeSettings);
