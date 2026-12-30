#!/usr/bin/env bash
# Opens one packaged app and checks that it is still there 20 seconds later: compiling is not enough,
# the trimmed Java of a package can miss what the app needs.
#   open_desktop.sh <program> <name>
set -u
mkdir -p launch
"$1" > "launch/$2.log" 2>&1 &
PID=$!
sleep 20
if ! kill -0 "$PID" 2>/dev/null || grep -qE 'Exception in thread|NoClassDefFoundError|UnsatisfiedLinkError' "launch/$2.log"; then
  echo "::error::$2 does not open"
  head -60 "launch/$2.log"
  kill "$PID" 2>/dev/null
  exit 1
fi
command -v screencapture > /dev/null && screencapture -x "launch/$2.png" || true
kill "$PID" 2>/dev/null
echo "$2 opens"
