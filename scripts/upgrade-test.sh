#!/bin/bash
# Update from main (1021) to the shared design with old settings in place: countries chosen (KKTC among them), line
# spacing changed, daily download on, a larger text size, a story text percentage and a saved story. After the update
# nothing saved may be lost, the old values stay stored, and the new ones follow OLCULER.md.
PKG=com.ege.newswidget
F=files/datastore/app.preferences_pb
mkdir -p shots
set -x
adb shell settings put global hide_error_dialogs 1
adb shell wm size 1080x2361; adb shell wm density 480   # 360 dp, Ege's phone's width
timeout 120 adb install old.apk || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true   # the permission prompt would cover the widget's pin dialog
adb shell run-as $PKG mkdir -p no_backup
adb shell run-as $PKG touch no_backup/emulator-tests no_backup/smoke-gate no_backup/store-demo
adb shell cmd locale set-app-locales $PKG --locales tr-TR
timeout 60 adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true; sleep 15
# A widget saved with the old wallpaper colours (removed Dec 25) must still draw after the update.
eval "$(sed -n '/^tap_text() {/,/^}/p' scripts/design-shots.sh)"
adb shell input keyevent 3; sleep 2
timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true --ez pin_widget true; sleep 8
tap_text "add to home screen|ana ekrana ekle|add|ekle" || true
sleep 6; adb shell input keyevent 3; sleep 30
adb shell am force-stop $PKG
for i in 1 2 3 4 5; do adb exec-out run-as $PKG cat $F > old.pb; python3 scripts/prefs.py read old.pb > /dev/null && break; sleep 3; done
cp old.pb shots/old-raw.pb; xxd old.pb | head -40 > shots/old-raw.txt
SAVED=$(printf 'Kaydedilmiş haber\thttps://ornek.gozet.web.app/kayit-1\tKent Postası\t1798100000000\tKaydedilen haberin özeti\t\t')
python3 scripts/prefs.py write old.pb "$(python3 -c "import json,sys; print(json.dumps({
 'regions': 'TURKIYE,KKTC,SPAIN', 'home': 'TURKIYE', 'topics': 'TOP\nSPORTS\ns:kktc\nk:KKTC', 'reader_spacing': 'WIDE',
 'offline_auto': True, 'offline_time': 420, 'downloaded_daily': 'x', 'app_text_size': 'LARGE', 'reader_scale': 120,
 'reading_default': True, 'onboarded': True, 'saved': sys.argv[1], 'digest_region': 'SPAIN', 'breaking_regions': 'TURKIYE,SPAIN'}))" "$SAVED")"
adb push old.pb /data/local/tmp/app.pb
adb shell "run-as $PKG sh -c 'cat /data/local/tmp/app.pb > $F'"
python3 scripts/prefs.py read old.pb > shots/before.json
W=$(adb shell run-as $PKG ls files/datastore | tr -d '\r' | grep -m1 '^appWidget')
echo "$W" > shots/widget-file.txt
if [ -n "$W" ]; then
  adb exec-out run-as $PKG cat "files/datastore/$W" > w.pb
  python3 scripts/prefs.py write w.pb '{"theme": "WALLPAPER", "opacity": 60}'
  python3 scripts/prefs.py read w.pb > shots/widget-before.json
  adb push w.pb /data/local/tmp/w.pb
  adb shell "run-as $PKG sh -c 'cat /data/local/tmp/w.pb > files/datastore/$W'"
fi
timeout 120 adb install -r new.apk || exit 1
adb logcat -c
timeout 60 adb shell am start -W -n $PKG/.MainActivity; sleep 20
adb logcat -d | grep -E -A30 "FATAL EXCEPTION|AndroidRuntime" | head -80 > shots/crash.txt
adb exec-out screencap -p > shots/after-akis.png
adb shell am force-stop $PKG; timeout 60 adb shell am start -W -n $PKG/.MainActivity --es screen saved; sleep 10
adb exec-out screencap -p > shots/after-kayitlar.png
adb shell input keyevent 3; sleep 40
adb exec-out screencap -p > shots/after-widget.png
adb logcat -d | grep -E -A30 "FATAL EXCEPTION|AndroidRuntime" | head -80 >> shots/crash.txt
adb shell am force-stop $PKG
adb exec-out run-as $PKG cat $F > new.pb
python3 scripts/prefs.py read new.pb > shots/after.json
adb shell dumpsys jobscheduler | grep -c "daily_text" > shots/daily-jobs.txt || true
set +x
python3 - <<'PY'
import json
a = json.load(open('shots/after.json')); fails = []
def check(name, ok): print(('OK   ' if ok else 'FAIL ') + name); ok or fails.append(name)
check('saved story kept', 'kayit-1' in a.get('saved', ''))
check('old countries stay stored', a.get('regions') == 'TURKIYE,KKTC,SPAIN')
check('KKTC is no category any more', 's:kktc' not in a.get('topics', '').split('\n'))
check('other picks and a followed KKTC word stay', {'SPORTS', 'k:KKTC'} <= set(a.get('topics', '').split('\n')))
check('old line spacing stays stored', a.get('reader_spacing') == 'WIDE')
check('old daily download stays stored', a.get('offline_auto') is True)
check('daily list emptied', 'downloaded_daily' not in a)
check('Büyük became Çok büyük on a narrow phone', a.get('app_text_size_v2') == 'HUGE')
check('old text size stays stored', a.get('app_text_size') == 'LARGE')
check('story percentage kept where the app size was converted', a.get('reader_scale_v2') == 120)
check('reading mode kept', a.get('reading_default') is True)
check('one-time step done', a.get('shared_design_v1') is True)
check('widget with the old wallpaper colours was on the home screen', open('shots/widget-file.txt').read().strip() != '')
check('no crash after the update', open('shots/crash.txt').read().strip() == '')
open('shots/result.txt', 'w').write('\n'.join(fails) or 'all passed')
raise SystemExit(1 if fails else 0)
PY
