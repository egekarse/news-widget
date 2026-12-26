#!/usr/bin/env bash
# After a failed export: Apple's own reason from Xcode's distribution log. The run's log is public, so addresses and tokens are taken out.
d=$(ls -td "${TMPDIR:-/tmp}"/*.xcdistributionlogs 2>/dev/null | head -1)
[ -n "$d" ] || exit 0
ls "$d"
cat "$d"/*.log | grep -aiE "error|fail|denied|status ?code|\"(title|detail|code|resultString|userString)\"|agreement|unauthor" \
  | sed -E 's/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+/<address>/g; s/(Bearer|Authorization)[^,;}]*/\1 <hidden>/g; s/[A-Za-z0-9_-]{60,}/<long>/g; s#/var/folders/[^ "]*#<tmp>#g' \
  | cut -c1-420 | awk '!seen[$0]++' | head -40
