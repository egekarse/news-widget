import Foundation

/// Android's Gundem.kt: picks the day's important stories.
enum Gundem {
    private static let filler = Rx(
        #"(kılavuz|tercih (işlemleri|ekranı|nasıl)|nasıl (yapılır|başvurulur|alınır|izlenir)|ne zaman (açıklanacak|yatacak|başlıyor|bitiyor)|"# +
        #"saat kaçta|hangi kanalda|canlı izle|şifresiz|burç|namaz vakt|ezan vakt|imsakiye|iftar vakt|sahur vakt|çekiliş sonuç|"# +
        #"milli piyango|şans topu|sayısal loto|on numara|süper loto|nöbetçi eczane|elektrik kesinti|su kesinti|kimdir|kaç yaşında|"# +
        #"nereli|evli mi|yeni bölüm|fragman|reyting|ne demek|anlamı ne|tarifi|puan durumu|başvuru şart|açıklandı mı|maç özeti|"# +
        #"hangi gün|tatil mi|güncel liste|borsa güne|döviz fiyatları|altın fiyatları|döviz kurları|bugün hava nasıl|izle\b|bedava)"#,
        ignoreCase: true)
    /// The same in English: service pieces, shopping and puzzles.
    private static let englishFiller = Rx(
        #"\bhow to (?:watch|stream|get|buy)\b|\bwhere to (?:watch|buy)\b|\blive stream\b|\bwhat time (?:is|does)\b|\bhoroscopes?\b|"# +
        #"\bwordle\b|\bnyt (?:connections|strands|mini)\b|\bconnections hints?\b|\bcrosswords?\b|\bquiz\b|\bpowerball\b|\bmega millions\b|"# +
        #"\b(?:promo|coupon|discount) codes?\b|\bcoupons?\b|\bbest .{0,40}\bdeals?\b|\b(?:prime day|black friday|cyber monday)\b|\bdeals? of the (?:day|week)\b|"# +
        #"\bgift (?:guide|ideas)\b|\bon sale\b.{0,20}\$|\b\d+% off\b|\bphotos of the (?:day|week)\b|\bsponsored\b|\bnewsletter\b|\bpodcast:"#,
        ignoreCase: true)
    private static let question = Rx(#"\b(mi|mı|mu|mü|nedir|kimdir|nerede|kaç)\b[^.!]*\?\s*$"#, ignoreCase: true)
    private static let seoTail = Rx(#"son dakika\W*$|\|\|"#, ignoreCase: true)

    /// Search bait and service pieces rather than news.
    static func isFiller(_ title: String) -> Bool {
        var letters = 0, upper = 0
        for c in title where c.isLetter {
            letters += 1
            if c.isUppercase { upper += 1 }
        }
        let shouting = letters > 14 && Double(upper) > Double(letters) * 0.6
        if AlertPriority.overridesFiller(title) { return false }
        return shouting || filler.matches(title) || englishFiller.matches(title) || question.matches(title) || seoTail.matches(title)
    }

    private static let bait = Rx(#"inanamayacaksınız|şoke etti|herkes bunu konuşuyor|bakın (ne|kim)|bunu (yapan|duyan)|işte (o|detaylar)|ortalık karıştı|görenler|ağızları açık|nefesler tutuldu|şok gelişme|yer yerinden|[!?]{2,}"#, ignoreCase: true)
    private static let impact = Rx(#"kredi kartı.*(yapılandır|düzenleme)|vergi sistemi|yaptırım paketi|faiz karar|politika faiz|merkez bankası|asgari ücret|ateşkes|sıkıyönetim|seçim sonuç|olağanüstü hal|tahliye kararı|tsunami|meclis.*kabul edildi|salgın ilan"#, ignoreCase: true)

    static let largeQuake = Rx(
        #"(?<![\d.:,])[5-9][,.]\d\s*(?:büyüklüğünde|şiddetinde|büyüklüğündeki)\s+(?:bir\s+)?deprem|"# +
        #"deprem(?:in)?\s*[:–-]?\s*(?:büyüklüğü\s*)?[5-9][,.]\d(?![\d.:])"#, ignoreCase: true)
    private static let urgent = Rx(#"acil tahliye|tsunami|darbe girişimi|hava sahası kapatıldı|savaş ilan|afet bölgesi|seferberlik|terör saldırısı|patlama meydana geldi|ceasefire|evacuation order|state of emergency"#, ignoreCase: true)
    private static let decision = Rx(
        #"(?:hava sahası|gemi trafiği|deniz trafiği|sınır kapı).{0,40}(?:kapat|kapan|durdur|yeniden aç)|"# +
        #"(?:zorunluluğu|zorunluluk|düzenleme|yasası|kanunu|yönetmeliği|yasağı) (?:geldi|ertelendi|kaldırıldı|kabul edildi|yürürlüğe girdi)|"# +
        #"(?:müzakere|görüşme|anlaşma|ticaret anlaşması).{0,24}(?:askıya alındı|iptal edildi|yürürlüğe girdi)|"# +
        #"(?:eğitime|öğretime).{0,20}ara verildi|okullar tatil edildi|"# +
        #"(?:faizi|faiz oranı).{0,32}(?:sabit tut|indirdi|artırdı|düşürdü)|"# +
        #"(?:asgari ücret|emekli maaş).{0,40}(?:lira oldu|liraya yüksel|zam yapıldı|belli oldu|açıklandı)|"# +
        #"ateşkes (?:ilan edildi|sağlandı|başladı|yürürlüğe girdi)|tahliye emri|salgın ilan|geniş çaplı saldırı|"# +
        #"airspace closed|interest rates? (?:cut|raised|held)|ceasefire agreed|evacuation order"#, ignoreCase: true)

    static func publicOutcome(_ title: String) -> Bool {
        !title.hasSuffix("?") &&
            (urgent.matches(title) || decision.matches(title) || largeQuake.matches(title) || AlertPriority.disaster(title))
    }
    static func highImpact(_ title: String) -> Bool { impact.matches(title) || publicOutcome(title) }

    private static let indirect = Rx(
        #"(?:detayları(?:nı)?|ayrıntıları(?:nı)?|perde arkasını|toplantıyı|görüşmeyi) (?:paylaştı|anlattı|açıkladı)[.!…]*$|"# +
        #"(?:gördü|beğendi).{0,60}dan istedi[.!…]*$|(?:tarihi belli oldu|ortak çağrı|geri sayım başladı)[.!…]*$"#, ignoreCase: true)

    /// Service and teaser pieces: "...: İşte 2027 tutarları", "269 kalemi tek tek açıkladı", "kimsenin bilmediği detay".
    private static let teaser = Rx(#"(?:^|[:!.,;–-]\s*)işte\b|tek tek (?:açıkladı|anlattı|sıraladı|hesapladı)|kimsenin bilmediği|bilinmeyen (?:detay|ayrıntı)"#, ignoreCase: true)

    static func vague(_ title: String) -> Bool {
        title.count > 110 || bait.matches(title) || indirect.matches(title) || teaser.matches(title) || title.hasSuffix("?")
    }

    private static let englishWords: Set<String> = [
        "the", "has", "have", "been", "is", "are", "was", "were", "of", "and", "to", "in", "for",
        "with", "after", "over", "says", "said", "will", "from", "on", "at", "by", "an", "a", "its", "his", "her", "their",
    ]
    private static let turkishWords: Set<String> = [
        "ve", "ile", "bir", "için", "de", "da", "bu", "şu", "çok", "daha", "en", "gibi", "olarak", "sonra", "önce", "yeni",
    ]
    private static let notLetters = Rx(#"[^\p{L}]+"#)

    /// A line in another language than the edition's, like an outlet's English story in the Türkiye feed.
    static func foreign(_ line: String, _ language: String) -> Bool {
        if language != "tr" { return false }
        let words = notLetters.split(Breaking.norm(line)).filter { !$0.isEmpty }
        return words.filter(englishWords.contains).count >= 2 && !words.contains(where: turkishWords.contains)
    }

    /// Stories without their headlines in another language (the widget).
    static func inLanguage(_ stories: [Story], _ language: String) -> [Story] {
        stories.compactMap { st in
            let items = st.items.filter { !foreign($0.title, language) }
            return items.isEmpty ? nil : Story(items: items)
        }
    }

    /// Publisher names searchable on an ASCII keyboard (Outlet.kt outletQuery).
    static func outletQuery(_ text: String) -> String {
        var out = ""
        for ch in Breaking.norm(text) {
            switch ch {
            case "ç": out.append("c")
            case "ğ": out.append("g")
            case "ı": out.append("i")
            case "ö": out.append("o")
            case "ş": out.append("s")
            case "ü": out.append("u")
            default: if ch.isLetter || ch.isNumber { out.append(ch) }
            }
        }
        return out
    }

    /// Google and the publisher feed can use a brand, an agency abbreviation or a domain.
    static func sourceKey(_ a: Article) -> String {
        var key = outletQuery(a.source)
        if key.hasSuffix("comtr") { key.removeLast(5) }
        if key.hasSuffix("com") { key.removeLast(3) }
        switch key {
        case "anadoluajansi", "aa": return "aa"
        case "demirorenhaberajansi", "dha": return "dha"
        case "ihlashaberajansi", "iha": return "iha"
        default: return key
        }
    }

    static func sourceCount(_ stories: [Article]) -> Int {
        Set(stories.map(sourceKey)).filter { !$0.isEmpty }.count
    }

    /// The headline that says the news best: not vague, not in another language.
    static func headline(_ group: [Article], _ language: String) -> Article? {
        func cost(_ a: Article) -> Int {
            let wrong = (foreign(a.title, language) ? 20 : 0) + (vague(a.title) ? 10 : 0)
            return wrong + (publicOutcome(a.title) ? -4 : 0) + (a.summary.isEmpty ? 1 : 0) +
                (a.time == 0 ? 1 : 0) + (Breaking.cleanTitle(a.title) != a.title ? 2 : 0)
        }
        return group.map { (cost($0), $0) }.min { $0.0 < $1.0 }?.1
    }

    /// The story at the top of a list: the one most outlets wrote about in the last two hours (three at least), else in the
    /// last day (two at least), the newest on a tie. Nil when none qualifies: the list keeps its own first story.
    /// Nobody's reading is counted, so this is never called "most read".
    static func featured(_ stories: [Story], now: Int64 = nowMillis()) -> Story? {
        func pick(_ hours: Int64, atLeast: Int) -> Story? {
            var best: (count: Int, newest: Int64, story: Story)?
            for st in stories where !isFiller(st.lead.title) {
                let count = sourceCount(st.items.filter { $0.time > 0 && $0.time >= now - hours * 3_600_000 })
                let newest = st.items.map(\.time).max() ?? 0
                if count >= atLeast, best.map({ (count, newest) > ($0.count, $0.newest) }) ?? true { best = (count, newest, st) }
            }
            return best?.story
        }
        return pick(2, atLeast: 3) ?? pick(24, atLeast: 2)
    }

    /// Ranks Google's top list (t) together with the country's own outlets (o) into stories.
    static func rank(_ t: [Article], _ o: [Article], now: Int64 = nowMillis(), language: String = "tr") -> [Story] {
        var order: [String: Int] = [:]
        for (i, a) in t.enumerated() where order[a.link] == nil { order[a.link] = i }
        var seen = Set<String>()
        let pool = (t + o).filter { a in
            guard !a.link.isEmpty, seen.insert(a.link).inserted, !isFiller(a.title) else { return false }
            return a.time == 0 || (now - 36 * 3_600_000...now + 900_000).contains(a.time)
        }
        let scored: [(Float, [Article])] = Breaking.cluster(pool, keepAll: true).compactMap { group in
            let sources = sourceCount(group)
            let pos = group.map { order[$0.link] ?? Int.max }.min() ?? Int.max
            if pos >= 12 && sources < 2 { return nil }
            guard let headline = Gundem.headline(group, language) else { return nil }
            let publicInterest = highImpact(headline.title)
            let nicheStory = Classify.of(headline) != nil
            if nicheStory && sources < 4 { return nil }
            if pos == Int.max && sources < (publicInterest ? 2 : 3) { return nil }
            if sources < 2 && vague(headline.title) { return nil }
            let newest = group.map(\.time).max() ?? 0
            let age: Float = newest == 0 ? 15 : Float(max(now - newest, 0)) / 3_600_000
            var variantKeys = Set<String>()
            for a in group { variantKeys.insert(Breaking.norm(Breaking.cleanTitle(a.title))) }
            let distinct = min(variantKeys.count, sources, 5)
            let coverage = Float(distinct) * 1.2 + Float(min(sources, 5) - distinct) * 0.35
            let prominence = Float(max(12 - pos, 0)) * 0.18
            let niche: Float = nicheStory ? 3 : 0
            let boost: Float = publicOutcome(headline.title) ? 2.7 : (publicInterest ? 1.7 : 0)
            let score = coverage + prominence - age * 0.14 - niche + boost - (vague(headline.title) ? 3 : 0)
            var keys = Set<String>()
            let items = ([headline] + group.sorted { $0.time > $1.time }).filter { keys.insert(sourceKey($0)).inserted }
            return (score, items)
        }
        return scored.sorted { $0.0 > $1.0 }.prefix(30).map { Story(items: $0.1) }
    }

    /// A quick first ranking from Google's list alone.
    static func light(_ t: [Article]) -> [Story] {
        rank(Array(t.prefix(15)), []).filter { Classify.of($0.lead) == nil }
    }
}
