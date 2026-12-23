#!/usr/bin/env bash
# Runs the debug app in the simulator and saves screenshots to /tmp/shots.
set -uo pipefail
OUT=/tmp/shots
mkdir -p "$OUT"
APP=/tmp/dd/Build/Products/Debug-iphonesimulator/Gozet.app
ID=com.aegeanworks.gozet
xcrun simctl boot "$SIM" 2>/dev/null
xcrun simctl bootstatus "$SIM" -b >/dev/null
xcrun simctl status_bar "$SIM" override --time 09:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3
xcrun simctl install "$SIM" "$APP" || exit 1
shot() { sleep "${2:-3}"; xcrun simctl io "$SIM" screenshot "$OUT/$1.png" >/dev/null 2>&1 && echo "$1"; }
TR=(-AppleLanguages "(tr)" -AppleLocale tr_TR)
launch() { xcrun simctl terminate "$SIM" $ID 2>/dev/null; xcrun simctl launch "$SIM" $ID "$@" >/dev/null || echo "LAUNCH FAILED: $*"; }

has() { [[ " ${SETS:-main dark extra} " == *" $1 "* ]]; }

if has main; then
  launch "${TR[@]}"; shot 01-welcome 6
  launch "${TR[@]}" -demo; shot 02-gundem 15
  launch "${TR[@]}" -demo -reader; shot 03-reader 18
  launch "${TR[@]}" -demo -widget; shot 03-widget 15
  launch "${TR[@]}" -demo -settings; shot 03-settings 5
  launch "${TR[@]}" -demo -sources; shot 03-sources 5
  launch "${TR[@]}" -demo -tab-following; shot 03-following 15
  launch "${TR[@]}" -demo -tab-saved; shot 03-saved-empty 5
  launch "${TR[@]}" -demo -black; shot 03-black 15
  launch "${TR[@]}" -demo -outlet "Merlin’in Kazanı"; shot 03-merlin 12
  # An outlet that comes through Google News, so the link has to be decoded first.
  launch "${TR[@]}" -demo -outlet T24; shot 03-google-news 15
fi
if has store; then
  launch "${TR[@]}" -demo; shot store-1-gundem 18
  launch "${TR[@]}" -demo -outlet Arkeofili; shot store-2-okuyucu 18
  launch "${TR[@]}" -demo -topic WORLD; shot store-3-dunya 18
  launch "${TR[@]}" -demo -tab-following; shot store-4-takip 18
  launch "${TR[@]}" -demo -sources; shot store-5-kaynaklar 12
  launch "${TR[@]}" -demo -categories; shot store-6-kategoriler 12
  launch "${TR[@]}" -demo -settings; shot store-7-ayarlar 12
  launch "${TR[@]}" -demo -widget; shot check-widget 18
  launch "${TR[@]}" -demo -black -topic TECHNOLOGY; shot store-8-siyah-tema 18
fi
if has dark; then
  xcrun simctl ui "$SIM" appearance dark
  launch "${TR[@]}" -demo; shot 05-dark-gundem 12
  launch "${TR[@]}" -demo -reader; shot 05-dark-reader 15
  xcrun simctl ui "$SIM" appearance light
fi
if has extra; then
  for s in categories countries legal; do launch "${TR[@]}" -demo "-$s"; shot "04-$s" 4; done
  for t in FORYOU LATEST WORLD s:economy; do launch "${TR[@]}" -demo -topic "$t"; shot "04-${t//:/-}" 12; done
  xcrun simctl ui "$SIM" content_size accessibility-large
  launch "${TR[@]}" -demo; shot 06-large-text 12
  xcrun simctl ui "$SIM" content_size large
  launch -AppleLanguages "(en)" -AppleLocale en_US -demo; shot 07-english 12
fi
ls ~/Library/Logs/DiagnosticReports 2>/dev/null | grep -i gozet && { cp ~/Library/Logs/DiagnosticReports/*ozet* "$OUT/"; echo "CRASHED"; exit 1; }
exit 0
