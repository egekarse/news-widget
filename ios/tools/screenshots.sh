#!/usr/bin/env bash
# Runs the debug app in the simulator and saves screenshots to /tmp/shots.
set -uo pipefail
OUT=/tmp/shots
mkdir -p "$OUT"
APP=/tmp/dd/Build/Products/Debug-iphonesimulator/Gozet.app
ID=com.aegeanworks.gozet
xcrun simctl boot "$SIM" 2>/dev/null
xcrun simctl bootstatus "$SIM" -b >/dev/null
xcrun simctl status_bar "$SIM" override --time 09:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3
xcrun simctl install "$SIM" "$APP" || exit 1
snap() { xcrun simctl io "$SIM" screenshot "$OUT/$1.png" >/dev/null 2>&1; }
# A busy machine can still show the empty launch screen (a very small file): look again every 5 seconds, and say how long it took.
shot() {
  sleep "${2:-3}"; snap "$1"
  local n=0
  # The settings pages are nearly empty themselves.
  while [ $n -lt 5 ] && [[ $1 != *-ayar-* ]] && [ "$(stat -f %z "$OUT/$1.png" 2>/dev/null || echo 0)" -lt 130000 ]; do n=$((n+1)); sleep 5; snap "$1"; done
  echo "$1$([ $n -gt 0 ] && echo " BLANK, $n more looks")"
}
TR=(-AppleLanguages "(tr)" -AppleLocale tr_TR)
launch() { xcrun simctl terminate "$SIM" $ID 2>/dev/null; xcrun simctl launch "$SIM" $ID "$@" >/dev/null || echo "LAUNCH FAILED: $*"; }

# The screens of the shared design with the drawings' invented stories, light and dark: ortak-<screen>-<acik|koyu>.
ortak() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}"; shot "ortak-akis-$1" 9
  launch "${TR[@]}" "${D[@]}" -scroll; shot "ortak-kaymis-$1" 11
  launch "${TR[@]}" "${D[@]}" -menu; shot "ortak-satirmenu-$1" 9
  launch "${TR[@]}" "${D[@]}" -outlets; shot "ortak-kaynaklar-$1" 9
  launch "${TR[@]}" "${D[@]}" -topic FORYOU; shot "ortak-banaozel-$1" 9
  launch "${TR[@]}" "${D[@]}" -sidemenu; shot "ortak-menu-$1" 9
  launch "${TR[@]}" "${D[@]}" -sidemenu -menuend; shot "ortak-menuson-$1" 9
  launch "${TR[@]}" "${D[@]}" -topic LATEST; shot "ortak-son-$1" 9
  launch "${TR[@]}" "${D[@]}" -topic FORYOU -impersonal; shot "ortak-banaozelbos-$1" 9
  launch "${TR[@]}" "${D[@]}" -reader; shot "ortak-haber-$1" 9
  launch "${TR[@]}" "${D[@]}" -reader -aa; shot "ortak-aa-$1" 11
  launch "${TR[@]}" "${D[@]}" -reader -more; shot "ortak-diger-$1" 11
  launch "${TR[@]}" "${D[@]}" -search "hafta sonu"; shot "ortak-ara-$1" 8
  launch "${TR[@]}" "${D[@]}" -tab-saved; shot "ortak-kayitlar-$1" 7
  launch "${TR[@]}" "${D[@]}" -settings; shot "ortak-ayarlar-$1" 6
  launch "${TR[@]}" "${D[@]}" -notices; shot "ortak-bildirimler-$1" 7
  launch "${TR[@]}" "${D[@]}" -hard -topic s:aviation; shot "ortak-sinama-$1" 9
  launch "${TR[@]}" "${D[@]}" -follow; shot "ortak-takip-$1" 7
  for p in kaynaklar:-sources bildirimler:-notifications kategoriler:-categories kelimeler:-words tema:-theme yazi:-textsize hakkinda:-about; do
    launch "${TR[@]}" "${D[@]}" -followed "${p#*:}"; shot "ortak-ayar-${p%%:*}-$1" 5
  done
  xcrun simctl ui "$SIM" appearance light
}

