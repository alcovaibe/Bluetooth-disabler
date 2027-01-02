# Optional embedded ADB — feasibility decision

The removal wizard provides offline compatibility help only. The client is unavailable
on all current targets. No pairing input, command execution, network discovery,
downloaded binaries, new permissions, services or trust material are present.

## Evidence and provenance

- [Google ADB documentation](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi)
  documents a workstation and Android phone running API 30 or later. API 26–29
  lacks that pairing flow. Android 17 wireless changes do not prove same-device identity.
- [AOSP adb build file](https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/main/Android.bp)
  examined blob 2dcd0c86bca6d7a51a9b20db8fe05a6b25ad4f69 declares Apache-2.0 and NOTICE.
- [Pairing build file](https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/main/pairing_connection/Android.bp)
  examined blob 2b33bee8f4af6f2043b51b0681ca2471f3620faa inherits the package license.
  The native library targets the adbd APEX with platform dependencies including
  libadb_pairing_auth, libcrypto and TLS code. This does not establish a public
  SDK API or a redistributable standalone dependency set. No source was vendored.
  Dependency-by-dependency license review remains necessary before distribution.

## Requirements and failure handling

DO-28/34: No verified binding between a paired endpoint and this physical device
was established. Loopback and an operator-entered address alone are insufficient.
Fail before connecting, including on unknown future versions. This decision covers
this implementation and is not a claim that same-device ADB is universally impossible.

DO-29/35: Expand the help in the wizard for backup precautions and manual Forget
instructions. Removing a local key would not prove system trust was revoked.
No cleanup of existing user pairings is performed or claimed.

DO-31–33: Policy version 1 authorizes zero wire operations. Candidate operation
identifiers have no executable mapping. No authorization prompt, pairing or key
generation should be started for an unavailable route. Authentication and an explicit
request would both be required for a future supported session.

DO-30: Existing owner-loss handling remains unchanged. This change cannot verify
cleanup of unrelated modules. No ADB lifecycle exists to interrupt or restore.
Real pairing, per-operation key destruction, disconnect/reboot and residual-trust
tests remain unperformed. Do not mark the transport as accepted on the strength
of offline tests. Run AdbCompatibilityTest and the Android CI matrix for this change.
