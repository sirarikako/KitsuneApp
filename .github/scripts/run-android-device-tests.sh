#!/usr/bin/env bash
set -euo pipefail

expected_api=$1
rounds=${DEVICE_TEST_ROUNDS:-1}
case "$rounds" in 1|3) ;; *) exit 2 ;; esac

report_dir=device-reports/setup
on_exit() {
  local status=$?
  if (( status != 0 )); then
    bash .github/scripts/collect-android-diagnostics.sh "$report_dir/failure" || true
  fi
  exit "$status"
}
trap on_exit EXIT

mkdir -p "$report_dir"
bash .github/scripts/prepare-android-emulator.sh --gestural-ime
actual_api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if [[ "$actual_api" != "$expected_api" ]]; then
  echo "Expected API $expected_api, emulator reports API $actual_api" >&2
  exit 1
fi
printf '%s\n' "$actual_api" | tee "$report_dir/api-level.txt"
adb shell getprop ro.build.fingerprint | tee "$report_dir/build-fingerprint.txt"

run_connected_tests() {
  mkdir -p "$report_dir"
  local status=0
  ./gradlew :app:connectedDebugAndroidTest --rerun --stacktrace --console=plain "$@" \
    2>&1 | tee "$report_dir/gradle.log" || status=$?
  for path in app/build/reports/androidTests app/build/outputs/androidTest-results \
    app/build/outputs/connected_android_test_additional_output; do
    if [[ -d "$path" ]]; then
      cp -a "$path" "$report_dir/"
    fi
  done
  if (( status != 0 )); then
    python3 - "$report_dir/androidTest-results" <<'PYTHON' || true
from pathlib import Path
from sys import argv
from xml.etree import ElementTree

for report in sorted(Path(argv[1]).rglob("TEST-*.xml")):
    for case in ElementTree.parse(report).iter("testcase"):
        for result in case:
            if result.tag in {"failure", "error"}:
                print(f"Failed device test: {case.get('classname')}#{case.get('name')}")
                print("\n".join((result.text or result.get("message") or "").splitlines()[:16]))
PYTHON
  fi
  return "$status"
}

for ((round = 1; round <= rounds; round++)); do
  report_dir="device-reports/round-$round"
  echo "::group::Complete device suite ($round/$rounds)"
  run_connected_tests
  echo '::endgroup::'
done

# Verify calculator and note saving on each API at 320 × 450 dp and 1.5× font scale.
report_dir=device-reports/calculator-short
adb shell wm density 320
adb shell wm size 640x900
adb shell settings put system font_scale 1.5
run_connected_tests '-Pandroid.testInstrumentationRunnerArguments.class=com.kitsuneapp.LedgerLayoutTest#calculatorUsesKeypadAndRestoresExpressionBeforeApplying,com.kitsuneapp.NotesNavigationTest#savesNewNoteWhileKeyboardIsVisible'
adb shell wm size reset
adb shell wm density reset
adb shell settings delete system font_scale
