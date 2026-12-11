# Domain Blocker / Блокировка доменов

Android 8–17 (API 26–37), stable Google Chrome 86+. The module is off with an empty list on a fresh install. No VPN, DNS service, certificate, Accessibility, traffic inspection, background service or telemetry is used. Chrome's URLBlocklist covers host and subdomains (no leading dot or wildcard). This is browser navigation, not a network firewall. Existing URLAllowlist and more specific policy exceptions can override it; verify at chrome://policy. Policy persistence is supplied by Android; no claim of actual browser enforcement is made from DPM readback alone.

## Policy and storage
- Read existing restrictions and merge only URLBlocklist; preserve other keys. Chromium's managed schema uses JSON strings for list policies; String[] is also accepted. Existing JSON arrays and String[] are preserved by type. Unknown/malformed/legacy comma-separated values fail without overwriting; administrator must resolve them.
- Only inserted exact strings are owned; preexisting equal values are not claimed. A durable encrypted journal precedes writes. Android does not expose per-entry attribution or atomic compare-and-swap; another writer editing the same exact entries concurrently cannot be distinguished. Avoid simultaneous administrators editing this key.
- Local settings use AtomicFile in noBackupFilesDir and Android Keystore AES-GCM; Android-managed policy necessarily remains readable by Chrome and the OS.
- On opening the screen and Refresh, reconcile desired rules. Disable/Clear removes only owned entries; preserve external entries and the original empty key when applicable. Turn off and verify removal before relinquishing Device Owner. The current production app has no owner-removal operation (Bluetooth disable only clears DISALLOW_BLUETOOTH). clearBeforeOwnerRemoval() is provided for future removal paths; external forced removal cannot execute app cleanup. If privileges have already been lost, the app cannot change DPM policy.
- Rules use OkHttp's bundled public suffix list; public suffixes, private registry suffixes, IPs, wildcards, invalid labels and single labels are rejected.
- Stable Chrome only; package visibility queries are scoped to Chrome and Samsung Internet.

## Samsung Internet
Knox Firewall offers DomainFilterRule, addDomainFilterRules and enableDomainFilterOnIptables (Knox 3.3+ for the latter). KNOX_FIREWALL is a signature-level permission; license activation and device/firmware-specific validation are required. Samsung warns that iptables-based features including VPN clients can conflict. No Knox SDK, license, fake filter or compulsory dependency has been added. Samsung Internet is explicitly reported unsupported in this build. Android version alone does not establish Knox compatibility.

## Verification
Unit tests cover normalization, defaults and ownership planning. Instrumentation covers encrypted state, CRUD without owner, Bundle format preservation, navigation, and DPM roundtrip/cleanup when compatible Chrome is installed (skipped on other emulators). Device-level tests still required: actual Chrome URL navigation for exact hosts/subdomains/negative cases, Wi-Fi/mobile, VPN, reboot, upgrade, owner removal and loss, missing Chrome, existing URLAllowlist, multi-admin conflicts, UI and Cover Mode regression. Run the existing Android CI and physical-device matrix before declaring readiness; emulator availability may vary. No version/minSdk or Windows changes.

Sources:
- https://www.chromium.org/administrators/url-blocklist-filter-format/
- https://chromium.googlesource.com/chromium/src/+/main/components/policy/resources/templates/policy_definitions/Miscellaneous/URLBlocklist.yaml
- https://chromium.googlesource.com/chromium/src/+/1246e4427341463ababbd4042313c84ccd67dc91/components/policy/tools/generate_policy_source.py
- https://chromium.googlesource.com/chromium/src/components/policy/+/0d3beeaf18ed4e4f775a8c82d1e2089fc0d2
- https://developer.android.com/reference/android/app/admin/DevicePolicyManager
- https://docs.samsungknox.com/devref/knox-sdk/reference/com/samsung/android/knox/net/firewall/Firewall.html
- https://docs.samsungknox.com/dev/knox-sdk/introduction/license-permissions/
