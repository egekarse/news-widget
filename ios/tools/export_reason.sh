#!/usr/bin/env bash
# After a failed export: what Apple answered, from Xcode's distribution log. The run's log is public, so addresses and tokens are taken out.
d=$(ls -td "${TMPDIR:-/tmp}"/*.xcdistributionlogs 2>/dev/null | head -1)
[ -n "$d" ] || exit 0
clean() {
  sed -E 's/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+/<address>/g; s/(Bearer|Authorization)[^,;}]*/\1 <hidden>/g; s/[A-Za-z0-9_-]{60,}/<long>/g; s#/var/folders/[^ "]*#<tmp>#g'
}
echo "Apple's answers:"
grep -ahoE "got status code [0-9]+ to a [A-Z]+ request to URL: [^ ]+|status code: [0-9]+ \([a-z ]+\)" "$d"/*.log | clean | cut -c1-330 | awk '!seen[$0]++' | head -40
echo "Requests and answers while signing:"
grep -ahoE "https://[A-Za-z0-9./_-]+|\"status\" : \"[0-9]+\"|\"code\" : \"[A-Z_.]+\"|status code: [0-9]+|statusCode=[0-9]+|\"resultCode\" : [0-9]+" "$d"/IDEDistributionProvisioning.log \
  | clean | uniq | head -60
echo "Around the first refusal:"
grep -ahE -m1 -B45 "\"code\" : \"NOT_AUTHORIZED\"" "$d"/IDEDistributionProvisioning.log | clean | cut -c1-260
