#!/bin/bash
# Sunucunun seçtiği haberleri gösterir. Kaç gün: bash server/liste.sh 3
P=pulse-9353c
gcloud logging read 'resource.type="cloud_run_revision" AND resource.labels.service_name="gozet-son-dakika" AND jsonPayload.rule:*' \
  --project $P --freshness "${1:-1}d" --limit 500 --order asc --format json | python3 -c '
import json, sys, datetime
tz = datetime.timezone(datetime.timedelta(hours=3))
t = lambda ms: datetime.datetime.fromtimestamp(int(ms) / 1000, tz)
level = {"HIGH": "Sık", "NORMAL": "Normal", "LOW": "Az"}
rows = [r["jsonPayload"] for r in json.load(sys.stdin)]
print(len(rows), "karar")
for r in rows:
    extra = (" · gece" if r["night"] else "") + (" · tutuldu" if r["held"] else "") + (" · hız kuralı" if r["rule"] == "fast" else "")
    print(t(r["decided"]).strftime("%d.%m %H:%M"), "|", level[r["level"]], "|", int(r["outlets"]), "kaynak" + extra, "|", r["line"])
    for a in json.loads(r["articles"])[:4]:
        print("      ", t(a["published"]).strftime("%H:%M"), a["source"], "·", a["title"])
'
