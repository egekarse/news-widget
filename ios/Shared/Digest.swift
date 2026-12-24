import Foundation

/// Android's Digest.choose: the lines of Günün Özeti, and the pool Öne çıkanlar picks from.
enum Digest {
    struct Entry {
        var article: Article
        var line: String
        var related: [Article]
    }

    /// Three different subjects at most, best first. With `digest` (Günün Özeti) a story said before can come back with a new
    /// headline; without it (Öne çıkanlar) it doesn't. `said` tells whether a headline was sent before.
    static func choose(_ stories: [Story], language: String, lastDigest: Date? = nil, now: Int64 = nowMillis(), digest: Bool = false,
                       shows: (Article) -> Bool = { _ in true }, said: (Article) -> Bool = { _ in false }) -> [Entry] {
        let hour: Int64 = 3_600_000
        let last = lastDigest.map { Int64($0.timeIntervalSince1970 * 1000) } ?? 0
        let since = max(now - 12 * hour, last - hour / 2)
        var scored: [(score: Int, entry: Entry)] = []
        for st in stories {
            let all = st.items.filter { (now - 24 * hour...now + hour / 4).contains($0.time) }
            let new = all.filter { !said($0) }
            if new.isEmpty || (!digest && new.count < all.count) { continue }
            guard let entry = line(new, language, shows), !said(titled(entry.article, entry.line)) else { continue }
            scored.append((score(entry, since: since), entry))
        }
        let order = scored.indices.sorted { (scored[$0].score, $1) > (scored[$1].score, $0) }
        return oneLinePerTopic(order.map { scored[$0].entry })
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

    /// Two lines that share two or more key words (like "asgari ücret") count as one subject, unless each names places or
    /// people the other doesn't (an earthquake in Van and another in İzmir).
    static func oneLinePerTopic(_ entries: [Entry]) -> [Entry] {
        var picked: [Entry] = []
        for e in entries {
            let words = Breaking.words(e.line)
            let own = names(e.line)
            let repeats = picked.contains { other in
                let theirs = names(other.line)
                let apart = !own.isEmpty && !theirs.isEmpty && own.isDisjoint(with: theirs)
                return Breaking.words(other.line).intersection(words).count >= 2 && !apart
            }
            if !repeats { picked.append(e) }
            if picked.count == 3 { break }
        }
        return picked
    }

    private static let notWord = Rx(#"[^\p{L}'’]+"#)

    /// Capitalised words without their suffix (Van'da: van). The first word counts only with a suffix, since any headline
    /// starts with a capital.
    static func names(_ line: String) -> Set<String> {
        var out = Set<String>()
        for (i, w) in notWord.split(line).filter({ !$0.isEmpty }).enumerated() {
            guard i > 0 || w.contains("'") || w.contains("’") else { continue }
            guard w.count >= 2, w.first!.isUppercase, w.dropFirst().contains(where: \.isLowercase) else { continue }
            out.insert(Breaking.norm(String(w.prefix { $0 != "'" && $0 != "’" })))
        }
        return out
    }
}
