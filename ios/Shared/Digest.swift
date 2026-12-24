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
    /// phone learned about the reader (Interests.score).
    static func choose(_ stories: [Story], language: String, lastDigest: Date? = nil, now: Int64 = nowMillis(), digest: Bool = false,
                       shows: (Article) -> Bool = { _ in true }, said: (Article) -> Bool = { _ in false },
                       interest: (Article) -> Double = { _ in 0 }) -> [Entry] {
        let hour: Int64 = 3_600_000
        let last = lastDigest.map { Int64($0.timeIntervalSince1970 * 1000) } ?? 0
        let since = max(now - 12 * hour, last - hour / 2)
        var scored: [(score: Int, entry: Entry)] = []
        for st in stories {
            let all = st.items.filter { (now - 24 * hour...now + hour / 4).contains($0.time) }
            let new = all.filter { !said($0) }
            if new.isEmpty || (!digest && new.count < all.count) { continue }
            guard let entry = line(new, language, shows), !said(titled(entry.article, entry.line)) else { continue }
            let personal = min(3, max(-2, Int(interest(entry.article) / 2)))
            scored.append((score(entry, since: since) + personal, entry))
        }
        let order = scored.indices.sorted { (scored[$0].score, $1) > (scored[$1].score, $0) }
        let entries = order.map { scored[$0].entry }
        let news = todaysNames(stories.flatMap(\.items), now: now)
        return digest ? Array(balanced(oneLinePerTopic(entries, limit: 8, news: news)).prefix(3)) : oneLinePerTopic(entries, news: news)
    }

    private static func titled(_ a: Article, _ line: String) -> Article {
        var a = a
        a.title = line
        return a
    }

    private static func line(_ items: [Article], _ language: String, _ shows: (Article) -> Bool) -> Entry? {
        var best: (rank: Int, entry: Entry)?
        for a in items {
            let line = Breaking.cleanTitle(a.title)
            guard (12...95).contains(line.count), Breaking.usableLine(line), !Gundem.foreign(line, language) else { continue }
            let rank = Gundem.publicOutcome(line) ? 0 : (line.count <= 70 ? 1 : 2)
            if rank < best?.rank ?? .max { best = (rank, Entry(article: a, line: line, related: items)) }
        }
        if let best { return best.entry }
        for a in items {
            let line = Breaking.bestSentence(a)
            if !line.isEmpty && !Gundem.foreign(line, language) && shows(titled(a, line)) { return Entry(article: a, line: line, related: items) }
        }
        return nil
    }

    private static func score(_ e: Entry, since: Int64) -> Int {
        // New since the last digest by when the story first appeared, not by a later reprint or translation.
        let first = e.related.map(\.time).filter { $0 > 0 }.min() ?? 0
        let coverage = min(Gundem.sourceCount(e.related), 6)
        let variants = min(Set(e.related.map { Breaking.norm(Breaking.cleanTitle($0.title)) }).count, 3, coverage)
        let relevance = coverage > 1 && Gundem.publicOutcome(e.line) ? 5 : (Gundem.highImpact(e.line) ? 1 : 0)
        return (first > since ? 6 : 0) + coverage + variants + relevance
    }

    private static let incidentWords = Rx(
        #"kaza|devril|çarpış|şarampole|yaralı|cinayet|öldürül|bıçakl|silahlı saldırı|kurşunla|yangın|patlama|"# +
        #"hayatını kaybetti|cansız bedeni|boğul|göçük|enkaz"#)
    private static let toll = Rx(#"(?<!\d)(?:[3-9]|[1-9]\d+) (?:\p{L}+ )?(?:öl|hayatını kaybet)|(?:can kaybı|ölü sayısı) (?:[3-9]|[1-9]\d+)"#)
    private static let verdict = Rx(#"karar|hapis|dava|duruşma|mahkeme|ceza|sanık"#)

    /// An accident or a crime: these score high on their own, and on a quiet afternoon could fill all three lines.
    static func incident(_ line: String) -> Bool { AlertPriority.disaster(line) || incidentWords.matches(Breaking.norm(line)) }

    /// Günün Özeti carries at most one accident or crime story among its three lines, unless five or more outlets carry it
    /// or it names three or more dead, and a court ruling on an accident comes after the other stories (Ege, Dec 24).
    static func balanced(_ entries: [Entry]) -> [Entry] {
        func ruling(_ e: Entry) -> Bool { incident(e.line) && verdict.matches(Breaking.norm(e.line)) }
        func strong(_ e: Entry) -> Bool { Gundem.sourceCount(e.related) >= 5 || (!ruling(e) && toll.matches(Breaking.norm(e.line))) }
        var out: [Entry] = [], later: [Entry] = []
        for e in entries {
            let held = incident(e.line) && !strong(e) && (out.contains { incident($0.line) } || ruling(e))
            if out.count < 3 && held { later.append(e) } else { out.append(e) }
        }
        // A held ruling still fills a place that no other story can.
        return out + later
    }

    /// Different subjects only, see `sameTopic`.
    static func oneLinePerTopic(_ entries: [Entry], limit: Int = 3, news: Set<String> = []) -> [Entry] {
        var picked: [Entry] = []
        for e in entries where picked.count < limit && !picked.contains(where: { sameTopic(e, $0, news) }) { picked.append(e) }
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
