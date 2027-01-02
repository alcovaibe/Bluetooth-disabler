#!/usr/bin/env bash
set -euo pipefail
serial=${1:-}
[[ $serial =~ ^emulator-[0-9]+$ && ${2:-} == "--confirm-disposable-$serial" ]] || exit 2
device() { adb -s "$serial" "$@"; }
prop() { device shell getprop "$1" | tr -d '\r'; }
[[ $(prop ro.kernel.qemu) == 1 ]]
[[ $(prop ro.hardware) =~ ^(ranchu|goldfish) ]]
[[ $(device shell am get-current-user | tr -d '\r') == 0 ]]
pkg=org.example.ownerlab
packages=$(device shell pm list packages -u "$pkg")
[[ -z $packages ]]
shopt -s nullglob
apk=(tools/owner-lab/build/outputs/apk/debug/*.apk)
[[ ${#apk[@]} == 1 ]]
marker=$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')
echo "API $(prop ro.build.version.sdk) / $(prop ro.build.version.incremental)"
device install -t "${apk[0]}"
device shell dpm set-device-owner "$pkg/.Admin"
probe() {
    local output
    output=$(device shell am instrument -w -e phase "$1" -e marker "$marker" "$pkg/.Probe" | tr -d '\r') || return 1
    printf '%s\n' "$output"
    grep -Fxq "INSTRUMENTATION_RESULT: verified=$1" <<<"$output" &&
        grep -Fxq "INSTRUMENTATION_CODE: -1" <<<"$output"
}
returned=yes
probe clear-once || returned=no
device shell am force-stop "$pkg"
probe verify || { echo "Unverified. Do not retry removal." >&2; exit 1; }
[[ $returned == yes ]] || { echo "State verified but call result unknown." >&2; exit 1; }
echo "PASS: lab owner and admin absent, marker preserved"