# [hesap]: the ways to sign in, a new account's page, the open account, the hidden address and the row in Settings.
hesap() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}" -settings; shot "hesap-ayarlar-$1" 7
  launch "${TR[@]}" "${D[@]}" -accountpage; shot "hesap-giris-$1" 7
  launch "${TR[@]}" "${D[@]}" -accountpage -step create; shot "hesap-olustur-$1" 7
  launch "${TR[@]}" "${D[@]}" -accountpage -step apple; shot "hesap-apple-$1" 7
  launch "${TR[@]}" "${D[@]}" -accountpage -step waiting; shot "hesap-bekliyor-$1" 7
  launch "${TR[@]}" "${D[@]}" -accountpage -step finish; shot "hesap-tamamla-$1" 7
  launch "${TR[@]}" "${D[@]}" -accountpage -relay; shot "hesap-gizli-$1" 7
  xcrun simctl ui "$SIM" appearance light
}

# [ozet]: the summary closed, open, its first question and its settings.
ozet() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}" -reader; shot "ozet-kapali-$1" 12
  launch "${TR[@]}" "${D[@]}" -reader -summary; shot "ozet-acik-$1" 20
  launch "${TR[@]}" "${D[@]}" -reader -summarypick; shot "ozet-dil-$1" 13
  launch "${TR[@]}" "${D[@]}" -openin; shot "ozet-ayar-$1" 6
  xcrun simctl ui "$SIM" appearance light
}

# [set:bildirim]: the notification settings.
bildirim() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}" -notifications; shot "bildirim-ayar-$1" 7
  launch "${TR[@]}" "${D[@]}" -frequency; shot "bildirim-siklik-$1" 7
  launch "${TR[@]}" "${D[@]}" -digesttimes; shot "bildirim-saat-$1" 7
  xcrun simctl ui "$SIM" appearance light
}

# [set:halit]: what the first iPhone tester asked for (build 18).
halit() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}" -setup; shot "halit-ilk1-$1" 7
  launch "${TR[@]}" "${D[@]}" -setup -step 2; shot "halit-ilk2-$1" 7
  launch "${TR[@]}" "${D[@]}" -settings; shot "halit-ayarlar-$1" 6
  launch "${TR[@]}" "${D[@]}" -language; shot "halit-ayar-dil-$1" 5
  launch "${TR[@]}" "${D[@]}" -sources -mine; shot "halit-ayar-kaynaklar-$1" 6
  launch "${TR[@]}" "${D[@]}" -mine; shot "halit-kaynaklarim-$1" 8
  launch "${TR[@]}" "${D[@]}" -mine -sidemenu; shot "halit-menu-$1" 8
  launch "${TR[@]}" "${D[@]}" -tab-saved; shot "halit-kayitlar-$1" 7
  launch "${TR[@]}" "${D[@]}" -outletpage; shot "halit-kaynak-$1" 7
  launch "${TR[@]}" "${D[@]}" -search "hafta sonu"; shot "halit-ara-$1" 7
  launch "${TR[@]}" "${D[@]}" -search -filters -week -advanced; shot "halit-gelismis-$1" 6
  launch "${TR[@]}" "${D[@]}" -search -filters -advanced; shot "halit-gelismis-tarih-$1" 6
  launch "${TR[@]}" "${D[@]}" -search -filters -chooseoutlets; shot "halit-secim-$1" 6
  xcrun simctl ui "$SIM" appearance light
}

