#!/usr/bin/env bash
set -euo pipefail

# connectedDebugAndroidTest uninstalls its APK when finishing. Instead, keep
# a real installed debug APK in place until the screenshot bytes are retrieved.
if (( $# == 0 )); then
  ./gradlew assembleDebug assembleDebugAndroidTest
elif (( $# != 1 )) || [[ $1 != --prebuilt ]]; then
  echo "Usage: $0 [--prebuilt]" >&2
  exit 2
fi

apk="app/build/outputs/apk/debug/app-debug.apk"
test_apk="app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
test -s "$apk"
test -s "$test_apk"
adb install -r "$apk"
adb install -r "$test_apk"

# Set a phone-like viewport. UiAutomation may return the emulator's underlying
# display buffer size instead of the requested logical size.
adb shell wm size 1080x2400
adb shell wm density 420

mkdir -p app/build/about-previews
adb shell am instrument -w -r \
  -e class com.pulse.bluetoothdisable.ui.AboutScreenScreenshotsInstrumentedTest \
  com.pulse.bluetoothdisable.test/androidx.test.runner.AndroidJUnitRunner \
  | tee app/build/about-previews/instrumentation.txt
grep -q 'OK (2 tests)' app/build/about-previews/instrumentation.txt

# ADB may disconnect when the instrumentation process exits, especially if
# the emulator reboots. Recover only the screenshot transfer, never rerun
# or ignore failed instrumentation. Keep the original PNG validation below.
pull_screenshot() {
  local name=$1 dest=$2 attempt status
  local partial="$dest.part" errors="$dest.adb-error"
  for attempt in 1 2 3; do
    if timeout 30s adb exec-out run-as com.pulse.bluetoothdisable cat "files/about-previews/$name" >"$partial" 2>"$errors"; then
      mv "$partial" "$dest"
      rm -f "$errors"
      return 0
    else
      status=$?
    fi
    cat "$errors" >&2
    if (( attempt == 3 )) || { (( status != 124 )) && ! grep -Eiq 'device offline|device .*not found|no devices/emulators found|connection closed|transport error' "$errors"; }; then
      rm -f "$partial" "$errors"
      return "$status"
    fi
    rm -f "$partial" "$errors"
    echo "ADB transfer interrupted for $name; waiting for the emulator (attempt $((attempt + 1))/3)" >&2
    timeout 90s adb wait-for-device || return 1
    timeout 90s bash -c 'until [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" == 1 ]]; do sleep 2; done' || return 1
  done
}

for name in 01-main-screen.png 02-floating-bottom-navigation.png 03-language-bottom-sheet.png 04-theme-bottom-sheet.png 05-about-app.png privacy-first-light.png privacy-update-light.png privacy-decline-light.png privacy-first-dark.png privacy-update-dark.png privacy-decline-dark.png; do
  pull_screenshot "$name" "app/build/about-previews/$name"
done

# Reject textual adb/run-as errors and corrupted or missing files, even if the
# shell command returned 0. These must be actual frames captured by Android.
python3 - <<'PY'
from pathlib import Path
import struct
directory = Path("app/build/about-previews")
expected = (
    "01-main-screen.png", "02-floating-bottom-navigation.png",
    "03-language-bottom-sheet.png", "04-theme-bottom-sheet.png",
    "05-about-app.png",
    "privacy-first-light.png", "privacy-update-light.png", "privacy-decline-light.png",
    "privacy-first-dark.png", "privacy-update-dark.png", "privacy-decline-dark.png",
)
for name in expected:
    content = (directory / name).read_bytes()
    if len(content) < 4096 or not content.startswith(b"\x89PNG\r\n\x1a\n"):
        raise SystemExit(f"Invalid emulator screenshot: {name}")
    width, height = struct.unpack(">II", content[16:24])
    if not (720 <= width <= 1440 and 1200 <= height <= 3000 and height > width):
        raise SystemExit(f"Unexpected emulator screenshot dimensions: {name} ({width}x{height})")
    print(f"{name}: genuine PNG, {width}x{height}, {len(content)} bytes")
PY
