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
  # Invented stories, outlets and drawn pictures only (StoreDemo): no publisher's name, photo or real person in the store.
  launch "${TR[@]}" -demo -store; shot store-1-gundem 18
  launch "${TR[@]}" -demo -store -reader; shot store-3-okuyucu 12
  launch "${TR[@]}" -demo -store -search "hafta sonu"; shot store-4-arama 12
  launch "${TR[@]}" -demo -store -tab-following; shot store-5-takip 12
  launch "${TR[@]}" -demo -store -tab-saved; shot store-6-kayitlar 12
  launch "${TR[@]}" -demo -store -sources; shot store-7-kaynaklar 8
  launch "${TR[@]}" -demo -store -categories; shot store-8-kategoriler 8
  launch "${TR[@]}" -demo -store -black; shot store-9-siyah-tema 12
  launch "${TR[@]}" -demo -store -settings; shot store-10-ayarlar 8
  # The real widget: a UI test adds it while the simulator speaks English, then the simulator restarts in Turkish.
  touch /tmp/store-widget
  LOCAL_SIGN=1 bash tools/xcb.sh test-without-building -destination "id=$SIM" -only-testing:GozetUITests/StoreWidgetTests -retry-tests-on-failure -test-iterations 2
  rm -f /tmp/store-widget
  # The test runner's own icon would show on the Home Screen.
  xcrun simctl listapps "$SIM" | grep -o 'com[A-Za-z.]*xctrunner' | sort -u | while read -r r; do xcrun simctl uninstall "$SIM" "$r"; done
  xcrun simctl spawn "$SIM" defaults write -g AppleLanguages -array tr
  xcrun simctl spawn "$SIM" defaults write -g AppleLocale tr_TR
  xcrun simctl shutdown "$SIM"; xcrun simctl boot "$SIM"; xcrun simctl bootstatus "$SIM" -b >/dev/null
  xcrun simctl status_bar "$SIM" override --time 09:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3
  sleep 20
  launch "${TR[@]}" -demo -store; sleep 15
  xcrun simctl terminate "$SIM" $ID; shot store-2-widget 20
  xcrun simctl spawn "$SIM" defaults write -g AppleLanguages -array en
  xcrun simctl spawn "$SIM" defaults write -g AppleLocale en_US
  xcrun simctl shutdown "$SIM"; xcrun simctl boot "$SIM"; xcrun simctl bootstatus "$SIM" -b >/dev/null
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
