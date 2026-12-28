#!/bin/bash
# Rounds at :07 and :37 (once an hour from 01:00 to 06:00) for SURE minutes, then the next run is started and this one ends.
# SURE=0 is a single round. Three failed rounds in a row end the chain in red; the schedule starts a new one later.
set -uo pipefail
cd "$(dirname "$0")/../.."
export GH_TOKEN=${GITHUB_TOKEN:-}
end=$(( $(date +%s) + ${SURE:-0} * 60 )); failed=0
# A private repository's minutes are limited, so there it never stays open (docs/HABER-IZLEME.md, Maliyet).
open() { [ "$(gh api "repos/$GITHUB_REPOSITORY" --jq .private)" = false ]; }
if [ "${SURE:-0}" = 0 ]; then exec bash tools/izleme/calistir.sh; fi
if ! open; then echo "::warning::Depo herkese açık değil ya da okunamadı: tek toplama"; exec bash tools/izleme/calistir.sh; fi
while :; do
  if timeout 600 bash tools/izleme/calistir.sh; then failed=0; else
    failed=$((failed + 1)); echo "::warning::Toplama başarısız ($failed. kez)"
    if [ $failed -ge 3 ]; then echo "::error::Üç toplama art arda başarısız, zincir durdu"; exit 1; fi
  fi
  now=$(date +%s)
  if [ $failed -gt 0 ]; then next=$((now + 300)); else
    next=$(( (now - 420) / 1800 * 1800 + 1800 + 420 ))
    case "$(TZ=Europe/Istanbul date -d "@$next" +%H:%M)" in 0[1-5]:37) next=$((next + 1800)) ;; esac
  fi
  [ $next -lt $end ] || break
  echo "Sıradaki toplama $(TZ=Europe/Istanbul date -d "@$next" +%H:%M)"
  sleep $((next - now))
done
# The next run waits for this one to end (concurrency group) and collects at once. Off main it is a single round, for trying this out.
sure=330; [ "$GITHUB_REF_NAME" = main ] || sure=0
open || { echo "::warning::Depo artık açık değil, zincir sürmüyor"; exit 0; }
for i in 1 2 3 4 5; do
  gh api -X POST "repos/$GITHUB_REPOSITORY/actions/workflows/haber-izleme.yml/dispatches" -f ref="$GITHUB_REF_NAME" -F "inputs[devam]=true" -f "inputs[sure]=$sure" \
    && { echo "Sıradaki tur başlatıldı"; exit 0; }
  sleep $((i * 20))
done
echo "::error::Sıradaki tur başlatılamadı; zamanlama yeniden başlatır"; exit 1
