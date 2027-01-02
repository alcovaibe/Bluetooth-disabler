# Device Owner removal readiness on Android

## Scope and entry

Open **About → Verify assignment**. Unassigned devices only have **Check again**.
The removal row rechecks this package before opening a full-screen Compose wizard.
The workflow is local, with no new manifest permissions, exported components,
dependencies or background services.

Stage I stops at a second inventory and reports **Check complete**. No Android
implementation of `OwnerRemovalPlatform` or `RemovalPolicyHandler` exists. Both
debug and release use the same read-only path. There is no flag or intent to turn
it into an actual removal. Existing controls elsewhere continue to work.

## Flow and trust boundary

1. `AndroidOwnerDiagnostics` checks assignment and the app's active admin, reads
   owner-specific restrictions (including the separate global bundle on API 34+)
   and checks assignment again. Every restriction value must be a Boolean.
   Typed reads with opposite defaults distinguish valid false values from malformed
   or missing data without the deprecated generic Bundle accessor. Effective state alone never proves ownership.
   Known restrictions cover Bluetooth, camera, microphone, location and Wi-Fi.
   A pending microphone exception is not automatically restored. The Chrome
   configuration and ownership journal are read without repairing incomplete
   writes. Cover configuration, pending transitions and launcher changes are
   reported without reading personal content. Fixed Bluetooth CONNECT policy is
   separate from actual self-granted dangerous permissions.
2. `OwnerRemovalPolicyRegistry` requires an explicit entry for every policy.
   Missing, unknown and conflicting states, unreadable grants and unrecognized
   owner restriction keys stop progress. Unsupported hardware is distinct from
   an unreadable policy. The inventory covers known app features, not every OEM
   setting or third-party administrator. The Chrome row describes configuration,
   not proof that Chrome is enforcing an individual domain.
3. `OwnerRemovalAuthenticator` belongs to the host FragmentActivity. The wizard
   requests a fresh 32-byte challenge bound to purpose and operation UUID.
   The adapter checks a signature using the public key for a new Android Keystore
   signing key. Cover Mode keys and credentials are never reused. API 30+ requests
   strong biometrics or system credentials per use. API 26–29 supports strong
   biometrics for operation-bound cryptography; the documented default for an
   authentication-required Keystore key is authorization for each use. The
   previous five-second credential window is removed because it permits key use
   after a device unlock outside the particular cryptographic operation.
   On Android 8–10 a PIN, password or pattern alone is insufficient for this
   wizard. With no supported enrolled strong biometric, diagnosis remains
   available but confirmation is blocked. Other app functions and the minimum
   API level are unchanged. No credential-only or callback-only fallback exists.
4. Only a verified attempt can reach explicit confirmation. The coordinator
   consumes its in-memory grant once, within 60 seconds of verification on
   elapsed realtime. Pausing after verification, closing or recreating the
   wizard invalidates the grant. Every accepted prompt result must provide the
   original non-null cryptographic signer. A new attempt starts with diagnostics.
5. The coordinator serializes confirmation across sessions, re-reads the
   inventory on an IO worker and compares it with the original snapshot. A
   concurrent change stops the preview. The confirmation now attempts the shared
   policy gate without waiting: if a transaction is running or queued, it reports
   BUSY, consumes the current authorization, and requires a fresh attempt. See
   [policy transaction boundaries](policy-transactions.md) for all writer paths
   and the limits of process-local exclusion.

## Event log and future backend

`AndroidRemovalJournal` stores up to 128 events in
`noBackupFilesDir/owner-removal-events.bin`. Only a random operation UUID,
stage/outcome and optional policy enum are stored. No PIN, challenge, signature,
key, personal data, grant list, domain or exception message is included.
The file uses a versioned bounded format, SHA-256 against accidental damage,
same-directory atomic replacement, file and directory sync and readback. The
checksum is not authentication against a malicious writer. Corruption or a
failed mandatory append blocks progress. Logging a cancelled screen is best
effort. This diagnostic history does not authorize or resume work.

Only the JVM test double exercises preparation, release, OS readback, rollback
in reverse order, a final ownership check and observing the result even after
a throwing commit. Lost ownership prevents owner-only rollback. Unconfirmed
postconditions cannot yield success. A test double is not evidence that an OEM
permits safe removal. The next step adds [authenticated recovery checkpoints and a persistent writer barrier](owner-removal-recovery.md). Actual policy-specific rollback still needs
exact module snapshots, production recovery UI actions and verified permission
finalization. No ADB client, automatic re-enrollment, wipe or real removal API is
included. Platform qualification and real-device approval are separate steps.

## Verification

Run the existing Gradle tasks from the repository root with its configured JDK
and SDK. No signing material is needed for the debug tests.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
./gradlew connectedDebugAndroidTest
```

- JVM tests exercise registry completeness, replay and expiry, concurrency,
  cancellation, changes between checks, failed journal writes, damaged files,
  owner loss and ambiguous commit outcomes.
- Instrumentation covers the entry gate, localized light and dark previews,
  larger text, blocked inventory, unsuccessful and successful simulated prompts,
  read-only stores, storage persistence and rejection of unauthenticated signing.
  The wizard keeps its layout mounted across asynchronous stage changes, resetting
  scroll independently. A lifecycle regression test closes it with diagnosis
  still running, reopens it and verifies that the cancelled attempt cannot
  advance or authorize the new session.
- On a dedicated test device, compare the policy and grant inventory before and
  after the preview. Check system cancellation, rotation, backgrounding and
  waiting 60 seconds on confirmation. Verify that closing returns to a refreshed
  assignment screen. A successful physical biometric or credential prompt must
  be qualified separately. Never provision or remove ownership on a personal
  device as part of these automated tests.

Android references are [DevicePolicyManager](https://developer.android.com/reference/android/app/admin/DevicePolicyManager),
[biometric authentication](https://developer.android.com/identity/sign-in/biometric-auth)
and [KeyGenParameterSpec](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec.Builder).

## Recovery foundation

See [Device Owner recovery checkpoints](owner-removal-recovery.md). A pending checkpoint is detected without authorizing any operation; the production wizard remains read-only.
