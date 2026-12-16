#!/bin/bash
# Installs the app on the emulator, opens its main screens and saves screenshots.
# Fails only if the app crashes.
set -x
PKG=com.ege.newswidget
mkdir -p shots
shot() { adb shell cmd statusbar collapse; sleep 1; adb exec-out screencap -p > "shots/$1.png"; }
adb install -r Lahza.apk
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 8; shot 00-welcome
# Tap "Start reading" (the welcome's last button) by scrolling down and tapping near the bottom.
adb shell input swipe 500 1800 500 200 200
sleep 2
adb shell input tap 540 2150
sleep 20; shot 01-news
adb shell input swipe 900 1300 150 1300 250
sleep 12; shot 02-next-tab
adb shell cmd statusbar collapse; sleep 6; adb shell input tap 80 180
sleep 3; shot 03-menu
adb shell input keyevent 4
LINK=$(curl -sL -A "Mozilla/5.0" https://feeds.bbci.co.uk/news/world/rss.xml | grep -o '<link><!\[CDATA\[[^]]*\|<link>[^<]*' | sed -n 3p | sed 's/<link>//; s/<!\[CDATA\[//; s/&amp;/\&/g')
echo "Reader test link: $LINK"
adb shell am start -W -n $PKG/.MainActivity -a com.ege.newswidget.OPEN_ARTICLE -d "'$LINK'" --es title "'Reader test'" --es source "'BBC News'"
sleep 15; shot 04-reader
adb shell input swipe 500 1500 500 500 300
sleep 2; shot 05-reader-scrolled
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity --es screen settings
sleep 6; shot 06-settings
adb shell input swipe 500 1600 500 300 300
sleep 2; shot 07-settings-more
adb shell am start -W -n $PKG/.SettingsActivity --ei appWidgetId 7
sleep 6; shot 08-widget-settings
adb logcat -d > shots/logcat.txt
STATUS=0
if grep -q "FATAL EXCEPTION" shots/logcat.txt; then
  grep -A 30 "FATAL EXCEPTION" shots/logcat.txt
  STATUS=1
fi
# Shut the emulator down here: the runner's own shutdown sometimes hangs.
adb emu kill || true
exit $STATUS
