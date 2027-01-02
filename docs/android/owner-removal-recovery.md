# Device Owner recovery checkpoint foundation

## Scope and trust boundary

This follows the readiness wizard and policy transaction gate. Debug and release
still have no implementation of OwnerRemovalPlatform or RemovalPolicyHandler
that mutates the Android system. The production wizard reads the checkpoint
and reports an interrupted/unknown or partial result; it cannot clear, resume,
restore, re-enroll or remove ownership. Continuation and rollback are exercised
with the JVM test backend only. No ADB, runtime permission revocation, actual
device provisioning, new permission, exported component or dependency is added.

This is incremental work for DO-07/08/18/21/22/23/24/25/37. It is not complete
acceptance of those requirements. The registry's policy-state and runtime-grant
snapshot is sufficient for the fake backend, not for exact restoration of Chrome
configuration, Cover Mode/launcher/access credentials, microphone exception
deadlines, radio states or hidden OEM settings. Before a live backend, implement
and verify policy-specific snapshots and handlers, deferred receiver/worker
reconciliation, qualified platform APIs and the user-facing recovery choice.

## Format and durable ordering

The diagnostic log (owner-removal-events.bin) remains bounded and separate.
The recovery file (owner-removal-recovery.bin) is stored under noBackupFilesDir.
Version 1 contains a canonical operation UUID, eight reviewed policy states,
the initial actual runtime grant names, the ordered verified released-policy
prefix, and at most one RELEASE/RESTORE/COMMIT_OWNER intent. It contains no
authentication proof, password, domain names, key material, note contents,
personal identifiers or arbitrary exception messages.

The bounded binary format validates the version, enum names, ordering, counts,
permission-name format, exact end of input, and structural invariants.
AndroidRecoveryCheckpointStore authenticates the payload with HMAC-SHA-256
using a dedicated device-local Android Keystore key; reads never create a new
key. This detects untrusted modification and accidental corruption of the record,
but is not an authorization credential, cannot defend against compromised app
execution or prove that an attacker has not replayed an older valid file.

RecoveryCheckpointFile serializes compare-and-replace operations, writes a
same-directory CREATE_NEW pending file, forces its contents, atomically renames,
syncs the directory and reads back the authenticated result. The caller must stop
on any failure, including a failed acknowledgement after a possible rename.
No system mutation follows an unsuccessful intent write. The JVM test backend
uses this ordering:

1. Verify ownership and complete inventory, then save the baseline after explicit
   confirmation; preparation is read-only.
2. Persist one intent immediately before each release or restore. Re-read the
   expected system state and consume fresh authorization before the first
   mutation. Verify the result and persist the updated released prefix.
3. Persist COMMIT_OWNER before the irreversible call. Never repeat an issued
   call, including after process death or an exception.
4. Only after confirmed complete result (or a fully verified rollback) clear the
   checkpoint and sync the directory. An incomplete/ambiguous result retains it.

An uncommitted pending file is never promoted. If an authenticated committed
predecessor exists, it remains authoritative; only an explicitly authorized
compare-and-replace can discard the uncommitted bytes. A pending-only artifact,
unavailable key, invalid version, malformed file or failed integrity check is
blocked and preserved, not repaired or interpreted as absence. An interrupted
commit with ownership still reported as present is ambiguous and cannot be
automatically continued or rolled back.

## Restart and ordinary writers

At Application startup, before any policy writer, install the artifact barrier.
Both committed and pending file names must be demonstrably absent to permit
ordinary mutations. No filesystem repair, key creation, credential prompt or
owner mutation runs when checking the barrier. A failed check blocks writes.
Normal read-only inventory remains available.

Every registered writer uses PolicyTransactions.mutate or mutateOrElse
under the existing transaction gate: Bluetooth (including constructor grant),
camera, microphone (including alarms, receivers and startup), Wi-Fi, GPS, Chrome
(including refresh), launcher and Cover Mode. Recovery of a microphone exception
must not silently reapply a policy while the checkpoint is pending; its original
journal is retained. The transfer guard's potentially destructive migration
reset is deferred while an artifact exists so it cannot erase the checkpoint or
user files during recovery. A cross-device/copied checkpoint is not trusted;
identity/transfer qualification and an explicit recovery path are prerequisites
for live use. Unrelated calendar/private-content work is not governed by the
owner-policy gate. Ordinary calls with a result return a failure rather than
claiming success; other writer calls throw RecoveryWriteBlocked.

The verification screen displays a warning while a checkpoint artifact exists.
The no-owner screen retains its single existing Check again action. The assigned
wizard reports recovery-required, unavailable journal or incomplete owner loss
without offering a false live recovery button. Nothing clears the barrier from
this build's UI.

For the fake backend, RecoveryPlanner compares the newly read snapshot with the
exact expected before/after state of the pending intent. Only a match is eligible
for a newly authenticated attempt. A separate explicit CONTINUE or ROLLBACK
choice is required. The challenge is bound to the new attempt and the existing
operation UUID; the old grant is never persisted. Reconciliation may normalize
only the one verified intent, and rollback proceeds in reverse order. A lost
owner, unrelated change, unknown policy or ambiguous commit is not replayed.
A timeout or failure leaves the checkpoint available for a fresh attempt.

## Verification and release

- RecoveryCheckpointFileTest: authenticated reopen, compare-and-replace, intent
  and verified results, orphan pending vs valid predecessor, tamper/wrong key,
  directory sync failure, invalid state order, exact reconciliation.
- RecoveryWriteBarrierTest: absence, pending/unavailable state, blocked writes
  with read-only inspection.
- OwnerRemovalCoordinatorTest: simulated process death before/after release,
  during rollback and at commit, failed intent persistence, new authentication
  and explicit choice, expiry, unexpected state, and actual file reopen.
- AndroidRecoveryCheckpointInstrumentedTest: isolated noBackup directory and
  Android Keystore HMAC, atomic replacement and tamper rejection. No actual
  Device Owner policy is changed.

The Android CI matrix and physical-device tests are separate from these JVM
simulations. A local file test or a green emulator run does not qualify real
irreversible ownership changes. In particular, future work must provide a
complete module recovery snapshot and a bounded/deferred writer design on
main/receiver threads, safely handle stale alarm delivery after recovery,
validate Android/OEM ownership and permissions, and resolve untrusted orphan
artifacts through an authorized recovery design instead of silently clearing
them. No stable release is authorized by this PR.

Detailed policy preparation and remaining Android adapter requirements: [owner-policy-handlers.md](owner-policy-handlers.md).
