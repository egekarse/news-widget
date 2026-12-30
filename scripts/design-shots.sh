#!/bin/bash
# Real screens of the shared design at 360 dp (Ege's phone's width), light and dark, with the sample stories, for
# comparing with the drawings in gozet/ortak-tasarim. Also the feed at 411 dp.
PKG=com.ege.newswidget
mkdir -p shots
tap_text() {
  python3 - "$1" "${2:-1}" <<'PY'
import re, subprocess, sys, time, xml.etree.ElementTree as ET
label = re.compile(sys.argv[1], re.IGNORECASE)
want, seen = int(sys.argv[2]), 0   # tap the want-th match
# Parse actual XML: a headline can contain '>' and some nodes have no text attribute.
for attempt in range(3):
    if attempt:
        time.sleep(1)
    try:
        subprocess.run(['adb', 'shell', 'rm', '-f', '/sdcard/ui.xml'], check=True, timeout=10)
        subprocess.run(['adb', 'shell', 'uiautomator', 'dump', '/sdcard/ui.xml'],
                       check=True, timeout=20, stdout=subprocess.DEVNULL)
        root = ET.fromstring(subprocess.check_output(['adb', 'exec-out', 'cat', '/sdcard/ui.xml'], timeout=10))
    except (ET.ParseError, subprocess.SubprocessError) as exc:
        print('Could not read Android UI:', exc, file=sys.stderr)
        continue
    for node in root.iter('node'):
        text = node.get('text', '')
        desc = node.get('content-desc', '')
        if not (label.fullmatch(text) or label.fullmatch(desc)):
            continue
        box = re.fullmatch(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', node.get('bounds', ''))
        if not box:
            continue
        x1, y1, x2, y2 = map(int, box.groups())
        if x2 <= x1 or y2 <= y1:
            continue
        seen += 1
        if seen < want:
            continue
        subprocess.run(['adb', 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)],
                       check=True, timeout=10)
        print('tapped', text or desc)
        sys.exit(0)
    break
sys.exit(1)
PY
}
shot() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null; adb shell cmd statusbar collapse; sleep 1; timeout 40 adb exec-out screencap -p > "shots/$1.png"; }
start() { adb shell am force-stop $PKG; timeout 60 adb shell am start -W -n $PKG/.MainActivity "$@" >/dev/null; sleep 12; }
timeout 120 adb install -r gozet.apk || exit 1
adb shell settings put global hide_error_dialogs 1
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941 >/dev/null
nav() { adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.$1; sleep 15
  adb shell wm density 481; sleep 3; adb shell wm density 480; sleep 5; adb shell dumpsys window | grep -m3 -i "navigationBar\|tappable" || true; }
# A fresh app for each set, so a story opened in one set doesn't show as read in the next.
setup() {
  adb shell pm clear $PKG >/dev/null
  adb shell cmd locale set-app-locales $PKG --locales tr-TR
  adb shell run-as $PKG mkdir -p no_backup
  adb shell run-as $PKG touch no_backup/emulator-tests no_backup/smoke-gate no_backup/store-demo
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
  start --ez skip_welcome true; sleep 15
  start --ez skip_welcome true; sleep 5   # once more: the first open after a clear can miss it
  # Stories open in Gözet's reader (so the story shot comes from the feed, with its other outlets) and two words are
  # followed for Bana Özel, as in the drawings.
  adb shell am force-stop $PKG
  F=files/datastore/app.preferences_pb
  for i in 1 2 3 4 5; do adb exec-out run-as $PKG cat $F > app.pb; python3 scripts/prefs.py read app.pb > /dev/null && break; sleep 3; done
  python3 scripts/prefs.py write app.pb '{"open_mode": "READER", "open_mode_v2": true, "alert_words": "Hızlı tren\nGüneş paneli"}'
  adb push app.pb /data/local/tmp/app.pb >/dev/null
  adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > $F'"
}
screens() { # suffix
  setup
  start; sleep 10; shot "akis-$1"
  adb shell input swipe 540 1700 540 1100 400; sleep 2; shot "kaymis-$1"
  start; tap_text "Menü"; sleep 2; tap_text "Bana Özel"; sleep 8; shot "banaozel-$1"
  start; tap_text "Daha fazla|Diğer" && { sleep 3; shot "satirmenu-$1"; }
  start; tap_text "[0-9]+ kaynak daha" && { sleep 3; shot "kaynaklar-$1"; }
  start; for i in 1 2 3; do tap_text "Kaydet"; sleep 2; done   # a few saved stories for Kayıtlar
  start --es screen saved; shot "kayitlar-$1"
  start --es screen settings; shot "ayarlar-$1"
  start --es screen search; shot "ara-$1"
  adb shell input keyevent 111; sleep 2; shot "ara-klavyesiz-$1"   # keyboard closed
  start --es screen settings; tap_text "Kaynaklar"; sleep 3; adb shell input swipe 540 1800 540 600 300; sleep 1
  { tap_text "Kaynak ekle"; sleep 2; tap_text "Web sitesi.*"; } && { sleep 3; shot "kaynakekle-$1"; }
  adb shell am force-stop $PKG
  start; tap_text "Rüzgârdan elektrik üretiminde yeni rekor"
  sleep 10; shot "haber-$1"
  tap_text "Okuma ayarları|Okuyucu ayarları|Aa" && { sleep 3; shot "aa-$1"; }
}
adb shell wm size 1080x2361; adb shell wm density 480
nav gestural
if git log -1 --pretty=%B | grep -q '\[google\]'; then   # only the Google page of Hesap, disabled and enabled
  for m in no yes; do t=$([ $m = yes ] && echo koyu || echo acik); adb shell cmd uimode night $m; setup
    start --es screen settings; sleep 3; tap_text "Giriş yap"; sleep 3; tap_text "Google ile giriş yap"; sleep 3; shot "google-kapali-$t"
    tap_text "okudum ve kabul"; sleep 1; tap_text "18 yaşımı"; sleep 1; shot "google-acik-$t"
  done
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[pil\]'; then   # the background switch and the Google button (Ege, Dec 29)
  pil() {   # $1 light or dark suffix
    start --ez test_battery_prompt true; sleep 4; shot "pil-ilk-$1"; adb shell input keyevent 4; sleep 1
    start --es screen settings; sleep 3; tap_text "^Genel$"; sleep 2; shot "pil-genel-$1"
    tap_text "Arka planda çalışmaya izin ver"; sleep 2; shot "pil-ipucu-$1"
    tap_text "Uygulama bilgilerini aç"; sleep 4; shot "pil-sistem-$1"
    adb shell input swipe 540 1800 540 900 300; sleep 1
    if tap_text "App battery usage|Uygulama pil kullanımı|^Battery$|^Pil$"; then
      sleep 3; shot "pil-sistem-pil-$1"; tap_text "Unrestricted|Kısıtlanmamış" && { sleep 2; shot "pil-sistem-secildi-$1"; }
      adb shell input keyevent 4; sleep 2
    fi
    adb shell input keyevent 4; sleep 3; shot "pil-donus-$1"
    adb shell dumpsys deviceidle whitelist | grep -i newswidget > "shots/pil-izin-$1.txt" || echo yok > "shots/pil-izin-$1.txt"
    tap_text "Arka planda çalışmaya izin ver"; sleep 2; shot "pil-kapat-ipucu-$1"; tap_text "İptal"; sleep 1
    start --es screen settings; sleep 3; tap_text "Giriş yap"; sleep 3; shot "google-hesap-$1"
    tap_text "Google ile giriş yap"; sleep 3; shot "google-kapali-$1"
    tap_text "okudum ve kabul"; sleep 1; tap_text "18 yaşımı"; sleep 1; shot "google-acik-$1"
  }
  adb shell cmd uimode night no; setup; pil acik
  adb shell dumpsys deviceidle whitelist -com.ege.newswidget >/dev/null 2>&1 || true
  adb shell cmd uimode night yes; setup; pil koyu
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/pil-crash.txt
  git log -1 --pretty=%B | grep -q '\[settings\]\|\[cats\]\|\[back\]\|\[dates\]' || { ls -la shots; exit 0; }
