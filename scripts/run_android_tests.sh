#!/usr/bin/env bash
set -euo pipefail

mkdir -p app/build/android-ci
capture_logcat() {
  local result=$?
  adb logcat -d -v threadtime > app/build/android-ci/logcat.txt 2>&1 || true
  if (( result != 0 )); then
    tail -n 200 app/build/android-ci/logcat.txt
  fi
  exit "$result"
}
trap capture_logcat EXIT
adb logcat -c || true
# API 35 has reproducibly opened a Nexus Launcher ANR dialog during boot.
# Recover only that system launcher, before installing/running any app tests;
# do not suppress app crash/ANR dialogs or retry failed assertions.
if [[ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" == 35 ]]; then
  for attempt in {1..30}; do
    windows="$(adb shell dumpsys window windows | tr -d '\r')"
    if grep -q 'Application Not Responding: com.google.android.apps.nexuslauncher' <<< "$windows"; then
      echo "Recovering API 35 launcher from boot-time ANR (attempt $attempt)"
      adb shell am force-stop com.google.android.apps.nexuslauncher
      adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME
    elif grep -Eq 'mCurrentFocus=.*com.google.android.apps.nexuslauncher' <<< "$windows"; then
      break
    fi
    sleep 2
  done
  windows="$(adb shell dumpsys window windows | tr -d '\r')"
  if grep -q 'Application Not Responding: com.google.android.apps.nexuslauncher' <<< "$windows"; then
    echo "API 35 launcher ANR persists before tests" >&2
    exit 1
  fi
fi
adb shell settings put secure show_ime_with_hard_keyboard 0

./gradlew connectedDebugAndroidTest
python3 scripts/verify_android_test_results.py
adb pull /data/local/tmp/calendar-previews app/build/calendar-previews
