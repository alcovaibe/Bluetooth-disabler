# Disposable Device Owner probe

Separate Gradle project. No dependency from the Bluetooth Disable app. Only the debug
source set contains the lab administrator and instrumentation. No external libraries.
The [Android reference](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#clearDeviceOwnerApp(java.lang.String))
deprecates this irreversible test API from API 26. A pass cannot authorize production use.

## Manual run

Use the repository JDK and Gradle wrapper, SDK Platform 37, platform-tools and Bash.
From the repository root build with
`./gradlew -p tools/owner-lab assembleDebug`. Building does not start the test.

Only with explicit permission, boot a **new disposable** stock phone AVD with no
accounts, other admins or personal data. Confirm its serial in `adb devices`.
The script checks emulator properties but cannot prove the AVD is disposable.
For example, for emulator-5554 only, run
`bash tools/owner-lab/run.sh emulator-5554 --confirm-disposable-emulator-5554`.
Use a host timeout of 3 minutes. Never reuse a test image or retry the call after
a timeout. Retire that AVD even on failure. The runner performs no reset or uninstall.

The runner installs only the test APK, provisions its receiver, commits a random
marker and calls clear once. A fresh process checks owner and admin absence and
reads the marker even when the first instrumentation loses its result. Missing
return status is inconclusive. Record setup failures separately from API failures.

## Evidence still required

Run independently on API 26–37 including available Android 17 minor images.
Record image revision, API, ABI, provisioning result, call result, verification
and exit code for each run. All images are pending. This minimal experiment
does not exercise Bluetooth policies, runtime grants, real app data, reboot,
authentication or OEM firmware. Those require separate acceptance tests.