# [set:ikinci]: Ege's notes of Dec 27: the short Ayarlar and its pages, the moved list, sections with the story pages' own pictures.
ikinci() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}" -settings; shot "ikinci-ayarlar-$1" 7
  launch "${TR[@]}" "${D[@]}" -followed -feedwords; shot "ikinci-ayar-kategoriler-$1" 5
  launch "${TR[@]}" "${D[@]}" -sources; shot "ikinci-ayar-kaynaklar-$1" 5
  # The outlets' real logos stand in these.
  launch "${TR[@]}" -demo -sources -mine -opensheet mine; shot "ikinci-kaynaklarim-$1" 9
  launch "${TR[@]}" -demo -sources -opensheet turkiye; shot "ikinci-kaynak-turkiye-$1" 12
  launch "${TR[@]}" -demo -sources -opensheet sectors; shot "ikinci-kaynak-sektor-$1" 6
  launch "${TR[@]}" -demo -sources -opensheet language; shot "ikinci-kaynak-dil-$1" 5
  launch "${TR[@]}" "${D[@]}" -reader -summary; shot "ikinci-ozet-$1" 20
  launch "${TR[@]}" "${D[@]}" -theme; shot "ikinci-ayar-gorunum-$1" 5
  launch "${TR[@]}" "${D[@]}" -openin; shot "ikinci-ayar-gorunum2-$1" 5
  launch "${TR[@]}" "${D[@]}" -general; shot "ikinci-ayar-genel-$1" 5
  launch "${TR[@]}" "${D[@]}"; shot "ikinci-akis-$1" 9
  launch "${TR[@]}" "${D[@]}" -scroll; shot "ikinci-kaymis-$1" 11
  launch "${TR[@]}" "${D[@]}" -find tema; shot "ikinci-arama-$1" 7
  if [ "$1" = acik ]; then
    # Today's stories: the subjects stay on themselves and the rows find their pictures.
    launch "${TR[@]}" "${D[@]}" -topic s:aviation -scroll; shot "ikinci-kaymis-uzun" 11
    xcrun simctl ui "$SIM" content_size accessibility-extra-large
    launch "${TR[@]}" "${D[@]}" -topic s:aviation -scroll; shot "ikinci-kaymis-buyukyazi" 11
    launch "${TR[@]}" -demo -sources; shot "ikinci-kaynak-buyukyazi" 6
    launch "${TR[@]}" -demo -sources -mine -opensheet mine; shot "ikinci-kaynaklarim-buyukyazi" 7
    xcrun simctl ui "$SIM" content_size large
    for p in oyun:s:gaming havacilik:s:aviation girisim:s:startups; do
      launch "${TR[@]}" -demo -topic "${p#*:}"; shot "ikinci-${p%%:*}" 25
      launch "${TR[@]}" -demo -topic "${p#*:}" -scroll; shot "ikinci-${p%%:*}2" 28
    done
  fi
  xcrun simctl ui "$SIM" appearance light
}

# [set:ucuncu]: Ege's notes of Dec 27, evening: the logo on its way, Hesabım, the voices, advanced search.
ucuncu() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  for y in 0 15 28 34 60; do launch "${TR[@]}" "${D[@]}" -scrolly $y; shot "ucuncu-logo$y-$1" 10; done
  launch "${TR[@]}" "${D[@]}" -topic s:aviation -scrolly 30; shot "ucuncu-logouzun-$1" 10
  launch "${TR[@]}" "${D[@]}" -accountpage -relay; shot "ucuncu-hesap-$1" 7
  launch "${TR[@]}" "${D[@]}" -voices; shot "ucuncu-ses-$1" 7
  launch "${TR[@]}" "${D[@]}" -search -filters -week -advanced; shot "ucuncu-gelismis-$1" 6
  launch "${TR[@]}" "${D[@]}" -reader -listen -player; shot "ucuncu-oynatici-$1" 16
  xcrun simctl ui "$SIM" appearance light
}

# [set:kurulum]: the first steps' categories, none chosen and one chosen, large text, English.
kurulum() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}" -setup; shot "kurulum-bos-$1" 7
  launch "${TR[@]}" "${D[@]}" -setup -topic s:gaming; shot "kurulum-secili-$1" 7
  if [ "$1" = acik ]; then
    launch -AppleLanguages "(en)" -AppleLocale en_GB "${D[@]}" -setup; shot kurulum-en 7
    xcrun simctl ui "$SIM" content_size accessibility-large
    launch "${TR[@]}" "${D[@]}" -setup; shot kurulum-buyuk 7
    xcrun simctl ui "$SIM" content_size large
  fi
  xcrun simctl ui "$SIM" appearance light
}

