package com.ege.newswidget

/** An interrupt needs stronger evidence than a high position in the feed or the daily digest. */
internal object AlertPriority {
    private val indirect = Regex(
        """iddia|tahmin|beklenti|bekleniyor|(?<!\p{L})olabilir|olasılı|tatbikat|senaryo|yıl dönümü|yıldönümü|""" +
            """geçen (?:yıl|hafta)|geçtiğimiz|anı kamerada|görüntüleri|kameraya yansıdı|uzman|yalanladı|asılsız|ihtimali|yorumladı|""" +
            """(?:arama kurtarma|kurtarma çalışmaları|hasar tespit).{0,32}(?:sürüyor|devam ediyor|tamamlandı)|""" +
            """deprem(?:i|in)? (?:anı|bilançosu|ile ilgili|hakkında)|deprem.{0,38}(?:ilk açıklama|geçmiş olsun|son durum)|""" +
            """(?:deprem|saldırı|patlama)(?:in|nın|nin)? (?:ardından|sonrası|üzerinden)|""" +
            """\b(?:could|may|expected|rumou?r|drill|anniversary|forecast|after)\b"""
    )
    private val emergency = Regex(
        """tsunami (?:uyarısı|alarmı)|(?:acil |zorunlu )?tahliye (?:emri|çağrısı)|hava sahası.{0,18}kapatıldı|""" +
            """(?:ohal|olağanüstü hal|seferberlik|savaş|salgın) ilan (?:edildi|etti)|darbe girişimi|""" +
            """terör saldırısı(?:$|[!:,]| düzenlendi| gerçekleşti)|geniş çaplı saldırı başlat|""" +
            """(?:ateşkes|barış anlaşması) (?:ilan edildi|sağlandı|başladı|yürürlüğe girdi|imzalandı)|""" +
            """tsunami warning|evacuation order|airspace closed|state of emergency declared|ceasefire (?:agreed|begins)|""" +
            """(?:magnitude )?[5-9][.,]\d(?:-magnitude)? earthquake"""
    )
    private val decision = Regex(
        """(?:(?:tcmb|merkez bankası|fed\b|ecb\b).{0,24}faiz|politika faiz).{0,32}(?:sabit tuttu|indirdi|artırdı|düşürdü)\b|""" +
            // The announced figure, not a demand, a forecast or the date of the meeting.
            """(?:asgari ücret\p{L}*|en düşük emekli maaşı|(?:memur|emekli) maaş\p{L}*|(?:memur|emekli) zamm\p{L}*)""" +
            """(?:(?!talep|talebi|teklif|beklenti|kulis|tahmin|olmal|olacak|olabilir|iddia|anket|ne kadar|kaç|ne zaman)[^.?]){0,60}?""" +
            """(?:lira oldu|liraya yükseldi|olarak belirlendi|belli oldu|a[çc][ıi]kland[ıi]\b|a[çc][ıi]klad[ıi]\b|""" +
            """(?:net|brüt)\s*[\d.,]+(?:\s*bin)?(?:\s*[\d.,]+)?\s*(?:tl|lira)\b)|""" +
            """(?:genel seçim|cumhurbaşkanlığı seçimi|başkanlık seçimi|referandum).{0,45}(?:kazandı|sonuçlandı|kesinleşti)|""" +
            """(?:cumhurbaşkanı|başbakan|hükümet)\b.{0,32}(?:istifa etti|görevden alındı|hayatını kaybetti)|""" +
            // The minister is the subject, not someone a minister announced ("Bakan X: müdür görevden alındı").
            """(?<!\p{L})bakan(?:ı)?(?!\p{L})(?! yardımcı)(?:(?!müdür|vali|kaymakam|başhekim|rektör|başkan)[^:]){0,40}""" +
            """(?:istifa etti|görevden alındı)(?!\p{L})|""" +
            """(?:ticaret anlaşması|made in eu|gümrük birliği|ab üyelik).{0,40}(?:askıya alındı|iptal edildi|yürürlüğe girdi)|""" +
            """(?:central bank|fed\b|ecb\b).{0,32}(?:cuts|raises|holds) (?:interest )?rates"""
    )
    internal val major = Regex(
        """(?:tbmm|meclis genel kurulu|anayasa mahkemesi|ysk|bm güvenlik konseyi).{0,60}(?:kabul edildi|iptal etti|karar verdi|onayladı)|""" +
            """erken seçim kararı|yaptırım paketi|anayasa değişikliği|askeri harekât|sınır ötesi operasyon|""" +
            """(?:uçağı|uçak|helikopteri?|jeti?) düştü|(?:uçağı|uçak).{0,40}(?:pistten çıktı|kaza kırıma uğradı|gövde üstü)|""" +
            """acil iniş.{0,40}(?:yangın|alev|duman|motor arızası|bomba)|(?:yangın|alev|duman|motor arızası|bomba ihbarı).{0,40}acil iniş|(?:hava|füze) saldırısı|(?:can kaybı|ölü sayısı).{0,24}yükseldi|""" +
            """(?:[1-9]\d+ kişi (?:öldü|hayatını kaybetti))|(?:başkent|ülke geneli).{0,24}(?:patlama|alarm)|""" +
            """(?:election results|resigns|missile strike|plane crash|wins election)"""
    )

