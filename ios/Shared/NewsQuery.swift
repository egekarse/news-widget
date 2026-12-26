import Foundation

/// What the reader looks for in Ara, with Gelişmiş arama's filters. Never stored: they are gone when the app closes.
struct NewsQuery: Hashable {
    enum When: Hashable, CaseIterable { case any, day, three, week, range }

    var words = ""
    var without = ""
    /// Outlets by name: only these, or all but these.
    var outlets: [String] = []
    var except = false
    var when = When.any
    var from = Calendar.current.date(byAdding: .month, value: -1, to: Date()) ?? Date()
    var to = Date()

    /// Something other than the words is set (time chips stand on the page themselves, so a day or a week isn't counted).
    var filtered: Bool { !Self.terms(without).isEmpty || !outlets.isEmpty || when == .range }
    /// There is something to look for: words, or the news of chosen outlets.
    var ready: Bool { !Self.terms(words).isEmpty || (!outlets.isEmpty && !except) }

    /// Words, and phrases in quotation marks as one.
    static func terms(_ text: String) -> [String] {
        var out: [String] = [], now = "", quoted = false
        func end() {
            let t = now.trimmingCharacters(in: .whitespacesAndNewlines)
            if !t.isEmpty { out.append(t) }
            now = ""
        }
        for c in text {
            if quotes.contains(c) { end(); quoted.toggle() }
            else if !quoted && (c.isWhitespace || c == ",") { end() }
            else { now.append(c) }
        }
        end()
        return out
    }

    private static let quotes = "\"“”„«»"

    /// A typed word is finished: a comma after it, outside quotation marks.
    static func ended(_ text: String) -> Bool {
        guard text.last == "," else { return false }
        return text.filter { quotes.contains($0) }.count.isMultiple(of: 2)
    }

    static func joined(_ terms: [String]) -> String {
        terms.map { $0.contains { $0.isWhitespace || $0 == "," } ? "\"\($0)\"" : $0 }.joined(separator: " ")
    }

    static func adding(_ typed: String, to text: String) -> String {
        var list = terms(text)
        for t in terms(typed) where !list.contains(where: { fold($0) == fold(t) }) { list.append(t) }
        return joined(list)
    }

    static func removing(_ term: String, from text: String) -> String { joined(terms(text).filter { $0 != term }) }

    /// Letters as typed on any keyboard: capitals, dots and hats don't matter ("cıkti" finds "ÇIKTI").
    static func fold(_ s: String) -> String {
        s.replacingOccurrences(of: "ı", with: "i").replacingOccurrences(of: "’", with: "'")
            .folding(options: [.diacriticInsensitive, .caseInsensitive, .widthInsensitive], locale: Locale(identifier: "en_US"))
            .replacingOccurrences(of: "ı", with: "i")
    }

    // MARK: Time

    /// Milliseconds, both ends included. Nil for any time.
    func span(now: Date = Date(), calendar: Calendar = .current) -> ClosedRange<Int64>? {
        func ms(_ d: Date) -> Int64 { Int64(d.timeIntervalSince1970 * 1000) }
        switch when {
        case .any: return nil
        case .day: return ms(calendar.startOfDay(for: now))...ms(now) + 900_000
        case .three: return ms(now) - 3 * 86_400_000...ms(now) + 900_000
        case .week: return ms(now) - 7 * 86_400_000...ms(now) + 900_000
        case .range:
            let a = calendar.startOfDay(for: min(from, to)), b = calendar.startOfDay(for: max(from, to))
            return ms(a)...ms(calendar.date(byAdding: .day, value: 1, to: b) ?? b) - 1
        }
    }

    private static func day(_ d: Date, _ calendar: Calendar) -> String {
        let c = calendar.dateComponents([.year, .month, .day], from: d)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }

    // MARK: Google News

    /// The search as Google News takes it. `hosts` are the sites to stay on, none for everywhere.
    func google(hosts: [String] = [], notHosts: [String] = [], calendar: Calendar = .current) -> String {
        var parts = Self.terms(words).map { $0.contains(where: \.isWhitespace) ? "\"\($0)\"" : $0 }
        parts += Self.terms(without).map { $0.contains(where: \.isWhitespace) ? "-\"\($0)\"" : "-" + $0 }
        if hosts.count == 1 { parts.append("site:" + hosts[0]) }
        if hosts.count > 1 { parts.append("(" + hosts.map { "site:" + $0 }.joined(separator: " OR ") + ")") }
        parts += notHosts.prefix(10).map { "-site:" + $0 }
        switch when {
        case .any: break
        case .day: parts.append("when:1d")
        case .three: parts.append("when:3d")
        case .week: parts.append("when:7d")
        case .range:
            let a = min(from, to), b = max(from, to)
            // Both of Google's ends are left out, so a day wider; the phone looks at the hours itself.
            parts.append("after:" + Self.day(calendar.date(byAdding: .day, value: -1, to: a) ?? a, calendar))
            parts.append("before:" + Self.day(calendar.date(byAdding: .day, value: 2, to: b) ?? b, calendar))
        }
        return parts.joined(separator: " ")
    }

