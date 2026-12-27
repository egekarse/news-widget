import Foundation

/// Android's Feeds.kt: Google News RSS plus the outlets' own feeds.
enum Feeds {
    static let userAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) Gozet"

    private static let customLock = NSLock()
    nonisolated(unsafe) private static var customByRegion: [Region: [Publisher]] = [:]

    /// The reader's own outlets. Set before loading, in the app, the widget and background passes.
    static func use(_ s: AppSettings) {
        // Türkiye is the only edition: an outlet the reader added is part of it, wherever it is from.
        let own = s.customOutlets.map { mended(Publisher(name: $0.name, url: $0.url)) }
        customLock.withLock { customByRegion = [.turkiye: own] }
    }

    /// The reader's own outlets.
    static func own() -> [Publisher] { customLock.withLock { customByRegion[.turkiye] ?? [] } }

    /// Kaynaklarım: each outlet's own stories together, the newest first.
    static func mine() async throws -> [Article] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.feed() }
        #endif
        let names = own().map(\.name)
        let lists: [[Article]?] = await withTaskGroup(of: [Article]?.self) { group in
            for n in Set(names) { group.addTask { try? await latest(of: n) } }
            var out: [[Article]?] = []
            for await l in group { out.append(l) }
            return out
        }
        let all = lists.compactMap { $0 }.flatMap { $0.prefix(60) }
        if all.isEmpty { throw URLError(.cannotLoadFromNetwork) }
        return distinctByLink(all).sorted { $0.time > $1.time }.map { var a = $0; a.content = ""; return a }
    }

    static func outlets(_ r: Region) -> [Publisher] { (PUBLISHERS[r] ?? []) + customLock.withLock { customByRegion[r] ?? [] } }

    static func loc(_ r: Region) -> String {
        let p = r.params
        return "hl=\(p.hl)&gl=\(p.gl)&ceid=\(p.ceid)"
    }

    static func enc(_ s: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return s.addingPercentEncoding(withAllowedCharacters: allowed) ?? s
    }

    static func googleURL(_ r: Region, _ t: Topic) -> String {
        if let search = t.keyword ?? t.queries.flatMap({ $0[r.params.lang] ?? $0["en"] }) {
            return "https://news.google.com/rss/search?q=" + enc(search + " when:2d") + "&" + loc(r)
        }
        if let section = t.section {
            return "https://news.google.com/rss/headlines/section/topic/\(section)?\(loc(r))"
        }
        if r == .kktc && t.id == Topic.top {
            return "https://news.google.com/rss/search?q=" + enc("(KKTC OR Lefkoşa OR \"Kıbrıs Türk\") when:1d") + "&" + loc(r)
        }
        if r == .world { return "https://news.google.com/rss/headlines/section/topic/WORLD?\(loc(r))" }
        return "https://news.google.com/rss?\(loc(r))"
    }

    // MARK: Network

    static let session: URLSession = {
        let c = URLSessionConfiguration.default
        // Wait for a connection that is just coming up instead of failing at once; a slow outlet still can't hold the list.
        c.waitsForConnectivity = true
        c.timeoutIntervalForRequest = 12
        c.timeoutIntervalForResource = 20
        c.httpAdditionalHeaders = ["User-Agent": userAgent]
        c.requestCachePolicy = .reloadIgnoringLocalCacheData
        return URLSession(configuration: c)
    }()

    /// For a page the reader opened to see one outlet: they wait for a slow site rather than read that it failed.
    static let patient: URLSession = {
        let c = session.configuration
        c.timeoutIntervalForRequest = 25
        c.timeoutIntervalForResource = 40
        return URLSession(configuration: c)
    }()

    #if DEBUG
    /// For the UI test of offline reading: every download fails.
    static let offline = ProcessInfo.processInfo.arguments.contains("-offline")
    #else
    static let offline = false
    #endif

    static func get(_ url: String, patient wait: Bool = false) async throws -> Data {
        if offline { throw URLError(.notConnectedToInternet) }
        guard let u = URL(string: url) else { throw URLError(.badURL) }
        let (data, response) = try await (wait ? patient : session).data(from: u)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
        return data
    }

    private static let cache = FeedCache()

    static func rss(_ url: String, google: Bool, patient: Bool = false) async throws -> [Article] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.feed() }
        #endif
        return try await cache.load(url) {
            let data = try await get(url, patient: patient)
            let list = FeedParser.parse(data, google: google, limit: google ? 100 : 60)
            // A page in place of the feed (a busy or blocked service) is a failure, not an empty list.
            if list.isEmpty && google && data.range(of: Data("<rss".utf8)) == nil { throw URLError(.cannotParseResponse) }
            return list
        }
    }

    // MARK: Topics

    static func fetchTopic(_ r: Region, _ t: Topic, international: Bool = false) async throws -> [Article] {
        if t.id == Topic.world { return try await world((TRADE_FEEDS[Topic.world] ?? []) + (international ? outlets(.world) : [])) }
        if t.id == Topic.latest { return try await fetchLatest(r) }
        if t.id == Topic.kktc { return try await gundem(.kktc).flatMap(\.items) }
        if r == .turkiye, TRADE_FEEDS[t.id] != nil { return try await sector(r, t) }
        return try await rss(googleURL(r, t), google: true)
    }

    static func publisher(_ p: Publisher, patient: Bool = false) async throws -> [Article] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.feed() }
        #endif
        let scope = siteScope(p)
        let stories = corrected(try await rss(p.url, google: p.url.hasPrefix("https://news.google.com/"), patient: patient), now: nowMillis())
        return stories.filter { a in
            (scope == nil || fromSite(a, scope!)) && !a.title.hasPrefix("Mobile-Video Haber Detay") &&
                (p.name != "Defence Turkey" || localHeadline("s:defense", a))
        }.map { var a = $0; a.source = p.name; return a }
    }

    /// CNN Türk labels Türkiye's time as GMT, which puts all its news three hours ahead. A feed can't report the future.
    static func corrected(_ list: [Article], now: Int64) -> [Article] {
        let ahead: Int64 = 3 * 3_600_000
        let limit = now + 15 * 60_000
        guard let newest = list.map(\.time).max(), newest > limit, newest - ahead <= limit else { return list }
        return list.map { a in
            var a = a
            if a.time != 0 { a.time -= ahead }
            return a
        }
    }

    /// Several outlet feeds at once; one that fails is skipped.
    static func many(_ ps: [Publisher], window: Int64, take: Int, keep: @escaping (Article) -> Bool = { _ in true }) async -> [[Article]] {
        await withTaskGroup(of: (Int, [Article]).self) { group in
            for (i, p) in ps.enumerated() {
                group.addTask {
                    let now = nowMillis()
                    let list = (try? await publisher(p)) ?? []
                    let recent = list.filter { ($0.time == 0 || ($0.time >= now - window && $0.time <= now + 900_000)) && keep($0) }
                    return (i, Array(recent.prefix(take)).map { var a = $0; a.content = ""; return a })
                }
            }
            var out = Array(repeating: [Article](), count: ps.count)
            for await (i, list) in group { out[i] = list }
            return out
        }
    }

    static func fetchLatest(_ r: Region) async throws -> [Article] { try await newest(outlets(r)) }

    static func newest(_ publishers: [Publisher]) async throws -> [Article] {
        let lists = await many(publishers, window: 72 * 3_600_000, take: 50)
        guard lists.contains(where: { !$0.isEmpty }) else { throw URLError(.cannotLoadFromNetwork) }
        return distinctByLink(lists.flatMap { $0 }).sorted { $0.time > $1.time }
    }

    static func world(_ publishers: [Publisher]) async throws -> [Article] {
        let lists = await many(publishers, window: 48 * 3_600_000, take: 12) { !Gundem.isFiller($0.title) }
        guard lists.contains(where: { !$0.isEmpty }) else { throw URLError(.cannotLoadFromNetwork) }
        let pool = distinctByLink(lists.flatMap { $0 }).sorted { $0.time > $1.time }
        let top = Gundem.rank([], pool).flatMap(\.items)
        return distinctByLink(top + pool)
    }

    private static func sector(_ r: Region, _ t: Topic) async throws -> [Article] {
        async let google = (try? await rss(googleURL(r, t), google: true).filter { localHeadline(t.id, $0) && TopicFilter.fits(t.id, $0, search: true) }) ?? []
        let direct = await many(TRADE_FEEDS[t.id] ?? [], window: 72 * 3_600_000, take: 6) { localHeadline(t.id, $0) && TopicFilter.fits(t.id, $0) }
        let feeds = [await google] + direct
        guard feeds.contains(where: { !$0.isEmpty }) else { throw URLError(.cannotLoadFromNetwork) }
        return interleave(feeds)
    }

    /// Gündem: Google's order and how many of the country's own outlets carry a story.
    static func gundem(_ r: Region) async throws -> [Story] {
        async let local = (try? await fetchLatest(r)) ?? []
        let front = (try? await fetchTopic(r, Topic.of(Topic.top)!)) ?? []
        let t = fresh(front).filter { !Gundem.isFiller($0.title) }
        let ranked = Gundem.rank(t, await local, language: r.params.lang)
        if ranked.isEmpty { throw URLError(.cannotLoadFromNetwork) }
        return ranked
    }

    /// Takes stories from each topic in turn, skipping repeats (Bana Özel and the widget's mix).
    static func mix(_ r: Region, topicIDs: [String], count: Int, keep: @escaping (Article) -> Bool = { _ in true }) async -> [Article] {
        let topics = topicIDs.compactMap(Topic.of)
        let lists: [[Article]] = await withTaskGroup(of: (Int, [Article]).self) { group in
            for (i, t) in topics.enumerated() {
                group.addTask { (i, fresh((try? await fetchTopic(r, t)) ?? [], keep: count)) }
            }
            var out = Array(repeating: [Article](), count: topics.count)
            for await (i, l) in group { out[i] = l }
            return out
        }
        var seen = Set<String>()
        var out: [Article] = []
        var i = 0
        while out.count < count && lists.contains(where: { i < $0.count }) {
            for l in lists where i < l.count {
                if keep(l[i]) && seen.insert(l[i].title.lowercased()).inserted { out.append(l[i]) }
                if out.count >= count { break }
            }
            i += 1
        }
        return out
    }

    static func search(_ r: Region, _ q: String, window: String? = nil) async throws -> [Article] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.search(q) }
        #endif
        let term = window.map { "\(q) when:\($0)" } ?? q
        return try await rss("https://news.google.com/rss/search?q=" + enc(term) + "&" + loc(r), google: true)
    }

    /// Drops stories older than a day and a half unless that leaves too few.
    static func fresh(_ list: [Article], keep: Int = 12, hours: Int64 = 36) -> [Article] {
        let cutoff = nowMillis() - hours * 3_600_000
        let f = list.filter { $0.time == 0 || $0.time >= cutoff }
        return f.count >= min(keep, list.count) ? f : list
    }

    /// The same story from several outlets once, in the original order (the widget's sections).
    static func onePerStory(_ list: [Article]) -> [Story] { Breaking.cluster(list, keepAll: true).map { Story(items: $0) } }

    static func distinctByLink(_ list: [Article]) -> [Article] {
        var seen = Set<String>()
        return list.filter { seen.insert($0.link).inserted }
    }

    static func interleave(_ feeds: [[Article]]) -> [Article] {
        let n = feeds.map(\.count).max() ?? 0
        var out: [Article] = []
        for i in 0..<n { for f in feeds where i < f.count { out.append(f[i]) } }
        return distinctByLink(out)
    }

    /// One search per word, three at a time; nil for a search that failed.
    static func searches(_ words: [String], _ r: Region, window: String) async -> [(word: String, stories: [Article]?)] {
        await withTaskGroup(of: (Int, [Article]?).self) { group in
            var next = 0
            func add() {
                guard next < words.count else { return }
                let (i, w) = (next, words[next].replacingOccurrences(of: "\"", with: ""))
                next += 1
                group.addTask { (i, try? await search(r, "\"\(w)\"", window: window)) }
            }
            for _ in 0..<3 { add() }
            var out = [[Article]?](repeating: nil, count: words.count)
            while let (i, list) = await group.next() { out[i] = list; add() }
            return zip(words, out).map { ($0, $1) }
        }
    }

    /// The country a site most likely belongs to, for the "add an outlet" form (Setup.kt suggestedRegion).
    static func suggestedRegion(_ input: String) -> Region? {
        guard let host = typedHost(input) else { return nil }
        let matches = Region.allCases.filter { r in (PUBLISHERS[r] ?? []).contains { (siteScope($0) ?? outletHost($0.url)) == host } }
        if matches.count == 1, let r = matches.first, r != .world { return r }
        if host.hasSuffix(".ct.tr") { return .kktc }
        let suffix = host.split(separator: ".").last.map(String.init) ?? ""
        if suffix == "uk" { return .uk }
        return Region.allCases.first { $0 != .world && $0.params.gl.lowercased() == suffix }
    }

    /// "https://www.Reuters.com/world" as "reuters.com"; nil when it isn't a site address.
    static func typedHost(_ input: String) -> String? {
        var h = input.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        for p in ["https://", "http://"] where h.hasPrefix(p) { h.removeFirst(p.count) }
        h = String(h.prefix { !"/?#:".contains($0) })
        if h.hasPrefix("www.") { h.removeFirst(4) }
        while h.hasSuffix(".") { h.removeLast() }
        guard h.contains("."), !h.hasPrefix("."), h.contains(where: \.isLetter), h.allSatisfy({ $0.isLetter || $0.isNumber || $0 == "." || $0 == "-" }) else { return nil }
        return h
    }

    // MARK: Publisher scope (PublisherSelection.kt)

    static func siteScope(_ p: Publisher) -> String? {
        guard p.url.hasPrefix("https://news.google.com/rss/search?"),
              let q = URLComponents(string: p.url)?.queryItems?.first(where: { $0.name == "q" })?.value,
              let r = q.range(of: "site:") else { return nil }
        let rest = q[r.upperBound...]
        let host = rest.split(whereSeparator: { $0 == " " || $0 == "+" || $0 == "/" || $0 == "&" }).first.map(String.init) ?? ""
        let h = host.lowercased().replacingOccurrences(of: "www.", with: "")
        return h.isEmpty ? nil : h
    }

    static func outletHost(_ s: String) -> String {
        guard let u = URL(string: s), ["http", "https"].contains(u.scheme ?? ""), u.user == nil,
              var host = u.host?.lowercased() else { return "" }
        if host.hasPrefix("www.") { host.removeFirst(4) }
        while host.hasSuffix(".") { host.removeLast() }
        guard host.contains("."), host != "news.google.com", host.contains(where: \.isLetter) else { return "" }
        return host
    }

    static func outletHost(_ a: Article) -> String {
        let h = outletHost(a.site)
        return h.isEmpty ? outletHost(a.link) : h
    }

    static func fromSite(_ a: Article, _ scope: String) -> Bool {
        let d = outletHost(a)
        return d == scope || d.hasSuffix("." + scope)
    }

    private static let politics = Rx(#"\b(?:TBMM|hükümet|meclis|cumhurbaşkan|bakan|siyas|seçim|milletvekil|parti|muhalefet|CHP|MHP|DEM Parti|AK Parti|AKP|İYİ Parti|Erdoğan|Bahçeli|Özgür Özel|İmamoğlu|kurultay|anayasa)"#, ignoreCase: true)
    private static let mixedBusiness: Set<String> = ["Dünya", "Ekonomim", "Patronlar Dünyası", "Borsa Gündem", "Finans Gündem", "Borsa ve Gündem"]
    private static let economy = Rx(
        #"ekonom|ticaret|yatırım|üretim|ihracat|ithalat|hisse|borsa|faiz|istihdam|işsiz|maaş|ücret|şirket|satış|gelir|"# +
        #"dolar|euro\b|lira|petrol|döviz|altın\b|gümüş|endeks|banka|kredi|enflasyon|vergi|piyasa|maliye|finans|"# +
        #"\b(?:zam|bist|spk|fed|imf|bddk|tcmb|kobi|ceo|sgk|bütçe|kirala|sigorta|halka arz)|sermaye|sanayi|sektör|fiyat|holding|temettü"#,
        ignoreCase: true)
    private static let excluded: Set<String> = ["PC Gamer", "GamesRadar+", "TechCrunch", "Space.com", "NASA"]
    private static let turkish = Rx(#"(?-i:[çğıöşüÇĞİÖŞÜ])|\b(?:ve|ile|bir|için|yeni|olan|oldu|etti|ilk|son|daha|kadar|bu|oyun|geldi|yok|var)\b"#, ignoreCase: true)
    private static let english = Rx(#"\b(?:the|and|are|from|with|for|this|that|after|into|has|its|how|why|will|what|you|your|of|to|in|on|is|at)\b"#, ignoreCase: true)

    static func localHeadline(_ topic: String, _ a: Article) -> Bool {
        if excluded.contains(a.source) { return false }
        if !turkish.matches(a.title) && (a.source == "Defence Turkey" || english.findAll(a.title).count >= 2) { return false }
        switch topic {
        case "s:politics": return politics.matches(a.title)
        case "s:economy", "BUSINESS": return !mixedBusiness.contains(a.source) || economy.matches(a.title)
        default: return true
        }
    }
}

/// Reuses parsed feeds for 45 seconds so tabs, the widget and alerts don't download the same feed twice.
actor FeedCache {
    private var slots: [String: (at: Date, stories: [Article])] = [:]
    private var running: [String: Task<[Article], Error>] = [:]

    func load(_ key: String, fetch: @escaping @Sendable () async throws -> [Article]) async throws -> [Article] {
        if let s = slots[key], Date().timeIntervalSince(s.at) < 45, !s.stories.isEmpty { return s.stories }
        if let t = running[key] { return try await t.value }
        let task = Task { try await fetch() }
        running[key] = task
        defer { running[key] = nil }
        let stories = try await task.value
        if !stories.isEmpty {
            slots[key] = (Date(), stories)
            if slots.count > 80 { slots.removeAll() }
        }
        return stories
    }
}
