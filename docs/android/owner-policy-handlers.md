# Device Owner removal: detailed policy preparation

This increment introduces a read-only Android capture, a typed release plan and checked
handler contracts. Production remains preview-only. The detailed checkpoint and narrow Android adapter are implemented but deliberately **not connected** to the public wizard. The earlier enum-only v1 checkpoint remains blocked independently.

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

## Detailed recovery

A separate versioned AES-256-GCM ciphertext-only checkpoint in noBackupFilesDir stores
the exact original inventory, deterministic plan prefix, and next release/restore intent.
A dedicated Android Keystore key protects it; an absent or invalid key cannot recreate
an existing record. Atomic rename, file/directory sync, bounded decoding, and readback
are required before a write is considered committed. Orphaned first writes fail closed.
Startup and wizard recognize both checkpoint formats. A recovered operation requires a
fresh authorization; matching exact before/after inventories resolve an interrupted step.
Any unrelated change or owner loss stops execution. The fully released record is retained
for eventual finalization; only a verified exact rollback may delete it.

The isolated Android adapter requires a matching durable intent and authorization. It
provides DPM restrictions/camera, Chrome and launcher/cover metadata operations with
strict readback via the executor. It uses no normal controller setters or reset paths.
API 34+ restriction scope restoration and temporary microphone alarm restoration are
not qualified; the adapter rejects those operations before creating a checkpoint.
The current production wizard remains preview-only. There is no live owner removal or
permission revocation and no UI path to start this adapter. Full physical-device testing
and independent review are still required before connecting it.

The JVM tests exercise plans, encrypted checkpoint round trips, corruption, interrupted
writes, full release/rollback with a fake port, and unrelated changes/owner loss. They do
not represent actual DPM or physical-device qualification.
