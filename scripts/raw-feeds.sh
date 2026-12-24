#!/bin/bash
# Saves each Türkiye outlet feed exactly as its server sends it, with the status and type, to replay/raw.
mkdir -p replay/raw
awk '/Region.TURKIYE to listOf\(/{f=1;next} f&&/^    \),/{exit} f' app/src/main/java/com/ege/newswidget/Publishers.kt |
  sed -n 's/.*Publisher("\([^"]*\)", "\([^"]*\)").*/\1\t\2/p' | grep -v news.google.com |
  while IFS=$'\t' read -r name url; do
    file=$(echo "$name" | tr ' ' '_' | iconv -f utf8 -t ascii//TRANSLIT | tr -cd 'A-Za-z0-9_')
    meta=$(curl -sL -m 25 -A "Mozilla/5.0 (Linux; Android) Gozet" -o "replay/raw/$file.xml" -D "replay/raw/$file.headers" \
      -w '%{http_code}\t%{size_download}\t%{content_type}\t%{url_effective}' "$url")
    printf '%s\t%s\t%s\n' "$name" "$url" "$meta" | tee -a replay/raw/index.tsv
  done
date -u +%Y-%m-%dT%H:%MZ > replay/raw/fetched-at
