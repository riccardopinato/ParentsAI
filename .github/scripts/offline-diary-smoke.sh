#!/usr/bin/env bash
set -euo pipefail

package=com.aistudio.genitoriai.vpxmbq
runner="$package.test/androidx.test.runner.AndroidJUnitRunner"
test_class=com.example.OfflineDiaryTest

run_test() {
    local output
    output=$(adb shell am instrument -w -e class "$test_class" -e diary_phase "$1" "$runner")
    printf '%s\n' "$output"
    tr -d '\r' <<< "$output" | grep -Fx 'OK (1 test)'
}

adb install app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1

run_test record
adb shell am force-stop "$package"
run_test reopen
