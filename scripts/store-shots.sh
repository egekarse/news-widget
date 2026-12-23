#!/bin/bash
# Store screenshots in Turkish, 1080 x 2160, with the debug build's invented sample stories (no real outlets or photos).
set -x
PKG=com.ege.newswidget
mkdir -p store
tap_text() {
  python3 - "$1" <<'PY'
import re, subprocess, sys, time, xml.etree.ElementTree as ET
label = re.compile(sys.argv[1], re.IGNORECASE)
for attempt in range(4):
    if attempt: time.sleep(1.5)
    subprocess.run(['adb', 'shell', 'uiautomator', 'dump', '/sdcard/ui.xml'], capture_output=True, timeout=30)
    xml = subprocess.run(['adb', 'shell', 'cat', '/sdcard/ui.xml'], capture_output=True, text=True, timeout=10).stdout
    if '<' not in xml: continue
    for n in ET.fromstring(xml[xml.find('<'):]).iter('node'):
        if label.search(n.get('text', '') or '') or label.search(n.get('content-desc', '') or ''):
            x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
            subprocess.run(['adb', 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)], timeout=10)
            print('tapped', sys.argv[1]); sys.exit(0)
print('not found', sys.argv[1]); sys.exit(1)
PY
}
shot() { adb shell cmd statusbar collapse; sleep 1; timeout 40 adb exec-out screencap -p > "store/$1.png"; }
adb shell wm size 1080x2160
adb shell wm density 420
# A clean status bar: fixed clock, full battery and signal, no notifications.
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4
adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e level 4 -e datatype none
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
timeout 120 adb install -r gozet.apk || exit 1
adb shell cmd locale set-app-locales $PKG --locales tr-TR
sleep 60
demo() {
  adb shell am broadcast -a com.android.systemui.demo -e command enter
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
}
demo
adb shell run-as $PKG mkdir -p no_backup
adb shell run-as $PKG touch no_backup/emulator-tests no_backup/smoke-gate no_backup/store-demo
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell cmd uimode night no
timeout 90 adb shell am start -W -n $PKG/.MainActivity
sleep 10; shot a-karsilama
tap_text "^Sonraki$"; sleep 3
tap_text "^Sonraki$"; sleep 3
tap_text "^Sonraki$"; sleep 3
tap_text "Ekin sesini indir" && { sleep 2; tap_text "Şimdi indir"; sleep 40; }
shot 5-ses-ve-tema
tap_text "Okumaya başla"; sleep 3
# skip_welcome marks the battery and update prompts as already asked.
adb shell am force-stop $PKG
timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true
sleep 5; adb shell am force-stop $PKG; demo
timeout 90 adb shell am start -W -n $PKG/.MainActivity
sleep 25; shot 1-gundem
adb shell am force-stop $PKG; timeout 90 adb shell am start -W -n $PKG/.MainActivity -a $PKG.OPEN_ARTICLE -d "https://ornek.gozet.web.app/ruzgar-0" --es title "'Rüzgârdan elektrik üretiminde yeni rekor'" --es source "'Kent Postası'" --ez reader true
sleep 8
tap_text "Yapay zekâ özeti" && sleep 3
tap_text "Özeti göster|Göster" ; sleep 10
shot 2-okuyucu-ozet
adb shell input keyevent BACK; sleep 2
adb shell am force-stop $PKG; timeout 90 adb shell am start -W -n $PKG/.MainActivity --es screen settings
sleep 5; tap_text "^Bildirimler$"; sleep 4; shot 4-bildirim-ayarlari
adb shell input keyevent 3; sleep 2
timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez pin_widget true
sleep 4
tap_text "add|ekle|Ekle"
sleep 4
adb shell input keyevent 3
sleep 45; shot 3-widget
adb shell cmd uimode night yes; sleep 3
adb shell am force-stop $PKG; timeout 90 adb shell am start -W -n $PKG/.MainActivity
sleep 15; shot 6-koyu-tema
adb shell am force-stop $PKG; timeout 90 adb shell am start -W -n $PKG/.MainActivity --es screen settings
sleep 5; shot 7-ayarlar-koyu
ls -la store
