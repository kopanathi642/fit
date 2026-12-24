#!/bin/bash
# Installs the app on the running emulator, uses it the way a person would and collects pictures.
PKG=$(grep '^fitx.applicationId=' gradle.properties | cut -d= -f2); OUT=phone-results; mkdir -p $OUT; FAIL=0
adb install -r -t app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
# a slow test phone may show "app is not responding" boxes for its own apps, which would cover FitX
adb shell settings put global hide_error_dialogs 1; sleep 25; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
adb shell settings put system screen_off_timeout 1800000; adb shell settings put secure show_ime_with_hard_keyboard 0; adb logcat -G 8M; adb logcat -c
for T in "$@"; do
  echo "=== $T"
  timeout 900 adb shell am instrument -w -e class "com.kopanathi.fitx.$T" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/${T//[^A-Za-z0-9_]/_}.txt"
  grep -q "^OK (" "$OUT/${T//[^A-Za-z0-9_]/_}.txt" || FAIL=1
done
adb exec-out run-as "$PKG" tar cf - files/shots > $OUT/shots.tar 2>/dev/null; tar xf $OUT/shots.tar -C $OUT 2>/dev/null; rm -f $OUT/shots.tar
adb logcat -d > $OUT/logcat.txt; echo "=== body tracker"; grep "FitXBody" $OUT/logcat.txt | sed 's/.*FitXBody *: //'; echo "=== problems in the phone log"; grep -E "FATAL EXCEPTION|FitX3D|ANR in|Fatal signal" -A 14 $OUT/logcat.txt | grep -vE "^--$" | head -120
exit $FAIL
