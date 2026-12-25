import CryptoKit
import Foundation

/// Android's Interests.kt: learns what the reader likes, only on this phone. Outlets, kinds of story and headline words get a
/// score from what they open, read, listen to, save and share. "Daha çok" and "Daha az" work apart from these scores.
struct Interests: Codable, Equatable {
    enum Signal: Double {
        case open = 1, read = 1.5, save = 2, backOut = -0.5
        /// The same weights as opening and saving; raw values can't repeat.
        static let listen = Signal.open, share = Signal.save
    }

    private(set) var scores: [String: Double] = [:]
    private(set) var more = StoryMarks()
    private(set) var less = StoryMarks()
    private(set) var decayed = Date()

    private static func features(_ a: Article) -> [(key: String, weight: Double)] {
        var out: [(key: String, weight: Double)] = []
        // The outlet's name as it stands: the account carries these scores between the phones.
        if !a.source.allSatisfy(\.isWhitespace) { out.append(("src:" + a.source, 1)) }
        if let kind = Classify.of(a) { out.append(("kind:" + kind, 1)) }
        for w in ordered(Breaking.words(a.title), in: a.title).prefix(8) { out.append(("w:" + w, 0.4)) }
        return out
    }

    /// In the headline's order, so the same words are kept every time.
    static func ordered(_ words: Set<String>, in title: String) -> [String] {
        let text = Breaking.norm(title)
        return words.map { w in (text.range(of: w).map { text.distance(from: text.startIndex, to: $0.lowerBound) } ?? .max, w) }
            .sorted { $0 < $1 }.map(\.1)
    }

    mutating func record(_ a: Article, _ signal: Signal) {
        if signal.rawValue < 0 {
            for key in StoryMarks.pairs(StoryMarks.terms(a.title)) {
                scores["avoid:" + key] = min(0, max(-6, (scores["avoid:" + key] ?? 0) + signal.rawValue))
            }
            let avoided = scores.filter { $0.key.hasPrefix("avoid:") }
            if avoided.count > 768 {
                for (k, _) in avoided.sorted(by: { $0.value > $1.value }).prefix(avoided.count - 768) { scores[k] = nil }
            }
        } else {
            for (k, w) in Self.features(a) { scores[k] = min(20, max(-20, (scores[k] ?? 0) + signal.rawValue * w)) }
        }
    }

    enum Rating { case more, less }

    func rating(_ a: Article) -> Rating? { more.has(a.link) ? .more : (less.has(a.link) ? .less : nil) }

    /// One of the two at most; nil takes the choice back.
    mutating func rate(_ a: Article, _ r: Rating?) {
        more.set(a, r == .more)
        less.set(a, r == .less)
    }

    /// Above about 2: the reader likes stories like this. Below about -2: they'd rather not see them.
    func score(_ a: Article) -> Double {
        let learned = Self.features(a).reduce(0) { $0 + (scores[$1.key] ?? 0) * $1.weight }
        let pairs = StoryMarks.pairs(StoryMarks.terms(a.title))
        let avoided = pairs.reduce(0) { min($0, scores["avoid:" + $1] ?? 0) }
        return learned + avoided + more.bonus(pairs) - min(6, 2 * less.bonus(pairs))
    }

    /// The account's copy (Account.kt): only scores of known kinds, in their range. The marks stay the phone's own.
    mutating func restore(_ raw: String, now: Date = Date()) {
        guard let all = try? JSONSerialization.jsonObject(with: Data(raw.utf8)) as? [String: Any] else { return }
        var fresh: [String: Double] = [:]
        for (k, v) in all where ["src:", "kind:", "w:", "avoid:"].contains(where: k.hasPrefix) {
            guard let n = (v as? NSNumber)?.doubleValue, n.isFinite, n >= 0 || k.hasPrefix("avoid:") else { continue }
            fresh[k] = min(20, max(-20, n))
        }
        scores = fresh
        let ms = (all["_decay"] as? NSNumber)?.doubleValue ?? 0
        decayed = ms > 0 ? min(now, Date(timeIntervalSince1970: ms / 1000)) : now
        decay(now: now)
    }

    /// Old habits fade a little every day.
    mutating func decay(now: Date = Date()) {
        let days = Int(now.timeIntervalSince(decayed) / 86_400)
        if days <= 0 { if decayed > now { decayed = now }; return }
        let f = pow(0.97, Double(days))
        scores = scores.mapValues { $0 * f }.filter { abs($0.value) >= 0.05 }
        decayed = decayed.addingTimeInterval(Double(days) * 86_400)
    }
}

/// The stories marked with "Daha çok" or "Daha az": the key words of each under a fingerprint of its address, so taking a mark
/// back works even after the headline changes. A mark never touches an outlet, a whole category or a single word.
struct StoryMarks: Codable, Equatable {
    private struct Mark: Codable, Equatable { var id: String; var words: [String] }
    private var marks: [Mark] = []
    private static let limit = 500

