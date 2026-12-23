#!/usr/bin/env bash
# Short list of the real errors of build.log, shown on the run summary page.
{
  echo '### Build errors'
  echo '```'
  grep -E '^e: |: error: ' build.log | sed -E 's#^e: ##; s#(file://)?[^ ]*/(core|apps|iosApp)/#\2/#' | awk '!seen[$0]++' | head -80
  grep -E 'What went wrong' -A2 build.log | head -12
  grep -E ' FAILED$' build.log | head -30
  echo '```'
} | tee -a "$GITHUB_STEP_SUMMARY"