fi
if git log -1 --pretty=%B | grep -q '\[wnarrow\]'; then   # the narrow widget's two buttons closer together (Ege, Dec 28)
  NARROW_ONLY=1
fi
if git log -1 --pretty=%B | grep -q '\[wsize\]\|\[wnarrow\]'; then   # the widget's top row with settings back: sizes, text 1,3, light and dark, settings opens (Ege, Dec 28)
  wbounds() {   # prints x1 y1 x2 y2 of the widget on the home screen
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb exec-out cat /sdcard/ui.xml > ui.xml
    python3 - <<'PY'
import re, xml.etree.ElementTree as ET
for n in ET.parse('ui.xml').iter('node'):
    if n.get('package') == 'com.ege.newswidget' or 'AppWidgetHostView' in (n.get('class') or ''):
        print(*map(int, re.findall(r'\d+', n.get('bounds')))); break
PY
  }
  drag() {   # x1 y1 x2 y2, slowly
    adb shell input motionevent DOWN $1 $2; sleep 0.4
    for f in 1 2 3 4 5 6; do adb shell input motionevent MOVE $(( $1 + ($3 - $1) * f / 6 )) $(( $2 + ($4 - $2) * f / 6 )); sleep 0.15; done
    adb shell input motionevent UP $3 $4
  }
  resize() {   # $1 shot name, $2 dx for the right edge, $3 dy for the bottom edge
    read X1 Y1 X2 Y2 <<< "$(wbounds)"; echo "widget $X1 $Y1 $X2 $Y2" >> shots/ws-log.txt
    CX=$(( (X1 + X2) / 2 )); CY=$(( (Y1 + Y2) / 2 ))
    adb shell input motionevent DOWN $CX $CY; sleep 1.6; adb shell input motionevent UP $CX $CY; sleep 1.5; shot "ws-cerceve-$1"
    [ "$2" != 0 ] && drag $X2 $CY $(( X2 + $2 )) $CY; sleep 1
    [ "$3" != 0 ] && drag $CX $Y2 $CX $(( Y2 + $3 )); sleep 1
    adb shell input keyevent 3; sleep 8; shot "ws-$1"; wbounds >> shots/ws-log.txt
  }
  for m in acik koyu; do
    [ $m = acik ] && adb shell cmd uimode night no || adb shell cmd uimode night yes
    setup; adb shell am force-stop $PKG; adb shell input keyevent 3; sleep 2
    timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez pin_widget true; sleep 8
    tap_text "add to home screen|ana ekrana ekle|add|ekle"; sleep 4
    adb shell input keyevent 3; sleep 40; shot "ws-varsayilan-$m"
    if [ -n "$NARROW_ONLY" ]; then
      resize "kucuk-$m" -560 -300
      if [ $m = acik ]; then
        adb shell settings put system font_scale 1.3; sleep 5; timeout 60 adb shell am start -W -n $PKG/.MainActivity --es widget_option "text_size=NORMAL" >/dev/null; sleep 5
        adb shell input keyevent 3; sleep 30; shot ws-kucuk-buyukyazi; adb shell settings put system font_scale 1.0; sleep 4
      fi
      continue
    fi
    if [ $m = acik ]; then
      resize kucuk -560 -300
      resize buyuk 560 700
      adb shell settings put system font_scale 1.3; sleep 5; timeout 60 adb shell am start -W -n $PKG/.MainActivity --es widget_option "text_size=NORMAL" >/dev/null; sleep 5
      adb shell input keyevent 3; sleep 30; shot ws-buyukyazi; adb shell settings put system font_scale 1.0; sleep 4
      tap_text "Widget ayarları|Widget settings"; sleep 4; shot ws-ayarlar
    fi
  done
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION|Error inflating" | head -60 > shots/ws-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[wbanaozel\]'; then   # Bana Özel in the widget: the picker, then the widget light and dark (Ege, Dec 30)
  adb shell cmd uimode night no
  setup; adb shell run-as $PKG rm -f no_backup/store-demo; adb shell am force-stop $PKG; adb shell input keyevent 3; sleep 2
  adb logcat -c
  timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez pin_widget true; sleep 8
  tap_text "add to home screen|ana ekrana ekle|add|ekle|add automatically"; sleep 4
  adb shell input keyevent 3; sleep 30
  WIDGET_ID=$(adb logcat -d -s AddWorkspaceItemsTask:D | sed -nE '/NewsWidgetReceiver/s/.*appWidgetId=([0-9]+).*/\1/p' | tail -1)
  echo "widget id $WIDGET_ID" > shots/widget-id.txt
  if [ -n "$WIDGET_ID" ]; then
    timeout 90 adb shell am start -W -n "$PKG/.SettingsActivity" --ei appWidgetId "$WIDGET_ID"; sleep 5
    tap_text "Kategoriler"; sleep 2; tap_text "^Bana Özel$"; sleep 2; shot "wbo-secici-acik"
    adb shell input keyevent 4; sleep 2; tap_text "Kaydet"; sleep 3
    # The launcher may put the widget on the next page: the page where it shows.
    wpage() { adb shell input keyevent 3; sleep 3; for i in 0 1 2; do
      adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
      adb exec-out cat /sdcard/u.xml | grep -q 'com.ege.newswidget' && return 0
      adb shell input swipe 900 1200 150 1200 300; sleep 3; done; return 1; }
    adb shell input keyevent 3; sleep 75; wpage; shot "wbo-widget-acik"
    adb shell cmd uimode night yes; sleep 20; wpage; sleep 3; shot "wbo-widget-koyu"
    timeout 90 adb shell am start -W -n "$PKG/.SettingsActivity" --ei appWidgetId "$WIDGET_ID"; sleep 5
    tap_text "Kategoriler"; sleep 2; shot "wbo-secici-koyu"; tap_text "^Spor$"; sleep 1; shot "wbo-spor-secince-koyu"
  fi
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION|Error inflating|RemoteViews" | head -60 > shots/wbo-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[widget\]'; then   # the home screen widget, light and dark
  for m in acik koyu; do
    [ $m = acik ] && adb shell cmd uimode night no || adb shell cmd uimode night yes
    setup; adb shell am force-stop $PKG; adb shell input keyevent 3; sleep 2
    timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez pin_widget true; sleep 8
    shot "widget-sor-$m"
    tap_text "add to home screen|ana ekrana ekle|add|ekle" || { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb exec-out cat /sdcard/ui.xml > "shots/widget-ui-$m.xml"; }
    sleep 4
    adb shell input keyevent 3; sleep 45; shot "widget-$m"
    if [ $m = acik ]; then
      wopt() { timeout 60 adb shell am start -W -n $PKG/.MainActivity --es widget_option "$1" >/dev/null; sleep 6; adb shell input keyevent 3; sleep 4; shot "widget-$2"; }
      wopt show_thumbs=false gorselsiz; wopt show_thumbs=true gorselli
      wopt text_size=LARGE buyukyazi; wopt text_size=NORMAL normal
      wopt theme=PAPER kagit; wopt theme=SYSTEM sistem
      adb shell settings put system font_scale 1.3; sleep 4; adb shell input keyevent 3; sleep 25; shot widget-buyuk-sistem; adb shell settings put system font_scale 1.0; sleep 3
    fi
  done
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION|Error inflating|RemoteViews" | head -60 > shots/widget-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[notices\]'; then   # the one notification format, with and without "Gözet" in the small line
  dumptext() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb exec-out cat /sdcard/ui.xml | python3 -c "
