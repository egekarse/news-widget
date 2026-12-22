#!/usr/bin/env bash
# xcodebuild without signing, printing only what matters: xcb.sh <action> [arguments]
xcodebuild "$1" -project Gozet.xcodeproj -scheme Gozet -derivedDataPath /tmp/dd "${@:2}" \
  CODE_SIGNING_ALLOWED=NO COMPILER_INDEX_STORE_ENABLE=NO > /tmp/build.log 2>&1
code=$?
if [ $code -ne 0 ]; then
  grep -E "error:|: error|failed|\*\* |Fatal" /tmp/build.log | sort -u | head -80
  tail -15 /tmp/build.log
else
  grep -E "warning: |Executed |\*\* " /tmp/build.log | grep -v appintents | sort -u | head -40
fi
exit $code
