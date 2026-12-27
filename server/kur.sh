#!/bin/bash
# Gözet son dakika sunucusunu kurar. Cloud Shell'de, depo klasöründe çalıştır:  bash server/kur.sh
# Dinleme modunda kurar: hiçbir telefona bildirim gitmez, servisin bildirim gönderme izni de yoktur.
# Yarıda kalırsa yeniden çalıştırılabilir: olanı atlar, eksik kalanı tamamlar.
set -Eeuo pipefail
cd "$(dirname "$0")"
P=pulse-9353c; R=europe-west1; S=gozet-son-dakika; B=$P-son-dakika
RUN=gozet-son-dakika@$P.iam.gserviceaccount.com; CALL=gozet-zamanlayici@$P.iam.gserviceaccount.com
export CLOUDSDK_CORE_PROJECT=$P CLOUDSDK_CORE_DISABLE_PROMPTS=1

STEP="başlangıç"; WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
trap 'c=$?; echo; [ $c = 124 ] && echo "DURDU: \"$STEP\" adımı süresinde bitmedi, bağlantı takılmış olabilir." || echo "DURDU: \"$STEP\" adımı hata verdi (yukarıdaki satırlar)."; echo "Aynı komutu yeniden çalıştırabilirsin, biten adımlar bozulmaz."; exit 1' ERR
step() { STEP=$1; echo "$1"; }
g() { timeout --foreground -k 10 "${T:-120}" gcloud "$@"; }   # hiçbir gcloud çağrısı sonsuza kadar beklemez

step "1/6 Hizmetler açılıyor"
T=300 g services enable run.googleapis.com cloudscheduler.googleapis.com storage.googleapis.com iam.googleapis.com

step "2/6 Yalnızca bu iş için iki kimlik"
g iam service-accounts describe $RUN >/dev/null 2>&1 || { g iam service-accounts create ${RUN%%@*} --display-name "Gözet son dakika sunucusu"; sleep 10; }
g iam service-accounts describe $CALL >/dev/null 2>&1 || { g iam service-accounts create ${CALL%%@*} --display-name "Gözet zamanlayıcı"; sleep 10; }

step "3/6 Hafıza dosyası için kapalı bir kova"
g storage buckets describe gs://$B >/dev/null 2>&1 || g storage buckets create gs://$B --location $R --uniform-bucket-level-access --public-access-prevention --soft-delete-duration 0
g storage buckets add-iam-policy-binding gs://$B --member serviceAccount:$RUN --role roles/storage.objectUser >/dev/null

step "4/6 Hazır program indiriliyor (yaklaşık 2 MB)"
# GitHub'da testlerden geçip derlenen paket. Parmak izi paket.sha256 ile aynı değilse kullanılmaz.
SUM=$(cut -c1-64 paket.sha256)
# Yavaş hatta kaldığı yerden sürer; 30 saniye neredeyse hiç veri gelmezse yeniden bağlanır, 5 denemeden sonra durur.
for i in 1 2 3 4 5; do
  if curl -fL --progress-bar --connect-timeout 15 --speed-limit 500 --speed-time 30 --max-time 300 -C - \
    -o "$WORK/paket.tar.gz" "https://raw.githubusercontent.com/egekarse/news-widget/server-package/$SUM.tar.gz"; then break; fi
  [ $i -lt 5 ]; echo "Bağlantı koptu, kaldığı yerden sürüyor ($i)"; sleep 3
done
echo "$SUM  $WORK/paket.tar.gz" | sha256sum --check --quiet
mkdir "$WORK/app"; tar -xzf "$WORK/paket.tar.gz" -C "$WORK/app"

step "5/6 Servis kuruluyor (dinleme modu)"
# İmaj derlenmez ve indirilmez: Google programı kendi hazır Java 21 ortamında çalıştırır (--no-build).
T=900 g beta run deploy $S --source "$WORK/app" --no-build --base-image java21 \
  --command=java --args="$(grep -v "^#" baslat.txt | paste -sd,)" \
  --region $R --service-account $RUN --no-allow-unauthenticated --ingress internal \
  --cpu 1 --memory 512Mi --concurrency 1 --min-instances 0 --max-instances 1 --timeout 30 --cpu-throttling --no-cpu-boost \
  --set-env-vars PROJECT=$P,BUCKET=$B,MODE=LISTEN,FAST_RULE=on,HIGHLIGHTS=on,CATEGORIES=on
g run services add-iam-policy-binding $S --region $R --member serviceAccount:$CALL --role roles/run.invoker >/dev/null
URL=$(g run services describe $S --region $R --format 'value(status.url)')

step "6/6 Dakikada bir çalıştırma"
ACTION=create; if g scheduler jobs describe $S --location $R >/dev/null 2>&1; then ACTION=update; fi
g scheduler jobs $ACTION http $S --location $R --schedule "* * * * *" --time-zone Europe/Istanbul --uri "$URL/check" --http-method POST \
  --oidc-service-account-email $CALL --oidc-token-audience "$URL" --attempt-deadline 30s --max-retry-attempts 0 >/dev/null

echo; echo "Tamam. Sunucu dinliyor, kimseye bildirim göndermiyor."
echo "Liste:      bash server/liste.sh"
echo "Durdurmak:  gcloud scheduler jobs pause $S --location $R --project $P"
