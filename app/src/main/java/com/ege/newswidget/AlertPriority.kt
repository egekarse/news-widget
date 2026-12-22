package com.ege.newswidget

/** An interrupt needs stronger evidence than a high position in the feed or the daily digest. */
internal object AlertPriority {
    private val indirect = Regex(
        """iddia|tahmin|beklenti|bekleniyor|olabilir|olasılı|tatbikat|senaryo|yıl dönümü|yıldönümü|""" +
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
            """(?:asgari ücret|en düşük emekli maaşı).{0,42}(?:lira oldu|liraya yükseldi|olarak belirlendi)|""" +
            """(?:genel seçim|cumhurbaşkanlığı seçimi|başkanlık seçimi|referandum).{0,45}(?:kazandı|sonuçlandı|kesinleşti)|""" +
            """(?:cumhurbaşkanı|başbakan|hükümet)\b.{0,32}(?:istifa etti|görevden alındı|hayatını kaybetti)|""" +
            """(?:ticaret anlaşması|made in eu|gümrük birliği|ab üyelik).{0,40}(?:askıya alındı|iptal edildi|yürürlüğe girdi)|""" +
            """(?:central bank|fed\b|ecb\b).{0,32}(?:cuts|raises|holds) (?:interest )?rates"""
    )
    private val major = Regex(
        """(?:tbmm|meclis genel kurulu|anayasa mahkemesi|ysk|bm güvenlik konseyi).{0,60}(?:kabul edildi|iptal etti|karar verdi|onayladı)|""" +
            """erken seçim kararı|yaptırım paketi|anayasa değişikliği|askeri harekât|sınır ötesi operasyon|""" +
            """(?:yolcu uçağı|helikopter) düştü|(?:hava|füze) saldırısı|(?:can kaybı|ölü sayısı).{0,24}yükseldi|""" +
            """(?:[1-9]\d+ kişi (?:öldü|hayatını kaybetti))|(?:başkent|ülke geneli).{0,24}(?:patlama|alarm)|""" +
            """(?:election results|resigns|missile strike|plane crash|wins election)"""
    )

    // Sudden disasters with many people at risk. They are not on a fixed calendar like decisions, so they
    // need their own words. Each part names the event itself, not a later update about it.
    private val disasterWords = Regex(
        """(?:(?<!\p{L})(?:bina|apartman|köprü|baraj|cami|okul|otel|avm)(?:sı|si|su|sü|ı|i|lar|ler)?(?!\p{L})|istinat duvarı|maden ocağı).{0,24}(?:çöktü|yıkıldı)|""" +
            """göçük (?:meydana geldi|oluştu)|enkaz altında kal|""" +
            """(?:maden ocağında|madende|rafineride|limanda|tersanede).{0,30}(?:patlama|yangın|grizu|göçük)|""" +
            """(?:fabrikada|tesiste).{0,30}patlama|""" +
            """tren kazası|(?:yolcu treni|hızlı tren|tren).{0,20}(?:raydan çıktı|çarpıştı|devrildi)|""" +
            """yolcu otobüsü.{0,24}(?:devrildi|şarampole|uçuruma)|""" +
            """(?:feribot|yolcu gemisi|gemi|yolcu teknesi|tekne).{0,20}(?:battı|alabora)|""" +
            """(?<!\p{L})(?:heyelan|sel|çığ|hortum)(?:da|de|ta|te|ın|in|a|e)?(?!\p{L}).{0,40}(?:hayatını kaybetti|öldü|kayıp|enkaz|altında kaldı)|""" +
            """(?:building|bridge|dam) collapsed|(?:building|bridge|dam|mine) collapse|mine explosion|train (?:crash|derailed)|""" +
            """ferry (?:sank|capsized)|landslide"""
    )

    fun disaster(title: String) = disasterWords.containsMatchIn(Breaking.norm(title))

    fun decisive(title: String): Boolean {
        val text = Breaking.norm(title)
        return !indirect.containsMatchIn(text) &&
            (Gundem.largeQuake.containsMatchIn(text) || emergency.containsMatchIn(text) || decision.containsMatchIn(text))
    }

    private val danger = Regex("saldırı|patlama|tahliye|deprem|can kaybı|hayatını kaybetti|kişi öldü|uçağı düştü|helikopter düştü|strike|crash|earthquake|evacuation")

    fun isCritical(title: String) = decisive(title) || danger.containsMatchIn(Breaking.norm(title))

    fun select(group: List<Article>, front: Set<String>, settings: AppSettings, now: Long, language: String): List<Article> {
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

        // Broader events need front-page placement, breadth and more than one wire headline.
        val required = when (settings.sensitivity) {
            Sensitivity.LOW -> threshold
            Sensitivity.NORMAL -> 3
            Sensitivity.HIGH -> 2
        }
        if (Gundem.sourceCount(reports) < required) return emptyList()
        // A late Google News edition should not block independent urgent reports.
        val leading = reports.any { it.link in front }
        if (!leading && (settings.sensitivity == Sensitivity.LOW ||
                Gundem.sourceCount(reports.filter { Breaking.isMarked(it.title) }) < 2)) return emptyList()
        if (reports.map { Breaking.words(Breaking.cleanTitle(it.title)) }.distinct().size < 2) return emptyList()
        val significant = reports.filter { decisive(it.title) || major.containsMatchIn(Breaking.norm(it.title)) || disaster(it.title) }
        if (Gundem.sourceCount(significant) >= (if (leading) 2 else 3)) return significant
        // Do not make overseas editions depend solely on Turkish and English vocabulary.
        if (leading && language != "tr" && language != "en" && Gundem.sourceCount(reports.filter { Breaking.isMarked(it.title) }) >= 2)
            return reports
        return emptyList()
    }
}
