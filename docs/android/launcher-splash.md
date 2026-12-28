# Launcher startup screen

Public build 1.6.4.3 (49) presents an in-app splash for a fresh launcher
entry to Bluetooth Disable, Calculator, Calendar, Notes or Gallery.
All five activities use the shared Compose `LaunchSplash` component with
400 ms alpha animation and a 200 ms hold, matching the CRYONUM startup design.
No new intermediate activity, change to launcher alias, or route is required.

## Artwork

`res/drawable-nodpi/launch_logo_default.png` is generated from the original
512×512 Play Store image. The default splash now uses the same p=4
superellipse (squircle) silhouette and 92% visible occupancy as the four
Cover Mode bitmaps, while retaining the original 512×512 resolution for
sharpness and preserving the source symbol and colors. Only the default
splash bitmap is reshaped; the Store/launcher artwork stays unchanged.
The other four bitmaps remain byte-identical copies of the cleaned
192×192 non-round xxxhdpi launcher images.
All five images use the same size calculation (`logoSize / 0.92f`) and
`ContentScale.Fit`, giving a nominal 160dp visible logo with a constraint
for small windows. No circular mask or external background is added.
The Compose background and system bars follow the app's selected theme.

Regenerate the default splash independently with JDK 17+:

    java scripts/GenerateDefaultSplash.java .
    java scripts/GenerateDefaultSplash.java . --verify

The existing Windows launcher resource workflow
(`scripts/generate-cover-icons.ps1` and `scripts/verify-cover-icons.ps1`)
also invokes this generator and verifier. Neither the launcher icons nor
the four Cover Mode splash files are changed by the default-only command.

## Lifecycle and isolation

On Android 12+ the platform starting window is mandatory. The shared starting
theme supplies a transparent drawable instead of an adaptive launcher icon;
the real logo is displayed only as Compose content. Android 8–11 use the
same plain starting-window background. Android 8.0 (API 26) uses a dark
starting-window navigation bar for readable system buttons; Android 8.1+
uses the light/dark navigation bar qualifier. Before the activity starts, the
system window can only follow the system light/dark configuration; the
custom screen uses the application's theme. OEM launch animations or task
snapshots may be controlled by the launcher or OS, not the app.

Animation is triggered only if an activity is newly created by a launcher
MAIN/LAUNCHER intent, never on a restored instance, internal navigation
(including unlocking a cover, hiding back to a cover, Quick Settings and
reminders), or returning from background. Existing cover readiness, access
control, Device Owner, authentication, and navigation code runs normally.
The real UI is not composed until the animation finishes; no dialogs,
buttons or unrelated app branding are presented through the splash.

## Verification

Run the debug unit and instrumentation suites. ActivityScenario reaching
RESUMED or a ready ViewModel does not mean the splash has finished. Main
activity UI tests with a launcher entry must use the instrumentation
`awaitMainScreen()` helper (wait for the real `main_screen` semantics node,
then assert the splash is absent) before interacting with the destination or
asserting that controls or onboarding are absent. For expected tutorial
spotlights, wait for the measured target as well. This keeps the production
animation enabled and all existing assertions intact, including on relaunch.

Verify cold starts of all five aliases in both light and dark themes on
Android 8–11 and Android
12+, especially Samsung One UI; check the logo shows its whole non-round
shape, no white wrapper, no masked system image, and transitions to the
correct activity. Also check warm resume, configuration recreation,
unlock/return from each cover and calendar notification entry. The CI
emulator matrix is not a substitute for checking OEM launchers on real devices.