import sys, xml.etree.ElementTree as ET
for n in ET.fromstring(sys.stdin.read()).iter('node'):
    t = (n.get('text') or '') + ' | ' + (n.get('content-desc') or '')
    if t.strip(' |'): print(t)"; }
  setup
  for m in no yes; do t=$([ $m = yes ] && echo koyu || echo acik); adb shell cmd uimode night $m
    for b in false true; do
      timeout 60 adb shell am start -W -n $PKG/.MainActivity --ez sample_notices $b >/dev/null; sleep 10
      adb shell input keyevent 3; sleep 2; adb shell cmd statusbar expand-notifications; sleep 3
      timeout 40 adb exec-out screencap -p > "shots/bildirim-$b-kapali-$t.png"; dumptext > "shots/bildirim-$b-kapali-$t.txt"
      for i in 1 2 3 4; do tap_text "Expand.*|Genişlet.*" >/dev/null || break; sleep 1; done
      sleep 1; timeout 40 adb exec-out screencap -p > "shots/bildirim-$b-acilmis-$t.png"; dumptext > "shots/bildirim-$b-acilmis-$t.txt"
      adb shell cmd statusbar collapse
    done
  done
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/bildirim-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[settings\]'; then   # the short Ayarlar main page and each of its pages (Ege, Dec 27)
  pages() {   # $1 name suffix
    start --es screen settings; sleep 3; shot "ayar-ana-$1"
    for p in "Kategoriler ve kelimeler:kategori" "Kaynaklar ve dil:kaynak" "Bildirimler:bildirim" "Görünüm ve okuma:gorunum" "Dinleme:dinleme" "Genel:genel" "Hakkında:hakkinda"; do
      start --es screen settings; sleep 3; tap_text "${p%%:*}" && { sleep 2; shot "ayar-${p##*:}-$1"; }
    done
    start --es screen settings; sleep 3; tap_text "Kategoriler ve kelimeler"; sleep 2; tap_text "Takip ettiğin kelimeler"; sleep 2; shot "ayar-takip-$1"
  }
  adb shell cmd uimode night no; setup; pages acik
  start --es screen settings; sleep 3; tap_text "Ayarlarda ara"; sleep 2; tap_text "Ara"; sleep 1; adb shell input text "boyut"; sleep 2; shot ayar-arama-acik
  start; tap_text "Menü"; sleep 2; tap_text "Kategorileri düzenle"; sleep 3; shot ayar-menuden-acik
  adb shell cmd uimode night yes; pages koyu
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/ayar-crash.txt
  git log -1 --pretty=%B | grep -q '\[cats\]\|\[back\]\|\[dates\]' || { ls -la shots; exit 0; }
fi
if git log -1 --pretty=%B | grep -q '\[cats\]'; then   # Oyun and Havacılık with real feeds: stories on topic, pictures from story pages
  adb shell cmd uimode night no; setup; adb shell run-as $PKG rm -f no_backup/store-demo
  adb shell am force-stop $PKG; F=files/datastore/app.preferences_pb
  adb exec-out run-as $PKG cat $F > app.pb; python3 scripts/prefs.py write app.pb '{"topics": "TOP\ns:gaming\ns:aviation"}'
  adb push app.pb /data/local/tmp/app.pb >/dev/null; adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > $F'"
  for c in "Oyun:oyun" "Havacılık.*:havacilik"; do
    start; sleep 5; tap_text "Daha sonra" && sleep 2; tap_text "Menü"; sleep 2; tap_text "${c%%:*}" || { adb shell input swipe 300 1900 300 700 300; sleep 1; tap_text "${c%%:*}"; }
    sleep 40; shot "kat-${c##*:}-1"
    adb shell input swipe 540 1800 540 500 600; sleep 15; shot "kat-${c##*:}-2"
    adb shell input swipe 540 1800 540 500 600; sleep 15; shot "kat-${c##*:}-3"
  done
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/kat-crash.txt
  git log -1 --pretty=%B | grep -q '\[back\]\|\[dates\]' || { ls -la shots; exit 0; }
