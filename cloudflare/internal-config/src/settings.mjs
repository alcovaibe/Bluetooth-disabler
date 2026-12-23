export const MAX_VALID_SECONDS = 14 * 24 * 60 * 60;

export function validateSettings(config, tokens) {
  if (!config || typeof config !== 'object' || Array.isArray(config) ||
      Object.keys(config).some(key => !['allowLauncherWithoutDeviceOwner', 'validForSeconds'].includes(key)) ||
      typeof config.allowLauncherWithoutDeviceOwner !== 'boolean' ||
      !Number.isInteger(config.validForSeconds) || config.validForSeconds < 0 || config.validForSeconds > MAX_VALID_SECONDS ||
      (config.allowLauncherWithoutDeviceOwner && config.validForSeconds === 0)) {
    throw new Error('Invalid launcher settings: boolean flag and integer lease of 1–1209600 seconds required when enabled.');
  }
  if (!Array.isArray(tokens) || tokens.some(record => !record || typeof record !== 'object' ||
      Array.isArray(record) || Object.keys(record).some(key => !['sha256', 'enabled'].includes(key)) ||
      typeof record.sha256 !== 'string' || !/^[a-f0-9]{64}$/.test(record.sha256) || typeof record.enabled !== 'boolean') ||
      new Set(tokens.map(record => record.sha256)).size !== tokens.length) {
    throw new Error('Invalid token list: unique lowercase SHA-256 hashes and boolean enabled flags required.');
  }
}