    // Sudden disasters with many people at risk. They are not on a fixed calendar like decisions, so they
    // need their own words. Each part names the event itself, not a later update about it.
    private val disasterWords = Regex(
        """(?:(?<!\p{L})(?:bina|apartman|köprü|baraj|cami|okul|otel|avm)(?:sı|si|su|sü|ı|i|lar|ler)?(?!\p{L})|istinat duvarı|maden ocağı).{0,24}(?:çöktü|yıkıldı|devrildi)|""" +
            """göçük (?:meydana geldi|oluştu)|enkaz altında kal|""" +
            """(?:maden ocağında|madende|rafineride|limanda|tersanede).{0,30}(?:patlama|yangın|grizu|göçük)|""" +
            """(?:fabrikada|tesiste).{0,30}patlama|""" +
            """(?:doğal ?gaz|tüp|kazan) patlaması|(?:binada|apartmanda|evde|restoranda|iş yerinde).{0,20}patlama|""" +
            """maden kazası|maden ocağında.{0,30}mahsur|""" +
            """yangın(?:da|ında)?.{0,40}(?:hayatını kaybetti|öldü|can kaybı)|""" +
            """zincirleme kaza|(?:(?<!\p{L})tır(?!\p{L})|kamyon|akaryakıt tankeri).{0,30}(?:kaza|çarpış|devril|daldı)|""" +
            """kaza.{0,50}""" + "(?:[3-9]|[1-9]\\d+|üç|dört|beş|altı|yedi|sekiz|dokuz|on)" + """ kişi (?:öldü|hayatını kaybetti)|""" +
            """tren kazası|(?:yolcu treni|hızlı tren|tren).{0,20}(?:raydan çıktı|çarpıştı|devrildi)|""" +
            """yolcu otobüsü.{0,24}(?:devrildi|şarampole|uçuruma)|""" +
            """(?:feribot|yolcu gemisi|gemi|yolcu teknesi|tekne).{0,20}(?:battı|alabora)|""" +
            """(?<!\p{L})(?:heyelan|sel|çığ|hortum)(?:da|de|ta|te|ın|in|a|e)?(?!\p{L}).{0,40}(?:hayatını kaybetti|öldü|kayıp|enkaz|altında kaldı)|""" +
            """(?:building|bridge|dam) collapsed|(?:building|bridge|dam|mine) collapse|mine explosion|train (?:crash|derailed)|""" +
            """ferry (?:sank|capsized)|landslide"""
    )

