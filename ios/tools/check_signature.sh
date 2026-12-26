#!/usr/bin/env bash
# check_signature.sh <ipa>: every part of the app carries Apple's distribution signature of the same team. Names are not printed, the log is public.
set -euo pipefail
d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
unzip -q "$1" -d "$d"
app="$d/Payload/Gozet.app"; bad=0
team() { codesign -dvv "$1" 2>&1 | sed -n 's/^TeamIdentifier=//p'; }
want=$(team "$app")
for part in "$app" "$app"/PlugIns/*.appex "$app"/Frameworks/*.framework; do
  if codesign -dvv "$part" 2>&1 | grep -qE "^Authority=(Apple|iPhone) Distribution" && [ "$(team "$part")" = "$want" ] && codesign --verify --strict "$part"; then
    echo "ok   $(basename "$part")"
  else
    echo "BAD  $(basename "$part")"; codesign -dvv "$part" 2>&1 | grep -E "^(Signature|Authority)" | sed -E 's/(Distribution|Development):.*/\1/' || true; bad=1
  fi
done
exit $bad
