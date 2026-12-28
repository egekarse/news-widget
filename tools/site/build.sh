#!/bin/sh
export LC_ALL=C.UTF-8 LANG=C.UTF-8
# Builds the public legal pages for gozet.web.app from docs/legal and ios/legal-ios (the same texts the apps ship).
# Usage: sh tools/site/build.sh   (needs pandoc). Output goes to hosting/public; deploy is Ege's step.
set -eu
cd "$(dirname "$0")/../.."
out=hosting/public
page() { # lang src dest title [folder]
  mkdir -p "$(dirname "$out/$3.html")"
  pandoc "${5:-docs/legal}/$1/$2.md" -f gfm -t html5 -s --metadata title="$4" --metadata lang="$1" \
    $([ "$1" = en ] && echo "-V english=1") --template tools/site/page.html -o "$out/$3.html"
}
page tr gizlilik-politikasi gizlilik "Gözet Gizlilik Politikası"
page tr kullanim-kosullari kosullar "Gözet Kullanım Koşulları"
page tr kvkk-aydinlatma-metni kvkk "Gözet KVKK Aydınlatma Metni"
page tr hesap-silme hesap-silme "Gözet Hesap ve Veri Silme"
page tr kvkk-basvuru-formu kvkk-basvuru "Gözet KVKK Başvuru Formu"
page tr kunye kunye "Gözet Künye"
page en privacy-policy en/gizlilik "Gözet Privacy Policy"
page en terms-of-use en/kosullar "Gözet Terms of Use"
page en kvkk-information-notice en/kvkk "Gözet KVKK Information Notice"
page en account-deletion en/hesap-silme "Gözet Account and Data Deletion"
page en kvkk-request-form en/kvkk-basvuru "Gözet KVKK Request Form"
page en imprint en/kunye "Gözet Imprint"
page tr iphone-eki iphone-eki "Gözet iPhone Sürümü Eki" ios/legal-ios
page en iphone-eki en/iphone-eki "Gözet iPhone Addendum" ios/legal-ios
mkdir -p "$out/gizlilik" "$out/en/gizlilik"
printf '%s\n' '<!doctype html><html lang="tr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><link rel="stylesheet" href="/legal.css"><title>Gözet Gizlilik Politikası arşivi</title></head><body><main><h1>Önceki sürümler</h1><p>Gizlilik Politikasının şu an yürürlükte olan sürümü ilk sürümdür. <a href="/gizlilik">Güncel sürüm</a></p></main></body></html>' > "$out/gizlilik/arsiv.html"
printf '%s\n' '<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><link rel="stylesheet" href="/legal.css"><title>Gözet Privacy Policy archive</title></head><body><main><h1>Earlier versions</h1><p>The Privacy Policy now in force is the first version. <a href="/en/gizlilik">Current version</a></p></main></body></html>' > "$out/en/gizlilik/arsiv.html"
mkdir -p hosting/auth/.well-known && cp "$out/.well-known/assetlinks.json" hosting/auth/.well-known/assetlinks.json
