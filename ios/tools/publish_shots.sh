#!/usr/bin/env bash
# CI only: puts /tmp/shots, scaled down, on the orphan branch $BRANCH.
set -euo pipefail
ls /tmp/shots/*.png >/dev/null 2>&1 || exit 0
rm -rf /tmp/publish && cp -R /tmp/shots /tmp/publish && cd /tmp/publish
[ -n "${STORE:-}" ] || [[ " ${PICK_SETS:-} " == *" magaza "* ]] || sips --resampleWidth 603 ./*.png >/dev/null
echo "$GITHUB_SHA $(sw_vers -productVersion)" > commit.txt
git init -q -b "$BRANCH"
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add -A && git commit -qm "Screenshots of ${GITHUB_SHA::7}"
git push -qf "https://x-access-token:$TOKEN@github.com/$GITHUB_REPOSITORY" "$BRANCH"
