import Foundation

/// Android's Digest.choose: the lines of Günün Özeti, and the pool Öne çıkanlar picks from.
enum Digest {
    struct Entry {
        var article: Article
        var line: String
        var related: [Article]
    }

    /// Three different subjects at most, best first. With `digest` (Günün Özeti) a story said before can come back with a new
    /// headline; without it (Öne çıkanlar) it doesn't. `said` tells whether a headline was sent before. `interest` is what the
    /// phone learned about the reader (Interests.score). `justSent` are the words of what went out shortly before Günün Özeti's hour
    /// (Store.justSent): six minutes after an alert the same story opened the bulletin (Ege, Dec 28). The day's big stories may still
    /// come back later.
    static func choose(_ stories: [Story], language: String, lastDigest: Date? = nil, now: Int64 = nowMillis(), digest: Bool = false, highlight: Bool = false, limit: Int = 3, justSent: [Set<String>] = [],
                       shows: (Article) -> Bool = { _ in true }, said: (Article) -> Bool = { _ in false },
                       interest: (Article) -> Double = { _ in 0 }) -> [Entry] {
        let hour: Int64 = 3_600_000
        let last = lastDigest.map { Int64($0.timeIntervalSince1970 * 1000) } ?? 0
        let since = max(now - 12 * hour, last - hour / 2)
        var scored: [(score: Int, entry: Entry)] = []
        for st in stories {
            let all = st.items.filter { (now - 24 * hour...now + hour / 4).contains($0.time) }
            // All the story's headlines, also those an earlier bulletin said.
            if digest && !justSent.isEmpty && all.contains(where: { a in
                let w = Breaking.words(Breaking.cleanTitle(a.title))
                return justSent.contains { $0 == w || Breaking.sameStory($0, w) }
            }) { continue }
            let new = all.filter { !said($0) }
            if new.isEmpty || (!digest && new.count < all.count) { continue }
            guard let entry = line(new, language, shows), !said(titled(entry.article, entry.line)) else { continue }
            let personal = min(3, max(-2, Int(interest(entry.article) / 2)))
            scored.append((score(entry, since: since) + personal, entry))
        }
        let order = scored.indices.sorted { (scored[$0].score, $1) > (scored[$1].score, $0) }
        let entries = order.map { scored[$0].entry }
        let all = stories.flatMap(\.items)
        let news = todaysNames(all, now: now), spread = termSpread(all)
        if digest {
            // A commemoration, condolences or a politician's message for the day is no news of the day (Ege, Dec 28).
            let telling = entries.filter { !ceremony.matches(Breaking.norm($0.line)) }
            return Array(balanced(oneLinePerTopic(telling, limit: 8, news: news, spread: spread)).prefix(3))
        }
        // Öne çıkan sends an accident or a crime only when it is strong; weak ones go before the cut, so the next suitable
        // story still gets its place (Ege, Dec 27: no daily limit).
        return oneLinePerTopic(highlight ? entries.filter { !weakIncident($0) && !forSome($0) } : entries, limit: limit, news: news, spread: spread)
    }

    private static func titled(_ a: Article, _ line: String) -> Article {
        var a = a
        a.title = line
        return a
    }

    private static func line(_ items: [Article], _ language: String, _ shows: (Article) -> Bool) -> Entry? {
        var best: (rank: Double, entry: Entry)?
        let shared = wordShare(items)
        for a in items {
            let line = Breaking.cleanTitle(a.title)
            guard (12...95).contains(line.count), Breaking.usableLine(line), !Gundem.foreign(line, language) else { continue }
            let rank = Double(lineOrder(line)) + 4 * (1 - plainness(line, shared))
            // The first of two equal ones stays.
            if rank < (best?.rank ?? .infinity) - 0.0001 { best = (rank, Entry(article: a, line: line, related: items)) }
        }
        // A line that only says something happened or was said gives way to a sentence of the stories that says what
        // (Ege, Dec 27); with none, the story stays out.
        if let best, !teaser(best.entry.line) { return best.entry }
        for a in items {
            let line = Breaking.bestSentence(a)
            if !line.isEmpty && !teaser(line) && !Gundem.foreign(line, language) && shows(titled(a, line)) { return Entry(article: a, line: line, related: items) }
        }
        return nil
    }

