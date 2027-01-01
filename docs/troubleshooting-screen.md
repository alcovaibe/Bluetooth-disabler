# Troubleshooting — remotely gated

Open **About → Troubleshooting** from the main bottom menu, regardless of Device
Owner assignment. The Device Owner setup guide no longer contains this entry.
Both toolbar and system Back return to About. The troubleshooting screen design
and both theme previews remain unchanged. Production no longer
uses the sample questions; they are preview-only. The entry stays visible; each
tap checks the remote flag asynchronously and opens the returned localized list
only after successful hardware attestation and enabled=true. Disabled, missing,
unauthenticated or malformed config and network failures show the localized
"Этот раздел скоро станет доступным" / "This section will be available soon".
No stale disk cache, permanent authorization, telemetry, APK-wide secret or
fallback to unauthenticated config is used. A fresh check is needed upon reopening;
a list already shown remains until the user leaves the screen. The About row is
non-interactive while checking; leaving the row (including opening licenses,
verification, or going Back) cancels the pending navigation so a late result
cannot open the screen.

## Client protocol

POST /api/troubleshooting/v1/challenge to bluetoothdisable.app over HTTPS.
Generate a temporary P-256 AndroidKeyStore signing key with the challenge; submit
the DER certificate chain and SHA256withECDSA signature of the raw challenge to
POST /api/troubleshooting/v1/config. Delete the temporary key in finally.
Server must check trusted CA chain, revocations, hardware security, locked verified
boot, expected application ID and approved signing digest, challenge expiry and
one-time usage. Android 8+ remains the minimum; unavailable attestation or
untrusted roots (including some OEM devices) leaves this optional section locked.
This does not modify any protection or Device Owner functionality.

The backend is a separate Worker in Bluetooth-Disable-Website; its private KV
holds the server flag and ordered question entries. Do not deploy it until the
release signing fingerprint, private namespace and Worker secrets are configured
and a real signed APK has passed the end-to-end verification.

## Tests

- Localized disabled/enabled About navigation, request cancellation, fresh
  authorization on reopening, and accordion behavior.
- Config parser rejects invalid data, filters hidden questions, and handles
  empty or disabled configurations.
- Existing Android CI compiles and runs instrumentation; manual test on
  a locked, supported device is needed for genuine hardware attestation.
