#!/bin/bash
# Sunucunun seçtiği haberleri gösterir. Kaç gün: bash server/liste.sh 3
P=pulse-9353c
S='resource.type="cloud_run_revision" AND resource.labels.service_name="gozet-son-dakika"'
# Önce sunucunun sağlığı: boş liste, haber çıkmadığı için de sunucu haber alamadığı için de boş olabilir.
gcloud logging read "$S AND jsonPayload.message=\"check\"" --project $P --freshness 1d --limit 1 --format json | python3 -c '
import json, sys, datetime
r = json.load(sys.stdin)
if not r: print("UYARI: son 24 saatte hiç kontrol yapılmamış, sunucu çalışmıyor."); sys.exit()
at = datetime.datetime.fromisoformat(r[0]["timestamp"][:19] + "+00:00").astimezone(datetime.timezone(datetime.timedelta(hours=3)))
n = int(r[0]["jsonPayload"].get("feeds", 0))
print("Son kontrol", at.strftime("%d.%m %H:%M") + ",", f"{n} kaynaktan haber var." if n else "UYARI: hiçbir kaynaktan haber alınamıyor, aşağıdaki liste bir şey göstermez.")
'
echo "Son sorunlar:"
gcloud logging read "$S AND severity>=WARNING AND jsonPayload.message:*" --project $P --freshness "${1:-1}d" --limit 3 --format "value(timestamp.date(format='%d.%m %H:%M', tz='Europe/Istanbul'), jsonPayload.message)"
echo
gcloud logging read "$S AND jsonPayload.rule:*" \
  --project $P --freshness "${1:-1}d" --limit 500 --order asc --format json | python3 -c '
import json, sys, datetime
tz = datetime.timezone(datetime.timedelta(hours=3))
t = lambda ms: datetime.datetime.fromtimestamp(int(ms) / 1000, tz)
kind = {"HIGHLIGHT": "Öne çıkan", "CATEGORY": "Kategori"}
level = {"HIGH": "Sık", "NORMAL": "Normal", "LOW": "Az"}
rows = [r["jsonPayload"] for r in json.load(sys.stdin)]
print(len(rows), "karar")
for r in rows:
    extra = (" · gece" if r["night"] else "") + (" · tutuldu" if r["held"] else "") + (" · hız kuralı" if r["rule"] == "fast" else "")
    print(t(r["decided"]).strftime("%d.%m %H:%M"), "|", level.get(r["level"]) or (kind[r["kind"]] + " " + r["subject"]).strip(), "|", int(r["outlets"]), "kaynak" + extra, "|", r["line"])
    for a in json.loads(r["articles"])[:4]:
        print("      ", t(a["published"]).strftime("%H:%M"), a["source"], "·", a["title"])
'
