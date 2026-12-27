#!/bin/bash
# One round: get the data branch, read the feeds, write the report, put the branch back. Needs java 17, git and izleme-sinif/.
set -euo pipefail
cd "$(dirname "$0")/../.."
branch=haber-takibi
data=$(mktemp -d)
url=$(git remote get-url origin)
auth=(); [ -n "${GITHUB_TOKEN:-}" ] && auth=(-c "http.https://github.com/.extraheader=AUTHORIZATION: basic $(printf 'x-access-token:%s' "$GITHUB_TOKEN" | base64 -w0)")
# A missing branch starts a new store; any other failure stops here, so a bad connection can't wipe the stored days.
if git "${auth[@]}" ls-remote "$url" "refs/heads/$branch" | grep -q .; then git "${auth[@]}" clone -q --depth 1 -b $branch "$url" "$data"; else git init -q -b $branch "$data"; fi
export KURAL_SURUMU=$(git rev-parse --short HEAD) KURAL_UYARISI=""
[ "$(bash tools/izleme/esas.sh)" = "$(cat tools/izleme/esas.sha256)" ] || KURAL_UYARISI="Uygulamanın bildirim gönderen kodu değişti; Telefon.kt gözden geçirilene kadar bu rapor uygulamadan sapabilir."
[ "${ESKI:-}" != 1 ] || KURAL_UYARISI="Güncel kod derlenemedi, rapor bir önceki kurallarla yazıldı."
java=${JAVA_HOME_17_X64:+$JAVA_HOME_17_X64/bin/}java
"$java" -Duser.timezone=Europe/Istanbul -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -XX:TieredStopAtLevel=1 \
  -cp "$(ls -d izleme-sinif/* | paste -sd:)" com.ege.newswidget.IzlemeKt topla "$data"
# Reports are kept for 60 days. The branch always holds one commit, so half-hourly saves don't pile up in the repository.
ls "$data"/rapor/*.md 2>/dev/null | sort | head -n -60 | xargs -r rm
cd "$data"
git checkout -q --orphan yeni
git add -A
git -c user.name="Gozet CI" -c user.email="ci@users.noreply.github.com" commit -qm "Haber takibi $(TZ=Europe/Istanbul date '+%d.%m %H:%M')"
git "${auth[@]}" push -qf "$url" HEAD:refs/heads/$branch