# [set:baslik]: the section's name as the title, on its way and in the strip; long names, large text, English, black, Reduce Motion.
baslik() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  for y in 0 20 30 40 60; do launch "${TR[@]}" "${D[@]}" -scrolly $y; shot "baslik-$y-$1" 10; done
  if [ "$1" = acik ]; then
    launch "${TR[@]}" "${D[@]}" -topic s:aviation; shot baslik-uzun-0 9
    launch "${TR[@]}" "${D[@]}" -topic s:aviation -scrolly 60; shot baslik-uzun-60 10
    launch "${TR[@]}" "${D[@]}" -topic FORYOU; shot baslik-banaozel-0 9
    launch "${TR[@]}" "${D[@]}" -nopictures; shot baslik-gorselsiz-0 9
    launch -AppleLanguages "(en)" -AppleLocale en_GB "${D[@]}" -topic s:aviation; shot baslik-en-0 9
    launch -AppleLanguages "(en)" -AppleLocale en_GB "${D[@]}" -topic s:aviation -scrolly 60; shot baslik-en-60 10
    xcrun simctl ui "$SIM" content_size extra-extra-extra-large
    for y in 0 34 80; do launch "${TR[@]}" "${D[@]}" -scrolly $y; shot "baslik-buyuk-$y" 10; done
    launch "${TR[@]}" "${D[@]}" -topic s:aviation; shot baslik-buyuk-uzun-0 9
    launch "${TR[@]}" "${D[@]}" -topic s:aviation -scrolly 80; shot baslik-buyuk-uzun-80 10
    xcrun simctl ui "$SIM" content_size accessibility-extra-large
    launch "${TR[@]}" "${D[@]}" -topic s:aviation; shot baslik-enbuyuk-0 9
    xcrun simctl ui "$SIM" content_size large
    xcrun simctl spawn "$SIM" defaults write com.apple.Accessibility ReduceMotionEnabled -bool true
    for y in 34 42; do launch "${TR[@]}" "${D[@]}" -scrolly $y; shot "baslik-hareketsiz-$y" 10; done
    xcrun simctl spawn "$SIM" defaults write com.apple.Accessibility ReduceMotionEnabled -bool false
  else
    launch "${TR[@]}" "${D[@]}" -black -scrolly 60; shot baslik-siyah-60 10
  fi
  xcrun simctl ui "$SIM" appearance light
}

# [set:ses]: the voices, the player over a story and on its own.
ses() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}" -voices; shot "ses-ayar-$1" 7
  launch "${TR[@]}" "${D[@]}" -reader -listen; shot "ses-cubuk-$1" 14
  launch "${TR[@]}" "${D[@]}" -reader -listen -player; shot "ses-oynatici-$1" 16
  xcrun simctl ui "$SIM" appearance light
}

# [set:yeni]: search in Ayarlar, the lists' looks, feedback, where stories open, the browser, the first steps and the tour.
yeni() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store)
  launch "${TR[@]}" "${D[@]}" -settings; shot "yeni-ayarlar-$1" 7
  launch "${TR[@]}" "${D[@]}" -find bildirim; shot "yeni-arama-$1" 7
  launch "${TR[@]}" "${D[@]}" -theme; shot "yeni-tema-$1" 6
  launch "${TR[@]}" "${D[@]}" -compact; shot "yeni-kompakt-$1" 9
  launch "${TR[@]}" "${D[@]}" -nopictures; shot "yeni-gorselsiz-$1" 9
  launch "${TR[@]}" "${D[@]}" -feedback -draft; shot "yeni-oneri-$1" 6
  launch "${TR[@]}" "${D[@]}" -openin -inapp; shot "yeni-nerede-$1" 6
  launch "${TR[@]}" "${D[@]}" -site; shot "yeni-tarayici-$1" 16
  for n in 1 2 3 4; do launch "${TR[@]}" "${D[@]}" -setup -step $n; shot "yeni-ilk$n-$1" 6; done
  launch "${TR[@]}" "${D[@]}" -tour; shot "yeni-tur-$1" 9
  xcrun simctl ui "$SIM" appearance light
}

