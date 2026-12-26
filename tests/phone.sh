#!/usr/bin/env bash
# Installs the test build on the running (virtual) phone, plays it, and collects the screenshots in phone/.
set -uo pipefail
pkg=uk.titanejstudios.tileanderror.test
mkdir -p phone
adb shell dumpsys package com.google.android.webview | grep -m1 versionName || true
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb logcat -c || true
timeout 900 adb shell am instrument -w "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee phone/result.txt
adb pull "/sdcard/Android/data/$pkg/files/." phone/ || true
for f in phone/*.jpg; do echo "PIC $f"; base64 -w0 "$f"; echo; echo "ENDPIC"; done
adb logcat -d -s TileAndError:* AndroidRuntime:E chromium:E > phone/log.txt || true
if ! grep -q "^OK (" phone/result.txt; then tail -60 phone/log.txt; exit 1; fi