    /// Emotive or empty wording that says something happened or was said, not what.
    private static let teaserWords = Rx(
        #"açıklama (?:geldi|yapıldı)|(?:dan|den|tan|ten) (?:ilk )?açıklama$|korkutan|panik(?:e| yarattı| anları)|"# +
        #"son dakika|flaş|ortaya çıktı|o anlar|kamerada|görüntüleri|dikkat çeken|faciadan dönüldü|savaş alanına döndü|"# +
        #"(?:bilanço|bilançosu)(?:nu açıkladı)?$|herkesi şaşırttı|gündem oldu|sosyal medyada|"# +
        #"acı haber|tarih[iî]? bir ilk|sıra dışı|dibi gördü"#)
    static func teaser(_ line: String) -> Bool {
        var t = Breaking.norm(line)
        while let last = t.last, ".! ".contains(last) { t.removeLast() }
        return teaserWords.matches(t)
    }

    /// Words that judge or dramatise instead of telling (Ege, Dec 28: "feci kaza!", "haydutça").
    private static let loadedWords = Rx(
        #"!|(?<!\p{L})(?:feci|korkunç|dehşet|kahreden|vahşet|vahşice|skandal|haydut|alçak|hain|kanlı|şok|şoke|bomba gibi|"# +
        #"yürek (?:yakan|burkan)|kan donduran|korku dolu|can pazarı|ortalık|çılgın|rezalet|facia(?:sı)?(?!\p{L})|acımasız|müjde|"# +
        #"milli gurur|devrim yap|fersah|destan yaz|tarih yaz|çağ atla|flaş)"#)
    static func loaded(_ line: String) -> Bool { loadedWords.matches(Breaking.norm(line)) }

    /// What someone said about the event, not the event: "tepki", "kınadı", "protesto edildi", "Bakan X'ten ... mesajı".
    private static let reactionWords = Rx(
        #"(?<!\p{L})(?:tepki|kınad|kınıyor|protesto)|mesajı(?:$|:)|hakkında konuştu|(?:yorumladı|değerlendirdi)$"#)
    static func reaction(_ line: String) -> Bool {
        var t = Breaking.norm(line)
        while let last = t.last, ".! ".contains(last) { t.removeLast() }
        return reactionWords.matches(t)
    }

    private static let quoted = Rx(#"["“”‘]\p{L}+[ ,]\p{L}"#)

    /// For each word of a story's headlines, the share of its outlets that use it.
    private static func wordShare(_ items: [Article]) -> [String: Double] {
        let outlets = Dictionary(grouping: items, by: { Gundem.sourceKey($0) }).values.map { list in
            list.reduce(into: Set<String>()) { $0.formUnion(Breaking.words(Breaking.cleanTitle($1.title))) }
        }
        var count: [String: Double] = [:]
        for words in outlets { for w in words { count[w, default: 0] += 1 } }
        return count.mapValues { $0 / Double(outlets.count) }
    }

    /// How far a headline tells the story in the words the other outlets use too; one outlet's own angle scores low.
    private static func plainness(_ line: String, _ shared: [String: Double]) -> Double {
        let words = Breaking.words(line)
        return words.isEmpty ? 0 : words.reduce(0) { $0 + (shared[$1] ?? 0) } / Double(words.count)
    }

    /// What happened, with a number or an outcome ("1'i ağır 4 yaralı", "afet bölgesi ilan edildi").
    private static let fact = Rx(#"\d|ilan edildi|tamamlandı|gözaltı|tutuklan|kurtarıldı|tahliye"#)

    /// The order of a story's headlines: plain news first, then outcomes for the public, then short lines. For an accident or a
    /// disaster, a line with the count or the outcome ("1'i ağır 4 yaralı") comes before "yaralılar var".
    private static func lineOrder(_ line: String) -> Int {
        var order = line.count <= 70 ? 0 : 1
        if teaser(line) { order += 8 }
        if loaded(line) { order += 6 }
        if quoted.matches(line) { order += 2 }
        if reaction(line) { order += 3 }
        if !Gundem.publicOutcome(line) { order += 4 }
        if incident(line) && !fact.matches(Breaking.norm(line)) { order += 2 }
        return order
    }

    /// In how many of the day's headlines each term appears, for telling one event's own words from everyday ones.
    static func termSpread(_ articles: [Article]) -> [String: Int] {
        var count: [String: Int] = [:]
        for a in Feeds.distinctByLink(articles) { for t in terms(Breaking.cleanTitle(a.title)) { count[t, default: 0] += 1 } }
        return count
    }

    /// Words cut to six letters, as Breaking.words cuts them, so a long name and its word count once.
    private static func terms(_ line: String) -> Set<String> {
        Breaking.words(line).filter { !$0.contains(":") }.union(names(line).map { String($0.prefix(6)) })
    }

    /// One event told in two groups of headlines ("Muradiye afet bölgesi ilan edildi", "Van Muradiye'de hasar tespit tamamlandı"):
    /// they share two or more words that are this event's own, words whose mentions in the day's headlines are mostly in these two
    /// groups. A city alone (Van for a bus crash and an earthquake) is one word, so it never joins two events.
    static func sameEvent(_ a: Entry, _ b: Entry, _ spread: [String: Int]) -> Bool {
        if spread.isEmpty { return false }
        let mine = a.related.map { terms(Breaking.cleanTitle($0.title)) }, theirs = b.related.map { terms(Breaking.cleanTitle($0.title)) }
        let shared = mine.reduce(into: Set<String>()) { $0.formUnion($1) }.intersection(theirs.reduce(into: Set<String>()) { $0.formUnion($1) })
        let own = shared.filter { t in
            guard let total = spread[t], total >= 2 else { return false }
            let inside = mine.filter { $0.contains(t) }.count + theirs.filter { $0.contains(t) }.count
            return inside * 10 >= total * 6
        }
        // One of them names the place or the people: two earthquakes elsewhere share "deprem" and "büyüklüğünde".
        let named = Set((a.related + b.related).flatMap { names(Breaking.cleanTitle($0.title)).map { String($0.prefix(6)) } })
        return own.count >= 2 && !own.isDisjoint(with: named)
    }

    private static func score(_ e: Entry, since: Int64) -> Int {
        // New since the last digest by when the story first appeared, not by a later reprint or translation.
        let first = e.related.map(\.time).filter { $0 > 0 }.min() ?? 0
        let coverage = min(Gundem.sourceCount(e.related), 12)
        let variants = min(Set(e.related.map { Breaking.norm(Breaking.cleanTitle($0.title)) }).count, 3, coverage)
        let relevance = coverage > 1 && Gundem.publicOutcome(e.line) ? 5 : (Gundem.highImpact(e.line) ? 1 : 0)
        return (first > since ? 6 : 0) - (reaction(e.line) ? 5 : 0) + coverage + variants + relevance
    }

    private static let incidentWords = Rx(
        #"kaza|devril|çarpış|şarampole|yaralı|cinayet|öldürül|bıçakl|silahlı saldırı|kurşunla|yangın|patlama|"# +
        #"hayatını kaybetti|cansız bedeni|boğul|göçük|enkaz|"# +
        // Earthquakes, floods and their aftermath count too: three quake lines are no mix (Ege, Dec 27).
        #"deprem|sarsıntı|artçı|afet bölgesi|hasar tespit|afad|(?<!\p{L})(?:sel|seller|selde|sele|taşkın|heyelan|çığ)(?!\p{L})|orman yangın"#)
    private static let toll = Rx(#"(?<!\d)(?:[3-9]|[1-9]\d+) (?:\p{L}+ )?(?:öl|hayatını kaybet)|(?:can kaybı|ölü sayısı) (?:[3-9]|[1-9]\d+)"#)
    private static let verdict = Rx(#"karar|hapis|dava|duruşma|mahkeme|ceza|sanık"#)

    /// An accident or a crime: these score high on their own, and on a quiet afternoon could fill all three lines.
    static func incident(_ line: String) -> Bool { AlertPriority.disaster(line) || incidentWords.matches(Breaking.norm(line)) }

    /// A court ruling on an old accident is not the accident: its death toll doesn't put it ahead (Ege, Dec 24).
    private static func ruling(_ e: Entry) -> Bool { incident(e.line) && verdict.matches(Breaking.norm(e.line)) }
    /// Five or more outlets, or three or more dead (not a court ruling's toll).
    private static func strong(_ e: Entry) -> Bool { Gundem.sourceCount(e.related) >= 5 || (!ruling(e) && toll.matches(Breaking.norm(e.line))) }
    /// An accident or a crime that isn't strong enough to stand out on its own.
    static func weakIncident(_ e: Entry) -> Bool { incident(e.line) && !strong(e) }

    /// A story that matters to some readers only, so it is no Öne çıkan for everyone (Ege, Dec 27): sports, which goes to those
    /// who chose the category or follow the team's name, and what is `routine`.
    static func forSome(_ e: Entry) -> Bool { e.related.filter { Classify.of($0) == "SPORTS" }.count * 2 >= e.related.count || routine(e) }
    /// Carried by many outlets, but nothing has happened: a yellow warning or an everyday forecast, which concerns the provinces it
    /// names, and a politician's message for an anniversary. Orange and red codes and weather that has happened are not routine.
    static func routine(_ e: Entry) -> Bool {
        e.related.filter { mildWarning($0.title) }.count * 2 >= e.related.count || ceremony.matches(Breaking.norm(e.line))
    }
    private static let ceremony = Rx(#"(?<!\p{L})(?:andı|anıldı|anma (?:töreni|programı|mesajı)|taziye|tebrik (?:etti|mesajı)|(?:gününü|bayramını|yılını) kutladı)(?!\p{L})"#)
    private static let yellow = Rx(#"(?<!\p{L})sarı(?!\p{L}).{0,14}(?:kod|uyarı|alarm)"#)
    private static let bulletin = Rx(#"(?:meteoroloji|akom|valilik).{0,70}(?<!\p{L})(?:uyarısı|uyarı|uyarıları|uyarılar|uyardı)(?!\p{L})|hava (?:durumu|nasıl)"#)
    private static let severe = Rx(#"(?<!\p{L})(?:turuncu|kırmızı)(?!\p{L})"#)
    static func mildWarning(_ title: String) -> Bool {
        let t = Breaking.norm(title)
        return !severe.matches(t) && !AlertPriority.weatherDisaster(title) && (yellow.matches(t) || bulletin.matches(t))
    }

    /// Günün Özeti carries at most two accidents, crimes or disasters among its three lines, and a second one only when both
    /// stand out on their own: never three (Ege, Dec 27). A court ruling on an accident comes after the other stories (Dec 24).
    static func balanced(_ entries: [Entry]) -> [Entry] {
        var out: [Entry] = [], later: [Entry] = []
        for e in entries {
            let before = out.filter { incident($0.line) }
            let weak = !strong(e) && (!before.isEmpty || ruling(e))
            let held = incident(e.line) && (before.count >= 2 || weak || (before.count == 1 && !strong(before[0])))
            if out.count < 3 && held { later.append(e) } else { out.append(e) }
        }
        // A held ruling still fills a place that no other story can.
        return out + later
    }

    /// Different subjects only, see `sameTopic` and `sameEvent`.
    static func oneLinePerTopic(_ entries: [Entry], limit: Int = 3, news: Set<String> = [], spread: [String: Int] = [:]) -> [Entry] {
        var picked: [Entry] = []
        for e in entries where picked.count < limit && !picked.contains(where: { sameTopic(e, $0, news) || sameEvent(e, $0, spread) }) { picked.append(e) }
        return picked
    }

    /// Two lines are one subject when they share two or more key words (like "asgari ücret"), unless each names places or
    /// people the other doesn't (an earthquake in Van and another in İzmir). A reaction to the day's event often shares only
    /// the event's name with it, so two stories about a name that is today's news (`news`: KAAN, not Erdoğan) are one too.
    static func sameTopic(_ a: Entry, _ b: Entry, _ news: Set<String> = []) -> Bool {
        if Breaking.norm(a.line) == Breaking.norm(b.line) { return true }
        let mine = names(a.line), theirs = names(b.line)
        if !mine.isEmpty && !theirs.isEmpty && mine.isDisjoint(with: theirs) { return false }
        // Shared names alone ("Özgür Özel", "Cumhurbaşkanı Erdoğan") don't make two stories one.
        let named = nameWords(a.line).union(nameWords(b.line))
        if Breaking.words(a.line).intersection(Breaking.words(b.line)).subtracting(named).count >= 2 { return true }
        func about(_ e: Entry, _ name: String) -> Bool {
            e.related.filter { names(Breaking.cleanTitle($0.title)).contains(name) }.count * 2 >= e.related.count
        }
        return subjectNames(a.line).intersection(subjectNames(b.line)).contains { news.contains($0) && about(a, $0) && about(b, $0) }
    }

    private static let speaker = Rx(#"^[^:]{0,40}?(\p{Lu}[\p{L}]+)(?:['’](?:dan|den|tan|ten)\b|\s*:)"#)
    private static let place = Rx(#"(\p{Lu}[\p{L}]*)['’](?:da|de|ta|te|dan|den|tan|ten|daki|deki)\b"#)

    /// The line's names without its speaker and without places: in "Cumhurbaşkanı Erdoğan: KAAN'ın kanatlarında" only KAAN
    /// is its subject, and in "Van'da otobüs devrildi" Van is where it happened, not what it is about.
    static func subjectNames(_ line: String) -> Set<String> {
        var out = names(line)
        if let who = speaker.find(line)?[1] { out.remove(Breaking.norm(who)) }
        for m in place.findAll(line) { out.remove(Breaking.norm(m[1])) }
        return out
    }

    /// Names whose mentions in the feeds are nearly all from the last twelve hours: today's news, not a daily name.
    static func todaysNames(_ articles: [Article], now: Int64) -> Set<String> {
        var total: [String: Int] = [:], recent: [String: Int] = [:]
        for a in Feeds.distinctByLink(articles) {
            for n in names(Breaking.cleanTitle(a.title)) {
                total[n, default: 0] += 1
                if a.time > now - 12 * 3_600_000 { recent[n, default: 0] += 1 }
            }
        }
        return Set(total.filter { $0.value >= 3 && Double(recent[$0.key] ?? 0) >= Double($0.value) * 0.85 }.keys)
    }

    private static let notWord = Rx(#"[^\p{L}'’]+"#)

    /// The key words that belong to names, with a leading title or first name ("Cumhurbaşkanı Erdoğan", "Özgür Özel").
    private static func nameWords(_ line: String) -> Set<String> {
        let raw = notWord.split(line).filter { !$0.isEmpty }
        let lead = raw.count > 1 && raw[1].first!.isUppercase ? [raw[0]] : []
        return Breaking.words((names(line).sorted() + lead).joined(separator: " "))
    }

    /// Capitalised words without their suffix (Van'da: van). The first word counts only with a suffix, since any headline
    /// starts with a capital. Short capitals (KAAN, MSB) count too, unless the whole headline is in capitals.
    static func names(_ line: String) -> Set<String> {
        let letters = line.filter(\.isLetter)
        let shouting = letters.filter(\.isUppercase).count * 10 > letters.count * 6
        var out = Set<String>()
        for (i, w) in notWord.split(line).filter({ !$0.isEmpty }).enumerated() {
            guard i > 0 || w.contains("'") || w.contains("’") else { continue }
            guard w.count >= 2, w.first!.isUppercase else { continue }
            guard w.dropFirst().contains(where: \.isLowercase) || (!shouting && w.count <= 6 && w.allSatisfy(\.isUppercase)) else { continue }
            out.insert(Breaking.norm(String(w.prefix { $0 != "'" && $0 != "’" })))
        }
        return out
    }
}
