#!/usr/bin/env bash
# Installs the test build on the running (virtual) phone, plays it, then updates it to a newer copy
# (newer.apk) the way a player would. Screenshots are collected in phone/.
set -uo pipefail
pkg=uk.titanejstudios.tileanderror.test
run="am instrument -w"
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
files="/sdcard/Android/data/$pkg/files"
class=uk.titanejstudios.tileanderror.UpdateTest
mkdir -p phone
collect() {
  adb pull "$files/." phone/ > /dev/null 2>&1 || true
  rm -f phone/newer.apk
  adb logcat -d -s TileAndError:* AndroidRuntime:E chromium:E > phone/log.txt || true
}
fail() { echo "$1"; collect; tail -60 phone/log.txt; exit 1; }

adb install -r -g app/build/outputs/apk/github/debug/app-github-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/github/debug/app-github-debug-androidTest.apk || exit 1
adb logcat -c || true
# Open once so Android makes the app's folder, then leave the newer copy there.
adb shell am start -W -n "$pkg/uk.titanejstudios.tileanderror.MainActivity" > /dev/null; sleep 4
adb shell mkdir -p "$files"
adb push newer.apk "$files/newer.apk" || exit 1

timeout 900 adb shell "$run -e notClass $class#installsTheUpdate $runner" | tee phone/result.txt
grep -q "^OK (" phone/result.txt || fail "The game tests failed"

echo "Updating the app through the pop-up"
adb shell appops set "$pkg" REQUEST_INSTALL_PACKAGES allow
timeout 240 adb shell "$run -e class $class#installsTheUpdate $runner" | tee phone/update.txt
for i in $(seq 1 20); do
  now=$(adb shell dumpsys package "$pkg" | grep -m1 versionName | tr -d ' \r')
  [ "$now" = "versionName=99.0.0" ] && break
  sleep 3
done
echo "Installed version: $now"
[ "$now" = "versionName=99.0.0" ] || fail "The update was not installed"
adb shell am start -W -n "$pkg/uk.titanejstudios.tileanderror.MainActivity" > /dev/null; sleep 6
adb shell run-as "$pkg" cat shared_prefs/progress.xml | grep -q 'wins&quot;:3' || fail "Progress was lost in the update"
echo "Updated, with progress kept"
collect
for f in phone/[789]*.jpg; do echo "PIC $f"; base64 -w0 "$f"; echo; echo "ENDPIC"; done
