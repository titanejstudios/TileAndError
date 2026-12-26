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
stuck() { adb logcat -d | grep -E "ANR in uk.titanej" ; }
fail() {
  echo "$1"; collect; tail -60 phone/log.txt; cat phone/update.txt 2>/dev/null
  if stuck; then adb root > /dev/null; sleep 3; adb shell 'cat /data/anr/*' | grep -m1 -A45 '^"main"'; fi
  pics; exit 1
}
pics() {
  python3 -m pip -q install pillow > /dev/null 2>&1
  python3 - <<'PY'
import glob, base64, io
from PIL import Image
for f in sorted(glob.glob('phone/[789]*.png')):
    i = Image.open(f).convert('RGB'); i.thumbnail((400, 900)); b = io.BytesIO(); i.save(b, 'JPEG', quality=60)
    print('PIC', f.replace('.png', '.jpg')); print(base64.b64encode(b.getvalue()).decode()); print('ENDPIC')
PY
}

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
adb shell "$run -e class $class#installsTheUpdate $runner" > phone/update.txt 2>&1 &
shown=no
for i in $(seq 1 45); do
  sleep 2
  focus=$(adb shell dumpsys window | grep -m1 mCurrentFocus)
  [ "$i" = 6 ] && adb exec-out screencap -p > phone/8-update.png
  case "$focus" in *packageinstaller*) shown=yes; break;; esac
done
echo "Android's confirmation shown: $shown"
sleep 2
adb exec-out screencap -p > phone/9-confirm.png
adb shell uiautomator dump /sdcard/w.xml > /dev/null 2>&1
spot=$(adb shell cat /sdcard/w.xml | tr '>' '\n' | grep -iE 'text="(update|install)"' | grep -m1 -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
set -- $spot
[ $# = 4 ] && adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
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
stuck && fail "The app stopped responding at some point"
pics
exit 0
