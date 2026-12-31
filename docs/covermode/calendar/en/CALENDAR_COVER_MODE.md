# Calendar Cover Mode

## Purpose

Calendar Cover Mode disguises Bluetooth Disable as a local calendar with date-bound notes. After activation, the launcher opens the Calendar interface while the main Bluetooth Disable UI is accessible through the configured date-and-note-text rule or emergency recovery.

## Features

The current implementation supports:

- month calendar view;
- navigation between months;
- date selection;
- quick return to today's date;
- creating, editing and deleting notes for specific dates;
- note titles, bodies, categories, time ranges and tags;
- bold, italic, underline and strikethrough styles, plus insertion of list markers and tag characters;
- daily, weekly, monthly and yearly recurrence and local reminders;
- search across dates by text, category and tags, plus move, copy, pin and share;
- local note storage;
- light and dark themes.

## Hidden-access setup

1. Select Calendar Cover Mode and confirm the transition.
2. Choose the secret date in the setup screen.
3. Enter a secret text value between 3 and 100 characters.
4. Confirm the setup to persist the access rule and activate the cover.

Setup masks the phrase by default and hides it again when the activity pauses. Setup creates no note. A note you later save on the configured date appears in the calendar like any other note.

The configured date is bound into the signed payload together with the normalized text. The secret is not stored as a separate plaintext value. Verification uses HMAC-SHA256 with a non-exportable Android Keystore key.

## Opening Bluetooth Disable

To open the main interface:

1. navigate to the configured date;
2. create a note containing the configured text;
3. open that note.

Only leading and trailing whitespace is removed before verification. Letter case and all internal characters remain significant, so the rest of the text must match exactly.

The **HIDE** action returns to Calendar Cover Mode, moves the calendar back to today's date, and removes the main Bluetooth Disable screen from the navigation back stack.

## Emergency recovery

On the calendar screen, hold the calendar title or the control that returns to today for **3 seconds**. Android system authentication is requested. After successful authentication, the user must confirm the cover reset.

When the Quick Settings tile is installed, Bluetooth Disable can also be opened from that tile.

Cancelling system authentication or declining the confirmation leaves the active cover unchanged.

## Data storage

Calendar notes are stored locally in encrypted form. Legacy records containing `text` are read with defaults for new fields; saved records retain `text` for compatibility alongside the new data. Secret entry checks the note body independently of the title and category. Styles are stored separately and do not alter the secret verifier. Recurrences begin on the original date; monthly and yearly rules skip nonexistent dates. All-day reminders use 9:00 local time. WorkManager delivers reminders on a best-effort basis, so Android may delay them; notification permission is required. Boot, app update, clock and timezone changes trigger rescheduling. Note bodies are not put into background work data or notifications; tapping a reminder opens the occurrence date without unlocking the main screen. Draft text, formatting and editor settings are encrypted. `CalendarNotesCipher` uses AES-GCM with an Android Keystore key. The hidden-access rule uses a separate HMAC-SHA256 key.

Application data is excluded from Android backup and device-to-device transfer. `DeviceTransferGuard` adds a separate non-exportable Keystore identity and returns migrated app-private state to clean-install state when copied data is detected on another device.

Updating the app retains the encrypted v1 format and the existing Android Keystore key for notes and drafts. Older editors enforced a 120 UTF-16 unit limit. After a downgrade, editing or saving a longer entry may lose part of its text.

## Main components

- `CalendarCoverActivity` — cover container and recovery flow;
- `CalendarCoverSetupActivity` — secret date and text setup;
- `CalendarViewModel` — calendar and note state;
- `LocalCalendarNotesRepository` — local persistence;
- `CalendarNotesCipher` — encrypted note storage;
- `CalendarAccessManager` — HMAC verification for date and text;
- `CalendarAccessPolicy` — secret normalization and limits;
- `CalendarDraftStore` — draft persistence during recreation.

## Verification

Calendar Cover Mode is covered by unit and instrumentation tests for:

- access-text policy;
- calendar date behavior;
- note CRUD and encrypted persistence;
- draft restoration after activity recreation;
- setup and activation;
- cover/main navigation;
- recovery and authentication cancellation;
- the 3-second recovery gesture;
- compatibility behavior on slower legacy APIs.

Instrumentation tests run in the shared CI compatibility matrix for Android API 26–37.2.

## Editor and UI verification

Selecting text opens a style and link menu above the keyboard. HTTP and HTTPS addresses are stored in the `url` field of encrypted note and draft `link` spans. The viewer opens a URL only on explicit tap. Up to 50 text and style edits are kept in memory while the editor is open. File attachments are unsupported.

The `russianDarkCalendarActionsRemainAccessible` test opens the card menu by touch and captures `calendar-ru-dark-*.png`. The test script collects screenshots in `app/build/calendar-previews` even on test failure.

## Working with notes in 1.6.4.5 (51)

1. Select a day and tap **+**. The optional title holds up to 100 UTF-16 units and the required body up to 4096. Up to 25 notes may start on a date. Timed entries must end later on the same day.
2. Closing an edited note keeps an encrypted draft. New drafts are keyed by date and edits by note ID. Reopening shows a restoration message. The editor trash button discards only the draft after confirmation.
3. Tap a note to read it. Select text, open a link, edit or confirm deletion in the viewer. Edits and deletions affect the whole recurring series. Use the card menu to pin, move, duplicate, copy or share.
4. Search matches titles, text, categories and tags. Editing a legacy note preserves separately stored tags. Removing a hashtag from the body also removes it from the tag list. A result opens in the viewer. Only tapping a note in the day list checks the access rule. Setup, search and saving do not open the main interface.

## Voice input

Dictation is unavailable in 1.6.4.5 (51) on all supported versions from Android 8.0 onward. Tapping the microphone in the note body shows an explanation. Dismiss it to continue typing. The note text and selection stay intact.

The button requests no permissions, captures no audio, makes no network request and leaves the device microphone restriction unchanged. No model or recognition provider has been selected.

See the [download interface, verification steps and model comparison plan](../../../android/calendar-dictation.md).
