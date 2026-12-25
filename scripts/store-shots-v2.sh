#!/bin/bash
# Raw screens for the store pictures, in Turkish, 360 dp wide (Ege's phone's width) at four pixels to the dp, from the debug build's sample stories.
# PART = acik, koyu or widget, so the three can run side by side. Uses the app's own screens only. See tools/store-art/v2/README.md.
set -x
PKG=com.ege.newswidget
mkdir -p store
tap_text() {
  python3 - "$@" <<'PY'
import re, subprocess, sys, time, xml.etree.ElementTree as ET
label = re.compile(sys.argv[1], re.IGNORECASE)
for attempt in range(4):
    if attempt: time.sleep(1.5)
    subprocess.run(['adb', 'shell', 'uiautomator', 'dump', '/sdcard/ui.xml'], capture_output=True, timeout=30)
    xml = subprocess.run(['adb', 'shell', 'cat', '/sdcard/ui.xml'], capture_output=True, text=True, timeout=10).stdout
    if '<' not in xml: continue
    nodes = list(ET.fromstring(xml[xml.find('<'):]).iter('node'))
    if len(sys.argv) > 2: nodes.sort(key=lambda n: -int((re.findall(r'\d+', n.get('bounds', '')) or [0, 0])[1]))  # the lowest match on the screen
    for n in nodes:
        if label.search(n.get('text', '') or '') or label.search(n.get('content-desc', '') or ''):
            x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
            subprocess.run(['adb', 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)], timeout=10)
            print('tapped', sys.argv[1]); sys.exit(0)
print('not found', sys.argv[1]); sys.exit(1)
PY
}
shot() { sleep 1; timeout 60 adb exec-out screencap -p > "store/$1.png"; }
run() { timeout 90 adb shell am start -W -n $PKG/.MainActivity "$@"; }
fresh() { adb shell am force-stop $PKG; run "$@"; }
demo() {
  adb shell settings put global sysui_demo_allowed 1
  adb shell am broadcast -a com.android.systemui.demo -e command enter
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4
}
article() { run --es demo_open "$1"; }

# The emulator's launcher can be slow after the size change; its error dialog must not cover the app.
adb shell settings put global hide_error_dialogs 1
# Noon in Istanbul, when Günün Özeti really goes out, so the times on the screens make sense.
adb root; sleep 4; adb wait-for-device
adb shell cmd alarm set-timezone Europe/Istanbul
adb shell settings put global auto_time 0
adb shell date $(date +%m%d)1200$(date +%Y).00
# The widget's grid cell needs the roomier phone (411 dp), or the fifth story is cut off.
if [ "$PART" = widget ]; then adb shell wm size 1440x2880; adb shell wm density 560; else adb shell wm size 1440x3148; adb shell wm density 640; fi
timeout 120 adb install -r gozet.apk || exit 1
adb shell cmd locale set-app-locales $PKG --locales tr-TR
sleep 45
demo
tap_text "^(Wait|Bekle)$"
adb shell run-as $PKG mkdir -p no_backup
adb shell run-as $PKG touch no_backup/emulator-tests no_backup/smoke-gate no_backup/store-demo
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell cmd uimode night no
run; sleep 10
for t in "Havacılık ve Uzay" "Kültür sanat" "Seyahat" "İklim"; do tap_text "^$t$"; done
shot 7-kategoriler
tap_text "^Sonraki$"; sleep 3; tap_text "^Sonraki$"; sleep 3; tap_text "^Sonraki$"; sleep 3
tap_text "Ekin sesini indir" && { sleep 2; tap_text "Şimdi indir"; sleep 40; }
shot 7-ses-ve-tema
tap_text "Okumaya başla"; sleep 3
adb shell am force-stop $PKG; run --ez skip_welcome true; sleep 4
run --ez demo_settings true; sleep 4
if [ "$PART" != widget ]; then
  M=$PART; mode=no; [ $M = koyu ] && mode=yes
  adb shell cmd uimode night $mode; sleep 3
  fresh --ez demo_unread true; sleep 22; shot 1-gundem-$M
  tap_text "^[0-9]+ kaynak daha"; sleep 4; shot 4-kaynaklar-$M
  fresh; sleep 8; tap_text "^Menü$"; sleep 3; shot 7-menu-$M
  fresh; sleep 6
  article trafik; sleep 8
  tap_text "Yapay zekâ özeti"; sleep 3; tap_text "^Özeti göster$"; sleep 6; shot 2-ozet-$M
  article ruzgar; sleep 7
  tap_text "^Dinle$"; sleep 9; shot 5-oynatici-$M
  tap_text "^Ihlamur Defteri$" last; sleep 4; shot 5-oynatici-tam-$M
  adb shell input keyevent BACK; sleep 1
  fresh --es demo_reader 115; sleep 5
  article ay; sleep 8; shot 8-okuma-$M
  tap_text "^(Okuma ayarları|Aa)$"; sleep 4; shot 8-yazi-ayarlari-$M
  adb shell input keyevent BACK; sleep 1
  fresh --es demo_reader 100; sleep 4
  run --ez demo_notices true; sleep 5
  adb shell cmd statusbar expand-notifications; sleep 3; shot 6-bildirimler-$M
  adb shell cmd statusbar collapse; sleep 1
  fresh --es screen inbox; sleep 5; shot 6-gelen-kutusu-$M
  fresh --es screen settings; sleep 4; shot 7-ayarlar-$M; tap_text "^Bildirimler$"; sleep 3; shot 6-bildirim-ayarlari-$M
  fresh --es screen saved; sleep 8; shot 8-kayitlar-$M
  fresh --es screen tracking; sleep 8; shot 6-takip-$M
else
# The widget on the real home screen, on one of the licensed photos as wallpaper.
run --es demo_wallpaper duvar-kagidi.jpg; sleep 12
adb shell input keyevent 3; sleep 2
run --ez pin_widget true; sleep 4
tap_text "^add|ekle"; sleep 4
i=0
for spec in DARK,FEATURED,5 LIGHT,FEATURED,5; do
  run --es demo_widget $spec; sleep 3
  adb shell input keyevent 3; sleep 18; i=$((i+1)); shot 3-widget-$i
done
fi
adb logcat -d -s PulseTest AndroidRuntime | tail -40
ls -la store
