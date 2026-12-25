#!/usr/bin/env bash
# xcodebuild without an Apple account, printing only what matters: xcb.sh <action> [arguments]
# LOCAL_SIGN=1 signs for the simulator, which the app group (app and widget sharing data) needs.
if [ -n "${LOCAL_SIGN:-}" ]; then sign=(CODE_SIGN_IDENTITY=- CODE_SIGN_STYLE=Manual); else sign=(CODE_SIGNING_ALLOWED=NO); fi
xcodebuild "$1" -project Gozet.xcodeproj -scheme Gozet -derivedDataPath /tmp/dd "${@:2}" \
  "${sign[@]}" COMPILER_INDEX_STORE_ENABLE=NO > /tmp/build.log 2>&1
code=$?
if [ $code -ne 0 ]; then
  grep -E "error:|: error|failed|REPLAY |\*\* |Fatal" /tmp/build.log | cut -c1-300 | sort -u | head -120
  tail -15 /tmp/build.log | cut -c1-300
else
  grep -E "warning: |RANKING |REPLAY |Executed |\*\* " /tmp/build.log | grep -v appintents | sort -u | head -90
  # A tap test may pass on its second try; which one needed it is worth knowing.
  grep -E "Tests\.swift:[0-9]+: error|Test Case .* failed" /tmp/build.log | sort -u | cut -c1-400 | head -10 || true
fi
exit $code
