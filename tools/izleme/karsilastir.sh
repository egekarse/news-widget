#!/bin/bash
# What a rule change on this branch would have changed over the stored days, next to main's rules.
set -euo pipefail
cd "$(dirname "$0")/../.."
here=$PWD; tmp=$(mktemp -d)
git fetch -q origin main haber-takibi
git worktree add -q --detach "$tmp/ana" origin/main
git worktree add -q --detach "$tmp/veri" origin/haber-takibi
rm -rf "$tmp/ana/tools/izleme" && cp -r tools/izleme "$tmp/ana/tools/"
bash tools/izleme/derle.sh; bash "$tmp/ana/tools/izleme/derle.sh"
oynat() { java -Duser.timezone=Europe/Istanbul -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$(ls -d "$1"/izleme-sinif/* | paste -sd:)" com.ege.newswidget.IzlemeKt oynat "$tmp/veri" > "$2"; }
oynat "$tmp/ana" "$tmp/ana.txt" & oynat "$here" "$tmp/dal.txt"; wait $!
echo "===== BU DALIN GÖNDERDİKLERİ"; cat "$tmp/dal.txt"
echo "===== FARK (- ana dal, + bu dal)"; cmp -s "$tmp/ana.txt" "$tmp/dal.txt" && echo "fark yok" || { diff -U0 "$tmp/ana.txt" "$tmp/dal.txt" || true; } | grep '^[-+][0-9]'
