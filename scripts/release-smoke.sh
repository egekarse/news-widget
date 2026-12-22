#!/bin/bash
# Smoke test of the Play bundle's release code (R8, release App Check, no test hooks).
# Installs the universal APK made from the AAB, walks the first run and the main screens,
# and fails on any crash. Taps are best effort; screenshots show where it got to.
set -x
PKG=com.ege.newswidget
mkdir -p shots
tap() {
  python3 - "$1" <<'PY'
import re, subprocess, sys, xml.etree.ElementTree as ET
label = re.compile(sys.argv[1], re.I)
subprocess.run(['adb', 'shell', 'uiautomator', 'dump', '/sdcard/ui.xml'], capture_output=True, timeout=30)
xml = subprocess.run(['adb', 'shell', 'cat', '/sdcard/ui.xml'], capture_output=True, text=True, timeout=10).stdout
for n in ET.fromstring(xml[xml.find('<'):]).iter('node'):
    if label.search(n.get('text', '') or n.get('content-desc', '')):
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        subprocess.run(['adb', 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)], timeout=10)
        print('tapped', sys.argv[1]); sys.exit(0)
print('not found', sys.argv[1]); sys.exit(1)
PY
}
shot() { timeout 40 adb exec-out screencap -p > "shots/$1.png"; }
alive() { adb shell pidof $PKG >/dev/null || { echo "Gözet is not running"; exit 1; }; }
timeout 120 adb install -r gozet-universal.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb logcat -b crash -v brief > crashes.txt &
timeout 90 adb shell am start -W -n $PKG/.MainActivity
sleep 10; shot 01-welcome; alive
for step in 2 3 4; do tap "^Next$" || true; sleep 3; shot "0$step-onboarding"; done
tap "18 or older" || true; tap "accept the terms" || true; sleep 1
tap "Start reading|Continue|Accept" || true
sleep 25; shot 05-news; alive
adb shell input swipe 900 1300 150 1300 250; sleep 10; shot 06-next-tab; alive
adb shell input tap 540 700; sleep 12; shot 07-story; alive
adb shell input keyevent 4; sleep 2
adb shell input tap 80 180; sleep 3; shot 08-menu; alive
tap "Settings" || true; sleep 4; shot 09-settings; alive
tap "Legal|About" || true; sleep 3; shot 10-legal; alive
sleep 5
kill %1 2>/dev/null
if grep -E "FATAL EXCEPTION|AndroidRuntime" crashes.txt; then cat crashes.txt; exit 1; fi
echo "No crash in the release build."
