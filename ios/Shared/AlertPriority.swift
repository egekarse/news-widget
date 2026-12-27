import Foundation

/// Android's AlertPriority.kt: an interrupt needs stronger evidence than a high place in the feed.
enum AlertPriority {
    private static let indirect = Rx(
        #"iddia|tahmin|beklenti|bekleniyor|olabilir|olasılı|tatbikat|senaryo|yıl dönümü|yıldönümü|"# +
        #"geçen (?:yıl|hafta)|geçtiğimiz|anı kamerada|görüntüleri|kameraya yansıdı|uzman|yalanladı|asılsız|ihtimali|yorumladı|"# +
        #"(?:arama kurtarma|kurtarma çalışmaları|hasar tespit).{0,32}(?:sürüyor|devam ediyor|tamamlandı)|"# +
        #"deprem(?:i|in)? (?:anı|bilançosu|ile ilgili|hakkında)|deprem.{0,38}(?:ilk açıklama|geçmiş olsun|son durum)|"# +
        #"(?:deprem|saldırı|patlama)(?:in|nın|nin)? (?:ardından|sonrası|üzerinden)|"# +
        #"\b(?:could|may|expected|rumou?r|drill|anniversary|forecast|after)\b"#)

    private static let emergency = Rx(
        #"tsunami (?:uyarısı|alarmı)|(?:acil |zorunlu )?tahliye (?:emri|çağrısı)|hava sahası.{0,18}kapatıldı|"# +
        #"(?:ohal|olağanüstü hal|seferberlik|savaş|salgın) ilan (?:edildi|etti)|darbe girişimi|"# +
        #"terör saldırısı(?:$|[!:,]| düzenlendi| gerçekleşti)|geniş çaplı saldırı başlat|"# +
        #"(?:ateşkes|barış anlaşması) (?:ilan edildi|sağlandı|başladı|yürürlüğe girdi|imzalandı)|"# +
        #"tsunami warning|evacuation order|orders? evacuations?|airspace closed|closes? (?:its )?airspace|state of emergency declared|"# +
        #"declares? (?:a )?(?:state of emergency|martial law|war)|coup attempt|"# +
        #"ceasefire (?:agreed|begins|announced|takes effect)|(?:agree|sign)s? (?:to )?(?:a )?(?:ceasefire|peace deal)|"# +
        #"(?:magnitude )?[5-9][.,]\d(?:-magnitude)? earthquake"#)

    private static let decision = Rx(
        #"(?:(?:tcmb|merkez bankası|fed\b|ecb\b).{0,24}faiz|politika faiz).{0,32}(?:sabit tuttu|indirdi|artırdı|düşürdü)\b|"# +
        #"(?:asgari ücret\p{L}*|en düşük emekli maaşı|(?:memur|emekli) maaş\p{L}*|(?:memur|emekli) zamm\p{L}*)"# +
        #"(?:(?!talep|talebi|teklif|beklenti|kulis|tahmin|olmal|olacak|olabilir|iddia|anket|ne kadar|kaç|ne zaman)[^.?]){0,60}?"# +
        #"(?:lira oldu|liraya yükseldi|olarak belirlendi|belli oldu|a[çc][ıi]kland[ıi]\b|a[çc][ıi]klad[ıi]\b|"# +
        #"(?:net|brüt)\s*[\d.,]+(?:\s*bin)?(?:\s*[\d.,]+)?\s*(?:tl|lira)\b)|"# +
        #"(?:genel seçim|cumhurbaşkanlığı seçimi|başkanlık seçimi|referandum).{0,45}(?:kazandı|sonuçlandı|kesinleşti)|"# +
        #"(?:cumhurbaşkanı|başbakan|hükümet)\b.{0,32}(?:istifa etti|görevden alındı|hayatını kaybetti)|"# +
        #"(?<!\p{L})bakan(?:ı)?(?!\p{L})(?! yardımcı)(?:(?!müdür|vali|kaymakam|başhekim|rektör|başkan)[^:]){0,40}"# +
        #"(?:istifa etti|görevden alındı)(?!\p{L})|"# +
        #"(?:ticaret anlaşması|made in eu|gümrük birliği|ab üyelik).{0,40}(?:askıya alındı|iptal edildi|yürürlüğe girdi)|"# +
        #"(?:central bank|fed\b|ecb\b).{0,32}(?:cuts|raises|holds) (?:interest )?rates"#)

    private static let major = Rx(
        #"(?:tbmm|meclis genel kurulu|anayasa mahkemesi|ysk|bm güvenlik konseyi).{0,60}(?:kabul edildi|iptal etti|karar verdi|onayladı)|"# +
        #"erken seçim kararı|yaptırım paketi|anayasa değişikliği|askeri harekât|sınır ötesi operasyon|"# +
        #"(?:uçağı|uçak|helikopteri?|jeti?) düştü|(?:uçağı|uçak).{0,40}(?:pistten çıktı|kaza kırıma uğradı|gövde üstü)|"# +
        #"acil iniş.{0,40}(?:yangın|alev|duman|motor arızası|bomba)|(?:yangın|alev|duman|motor arızası|bomba ihbarı).{0,40}acil iniş|(?:hava|füze) saldırısı|(?:can kaybı|ölü sayısı).{0,24}yükseldi|"# +
        #"(?:[1-9]\d+ kişi (?:öldü|hayatını kaybetti))|(?:başkent|ülke geneli).{0,24}(?:patlama|alarm)|"# +
        #"(?:election results|resigns|missile strike|plane crash|wins (?:the )?(?:presidential |general )?election)|"# +
        #"(?:airstrikes?|air strikes?|missiles?|drones?|bombing|shooting|explosion|blast|crash|fire|floods?).{0,40}kill(?:s|ed)? (?:at least )?\d+|"# +
        #"at least \d+ (?:people )?(?:dead|killed)|death toll rises|assassinat(?:ed|ion)|(?:president|prime minister|pope) .{0,30}(?:dies|dead|ousted|impeached)"#)

    private static let disasterWords = Rx(
        #"(?:(?<!\p{L})(?:bina|apartman|köprü|baraj|cami|okul|otel|avm)(?:sı|si|su|sü|ı|i|lar|ler)?(?!\p{L})|istinat duvarı|maden ocağı).{0,24}(?:çöktü|yıkıldı)|"# +
        #"göçük (?:meydana geldi|oluştu)|enkaz altında kal|"# +
        #"(?:maden ocağında|madende|rafineride|limanda|tersanede).{0,30}(?:patlama|yangın|grizu|göçük)|"# +
        #"(?:fabrikada|tesiste).{0,30}patlama|"# +
        #"(?:doğal ?gaz|tüp|kazan) patlaması|(?:binada|apartmanda|evde|restoranda|iş yerinde).{0,20}patlama|"# +
        #"maden kazası|maden ocağında.{0,30}mahsur|"# +
        #"yangın(?:da|ında)?.{0,40}(?:hayatını kaybetti|öldü|can kaybı)|"# +
        #"zincirleme kaza|(?:(?<!\p{L})tır(?!\p{L})|kamyon|akaryakıt tankeri).{0,30}(?:kaza|çarpış|devril|daldı)|"# +
        #"kaza.{0,50}(?:[3-9]|[1-9]\d+|üç|dört|beş|altı|yedi|sekiz|dokuz|on) kişi (?:öldü|hayatını kaybetti)|"# +
        #"tren kazası|(?:yolcu treni|hızlı tren|tren).{0,20}(?:raydan çıktı|çarpıştı|devrildi)|"# +
        #"yolcu otobüsü.{0,24}(?:devrildi|şarampole|uçuruma)|"# +
        #"(?:feribot|yolcu gemisi|gemi|yolcu teknesi|tekne).{0,20}(?:battı|alabora)|"# +
        #"(?<!\p{L})(?:heyelan|sel|çığ|hortum)(?:da|de|ta|te|ın|in|a|e)?(?!\p{L}).{0,40}(?:hayatını kaybetti|öldü|kayıp|enkaz|altında kaldı)|"# +
        #"(?:building|bridge|dam) collapsed|(?:building|bridge|dam|mine) collapse|mine explosion|train (?:crash|derailed)|"# +
        #"ferry (?:sank|capsized)|landslide"#)

    /// A flood or storm that has happened and put people at risk: stranded or rescued, homes under water, evacuated (Ege, Dec 27:
    /// the Antalya flood). Streets "turning into lakes" alone is an ordinary rainy day, and a forecast or a coloured warning is
    /// not an event.
    private static let weatherHit = Rx(
        #"(?<!\p{L})(?:sağanak|sel|seller|selde|sele|taşkın|su baskın\p{L}*|fırtına|hortum|dolu|yağış|yağmur)(?!\p{L}).{0,70}"# +
        #"(?:mahsur kal|kurtarıldı|tahliye|ev(?:ler)?(?:i|ini)?(?: ve \p{L}+)? su bas|iş yerlerini su bas|sular altında kal|"# +
        #"araçlar(?:ı)? (?:suya gömül|sular altında|suyun içinde kal|sürüklen)|hayatını kaybet|öldü|kayıp)"#)
    private static let forecast = Rx(#"bekleniyor|geliyor|kodlu|tahmin|hava nasıl|olacak|uyarısı yap|uyardı(?!ğı)|uyarıyor"#)

    static func weatherDisaster(_ title: String) -> Bool {
        let text = Breaking.norm(title)
        return weatherHit.matches(text) && !forecast.matches(text)
    }

    private static let count = #"(?:[2-9]|[1-9]\d+|iki|üç|dört|beş|altı|yedi|sekiz|dokuz|on)"#

    private static let localWords = Rx(
        #"orman yangını.{0,60}(?:tahliye|evlere|köye|mahalleye|yerleşim)|"# +
        #"(?:köy|köyler|mahalle|mahalleler|site|ilçe|yerleşim yerleri|evler)(?:i|ler)?.{0,30}tahliye edil|"# +
        #"(?:okulda|okula|camide|kafede|adliyede|karakola|kalabalığa|düğünde|hastanede).{0,24}silahlı saldırı|"# +
        #"silahlı saldırı.{0,50}"# + count + #" kişi (?:öldü|hayatını kaybetti)|rehin (?:alındı|aldı)|rehine|"# +
        #"suikast(?:a|ı|e)? (?:uğradı|düzenlendi|girişimi)|suikastte (?:öldü|hayatını kaybetti)|"# +
        #"(?:türkiye|ülke) genelinde.{0,40}(?:elektrik|internet|erişim).{0,30}(?:kesinti|kesildi|sorun)|"# +
        #"(?:büyük|ülke çapında|ülke genelinde) (?:elektrik|internet) kesintisi|"# +
        #"devre kesici|(?:borsa|bist ?100|borsa istanbul).{0,40}(?:sert düş|çöktü|yüzde [5-9]|%\s?[5-9])|"# +
        #"(?:dolar|euro|döviz kuru).{0,30}(?:fırladı|sert yükseldi|rekor kırdı|tarihi zirve)|"# +
        #"şehit (?:oldu|düştü)|şehidimiz|şehit haberi|sınırda çatışma|"# +
        #"havaliman[ıi].{0,30}(?:kapandı|kapatıldı|uçuşa kapat)|uçuşlar (?:iptal edildi|durduruldu)|"# +
        #"boğaz.{0,30}(?:gemi trafiğine|trafiğe) kapat|köprü(?:ler)?.{0,20}trafiğe kapat|"# +
        #"izdiham|cezaevinde isyan|cezaevi isyanı|"# +
        #"toplu zehirlen|kimyasal (?:madde )?sızıntı|(?:amonyak|klor|gaz) sızıntısı.{0,40}tahliye|"# +
        #"(?:il genelinde|tüm ilde|[1-9]\d* ilde).{0,40}(?:okullar tatil|eğitime ara)|"# +
        #"(?:kar|tipi|fırtına|çığ).{0,40}(?:köy yolu|kara ?yolu|otoyol).{0,20}(?:ulaşıma )?kapan|"# +
        #"(?:belediye başkanı|milletvekili|eski bakan)(?! yardımcı).{0,40}gözaltına alındı(?!\p{L})"#)

    private static let publicTopic = Rx(
        #"asgari ücret|emekli maaş|memur maaş|en düşük emekli|vergi|enflasyon|(?:faiz|politika faizi) karar|"# +
        #"(?:akaryakıt|benzin|motorin|doğal ?gaz|elektrik|köprü ve otoyol)(?:\p{L}*)? (?:zam|indirim)"#)

    /// A state body's own announcement ("MSB açıkladı: ...", "Dışişleri'nden açıklama"), not the weekly routine briefing.
    private static let officialWords = Rx(
        #"(?<!\p{L})(?:msb|milli savunma bakanlığı|dışişleri(?: bakanlığı)?|cumhurbaşkanlığı|iletişim başkanlığı|genelkurmay)"# +
        #"(?:'|’)?(?:dan|den|tan|ten|nın|nin|ın|in|ı|i)?(?!\p{L}).{0,40}?(?:açıkladı|duyurdu|açıklama|:)"#)
    private static let routine = Rx(#"etkisiz|haftalık|basın bilgilendirme|terörist|kaçak|yakalandı|gözaltı|tatbikat|anma|taziye|kutlama|tebrik"#)

    static func official(_ title: String) -> Bool {
        let text = Breaking.norm(title)
        return officialWords.matches(text) && !routine.matches(text)
    }

    /// A regulator's or ministry's own decision that changes something for many people ("BDDK, kredi kartlarında
    /// kullanılmayan limitlerin düşürülmesi kararını kaldırdı"), not its statements, plans, drafts or questions about them.
    private static let regulator = Rx(
        #"(?<!\p{L})(?:bddk|spk|epdk|btk|rtük|rekabet kurumu|gelir idaresi|sgk|ösym|yök|merkez bankası|tcmb|resmi gazete|"# +
        #"\p{L}+ bakanlığı)(?:['’]?\p{L}{0,5})?(?!\p{L})"#)
    private static let publicMatter = Rx(
        #"kredi|kart|limit|taksit|mevduat|faiz|vergi|harç|kdv|ötv|zam|fiyat|ücret|emekli|maaş|asgari|kira|konut|"# +
        #"akaryakıt|benzin|motorin|elektrik|doğal ?gaz|ilaç|okul|sınav|tatil|ehliyet|pasaport|vize|trafik cezası|"# +
        #"sosyal medya|erişim|internet|prim|aidat|yatırımcı|borsa|döviz"#)
    private static let ruled = Rx(
        #"yürürlükten kaldır|kaldırdı|kaldırıldı|yasakladı|yasaklandı|yasak getir|düzenleme|yeni karar|karar(?:ı|ını)? (?:aldı|verdi)|"# +
        #"sınır(?:lama)? getir|zorunlu hale|düşürdü|artırdı|indirdi|yükseltti|uzattı|uzatıldı|erteledi|ertelendi|iptal etti|"# +
        #"durdurdu|serbest bırak"#)
    private static let unsettled = Rx(
        #"taslak|hazırl|çalışma|gündem|masada|gelecek|getirilecek|edilecek|olacak|planlan|sinyal|iddia|bekleniyor|ne zaman|"# +
        #"nasıl|ne olacak|(?<!\p{L})m[iıuü](?!\p{L})|\?"#)
    /// What a decision did, not that there is one ("yeni düzenleme", "yeni dönem", "yeni karar" alone).
    private static let statedDecision = Rx(
        #"yürürlükten kaldır|kaldırdı|kaldırıldı|yasakladı|yasaklandı|yasak getir|sınır(?:lama)? getir|zorunlu hale|"# +
        #"düşürdü|düşürüldü|artırdı|artırıldı|indirdi|indirildi|yükseltti|uzattı|uzatıldı|erteledi|ertelendi|iptal etti|durdurdu"#)

    static func regulation(_ title: String) -> Bool {
        let text = Breaking.norm(Breaking.cleanTitle(title))
        return regulator.matches(text) && publicMatter.matches(text) && ruled.matches(text) &&
            !unsettled.matches(text) && !routine.matches(text)
    }

    /// A regulator's decision whose headline says what changed; the alert prefers it to a vague one from the same story.
    static func statesRegulation(_ title: String) -> Bool {
        regulation(title) && statedDecision.matches(Breaking.norm(Breaking.cleanTitle(title)))
    }

    /// An official announcement, or a regulator's decision for the public, that three outlets carry within half an hour needn't wait for more. A long or labelled
    /// headline still counts as one of the three; the alert uses a usable one.
    static func announced(_ items: [Article], now: Int64 = nowMillis()) -> [Article] {
        let told = items.filter { (official($0.title) || regulation($0.title)) && (0...30 * 60_000).contains(now - $0.time) && !Gundem.sourceKey($0).isEmpty }
        guard Gundem.sourceCount(told) >= 3, Set(told.map { Breaking.words(Breaking.cleanTitle($0.title)) }).count >= 2,
              told.contains(where: { Breaking.usableLine($0.title) && Classify.of($0) == nil }) else { return [] }
        return told
    }

    private static let beyondFiller = Rx(#"(?:türkiye|ülke) genelinde|ülke çapında|devre kesici|sert düş|çöktü"#)

    static func disaster(_ title: String) -> Bool { disasterWords.matches(Breaking.norm(title)) || weatherDisaster(title) }
    static func local(_ title: String) -> Bool { localWords.matches(Breaking.norm(title)) }
    static func overridesFiller(_ title: String) -> Bool { beyondFiller.matches(Breaking.norm(title)) }
    static func publicMoney(_ title: String) -> Bool { publicTopic.matches(Breaking.norm(title)) }

    static func decisive(_ title: String) -> Bool {
        let text = Breaking.norm(title)
        return !indirect.matches(text) && !text.trimmingCharacters(in: .whitespaces).hasSuffix("?") &&
            (Gundem.largeQuake.matches(text) || emergency.matches(text) || decision.matches(text))
    }

    private static let danger = Rx("saldırı|patlama|tahliye|deprem|can kaybı|hayatını kaybetti|kişi öldü|uçağı düştü|helikopter düştü|strike|crash|earthquake|evacuation")

    static func isCritical(_ title: String) -> Bool { decisive(title) || danger.matches(Breaking.norm(title)) }

    /// The reports of a story that justify an alert, or none. `front` holds the links of Google's first stories.
    static func select(_ group: [Article], front: Set<String>, _ s: AppSettings, now: Int64 = nowMillis()) -> [Article] {
        if group.count == 1 && (!s.singleBreaking || !Breaking.isMarked(group[0].title)) { return [] }
        func forms(_ list: [Article]) -> Int { Set(list.map { Breaking.words(Breaking.cleanTitle($0.title)) }).count }
        func outlets(_ list: [Article], _ fits: (Article) -> Bool = { _ in true }) -> Int { Gundem.sourceCount(list.filter(fits)) }
        let reports = group.filter { a in
            let title = Breaking.cleanTitle(a.title)
            return Breaking.usableLine(title) && (!indirect.matches(Breaking.norm(title)) || disaster(title)) &&
                Classify.of(a) == nil && !Gundem.sourceKey(a).isEmpty
        }
        let confirmed = reports.filter { decisive($0.title) }
        let threshold = s.sensitivity.outlets
        if outlets(confirmed) >= (s.sensitivity == .low ? threshold : 2) { return confirmed }
        if s.singleBreaking, outlets(confirmed) == 1, outlets(group) == 1,
           confirmed.contains(where: { Breaking.isMarked($0.title) && now - $0.time <= 40 * 60_000 }) { return confirmed }

        // An official announcement or a regulator's decision needn't wait for Google's front page.
        let told = announced(group, now: now)
        if !told.isEmpty, reports.contains(where: told.contains) { return reports.filter(told.contains) + told.filter { !reports.contains($0) } }

        // Broader events need front-page placement, breadth and more than one wire headline.
        let required = switch s.sensitivity { case .low: threshold; case .normal: 3; case .high: 2 }
        if outlets(reports) < required { return [] }
        // A late Google News edition should not block independent urgent reports.
        let leading = reports.contains { front.contains($0.link) }
        let labelled = outlets(reports) { Breaking.isMarked($0.title) }
        if !leading && (s.sensitivity == .low || labelled < 2) { return [] }
        if forms(reports) < 2 { return [] }
        let significant = reports.filter { decisive($0.title) || major.matches(Breaking.norm($0.title)) || disaster($0.title) || local($0.title) }
        if outlets(significant) >= (leading ? 2 : 3) { return significant }
        // A story that many outlets carry within the hour is news whatever it is about: front page, several outlets and either
        // two breaking labels, two more outlets, or a subject that touches everyone's budget.
        if leading, outlets(reports) >= threshold,
           labelled >= 2 || outlets(reports) >= threshold + 2 || outlets(reports, { publicMoney($0.title) }) >= 2 { return reports }
        return []
    }

    /// The stories worth an alert among the front page and the outlets' own news, the most pressing first (Breaking.kt's
    /// candidates and the order of its worker). iOS lets more time pass between two looks than Android, so an hour and a half counts.
    static func candidates(top: [Article], outlets: [Article], _ s: AppSettings, now: Int64 = nowMillis(), interests: Interests = Interests()) -> [Story] {
        let filter = StoryFilter(s)
        let front = Set(top.prefix(s.sensitivity == .low ? 6 : 10).map(\.link))
        let eligible = Feeds.distinctByLink(top + outlets).filter { a in
            (now - 90 * 60_000...now + 5 * 60_000).contains(a.time) && !a.link.isEmpty && filter.shows(a) &&
                !Classify.hidden(a, topics: s.filterTopics) && !Gundem.isFiller(Breaking.cleanTitle(a.title))
        }
        let picked = Breaking.cluster(eligible, keepAll: true).compactMap { group -> Story? in
            let chosen = select(group, front: front, s, now: now).sorted { $0.time > $1.time }
            guard let lead = chosen.first else { return nil }
            // Something the reader would rather not see still comes when it is critical or everywhere.
            let wanted = !s.personalize || interests.score(lead) > -2 || Gundem.sourceCount(chosen) > s.sensitivity.outlets ||
                chosen.contains { isCritical($0.title) }
            return wanted ? Story(items: chosen) : nil
        }
        func rank(_ st: Story) -> [Double] {
            func has(_ fits: (String) -> Bool) -> Double { st.items.contains { fits($0.title) } ? 1 : 0 }
            return [has(decisive), has(isCritical), min(2, max(-2, interests.score(st.lead))), has(Gundem.highImpact),
                    Double(min(4, Gundem.sourceCount(st.items))), Double(st.lead.time)]
        }
        return picked.map { (rank($0), $0) }.sorted { $1.0.lexicographicallyPrecedes($0.0) }.map(\.1)
    }
}
