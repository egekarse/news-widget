#!/usr/bin/env bash
# After a failed export: what Apple answered, from Xcode's distribution log. The run's log is public, so addresses and tokens are taken out.
d=$(ls -td "${TMPDIR:-/tmp}"/*.xcdistributionlogs 2>/dev/null | head -1)
[ -n "$d" ] || exit 0
clean() {
  sed -E 's/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+/<address>/g; s/(Bearer|Authorization)[^,;}]*/\1 <hidden>/g; s/[A-Za-z0-9_-]{60,}/<long>/g; s#/var/folders/[^ "]*#<tmp>#g'
}
echo "Apple's answers:"
grep -ahoE "got status code [0-9]+ to a [A-Z]+ request to URL: [^ ]+|status code: [0-9]+ \([a-z ]+\)" "$d"/*.log | clean | cut -c1-330 | awk '!seen[$0]++' | head -40
echo "Refusals:"
grep -ahE -B14 "\"code\" : \"[A-Z_.]+\"" "$d"/IDEDistributionProvisioning.log "$d"/IDEDistributionAppStoreConnect.log 2>/dev/null \
  | grep -aiE "url|status|\"(code|title|detail)\"|method|host" | clean | cut -c1-330 | awk '!seen[$0]++' | head -25
