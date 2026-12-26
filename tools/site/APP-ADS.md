# app-ads.txt for gozet.web.app

Prepared, not deployed. AdMob checks this file at the root of the developer website in the Play listing
(https://gozet.web.app/app-ads.txt) before it serves full demand.

1. Replace `pub-0000000000000000` in `tools/site/app-ads.txt` with the publisher ID from AdMob (Settings > Account information,
   "Publisher ID", it starts with pub-). The last field `f08c47fec0942fa0` is Google's own certification ID and stays as it is.
2. Copy the file to `hosting/public/app-ads.txt` and deploy hosting as usual (Ege's step).
3. In Play Console, the app's website must be https://gozet.web.app (Store presence > Store settings > Contact details).
4. AdMob shows the check under Apps > the app > app-ads.txt; it can take a day after deploy.