# The real widget on the Home Screen: store_widget NAME [launch arguments].
store_widget() {
  local name=$1; shift
  # The real widget: a UI test adds it while the simulator speaks English, then the simulator restarts in Turkish.
  touch /tmp/store-widget
  LOCAL_SIGN=1 bash tools/xcb.sh test-without-building -destination "id=$SIM" -only-testing:GozetUITests/StoreWidgetTests -retry-tests-on-failure -test-iterations 2
  rm -f /tmp/store-widget
  # The test runner's own icon would show on the Home Screen.
  xcrun simctl listapps "$SIM" | grep -o 'com[A-Za-z.]*xctrunner' | sort -u | while read -r r; do xcrun simctl uninstall "$SIM" "$r"; done
  xcrun simctl spawn "$SIM" defaults write -g AppleLanguages -array tr
  xcrun simctl spawn "$SIM" defaults write -g AppleLocale tr_TR
  xcrun simctl shutdown "$SIM"; xcrun simctl boot "$SIM"; xcrun simctl bootstatus "$SIM" -b >/dev/null
  xcrun simctl status_bar "$SIM" override --time 09:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3
  sleep 20
  launch "${TR[@]}" -demo -store "$@"; sleep 15
  xcrun simctl terminate "$SIM" $ID; shot "$name" 20
  xcrun simctl spawn "$SIM" defaults write -g AppleLanguages -array en
  xcrun simctl spawn "$SIM" defaults write -g AppleLocale en_US
  xcrun simctl shutdown "$SIM"; xcrun simctl boot "$SIM"; xcrun simctl bootstatus "$SIM" -b >/dev/null
}

# [set:magaza]: the screens inside the App Store set (tools/store-art/ios), with the stories of Android's store set.
magaza() {
  xcrun simctl ui "$SIM" appearance "$2"
  local D=(-demo -store -turkiye)
  launch "${TR[@]}" "${D[@]}"; shot "magaza-gundem-$1" 14
  launch "${TR[@]}" "${D[@]}" -reader -summary; shot "magaza-ozet-$1" 20
  launch "${TR[@]}" "${D[@]}" -outlets; shot "magaza-kaynaklar-$1" 12
  launch "${TR[@]}" "${D[@]}" -notices; shot "magaza-bildirimler-$1" 8
  launch "${TR[@]}" "${D[@]}" -setup -step 1 -picked; shot "magaza-secimler-$1" 8
  launch "${TR[@]}" "${D[@]}" -reader -story ay -aa; shot "magaza-okuma-$1" 14
  xcrun simctl ui "$SIM" appearance light
}

SETS=${PICK_SETS:-${SETS:-}}
has() { [[ " ${SETS:-ortak main dark extra} " == *" $1 "* ]]; }

if has yeni; then yeni acik light; yeni koyu dark; fi
if has halit; then halit acik light; halit koyu dark; fi
if has ikinci; then ikinci acik light; ikinci koyu dark; fi
if has kurulum; then kurulum acik light; kurulum koyu dark; fi
if has baslik; then baslik acik light; baslik koyu dark; fi
if has ucuncu; then ucuncu acik light; ucuncu koyu dark; fi
if has ses; then ses acik light; ses koyu dark; fi
if has bildirim; then bildirim acik light; bildirim koyu dark; fi
if has hesap; then hesap acik light; hesap koyu dark; fi
if has ozet; then ozet acik light; ozet koyu dark; fi
if has ortak; then
  ortak acik light
  ortak koyu dark
