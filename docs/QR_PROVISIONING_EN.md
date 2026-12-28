# Device Owner QR provisioning

## Purpose

Bluetooth Disable uses Android Device Policy and can operate as a Device Policy Controller (DPC).

For system-level Bluetooth blocking, the application must be assigned as **Device Owner**. One supported assignment method is QR provisioning through Android Setup Wizard during the device's initial setup.

Full step-by-step instructions for **QR** and **ADB** are published on the project website:

https://bluetoothdisable.app/

## Requirements

QR provisioning requires:

- Android 8.0 (API 26) or newer;
- Device Owner provisioning support from the device and firmware;
- Android initial setup;
- network access to download the APK;
- no incompatible Device Owner or other device state that blocks provisioning.

On most devices, QR provisioning is used after a factory reset. Exact requirements and the way QR mode is opened depend on the Android version and device manufacturer.

Back up important data before resetting the device.

## What the QR code contains

The QR code contains a standard Android provisioning payload with:

- the application's Device Admin component;
- the APK download URL;
- the APK checksum.

The fields used are:

```text
android.app.extra.PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME
android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION
android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM
```

The provisioning payload does not contain user data, passwords, or application signing keys.

## APK integrity verification

SHA-256 is calculated for the published APK. The checksum is converted to URL-safe Base64 and included directly in the provisioning payload, which is then encoded into the QR code.

Android Setup Wizard uses this checksum to verify the downloaded APK before assigning Device Owner.

The checksum is bound to the exact APK bytes. If the APK is rebuilt or modified, a new checksum and a new QR code are required.

## Current QR code

The stable QR code for the latest published version is stored at:

```text
docs/bluetooth-disable-device-owner-qr.png
```

It is used by the root README and the app's built-in help. When the latest stable
release is published or edited, **Update Published Release QR** prepares a separate
branch with the new PNG and adds a pull request creation link to the run summary.
Create the PR manually, wait for **CI Gate** to pass, then merge it into `main`.
The repository shows the previous QR until that merge. The workflow does not push
directly to protected `main` and does not require permission for Actions to create PRs.

To prepare the update again, use **Run workflow** on `main`. Reruns reuse the existing
branch for the same PNG. Before merging, check that the PR is for the current stable release.

The QR image is also attached to the GitHub Release. The project website loads the QR from the latest release; if the PNG is unavailable, the website can generate the same provisioning payload locally from the APK URL and the published SHA-256 digest.

### QR in the Android app

Opening the QR guide or pressing "Refresh QR code" requests the public
GitHub API `/repos/alcovaibe/Bluetooth-disabler/releases/latest`.
Only the latest stable published release is accepted; drafts and
prereleases are rejected. The app downloads the published
`bluetooth-disable-device-owner-qr.png` tied to the returned release tag.
HTTPS URLs, size, PNG SHA-256 digest and image format are verified.
Android Setup Wizard still verifies the APK's own SHA-256 during provisioning.

While loading or after an error, there is no displayed QR and copying or
saving is disabled; the user can retry. No QR is bundled in the APK,
previously retrieved codes are not used as a fallback, and the QR guide does
not poll releases in the background. The instructions remain available
offline. GitHub may receive the IP address for the request. The README and
web-help PNG is updated by the separate workflow described above and is not
a fallback source for the native guide.

A separate provisioning JSON file is not required because all data needed by Android Setup Wizard is already encoded inside the QR code.

## Compatibility

Device Owner provisioning behavior depends on:

- the Android version;
- the device manufacturer;
- the Android Setup Wizard implementation;
- firmware or enterprise restrictions;
- whether initial device setup has already been completed.

On some devices, QR provisioning may be unavailable or may start differently from standard Android.

If QR provisioning is unavailable, the alternative ADB assignment method is documented on the project website.

## Additional information

The release workflow that builds the provisioning payload, calculates SHA-256, and generates the QR code:

[`.github/workflows/release.yml`](../.github/workflows/release.yml)

Full user instructions for Device Owner setup through QR and ADB:

https://bluetoothdisable.app/
