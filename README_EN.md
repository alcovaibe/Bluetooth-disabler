# Bluetooth Disable

**Language:** [Русский](README.md) | [English](README_EN.md)

[![Download count](https://bluetoothdisable-downloads.ivanzavalov391.workers.dev/downloads-en.svg)](https://github.com/alcovaibe/Bluetooth-disabler/releases)

**Bluetooth Disable** is an Android application for managing system-level device restrictions. When assigned as **Device Owner**, it can restrict Bluetooth, cameras and the microphone through Android Device Policy.

It also provides functional Cover Modes, Device Owner verification, installation guidance and Quick Settings tiles.

**Official website:** [bluetoothdisable.app](https://bluetoothdisable.app) · [Releases](https://github.com/alcovaibe/Bluetooth-disabler/releases) · [Changelog](CHANGELOG.md) · [Roadmap](ROADMAP.md)

## Project status

| Platform | Status |
| --- | --- |
| Android 8.0+ (API 26+) | Stable releases; system restrictions and Cover Mode |
| Windows 10 2004+ / Windows 11 | In development: interface and local Bluetooth adapter discovery; adapter control is not available yet |
| Linux, macOS, iOS | Planned; no public releases yet |

The features below describe the Android application. See the [Windows development documentation](windows/README.md) for the Windows implementation.

## Download

The latest stable version is available in [GitHub Releases](https://github.com/alcovaibe/Bluetooth-disabler/releases/latest). For regular installation, download the APK from the Assets section; installing the APK alone does not grant Device Owner status.

See [CHANGELOG.md](CHANGELOG.md) for release history.

For Device Owner installation, an automatically updated QR code is also available — see [“Device Owner QR installation”](#device-owner-qr-installation).

## Features

- system-level Bluetooth, camera and microphone restrictions through Device Owner;
- persistence of the restriction after the application is closed or the device is rebooted;
- Quick Settings tiles for the app and microphone controls. Android confirmation hides the microphone tile prompt until removal.
- local calendar notes, encrypted drafts, search and reminders.
- four complete Cover Modes: Calculator, Notes, Calendar, and Gallery;
- a separate hidden access method for each Cover Mode;
- emergency recovery through Android system authentication;
- launcher icon and application name switching;
- English and Russian interfaces;
- light and dark themes;
- operation without root, Shizuku, Magisk, or Accessibility Service.

### Microphone controls

| Mode | Behavior |
| --- | --- |
| **Strict** | The restriction is removed manually in the app. |
| **Calls** | Allows the user to confirm temporary removal of the restriction for a detected system call. |
| **Timer** | Temporarily removes the restriction for a chosen duration, then attempts to restore it. |
| **Manual** | The microphone remains available until the restriction is enabled again. |

Temporary removal affects the **entire device**: other apps with microphone permission can also use it during that period. Android may delay restoring the restriction in the background.

Microphone blocking may affect voice messages and calls, including emergency calls. Before an important call, make sure the microphone is available.

The microphone Quick Settings tile remains visible in Cover Mode, but microphone control through it is unavailable in that mode.

### Device Owner verification and help

The app includes Device Owner setup instructions, a status check, device requirements and a QR provisioning guide. Availability of the troubleshooting screen depends on configuration.

## How device protection works

Main mechanism:

```text
Device Owner
    ↓
DevicePolicyManager
    ↓
UserManager.DISALLOW_BLUETOOTH
    ↓
Android prevents Bluetooth use
```

After applying the Bluetooth restriction, the application checks the effective policy state again. A direct Bluetooth shutdown command is used only as a best-effort way to speed up the visible shutdown of an already active adapter.

Camera protection uses Android's camera-disable policy. Microphone protection uses a system restriction that prevents enabling the microphone. The app checks and displays the restriction state or an error. Availability depends on device capabilities and Android.

Use device restrictions only on devices you own or are authorized to manage. The app relies on Android policy mechanisms and cannot guarantee protection against every possible bypass. Cover Mode is not a separate operating system or an isolated system profile.

## Cover Mode

Cover Modes change the launcher identity of the application and its start screen. Each mode is a separate functional local interface rather than just an icon change.

| Mode | Hidden access | Emergency recovery | Documentation |
| --- | --- | --- | --- |
| **Calculator** | Five-digit code and pressing `=` | Hold the “History” header for 3 seconds | [Calculator Cover Mode](docs/covermode/calculator/en/README.md) |
| **Notes** | Tap the configured secret fragment in the selected note | Hold the `+` button for 3 seconds | [Notes Cover Mode](docs/covermode/notes/en/NOTES_COVER_MODE.md) |
| **Calendar** | Open a note with the configured text on the secret date | Hold the calendar title or the control that returns to today for 3 seconds | [Calendar Cover Mode](docs/covermode/calendar/en/CALENDAR_COVER_MODE.md) |
| **Gallery** | Recovery with Android authentication and an explicit reset | Hold the “Gallery” header for 3 seconds | [Gallery Cover Mode](docs/covermode/gallery/en/GALLERY_COVER_MODE.md) |

Since 1.6.4.5 (51), all four modes share a setup flow. Version 1.7.0 (52) restores the 1.6.4 mode picker layout. Choose a launcher icon, review the steps, tap Continue and confirm activation after setup. Back or Cancel leaves the active mode unchanged. Previously saved notes and imported media remain local.

[Setup architecture and compatibility checks](docs/android/cover-setup.md) · [Plan for comparing local speech models](docs/android/calendar-dictation.md)

Access secrets are not stored in plaintext. Android Keystore-based mechanisms are used for verification.

### Emergency recovery

The recovery flow uses Android system authentication: strong (Class 3) biometrics or available device credentials — PIN, pattern, or password. Recovery also requires a completed Android Keystore cryptographic operation. Android 8–10 and Android 11+ use different supported mechanisms; see the [recovery authentication documentation](docs/android/cover-recovery-authentication.md).

After successful authentication, the user separately confirms the reset of the active Cover Mode. Cancelling authentication or confirmation does not change the current mode.

If the Quick Settings tile has already been added, Bluetooth Disable can also be opened through the tile.

## Privacy and data storage

Bluetooth Disable follows a minimal-permission approach.

The standard `debug` and `release` builds:

- contain no advertising;
- contain no analytics or trackers;
- request `INTERNET` for privacy-policy viewing and update checks through `bluetoothdisable.app`; these clients send no cookies or internal app data, and the privacy viewer does not execute JavaScript;
- The policy opens as a PDF. If the site is unavailable, the update client requests the verified manifest from the public GitHub repository. APK downloads contact GitHub and its file host.
- when the QR guide is opened or refreshed, retrieve public metadata for the latest stable GitHub release and its SHA-256-checked PNG; the instructions work offline, but loading the QR code requires a connection. GitHub receives the IP address during the request;
- check for updates only in the main interface, automatically at most daily or by user request; the website and Cloudflare receive connection metadata, including the IP address;
- do not access location;
- do not scan for or enumerate remote or paired Bluetooth devices;
- do not connect to remote Bluetooth devices;
- do not send notes, photos, or other user data to a server.

The app does not request audio recording permission. Microphone blocking and call detection work without it. The microphone button in the [calendar editor](docs/covermode/calendar/en/CALENDAR_COVER_MODE.md) only shows an explanation. Dictation is unavailable and tapping the button starts no model download.

The supported build types are `debug` and `release`. Configuring Cover Mode requires Device Owner access.

On Android 12+, the `BLUETOOTH_CONNECT` permission is used only for a best-effort attempt to immediately turn off the local Bluetooth adapter. Device Owner can grant this permission to the application through Device Policy.

User data is excluded from Android backup and device-to-device transfer. Additional protection of local state uses Android Keystore keys: if app-private data is transferred to another device without the corresponding non-exportable keys, the application resets the transferred state to a clean-install state.

## Requirements

- Android 8.0 (API 26) or newer;
- Device Owner assignment is required for system-level restrictions;
- suitable hardware is required for camera and microphone functionality.

Device Owner assignment is usually performed during Android initial setup and may require a device reset. Back up any required data before resetting the device.

## Device Owner QR installation

Stable QR code for the latest published build:

![Device Owner QR](docs/bluetooth-disable-device-owner-qr.png)

Basic flow:

1. back up any required data and prepare the device for initial setup;
2. open QR provisioning in Android Setup Wizard and connect to Wi-Fi;
3. scan the QR code above and wait for the APK to be downloaded and verified;
4. complete provisioning and make sure Bluetooth Disable is assigned as Device Owner.

Setup Wizard behavior and the way QR provisioning is opened may vary depending on the Android version and device manufacturer.

[Detailed Device Owner QR provisioning documentation](docs/QR_PROVISIONING_EN.md)

## Build and testing

The project uses Kotlin, Jetpack Compose, Material 3, Android Device Policy, and Android Keystore.

Install JDK 17 and the Android SDK specified in the repository configuration. From the repository root:

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

CI runs unit tests, Android Lint, application builds, and instrumentation tests. The Android CI matrix covers API 26 through 37.2.

Production releases use a separate signing keystore through GitHub Actions secrets or a local `keystore.properties` file.

## Repository structure

| Directory | Purpose |
| --- | --- |
| [app/](app/) | Android application and tests |
| [windows/](windows/) | Windows application, tests and installer |
| [docs/](docs/) | Technical documentation |
| [gradle/](gradle/) | Gradle configuration and version catalog |
| [scripts/](scripts/) | Build and verification scripts |
| [config/](config/) | Project configuration |
| [cloudflare/](cloudflare/) | Related infrastructure |
| [.github/](.github/) | GitHub automation and repository configuration |

## Roadmap

The [roadmap](ROADMAP.md) describes plans for local AI, new Cover Modes, expanded system restrictions, isolated environments and additional platforms. Planned features are not necessarily available today.

## Contributing

Bug fixes, compatibility testing, translations, documentation, accessibility and security improvements are welcome. Read the contribution guidelines and discuss substantial changes through GitHub Issues before implementation.

| Document | Purpose |
| --- | --- |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Contribution, build, testing and Pull Request guidelines |
| [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) | Community conduct |
| [SECURITY.md](SECURITY.md) | Security policy and private vulnerability reporting |
| [CHANGELOG.md](CHANGELOG.md) | Published release history |
| [ROADMAP.md](ROADMAP.md) | Development plans |
| [AGENTS.md](AGENTS.md) | Repository instructions |

## Feedback and security

Report ordinary bugs and feature requests through [GitHub Issues](https://github.com/alcovaibe/Bluetooth-disabler/issues). Search existing issues first. Include the app version and build number, device model, Android version, Device Owner status, provisioning method, expected and actual behavior, and reproduction steps. Remove personal information from attached logs and screenshots.

Report vulnerabilities privately to [support@bluetoothdisable.app](mailto:support@bluetoothdisable.app), following [SECURITY.md](SECURITY.md). Do not publish details of unresolved vulnerabilities in public issues.

## License

Bluetooth Disable is distributed under the **GNU General Public License v3.0 or later (GPL-3.0-or-later)**.

The full license text is available in [LICENSE](LICENSE), with additional information in [LICENSE-NOTICE](LICENSE-NOTICE).