fi
if has main; then
  launch "${TR[@]}"; shot 01-welcome 6
  launch "${TR[@]}" -demo; shot 02-gundem 15
  launch "${TR[@]}" -demo -reader; shot 03-reader 18
  launch "${TR[@]}" -demo -widget; shot 03-widget 15
  launch "${TR[@]}" -demo -settings; shot 03-settings 5
  launch "${TR[@]}" -demo -sources; shot 03-sources 5
  launch "${TR[@]}" -demo -followed -topic FORYOU; shot 03-foryou 15
  launch "${TR[@]}" -demo -tab-saved; shot 03-saved-empty 5
  launch "${TR[@]}" -demo -black; shot 03-black 15
  launch "${TR[@]}" -demo -outlet "Merlin’in Kazanı"; shot 03-merlin 12
  # An outlet that comes through Google News, so the link has to be decoded first.
  launch "${TR[@]}" -demo -outlet T24; shot 03-google-news 15
fi
# One store picture on its own: [store] [set:dinleme].
if has dinleme; then launch "${TR[@]}" -demo -store -phonevoice -reader -listen -player; shot store-8-dinleme 18; fi
if has store; then
  # Invented stories, outlets and drawn pictures only (StoreDemo): no publisher's name, photo or real person in the store.
  launch "${TR[@]}" -demo -store; shot store-1-gundem 18
  launch "${TR[@]}" -demo -store -reader; shot store-3-okuyucu 14
  launch "${TR[@]}" -demo -store -reader -summary; shot store-4-ozet 20
  launch "${TR[@]}" -demo -store -sidemenu; shot store-5-menu 12
  launch "${TR[@]}" -demo -store -topic FORYOU; shot store-6-bana-ozel 12
  launch "${TR[@]}" -demo -store -search "hafta sonu"; shot store-7-arama 12
  launch "${TR[@]}" -demo -store -phonevoice -reader -listen -player; shot store-8-dinleme 18
  launch "${TR[@]}" -demo -store -tab-saved; shot store-9-kayitlar 12
  launch "${TR[@]}" -demo -store -black; shot store-10-siyah-tema 12
  # Spares: App Store Connect takes ten.
  launch "${TR[@]}" -demo -store -sources; shot store-yedek-kaynaklar 8
  launch "${TR[@]}" -demo -store -settings; shot store-yedek-ayarlar 8
  store_widget store-2-widget
fi
if has magazases; then
  # The test leaves Ekin on the phone, so the player shows a natural voice at work. The story takes under a minute to read.
  LOCAL_SIGN=1 bash tools/xcb.sh test-without-building -destination "id=$SIM" -only-testing:GozetUITests/FeatureTests/testANaturalVoiceDownloadsAndReads
  launch "${TR[@]}" -demo -store -turkiye -reader -story ruzgar -phonevoice -listen -player; shot magaza-oynatici-telefon 18
  launch "${TR[@]}" -demo -store -turkiye -reader -story ruzgar -ekin -listen -player
  shot magaza-oynatici-1 12; for n in 2 3 4 5; do shot "magaza-oynatici-$n" 5; done
fi
if has magaza; then
  magaza acik light; magaza koyu dark
  touch /tmp/store-widget-turkiye
  store_widget magaza-widget -turkiye
  rm -f /tmp/store-widget-turkiye
fi
if has dark; then
  xcrun simctl ui "$SIM" appearance dark
  launch "${TR[@]}" -demo; shot 05-dark-gundem 12
  launch "${TR[@]}" -demo -reader; shot 05-dark-reader 15
  xcrun simctl ui "$SIM" appearance light
fi
if has extra; then
  for s in categories notifications textsize about legal; do launch "${TR[@]}" -demo "-$s"; shot "04-$s" 4; done
  for t in FORYOU LATEST WORLD s:economy; do launch "${TR[@]}" -demo -topic "$t"; shot "04-${t//:/-}" 12; done
  xcrun simctl ui "$SIM" content_size accessibility-large
  launch "${TR[@]}" -demo; shot 06-large-text 12
  xcrun simctl ui "$SIM" content_size large
  launch -AppleLanguages "(en)" -AppleLocale en_US -demo; shot 07-english 12
fi
ls ~/Library/Logs/DiagnosticReports 2>/dev/null | grep -i gozet && { cp ~/Library/Logs/DiagnosticReports/*ozet* "$OUT/"; echo "CRASHED"; exit 1; }
exit 0
