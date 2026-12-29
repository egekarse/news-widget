#!/bin/bash
# Installs the app on the emulator, opens its main screens and saves screenshots.
# Fail on app crashes, a lost emulator or missing captures.
set -x
PKG=com.ege.newswidget
mkdir -p shots
require_device() {
  timeout 10 adb get-state 2>/dev/null | grep -qx device || {
    echo "Emulator connection lost" >&2
    exit 1
  }
}
capture_screen() {
  require_device
  timeout 40 adb exec-out screencap -p > "shots/$1.png" || {
    timeout 5 adb get-state || true
    tail -50 /tmp/kesit-emulator-crashes.txt
    exit 1
  }
  test -s "shots/$1.png" || exit 1
}
shot() {
  require_device
  timeout 10 adb shell cmd statusbar collapse
  sleep 1
  # Only close a stalled Pixel Launcher dialog. Never dismiss a Kesit error.
  if timeout 12 adb shell dumpsys window | grep -Ei 'mCurrentFocus=.*(not responding|ANR).*([.]nexuslauncher|Pixel Launcher)'; then
    tap_text "Close app"
    sleep 4
  fi
  capture_screen "$1"
}
tap_text() {
  python3 - "$1" <<'PY'
import re, subprocess, sys, time, xml.etree.ElementTree as ET
label = re.compile(sys.argv[1], re.IGNORECASE)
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
        subprocess.run(['adb', 'shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)],
                       check=True, timeout=10)
        print('tapped', text or desc)
        sys.exit(0)
    break
sys.exit(1)
PY
}
timeout 120 adb install -r Kesit.apk || exit 1
# Allow the fresh system image to finish launcher provisioning before testing pinning.
sleep 85
adb shell run-as "$PKG" mkdir -p no_backup || exit 1
adb shell run-as "$PKG" touch no_backup/emulator-tests no_backup/smoke-gate || exit 1
trap 'timeout 10 adb shell run-as "$PKG" rm -f no_backup/emulator-tests no_backup/smoke-gate' EXIT
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
# Preserve crash diagnostics even if the emulator itself disappears.
adb logcat -b crash -v brief > /tmp/kesit-emulator-crashes.txt &
crash_log_pid=$!
timeout 90 adb shell am start -W -n $PKG/.MainActivity
sleep 8; shot 00-welcome
tap_text "Business" || exit 1   # a new install starts with no category picked
sleep 1
tap_text "Next" || exit 1
sleep 2; shot 00a-onboarding-outlets
tap_text "Next" || exit 1
sleep 2; shot 00b-onboarding-balanced
tap_text "Compact" || exit 1
sleep 2; shot 00c-onboarding-compact
tap_text "Balanced" || exit 1
sleep 2
# The fourth step: theme and listening voice, with a download button for each natural voice.
tap_text "Next" || exit 1
sleep 2; shot 00d-onboarding-voice
if tap_text "Download Ekin"; then
  sleep 2
  tap_text "Download now" || true
  sleep 20; shot 00e-voice-downloading
fi
adb shell am force-stop $PKG
timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true
sleep 25; shot 01-news
adb shell input swipe 900 1300 150 1300 250
sleep 12; shot 02-next-tab
adb shell cmd statusbar collapse; sleep 6; adb shell input tap 80 180
sleep 3; shot 03-menu
adb shell input keyevent 4
LINK=$(curl -sL --max-time 20 -A "Mozilla/5.0" https://feeds.bbci.co.uk/news/world/rss.xml | grep -o '<link><!\[CDATA\[[^]]*\|<link>[^<]*' | sed -n 3p | sed 's/<link>//; s/<!\[CDATA\[//; s/&amp;/\&/g')
echo "Reader test link: $LINK"
# By default a story opens on the outlet's site in Pulse's browser, with a reading mode button.
timeout 90 adb shell am start -W -n $PKG/.MainActivity -a com.ege.newswidget.OPEN_ARTICLE -d "'$LINK'" --es title "'Reader test'" --es source "'BBC News'"
sleep 15; shot 03b-story-in-browser
adb shell input keyevent 4
sleep 2
timeout 90 adb shell am start -W -n $PKG/.MainActivity -a com.ege.newswidget.OPEN_ARTICLE -d "'$LINK'" --es title "'Reader test'" --es source "'BBC News'" --ez reader true
sleep 15; shot 04-reader
adb shell input swipe 500 1500 500 500 300
sleep 2; shot 05-reader-scrolled
adb shell am force-stop $PKG
timeout 90 adb shell am start -W -n $PKG/.MainActivity --es screen settings
sleep 6; shot 06-settings
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || exit 1
if adb exec-out cat /sdcard/ui.xml | grep -q 'Remove ads'; then
  echo "Unexpected subscription promotion in launch edition"; exit 1
fi
# Settings in the shared design: grouped rows, each opening its own page. A missing row stops the release.
open_page() {
  if tap_text "$1"; then sleep 3; shot "$2"; adb shell input keyevent 4; sleep 2
  else echo "Settings row missing: $1"; exit 1; fi
}
# The short main page of Dec 27: eight rows; words open from Categories and words, text size sits in Look and reading.
open_page "Categories and words" 06-settings-categories
open_page "Sources and language" 07-settings-outlets
open_page "Notifications" 07c-settings-notifications
open_page "Look and reading" 06a-appearance
if tap_text "Categories and words"; then sleep 3; tap_text "Followed words" || { echo "Settings row missing: Followed words"; exit 1; }
  sleep 3; shot 07c-settings-followed; adb shell input keyevent 4; sleep 2; adb shell input keyevent 4; sleep 2
else echo "Settings row missing: Categories and words"; exit 1; fi
# The account block now sits at the top of Settings.
tap_text "^Sign in" || exit 1
sleep 3; shot 07d-settings-account
if tap_text "Sign in with email"; then
  sleep 1; shot 07d-login
  # A wrong password shows the reason and no wait for the first tries.
  tap_text "^Email$" && adb shell input text "smoke-test@example.org"
  tap_text "^Password$" && adb shell input text "wrongpass1"
  adb shell input keyevent BACK; sleep 1
  tap_text "^Sign in$" || true
  sleep 8; shot 07d-login-wrong
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  if adb exec-out cat /sdcard/ui.xml | grep -q "Try again in"; then echo "Wait shown after one wrong password"; exit 1; fi
  adb shell input keyevent BACK; sleep 2
fi
if tap_text "Create account"; then
  sleep 1; shot 07d-create
  adb shell input keyevent BACK; sleep 2
fi
adb shell cmd uimode night yes
sleep 3
# Feedback starts on Suggestion. Check the dropdown and switch to Problem without submitting.
adb shell am force-stop "$PKG"
timeout 90 adb shell am start -W -n "$PKG/.MainActivity" --es screen settings
sleep 7
shot 07-settings-dark
for label in "Listening" "Hidden words" "Open articles in"; do
  if tap_text "$label"; then
    sleep 2; shot "07-settings-${label%% *}"
    adb shell input keyevent BACK; sleep 2
  fi
done
if tap_text "Search settings"; then
  sleep 2; adb shell input text "size"
  sleep 1; shot 07-search-theme
  # Tap the destination label, not the text in the focused search field.
  tap_text "Text size"
  sleep 2; shot 07-appearance
  adb shell input keyevent BACK; sleep 2
fi
adb shell input swipe 500 1600 500 400 300
sleep 2
tap_text "Send feedback" || exit 1
sleep 2; shot 07f-feedback
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || exit 1
adb exec-out cat /sdcard/ui.xml > /tmp/kesit-feedback.xml || exit 1
grep -q 'text="Send"' /tmp/kesit-feedback.xml || exit 1
if grep -Eq 'Sending is currently unavailable|Save draft|@gmail.com' /tmp/kesit-feedback.xml; then
  echo "Feedback is unconfigured or exposing an email address"; exit 1
fi
tap_text "Suggestion" || exit 1
sleep 1; shot 07g-feedback-dropdown
tap_text "Problem" || exit 1
sleep 1; shot 07h-feedback-problem
adb shell am force-stop $PKG
timeout 90 adb shell am start -W -n $PKG/.MainActivity
sleep 15; shot 07b-news-dark
timeout 45 adb shell am start -W -n "$PKG/.MainActivity" --ei test_feed_density 2
sleep 3; shot 07b-compact
tap_text "Like story"
sleep 1; shot 07b-compact-heart
if tap_text "Save"; then
  sleep 1; shot 07b-compact-saved
  tap_text "Remove from saved"
fi
tap_text "Unlike story"
timeout 45 adb shell am start -W -n "$PKG/.MainActivity" --ei test_feed_density 1
sleep 3
tap_text "Like story"
sleep 1; shot 07i-heart
tap_text "Unlike story"
sleep 1; shot 07j-undo-heart
tap_text "More"
sleep 1; shot 07k-menu
adb shell input keyevent BACK
# Check the old ad position for a gap or an unexpected upsell.
adb shell input swipe 540 1900 540 500 400; sleep 2; adb shell input swipe 540 1900 540 500 400; sleep 4; shot 07e-feed
adb shell cmd uimode night no
# Add the widget to the home screen through the launcher's own dialog, then look at it.
adb shell input keyevent 3
sleep 2
timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez pin_widget true
sleep 4; shot 09-pin-dialog
tap_text "add|add automatically|add to home screen"
sleep 4
adb shell input keyevent 3
sleep 45; shot 10-widget-home
# Only an actual bound widget has Glance state. Launcher item IDs are not appWidgetIds.
WIDGET_ID=$(adb logcat -d -s AddWorkspaceItemsTask:D | sed -nE '/NewsWidgetReceiver/s/.*appWidgetId=([0-9]+).*/\1/p' | tail -1)
if [ -n "$WIDGET_ID" ]; then
  timeout 90 adb shell am start -W -n "$PKG/.SettingsActivity" --ei appWidgetId "$WIDGET_ID"
  sleep 4; shot 08-widget-settings
  adb shell input keyevent BACK; sleep 2
fi
# Feed toolbar and single-article playback controls.
timeout 90 adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true
sleep 12
tap_text "Sort"
sleep 2; shot 10b-sort-menu
adb shell input keyevent 4
sleep 1
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_player true >/dev/null
sleep 8; shot 11-article
# Media keys go through the media session, like headphone buttons do.
adb shell input keyevent KEYCODE_MEDIA_PAUSE
sleep 3; shot 12-article-paused
adb shell dumpsys media_session | grep -iE "lahza|state=PlaybackState|Media button session" | head -6 || true
adb shell input keyevent KEYCODE_MEDIA_PLAY
sleep 3
adb shell input keyevent KEYCODE_MEDIA_FAST_FORWARD
sleep 3; shot 13-article-forward
adb shell input keyevent KEYCODE_MEDIA_STOP
sleep 2
# The battery prompt on opening, and where "Allow" leads.
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_battery_prompt true >/dev/null
sleep 6; shot 14-battery-prompt
tap_text "Open app info"
sleep 4; shot 15-battery-system
adb shell input keyevent 4
sleep 2
# Update inside the app: download the newest release, then Android asks to allow installs from Pulse.
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_update true >/dev/null
sleep 30; shot 16-update-install
adb shell input keyevent 4
sleep 2
# Google News stories open with their outlet's text.
timeout 45 adb shell am start -n $PKG/.MainActivity --es test_read "log.com.tr,haberturk.com,milliyet.com.tr,cnnturk.com,ntv.com.tr,tr.euronews.com,indyturk.com,dw.com/tr,bbc.com/turkce" >/dev/null
sleep 110
# Pulse's own browser with ads blocked.
timeout 45 adb shell am start -n $PKG/.MainActivity --es test_browser "https://www.haberturk.com/" >/dev/null
sleep 40; shot 17-browser-adblock
adb shell input keyevent 4
sleep 2
# A breaking alert with its one-line gist, seen in the notification shade.
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_breaking true >/dev/null
sleep 35
adb shell cmd statusbar expand-notifications
sleep 3; capture_screen 18-breaking-alert
# Exercise the system action if Android expanded the alert.
tap_text ".*More like this"
sleep 2
adb shell cmd statusbar collapse
sleep 1
# The 12:00 summary as one notification.
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_digest true >/dev/null
sleep 50
adb shell cmd statusbar expand-notifications
sleep 3; capture_screen 19-digest
# Tap the actual system notification while MainActivity is running.
tap_text "Gözet Daily"
sleep 4; shot 19a-digest-open
# Exercise the same intent on a cold start with a missing history ID.
adb shell am force-stop "$PKG"
timeout 90 adb shell am start -W -n "$PKG/.MainActivity" -a "$PKG.OPEN_DIGEST" --el digest_time 1 || exit 1
sleep 8; shot 19a-digest-cold
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 &&
  adb exec-out cat /sdcard/ui.xml | grep -q 'text="Notifications"' || { echo "Daily digest did not open the inbox"; exit 1; }
# Reopen from a cold start so the bell exercises persisted alerts, not the system shade.
adb shell am force-stop "$PKG"
timeout 90 adb shell am start -W -n "$PKG/.MainActivity" || exit 1
sleep 9
tap_text "Notifications"
sleep 3; shot 19b-inbox
tap_text ".*Less like this"
sleep 2; shot 19c-vote
tap_text ".*Less like this"
sleep 2; shot 19d-undo
adb shell cmd uimode night yes
sleep 4; shot 19e-inbox-dark
adb shell cmd uimode night no
sleep 3
adb shell input keyevent 4
sleep 2
# The EMA voice on the device: download, timing, and a sample.
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_ema true >/dev/null
sleep 150
adb pull /sdcard/Android/data/$PKG/files/ema-test.wav shots/ema-test.wav >/dev/null 2>&1 || true
# Both voices come from gozet-sesler: a release stops when either doesn't download and pass its checksums.
timeout 15 adb logcat -d | grep -q "PulseTest.*ema ready true" || { echo "Ekin's voice did not download"; timeout 15 adb logcat -d | grep -E "PulseTest.*ema|PulseVoice" | tail -5; exit 1; }
# Waits up to $2 seconds for a PulseTest log line.
wait_log() { for _ in $(seq 1 $(( $2 / 5 ))); do require_device; timeout 15 adb logcat -d | grep -q "PulseTest.*$1" && return 0; sleep 5; done; return 1; }
# Turkish capitals in case-insensitive patterns, as Android's own regex engine reads them.
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_turkish_case true >/dev/null
wait_log "turkish case done" 60 || echo "turkish case check timed out"
if timeout 15 adb logcat -d | grep -q "PulseTest.*turkish case FAIL"; then adb logcat -d | grep "turkish case"; exit 1; fi
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_gundem true >/dev/null
sleep 30
# The yazgı voice on the device: download, timing, and a sample.
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_yazgi true >/dev/null
wait_log "yazgi done" 600 || echo "yazgi test timed out"
adb pull /sdcard/Android/data/$PKG/files/yazgi-test.wav shots/yazgi-test.wav >/dev/null 2>&1 || true
timeout 15 adb logcat -d | grep -q "PulseTest.*yazgi ready true" || { echo "Duru's voice did not download"; timeout 15 adb logcat -d | grep -E "PulseTest.*yazgi|PulseVoice" | tail -5; exit 1; }
# The player: an article read aloud, the bar staying at the bottom.
timeout 45 adb shell am start -n $PKG/.MainActivity --ez test_player true >/dev/null
sleep 25; capture_screen 21-player
adb shell cmd statusbar expand-notifications
sleep 3; capture_screen 22-player-notification
adb shell cmd statusbar collapse
sleep 20
# Adding outlets by their website: one with its own feed link, one bare domain.
for site in reuters.com bbc.com sozcu.com.tr; do
  timeout 45 adb shell am start -n $PKG/.MainActivity --es test_outlet $site >/dev/null
  sleep 15
done
# Exercise the reader with deterministic local text and a delayed body, without calling Gemini.
adb shell am force-stop "$PKG"
timeout 90 adb shell am start -W -n "$PKG/.MainActivity" --ez test_summary true || exit 1
sleep 2; shot 22a-reader-loading
sleep 9
tap_text "AI summary.*"
sleep 2; shot 22a-summary-language
tap_text "Show summary"
sleep 7; shot 22b-reader-points
# The reader actions stay pinned. Changing the vote must replace the previous one.
tap_text "Like story"
sleep 1; shot 22b-reader-like
adb shell input swipe 490 1850 490 490 640
sleep 2; shot 22c-reader-feedback
tap_text "Less like this"
sleep 1; shot 22c-reader-less
tap_text "Undo .*Show less.*"
sleep 1; shot 22c-reader-undo
# Contrast when the device is dark and the page uses light paper. Keep Aa and the footer visible in separate shots.
adb shell cmd uimode night yes
sleep 3
adb shell am force-stop "$PKG"
timeout 90 adb shell am start -W -n "$PKG/.MainActivity" --ez test_summary true || exit 1
sleep 12
tap_text "Reading settings"
sleep 2
tap_text "Paper"
sleep 2; shot 22d-paper-controls
adb shell input keyevent BACK
sleep 2
adb shell input swipe 490 1850 490 490 640
sleep 2; shot 22e-paper-feedback
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || exit 1
if adb exec-out cat /sdcard/ui.xml | grep -q 'Remove ads'; then
  echo "Unexpected ad in reader"; exit 1
fi
# Verify Turkish labels at the larger font scale, then restore emulator defaults.
adb shell am force-stop "$PKG"
adb shell settings put system font_scale 1.3
adb shell cmd locale set-app-locales "$PKG" --user 0 --locales tr-TR
sleep 3
timeout 90 adb shell am start -W -n "$PKG/.MainActivity" --es screen settings || exit 1
sleep 6
if tap_text "Bildirimler"; then
  sleep 2; shot 22l-notifications-tr
  adb shell input keyevent BACK; sleep 2
fi
# Reopen setup after a previous notification denial. Accept only the emulator permission prompt.
adb shell am force-stop "$PKG"
adb shell settings put system font_scale 1.0
adb shell pm revoke "$PKG" android.permission.POST_NOTIFICATIONS
adb shell pm clear-permission-flags "$PKG" android.permission.POST_NOTIFICATIONS user-fixed || exit 1
adb shell pm set-permission-flags "$PKG" android.permission.POST_NOTIFICATIONS user-set || exit 1
timeout 90 adb shell am start -W -n "$PKG/.MainActivity" --es screen settings || exit 1
sleep 6
adb shell input swipe 480 1650 480 600 430
sleep 2
tap_text "Hakkında" || exit 1
sleep 2; shot 22m-about-tr
tap_text "Güncellemeleri denetle" || exit 1
# The public GitHub API can rate-limit a shared runner. Both outcomes must be explicit.
for attempt in {1..10}; do
  sleep 2
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || continue
  if adb exec-out cat /sdcard/ui.xml | grep -Eq 'Gözet güncel|Güncelleme kontrol edilemedi|Gözet 1[.][0-9]+ hazır'; then
    shot 22m-update-result-tr
    break
  fi
done
test -s shots/22m-update-result-tr.png || exit 1
tap_text "İlk kurulumu ve turu yeniden aç" || exit 1
sleep 2; shot 22n-welcome-tr
tap_text "Ekonomi" || exit 1   # a new setup starts with no category picked
sleep 1
tap_text "Sonraki" || exit 1
sleep 2
tap_text "Sonraki" || exit 1
sleep 2; shot 22o-balanced-tr
tap_text "Kompakt" || exit 1
sleep 1; shot 22p-compact-tr
# The reading step is not always the last one (theme and voice follow): move on until the last button shows.
for attempt in 1 2 3; do
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb exec-out cat /sdcard/ui.xml | grep -q 'Okumaya başla' && break
  tap_text "Sonraki" || break
  sleep 2
done
tap_text "Okumaya başla" || exit 1
sleep 3; capture_screen 22q-notification-permission
tap_text "Allow|İzin ver" || exit 1
sleep 10; shot 22r-tour-menu
tap_text "Sonraki" || exit 1
sleep 2; shot 22s-tour-country
tap_text "Sonraki" || exit 1
sleep 3; shot 22t-tour-save
tap_text "Kaydet"
sleep 2; shot 22u-tour-like
tap_text "Haberi beğen"
sleep 2; shot 22v-tour-saved
adb shell am force-stop "$PKG"
adb shell settings put system font_scale 1.0
adb shell cmd locale set-app-locales "$PKG" --user 0 --locales "''"
adb shell cmd uimode night no
sleep 2
# Exercise the actual non-debuggable GitHub APK over the debug install too.
timeout 10 adb shell run-as "$PKG" rm -f no_backup/emulator-tests no_backup/smoke-gate || exit 1
trap - EXIT
if [ -f Kesit_x86_64.apk ]; then
  adb shell am force-stop "$PKG"
  timeout 120 adb install -r Kesit_x86_64.apk || exit 1
  timeout 90 adb shell am start -W -n "$PKG/.MainActivity" || exit 1
  sleep 12
  shot 23-optimized
  timeout 10 adb shell pidof "$PKG" || exit 1
fi
STATUS=0
# An emulator that dropped out tested nothing: no release.
require_device
timeout 30 adb logcat -d > shots/logcat.txt || exit 1
test -s shots/logcat.txt || exit 1
grep "PulseTest" shots/logcat.txt || true
kill "$crash_log_pid" 2>/dev/null || true
if grep -Fq "ANR in $PKG" shots/logcat.txt; then
  echo "Kesit stopped responding" >&2
  STATUS=1
fi
if grep -q "FATAL EXCEPTION" shots/logcat.txt /tmp/kesit-emulator-crashes.txt; then
  grep -A 30 "FATAL EXCEPTION" shots/logcat.txt /tmp/kesit-emulator-crashes.txt
  STATUS=1
fi
# Shut the emulator down here: the runner's own shutdown sometimes hangs.
adb emu kill || true
exit $STATUS
