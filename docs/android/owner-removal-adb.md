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

## Release decision after comparing LADB and Shizuku

Retire the embedded transport for production owner removal. Keep the offline
explanation and the existing, separate desktop setup guide. This decision does
not change user-approved requirements silently. Reopen DO-28 and DO-31–35 if
a supported production operation and same-device binding are demonstrated.

### Why transport alone cannot deliver the result

[Android's device policy command reference](https://developer.android.com/tools/adb#dpm)
requires a test-only administrator for remove-active-admin. The AOSP
[DevicePolicyManagerService](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/devicepolicy/java/com/android/server/devicepolicy/DevicePolicyManagerService.java)
checks isAdminTestOnlyLocked during forced removal. A shell request is still
subject to this check. Pairing is transport authorization, not permission to
remove a production owner. The main manifest and Gradle release configuration
at fd7571052a471f76a999a9e78bd3e539128b73a6 do not opt into testOnly.
The public APK verifier also checks the compiled release manifest. Never change
the release to a test package to obtain this behavior. An isolated test DPC
would exercise different eligibility and would not qualify the public APK.

### Reviewed implementations

| Candidate | Observed design | Fit for this project |
| --- | --- | --- |
| [LADB source](https://github.com/tytydraco/LADB/tree/60f48029cf9d8e0bc848ca41a7bd76694d4ab796/app/src/main) | utils/ADB.kt uses packaged native adb and a local shell. DnsDiscover uses network service discovery and interface matching. | Demonstrates same-phone use. The general shell exceeds DO-33. Local addressing alone cannot attest the peer. The [license](https://github.com/tytydraco/LADB/blob/60f48029cf9d8e0bc848ca41a7bd76694d4ab796/LICENSE) restricts Google Play publication and requires attribution. No code or native binaries imported. |
| [Shizuku manager](https://github.com/RikkaApps/Shizuku/tree/b844bc491f1790c72328e1a8e5b2349f8978f0ea/manager/src/main/java/moe/shizuku/manager/adb) | AdbPairingClient uses native code. AdbMdns uses service discovery and interface checks. AdbKey supports encrypted preference-backed reuse. A separate privileged process serves Binder requests. | Persistent trust and a general broker exceed this one-operation design. [Manager license](https://github.com/RikkaApps/Shizuku/blob/b844bc491f1790c72328e1a8e5b2349f8978f0ea/LICENSE) is Apache-2.0. The separate [API](https://github.com/RikkaApps/Shizuku-API) is MIT. Neither changes DPM eligibility. |
| [libadb-android](https://github.com/MuntashirAkon/libadb-android) | In-app ADB implementation. Upstream explicitly warns that the library has not been security audited. | Replacing a transport library cannot change Android policy enforcement. No dependency added. |
| Custom Kotlin client | Could model explicit consent, per-operation keys and a restricted protocol. | No demonstrated production removal command. Key deletion cannot establish remote trust removal. No reason to request debugging access. |

### Supported alternative and remaining work

1. Keep normal diagnostics on public DevicePolicyManager APIs. Independent
   access to the app's own restrictions, grant inventory and launcher state
   already exists. Do not start a release transaction just to discover that
   there is no qualified final step.
2. Keep the irreversible stage unavailable until separately approved and tested.
   [clearDeviceOwnerApp](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#clearDeviceOwnerApp(java.lang.String))
   is deprecated from API 26 and documented for testing. It does not guarantee
   removal of all policies. No production guarantee follows from an emulator pass.
3. Prioritize DO-30 and DO-39. On external loss, verify timer shutdown, preserve
   data, report remaining grants and offer app settings. Verify actual post-state
   after restart and never silently reapply prior restrictions. If removal cannot
   be confirmed, retain the partial outcome and OEM support guidance.
4. Keep test-only experiments separate from release acceptance. No physical
   pairing, owner removal, OEM compatibility or disconnect tests were performed
   in this research. CI covers the offline decision and release packaging only.
