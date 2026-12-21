# Device Owner verification

Open **Device Owner setup → Verify assignment** (from the unmanaged home screen or About).
The screen reads the assignment of Bluetooth Disable itself via the existing
`DeviceOwnerManager` / `DevicePolicyManager.isDeviceOwnerApp(packageName)` on entry
and each time **Check again** is tapped. It never requests admin access, changes
restrictions, or infers whether a different app owns the device from a negative
result. No network request or new dependency is required.

The shared Android Compose screen supports light/dark app settings, Russian and
English resources, a success or warning icon, a scrollable status card and a
bottom refresh button. The light warning uses a pale amber circle, dark amber
phone and red warning badge. Colors are local to the screen; the global theme
and other guide destinations are unchanged. Back returns to the guide.

## Verification

- Four Android Studio previews cover both assignment states and themes.
- `DeviceOwnerVerificationInstrumentedTest` verifies localized result text,
  initial read, refresh in both directions and back navigation for both themes.
- `ProvisioningGuideInstrumentedTest` verifies the menu opens the real screen
  instead of the placeholder, the refresh action works, and back returns to the guide.
- On a physical device or emulator, open the verification screen before and after
  provisioning; press Check again and compare with the platform assignment state.
  Review the four visual combinations and larger font sizes.
- Run the existing Android CI / `connectedDebugAndroidTest` on a configured SDK.
