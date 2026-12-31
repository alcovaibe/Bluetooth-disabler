# Calendar notes and on-device dictation · Android 1.6.4.5 (51)

## Data flow

The editor passes one `CalendarNote` snapshot to `CalendarViewModel` per change. Body edits and style offsets change together. Draft writes are debounced for 250 ms, flushed on close and requested on pause. Reads, writes, final saves, discard and removal run on `Dispatchers.IO` behind a mutex. The existing encrypted files and keys are reused. New notes have date-based drafts. Existing notes keep their edit draft across moves by ID.

The encrypted note write is the commit point. Failure of draft cleanup or reminder scheduling afterwards is reported separately. Retrying either step must not create another note. Pending retries are held by the current view model, so test process death separately from rotation. Android may terminate a process before a pending write finishes.

Startup repair of a missing transition snapshot or inconsistent launcher resets only the cover configuration. It preserves calendar notes, drafts and their data key. The explicit full `resetToDefault()` operation still clears calendar data. Device transfer handling remains independent.

## Android speech service

`CalendarDictationButton` opens a session only on a user gesture in the body field. `CalendarSpeechSession` owns at most one Android recognizer and runs on the main thread. `calendarSpeechModel` selects an installed model first, then a pending one, then an available download in the requested language. It prefers exact language tags within a group. For example, an installed en-GB model can be used for English without requesting a second download.

| API | Service contract |
| --- | --- |
| 26–30 | No session or microphone request. Typing stays available. |
| 31–32 | Require `isOnDeviceRecognitionAvailable` and use `createOnDeviceSpeechRecognizer`. Android manages offline language packs outside the app. |
| 33 | `checkRecognitionSupport` reads local inventories. `triggerModelDownload` needs a separate user action. The service has no download callback on this API, so recheck the inventory. |
| 34+ | Use the download listener for progress, success, scheduling and errors. If the service cannot send events, request the download once through the API 33 overload. A queued request does not imply the model is installed. |

A provider that cannot check its inventory may still support an explicit local dictation attempt. The app always creates the on-device recognizer and also sets `EXTRA_PREFER_OFFLINE`. This extra alone would not ensure local processing with a general recognizer. There is no third-party SDK, model server, scheduled download or additional Gradle dependency. Model availability, installation UI, size and network usage depend on the Android provider.

Only **Dictate** may request `RECORD_AUDIO`. A permission result never starts capture by itself. Check system mute and the effective user restriction before listening and again before insertion. No exception is requested from the microphone policy. Android receives the language and recognition options, with no note, title, access phrase or date in the intent. The app keeps no recorded audio and ignores partial results. A single final transcript goes through the usual selection, length, undo, style and encrypted draft path. It is not automatically saved as a note.

Dismissal, changing language and disposal detach the recognizer before destruction. Pausing an active recording or awaiting its transcript cancels the session. A late callback from an old recognizer cannot insert text into another note. Timeouts bound support checks, listening and result processing. A silent download listener leads to a manual recheck.

## Verification

Use the repository Gradle wrapper, Android SDK 37.1 and the configured daemon JDK. See [platform CI](../platform-ci.md).

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
```

The JVM tests cover language matching, availability, insertion at a selection, validation and style offsets. Instrumentation covers the intent contract and cancelling before dictation, plus note creation, viewing, editing, movement with a draft, deletion and storage. The emulator suite does not prove that a given vendor provides working speech recognition.

For physical acceptance, use synthetic text and test both languages.

1. With no available offline service, verify that closing the message preserves the body, selection and ability to type.
2. On API 33 or later, choose a missing language. Cancel the prompt, then request the download. Check deferred, offline and completed states. Reopen the dialog and verify the installed language is reused.
3. Deny microphone access. Then grant it, enable airplane mode and dictate into a selection. Check undo, redo, overflow, saved text and reopening after restart.
4. Repeat with microphone mute and Device Owner blocking. Check that the restriction stays in place and no exception starts. Cancel while listening, rotate and switch apps while waiting for a result. Verify that late results make no edits.
5. On API 31–32, verify both an installed language and a missing pack. On API 26–30 check that opening the dialog never requests audio access.

Review the [policy update notes](../policy-manager.md) before publishing. Android API references include [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer), [RecognitionSupport](https://developer.android.com/reference/android/speech/RecognitionSupport) and [ModelDownloadListener](https://developer.android.com/reference/android/speech/ModelDownloadListener).