    // MARK: On the phone

    /// The filters every result has to pass. Google reads whole stories, so a result of its needn't have the words in the headline.
    func allows(_ a: Article, now: Date = Date()) -> Bool {
        if let span = span(now: now), !span.contains(a.time) { return false }
        let text = Self.fold(a.title + " " + a.summary)
        return !Self.terms(without).contains { Self.has(text, Self.fold($0)) }
    }

    /// A story from an outlet's own feed: every word is in its headline or summary.
    func finds(_ a: Article, now: Date = Date()) -> Bool {
        guard allows(a, now: now) else { return false }
        let text = Self.fold(a.title + " " + a.summary)
        return Self.terms(words).allSatisfy { Self.has(text, Self.fold($0)) }
    }

    /// For lists that are here already: every word in the headline, the outlet's name or the summary.
    static func matches(_ words: String, _ st: Story) -> Bool {
        let text = fold(st.items.map { $0.title + " " + $0.source + " " + $0.summary }.joined(separator: " "))
        return terms(words).allSatisfy { has(text, fold($0)) }
    }

    /// The word where a word begins, so that endings don't matter ("deprem" in "depremde") but "van" isn't in "ilvan".
    static func has(_ text: String, _ term: String) -> Bool {
        var from = text.startIndex
        while let r = text.range(of: term, range: from..<text.endIndex) {
            if r.lowerBound == text.startIndex || !(text[text.index(before: r.lowerBound)].isLetter || text[text.index(before: r.lowerBound)].isNumber) { return true }
            from = text.index(after: r.lowerBound)
        }
        return false
    }
}

extension Feeds {
    /// Every outlet the app knows by name, the reader's own among them.
    static func everyOutlet() -> [Publisher] {
        var all: [Publisher] = outlets(.turkiye)
        all += outlets(.kktc)
        all += outlets(.world)
        for lists in [TRADE_FEEDS, ENGLISH_FEEDS] {
            for topic in lists.keys.sorted() { all += lists[topic] ?? [] }
        }
        return all
    }

    /// Google now and then lists a site's own page of headlines as a story ("Güncel haberler, Tüm Haberler").
    static func isListing(_ title: String) -> Bool {
        let t = NewsQuery.fold(title)
        return t.hasPrefix("guncel haberler") || t.contains("tum haberler")
    }

