# Device Owner verification

Open **About → Verify assignment** directly, whether or not Device Owner is assigned.
To open setup instructions, use **Device Owner setup** in the main bottom menu (available
in both ownership states), or the blue **Learn how to do it** link on the unmanaged home screen.
The setup guide no longer contains a verification entry.
The screen reads the assignment of Bluetooth Disable itself via the existing
`DeviceOwnerManager` / `DevicePolicyManager.isDeviceOwnerApp(packageName)` on entry
and each time **Check again** is tapped. It never requests admin access, changes
restrictions, or infers whether a different app owns the device from a negative
result. No network request or new dependency is required.

The shared Android Compose screen supports light/dark app settings, Russian and
English resources, a success or warning icon, a scrollable status card and a
bottom refresh button. The light warning uses a pale amber circle, dark amber
phone and red warning badge. Colors are local to the screen; the global theme
and other guide destinations are unchanged. Back from verification returns to About;
Back from the setup guide returns to the home screen. The unassigned message omits
its redundant parenthetical “Device Owner” suffix in both languages.

## Verification

- Four Android Studio previews cover both assignment states and themes.
- `DeviceOwnerVerificationInstrumentedTest` verifies localized result text,
  initial read, refresh in both directions and back navigation for both themes.
- `DeviceOwnerTilesInstrumentedTest` covers direct verification and setup-menu routes
  for both ownership states, the unmanaged help link, refresh and return navigation.
- `MainNavigationDrawerInstrumentedTest` verifies all six regular menu destinations.
- `ProvisioningGuideInstrumentedTest` checks that verification is absent from setup
  while ADB, QR, requirements and troubleshooting remain available.
- On a physical device or emulator, open the verification screen before and after
  provisioning; press Check again and compare with the platform assignment state.
  Review the four visual combinations and larger font sizes.
- Run the existing Android CI / `connectedDebugAndroidTest` on a configured SDK.
