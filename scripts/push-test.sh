#!/bin/bash
# Hands the app the messages the server would send, the way Google Play services does, and checks what shows.
# Nothing is sent through Firebase: root on the emulator delivers the broadcast itself.
set -x
PKG=com.ege.newswidget
mkdir -p shots
adb root; sleep 5; adb wait-for-device
timeout 120 adb install -r gozet.apk || exit 1
sleep 20
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell run-as $PKG mkdir -p no_backup
adb shell run-as $PKG touch no_backup/emulator-tests no_backup/smoke-gate
# Offline, so the app's own checks don't find the day's real stories first; they share the limits.
adb shell svc wifi disable; adb shell svc data disable; sleep 3
adb logcat -c
timeout 60 adb shell am start -W -n $PKG/.MainActivity --ez skip_welcome true
sleep 40
adb logcat -d | grep -iE "ServerPush|FirebaseMessaging|FATAL" | tail -20

push() { # id, line, then "title|source" rows
  python3 - "$@" > /tmp/push.sh <<'PY'
import os, sys, time, shlex
i, line, *rows = sys.argv[1:]
now = int(time.time())
a = "\n".join(f"{t}\thttps://www.example.com/{i}/{n}\t{s}\t{now - 90}" for n, (t, s) in enumerate(r.rsplit("|", 1) for r in rows))
data = {"v": "1", "id": i, "r": "TURKIYE", "c": "general", "t": str(now * 1000), "n": "6", "f": "0", "l": line, "a": a}
if os.environ.get("KIND"): data |= {"k": os.environ["KIND"], "h": "6", "s": os.environ.get("SUBJECT", "")}
print("am broadcast -n com.ege.newswidget/com.google.firebase.iid.FirebaseInstanceIdReceiver -a com.google.android.c2dm.intent.RECEIVE "
      "--include-stopped-packages --es google.message_id m-" + i + str(now) + " --es from /topics/test " + " ".join(f"--es {k} {shlex.quote(v)}" for k, v in data.items()))
PY
  adb push /tmp/push.sh /data/local/tmp/push.sh >/dev/null && adb shell sh /data/local/tmp/push.sh
}
shown() { adb shell dumpsys notification --noredact | grep -c "android.text=.*$1"; }
expect() { # words, how many, what for
  local n; n=$(shown "$1"); echo "CHECK $3: $n (expected $2)"; [ "$n" = "$2" ] || {
    adb shell dumpsys notification --noredact | grep "android.text=" | sort | uniq -c
    P=$(adb shell pidof $PKG | tr -d '\r'); echo "process: $P"; adb logcat -d --pid "${P:-1}" | tail -60
    adb logcat -d | grep -E "newswidget|AndroidRuntime|GCM|FCM|Firebase" | tail -60; exit 1; }
}

# The app is not running, as on a phone in a pocket.
adb shell input keyevent 3; sleep 2; adb shell 'kill -9 $(pidof com.ege.newswidget)'; sleep 2; adb shell pidof $PKG && echo "still running"
# Öne çıkan first, between nine in the morning and ten in the evening as the app allows; before a breaking alert, which would hold it back for half an hour.
H=$(adb shell date +%H | tr -d '\r'); if [ "$((10#$H))" -ge 9 ] && [ "$((10#$H))" -lt 22 ]; then
  # A chosen topic's story (Spor is among the topics a new install has), and one of a topic that isn't chosen.
  KIND=c SUBJECT=s:gaming push c0 "Deneme Stüdyosu yeni oyununu duyurdu" "Deneme Stüdyosu yeni oyununu duyurdu|Kaynak Bir" "Stüdyonun yeni oyunu duyuruldu|Kaynak İki" "Yeni oyun duyuruldu|Kaynak Üç"
  KIND=c SUBJECT=SPORTS push c1 "Deneme Spor kupayı uzatmada kazandı" "Deneme Spor kupayı uzatmada kazandı|Kaynak Bir" "Kupa uzatmada Deneme Spor'un|Kaynak İki" "Deneme Spor kupanın sahibi oldu|Kaynak Üç"
  for i in $(seq 1 40); do [ "$(shown "kupayı uzatmada")" = 1 ] && break; sleep 0.5; done
  expect "kupayı uzatmada" 1 "a chosen topic's story shows"
  expect "yeni oyununu" 0 "a topic that isn't chosen does not"
  KIND=h push h1 "Deneme Müzesi yeni salonunu ziyarete açtı" "Deneme Müzesi yeni salonunu ziyarete açtı|Kaynak Bir" "Müzenin yeni salonu ziyarete açıldı|Kaynak İki" "Deneme Müzesi'nde yeni salon açıldı|Kaynak Üç"
  for i in $(seq 1 40); do [ "$(shown "yeni salonunu")" = 1 ] && break; sleep 0.5; done
  expect "yeni salonunu" 1 "a server's Öne çıkan shows"
  adb shell cmd statusbar expand-notifications; sleep 2; adb exec-out screencap -p > shots/highlight.png; adb shell cmd statusbar collapse
  KIND=h push h2 "Köprü yolunda bisiklet şeridi tamamlandı" "Köprü yolunda bisiklet şeridi tamamlandı|Kaynak Bir" "Bisiklet şeridi köprü yolunda bitti|Kaynak İki" "Köprü yolu bisiklet şeridine kavuştu|Kaynak Üç"
  sleep 6; expect "bisiklet şeridi" 0 "a second one within two hours does not"
else echo "CHECK Öne çıkan not tried at $H"; fi
S=$(date +%s%N)
push s1 "Deneme Bakanlığı kuzey hattındaki tüm uçuşları durdurdu" "Deneme Bakanlığı kuzey hattındaki tüm uçuşları durdurdu|Kaynak Bir" "Kuzey hattında uçuşlar durduruldu|Kaynak İki" "SON DAKİKA | Bakanlık kuzey hattı uçuşlarını durdurdu|Kaynak Üç"
for i in $(seq 1 40); do [ "$(shown "kuzey hattındaki")" = 1 ] && break; sleep 0.5; done
echo "Shown after $(( ($(date +%s%N) - S) / 1000000 )) ms"
expect "kuzey hattındaki" 1 "a server alert shows"
adb shell cmd statusbar expand-notifications; sleep 2; adb exec-out screencap -p > shots/push.png; adb shell cmd statusbar collapse
# The same story again, worded differently, as the phone's own check might find it.
push s2 "Kuzey hattındaki uçuşlar Deneme Bakanlığı kararıyla durduruldu" "Kuzey hattındaki uçuşlar Deneme Bakanlığı kararıyla durduruldu|Kaynak Dört" "Bakanlık kuzey hattında uçuşları durdurdu|Kaynak Beş" "Tüm kuzey hattı uçuşları durduruldu|Kaynak Bir"
sleep 6; expect "kararıyla durduruldu" 0 "the same story does not show twice"
push s3 "Güney limanında gemi seferleri fırtına nedeniyle iptal edildi" "Güney limanında gemi seferleri fırtına nedeniyle iptal edildi|Kaynak Bir" "Fırtına: güney limanı gemi seferleri iptal|Kaynak İki" "Gemi seferleri güney limanında iptal|Kaynak Üç"
sleep 6; expect "Güney limanında" 1 "another story still shows"
adb logcat -d | grep "FATAL EXCEPTION" -A8 && exit 1
echo "CHECK all passed"
