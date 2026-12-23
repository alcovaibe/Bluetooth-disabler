import { readRuntimeSettings } from '../src/worker.mjs';
import { validateSettings } from '../src/settings.mjs';

// Local operator check only. Never print configuration or parse error payloads.
try {
  const { settings, records } = readRuntimeSettings(process.env);
  validateSettings(settings, records);
  console.log('Runtime configuration valid.');
} catch {
  console.error('Runtime configuration missing or invalid.');
  process.exitCode = 1;
}
