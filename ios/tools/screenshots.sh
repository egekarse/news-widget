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

launch "${TR[@]}"; shot 01-welcome 8
launch "${TR[@]}" -demo; shot 02-gundem 25
for s in reader widget settings categories countries legal; do
  launch "${TR[@]}" -demo "-$s"; shot "03-$s" $([ "$s" = reader ] || [ "$s" = widget ] && echo 30 || echo 6)
done
for t in FORYOU LATEST WORLD s:economy TECHNOLOGY; do
  launch "${TR[@]}" -demo -topic "$t"; shot "04-${t//:/-}" 20
done
xcrun simctl ui "$SIM" appearance dark
launch "${TR[@]}" -demo; shot 05-dark-gundem 20
launch "${TR[@]}" -demo -reader; shot 05-dark-reader 25
launch "${TR[@]}" -demo -widget; shot 05-dark-widget 25
xcrun simctl ui "$SIM" appearance light
xcrun simctl ui "$SIM" content_size accessibility-large
launch "${TR[@]}" -demo; shot 06-large-text 20
xcrun simctl ui "$SIM" content_size large
launch -AppleLanguages "(en)" -AppleLocale en_US -demo; shot 07-english 20
xcrun simctl spawn "$SIM" log show --last 15m --style compact --predicate 'process == "Gozet" AND messageType == fault' 2>/dev/null | tail -40 > "$OUT/faults.txt"
ls ~/Library/Logs/DiagnosticReports 2>/dev/null | grep -i gozet && { cp ~/Library/Logs/DiagnosticReports/*ozet* "$OUT/"; echo "CRASHED"; exit 1; }
exit 0
