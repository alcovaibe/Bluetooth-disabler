# Cover Mode setup in Android 1.7.0 (52)

## Navigation

The Device Owner entry point remains in `MainActivity`. The mode picker marks the current launcher and forwards one explicit choice. Choosing a cover opens its instructions. Continue opens setup, while Cancel leaves the active launcher untouched. Choosing the default launcher keeps its existing behavior.

The four confirmation sheets and the recovery confirmation share the calendar layout. The heading and instructions scroll independently of the action row. The mode picker restores the bottom-aligned 1.6.4 card layout: a left-aligned title, equal surface colors for the five options, selection border and radio indicator, 56 dp icons and a right-aligned Cancel button. Current adaptive launcher icon resources and accessible single-selection behavior remain in place. The mode picker and the note generator have a single Cancel action because selecting an item already advances the flow. A sheet has no drag handle. While a save or transition is pending, the user cannot submit twice or dismiss that operation. Android still controls its own system dialogs.

## Shared UI

`ui/CoverSetupComponents.kt` provides the scaffold, step label, instruction card, actions, icon and sheet. `CoverModeDialogs.kt` defines the mode-specific instruction steps. A setup page uses scrollable content with keyboard and navigation insets. The selected application theme and language apply to each page. The setup controls use string resources in both English and Russian.

| Mode | Setup | Data and validation |
| --- | --- | --- |
| Calculator | Full-screen Compose dialog hosted by MainActivity | Both fields must contain exactly the same five ASCII digits. Preserve leading zeros. Invalid pastes remain visible as errors. Both fields mask again when paused. |
| Calendar | CalendarCoverSetupActivity | Pick the date and enter a phrase of 3–100 UTF-16 units after trimming. The separate 4096-unit limit applies to note bodies. The example uses only the chosen date. |
| Notes | NotesCoverSetupActivity | Select a text note with a nonblank body and a nonblank range of at most 80 UTF-16 units. The counter shows its length. Back returns to the list. Checklists have no text access gesture. |
| Gallery | GalleryCoverSetupActivity | Import is optional. GalleryViewModel owns the picker result and bounded previews. A read failure is distinct from an empty collection. Recovery uses the Android identity check followed by a separate reset confirmation. |

Existing access rules, verification keys, note formats and launcher aliases stay in place. Activation still runs through `CoverModeManager`. Cancelling setup preserves the previous launcher. Explicit note saves, generation and media imports persist independently of activation. A cover recovery resets only the active configuration. It does not erase notes, history, albums or photos.

## Compatibility and checks

Keep `minSdk = 26`. Run the following on an Android development host.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
```

- Exercise the picker, all four confirmations, Back, Cancel and a second tap on Continue. Repeat with a larger font, a compact display, a visible keyboard, light and dark themes and both locales.
- Test an in-place update with the same application ID and signing key. Keep an existing cover, a pinned calendar note, an unsaved draft, a separate text note and an imported photo. Verify all of them before changing the setup. Do not clear application data during this test.
- On API 26–32 check the manual tile hint, and on API 33+ test the Android add request. Check the [upgrade state](../microphone-controls.md) with an existing tile before opening Quick Settings.
- Test malformed and mismatched codes, a selection containing only whitespace, a failed save and retry, empty gallery activation, picker cancellation and import failure. Verify that a cancelled recovery leaves the launcher unchanged.
- Calendar visibility tests inspect the rendered text layout before and after the eye-button toggle and Activity pause/resume. The password keyboard and accessibility protection remain enabled, including when a phrase is temporarily visible.
- Microphone selection tests synchronize with the resized modal window before asserting that the warning appears or disappears. Notes setup tests wait for asynchronous encrypted storage to finish, allow up to 60 seconds on slow emulators, and fail if the storage error is shown. These are bounded waits for observable UI states, with no skipped API levels or test retries.
- See `CoverSetupConfirmationInstrumentedTest`, `CoverSetupNavigationInstrumentedTest`, `CalendarSetupSheetInstrumentedTest`, `NotesSetupInstrumentedTest`, `GallerySetupInstrumentedTest` and `GalleryPickerInstrumentedTest` for automated cases. Physical-device checks remain important for launcher refresh, system authentication and vendor Quick Settings behavior.

[Calendar storage and optional speech adapter](calendar-dictation.md) · [Platform CI](../platform-ci.md)