    /// Ara's results: Google News in the reader's language, and the reader's own outlets (or the chosen ones) also from their own
    /// feeds, which Google may not carry. Throws only when nothing could be reached.
    static func find(_ q: NewsQuery, _ language: ContentLanguage, own: [Publisher]) async throws -> [Article] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.search(q.words).filter { q.allows($0) } }
        #endif
        func key(_ n: String) -> String { Gundem.sourceKey(Article(title: "", link: "", source: n, time: 0)) }
        let names = Set(q.outlets), keys = Set(q.outlets.map(key))
        let chosen = q.outlets.isEmpty ? [] : everyOutlet().filter { names.contains($0.name) }
        let hosts = Set(chosen.map(host(of:)).filter { !$0.isEmpty })
        let only = !q.outlets.isEmpty && !q.except
        func isChosen(_ a: Article) -> Bool { keys.contains(Gundem.sourceKey(a)) || hosts.contains { fromSite(a, $0) } }

        var addresses: [String] = []
        func add(_ query: String, _ r: Region) { addresses.append("https://news.google.com/rss/search?q=" + enc(query) + "&" + loc(r)) }
        if only {
            // A few sites a search, each in the edition that knows it.
            for (r, sites) in Dictionary(grouping: hosts.sorted(), by: { editions($0)[0] }) {
                for i in stride(from: 0, to: min(sites.count, 40), by: 8) { add(q.google(hosts: Array(sites[i..<min(i + 8, sites.count)])), r) }
            }
        } else {
            for l in language.parts { add(q.google(notHosts: q.except ? hosts.sorted() : []), l.edition) }
            let mine = own.map(host(of:)).filter { !$0.isEmpty && !(q.except && hosts.contains($0)) }
            for (r, sites) in Dictionary(grouping: Set(mine).sorted(), by: { editions($0)[0] }) {
                for i in stride(from: 0, to: min(sites.count, 40), by: 8) { add(q.google(hosts: Array(sites[i..<min(i + 8, sites.count)])), r) }
            }
        }
        var urls = Set<String>()
        // All of a long choice would be a hundred downloads: Google has those, the feeds are for the first ones.
        let direct = (only ? Array(chosen.prefix(30)) : own.filter { p in !(q.except && names.contains(p.name)) })
            .filter { siteScope($0) == nil && urls.insert($0.url).inserted }

        let (google, feeds): ([[Article]?], [[Article]?]) = await withTaskGroup(of: (Bool, Int, [Article]?).self) { group in
            for (i, u) in addresses.enumerated() { group.addTask { (true, i, try? await rss(u, google: true)) } }
            for (i, p) in direct.enumerated() { group.addTask { (false, i, try? await publisher(p)) } }
            var g = [[Article]?](repeating: nil, count: addresses.count), f = [[Article]?](repeating: nil, count: direct.count)
            for await (fromGoogle, i, list) in group { if fromGoogle { g[i] = list } else { f[i] = list } }
            return (g, f)
        }
        if !(google + feeds).contains(where: { $0 != nil }) { throw URLError(.cannotLoadFromNetwork) }
        let fits = google.map { ($0 ?? []).filter { q.allows($0) && !isListing($0.title) } } + [feeds.flatMap { ($0 ?? []).filter { q.finds($0) } }]
        // Google's own order of fitness, the lists in turn.
        return oncePerOutlet(alternate(fits)).filter { q.outlets.isEmpty || isChosen($0) != q.except }
    }

    /// The same outlet's same headline once, Google's copy or its own.
    static func oncePerOutlet(_ list: [Article]) -> [Article] {
        var seen = Set<String>()
        return distinctByLink(list).filter { seen.insert(Gundem.sourceKey($0) + "|" + Breaking.norm(Breaking.cleanTitle($0.title))).inserted }
    }

    // MARK: Older news

    /// The next page of a site's own feed. The shared list says which ones have them; one the reader added is asked the way
    /// WordPress and its like take it.
    static func paged(_ url: String, _ page: Int) -> String? {
        let key = OLDER_PAGES[url] ?? "paged"
        if OLDER_PAGES[url] == nil, listed.contains(url) { return nil }
        guard siteScope(Publisher(name: "", url: url)) == nil, var c = URLComponents(string: url), c.host != "news.google.com" else { return nil }
        c.queryItems = (c.queryItems ?? []).filter { $0.name != key } + [URLQueryItem(name: key, value: String(page))]
        return c.url?.absoluteString
    }

    private static let listed = Set((PUBLISHERS.values.flatMap { $0 } + TRADE_FEEDS.values.flatMap { $0 } + ENGLISH_FEEDS.values.flatMap { $0 }).map(\.url))

    /// Google News for the site before a day, in widening steps back.
    static func olderSearch(_ host: String, before: Date, days: Int?, calendar: Calendar = .current) -> String {
        func day(_ d: Date) -> String {
            let c = calendar.dateComponents([.year, .month, .day], from: d)
            return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
        }
        // The oldest story's own day may hold more of them.
        let end = calendar.date(byAdding: .day, value: 1, to: before) ?? before
        let start = days.flatMap { calendar.date(byAdding: .day, value: -$0, to: before) }
        return "site:\(host)" + (start.map { " after:" + day($0) } ?? "") + " before:" + day(end)
    }
}

/// Where the older news of one outlet stands: its feed's pages while they bring something, then Google News for the site.
struct OlderNews {
    let publisher: Publisher
    private var page = 1
    private var feedEnded = false
    private var ended = false

    init(_ p: Publisher) { publisher = p }

    /// Stories older than the oldest shown and not among them. Empty when there is nothing more.
    mutating func next(shown: Set<String>, titles: Set<String>, oldest: Int64) async -> [Article] {
        func new(_ list: [Article]) -> [Article] {
            Feeds.oneOfEach(list, source: publisher.name).filter {
                $0.time > 0 && $0.time <= oldest && !shown.contains($0.link) && !titles.contains(OlderNews.key($0))
            }
        }
        if ended { return [] }
        if !feedEnded {
            page += 1
            if let u = Feeds.paged(publisher.url, page), let list = try? await Feeds.rss(u, google: false, patient: true) {
                let fresh = new(list)
                if !fresh.isEmpty { return fresh }
            }
            feedEnded = true
        }
        let host = Feeds.host(of: publisher)
        guard !host.isEmpty else { ended = true; return [] }
        let before = Date(timeIntervalSince1970: TimeInterval(oldest) / 1000)
        for r in Feeds.editions(host).prefix(2) {
            for days in [14, 90, nil] as [Int?] {
                let u = "https://news.google.com/rss/search?q=" + Feeds.enc(Feeds.olderSearch(host, before: before, days: days)) + "&" + Feeds.loc(r)
                let list = ((try? await Feeds.rss(u, google: true)) ?? []).filter { Feeds.fromSite($0, host) }
                let fresh = new(list)
                if !fresh.isEmpty { return fresh }
            }
        }
        ended = true
        return []
    }

    static func key(_ a: Article) -> String { Breaking.norm(Breaking.cleanTitle(a.title)) }
}
