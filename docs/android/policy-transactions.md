# Policy transaction boundaries (Device Owner removal)

This is the next incremental step after the read-only readiness wizard. It adds
process-local exclusion, extended by the recovery barrier described in
[Device Owner recovery checkpoints](owner-removal-recovery.md). Debug and release still cannot remove Device Owner,
and no existing policy is automatically cleared by the wizard.

## Gate contract

`PolicyTransactions` owns one fair, reentrant, synchronous
`PolicyTransactionGate` per app process. Ordinary synchronous policy writer
transactions serialize on that gate. An outer transaction may invoke another
gated method on the same thread. Always acquire the shared gate before an
underlying module's private locks; the previous microphone and domain monitor
locks are replaced rather than nested. The lock is released in a finally block
after errors.

The Android inventory reads under the same gate, without repairing settings.
After authentication and explicit confirmation, the coordinator uses a
non-queuing exclusive acquisition. A running or queued ordinary writer yields
BUSY and the authorization is discarded. The final inventory comparison,
freshness check and test-backend work are isolated from the registered writers.
A nested normal writer cannot start an exclusive removal session. In a real
Android build the exclusive section is only the second read and grant consumption.

No gate is held across coroutine suspension, system authentication or the wait
for user confirmation. The existing Wi-Fi/camera polling delays run outside the
gate: the synchronous platform writes have finished, although the OS may still
be applying a change. The readiness check cannot establish a lasting OS state,
and must not be used as evidence for production removal.

## Audited production mutation paths

| Policy / state | Transaction boundary | Entry points |
|---|---|---|
| Bluetooth restriction, fast adapter shutdown, fixed CONNECT grant | AndroidBluetoothPolicyController construction and enable/disable, ProtectionEngine write transactions | MainViewModel, including its initial controller construction; Bluetooth tile only opens the UI |
| Camera, Wi-Fi, GPS | DeviceRestrictions synchronous write; ownership rechecked after acquiring gate | MainViewModel; hidden Wi-Fi/GPS are not exempt |
| Microphone, mode, timeout journal and alarm | CallMicrophonePolicy setMode, setTimedSeconds, setBlocked, allowForCall, allowTemporarily, isBlocked (may restore), recoverOnStartup, receive | MainViewModel, microphone sheets, quick settings tile, boot/package-replaced/phone-state/alarm receivers, application startup |
| Chrome configuration and journal | DomainBlockerController.change including refresh; ChromePolicyController.write is also gated | Domain settings screen, rule mutations, existing cleanup helper (not invoked by wizard) |
| Cover mode and launcher aliases | CoverModeManager activation, deactivation, recovery, resets and configuration; CoverModeStore mutation methods; LauncherIconController setStyle/hide/show | Main/cover setup, emergency recovery, startup; transfer repair restores launcher on initial process startup |
| Owner diagnostics | AndroidOwnerDiagnostics.inspect | Initial and final inventory |
| Removal confirmation | OwnerRemovalCoordinator.confirm | JVM fake backend only, production preview |

The microphone tile rechecks its lock-screen and launcher eligibility inside the
transaction, instead of making a read/modify decision outside the gate.

DeviceOwnerManager, AppDeviceAdminReceiver and provisioning mode/compliance
activities do not write DevicePolicyManager policies. Calendar reminder workers,
gallery cleanup and privacy-update workers do not write the owner policies;
unrelated user content and network work is not locked. The explicit destructive
CoverModeManager.resetToDefault calendar-data path remains unrelated to removal;
the wizard never invokes it. Runtime permission prompts controlled by the OS,
external administrators, other users and OEM policy engines cannot be serialized
by an in-process lock. The current app manifest declares no separate process for
a policy writer.

The registry requires a complete, explicit mapping of policy categories,
diagnostic states and handler contracts. An absent, duplicate or unrecognized
handler (including an inactive/unsupported category) blocks test backend
execution before writes. Register and test new policy categories and add their
writer paths to this inventory before release.

## Remaining requirements / qualification

This is progress on DO-12, DO-15, DO-21, DO-23 and DO-27, not final acceptance:
existing diagnosis still cannot prove every OEM policy source, profile, or
post-removal residual setting. The gate itself is not durable and has no cross-process coordination, but ordinary
writers now consult the durable checkpoint-artifact barrier. Synchronous callers
can still wait for an in-flight transaction. Before any real removal, qualify persistent recovery and the
writer barrier across restart, implement exact module snapshots, bound/defer background work without dropping
microphone restoration, qualify the platform API and permissions, and move
potentially long transactions off the UI/receiver main thread. The live backend
remains absent. No changes were made to Android 8–10 credential availability.

## Tests

`PolicyTransactionGateTest`: nested transactions, busy exclusion, concurrent
writers vs exclusive section, exception release and thread interruption.
`OwnerRemovalCoordinatorTest`: running ordinary writer rejects confirmation;
retry requires a new authenticated attempt; absent inactive/unsupported handler
fails before mutation. The existing unit and instrumentation matrix must pass;
physical Android checks and crash recovery are not completed here.
