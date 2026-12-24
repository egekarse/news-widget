#!/bin/bash
# Screenshots of the floating notices (update available, update downloaded, muted story) over the
# feed with sample stories, in light and dark, and at a large font on a narrow phone. Then the Turkish case check.
PKG=com.ege.newswidget
mkdir -p shots
timeout 120 adb install -r gozet.apk || exit 1
# The emulator's launcher can stall on a slow runner; its "not responding" dialog would cover the pictures.
adb shell settings put global hide_error_dialogs 1
adb shell cmd locale set-app-locales $PKG --locales tr-TR
adb shell run-as $PKG mkdir -p no_backup
adb shell run-as $PKG touch no_backup/emulator-tests no_backup/smoke-gate no_backup/store-demo
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true
sleep 25
take() { # name mode state
  adb shell cmd uimode night $2; sleep 2
  adb shell am force-stop $PKG
  timeout 60 adb shell am start -W -n $PKG/.MainActivity --es notice_preview $3
  sleep 12; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null; adb shell cmd statusbar collapse; sleep 1
  timeout 40 adb exec-out screencap -p > "shots/$1.png"
}
for mode in no yes; do
  t=$([ $mode = yes ] && echo koyu || echo acik)
  for st in available downloading ready muted; do take "$t-$st" $mode $st; done
done
# The black theme is the app's own setting.
adb shell am force-stop $PKG
timeout 60 adb shell am start -W -n $PKG/.MainActivity --es set_theme BLACK; sleep 8
for st in available downloading ready muted; do take "siyah-$st" yes $st; done
adb shell am force-stop $PKG
timeout 60 adb shell am start -W -n $PKG/.MainActivity --es set_theme WALLPAPER; sleep 8
adb shell settings put system font_scale 1.3
adb shell wm size 720x1520; adb shell wm density 320
for st in available ready muted; do take "buyuk-yazi-dar-$st" yes $st; done
ls -la shots
adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0
adb logcat -c
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_turkish_case true >/dev/null
sleep 10
adb logcat -d | grep "turkish case" | tee shots/turkish-case.txt
