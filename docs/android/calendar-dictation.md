# Calendar notes and preparation for local voice input · Android 1.6.4.5 (51)

## Data flow

The editor passes one `CalendarNote` snapshot to `CalendarViewModel` per change. Body edits and style offsets change together. Draft writes are debounced for 250 ms, flushed on close and requested on pause. Reads, writes, final saves, discard and removal run on `Dispatchers.IO` behind a mutex. New notes have date-based drafts. Existing notes keep their edit draft across moves by ID.

An in-place update retains the v1 encrypted envelope and the existing Android Keystore key for notes and drafts. The body limit is now 4096 UTF-16 units. Editors from earlier versions enforced a 120-unit limit, so a downgrade may lose longer text when reopening or saving. Verify upgrades with a real legacy note and draft.

The encrypted note write is the commit point. Failure of draft cleanup or reminder scheduling afterwards is reported separately. Retrying either step must not create another note. Pending retries are held by the current view model, so test process death separately from rotation. Android may terminate a process before a pending write finishes.

Startup repair of a missing transition snapshot or inconsistent launcher resets only the cover configuration. It preserves calendar notes, drafts and their data key. The explicit full `resetToDefault()` operation still clears calendar data. Device transfer handling remains independent.

## Current behavior on Android 8.0 and later

In 1.6.4.5 (51), `CalendarScreen` uses `CalendarDictationButton` with its default `session = null`. The microphone button in the note body displays an explanation. Closing it returns to the editor. It makes no network request and never starts a download or a recording. The APK requests no `RECORD_AUDIO` permission. There is no Android speech service integration, recognition library, selected model, download host or active provider.

The minimum Android version for the app and these interfaces is 8.0 (API 26). Compatibility of a future recognition engine still needs separate measurement.

## Model download and storage

The download code is available for future integration. The shipped editor has no model to install. A future integration should display the expected download size. Only an explicit user action may start a transfer. Opening the calendar, typing and restoring a draft must remain independent of model availability.

1. A trusted adapter supplies `CalendarSpeechModel(url, bytes, sha256)`. The URL must use HTTPS and cannot include credentials or a fragment. The byte count must be positive. The SHA-256 digest must contain 64 lowercase hexadecimal characters and come from trusted metadata.
2. `CalendarSpeechModelStore.cached()` checks the file size and recomputes the digest locally on `Dispatchers.IO`. Files live in `noBackupFilesDir/calendar-speech/` under their digest. A valid cached file avoids network access.
3. `install()` serializes installations with a mutex and rechecks the cache. On a miss it clears stale staging files, checks free space and streams a request through OkHttp to a private `model-*.part` file. The default client disables redirects and automatic connection retries. Only HTTP 200 is accepted. The code checks a declared length when present and verifies the actual byte count and digest while streaming.
4. The installer syncs the verified file and publishes it with an atomic move in the same directory. Transfer progress reports bytes received as a percentage. Even 100% does not mean success until installation returns. Cancellation cancels the HTTP call and the installer attempts to remove the temporary file. An incomplete download never replaces a verified model.

## Recognition and editor integration

`CalendarSpeechProvider` declares a model, a device capability check and a suspending `transcribe(verifiedModel: File)` function. A future adapter must reject unsupported devices before loading native code. The provider receives no title, access phrase, note body or calendar date.

| `CalendarSpeechSession` operation | Behavior when an adapter is supplied |
| --- | --- |
| `check()` | Check compatibility, then inspect the local cache. Return `UNAVAILABLE`, `MISSING` or `READY`. |
| `download(progress)` | Check compatibility and call the installer following explicit user action. |
| `transcribe()` | Recheck compatibility and the cached file. Accept only a nonempty final result and check cancellation before returning it. No implicit download occurs. |

`insertCalendarDictation` handles a caret or a selection in either direction. Offsets use UTF-16 units. It trims the incoming result, keeps the surrounding text and adjusts spaces around punctuation. An empty result or invalid range leaves the note unchanged. The result goes through `updateBody` for the length check, style adjustment, undo and encrypted draft behavior. Insertion never automatically saves the note or opens the main interface.

## Plan for comparing future local models

No candidate has been selected or benchmarked. Compare each candidate under the same conditions. Record the model revision, runtime version, device, processor architecture, Android version, available memory, locale and test conditions alongside each result.

| Question | Procedure | Evidence to collect |
| --- | --- | --- |
| How easy is setup and everyday use? | Start without a model, interrupt a download, retry, then reopen offline. Insert speech at the cursor and over selected text. Try cancellation, corrections, undo and a long note. | Download size, installed footprint, setup time, steps to first useful text, recognition delay and correction effort. |
| How accurate is the result? | Use the same consented or synthetic recordings and checked reference transcripts for each candidate. Include Russian and English, quiet and noisy settings, different speakers, dates, numbers, names and short calendar phrases. | Word and character error rates by language and condition. Report punctuation, number and date errors separately. Document text normalization before scoring. |
| Which devices can run it? | Start on Android 8.0 and test newer releases, low-memory and current devices, supported CPU architectures, and devices without a hardware accelerator. Repeat cold and warm starts offline. Test interruption, rotation, low storage and microphone blocking. | Per-device installation and startup outcomes, peak memory, processing time relative to audio length, battery use, crashes and unsupported combinations. Record physical and emulator results separately. |

Compare permission needs, redistribution terms and the ability to process speech without a network connection before recommending a candidate. Document trade-offs and missing tests. Review the [privacy policy implications](../policy-manager.md) before enabling any production model or microphone access.

## Verification

Use the repository Gradle wrapper, Android SDK 37.1 and the configured daemon JDK. See [platform CI](../platform-ci.md).

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
```

- Exercise the downloader with test bytes and a controlled transport. Check cache reuse without network access, invalid URLs, truncated or oversized responses, wrong digests, interrupted transfers and failed replacement. Only verified files may be returned.
- Exercise insertion using synthetic text, forward and reverse selections, punctuation, empty input and a full note. Confirm overflow leaves the original body unchanged.
- Verify that the merged APK manifest contains no audio recording permission. On Android 8.0 and a recent device, tap the microphone with a selection active, dismiss the explanation and continue typing. Confirm no permission prompt, network request, model file, audio capture or change to the microphone restriction.
- Create, read, edit and move a calendar note. Reopen its draft, discard it, and verify that the saved note survives. Delete the note only after confirmation.

These checks cover the editor and download infrastructure. Recognition quality and real-device runtime compatibility remain open until a model is available for evaluation.