    // A flood or storm that has happened and put people at risk: stranded or rescued, homes under water, evacuated
    // (Ege, Dec 27: the Antalya flood). Streets "turning into lakes" alone is an ordinary rainy day, and a forecast
    // or a coloured warning is not an event.
    private val weatherHit = Regex(
        """(?<!\p{L})(?:sağanak|sel|seller|selde|sele|taşkın|su baskın\p{L}*|fırtına|hortum|dolu|yağış|yağmur)(?!\p{L}).{0,70}""" +
            """(?:mahsur kal|kurtarıldı|tahliye|ev(?:ler)?(?:i|ini)?(?: ve \p{L}+)? su bas|iş yerlerini su bas|sular altında kal|""" +
            """araçlar(?:ı)? (?:suya gömül|sular altında|suyun içinde kal|sürüklen)|hayatını kaybet|öldü|kayıp)"""
    )
    private val forecast = Regex("""bekleniyor|geliyor|kodlu|tahmin|hava nasıl|olacak|uyarısı yap|uyardı(?!ğı)|uyarıyor""")
    internal fun weatherDisaster(title: String) = Breaking.norm(title).let { weatherHit.containsMatchIn(it) && !forecast.containsMatchIn(it) }

    fun disaster(title: String) = disasterWords.containsMatchIn(Breaking.norm(title)) || weatherDisaster(title)

    // Money matters that reach nearly every household. Statements and plans count here, not only decisions.
    internal val publicTopic = Regex(
        """asgari ücret|emekli maaş|memur maaş|en düşük emekli|vergi|enflasyon|(?:faiz|politika faizi) karar|""" +
            """(?:akaryakıt|benzin|motorin|doğal ?gaz|elektrik|köprü ve otoyol)(?:\p{L}*)? (?:zam|indirim)"""
    )

    private val count = """(?:[2-9]|[1-9]\d+|iki|üç|dört|beş|altı|yedi|sekiz|dokuz|on)"""

    // Events in Türkiye that rarely fit the vocabularies above. Security, public order, transport,
    // utilities and markets; each names the event at a scale that matters beyond one street.
    private val localWords = Regex(
        """orman yangını.{0,60}(?:tahliye|evlere|köye|mahalleye|yerleşim)|""" +
            """(?:köy|köyler|mahalle|mahalleler|site|ilçe|yerleşim yerleri|evler)(?:i|ler)?.{0,30}tahliye edil|""" +
            """(?:okulda|okula|camide|kafede|adliyede|karakola|kalabalığa|düğünde|hastanede).{0,24}silahlı saldırı|""" +
            """silahlı saldırı.{0,50}""" + count + """ kişi (?:öldü|hayatını kaybetti)|rehin (?:alındı|aldı)|rehine|""" +
            """suikast(?:a|ı|e)? (?:uğradı|düzenlendi|girişimi)|suikastte (?:öldü|hayatını kaybetti)|""" +
            """(?:türkiye|ülke) genelinde.{0,40}(?:elektrik|internet|erişim).{0,30}(?:kesinti|kesildi|sorun)|""" +
            """(?:büyük|ülke çapında|ülke genelinde) (?:elektrik|internet) kesintisi|""" +
            """devre kesici|(?:borsa|bist ?100|borsa istanbul).{0,40}(?:sert düş|çöktü|yüzde [5-9]|%\s?[5-9])|""" +
            """(?:dolar|euro|döviz kuru).{0,30}(?:fırladı|sert yükseldi|rekor kırdı|tarihi zirve)|""" +
            """şehit (?:oldu|düştü)|şehidimiz|şehit haberi|sınırda çatışma|""" +
            """havaliman[ıi].{0,30}(?:kapandı|kapatıldı|uçuşa kapat)|uçuşlar (?:iptal edildi|durduruldu)|""" +
            """boğaz.{0,30}(?:gemi trafiğine|trafiğe) kapat|köprü(?:ler)?.{0,20}trafiğe kapat|""" +
            """izdiham|cezaevinde isyan|cezaevi isyanı|""" +
            """toplu zehirlen|kimyasal (?:madde )?sızıntı|(?:amonyak|klor|gaz) sızıntısı.{0,40}tahliye|""" +
            """(?:il genelinde|tüm ilde|[1-9]\d* ilde).{0,40}(?:okullar tatil|eğitime ara)|""" +
            """(?:kar|tipi|fırtına|çığ).{0,40}(?:köy yolu|kara ?yolu|otoyol).{0,20}(?:ulaşıma )?kapan|""" +
            """(?:belediye başkanı|milletvekili|eski bakan)(?! yardımcı).{0,40}gözaltına alındı(?!\p{L})"""
    )

