#!/usr/bin/env bash
# sign_parts.sh <archive path>
# Firebase's ready-made frameworks come with Google's own signature, and the export leaves part of it in place, so App Store
# Connect answers "Invalid Signature". An ad hoc signature takes its place here, which the export replaces with ours.
set -euo pipefail
APP="$1/Products/Applications/Gozet.app"
for f in "$APP"/Frameworks/*.framework; do
  codesign -f -s - "$f" 2>/dev/null
done
codesign -f -s - --entitlements GozetWidget/GozetWidget.entitlements "$APP/PlugIns/GozetWidget.appex"
codesign -f -s - --entitlements Gozet/Gozet.entitlements "$APP"
codesign --verify --deep --strict "$APP"
