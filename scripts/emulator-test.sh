#!/bin/bash
# Installs the app on the emulator, opens its main screens and saves screenshots.
# Fails only if the app crashes.
set -x
PKG=com.ege.newswidget
mkdir -p shots
shot() { adb shell cmd statusbar collapse; sleep 1; adb exec-out screencap -p > "shots/$1.png"; }
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  python3 - "$1" <<'PY'
import re, sys, subprocess
xml = open('/tmp/ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', xml):
    n = m.group(0)
    t = re.search(r' text="([^"]*)"', n).group(1)
    d = (re.search(r' content-desc="([^"]*)"', n) or re.search(r'()', '')).group(1)
    if re.fullmatch(sys.argv[1], t, re.I) or (d and re.fullmatch(sys.argv[1], d, re.I)):
        t = t or d
        x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
        subprocess.run(['adb', 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)])
        print('tapped', t); break
PY
}
adb install -r Pulse.apk
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 8; shot 00-welcome
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true
sleep 25; shot 01-news
adb shell input swipe 900 1300 150 1300 250
sleep 12; shot 02-next-tab
adb shell cmd statusbar collapse; sleep 6; adb shell input tap 80 180
sleep 3; shot 03-menu
adb shell input keyevent 4
LINK=$(curl -sL -A "Mozilla/5.0" https://feeds.bbci.co.uk/news/world/rss.xml | grep -o '<link><!\[CDATA\[[^]]*\|<link>[^<]*' | sed -n 3p | sed 's/<link>//; s/<!\[CDATA\[//; s/&amp;/\&/g')
echo "Reader test link: $LINK"
# By default a story opens on the outlet's site in Pulse's browser, with a reading mode button.
adb shell am start -W -n $PKG/.MainActivity -a com.ege.newswidget.OPEN_ARTICLE -d "'$LINK'" --es title "'Reader test'" --es source "'BBC News'"
sleep 15; shot 03b-story-in-browser
adb shell input keyevent 4
sleep 2
adb shell am start -W -n $PKG/.MainActivity -a com.ege.newswidget.OPEN_ARTICLE -d "'$LINK'" --es title "'Reader test'" --es source "'BBC News'" --ez reader true
sleep 15; shot 04-reader
adb shell input swipe 500 1500 500 500 300
sleep 2; shot 05-reader-scrolled
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity --es screen settings
sleep 6; shot 06-settings
tap_text "countries and outlets"
sleep 3; shot 07-settings-outlets
adb shell input swipe 500 1600 500 300 300
sleep 2; shot 07a-settings-outlets-more
adb shell input keyevent 4
sleep 2
tap_text "notifications"
sleep 3; shot 07c-settings-notifications
adb shell input keyevent 4
sleep 2
tap_text "account"
sleep 3; shot 07d-settings-account
adb shell cmd uimode night yes
sleep 3
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity
sleep 15; shot 07b-news-dark
adb shell cmd uimode night no
adb shell am start -W -n $PKG/.SettingsActivity --ei appWidgetId 7
sleep 6; shot 08-widget-settings
# Add the widget to the home screen through the launcher's own dialog, then look at it.
adb shell input keyevent 3
sleep 2
adb shell am start -W -n $PKG/.MainActivity --ez pin_widget true
sleep 4; shot 09-pin-dialog
tap_text "add|add automatically|add to home screen"
sleep 4
adb shell input keyevent 3
sleep 45; shot 10-widget-home
# Audio briefing: start it from the app, pause it from the bar, then stop it.
adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true
sleep 12
# The sort menu, then the headphone icon in the top bar (Pixel 6 screen, 1080 wide).
adb shell input tap 880 210
sleep 2; shot 10b-sort-menu
adb shell input keyevent 4
sleep 1
adb shell input tap 754 210
sleep 8; shot 11-briefing
# Media keys go through the media session, like headphone buttons do.
adb shell input keyevent KEYCODE_MEDIA_PAUSE
sleep 3; shot 12-briefing-paused
adb shell dumpsys media_session | grep -iE "lahza|state=PlaybackState|Media button session" | head -6 || true
adb shell input keyevent KEYCODE_MEDIA_PLAY
sleep 3
adb shell input keyevent KEYCODE_MEDIA_NEXT
sleep 3; shot 13-briefing-next
adb shell input keyevent KEYCODE_MEDIA_STOP
sleep 2
# The battery prompt on opening, and where "Allow" leads.
adb shell am start -n $PKG/.MainActivity --ez test_battery_prompt true >/dev/null
sleep 6; shot 14-battery-prompt
tap_text "allow"
sleep 4; shot 15-battery-system
adb shell input keyevent 4
sleep 2
# Update inside the app: download the newest release, then Android asks to allow installs from Pulse.
adb shell am start -n $PKG/.MainActivity --ez test_update true >/dev/null
sleep 30; shot 16-update-install
adb shell input keyevent 4
sleep 2
# Google News stories open with their outlet's text.
adb shell am start -n $PKG/.MainActivity --es test_read "log.com.tr,haberturk.com,milliyet.com.tr,cnnturk.com,ntv.com.tr,tr.euronews.com,indyturk.com,dw.com/tr,bbc.com/turkce" >/dev/null
sleep 110
# Pulse's own browser with ads blocked.
adb shell am start -n $PKG/.MainActivity --es test_browser "https://www.haberturk.com/" >/dev/null
sleep 40; shot 17-browser-adblock
adb shell input keyevent 4
sleep 2
# A breaking alert with its one-line gist, seen in the notification shade.
adb shell am start -n $PKG/.MainActivity --ez test_breaking true >/dev/null
sleep 35
adb shell cmd statusbar expand-notifications
sleep 3; adb exec-out screencap -p > shots/18-breaking-alert.png
adb shell cmd statusbar collapse
sleep 1
# The 12:00 summary as one notification.
adb shell am start -n $PKG/.MainActivity --ez test_digest true >/dev/null
sleep 50
adb shell cmd statusbar expand-notifications
sleep 3; adb exec-out screencap -p > shots/19-digest.png
adb shell cmd statusbar collapse
sleep 1
# The EMA voice on the device: download, timing, and a sample.
adb shell am start -n $PKG/.MainActivity --ez test_ema true >/dev/null
sleep 150
adb pull /sdcard/Android/data/$PKG/files/ema-test.wav shots/ema-test.wav >/dev/null 2>&1 || true
# Waits up to $2 seconds for a PulseTest log line.
wait_log() { for _ in $(seq 1 $(( $2 / 5 ))); do adb get-state >/dev/null 2>&1 || return 1; adb logcat -d | grep -q "PulseTest.*$1" && return 0; sleep 5; done; return 1; }
adb shell am start -n $PKG/.MainActivity --ez test_gundem true >/dev/null
sleep 30
# The yazgı voice on the device: download, timing, and a sample.
adb shell am start -n $PKG/.MainActivity --ez test_yazgi true >/dev/null
wait_log "yazgi done" 600 || echo "yazgi test timed out"
adb pull /sdcard/Android/data/$PKG/files/yazgi-test.wav shots/yazgi-test.wav >/dev/null 2>&1 || true
# The player: an article read aloud, the bar staying at the bottom.
adb shell am start -n $PKG/.MainActivity --ez test_player true >/dev/null
sleep 25; adb exec-out screencap -p > shots/21-player.png
adb shell cmd statusbar expand-notifications
sleep 3; adb exec-out screencap -p > shots/22-player-notification.png
adb shell cmd statusbar collapse
sleep 20
# The morning briefing: made from what's followed, its notification, then the whole thing in the natural voice.
adb shell am start -n $PKG/.MainActivity --ez test_morning true >/dev/null
wait_log "morning [0-9]* stories" 180 || true
sleep 3
adb shell cmd statusbar expand-notifications
sleep 3; adb exec-out screencap -p > shots/20-morning.png
adb shell cmd statusbar collapse
wait_log "morning audio saved" 1500 || echo "morning audio timed out"
adb pull /sdcard/Android/data/$PKG/files/morning-sample.wav shots/morning-sample.wav >/dev/null 2>&1 || true
sleep 1
# Adding outlets by their website: one with its own feed link, one bare domain.
for site in reuters.com bbc.com sozcu.com.tr; do
  adb shell am start -n $PKG/.MainActivity --es test_outlet $site >/dev/null
  sleep 15
done
STATUS=0
# An emulator that dropped out tested nothing: no release.
adb get-state >/dev/null 2>&1 || { echo "Emulator dropped out"; STATUS=1; }
adb logcat -d > shots/logcat.txt
grep "PulseTest" shots/logcat.txt || true
if grep -q "FATAL EXCEPTION" shots/logcat.txt; then
  grep -A 30 "FATAL EXCEPTION" shots/logcat.txt
  STATUS=1
fi
# Shut the emulator down here: the runner's own shutdown sometimes hangs.
adb emu kill || true
exit $STATUS