    fun local(title: String) = localWords.containsMatchIn(Breaking.norm(title))

    // A state body's own announcement ("MSB açıkladı: ...", "Dışişleri'nden açıklama"), not the weekly routine briefing.
    private val officialWords = Regex(
        """(?<!\p{L})(?:msb|milli savunma bakanlığı|dışişleri(?: bakanlığı)?|cumhurbaşkanlığı|iletişim başkanlığı|genelkurmay)""" +
            """(?:'|’)?(?:dan|den|tan|ten|nın|nin|ın|in|ı|i)?(?!\p{L}).{0,40}?(?:açıkladı|duyurdu|açıklama|:)"""
    )
    private val routine = Regex("""etkisiz|haftalık|basın bilgilendirme|terörist|kaçak|yakalandı|gözaltı|tatbikat|anma|taziye|kutlama|tebrik""")
    fun official(title: String) = Breaking.norm(title).let { officialWords.containsMatchIn(it) && !routine.containsMatchIn(it) }

    // A regulator's or ministry's own decision that changes something for many people ("BDDK, kredi kartlarında
    // kullanılmayan limitlerin düşürülmesi kararını kaldırdı"), not its statements, plans, drafts or questions about them.
    private val regulator = Regex(
        """(?<!\p{L})(?:bddk|spk|epdk|btk|rtük|rekabet kurumu|gelir idaresi|sgk|ösym|yök|merkez bankası|tcmb|resmi gazete|""" +
            """\p{L}+ bakanlığı)(?:['’]?\p{L}{0,5})?(?!\p{L})"""
    )
    private val publicMatter = Regex(
        """kredi|kart|limit|taksit|mevduat|faiz|vergi|harç|kdv|ötv|zam|fiyat|ücret|emekli|maaş|asgari|kira|konut|""" +
            """akaryakıt|benzin|motorin|elektrik|doğal ?gaz|ilaç|okul|sınav|tatil|ehliyet|pasaport|vize|trafik cezası|""" +
            """sosyal medya|erişim|internet|prim|aidat|yatırımcı|borsa|döviz"""
    )
    private val ruled = Regex(
        """yürürlükten kaldır|kaldırdı|kaldırıldı|yasakladı|yasaklandı|yasak getir|düzenleme|yeni karar|karar(?:ı|ını)? (?:aldı|verdi)|""" +
            """sınır(?:lama)? getir|zorunlu hale|düşürdü|artırdı|indirdi|yükseltti|uzattı|uzatıldı|erteledi|ertelendi|iptal etti|""" +
            """durdurdu|serbest bırak"""
    )
    private val unsettled = Regex(
        """taslak|hazırl|çalışma|gündem|masada|gelecek|getirilecek|edilecek|olacak|planlan|sinyal|iddia|bekleniyor|ne zaman|""" +
            """nasıl|ne olacak|(?<!\p{L})m[iıuü](?!\p{L})|\?"""
    )
    // What a decision did, not that there is one ("yeni düzenleme", "yeni dönem", "yeni karar" alone).
    private val statedDecision = Regex(
        """yürürlükten kaldır|kaldırdı|kaldırıldı|yasakladı|yasaklandı|yasak getir|sınır(?:lama)? getir|zorunlu hale|""" +
            """düşürdü|düşürüldü|artırdı|artırıldı|indirdi|indirildi|yükseltti|uzattı|uzatıldı|erteledi|ertelendi|iptal etti|durdurdu"""
    )

