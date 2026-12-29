#!/usr/bin/env bash
# archive.sh <archive path> <build number>
# Archives without an Apple account, then signs ad hoc only to carry the entitlements. The export step replaces that
# signature with Apple's distribution certificate. (Archiving with automatic signing needs a registered test device.)
set -euo pipefail
ARCHIVE=$1
bash tools/xcb.sh archive -configuration Release -destination "generic/platform=iOS" -archivePath "$ARCHIVE" CURRENT_PROJECT_VERSION="$2"
APP="$ARCHIVE/Products/Applications/Gozet.app"
EXT="$APP/PlugIns/GozetWidget.appex"
codesign -f -s - --entitlements GozetWidget/GozetWidget.entitlements "$EXT"
codesign -f -s - --entitlements Gozet/Gozet.entitlements "$APP"
codesign --verify --deep "$APP"
for b in "$APP" "$EXT"; do
  echo "$(basename "$b"): $(plutil -extract CFBundleIdentifier raw "$b/Info.plist") $(plutil -extract CFBundleShortVersionString raw "$b/Info.plist") ($(plutil -extract CFBundleVersion raw "$b/Info.plist"))"
  codesign -d --entitlements - --xml "$b" 2>/dev/null | plutil -p -
  test -f "$b/PrivacyInfo.xcprivacy"
  # iPhone only: with iPad in it, App Store Connect asks for iPad pictures, and iPad can't be taken back after a release.
  family="$(plutil -extract UIDeviceFamily json -o - "$b/Info.plist" | tr -d '[:space:]')"
  echo "$(basename "$b") UIDeviceFamily: $family"
  [ "$family" = "[1]" ] || { echo "::error::$(basename "$b") is not iPhone only."; exit 1; }
done
test "$(plutil -extract CFBundleVersion raw "$APP/Info.plist")" = "$(plutil -extract CFBundleVersion raw "$EXT/Info.plist")"
test -d "$APP/legal/tr"
du -sh "$APP"
