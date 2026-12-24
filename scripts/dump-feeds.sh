#!/bin/bash
# Saves the raw Türkiye feeds that the app downloads, for replaying the digest in unit tests.
PKG=com.ege.newswidget
timeout 120 adb install -r gozet.apk || exit 1
sleep 30
adb shell run-as $PKG mkdir -p no_backup
adb shell run-as $PKG touch no_backup/emulator-tests no_backup/smoke-gate
timeout 60 adb shell am start -W -n $PKG/.MainActivity --ez dump_feeds true
for i in $(seq 1 60); do adb shell run-as $PKG test -f files/replay-done && break; sleep 5; done
mkdir -p replay
stamp=$(date -u +%Y%m%d-%H%M)
adb exec-out run-as $PKG cat files/replay-top.tsv > replay/$stamp-top.tsv
adb exec-out run-as $PKG cat files/replay-outlets.tsv > replay/$stamp-outlets.tsv
wc -l replay/*
adb logcat -d -s PulseTest | tail -5
# run 1018 check 2
