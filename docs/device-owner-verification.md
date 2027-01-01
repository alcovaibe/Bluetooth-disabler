# Device Owner verification

Open **About → Verify assignment** directly, whether or not Device Owner is assigned.
To open setup instructions, use the blue **Learn how to do it** link on the
unmanaged home screen. The main bottom menu has no Device Owner setup entry,
regardless of assignment. The setup guide contains ADB, QR and device
requirements, but neither verification nor troubleshooting. **About → Troubleshooting**
is available in both ownership states.
The screen reads the assignment of Bluetooth Disable itself via the existing
`DeviceOwnerManager` / `DevicePolicyManager.isDeviceOwnerApp(packageName)` on entry
and whenever **Check again** is tapped while unassigned. On a subsequent screen
entry it checks again, including after assignment or loss of ownership. It never requests admin access, changes
restrictions, or infers whether a different app owns the device from a negative
result. No network request or new dependency is required.

The shared Android Compose screen supports light/dark app settings, Russian and
English resources, a success or warning icon, and a scrollable status card.
Directly underneath is a single menu-style row using the same shared component
as About: **Check again** (refresh icon) when unassigned, or **Remove Device Owner
privileges** (shield removal icon) when assigned. The latter checks assignment again and opens the
[readiness wizard](android/device-owner-removal.md). Returning checks the current
assignment again. This version cannot change Device Owner, restrictions or grants. The light warning uses a pale amber circle, dark amber
phone and red warning badge. Colors are local to the screen; the global theme
and other guide destinations are unchanged. Back from verification returns to About;
Back from the setup guide returns to the home screen. The unassigned message omits
its redundant parenthetical “Device Owner” suffix in both languages.

## Verification

- Four Android Studio previews cover both assignment states and themes.
- `DeviceOwnerVerificationInstrumentedTest` verifies localized result text,
  initial read, mutually exclusive actions, unchanged and newly assigned refresh,
  wizard navigation, external assignment loss, fresh read on reopening and both Back routes.
- `DeviceOwnerTilesInstrumentedTest` covers direct verification and the absence of
  a setup-menu route in both ownership states, the unmanaged help link, exclusively one verification action
  and return navigation.
- `MainNavigationDrawerInstrumentedTest` verifies all five regular menu destinations.
- `ProvisioningGuideInstrumentedTest` checks that verification and troubleshooting
  are absent from setup while ADB, QR and requirements remain available.
- `AboutTroubleshootingInstrumentedTest` covers the new About entry, gate failures,
  fresh authorization, cancellation and Back navigation in both languages and themes.
- On a physical device or emulator, open the verification screen before and after
  provisioning; press Check again when unassigned and compare with the platform
  assignment state. When assigned, check that the removal row opens the wizard and Back returns to verification.
  Review the four visual combinations and larger font sizes.
- Run the existing Android CI / `connectedDebugAndroidTest` on a configured SDK.