    /** A regulator's decision whose headline says what changed; the alert prefers it to a vague one from the same story. */
    fun statesRegulation(title: String) = regulation(title) && statedDecision.containsMatchIn(Breaking.norm(Breaking.cleanTitle(title)))

    fun regulation(title: String) = Breaking.norm(Breaking.cleanTitle(title)).let {
        regulator.containsMatchIn(it) && publicMatter.containsMatchIn(it) && ruled.containsMatchIn(it) &&
            !unsettled.containsMatchIn(it) && !routine.containsMatchIn(it)
    }

    /** A nationwide outage or a market crash is news, unlike the daily outage notices and market openings. */
    private val beyondFiller = Regex("""(?:türkiye|ülke) genelinde|ülke çapında|devre kesici|sert düş|çöktü""")
    fun overridesFiller(title: String) = beyondFiller.containsMatchIn(Breaking.norm(title))

    fun decisive(title: String): Boolean {
        val text = Breaking.norm(title)
        return !indirect.containsMatchIn(text) && !text.trimEnd().endsWith("?") &&
            (Gundem.largeQuake.containsMatchIn(text) || emergency.containsMatchIn(text) || decision.containsMatchIn(text))
    }

    private val danger = Regex("saldırı|patlama|tahliye|deprem|can kaybı|hayatını kaybetti|kişi öldü|uçağı düştü|helikopter düştü|strike|crash|earthquake|evacuation")

    fun isCritical(title: String) = decisive(title) || danger.containsMatchIn(Breaking.norm(title))

    // The headline itself says that it reaches millions ("8,6 milyon kişinin kimliği").
    private val millions = Regex("""milyon\p{L}* (?:\p{L}+ ){0,3}(?:kişi|vatandaş|ilgilendir)""")
    private const val WIDE_OUTLETS = 5
    private const val NAMED_OUTLETS = 4
    private const val BURST_OUTLETS = 6
    private val statement = Regex("""^[^:]{0,45}?\p{Lu}\p{L}+["”’']?\s*:""")
    private val meeting = Regex("""(?:kabul etti|görüştü|bir araya geldi|ziyaret etti|telefonda görüş)""")
    private fun talk(line: String) = statement.containsMatchIn(line) || Digest.reaction(line) || meeting.containsMatchIn(Breaking.norm(line))

