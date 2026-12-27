#!/bin/bash
# One round: fetch the data branch, read the feeds, write back. Works anywhere with java, git and izleme-sinif/.
set -euo pipefail
cd "$(dirname "$0")/../.."
branch=haber-takibi
data=$(mktemp -d)
url=$(git remote get-url origin)
auth=(); [ -n "${GITHUB_TOKEN:-}" ] && auth=(-c "http.https://github.com/.extraheader=AUTHORIZATION: basic $(printf 'x-access-token:%s' "$GITHUB_TOKEN" | base64 -w0)")
git "${auth[@]}" clone -q --depth 1 -b $branch "$url" "$data" 2>/dev/null || git init -q -b $branch "$data"
java=${JAVA_HOME_17_X64:+$JAVA_HOME_17_X64/bin/}java
"$java" -Duser.timezone=Europe/Istanbul -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Xshare:auto -XX:TieredStopAtLevel=1 \
  -cp "$(ls -d izleme-sinif/* | paste -sd:)" com.ege.newswidget.IzlemeKt topla "$data"
# The branch always holds one commit, so half-hourly saves don't pile up in the repository.
cd "$data"
git checkout -q --orphan yeni 2>/dev/null || true
git add -A
git -c user.name="Gozet CI" -c user.email="ci@users.noreply.github.com" commit -qm "Haber takibi $(TZ=Europe/Istanbul date '+%d.%m %H:%M')"
git "${auth[@]}" push -qf "$url" HEAD:refs/heads/$branch
