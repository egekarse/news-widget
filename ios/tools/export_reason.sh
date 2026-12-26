#!/usr/bin/env bash
# After a failed export: what Apple answered, from Xcode's distribution log. The run's log is public, so addresses and tokens are taken out.
d=$(ls -td "${TMPDIR:-/tmp}"/*.xcdistributionlogs 2>/dev/null | head -1)
[ -n "$d" ] || exit 0
clean() {
  sed -E 's/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+/<address>/g; s/(Bearer|Authorization)[^,;}]*/\1 <hidden>/g; s/[A-Za-z0-9_-]{60,}/<long>/g; s#/var/folders/[^ "]*#<tmp>#g'
}
echo "Apple's answers:"
grep -ahoE "got status code [0-9]+ to a [A-Z]+ request to URL: [^ ]+|status code: [0-9]+ \([a-z ]+\)" "$d"/*.log | clean | cut -c1-330 | awk '!seen[$0]++' | head -40
grep -q "NOT_AUTHORIZED" "$d"/IDEDistributionProvisioning.log || exit 0
echo "Requests and answers while signing:"
grep -ahoE "https://[A-Za-z0-9./_-]+|\"status\" : \"[0-9]+\"|\"code\" : \"[A-Z_.]+\"|status code: [0-9]+|statusCode=[0-9]+|\"resultCode\" : [0-9]+" "$d"/IDEDistributionProvisioning.log \
  | clean | uniq | head -60
echo "App Groups each App ID is tied to:"
python3 - "$d"/IDEDistributionProvisioning.log <<'PY'
import json, re, sys
text = open(sys.argv[1], errors="replace").read()
seen = set()
for m in re.finditer(r"Response payload: (?=\{)", text):
    try:
        body = json.JSONDecoder().raw_decode(text, m.end())[0]
    except ValueError:
        continue
    data = body.get("data")
    if not isinstance(data, dict) or data.get("type") != "bundleIds":
        continue
    kinds = {}
    for item in body.get("included", []):
        a = item.get("attributes", {})
        if item.get("type") == "bundleIdCapabilities":
            rel = item.get("relationships", {})
            cap = (rel.get("capability", {}).get("data") or {}).get("id", "?")
            groups = rel.get("appGroups", {}).get("data")
            kinds[cap] = (a.get("enabled"), None if groups is None else len(groups))
        elif item.get("type") == "appGroups":
            kinds["group " + str(a.get("identifier"))] = (a.get("name"),)
    line = f"{data['attributes'].get('identifier')}: {kinds}"
    if line not in seen:
        seen.add(line)
        print(line)
PY
echo "What Xcode wants to mend:"
grep -ahiE "repairable|missing|doesn.t (support|include|match)|needs? (to|update)" "$d"/IDEDistributionProvisioning.log "$d"/IDEDistribution.standard.log | clean | cut -c1-420 | awk '!seen[substr($0,150)]++' | head -20
