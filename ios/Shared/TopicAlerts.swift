import Foundation

/// Android's TopicAlerts.kt: a chosen category also brings its notifications (Ege, Dec 27: "ben aynı şekilde oyun kategorisini
/// seçiyorsam o kategori bildirimlerini de aynı şekilde almalıyım"). Its big stories go out under the category's name. There is no
/// setting for it; a category that isn't chosen sends nothing.
///
/// A story belongs to a category when the category's own Google feed carries it. How big it is comes from how many outlets carry
/// it, there and in the outlets already downloaded for breaking news, so a category costs one download.
enum TopicAlerts {
    /// At most this many a day, whatever number of categories is chosen.
    static let perDay = 4
    /// From one category: two for a reader with one or two, one for a reader with more, so no category uses up the day.
    static func perTopic(_ chosen: Int) -> Int { chosen <= 2 ? 2 : 1 }
    /// Each category is read about once an hour, and one pass reads at most this many.
    static let atOnce = 3
    private static let every = 55.0 * 60
    private static let window: Int64 = 12 * 3_600_000, fresh: Int64 = 3 * 3_600_000

    struct Sent { let at: Date, topic: String }

    /// The outlets a story needs. Subjects every outlet writes about all day need the most; subjects few outlets write about need
    /// three, so choosing Oyun or Bilim brings something too.
    static func outlets(_ topic: String) -> Int {
        switch topic {
        case "NATION", "SPORTS", "s:politics", "s:economy": 6
        case "TECHNOLOGY", "SCIENCE", "HEALTH", "s:gaming", "s:startups", "s:travel", "s:marketing", "s:climate": 3
        default: 4
        }
    }

    /// The chosen categories. Gündem, Son haberler, Bana Özel, the reader's own outlets and words are no category choice.
    static func chosen(_ topics: [String]) -> [Topic] {
        var seen = Set<String>()
        return topics.filter { seen.insert($0).inserted }.compactMap { id in Topic.choosable.first { $0.id == id } }
    }

    private static func today(_ sent: [Sent], _ now: Date, _ c: Calendar) -> [Sent] { sent.filter { $0.at <= now && c.isDate($0.at, inSameDayAs: now) } }
    private static func within(_ minutes: Double, _ at: Date, _ now: Date) -> Bool { (0..<minutes * 60).contains(now.timeIntervalSince(at)) }

    /// Whether one may go out now: an hour and a half after the last, a quarter of an hour after any other notification (`others`).
    static func due(_ sent: [Sent], now: Date, quietNights: Bool, others: [Date] = [], calendar c: Calendar = .current) -> Bool {
        let hour = c.component(.hour, from: now)
        return !(quietNights && (hour >= 23 || hour < 7)) && today(sent, now, c).count < perDay &&
            !sent.contains { within(90, $0.at, now) } && !others.contains { within(15, $0, now) }
    }

    /// The categories to read in this pass: those that may still send today, the longest unread first.
    static func next(_ topics: [Topic], sent: [Sent], read: [String: Date], now: Date, calendar c: Calendar = .current) -> [Topic] {
        let gone = today(sent, now, c)
        let open = topics.filter { t in
            gone.filter { $0.topic == t.id }.count < perTopic(topics.count) && !(read[t.id].map { (0..<every).contains(now.timeIntervalSince($0)) } ?? false)
        }
        func last(_ i: Int) -> Date { read[open[i].id] ?? .distantPast }
        return open.indices.sorted { (last($0), $0) < (last($1), $1) }.prefix(atOnce).map { open[$0] }
    }

