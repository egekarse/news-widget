#!/bin/bash
# What a rule change on this branch would have changed over the stored days, next to main's rules.
set -euo pipefail
cd "$(dirname "$0")/../.."
here=$PWD; tmp=$(mktemp -d)
git fetch -q origin main haber-takibi
git worktree add -q --detach "$tmp/ana" origin/main
git worktree add -q --detach "$tmp/veri" origin/haber-takibi
bash tools/izleme/derle.sh
# The same watch over both rules; when the branch's watch needs something main's app doesn't have yet, main keeps its own.
cp -r "$tmp/ana/tools/izleme" "$tmp/eski"
rm -rf "$tmp/ana/tools/izleme" && cp -r tools/izleme "$tmp/ana/tools/"
bash "$tmp/ana/tools/izleme/derle.sh" || { rm -rf "$tmp/ana/tools/izleme" && cp -r "$tmp/eski" "$tmp/ana/tools/izleme" && bash "$tmp/ana/tools/izleme/derle.sh"; }
oynat() { java -Duser.timezone=Europe/Istanbul -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$(ls -d "$1"/izleme-sinif/* | paste -sd:)" com.ege.newswidget.IzlemeKt oynat "$tmp/veri" > "$2"; }
oynat "$tmp/ana" "$tmp/ana.txt" & oynat "$here" "$tmp/dal.txt"; wait $!
echo "===== BU DALIN GÖNDERDİKLERİ"; cat "$tmp/dal.txt"
echo "===== FARK (- ana dal, + bu dal)"; cmp -s "$tmp/ana.txt" "$tmp/dal.txt" && echo "fark yok" || { diff -U0 "$tmp/ana.txt" "$tmp/dal.txt" || true; } | grep '^[-+][0-9]'
# The chosen categories: what a phone with these would have sent on the last stored day, and what one check downloads.
gun=$(ls "$tmp"/veri/kayit/*.konu.tsv 2>/dev/null | tail -1 | xargs -r basename | cut -c1-10)
izle() { java -Duser.timezone=Europe/Istanbul -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$(ls -d izleme-sinif/* | paste -sd:)" com.ege.newswidget.IzlemeKt "$@"; }
if [ -n "$gun" ]; then
  echo "===== KONU SEÇENLER ($gun)"
  for secim in "SPORTS" "s:gaming" "SPORTS,s:gaming" "WORLD,s:economy,BUSINESS,TECHNOLOGY,SCIENCE,HEALTH,SPORTS,ENTERTAINMENT"; do izle telefon "$tmp/veri" "$gun" "$secim" > "$tmp/$secim.txt" & done; izle boyut "$tmp/veri" > "$tmp/boyut.txt" || true; wait
  cat "$tmp"/s:*.txt "$tmp"/SPORTS*.txt "$tmp"/WORLD*.txt; grep -E "15 dakika|Google" "$tmp/boyut.txt"
fi
