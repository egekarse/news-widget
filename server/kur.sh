#!/bin/bash
# Gözet son dakika sunucusunu kurar. Cloud Shell'de, depo klasöründe çalıştır:  bash server/kur.sh
# Dinleme modunda kurar: hiçbir telefona bildirim gitmez, servisin bildirim gönderme izni de yoktur.
set -euo pipefail
P=pulse-9353c; R=europe-west1; S=gozet-son-dakika; B=$P-son-dakika
RUN=gozet-son-dakika@$P.iam.gserviceaccount.com; CALL=gozet-zamanlayici@$P.iam.gserviceaccount.com
IMAGE=$R-docker.pkg.dev/$P/gozet/$S:$(git rev-parse --short HEAD)
gcloud config set project $P -q

echo "1/6 Hizmetler açılıyor"
gcloud services enable run.googleapis.com cloudscheduler.googleapis.com artifactregistry.googleapis.com storage.googleapis.com iam.googleapis.com

echo "2/6 Yalnızca bu iş için iki kimlik"
gcloud iam service-accounts describe $RUN >/dev/null 2>&1 || gcloud iam service-accounts create ${RUN%%@*} --display-name "Gözet son dakika sunucusu"
gcloud iam service-accounts describe $CALL >/dev/null 2>&1 || gcloud iam service-accounts create ${CALL%%@*} --display-name "Gözet zamanlayıcı"
sleep 10

echo "3/6 Hafıza dosyası için kapalı bir kova"
gcloud storage buckets describe gs://$B >/dev/null 2>&1 || gcloud storage buckets create gs://$B --location $R --uniform-bucket-level-access --public-access-prevention --soft-delete-duration 0
gcloud storage buckets add-iam-policy-binding gs://$B --member serviceAccount:$RUN --role roles/storage.objectUser >/dev/null

echo "4/6 Program Cloud Shell içinde derleniyor (testleriyle birlikte)"
gcloud artifacts repositories describe gozet --location $R >/dev/null 2>&1 || gcloud artifacts repositories create gozet --location $R --repository-format docker
echo '[{"name":"son-ikisi-kalsin","action":{"type":"Keep"},"mostRecentVersions":{"keepCount":2}},{"name":"eskileri-sil","action":{"type":"Delete"},"condition":{"olderThan":"1d"}}]' > /tmp/temizlik.json
gcloud artifacts repositories set-cleanup-policies gozet --location $R --policy /tmp/temizlik.json --no-dry-run >/dev/null
gcloud auth configure-docker $R-docker.pkg.dev -q
docker build -f server/Dockerfile -t $IMAGE .
docker push -q $IMAGE

echo "5/6 Servis kuruluyor (dinleme modu)"
gcloud run deploy $S --image $IMAGE --region $R --service-account $RUN --no-allow-unauthenticated --ingress internal \
  --cpu 1 --memory 512Mi --concurrency 1 --min-instances 0 --max-instances 1 --timeout 30 --cpu-throttling --no-cpu-boost \
  --set-env-vars PROJECT=$P,BUCKET=$B,MODE=LISTEN,FAST_RULE=on
gcloud run services add-iam-policy-binding $S --region $R --member serviceAccount:$CALL --role roles/run.invoker >/dev/null
URL=$(gcloud run services describe $S --region $R --format 'value(status.url)')

echo "6/6 Dakikada bir çalıştırma"
ACTION=create; gcloud scheduler jobs describe $S --location $R >/dev/null 2>&1 && ACTION=update
gcloud scheduler jobs $ACTION http $S --location $R --schedule "* * * * *" --time-zone Europe/Istanbul --uri "$URL/check" --http-method POST \
  --oidc-service-account-email $CALL --oidc-token-audience "$URL" --attempt-deadline 30s --max-retry-attempts 0

echo; echo "Tamam. Sunucu dinliyor, kimseye bildirim göndermiyor."
echo "Liste:      bash server/liste.sh"
echo "Durdurmak:  gcloud scheduler jobs pause $S --location $R"
