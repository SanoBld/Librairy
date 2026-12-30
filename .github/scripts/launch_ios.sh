#!/usr/bin/env bash
# Builds every app of $APPS for the iPhone simulator, installs it, opens it and checks that it stays open:
# a missing permission text or a wrong Info.plist only shows there. Pictures go to launch/.
set -u
mkdir -p launch
DEVICE=$(xcrun simctl list devices available -j | python3 -c '
import json, sys
devices = json.load(sys.stdin)["devices"]
runtimes = sorted((r for r in devices if "iOS" in r), key=lambda r: [int(n) for n in r.split("iOS-")[1].split("-")], reverse=True)
print(next(d["udid"] for r in runtimes for d in devices[r] if d["name"].startswith("iPhone")))')
xcrun simctl boot "$DEVICE"
xcrun simctl bootstatus "$DEVICE" -b
FAILED=0
for app in $APPS; do
  ID="${app%%:*}"; NAME="${app##*:}"; PKG="com.sanobld.suite.$ID"
  if ! (cd iosApp && xcodebuild -project iosApp.xcodeproj -scheme "$ID" -configuration Debug \
      -sdk iphonesimulator -destination "id=$DEVICE" -derivedDataPath build ARCHS=arm64 build) > "launch/$ID-build.log" 2>&1; then
    echo "::error::$NAME does not build for the simulator"
    grep -E '^e: |error: ' "launch/$ID-build.log" | head -30
    FAILED=1
    continue
  fi
  xcrun simctl install "$DEVICE" "iosApp/build/Build/Products/Debug-iphonesimulator/$NAME.app" || { FAILED=1; continue; }
  # "com.sanobld.suite.clock: 1234": apps of the simulator are processes of this Mac
  PID=$(xcrun simctl launch "$DEVICE" "$PKG" | awk '{print $NF}')
  sleep 15
  xcrun simctl io "$DEVICE" screenshot "launch/$ID.png"
  if [ -n "$PID" ] && kill -0 "$PID" 2>/dev/null; then
    echo "$NAME opens"
  else
    echo "::error::$NAME does not open"
    xcrun simctl spawn "$DEVICE" log show --last 1m --predicate "processImagePath CONTAINS '$NAME'" | tail -40
    FAILED=1
  fi
  xcrun simctl terminate "$DEVICE" "$PKG" || true
done
exit $FAILED
