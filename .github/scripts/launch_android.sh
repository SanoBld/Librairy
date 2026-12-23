#!/usr/bin/env bash
# Installs and opens every app of $APPS on the running emulator. Fails when one of them crashes.
# Pictures and logs go to launch/.
set -u
mkdir -p launch
FAILED=0
for app in $APPS; do
  ID="${app%%:*}"; NAME="${app##*:}"; PKG="com.sanobld.suite.$ID"
  adb install -r "dist/$NAME-android.apk" || { FAILED=1; continue; }
  adb logcat -c
  adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 > /dev/null
  sleep 12
  adb exec-out screencap -p > "launch/$ID.png"
  adb logcat -d > "launch/$ID.log"
  if adb shell pidof "$PKG" > /dev/null && ! grep -q "FATAL EXCEPTION" "launch/$ID.log"; then
    echo "$NAME opens"
  else
    echo "::error::$NAME does not open"
    grep -A25 "FATAL EXCEPTION" "launch/$ID.log" | head -40
    FAILED=1
  fi
  adb shell am force-stop "$PKG"
done
exit $FAILED