    /// The biggest story among `feeds` (each category's own headlines) that no notification has carried yet, with the category it
    /// goes out under. `national` are the headlines the breaking news were chosen from.
    static func pick(_ feeds: [(topic: Topic, list: [Article])], national: [Article], now: Int64, language: String = "tr",
                     shows: (Article) -> Bool = { _ in true }, said: (Article) -> Bool = { _ in false },
                     interest: (Article) -> Double = { _ in 0 }) -> (topic: Topic, entry: Digest.Entry)? {
        var best: (topic: Topic, entry: Digest.Entry, size: Double)?
        for (topic, list) in feeds {
            let own = list.filter { (0...window).contains(now - $0.time) && !guide.matches(Breaking.norm($0.title)) }
            if own.isEmpty { continue }
            let links = Set(own.map(\.link))
            // The section feeds list a story once and are sorted by Google; a word search also finds stray stories, so there at
            // least half of the story's outlets, or three, have to come from it.
            func belongs(_ e: Digest.Entry) -> Bool {
                let mine = e.related.filter { links.contains($0.link) }
                if topic.section != nil || mine.isEmpty { return !mine.isEmpty }
                let n = Gundem.sourceCount(mine)
                return n >= 3 || n * 2 >= Gundem.sourceCount(e.related)
            }
            let pool = Feeds.distinctByLink(own + national.filter { (0...window).contains(now - $0.time) }).filter { !$0.link.isEmpty && shows($0) }
            let big = Digest.choose(Feeds.onePerStory(pool), language: language, now: now, limit: 40, shows: shows, said: said).filter { e in
                belongs(e) && fits(topic, e) && Gundem.sourceCount(e.related) >= outlets(topic.id) &&
                    e.related.contains { (0...fresh).contains(now - $0.time) } && interest(e.article) > -2
            }
            guard let e = big.max(by: { Gundem.sourceCount($0.related) < Gundem.sourceCount($1.related) }) else { continue }
            let size = Double(Gundem.sourceCount(e.related)) / Double(outlets(topic.id))
            if size > best?.size ?? 0 { best = (topic, e, size) }
        }
        return best.map { ($0.topic, $0.entry) }
    }

    /// A car crash is found by the word "otomobil" but is no car news, and a small accident is big news nowhere.
    private static func fits(_ topic: Topic, _ e: Digest.Entry) -> Bool {
        !Digest.weakIncident(e) && !Digest.routine(e) && named(topic, e) && !(["s:cars", "s:logistics", "s:travel"].contains(topic.id) && Digest.incident(e.line))
    }

    /// Lists, guides and price pages are looked up, not notified.
    private static let guide = Rx(#"tam liste|listesi|takvimi|ne zaman|nasıl|rehberi|en iyi(?:leri)?(?!\p{L})|kaç (?:tl|lira|para)|fiyatları"#)
    /// Google's word search also reads the story's text: "iklim" finds everything the ministry of that name does.
    private static let climate = Rx(#"iklim(?! değişikliği bakan)|çevre(?!,)|kurak|su stresi|emisyon|karbon|ısınma|sıcaklık|buzul|climate|carbon|emission|drought"#, ignoreCase: true)
    private static let ai = Rx(#"yapay zek|robot|chatgpt|openai|gemini|claude|artificial intelligence|(?<!\p{L})ai(?!\p{L})"#, ignoreCase: true)

    private static func named(_ topic: Topic, _ e: Digest.Entry) -> Bool {
        let words = topic.id == "s:climate" ? climate : topic.id == "s:ai" ? ai : TOPIC_RULES[topic.id]?.words
        guard let words else { return true }
        return e.related.filter { words.matches($0.title) }.count * 2 >= e.related.count
    }
}

extension Feeds {
    /// The category's own Google feed alone, one download; it stays on its subject.
    static func topicHeadlines(_ t: Topic, _ l: ContentLanguage) async throws -> [Article] {
        if l == .en {
            let search = t.id == "NATION" ? Topic(id: "NATION", keyword: "Türkiye OR Turkey") : t
            return try await rss(googleURL(.usa, search), google: true).filter { TopicFilter.fits(t.id, $0, search: true) }
        }
        return try await rss(googleURL(.turkiye, t), google: true).filter { localHeadline(t.id, $0) && TopicFilter.fits(t.id, $0, search: true) }
    }
}