    fun select(group: List<Article>, front: Set<String>, settings: AppSettings, now: Long, language: String,
               awake: Boolean = true): List<Article> {
        if (group.size == 1 && (!settings.singleBreaking || !Breaking.isMarked(group.first().title))) return emptyList()
        val reports = group.filter {
            val title = Breaking.cleanTitle(it.title)
            Breaking.usableLine(title) && (!indirect.containsMatchIn(Breaking.norm(title)) || disaster(title)) &&
                Classify.of(it) == null && Gundem.sourceKey(it).isNotEmpty()
        }
        val confirmed = reports.filter { decisive(it.title) }
        val count = Gundem.sourceCount(confirmed)
        val threshold = settings.sensitivity.outlets
        if (count >= (if (settings.sensitivity == Sensitivity.LOW) threshold else 2)) return confirmed
        if (settings.singleBreaking && count == 1 && Gundem.sourceCount(group) == 1 &&
            confirmed.any { Breaking.isMarked(it.title) && now - it.time <= 40 * 60_000L }) return confirmed

        // An official announcement, or a regulator's decision for the public, that three outlets carry within half an hour needn't wait for Google's front page.
        // A long or labelled headline still counts as one of the three; the alert uses a usable one.
        val announced = group.filter { (official(it.title) || regulation(it.title)) && now - it.time in 0..30 * 60_000L && Gundem.sourceKey(it).isNotEmpty() }
        if (Gundem.sourceCount(announced) >= 3 && reports.any { it in announced } &&
            announced.map { Breaking.words(Breaking.cleanTitle(it.title)) }.distinct().size >= 2)
            return reports.filter { it in announced } + announced.filterNot { it in reports }
        // Broader events need front-page placement, breadth and more than one wire headline.
        val required = when (settings.sensitivity) {
            Sensitivity.LOW -> threshold
            Sensitivity.NORMAL -> 3
            Sensitivity.HIGH -> 2
        }
        if (Gundem.sourceCount(reports) < required) return emptyList()
        val significant = reports.filter {
            decisive(it.title) || major.containsMatchIn(Breaking.norm(it.title)) || disaster(it.title) || local(it.title)
        }
        // Google's front page can be hours behind the outlets (Ege, Dec 28: the attack on Cuba never led it, the collapse in
        // Esenyurt did four hours later). Three ways without it, by day only: a story noted at night is lost to the morning's
        // Öne çıkan, so there the stricter rules below decide alone.
        if (awake && settings.sensitivity != Sensitivity.LOW) {
            // A disaster or another event that the words above name, told by several outlets in different headlines.
            if (Gundem.sourceCount(significant) >= NAMED_OUTLETS &&
                significant.map { Breaking.words(Breaking.cleanTitle(it.title)) }.distinct().size >= 2) return significant
            // Something for every household, or for millions by its own headlines: five outlets (Ege, Dec 29: the ID cards).
            if (Gundem.sourceCount(reports) >= WIDE_OUTLETS &&
                Gundem.sourceCount(reports.filter { a -> Breaking.norm(a.title).let { publicTopic.containsMatchIn(it) || millions.containsMatchIn(it) } }) >= 2 &&
                reports.map { Breaking.words(Breaking.cleanTitle(it.title)) }.distinct().size >= 3) return reports
            // Whatever it is about: six outlets within half an hour, in their own words, two of them calling it breaking.
            // A speech or a visit reaches as many, so what someone said, answered or whom they met must not be most of it.
            val burst = reports.maxOf { a -> Gundem.sourceCount(reports.filter { it.time - a.time in 0..30 * 60_000L }) }
            if (burst >= BURST_OUTLETS && Gundem.sourceCount(reports.filter { Breaking.isMarked(it.title) }) >= 2 &&
                reports.map { Breaking.words(Breaking.cleanTitle(it.title)) }.distinct().size >= 3 &&
                reports.count { talk(Breaking.cleanTitle(it.title)) } * 2 < reports.size) return reports
        }
        // A late Google News edition should not block independent urgent reports.
        val leading = reports.any { it.link in front }
        if (!leading && (settings.sensitivity == Sensitivity.LOW ||
                Gundem.sourceCount(reports.filter { Breaking.isMarked(it.title) }) < 2)) return emptyList()
        if (reports.map { Breaking.words(Breaking.cleanTitle(it.title)) }.distinct().size < 2) return emptyList()
        if (Gundem.sourceCount(significant) >= (if (leading) 2 else 3)) return significant
        // Like Google News and Bundle, a story that many outlets carry within the hour is news whatever it is
        // about: front page, several outlets (4 on Normal) and either two breaking labels, two more outlets,
        // or a subject that touches everyone's budget. Words never decide this on their own.
        if (leading && Gundem.sourceCount(reports) >= threshold) {
            val labelled = Gundem.sourceCount(reports.filter { Breaking.isMarked(it.title) })
            val everyday = Gundem.sourceCount(reports.filter { publicTopic.containsMatchIn(Breaking.norm(it.title)) })
            if (labelled >= 2 || Gundem.sourceCount(reports) >= threshold + 2 || everyday >= 2) return reports
        }
        // Do not make overseas editions depend solely on Turkish and English vocabulary.
        if (leading && language != "tr" && language != "en" && Gundem.sourceCount(reports.filter { Breaking.isMarked(it.title) }) >= 2)
            return reports
        return emptyList()
    }
}
