# Device Owner removal: detailed policy preparation

This increment introduces a read-only Android capture, a typed release plan and checked
handler contracts. Production remains preview-only. The Android writer and encrypted,
authenticated durable detailed checkpoint are deliberately **not connected**. The v1
checkpoint cannot retain the exact before/after state required for safe recovery.

| Policy | Planned release | Rollback material |
| --- | --- | --- |
| Bluetooth, location, Wi-Fi | Clear only this administrator's restriction; no radio toggle | Restriction scope, radio observation |
| Camera | Remove the administrator's own camera policy | Admin/local/global scope, original state |
| Microphone | Clear own restriction or retire temporary exception | Mode, duration, deadline, exception kind, boot provenance, existing alarm token observation |
| Chrome | Remove only journal-owned entries, then stop managed filtering without deleting rules | Original representation, key existence, order, duplicates, ownership journal and digest of unrelated settings |
| Cover | Enable standard launcher before disabling cover aliases, restore ordinary metadata | Exact alias overrides, launcher preference, active/pending mode and opaque transition snapshot |
| Bluetooth CONNECT | Deferred | Grant ownership and runtime state |

The preparer rejects ambiguous restriction scopes, unknown active radio states, duplicate
or missing journal-owned Chrome entries, invalid metadata, and unknown managed bundle
value types. Legacy microphone exceptions lack creation-boot provenance: their deadline
must never be used to rearm them. A PendingIntent token observation does not prove a
scheduled alarm. The plan is recalculated at confirmation; any exact state difference
blocks the preview. No domains or cover rollback contents are included in removal logs.

The checked handler contract persists intent before a write, checks authorization and
owner/state before the write, and verifies owner/state before recording completion.
The inverse plan is ordered in reverse. Restoring temporary microphone access requires
a proven same boot and still-valid timed deadline. Calls and legacy exceptions cannot
be rearmed by this contract.

## Remaining work before enabling writes

- Persist encrypted and authenticated detailed per-step checkpoints and integrate them
  with the existing write barrier and recovery coordinator; v1 enum-only records stay blocked.
- Implement narrowly scoped Android adapters, split multi-write operations into durable
  steps, prove actual alarm/alias behavior and verify rollback on target Android versions.
- Handle external owner loss conservatively. Do not remove admin, revoke permissions,
  change radio power or reset app/user data in the preview.
- Add device tests for the real adapters before enabling any actual release.

The JVM tests exercise plans and a fake port, not live DPM or recovery after process death.