    private static let generic: Set<String> = [
        "dakika", "resmi", "açıkla", "gelişm", "haberi", "sonucu", "bugün", "hakkın", "kararı", "belli", "yapıld", "sonuçl",
        "geliyo", "geldi", "yayıml", "başlad", "edildi",
    ]

    static func terms(_ title: String) -> [String] {
        let t = Breaking.cleanTitle(title)
        let words = Breaking.words(t).filter { !generic.contains($0) && !$0.contains(where: \.isNumber) }
        return Interests.ordered(words, in: t).prefix(7).sorted()
    }

    static func pairs(_ words: [String]) -> [String] {
        words.indices.flatMap { i in words[(i + 1)...].map { words[i] + "|" + $0 } }
    }

    private static func id(_ link: String) -> String {
        SHA256.hash(data: Data(link.utf8)).prefix(16).map { String(format: "%02x", $0) }.joined()
    }

    func has(_ link: String) -> Bool {
        if marks.isEmpty { return false }
        let id = Self.id(link)
        return marks.contains { $0.id == id }
    }

    mutating func set(_ a: Article, _ on: Bool) {
        let id = Self.id(a.link)
        if on == marks.contains(where: { $0.id == id }) { return }
        if on {
            if marks.count >= Self.limit { marks.removeFirst() }
            marks.append(Mark(id: id, words: Self.terms(a.title)))
        } else {
            marks.removeAll { $0.id == id }
        }
    }

    /// Two key words shared with a marked story count 2, with two or more marked stories 4.
    func bonus(_ pairs: [String]) -> Double {
        if marks.isEmpty || pairs.isEmpty { return 0 }
        let wanted = Set(pairs)
        var seen: [String: Int] = [:]
        for m in marks { for p in Self.pairs(m.words) where wanted.contains(p) { seen[p, default: 0] += 1 } }
        return Double(min(2, seen.values.max() ?? 0)) * 2
    }
}

/// Android's ForYou.kt: Bana Özel is made only from what the reader follows and what the phone learned they read. A little
/// variety is kept so one outlet or one subject doesn't fill the list.
enum ForYou {
    struct Candidate {
        var article: Article
        var score: Double
        /// Where it came from: a followed word, a section or the outlets.
        var why: String
    }

    static func rank(_ pool: [Candidate], filter: StoryFilter, read: Set<String>, followed: [String], now: Int64 = nowMillis(),
                     interest: (Article) -> Double) -> [Story] {
        let terms = followed.map(Breaking.norm)
        // One vote per address even if an outlet, a section and a word all surfaced it.
        var best: [String: Candidate] = [:]
        var order: [Article] = []
        for c in pool where !c.article.link.isEmpty && filter.shows(c.article) {
            guard c.article.time == 0 || (now - 48 * 3_600_000...now + 900_000).contains(c.article.time) else { continue }
            if let old = best[c.article.link] { if c.score > old.score { best[c.article.link] = c } }
            else { best[c.article.link] = c; order.append(c.article) }
        }
        var left: [(top: Candidate, items: [Article])] = Breaking.cluster(order, keepAll: true).compactMap { group in
            // Reading one version also covers other headlines for this event.
            if group.contains(where: { read.contains($0.link) }) { return nil }
            let coverage = Double(min(4, Gundem.sourceCount(group) - 1)) * 0.2
            let scored = group.map { a -> Candidate in
                let c = best[a.link]!
                let hours = a.time == 0 ? 12 : Double(max(0, now - a.time)) / 3_600_000
                let learned = min(6, max(-6, interest(a)))
                let title = Breaking.norm(a.title)
                let match: Double = terms.contains { title.contains($0) } ? 3 : 0
                return Candidate(article: a, score: c.score + learned * 1.2 + match - hours * 0.12 + coverage, why: c.why)
            }
            guard let top = scored.max(by: { $0.score < $1.score }), top.score > -2 else { return nil }
            return (top, group)
        }
        left.sort { $0.top.score > $1.top.score }

        // Each further story from the same outlet or subject counts a little less.
        var sources: [String: Double] = [:], kinds: [String: Double] = [:]
        var out: [Story] = []
        while !left.isEmpty && out.count < 60 {
            func value(_ c: Candidate) -> Double { c.score - (sources[c.article.source] ?? 0) * 1.2 - (kinds[c.why] ?? 0) * 0.5 }
            let i = left.indices.max { value(left[$0].top) < value(left[$1].top) }!
            let pick = left.remove(at: i)
            var keys: Set<String> = [Gundem.sourceKey(pick.top.article)]
            let others = pick.items.filter { $0.link != pick.top.article.link && keys.insert(Gundem.sourceKey($0)).inserted }
            out.append(Story(items: [pick.top.article] + others))
            sources[pick.top.article.source, default: 0] += 1
            kinds[pick.top.why, default: 0] += 1
        }
        return out
    }
}
