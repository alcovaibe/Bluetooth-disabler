# Microphone protection UI

The Device Owner microphone card opens a Compose bottom sheet with the current mode, the action available for that mode, and the Quick Settings tile action. The action for calls is a one-time managed-call operation; it is not a persistent toggle. Timed mode opens the existing duration and confirmation dialogs.

The mode selection sheet keeps a temporary selection until OK. Cancel, Back, and dismissing the sheet leave the stored policy unchanged. Confirmation calls `CallMicrophonePolicy.setMode` and refreshes the card, retaining the existing error notification. The sheet and card adapt to the selected app theme; mode rows scroll on small screens.

Build and check with `./gradlew :app:assembleDebug :app:testDebugUnitTest`. On a Device Owner test device, check both themes, all four modes, cancel/confirm, call and timed actions, the tile action, large font sizes and narrow screens.

The instrumented mode-sheet tests keep a Compose host behind the actual modal
and wait for selection, confirmation enablement and the active-exception warning
together. They scroll controls into view and invoke their semantic click actions
once to verify confirmation and cancellation without depending on emulator touch
injection while the modal window is being re-registered.
