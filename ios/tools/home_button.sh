#!/usr/bin/env bash
# CI only ([card]): the bars on an iPhone with a home button, which has no home indicator. Test, then two pictures.
set -uo pipefail
xcrun simctl shutdown "$SIM" 2>/dev/null
RT=$(xcrun simctl list runtimes -j | python3 -c "import json,sys; r=[x for x in json.load(sys.stdin)['runtimes'] if x['isAvailable'] and x['identifier'].find('iOS')>0]; print(sorted(r,key=lambda x:[int(n) for n in x['version'].split('.')])[-1]['identifier'])")
SE=$(xcrun simctl create GozetSE com.apple.CoreSimulator.SimDeviceType.iPhone-SE-3rd-generation "$RT") || exit 1
xcrun simctl boot "$SE"; xcrun simctl bootstatus "$SE" -b >/dev/null
LOCAL_SIGN=1 bash tools/xcb.sh test-without-building -destination "id=$SE" -only-testing:GozetUITests/FeatureTests/testBarsWorkDownToTheHomeIndicator -only-testing:GozetUITests/FeatureTests/testCardButtonsShareTheStrip -only-testing:GozetUITests/FeatureTests/testMenuAndSwipesChangeTheSection -retry-tests-on-failure -test-iterations 2
OK=$?
xcrun simctl status_bar "$SE" override --time 09:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3
xcrun simctl install "$SE" /tmp/dd/Build/Products/Debug-iphonesimulator/Gozet.app
for s in "akis" "haber -reader" "son -topic LATEST" "menu -sidemenu"; do
  xcrun simctl terminate "$SE" com.aegeanworks.gozet 2>/dev/null
  xcrun simctl launch "$SE" com.aegeanworks.gozet -AppleLanguages "(tr)" -AppleLocale tr_TR -demo -store ${s#* } >/dev/null
  sleep 12; xcrun simctl io "$SE" screenshot "/tmp/shots/dugmeli-${s%% *}-acik.png" >/dev/null 2>&1
done
exit $OK
