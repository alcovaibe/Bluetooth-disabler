# Internal configuration — migration stage

Source of the existing owner-only test configuration Worker, moved from the private
Bluetooth-Disable-Internal repository without its token records, configuration,
secrets, APK publisher, or Git history. This preserves the existing Android API
contract; it is **not** the new Beta enrollment API. D1, R2, per-user registration
and administrative access are a later change.

## Architecture
- Worker: `bluetoothdisable-internal-config`; exact endpoint
  `https://bluetoothdisable.app/api/test-config`, GET only.
- Worker owns the existing specific route; the website Worker and assets remain independent.
- 43-character random base64url Bearer token; SHA-256 of its text is matched against
  enabled records. The response contains only launcher test permission and lease length.
- No source-defined live flags, token hashes, default authorized users or shared APK secrets.
- No database or additional dependencies at this stage. Use Cloudflare **Worker secret
  text bindings**, not public variables: `TEST_CONFIG_SETTINGS_JSON` (JSON object:
  `allowLauncherWithoutDeviceOwner` boolean and `validForSeconds` integer 0–1209600)
  and `TEST_CONFIG_TOKENS_JSON` (array of objects with `sha256` and `enabled`).
- Missing/invalid bindings fail closed; revoked or missing tokens get no permission.
  Existing legacy clients retain their 900-second maximum; negotiated v2 clients
  retain the 14-day maximum. Previously granted offline leases follow the existing
  Android rules. Changing secret bindings requires a Cloudflare configuration/version
  update; this is not yet instant database-backed revocation.

## Checks (no deployment)
```sh
cd cloudflare/internal-config
npm ci
npm test
npm run build
```
The build is a Wrangler **dry run**. Public CI runs unit tests and a dry-run bundle check; it does not
obtain Cloudflare deployment credentials, execute token generation, or probe production.

To validate actual secret values locally, supply both named variables securely in a
trusted shell and run `npm run validate`. Do not paste values into command history,
Git, CI logs, issues, PRs, or tracked files. `node scripts/token.mjs --new` is a local
operator-only utility; it prints a new token, so never execute it in CI.

## Future production cutover (not part of this PR)
Before deploying, the owner must separately authorize migration of the existing live
settings and token digests into the Worker secret bindings inside Cloudflare.
Keep the current deployed Worker active until a privately provisioned candidate has
been tested. Verify the exact production route and preserve the old version for
rollback; missing bindings must not be deployed to the live route. The supplied
Wrangler configuration points to the existing production Worker; do not run a real
deploy until the cutover is approved. After cutover, manually run the smoke script
from a trusted environment, optionally supplying the existing smoke token and
expected settings through environment variables; no secret is printed.

The APK, application ID, Device Owner behavior, user data, release workflow, website
deployment, Internal repository state and active Cloudflare Worker are unchanged by
this source migration. See [Android integration](../../docs/internal-test-config.md).
