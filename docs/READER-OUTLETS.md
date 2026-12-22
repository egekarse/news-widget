# Okuyucu kaynak taraması (22 Aralık 2026)

GitHub Actions'tan "Reader probe" iş akışıyla yapıldı (`tools/probe/reader_probe.py`). Her doğrudan beslemeden en yeni 3 haber, uygulamanın kendi kullanıcı ajanıyla açıldı.

**Önemli:** İstekler GitHub'ın veri merkezi adreslerinden gitti. "refused" (403/401/402) çıkan sitelerin bir kısmı yalnızca veri merkezlerini engelliyor olabilir; telefondan açılıyor olabilirler. Bu tablo onların uygulamada açılmadığını kanıtlamaz.

- **full:** metin okuyucuda açılıyor
- **paywalled:** yayıncı aboneye özel işaretliyor, okuyucu yalnızca özeti gösterir (doğru davranış)
- **refused:** site isteği reddetti
- **summary:** sayfa açıldı ama metin yok (Hollanda ve Belçika'daki DPG Media siteleri çerez onayı duvarı gösteriyor; onu aşmıyoruz)
- **feed-unreachable:** besleme buradan alınamadı

Google News üzerinden gelen 52 kaynak bu taramaya girmedi, çünkü bağlantıları uygulama içinde çözülüyor.

Düzeltilen: **Merlin'in Kazanı** sayfayı tarayıcıda sonradan dolduruyor; okuyucu artık metni sitenin kendi sayfasının kullandığı genel makale adresinden alıyor.

| Outlet | Result | Stories tried | Detail |
| Transfermarkt Türkiye | error | 3 | error 202; error 202; error 202 | https://www.transfermarkt.com.tr/serie-ada-nico-paz-100-milyon-euro-ya-yukseldi-turk-futbolcularin-yeni-piyasa-degerleri-belli |
| VRT NWS | error | 3 | error 404; error 404; summary paras=0 ld=0 | https://www.vrt.be/vrtnws/nl/liveblog/zelensky-krijgt-binnenkort-patriots-van-vs-en-12-gevechtsvlieg~1793644191149. |
| AirTürkHaber | feed-unreachable | 0 | status |
| Euronews Türkçe | feed-unreachable | 0 | status |
| Halk TV | feed-unreachable | 0 | status |
| Motor1 Türkiye | feed-unreachable | 0 | status |
| ParaMedya | feed-unreachable | 0 | status |
| Tamindir | feed-unreachable | 0 | status |
| Technopat | feed-unreachable | 0 | status |
| The Guardian | feed-unreachable | 0 | status |
| Turkmmo | feed-unreachable | 0 | status |
| arabam.com | feed-unreachable | 0 | status |
| ABC | paywalled | 3 | paywalled; full; paywalled | https://www.abc.es/internacional/eisenkot-reune-trump-20261222205650-nt.html |
| Dagens Nyheter | paywalled | 3 | paywalled; paywalled; paywalled | https://www.dn.se/ledare/max-hjelm-varldens-mest-framgangsrike-investerare-varnade-oss-innan-sin-dod-lyssnar-vi/ |
| Der Spiegel | paywalled | 3 | paywalled; paywalled; paywalled | https://www.spiegel.de/politik/deutschland/sachsen-anhalt-staatskanzlei-chef-laurens-nothdurft-war-bis-vor-kurzem-fuer-rechtse |
| El Español | paywalled | 3 | full; paywalled; paywalled | https://www.elespanol.com/loterias/20261222/gordo-reparte-aranda-duero-salio-fecha-cumpleanos-empleado-michelin/1003744503831_0.htm |
| El Mundo | paywalled | 3 | paywalled; paywalled; paywalled | https://www.elmundo.es/loterias/loteria-de-navidad/2026/12/22/6b227c6b21efa0c6388b45a2.html |
| Kurier | paywalled | 3 | paywalled; paywalled; paywalled | https://kurier.at/politik/ausland/israel-toetet-16-jaehrigen-palaestinenser-nach-sprengsatzwurf/403215073 |
| La Libre | paywalled | 3 | full; paywalled; paywalled | https://www.lalibre.be/international/amerique/2026/12/22/nouveau-changement-a-la-maison-blanche-donald-trump-nomme-jarrod-agen-a-un |
| Le Figaro | paywalled | 3 | paywalled; paywalled; full | https://www.lefigaro.fr/economie/stellantis-les-raisons-d-un-krach-boursier-20261222 |
| Los Angeles Times | paywalled | 3 | paywalled; paywalled; paywalled | https://www.latimes.com/california/story/2026-12-22/california-king-tides-hit-this-week-how-bad-will-they-be |
| NRC | paywalled | 3 | paywalled; paywalled; paywalled | https://www.nrc.nl/nieuws/2026/12/22/europes-banks-measure-up-to-americas-better-than-you-might-think-a4944135 |
| Svenska Dagbladet | paywalled | 3 | full; paywalled; paywalled | https://www.svd.se/a/wA9Gmd/senaste-nytt?pinnedEntry=81467&utm_medium=rss |
| The Local Sweden | paywalled | 3 | paywalled; paywalled; paywalled | https://www.thelocal.se/20181210/swedish-word-of-the-day-jul |
| The Telegraph | paywalled | 3 | full; paywalled; paywalled | https://www.telegraph.co.uk/football/2026/12/21/chelsea-vs-aston-villa-live-score-updates-premier-league/ |
| The Washington Post | paywalled | 3 | paywalled; paywalled; paywalled | https://www.washingtonpost.com/politics/2026/12/22/eisenkot-meet-trump-he-seeks-rebuild-frayed-us-israeli-relationship/ |
| elDiario.es | paywalled | 3 | paywalled; paywalled; paywalled | https://www.eldiario.es/politica/feijoo-elige-cayetana-alvarez-toledo-presidenta-congreso_1_13753468.html |
| la Repubblica | paywalled | 3 | paywalled; full; paywalled | https://www.repubblica.it/economia/dossier/manovra-finanziaria-legge-di-bilancio/2026/12/23/news/manovra_governo_dietrofront_conto_ |
| Bloomberg | refused | 3 | refused 403 Varnish; refused 403 Varnish; refused 403 Varnish | https://www.bloomberg.com/news/newsletters/2026-12-22/rfk-jr-gains-a-powerful-ally-in-trump-s-wh |
| De Telegraaf | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://www.telegraaf.nl/sport/darts/live-wk-darten-gian-van-veen-leidt-comfortabel-teg |
| Die Zeit | refused | 3 | refused 403 ; refused 403 ; refused 403  | https://www.zeit.de/digital/2026-12/ki-agenten-anthropic-metr-model-4-bericht |
| Dünya | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://www.dunya.com/dunya/ukraynaya-imfden-16-milyar-dolarlik-kaynak-haberi-851904 |
| Ekonomim | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://www.ekonomim.com/ekonomi/spkdan-4-isim-hakkinda-karar-yonetim-kurulu-uyelikleri |
| Financial Times | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://www.ft.com/content/e067585f-172f-41df-9175-4821b3e83215?syn-25a6b1a6=1 |
| Harvard Business Review Türkiye | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://hbrturkiye.com/blog/ar-genin-penrose-merdivenleri-11516 |
| Investing.com Türkiye | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://tr.investing.com/news/sec-filings/yext-hissedarlar-ceoya-yonelik-performansa-da |
| Le Monde | refused | 3 | refused 402 ; refused 402 ; refused 402  | https://www.lemonde.fr/politique/article/2026/12/22/marine-le-pen-confrontee-au-risque-d-ineligibilite-reflechit-au-r |
| Libération | refused | 3 | refused 403 ; refused 403 ; refused 403  | https://www.liberation.fr/politique/elections/en-direct-presidentielle-2027-ce-qui-compte-ce-nest-pas-les-instituts-d |
| Medyascope | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://medyascope.tv/2026/12/22/rusen-cakir-uzman-konuklar-ile-yorumladi-ozel-ve-kilic |
| Motorsport Türkiye | refused | 3 | refused 403 CloudFront; refused 403 CloudFront; refused 403 CloudFront | https://tr.motorsport.com/f1/news/antonelli-vatikanda-papa-ile-gorustu/10884396/?utm_so |
| Odatv | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://www.odatv.com/spor/fenerbahce-besiktasi-devirdi-besiktas-fuzul-71-90-fenerbahce |
| ShiftDelete.Net | refused | 3 | refused 403 cloudflare; refused 403 cloudflare; refused 403 cloudflare | https://shiftdelete.net/2027-asgari-ucret-ile-alinabilecek-telefonlar |
| Sky News | refused | 3 | refused 403 AkamaiGHost; refused 403 AkamaiGHost; refused 403 AkamaiGHost | https://news.sky.com/story/israeli-pm-to-discuss-joint-action-with-us-during-crucial |
| The New York Times | refused | 3 | refused 403 DataDome; refused 403 DataDome; refused 403 DataDome | https://www.nytimes.com/2026/12/22/world/middleeast/netanyahu-undermine-eisenkot-government.h |
| The Wall Street Journal | refused | 3 | refused 401 CloudFront; refused 401 CloudFront; refused 401 CloudFront | https://www.wsj.com/world/americas/diego-maradonas-doctor-sentenced-to-10-years-in-pris |
| AD | summary | 3 | summary paras=0 ld=0; summary paras=0 ld=0; summary paras=0 ld=0 | https://www.ad.nl/voetbal/spanning-terug-in-san-siro-djed-spence-schiet-inter-dichter-bij-laz |
| BFMTV | summary | 3 | summary paras=85 ld=0; full; summary paras=85 ld=0 | https://www.bfmtv.com/international/asie/russie/video-guerre-en-ukraine-la-russie-attaque-kiev-avec-des-mis |
| De Morgen | summary | 3 | summary paras=0 ld=0; summary paras=0 ld=0; summary paras=0 ld=0 | https://www.demorgen.be/nieuws/spacex-schrijft-geschiedenis-volledige-raket-weer-veilig-opgev |
| HLN | summary | 3 | summary paras=0 ld=0; summary paras=0 ld=0; summary paras=0 ld=0 | https://www.hln.be/mechelen/nona-en-nina-trekken-de-nekker-feestend-de-nacht-in-volg-de-warms |
| Het Parool | summary | 3 | summary paras=0 ld=0; summary paras=0 ld=0; summary paras=0 ld=0 | https://www.parool.nl/ps/eye-filmmuseum-is-binnen-no-time-ontwricht-geraakt-zag-curator-jaap- |
| NU.nl | summary | 3 | summary paras=0 ld=0; summary paras=0 ld=0; summary paras=0 ld=0 | https://www.nu.nl/tech/6420745/spacex-slaagt-er-voor-het-eerst-in-om-twee-delen-van-dezelfde- |
| Trouw | summary | 3 | summary paras=0 ld=0; summary paras=0 ld=0; summary paras=0 ld=0 | https://www.trouw.nl/onderwijs/universiteiten-en-hogescholen-laten-buitenlandse-studenten-vaa |
| de Volkskrant | summary | 3 | summary paras=0 ld=0; summary paras=0 ld=0; summary paras=0 ld=0 | https://www.volkskrant.nl/economie/welke-gevolgen-heeft-de-match-act-voor-asml-en-komt-het-be |
| 20 Minutes | full | 3 | full; full; full | https://www.20minutes.fr/vie-pro/4271574-20261222-magie-opere-reellement-rencontre-elfe-pere-noel-raconte-mois-decembre-super-busy?at_medium= |
| 20minutos | full | 3 | full feed text; full feed text; full feed text | https://www.20minutos.es/loterias/loteria-navidad/loteria-navidad-desata-locura-con-un-sorteo-marcado-por-siete |
| A Haber | full | 3 | full; full; full | https://www.ahaber.com.tr/gundem/2026/12/22/baskan-erdogandan-surpriz-kafe-ziyareti-vatandaslarla-sohbet-etti |
| ABC News | full | 3 | full; full; full | https://abcnews.com/US/spacex-completes-historic-double-catch/story?id=139128890 |
| ANSA | full | 3 | full; full; full | https://www.ansa.it/sito/notizie/topnews/2026/12/22/sindaco-di-kiev-la-citta-sotto-attacco-di-missili-balistici-russi_3872658c-96a6-46c6-9ab7 |
| Aeroportist | full | 3 | full feed text; full feed text; full feed text | https://www.aeroportist.com/rize-artvin-havalimani-11-ayda-12-milyon-yolcuya-ulasti/ |
| Aftonbladet | full | 3 | full; full; full | https://www.aftonbladet.se/nyheter/a/JnE23R/tiotusentals-journalister-drabbade-av-cyberattack?utm_medium=rss |
| AirlineHaber | full | 3 | full feed text; full feed text; full feed text | https://www.airlinehaber.com/ajet-filosunu-buyutuyor-ilk-fabrika-cikisli-airbus-a321neo-turkiyede/ |
| AirportHaber | full | 3 | full; full; full | https://www.airporthaber2.com/havacilik-haberleri/kacak-yolcu-ucagin-altinda-yakalandi.html |
| Al Jazeera | full | 3 | full; full; full | https://www.aljazeera.com/video/newsfeed/2026/12/22/father-tries-to-build-a-life-in-spain-after-israel-killed-his-wife-and-son?traffic_source |
| Anadolu Ajansı | full | 3 | full; full; full | https://www.aa.com.tr/tr/gundem/yok-uyeliklerine-secme-karari-resmi-gazetede/4167881 |
| Arkeofili | full | 3 | full; full; full | https://arkeofili.com/kargalar-insanlardan-iki-kat-hizli-karar-veriyor/ |
| BBC News | full | 3 | full; full; full | https://www.bbc.co.uk/news/articles/ck5yy3p0py7qo?at_medium=RSS&at_campaign=rss |
| BBC Türkçe | full | 3 | full; full; full | https://www.bbc.com/turkce/articles/cqlykj3lmlv2o?at_medium=RSS&at_campaign=rss |
| BTCHaber | full | 3 | full; full; full | https://www.btchaber.com/guney-kore-sinir-otesi-stabil-kripto-varliklari-icin-doviz-yasasini-degistirmeyi-hedefliyor/ |
| Basket Dergisi | full | 3 | full feed text; full feed text; full | https://basketdergisi.com/barcelona-fransa-deplasmaninda-hata-yapmadi.html |
| Bağımsız Havacılar | full | 3 | full; full; full | https://www.bagimsizhavacilar.com/rize-artvin-havalimani-2026-yili-kasim-ayi-istatistikleri-aciklandi/ |
| BirGün | full | 3 | full feed text; full feed text; full feed text | https://www.birgun.net/haber/yeni-partili-emir-den-asgari-ucret-tepkisi-akp-zenginin-dostu-iscinin-ve-yoksulun- |
| Bloomberg HT | full | 3 | full; full; full | https://www.bloomberght.com/kit-lerin-2027-yili-yatirim-ve-finansman-programinin-uygulama-esaslari-belirlendi-3798551 |
| Borsa Gündem | full | 3 | full; full; full | https://www.borsagundem.com.tr/geri-alim-yapan-sirketler-81 |
| Borsa ve Gündem | full | 3 | full; full; full | https://www.borsavegundem.com/haber/yok-uyeliklerine-secme-karari-resmi-gazetede-1918675 |
| BrandMap | full | 3 | full; full; full | https://www.brandmap.com.tr/post/hopi-a%C3%A7%C4%B1klad%C4%B1-t%C3%BCketicinin-sabr%C4%B1-fiyat%C4%B1-yeniyor |
| CBC | full | 3 | full; full; full | https://www.cbc.ca/news/world/yotpo-data-breach-9.7470044?cmp=rss |
| CBS News | full | 3 | full; full; full | https://www.cbsnews.com/news/ford-bronco-carbon-monoxide-lawsuits-recall/ |
| CNBC | full | 3 | full; full; full | https://www.cnbc.com/2026/12/22/nvidia-nvda-downgrade.html |
| CNN Türk | full | 3 | full; full; full | https://www.cnnturk.com/dunya/hurmuz-bogazinda-pes-pese-patlamalar-iki-petrol-tankeri-alev-aldi-3510953 |
| Campaign Türkiye | full | 3 | full feed text; full feed text; full feed text | https://www.campaigntr.com/haberler/anthropic-claude-opus-5-6-ve-sonnet-5-6-modellerini-tanitti/ |
| Capital | full | 3 | full feed text; full feed text; full feed text | https://www.capital.com.tr/haberler/tum-haberler/asgari-ucret-zammiyla-degisecek-iste-yeni-yilda-artacak-ucretl |
| CoinKolik | full | 3 | full; full; full | https://www.coinkolik.com/paribuda-ne-oldu-yasin-oraldan-ilk-aciklama/ |
| CoinTürk | full | 3 | full; full; full | https://coin-turk.com/ondo-son-24-saatte-yuzde-20-gerilerken-satis-baskisi-guclendi?utm_source=rss&utm_medium=rss&utm_campaign=ondo-son-24-sa |
| Cumhuriyet | full | 3 | full; full; full | https://www.cumhuriyet.com.tr/siyaset/erkan-bas-tan-iktidara-asgari-ucret-tepkisi-beceremiyorsaniz-birakin-gidin-kardesim-2567334 |
| DW | full | 3 | full; full; full | https://www.dw.com/en/spacex-achieves-historic-milestone-in-bid-for-fully-reusable-rockets/a-80282430?maca=en-rss-en-all-1573-rdf |
| DW Türkçe | full | 3 | full; full; full | https://www.dw.com/tr/yeni-asgari-ücret-36-bin-521-tl-olarak-belirlendi/a-80281666?maca=tur-rss-tur-all-1495-rdf |
| Daily Mail | full | 3 | full; full; full | https://www.dailymail.com/news/article-16388119/Moment-security-guard-beats-boy-belt.html?ns_mchannel=rss&ns_campaign=1490&ito=1490 |
| Defence Turk | full | 3 | full; full; full | https://www.defenceturk.net/kizilelma-filosu-buyuyor |
| DefenseHere | full | 3 | full feed text; full feed text; full feed text | https://defensehere.com/tr/patria-cavs-programi-kapsaminda-500uncu-6x6-zirhli-araci-teslim-etti/ |
| Deniz Haber | full | 3 | full; full; full | https://www.denizhaber.net/arkas-kutup-yildizi-odulleri-2026-sahiplerini-buldu-haber-127489.htm |
| Der Standard | full | 3 | full; full; full | https://www.derstandard.at/story/3000000355487/heisse-geschaefte-wie-viel-oesterreich-steckt-in-gluehwein-und-punsch?ref=rss |
| Die Presse | full | 3 | full; full; full | https://www.diepresse.com/41574155/nvidia-chef-huang-plant-nachfolge-und-bildet-uebergangsteam |
| Die Welt | full | 3 | full; full; full | https://www.welt.de/kultur/article6b2ae31864008df9f06998ed/nach-drogenvergehen-frohe-weihnachten-curtis-new-yorks-gouverneurin-begnadigt-rapp |
| Digital Age | full | 3 | full feed text; full feed text; full feed text | https://digitalage.com.tr/tesla-otomobil-isinden-sessizce-cekiliyor/ |
| Diken | full | 3 | full; full; full | https://www.diken.com.tr/trump-bibiyi-satti-israilde-yeni-hukumete-kostek-oluyor/?utm_source=rss&utm_medium=rss&utm_campaign=trump-bibiyi-sat |
| Diyalog | full | 3 | full feed text; full feed text; full feed text | https://www.diyaloggazetesi.com/kibris/bir-ton-arpabulunamadi-h123053.html |
| DonanımHaber | full | 3 | full; full; full | https://www.donanimhaber.com/samsung-exynos-modem-2700-u-tanitti-uydudan-5g-destegi-sunuyor--214536 |
| EKOIQ | full | 3 | full feed text; full feed text; full feed text | https://www.ekoiq.com/kuresel-isinmayla-el-nino-etkisi-siddetini-artiriyor/ |
| ELLE Türkiye | full | 3 | full feed text; full feed text; full feed text | https://www.elle.com.tr/moda/nasil-giymeli/yilbasi-hediye-rehberi-evde-gecirilecek-bir-yilbasi-icin-en-iyi-ev-h |
| Edebiyat Haber | full | 3 | full; full; full | https://www.edebiyathaber.net/ilk-kitabimin-macerasi-erendiz-atasu/ |
| EkoYapı | full | 3 | full feed text; full feed text; full feed text | https://ekoyapidergisi.org/movenpick-istanbul-old-town-yesim-kozanli/ |
| Ekonomist | full | 3 | full feed text; full feed text; full feed text | https://www.ekonomist.com.tr/ekonomi-haberleri/asgari-ucret-zammi-sonrasi-her-sey-degisti-kidem-tazminati-issiz |
| Ekot | full | 3 | full; full; full | https://www.sverigesradio.se/artikel/9370513 |
| El País | full | 3 | full feed text; full feed text; full feed text | https://elpais.com/espana/2026-12-22/cayetana-alvarez-de-toledo-presidira-el-congreso-de-los-diputados.html |
| Enerji Ekonomisi | full | 3 | full feed text; full feed text; full feed text | https://www.enerjiekonomisi.com/international-cooperation-for-turkiyes-energy-future/45708 |
| Enerji Günlüğü | full | 3 | full; full; full | https://www.enerjigunlugu.net/gilgamisin-ormanindan-yapay-zekanin-nukleer-acmazina-32555yy.htm |
| Espor Gazetesi | full | 3 | full feed text; full feed text; full feed text | https://www.esporgazetesi.com/turkiyenin-ilk-3d-espor-gaming-house-ve-karar-simulasyonu-adan-zye-espor-azes-goo |
| Eurohoops | full | 3 | full feed text; full feed text; full feed text | https://www.eurohoops.net/tr/euroleague-tr/2053999/sasha-vezenkov-ve-shaquille-mckissic-yildizlasti-olympiakos- |
| Euronews | full | 3 | full; error 406; full | https://www.euronews.com/2026/12/22/new-peru-mudslide-linked-to-el-nino-leaves-at-least-23-dead |
| Europa Press | full | 3 | full; refused 403 ; full | https://www.europapress.es/sociedad/noticia-sorteo-navidad-sonrie-aranda-duero-burgos-gordo-riega-millones-toda-espana-20261222184835 |
| Evening Standard | full | 3 | full; full; full | https://www.standard.co.uk/news/uk/press-association-isleworth-crown-court-metropolitan-police-london-uae-b1309989.html |
| Evrim Ağacı | full | 3 | full; full; full | https://evrimagaci.org/bir-gun-kac-saat-gunes-gunu-yildiz-gunu-ve-artik-saniye-nedir-24394 |
| Expressen | full | 3 | full; full; summary paras=0 ld=0 | https://www.expressen.se/nyheter/varlden/ai-miljardaren-sam-altmans-mystiska-jattebygge/ |
| FRPNET | full | 3 | full feed text; full feed text; full feed text | https://frpnet.net/haberler/oyun-haberleri/kendi-golgesinden-hizli-bir-efsane-red-kite-geri-donuyoruz |
| Fanpage.it | full | 3 | full feed text; full; full | https://www.fanpage.it/spettacolo/personaggi/tony-effe-attacca-di-nuovo-fedez-verme-ha-paura-di-me-lattacco-nato-dopo-una-battuta-a |
| Fast Company Türkiye | full | 3 | full feed text; full feed text; full feed text | https://fastcompany.com.tr/fastco-works/klasik-segmentasyonun-sonu-mu/ |
| Finans Gündem | full | 3 | full; full; full | https://finansgundem.com.tr/asgari-ucret-zammiyla-bircok-odeme-degisiyor |
| Forbes Türkiye | full | 3 | full feed text; full feed text; full feed text | https://www.forbes.com.tr/ekonomi/deik-ten-ab-ye-turkiye-ile-iliskilerinde-stratejik-ortaklik-anlayisini-gozetm |
| Foreks | full | 3 | full; full; full | https://www.foreks.com/haber/detay/6b2abade5623134edb2e0ac6/PICNEWS/tr/asgari-ucret-zammiyla-cok-sayida-odeme-degisti-issizlik-maasi-bes-gss- |
| Fortune Türkiye | full | 3 | full feed text; full feed text; full feed text | https://www.fortuneturkey.com/gaultmillau-turkiyenin-448-isletmelik-listesi-olu-sezonu-canlandiriyor |
| FounderN | full | 3 | full feed text; full feed text; full feed text | https://foundern.com/2026/12/stajyer-filminden-5-girisimcilik-dersi/ |
| Fox News | full | 3 | full feed text; full feed text; full feed text | https://www.foxnews.com/world/deadly-blast-serbian-explosives-factory-raises-fears-russian-sabotage |
| France 24 | full | 3 | full; full; full | https://www.france24.com/en/france/20261222-france-faces-drug-crisis-amid-record-cocaine-seizures |
| Gecce | full | 3 | full; full; full | https://www.gecce.com.tr/haber/vogue-hong-kongdan-serenay-sarikayaya-ozel-dosya-334724.html |
| Girişim Haber | full | 3 | full; full; full | https://www.girisimhaber.com/post/2026/12/21/Yeniden-Gelecek-Zirvesi-9-Is-Dunyasina-Donusum-Cagrisi.aspx |
| Girişimci Kafası | full | 3 | full; full; full | https://girisimcikafasi.com/kurucu-tukenmisligi/ |
| Gündem Kıbrıs | full | 3 | full; full; full | https://www.gundemkibris.com/abdde-kar-firtinasi-binlerce-ucusu-aksatti |
| Haber Aero | full | 3 | full; full; full | https://haber.aero/aero-gundem/thy-2027ye-deger-odakli-buyume-hedefiyle-girecek/ |
| Habertürk | full | 3 | full; full; full | https://www.haberturk.com/spor/tff-tahkim-kurulu-ndan-bahis-dosyasinda-yeni-kararlar-ertugrul-dogan-ve-ahmet-dal-in-cezalari-artirildi-393708 |
| Hardware Plus | full | 3 | full feed text; full feed text; full feed text | https://hwp.com.tr/steam-kis-indirimleri-basladi-2-335889 |
| HavaHaber | full | 3 | full feed text; full feed text; full feed text | https://havahaber.com/gokyuzunde-besi-bir-yerde-iki-kizilelma-daha-envantere-girdi/ |
| HavaSosyalMedya | full | 3 | full feed text; full feed text; full feed text | https://havasosyalmedya.com/iatadan-1-ocak-2027de-yururluge-girecek-yeni-powerbank-ve-tehlikeli-maddeler-duzenl |
| Havadis | full | 3 | full feed text; full feed text; full feed text | https://www.havadiskibris.com/sirbistanda-eski-basbakan-vucevic-gozaltina-alindi/ |
| Hürriyet | full | 3 | full; full; full | https://www.hurriyet.com.tr/sporarena/fenerbahcede-sakatlik-hastaneye-kaldirildi-oosterwolde-geri-dondu-43423449 |
| Il Fatto Quotidiano | full | 3 | full feed text; full feed text; full feed text | https://www.ilfattoquotidiano.it/2026/12/22/schlein-siete-sempre-quelli-che-stanno-con-i-piu-furbi-e-promette-n |
| Il Sole 24 Ore | full | 3 | full; full; full | https://www.ilsole24ore.com/art/la-deputata-chinnici-all-assemblea-regionale-siciliana-assurdo-mettere-manovra-anche-iphone-vivete-versailles |
| InStyle Türkiye | full | 3 | full feed text; full feed text; full feed text | https://www.instyle.com.tr/moda/rabia-soyturkun-gardirobunda-one-cikan-dis-giyim-modelleri/ |
| Inbusiness | full | 3 | full; full; full | https://www.inbusiness.com.tr/piyasalar/imalat-sanayisinde-kapasite-kullanim-orani-aralikta-73-4-oldu |
| Independent Türkçe | full | 3 | full; full; full | https://www.indyturk.com/node/786779/haber/k%C4%B1sa-haberler |
| Karar | full | 3 | full; full; full | https://www.karar.com/teknoloji-haberleri/15-yas-altina-sosyal-medya-yasaklandi-mi-sosyal-medyada-yas-2092015 |
| Kargo Haber | full | 3 | full; full; full | https://www.kargohaber.com/arkas-holdingde-kutup-yildizi-odulleri-sahiplerini-buldu-8992h.htm |
| Koin Bülteni | full | 3 | full feed text; full feed text; full feed text | https://koinbulteni.com/bitcoinde-korku-yatay-piyasada-toparlanmayla-ortustu-sert-satista-ne-oldu-295772.html |
| KoinFinans | full | 3 | full; full; full | https://www.koinfinans.com/binance-kaldirac-oranlarini-altcoinde-dusuruyor/ |
| Kıbrıs Gazetesi | full | 3 | full feed text; full feed text; full feed text | https://kibrisgazetesi.com/trump-gronlandi-ve-venezuelayi-aldim/ |
| Kıbrıs Genç TV | full | 3 | full; full; full | https://www.kibrisgenctv.com/erdogan-basbakani-unal-usteli-kabul-etti |
| Kıbrıs Time | full | 3 | full; full; full | https://www.kibristime.com/lefkosada-trafik-kazasi-bir-arac-yandi-dort-kisi-yaralandi |
| LOG | full | 3 | full; full; full | https://www.log.com.tr/spacex-hem-starship-hem-de-super-heavyi-mechazillaya-indirmeyi-basardi/ |
| La Stampa | full | 3 | full; full; paywalled | https://www.lastampa.it/economia/2026/12/22/news/via_libera_della_camera_alla_manovra_dall_irpef_alle_pensioni_le_principali_novita-1583 |
| La Vanguardia | full | 3 | full feed text; full feed text; full feed text | https://www.lavanguardia.com/local/castilla-leon/20261222/11715254/aranda-duero-reparte-802-millones-gordo-navi |
| Le Parisien | full | 3 | full; full; full | https://www.leparisien.fr/international/guerre-en-ukraine-la-russie-celebre-son-amitie-indefectible-avec-la-coree-du-nord-en-inaugurant-une-s |
| Lojiport | full | 3 | full; full; full | https://www.lojiport.com/defmed-denizciler-savaslarin-tarafi-degildir-kurbani-da-olmamalidir-120546h.htm |
| MagazinSortie | full | 3 | full; full; full | https://www.magazinsortie.com/beyaz-kelebeklerin-solisti-ulku-sarpkan-vefat-etti |
| Marie Claire Türkiye | full | 3 | full feed text; full feed text; full feed text | https://www.marieclaire.com.tr/bu-yil-kimi-ugurladik-kimi-kutladik-neyi-hala-ariyoruz/ |
| MarineDeal News | full | 3 | full feed text; full feed text; full feed text | https://www.marinedealnews.com/2027de-sanayicilere-finansman-ve-istihdam-destegi-artacak/?utm_source=rss&utm_me |
| Marketing Türkiye | full | 3 | full feed text; full feed text; full feed text | https://www.marketingturkiye.com.tr/haberler/akademida-pr-jam-2026-kazananlari-belli-oldu/ |
| Maçkolik | full | 3 | full; full; full | https://arsiv.mackolik.com/Haber/272599/447-isim-cezalandirildi |
| MediaCat | full | 3 | full feed text; full feed text; full feed text | https://mediacat.com/filli-boya-ve-concept-istanbuldan-yeni-isbirligi/ |
| Medikal Akademi | full | 3 | full; full; full | https://www.medikalakademi.com.tr/generix-medicalden-anne-baba-gebelik-ureme-sagligi-hizmeti/ |
| Merlin’in Kazanı | full | 3 | full outlet api; full outlet api; full outlet api | https://www.merlininkazani.com/10-dakikalik-yeni-tomb-raider-legacy-of-atlantis-oynanis-videosu-haber-265286 |
| Metro | full | 3 | full feed text; full feed text; full feed text | https://metro.co.uk/2026/12/22/emmerdale-star-confirms-worst-thing-ever-happen-caleb-sadie-shock-29860223/ |
| Milliyet | full | 3 | full; full; full | https://www.milliyet.com.tr/dunya/trump-gronlandi-aldim-venezuelayi-aldim-irani-sonuclandirmaya-cok-yakinim-7727415 |
| NBC News | full | 3 | full; full; full | https://www.nbcnews.com/health/health-news/cdcs-measles-elimination-plan-short-details-long-time-rcna615938 |
| NOS | full | 3 | full; full; full | https://nos.nl/l/2645067 |
| NPR | full | 3 | full; full; full | https://www.npr.org/2026/12/22/g-s1-159952/famine-healthcare-south-sudan |
| NTV | full | 3 | full; full; full | https://www.ntv.com.tr/turkiye/son-dakika-deprem-mi-oldu-az-once-deprem-nerede-oldu-istanbul-ankara-izmir-ve-il-il-afad-son-depremler-23-aral |
| NTV Spor | full | 3 | full; full; full | https://www.ntvspor.net/futbol/galeri-fenerbahce-erzincansporu-6-golle-gecti-dorgeles-nenenin-gecesi-435238 |
| ORF | full | 3 | full; full; full | https://orf.at/stories/3451811/ |
| Oto Ajanda | full | 3 | full feed text; full feed text; full feed text | https://www.otoajanda.com/byd-formula-1e-mi-giriyor-2030-icin-racing-bulls-ve-williams-iddiasi/ |
| Otohaber | full | 3 | full; full; full | https://www.otohaber.com.tr/lg-ve-google-otomotiv-is-birligini-genisletiyor-gemini-araclara-entegre-edilecek-h |
| Otomobil | full | 3 | full; full; full | https://www.otomobil.com.tr/hyundai-project-n-gt/ |
| Otomobil Tutkunu | full | 3 | full feed text; full feed text; full feed text | https://otomobiltutkunu.com/kia-ev2-long-range-test.html |
| Ouest-France | full | 3 | full; full; full feed text | https://www.ouest-france.fr/sport/basket/euroligue/euroligue-battue-par-barcelone-lasvel-concede-sa-dixieme-defaite-consecutive-sur |
| Patronlar Dünyası | full | 3 | full; full; full | https://www.patronlardunyasi.com/bazi-ilaclarin-fiyati-en-dusuk-fiyatin-bulundugu-5-ulkenin-ortalamasina-gore-belirlenecek-saglik-bakanligini |
| Pazarlama Türkiye | full | 3 | full; full; full | https://pazarlamaturkiye.com/carrefoursa-yonetim-kadrosuna-ust-duzey-atama/ |
| Petrotürk | full | 3 | full feed text; full feed text; full feed text | https://www.petroturk.com/elektrik-haberleri/schneider-electric-cst-kimyanin-boya-uretiminde-yazilim-tanimli-ot |
| Politico | full | 3 | full feed text; full feed text; refused 403 cloudflare | https://www.politico.com/news/2026/12/22/buttigieg-south-carolina-president-2028-01224483 |
| RFI | full | 3 | full; full; full | https://www.rfi.fr/fr/am%C3%A9riques/20261222-seizi%C3%A8me-vol-d-essai-du-starship-nouveau-pari-r%C3%A9ussi-pour-l-entreprise-spacex |
| RTBF | full | 3 | full; full; full | https://www.rtbf.be/article/cyberattaque-chez-bpost-les-donnees-de-carte-d-identite-de-292-000-citoyens-piratees-11833998 |
| Rai News | full | 3 | full; full; full | https://www.rainews.it/articoli/2026/12/bologna-bloccato-per-tre-giorni-su-un-isolotto-tratto-in-salvo-sta-bene-44f236ca-52e7-44bd-a12f-4024b |
| SVT Nyheter | full | 3 | full; full; full | https://www.svt.se/sport/golf/annika-sorenstam-efter-chockbeskedet-om-os-tagna-pa-sangen |
| Sabah | full | 3 | full; full; full | https://www.sabah.com.tr/gundem/2026/12/22/iletisim-baskani-duran-duyurdu-gazeteciler-icin-turkce-yapay-zeka-modeli-geliyor |
| Salzburger Nachrichten | full | 3 | full; full; full | https://www.sn.at/veranstaltungen/meinegesundheit/meine-gesundheit-2027-art-688080 |
| Sanatatak | full | 3 | full; full; full | https://sanatatak.com/kitap/gezi-herkesti-hepimizdik/ |
| Sarkaç | full | 3 | full; full; full | https://sarkac.org/2026/12/bir-gorus-yazisi-matematikcinin-isi-zorlasti-mi/ |
| SavunmaSanayiST | full | 3 | full feed text; full feed text; full feed text | https://www.savunmasanayist.com/5-kizilelma-ayni-karede/ |
| SavunmaTR | full | 3 | full feed text; full feed text; full feed text | https://www.savunmatr.com/slovakya-turkiyeden-40-adet-roketsan-sungur-sistemi-tedarik-edecek/ |
| Sağlık Aktüel | full | 3 | full; full; full | https://www.saglikaktuel.com/haber/gaziantepte-fizyoterapi-merkezinde-yangin-1i-cocuk-3-kisi-hayatini-kaybetti-109434.htm |
| Stern | full | 3 | full feed text; full feed text; full feed text | https://www.stern.de/gesellschaft/regional/berlin-brandenburg/basketball-champions-league--alba-gewinnt-letztes |
| Sözcü | full | 3 | full; full; full | https://www.sozcu.com.tr/yok-uyeliklerine-secme-karari-resmi-gazete-de-p392827 |
| Süddeutsche Zeitung | full | 3 | full; paywalled; full | https://www.sueddeutsche.de/politik/usa-news-liveblog-guantanamo-kuba-trump-li.3593852 |
| TELE1 | full | 3 | full; full; full | https://www.tele1.com.tr/bakan-simsek-2027de-dezenflasyon-hizlanacak-finansal-kosullar-daha-destekleyici-hale-gelecek |
| TGCom24 | full | 3 | full; full; full | https://www.tgcom24.mediaset.it/mondo/guerra-russia-ucraina-ultime-notizie-22-dicembre_120421284-202602k.shtml |
| TRT Haber | full | 3 | full feed text; full feed text; full | https://www.trthaber.com/haber/ekonomi/yeni-asgari-ucret-belli-oldu-967522.html |
| Taşıma Dünyası | full | 3 | full; full; full | https://www.tasimadunyasi.com/2027-yili-asgari-ucreti-belli-oldu-36-bin-521-tl |
| The Mirror | full | 3 | full; full; full | https://www.mirror.co.uk/news/us-news/spacex-starship-double-catch-texas-38005194 |
| Tolga Özbek | full | 3 | full feed text; full feed text; full feed text | https://tolgaozbek.com/savunma/baykardan-iki-kizilelma-teslimati-daha/ |
| Tourism Today | full | 3 | full; full; full | https://www.tourismtoday.net/turizm-haberleri/destinasyon/expo-antalya-ile-antalyanin-hedefi-12-ay-turizm |
| Transmedya | full | 3 | full; full; full | https://www.transmedya.com/dkv-mobility-cevre-konusunda-en-iyiler-arasinda |
| TrendBasket | full | 3 | full; full; full | https://trendbasket.net/clippersa-indiana-darbesi/ |
| Turizm Ajansı | full | 3 | full; full; full | http://www.turizmajansi.com/haber/yilbasinda-5-5-milyon-ingiliz-yola-cikiyor-h75178 |
| Turizm Aktüel | full | 3 | full; full; full | https://www.turizmaktuel.com/haber/turizmde-dunya-dorduncusuyuz-peki-kruvaziyerde-neden-ilk-10-da-bile-yokuz |
| Turizm Gazetesi | full | 3 | full feed text; full feed text; full feed text | https://www.turizmgazetesi.com/haber/mega-kruvaziyer-gemileri-nereye-yanasacak/96372 |
| Turizm Güncel | full | 3 | full; full; full | https://www.turizmguncel.com/haber/2027-yili-asgari-ucret-belli-oldu-en-dusuk-maas-ne-kadar-olacak |
| Turizm Günlüğü | full | 3 | full feed text; full feed text; full feed text | https://www.turizmgunlugu.com/2026/12/22/tatilden-yeni-bir-yetenekle-donmek-isteyenlere-10-ulke-10-beceri/ |
| Türkiye Yapay Zekâ İnisiyatifi | full | 3 | full feed text; full feed text; full feed text | https://turkiye.ai/112-trai-meet-upta-yapay-zeka-kuantum-ve-siber-guvenligi-konustuk/ |
| Webrazzi | full | 3 | full feed text; full feed text; full feed text | https://webrazzi.com/2026/12/22/paribu-art-in-yapay-zeka-destekli-yaratici-uretim-surecleri-webrazzi-sessions-b |
| Webtekno | full | 3 | full feed text; full feed text; full feed text | https://www.webtekno.com/kendi-uygulamalarinizi-kendiniz-kodladiginiz-violet-phone-h231043.html |
| Yeni Bakış | full | 3 | full; full; full | https://yenibakisgazetesi.com/turkiyede-yeni-asgari-ucretin-yuzde-30-artisla-36-bin-521-tl/ |
| Yeni Şafak | full | 3 | full; full; full | https://www.yenisafak.com/gundem/15-yil-hapis-cezasi-bulunan-firari-yakayi-ele-verdi-4885271 |
| Yenidüzen | full | 3 | full; full; full | https://www.yeniduzen.com/holguinin-erhurmana-destegi-baskanlik-sarayini-rahatsiz-etti-203037h.htm |
| YetkinReport | full | 3 | full; full; full | https://yetkinreport.com/2026/12/22/asgari-ucret-36-521-lira-hukumet-30un-uzerine-cikmadi/ |
| Yeşil Ekonomi | full | 3 | full; full; full | https://yesilekonomi.com/garanti-bbva-ilk-surdurulebilir-mevduat-islemini-gerceklestirdi/ |
| Yeşil Gazete | full | 3 | full; full; full | https://yesilgazete.org/cop31in-ardindan-uygulama-copunda-uygulanamayanlar/ |
| ZDF | full | 3 | full; full; full | https://www.zdfheute.de/politik/deutschland/afd-verbot-merz-politikwissenschaftler-100.html |
| bianet | full | 3 | full feed text; full feed text; full feed text | https://bianet.org/haber/claudia-sheinbaum-kubanin-gelecegini-belirleyecek-olanlar-kubalilardir-326554 |
| egirişim | full | 3 | full; full; full | https://egirisim.com/2026/12/22/lojistikten-ev-islerine-kadar-robotik-sistemler-gelistiren-girisim-x-square/ |
| franceinfo | full | 3 | full; full; full | https://www.franceinfo.fr/economie/votre-argent/une-mesure-de-bon-sens-on-vous-explique-pourquoi-il-est-recommande-de-garder-un-peu-d-argent- |
| infoLibre | full | 3 | full; full; full | https://www.infolibre.es/politica/pedro-rollan-sera-presidente-senado-cayetana-alvarez-toledo-presidira-congreso_1_2243120.html |
| n-tv | full | 3 | full; full; full | https://www.n-tv.de/wissen/SpaceX-gelingt-beim-16-Starship-Testflug-Meilenstein-id31673582.html |
| tagesschau | full | 3 | full; full; full | https://www.tagesschau.de/inland/innenpolitik/afd-verbotsverfahren-merz-bund-laender-100.html |
| İklim Haber | full | 3 | full; full; full | https://www.iklimhaber.org/iklim-krizinde-zaman-daraliyor-alisilmis-yontemler-artik-yetmiyor/ |

COUNTS {'full': 168, 'refused': 17, 'paywalled': 16, 'feed-unreachable': 10, 'summary': 8, 'error': 2} outlets 221

GOOGLE_NEWS_NOT_PROBED 52 AFP, Akşam, Alem, Anadolu Ajansı, Artful Living, BBC Türkçe, Beyazperde, Bigpara, C4Defence, CHIP Online, DHA, Defence Turkey, Dijital Gündem, Diken, Dolubatarya, Döviz.com, Euronews Türkçe, Fanatik, Forbes, Fotomaç, Fotospor, Haber7, Halk TV, Independent Türkçe, Matriks, Medimagazin, Milliyet, Odatv, Onedio, Otomobil Gazetesi, Oyungezer, ParaAnaliz, Pazarlamasyon, Perakende.org, Platin, Posta, Sabah, Snob Magazin, Sporx, Swipeline, Sözcü, T24, TRT Haber, TRT Spor, The Brand Age, The Economist, Uzmanpara, Vogue Türkiye, Webtekno, Yeni Şafak, İHA, Şamdan Plus