fi
if git log -1 --pretty=%B | grep -q '\[back\]'; then   # back from a story returns to the same place in the list (Ege, Dec 27)
  # Taps a headline in the middle of the screen and prints it; check() says whether it is on screen again.
  story() { python3 - <<'PY'
import re, subprocess, xml.etree.ElementTree as ET
subprocess.run(['adb','shell','uiautomator','dump','/sdcard/ui.xml'],stdout=subprocess.DEVNULL,timeout=20)
root=ET.fromstring(subprocess.check_output(['adb','exec-out','cat','/sdcard/ui.xml'],timeout=10))
for n in root.iter('node'):
    t=n.get('text') or ''
    b=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds',''))
    if len(t)>35 and b and 700<int(b.group(2))<1500:
        x1,y1,x2,y2=map(int,b.groups()); subprocess.run(['adb','shell','input','tap',str((x1+x2)//2),str((y1+y2)//2)]); print(t); break
PY
  }
  top() { python3 - <<'PY'
import re, subprocess, xml.etree.ElementTree as ET
subprocess.run(['adb','shell','uiautomator','dump','/sdcard/ui.xml'],stdout=subprocess.DEVNULL,timeout=20)
root=ET.fromstring(subprocess.check_output(['adb','exec-out','cat','/sdcard/ui.xml'],timeout=10))
for n in root.iter('node'):
    t=n.get('text') or ''
    b=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds',''))
    if len(t)>25 and b and int(b.group(2))>330: print(t[:40]); break
PY
  }
  check() {   # $1 case name, $2 the first headline before the story opened
    A=$(top); if [ -n "$2" ] && [ "$A" = "$2" ]; then r=PASS; else r=FAIL; fi
    echo "$1 $r | before: $2 | after: $A" | tee -a shots/back-result.txt
  }
  scrolled() { adb shell input swipe 540 1700 540 700 400; sleep 1; adb shell input swipe 540 1700 540 700 400; sleep 2; }
  back_case() {   # $1 name, $2 how to go back: key, arrow
    scrolled; H=$(top); story >/dev/null; sleep 6
    if [ "$2" = arrow ]; then tap_text "Geri" || adb shell input keyevent 4; else adb shell input keyevent 4; fi
    sleep 3; shot "back-$1"; check "$1" "$H"
  }
  adb shell cmd uimode night no; setup; : > shots/back-result.txt
  start; sleep 8; back_case akis key                                       # Akış, untouched
  tap_text "Menü"; sleep 2; tap_text "Dünya"; sleep 8; back_case menu key  # after choosing a category in the menu (1023 jumped here)
  back_case ok arrow                                                       # the story's own back arrow
  scrolled; H=$(top); story >/dev/null; sleep 6; tap_text "Sıradaki.*" && sleep 6; adb shell input keyevent 4; sleep 3; shot back-siradaki; check siradaki "$H"
  scrolled; H=$(top); story >/dev/null; sleep 4; adb shell input keyevent 4; sleep 2
  adb shell input keyevent 3; sleep 4; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5; shot back-uygulama; check uygulama "$H"
  start --es screen search; sleep 2; adb shell input text "hafta"; adb shell input keyevent 66; sleep 10; adb shell input keyevent 111; sleep 1
  back_case ara key
  adb shell cmd uimode night yes; start; sleep 8; tap_text "Menü"; sleep 2; tap_text "Dünya"; sleep 8; back_case menu-koyu key
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/back-crash.txt
  git log -1 --pretty=%B | grep -q '\[logo\]\|\[dates\]' || { ls -la shots; exit 0; }
fi
if git log -1 --pretty=%B | grep -q '\[outlet\]'; then   # the reader: the outlet's name and logo open its page, back returns to the story where it was (Ege, Dec 27)
  srctap() {   # taps the reader's outlet name: the text right before the " · time" text
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb exec-out cat /sdcard/ui.xml > ui.xml
    python3 - <<'PY'
import re, subprocess, xml.etree.ElementTree as ET
nodes = list(ET.parse('ui.xml').iter('node'))
# The reader's line after the outlet's name has the reading time ("okuma"); the name sits just left of it.
hits = [n for n in nodes if (n.get('text') or '').startswith(' · ') and 'okuma' in (n.get('text') or '')]
if hits:
    n = hits[-1]; x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
    print('outlet line', n.get('text'), n.get('bounds')); subprocess.run(['adb', 'shell', 'input', 'tap', str(max(x1 - 90, 20)), str((y1 + y2) // 2)])
PY
  }
  ol() {   # $1 suffix
    start; sleep 10; adb shell input tap 540 900; sleep 6; shot "ol-okuyucu-$1"
    srctap > "shots/ol-tap-$1.txt"; sleep 6; shot "ol-sayfa-$1"
    adb shell input keyevent KEYCODE_BACK; sleep 2; shot "ol-geri-$1"
    adb shell input swipe 540 1500 540 1350 600; sleep 2; shot "ol-kaymis-$1"   # a little down, the outlet line still showing
    srctap >> "shots/ol-tap-$1.txt"; sleep 5
    adb shell input keyevent KEYCODE_BACK; sleep 2; shot "ol-geri2-$1"
    adb shell input keyevent KEYCODE_BACK; sleep 2; shot "ol-akis-$1"
  }
  adb shell cmd uimode night no; setup; ol acik
  adb shell cmd uimode night yes; setup; ol koyu
  adb shell cmd uimode night no
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/ol-crash.txt
  git log -1 --pretty=%B | grep -q '\[welcome\]' || { ls -la shots; exit 0; }
fi
if git log -1 --pretty=%B | grep -q '\[welcome\]'; then   # a new install's first step: no category picked, a line on notifications (Ege, Dec 27)
  wl() {   # $1 suffix
    adb shell pm clear $PKG >/dev/null; adb shell cmd locale set-app-locales $PKG --locales tr-TR
    adb shell run-as $PKG mkdir -p no_backup; adb shell run-as $PKG touch no_backup/emulator-tests no_backup/smoke-gate no_backup/store-demo
    adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
    start; sleep 6; shot "wl-bos-$1"
    tap_text "Sonraki"; sleep 1; shot "wl-bos-sonraki-$1"   # disabled: stays on the first step
    tap_text "Ekonomi"; sleep 1; tap_text "Bilim"; sleep 1; shot "wl-secili-$1"
    for i in 1 2 3; do tap_text "Sonraki"; sleep 2; done
    tap_text "Okumaya başla"; sleep 10
    adb shell am force-stop $PKG; adb exec-out run-as $PKG cat files/datastore/app.preferences_pb > app.pb
    python3 scripts/prefs.py read app.pb | grep -A1 -i '"topics"' > "shots/wl-topics-$1.txt"
    start; sleep 8; tap_text "Menü"; sleep 2; shot "wl-menu-$1"
  }
  adb shell cmd uimode night no; wl acik
  adb shell cmd uimode night yes; wl koyu
  adb shell cmd uimode night no
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/wl-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[header\]'; then   # category heading 1: large title at the top, small name centred once scrolled (kategori-basligi.md)
  hp() {
    adb shell am force-stop $PKG; F=files/datastore/app.preferences_pb
    for i in 1 2 3 4 5; do adb exec-out run-as $PKG cat $F > app.pb; python3 scripts/prefs.py read app.pb > /dev/null && break; sleep 3; done
    python3 scripts/prefs.py write app.pb "$1"; adb push app.pb /data/local/tmp/app.pb >/dev/null
    adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > $F'"
  }
  tops() { hp "$(python3 -c "import json,sys; print(json.dumps({'topics': 'TOP\ns:aviation\nk:Sürdürülebilir kalkınma', 'theme': sys.argv[1]}))" "$1")"; }
  hold() {   # $1 dp to drag (touch slop of 8 dp added), $2 shot name: finger held, then let go
    local end=$((1500 - 3 * ($1 + 8)))
    adb shell input motionevent DOWN 540 1500
    for f in 1 2 3 4; do adb shell input motionevent MOVE 540 $((1500 - (1500 - end) * f / 4)); done
    sleep 0.6; shot "$2"; adb shell input motionevent UP 540 $end; sleep 1.5; shot "$2-birak"
  }
  totop() { adb shell input swipe 540 900 540 1900 300; sleep 1; adb shell input swipe 540 900 540 1900 300; sleep 2; }
  left() { adb shell input swipe 900 1300 150 1300 300; sleep 5; }
  hb() {   # $1 suffix, $2 full or short
    start; sleep 10; shot "hb-ust-$1"
    adb shell input swipe 540 1700 540 1300 1500; sleep 2; shot "hb-yavas-$1"
    totop; shot "hb-geri-$1"
    [ "$2" = full ] || return 0
    hold 25 "hb-s25-$1"; totop
    hold 40 "hb-s40-$1"; totop
    adb shell input swipe 540 1800 540 500 80; sleep 2; shot "hb-savurma-$1"; totop
    adb shell input swipe 150 1300 900 1300 300; sleep 5; shot "hb-banaozel-$1"
    left; left; left; shot "hb-havacilik-$1"; adb shell input swipe 540 1700 540 1100 400; sleep 2; shot "hb-havacilik-kaymis-$1"
    left; sleep 4; shot "hb-kelime-$1"; adb shell input swipe 540 1700 540 1100 400; sleep 2; shot "hb-kelime-kaymis-$1"
  }
  adb shell settings put global animator_duration_scale 1; adb shell settings put global transition_animation_scale 1
  adb shell cmd uimode night no; setup; tops WALLPAPER; hb acik full
  adb shell cmd uimode night yes; setup; tops WALLPAPER; hb koyu full
  setup; tops BLACK; hb siyah short
  adb shell cmd uimode night no; setup; tops WALLPAPER; adb shell cmd locale set-app-locales $PKG --locales en-US; hb ingilizce full
  adb shell settings put system font_scale 1.3; sleep 3; setup; tops WALLPAPER; hb buyuk full
  adb shell settings put system font_scale 2.0; sleep 3; start; sleep 8; shot hb-ust-iki-kat; adb shell input swipe 540 1700 540 1100 400; sleep 2; shot hb-kaymis-iki-kat
  adb shell settings put system font_scale 1.0; sleep 3
  # Hareketi azalt: no move, the switch at 38 / 20.
  adb shell settings put global animator_duration_scale 0; adb shell settings put global transition_animation_scale 0
  setup; tops WALLPAPER; start; sleep 10; hold 30 hb-azalt-s30; totop; hold 45 hb-azalt-s45
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/hb-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[logo\]'; then   # the strip's logo: full at the list's start, G once scrolled, full again on return and on another category
  logo() {   # $1 name suffix
    start; sleep 10; shot "logo-ust-$1"
    adb shell input swipe 540 1700 540 1100 400; sleep 2; shot "logo-kaymis-$1"
    adb shell input motionevent DOWN 540 1500; adb shell input motionevent MOVE 540 1490; adb shell input motionevent MOVE 540 1480; adb shell input motionevent UP 540 1480
    sleep 2; shot "logo-azkaymis-$1"   # small move while scrolled: stays G
    # Halfway, finger still down: "özet" gone, the name on its way up (logo-gecisi.md).
    adb shell input swipe 540 900 540 1900 300; sleep 1; adb shell input swipe 540 900 540 1900 300; sleep 2
    adb shell input motionevent DOWN 540 1500; adb shell input motionevent MOVE 540 1460; adb shell input motionevent MOVE 540 1420
    sleep 0.5; shot "logo-yarida-$1"; adb shell input motionevent UP 540 1420; sleep 1; shot "logo-birakinca-$1"
    adb shell input swipe 540 1700 540 1100 400; sleep 2
    adb shell input swipe 540 900 540 1900 300; sleep 1; adb shell input swipe 540 900 540 1900 300; sleep 2; shot "logo-geri-$1"
    adb shell input swipe 540 1700 540 1100 400; sleep 2
    adb shell input swipe 900 1300 150 1300 300; sleep 6; shot "logo-sayfa-$1"   # next category, at its start: full
    adb shell input swipe 150 1300 900 1300 300; sleep 4; shot "logo-donus-$1"     # back: that list is still scrolled, G
  }
  # The emulator runs with animations off, which is "hareketi azalt"; the move itself needs them on.
  adb shell settings put global animator_duration_scale 1; adb shell settings put global transition_animation_scale 1
  adb shell cmd uimode night no; setup; logo acik
  adb shell cmd uimode night yes; setup; logo koyu
  adb shell cmd uimode night no; adb shell wm density 480; adb shell settings put system font_scale 1.3; sleep 3; setup; logo buyuk
  adb shell settings put system font_scale 1.0; adb shell wm density reset
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/logo-crash.txt
  git log -1 --pretty=%B | grep -q '\[dates\]' || { ls -la shots; exit 0; }
fi
if git log -1 --pretty=%B | grep -q '\[notes\]'; then   # Ege's notes after 1029: search headings, Dinleme without its hint, new voice samples
  setup
  start --es screen search; sleep 3; tap_text "Gelişmiş arama"; sleep 3; shot "not-gelismis-arama"
  start --es screen settings; sleep 3; tap_text "Dinleme"; sleep 3; shot "not-dinleme"
  adb logcat -c; start --ez make_samples true
  for i in $(seq 1 120); do adb logcat -d | grep -q "PulseTest.*samples done" && break; sleep 5; done
  adb logcat -d | grep -E "PulseTest.*samples" | tail -3
  adb pull /sdcard/Android/data/$PKG/files/sample-duru.wav shots/sample-duru.wav >/dev/null 2>&1
  adb pull /sdcard/Android/data/$PKG/files/sample-ekin.wav shots/sample-ekin.wav >/dev/null 2>&1
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/not-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[pics\]'; then   # how fast pictures come back after tab and category changes, with real feeds
  mark() { adb shell log -t PulseMark "$1"; }
  setup; adb shell run-as $PKG rm -f no_backup/store-demo; adb shell am force-stop $PKG
  adb shell run-as $PKG rm -rf cache/feeds cache/image_cache   # real feeds, nothing cached from the sample stories
  adb logcat -c
  start; sleep 25; mark first-open; shot pics-akis
  adb shell input swipe 540 1700 540 900 300; sleep 4; adb shell input swipe 540 900 540 1700 300; sleep 3
  mark to-search; tap_text "Ara"; sleep 4; mark back-to-feed; tap_text "Akış"; sleep 1; shot pics-akis-donus-1s; sleep 4
  mark to-saved; tap_text "Kayıtlar"; sleep 3; mark back-to-feed-2; tap_text "Akış"; sleep 5
  mark next-category; adb shell input swipe 900 1300 150 1300 300; sleep 1; shot pics-kategori-1s; sleep 8
  mark category-back; adb shell input swipe 150 1300 900 1300 300; sleep 5
  mark next-category-again; adb shell input swipe 900 1300 150 1300 300; sleep 5
  mark third-category; adb shell input swipe 900 1300 150 1300 300; sleep 1; shot pics-kategori3-1s; sleep 8
  adb shell am force-stop $PKG; sleep 2; mark cold-start; start; sleep 10
  mark end
  adb logcat -d -s PulseMark:I PulsePic:I > shots/pics-log.txt
  python3 scripts/pics-summary.py shots/pics-log.txt > shots/pics-summary.txt; cat shots/pics-summary.txt
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/pics-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[halitcheck\]'; then   # the reader's order with a summary, the message bar, Kaynaklarım in the widget
  hprefs() {
    adb shell am force-stop $PKG; F=files/datastore/app.preferences_pb
    for i in 1 2 3 4 5; do adb exec-out run-as $PKG cat $F > app.pb; python3 scripts/prefs.py read app.pb > /dev/null && break; sleep 3; done
    python3 scripts/prefs.py write app.pb "$1"; adb push app.pb /data/local/tmp/app.pb >/dev/null
    adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > $F'"
  }
  rd() {   # $1 name suffix
    start --ez test_summary true --ez test_summary_picture true --ez test_notice true; shot "okuyucu-$1"
    sleep 3; shot "mesaj-$1"; sleep 1; shot "mesaj2-$1"
  }
  setup
  hprefs "$(python3 -c "import json; print(json.dumps({'custom_outlets': 'TURKIYE\tPolygon\thttps://www.polygon.com/feed/\nTURKIYE\tDigital Foundry\thttps://www.digitalfoundry.net/feed'}))")"
  adb shell cmd uimode night no; rd acik
  adb shell cmd uimode night yes; rd koyu
  adb shell cmd uimode night no; adb shell am force-stop $PKG; adb shell input keyevent 3; sleep 2
  adb shell run-as $PKG rm -f no_backup/store-demo   # the widget reads the real feeds, so Kaynaklarım shows its own stories
  adb logcat -c
  timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez pin_widget true; sleep 8
  tap_text "add to home screen|ana ekrana ekle|add|ekle|add automatically"; sleep 4
  adb shell input keyevent 3; sleep 30; shot "widget-once"
  WIDGET_ID=$(adb logcat -d -s AddWorkspaceItemsTask:D | sed -nE '/NewsWidgetReceiver/s/.*appWidgetId=([0-9]+).*/\1/p' | tail -1)
  echo "widget id $WIDGET_ID" > shots/widget-id.txt
  if [ -n "$WIDGET_ID" ]; then
    timeout 90 adb shell am start -W -n "$PKG/.SettingsActivity" --ei appWidgetId "$WIDGET_ID"; sleep 5
    tap_text "Kategoriler"; sleep 2; shot "widget-kategoriler"
    tap_text "Kaynaklarım"; sleep 1; tap_text "Gündem"; sleep 1; shot "widget-kaynaklarim-secili"
    adb shell input keyevent 4; sleep 2; shot "widget-ayarlar"; tap_text "Kaydet"; sleep 3
    adb shell input keyevent 3; sleep 60; shot "widget-kaynaklarim"
    adb shell input swipe 900 1200 150 1200 300; sleep 3; shot "widget-kaynaklarim-2"
    adb shell input swipe 900 1200 150 1200 300; sleep 3; shot "widget-kaynaklarim-3"
  fi
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/halit-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[outlets\]'; then   # Kaynaklar ve dil's groups with Kaynaklarım (davranis.md, 24)
  oprefs() {
    adb shell am force-stop $PKG; F=files/datastore/app.preferences_pb
    for i in 1 2 3 4 5; do adb exec-out run-as $PKG cat $F > app.pb; python3 scripts/prefs.py read app.pb > /dev/null && break; sleep 3; done
    python3 scripts/prefs.py write app.pb "$1"; adb push app.pb /data/local/tmp/app.pb >/dev/null
    adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > $F'"
  }
  ol() {   # $1 name suffix: the short page, Kaynaklarım's sheet with three sites, one long sheet, Düzenle
    start --es screen settings; sleep 3; tap_text "Kaynaklar ve dil"; sleep 3; shot "kaynak-sayfa-$1"
    tap_text "Kaynaklarım"; sleep 2; shot "kaynak-benim-$1"
    tap_text "Düzenle"; sleep 1; shot "kaynak-duzenle-$1"
    adb shell input keyevent 4; sleep 2
    tap_text "Türkiye"; sleep 2; shot "kaynak-uzun-$1"
    adb shell input keyevent 4; sleep 2
    tap_text "Haber dili"; sleep 2; shot "kaynak-dil-$1"
    adb shell input keyevent 4; sleep 2
    tap_text "Sektör yayınları"; sleep 2; tap_text "Oyun"; sleep 2; shot "kaynak-sektor-$1"
    adb shell input keyevent 4; sleep 1
  }
  setup
  oprefs "$(python3 -c "import json; print(json.dumps({'custom_outlets': 'TURKIYE\tVGC\thttps://www.videogameschronicle.com/feed/\nTURKIYE\tPolygon\thttps://www.polygon.com/feed/\nTURKIYE\tDigital Foundry\thttps://www.digitalfoundry.net/feed', 'muted': 'Polygon\nSözcü\nEski Gazete'}))")"
  adb shell cmd uimode night no; ol acik
  adb shell cmd uimode night yes; ol koyu
  adb shell cmd uimode night no; adb shell wm density 480; adb shell settings put system font_scale 1.3; sleep 3; ol buyuk
  adb shell settings put system font_scale 1.0; adb shell wm density reset
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/kaynak-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[gpickers\]'; then   # Google's own date and time pickers in Gözet's theme (Ege, Dec 27)
  gp() {   # $1 name suffix
    start --es screen search; sleep 3; tap_text "Gelişmiş arama"; sleep 2; tap_text "Tarih aralığı seç"; sleep 2
    sleep 2; tap_text "Başlangıç" || { sleep 3; tap_text "Başlangıç"; }; sleep 2; shot "android-takvim-$1"
    tap_text "Aralık 2026"; sleep 2; shot "android-yillar-$1"
    for i in 1 2 3; do adb shell input swipe 540 1100 540 1700 300; sleep 1; done; sleep 2
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb exec-out cat /sdcard/ui.xml > "shots/android-yillar-$1.xml"
    tap_text "(.*\\D)?2010(\\D.*)?"; sleep 2
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb exec-out cat /sdcard/ui.xml > "shots/android-takvim-2010-$1.xml"
    tap_text "(15|15\\D.*)"; sleep 1; shot "android-takvim-2010-$1"
    tap_text ".*Aralık 2010.*"; sleep 2; shot "android-yillar-2010-$1"
    adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
    start --es screen settings; sleep 3; tap_text "Bildirimler"; sleep 2; tap_text "Saatler"; sleep 2
    tap_text "Saat ekle"; sleep 2; shot "android-saat-$1"
    adb shell input keyevent 4; sleep 1
  }
  adb shell cmd uimode night no; setup; gp acik
  adb shell cmd uimode night yes; setup; gp koyu
  adb shell cmd uimode night no; adb shell wm density 480; adb shell settings put system font_scale 1.3; sleep 3; setup; gp buyuk
  adb shell settings put system font_scale 1.0; adb shell wm density reset
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/android-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[times\]'; then   # Gözet's own time sheet in Bildirimler > Saatler (Ege, Dec 27)
  times() {   # $1 name suffix
    start --es screen settings; sleep 3; tap_text "Bildirimler"; sleep 2; tap_text "Saatler"; sleep 2; shot "saat-liste-$1"
    tap_text "Saat ekle"; sleep 2; shot "saat-saat-$1"
    tap_text "Saat 18"; sleep 1; shot "saat-dakika-$1"
    tap_text "30 dakika"; sleep 1; shot "saat-secili-$1"
    tap_text "Kaydet"; sleep 2; shot "saat-kaydedildi-$1"
    tap_text "21:00"; sleep 2; shot "saat-degistir-$1"
    adb shell input keyevent 4; sleep 1
  }
  adb shell cmd uimode night no; setup; times acik
  adb shell cmd uimode night yes; setup; times koyu
  adb shell cmd uimode night no; adb shell wm density 480; adb shell settings put system font_scale 1.3; sleep 3; setup; times buyuk
  adb shell settings put system font_scale 1.0; adb shell wm density reset
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/saat-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[dates\]'; then   # Gözet's own date range sheet in Gelişmiş arama
  dates() {   # $1 name suffix
    start --es screen search; sleep 3; tap_text "Gelişmiş arama"; sleep 2
    tap_text "Tarih aralığı seç"; sleep 2; shot "tarih-bos-$1"
    tap_text "10 Aralık 2026.*"; sleep 1; shot "tarih-bir-$1"
    tap_text "20 Aralık 2026.*"; sleep 1; shot "tarih-aralik-$1"
    tap_text "Aralık 2026"; sleep 1; shot "tarih-aylar-$1"
    tap_text "Mart"; sleep 1; shot "tarih-mart-$1"
    tap_text "Uygula"; sleep 2; shot "tarih-uygulandi-$1"
  }
  adb shell cmd uimode night no; setup; dates acik
  adb shell cmd uimode night yes; setup; dates koyu
  adb shell cmd uimode night no; adb shell wm density 480; adb shell settings put system font_scale 1.3; sleep 3; setup; dates buyuk
  adb shell settings put system font_scale 1.0; adb shell wm density reset
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/tarih-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[sheet\]'; then   # the advanced search sheet in Ege's layout: empty, filled, sources; light, dark, narrow
  sheet() {   # $1 name suffix
    start --es screen search; sleep 2; adb shell input keyevent 111; sleep 1
    tap_text "Gelişmiş arama"; sleep 2; shot "sheet-bos-$1"
    tap_text "Kelime ekle"; sleep 1; adb shell input text "deprem"; adb shell input keyevent 66; sleep 1
    adb shell input text "Van,"; sleep 1; shot "sheet-klavye-$1"
    tap_text "Kelime ekle" 2; sleep 1; adb shell input text "magazin"; adb shell input keyevent 66; sleep 1
    adb shell input keyevent 111; sleep 1
    tap_text "Kaynaklar"; sleep 2
    for o in "Aeroportist" "A Haber" "Akşam"; do tap_text "$o"; sleep 1; done
    shot "sheet-kaynak-$1"
    tap_text "3 kaynağı uygula"; sleep 2
    tap_text "Son 7 gün"; sleep 1; shot "sheet-dolu-$1"
    tap_text "Ara"; sleep 15; shot "sheet-sonuc-$1"
  }
  adb shell cmd uimode night no; setup; sheet acik
  adb shell cmd uimode night yes; setup; sheet koyu
  adb shell cmd uimode night no; adb shell wm density 540; sleep 3; setup; sheet dar; adb shell wm density reset
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/sheet-crash.txt
  git log -1 --pretty=%B | grep -q '\[halit2\]' || { ls -la shots; exit 0; }
fi
if git log -1 --pretty=%B | grep -q '\[halit2\]'; then   # fixes asked after the first look: logos, empty search, quiet feeds, older stories
  adb shell cmd uimode night no
  prefs() {
    adb shell am force-stop $PKG; F=files/datastore/app.preferences_pb
    for i in 1 2 3 4 5; do adb exec-out run-as $PKG cat $F > app.pb; python3 scripts/prefs.py read app.pb > /dev/null && break; sleep 3; done
    python3 scripts/prefs.py write app.pb "$1"; adb push app.pb /data/local/tmp/app.pb >/dev/null
    adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > $F'"
  }
  texts() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb exec-out cat /sdcard/ui.xml | python3 -c "
import sys, xml.etree.ElementTree as ET
for n in ET.fromstring(sys.stdin.read()).iter('node'):
    t = n.get('text') or ''
    if t.strip(): print(t)"; }
  end() { for i in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1900 540 300 150; done; sleep 2; }
  older() {   # $1 name: press the button at the end of the list, then list the ages shown after it
    end; texts > shots/halit2-$1-once.txt
    if tap_text "Daha eski haberler"; then sleep 20; end; end; texts > shots/halit2-$1-sonra.txt; shot halit2-$1-eski
    else echo "no button" > shots/halit2-$1-sonra.txt; fi
  }
  go() { start "$@"; sleep 10; tap_text "Daha sonra" >/dev/null 2>&1 && sleep 2; }
  setup; adb shell run-as $PKG rm -f no_backup/store-demo
  prefs "$(python3 -c "import json; print(json.dumps({'custom_outlets': 'TURKIYE\tGame Rant\thttps://gamerant.com/feed/\nTURKIYE\tGameSpot\thttps://www.gamespot.com/feeds/mashup/'}))")"
  # Older stories first, before the other searches use up Google's patience with the test machine.
  go --es screen search; sleep 2; adb shell input text "Game"; sleep 2; adb shell input keyevent 111; sleep 1
  tap_text "Game Rant"; sleep 15; older outlet
  go; tap_text "Menü"; sleep 2; tap_text "Kaynaklarım"; sleep 20; older mine
  go --es screen settings; tap_text "Kaynaklar"; sleep 3
  tap_text "Kaynak ekle"; sleep 2; tap_text "Web sitesi.*"; sleep 1; adb shell input text "vg247.com"; sleep 1
  adb shell input keyevent 111; sleep 1; tap_text "Ekle"; sleep 30; shot halit2-ekle-vg247; texts > shots/halit2-ekle-vg247.txt
  # Game Rant's page: search a word from its first listed story, then a word that is in none.
  go --es screen search; sleep 2; adb shell input text "Game"; sleep 2; adb shell input keyevent 111; sleep 1
  tap_text "Game Rant"; sleep 15; texts > shots/halit2-outlet.txt
  WORD=$(python3 - shots/halit2-outlet.txt <<'PY'
import re, sys
lines = [l for l in open(sys.argv[1]).read().splitlines() if len(l) > 25 and 'Game Rant' not in l]
words = [w for w in re.findall(r"[A-Za-z]{6,}", lines[0] if lines else "") if w.lower() not in {"gamers", "players", "season", "official"}]
print(max(words, key=len) if words else "Review")
PY
)
  echo "$WORD" > shots/halit2-kelime.txt
  tap_text "Game Rant içinde ara"; sleep 1; adb shell input text "$WORD"; adb shell input keyevent 66; sleep 20
  adb shell input keyevent 111; sleep 1; shot halit2-outlet-ara; texts > shots/halit2-outlet-ara.txt
  tap_text "Temizle|Clear.*" >/dev/null 2>&1; adb shell input keyevent 4; sleep 2
  go --es screen search; sleep 2; adb shell input text "Game"; sleep 2; adb shell input keyevent 111; sleep 1
  tap_text "Game Rant"; sleep 15
  tap_text "Game Rant içinde ara"; sleep 1; adb shell input text "zqxwvj"; adb shell input keyevent 66; sleep 20
  adb shell input keyevent 111; sleep 1; shot halit2-outlet-yok; texts > shots/halit2-outlet-yok.txt
  go --es screen settings; tap_text "Kaynaklar"; sleep 3; shot halit2-kaynaklar
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/halit2-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[halit\]'; then   # the Halit package's new screens, light
  adb shell cmd uimode night no
  prefs() {   # json: write into the app's settings
    adb shell am force-stop $PKG; F=files/datastore/app.preferences_pb
    for i in 1 2 3 4 5; do adb exec-out run-as $PKG cat $F > app.pb; python3 scripts/prefs.py read app.pb > /dev/null && break; sleep 3; done
    python3 scripts/prefs.py write app.pb "$1"; adb push app.pb /data/local/tmp/app.pb >/dev/null
    adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > $F'"
  }
  SAVED=$(printf 'Kaydedilmiş haber: deprem raporu\thttps://ornek.gozet.web.app/kayit-1\tKent Postası\t1798100000000\tDeprem raporunun özeti\t\t\nİkinci kayıt\thttps://ornek.gozet.web.app/kayit-2\tGünlük Bülten\t1798000000000\tBaşka bir özet\t\t')
  setup; prefs "$(python3 -c "import json,sys; print(json.dumps({'saved': sys.argv[1]}))" "$SAVED")"
  start --es screen settings; sleep 3; shot halit-ayarlar
  tap_text "Haber dili"; sleep 2; shot halit-dil
  start --es screen settings; tap_text "Kaynaklar"; sleep 3; shot halit-kaynaklar
  tap_text "Sektör.*|Uzman.*" ; sleep 2; tap_text "Teknoloji"; sleep 2; shot halit-kaynaklar-acik
  start --es screen search; sleep 2; adb shell input keyevent 111; sleep 1
  tap_text "Gelişmiş arama"; sleep 2; shot halit-gelismis
  tap_text "Kaynak seç"; sleep 2; shot halit-kaynak-sec
  adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
  start --es screen saved; sleep 3; tap_text "Kayıtlarda ara"; sleep 1; adb shell input text "deprem"; sleep 2; adb shell input keyevent 111; sleep 1
  shot halit-kayit-ara
  # Real feeds from here (no sample stories): English, Kaynaklarım, an outlet's search and older stories, adding outlets.
  adb shell run-as $PKG rm -f no_backup/store-demo
  go() { start "$@"; sleep 10; tap_text "Daha sonra" >/dev/null 2>&1 && sleep 2; }   # the update prompt of the debug build
  prefs "$(python3 -c "import json; print(json.dumps({'content_language': 'EN', 'custom_outlets': 'TURKIYE\tGame Rant\thttps://gamerant.com/feed/'}))")"
  go; sleep 15; shot halit-en-gundem
  tap_text "Menü"; sleep 2; shot halit-en-menu
  tap_text "Kaynaklarım"; sleep 20; shot halit-mine
  for i in 1 2 3 4 5 6; do adb shell input swipe 540 1900 540 300 200; done; sleep 1
  tap_text "Daha eski haberler" && { sleep 15; shot halit-mine-eski; }
  go --es screen search; sleep 2; adb shell input text "Game"; sleep 2; adb shell input keyevent 111; sleep 1
  tap_text "Game Rant"; sleep 15; shot halit-outlet
  tap_text "Game Rant içinde ara"; sleep 1; adb shell input text "review"; adb shell input keyevent 66; sleep 15; shot halit-outlet-ara
  prefs "$(python3 -c "import json; print(json.dumps({'content_language': 'BOTH'}))")"
  go; sleep 15; shot halit-iki-dil
  for site in gamespot.com vg247.com; do
    go --es screen settings; tap_text "Kaynaklar"; sleep 3
    tap_text "Kaynak ekle"; sleep 2; tap_text "Web sitesi.*"; sleep 1; adb shell input text "$site"; sleep 1
    adb shell input keyevent 111; sleep 1; tap_text "Ekle"; sleep 25; shot "halit-ekle-${site%%.*}"
  done
  go --es screen search; sleep 2; adb shell input text "VG247"; sleep 2; adb shell input keyevent 111; sleep 1
  tap_text "VG247"; sleep 15; shot halit-vg247
  adb shell am force-stop $PKG; adb exec-out run-as $PKG cat files/datastore/app.preferences_pb > app.pb
  python3 scripts/prefs.py read app.pb | grep -E "custom_outlets|content_language" > shots/halit-prefs.txt
  adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -60 > shots/halit-crash.txt
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[serit\]'; then   # only the feed strip and the menu
  serit() {   # suffix
    setup
    # A long-named category for the G case (Savunma sanayii) after the defaults.
    adb shell am force-stop $PKG
    for i in 1 2 3 4 5; do adb exec-out run-as $PKG cat files/datastore/app.preferences_pb > app.pb; python3 scripts/prefs.py read app.pb > /dev/null && break; sleep 3; done
    T=$(python3 -c "import json,sys; sys.path.insert(0,'scripts'); import prefs; t=prefs.read('app.pb').get('topics') or 'TOP\\nLATEST\\nWORLD\\ns:economy\\nBUSINESS\\nTECHNOLOGY\\nSCIENCE\\nHEALTH\\nSPORTS\\nENTERTAINMENT'; print(json.dumps({'topics': t + '\\ns:defense'}))")
    python3 scripts/prefs.py write app.pb "$T"; adb push app.pb /data/local/tmp/app.pb >/dev/null
    adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > files/datastore/app.preferences_pb'"
    start; sleep 10; shot "akis-$1"
    tap_text "Menü" && { sleep 2; shot "menu-$1"; }
    tap_text "Dünya"; sleep 6; shot "kisa-$1"
    start; tap_text "Menü"; sleep 2; tap_text "Son haberler"; sleep 6; shot "orta-$1"
    start; tap_text "Menü"; sleep 2; adb shell input swipe 300 1900 300 700 300; sleep 1; tap_text "Savunma sanayii"; sleep 6; shot "uzun-$1"
    start; tap_text "Menü"; sleep 2; tap_text "Bana Özel"; sleep 8; shot "banaozel-$1"
    adb shell input swipe 540 1700 540 1000 400; sleep 2; shot "kaymis-$1"   # the name row scrolls away, the strip stays
    start; tap_text "Sırala" && { sleep 2; shot "sirala-$1"; }
  }
  adb shell cmd uimode night no; serit acik
  # Bana Özel with nothing followed.
  adb shell am force-stop $PKG
  adb exec-out run-as $PKG cat files/datastore/app.preferences_pb > app.pb
  python3 scripts/prefs.py write app.pb '{"alert_words": ""}'; adb push app.pb /data/local/tmp/app.pb >/dev/null
  adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > files/datastore/app.preferences_pb'"
  start; tap_text "Menü"; sleep 2; tap_text "Bana Özel"; sleep 10; shot "banaozel-takipsiz-acik"
  # Ara: follow a searched word, then search it again in other case: the row is gone and the word is there once.
  start --es screen search; sleep 2; adb shell input text "deprem"; adb shell input keyevent 66; sleep 8; adb shell input keyevent 111; sleep 2
  shot ara-sonuc-acik
  tap_text "Takip et"; sleep 3; shot ara-takip-acik
  start --es screen search; sleep 2; adb shell input text "Deprem"; adb shell input keyevent 66; sleep 8; adb shell input keyevent 111; sleep 2
  shot ara-tekrar-acik
  adb shell am force-stop $PKG
  adb exec-out run-as $PKG cat files/datastore/app.preferences_pb > app.pb; python3 scripts/prefs.py read app.pb | grep alert_words > shots/ara-takip.txt
  start --es screen settings; sleep 3; shot ayarlar-takip-acik
  start; tap_text "Menü"; sleep 2; tap_text "Bana Özel"; sleep 10; shot banaozel-deprem-acik
  adb shell cmd uimode night yes; serit koyu
  nav threebutton; adb shell cmd uimode night no; setup; start; sleep 10; shot akis-ucdugme-acik
  tap_text "Menü" && { sleep 2; shot menu-ucdugme-acik; }
  nav gestural
  ls -la shots; exit 0
fi
if git log -1 --pretty=%B | grep -q '\[klavye\]'; then   # only the keyboard screens
  for m in acik koyu; do
    [ $m = acik ] && adb shell cmd uimode night no || adb shell cmd uimode night yes
    setup; start --es screen search; shot "ara-$m"; adb shell input keyevent 111; sleep 2; shot "ara-klavyesiz-$m"
    start --es screen settings; tap_text "Kaynaklar"; sleep 3; adb shell input swipe 540 1800 540 600 300; sleep 1
    { tap_text "Kaynak ekle"; sleep 2; tap_text "Web sitesi.*"; } && { sleep 3; shot "kaynakekle-$m"; }
  done
  nav threebutton; adb shell cmd uimode night no; setup
  start --es screen search; shot ara-ucdugme-acik
  start --es screen settings; tap_text "Kaynaklar"; sleep 3; adb shell input swipe 540 1800 540 600 300; sleep 1
  { tap_text "Kaynak ekle"; sleep 2; tap_text "Web sitesi.*"; } && { sleep 3; shot kaynakekle-ucdugme-acik; }
  ls -la shots; exit 0
fi
adb shell cmd uimode night no; screens acik
adb shell cmd uimode night yes; screens koyu
# Three-button navigation: the bar stays above the buttons (OLCULER.md). The density nudge makes apps take the new insets.
nav threebutton
adb shell cmd uimode night no; setup; start; sleep 10; shot akis-ucdugme-acik
start --es screen search; shot ara-ucdugme-acik
start --es screen settings; tap_text "Kaynaklar"; sleep 3; adb shell input swipe 540 1800 540 600 300; sleep 1
{ tap_text "Kaynak ekle"; sleep 2; tap_text "Web sitesi.*"; } && { sleep 3; shot kaynakekle-ucdugme-acik; }
adb shell am force-stop $PKG
start; tap_text "Rüzgârdan elektrik üretiminde yeni rekor"
sleep 10; shot haber-ucdugme-acik
nav gestural
adb shell wm size reset; adb shell wm density reset
adb shell cmd uimode night no; start; sleep 10; shot akis-411-acik
ls -la shots
