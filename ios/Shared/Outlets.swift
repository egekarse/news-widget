import Foundation

/// One outlet on its own: finding its feed, and its stories when the feed is slow, shut or short.
extension Feeds {
    /// Sites whose feed isn't announced on their front page or that turn an app away there, with the outlet's own address.
    /// VG247's feeds stopped in June 2026 while the site goes on, so it comes from Google News. The other two are where the shared
    /// check of Dec 27 found them (davranis.md, 26a).
    static let known: [String: Publisher] = {
        var all: [String: Publisher] = [
            "vg247.com": Publisher(name: "VG247", url: siteSearch("vg247.com", .usa, window: "14d")),
            "polygon.com": Publisher(name: "Polygon", url: "https://www.polygon.com/feed/"),
            "digitalfoundry.net": Publisher(name: "Digital Foundry", url: "https://www.digitalfoundry.net/feed"),
        ]
        for p in ENGLISH_FEEDS.keys.sorted().flatMap({ ENGLISH_FEEDS[$0] ?? [] }) + Region.allCases.flatMap({ PUBLISHERS[$0] ?? [] }) + TRADE_FEEDS.keys.sorted().flatMap({ TRADE_FEEDS[$0] ?? [] }) {
            var host = outletHost(p.url)
            for start in ["feeds.", "feed.", "rss."] where host.hasPrefix(start) { host.removeFirst(start.count) }
            if !host.isEmpty, all[host] == nil { all[host] = p }
        }
        return all
    }()

    /// An outlet kept with a Google News search because its own feed wasn't found gets the feed known by now.
    static func mended(_ p: Publisher) -> Publisher {
        guard let host = siteScope(p), let own = known[host], own.url != p.url else { return p }
        return Publisher(name: p.name, url: own.url)
    }

    /// Whether a feed goes on: something from the last two weeks, or stories without a date.
    static func goesOn(_ list: [Article], now: Int64 = nowMillis()) -> Bool {
        recent(list, now: now) > 0
    }

    static func recent(_ list: [Article], now: Int64 = nowMillis()) -> Int {
        list.filter { $0.time <= 0 || $0.time > now - 14 * 86_400_000 }.count
    }

    static func host(of p: Publisher) -> String { siteScope(p) ?? outletHost(p.url) }

    /// Where a site usually keeps its feed, the likeliest first.
    static func usualFeeds(_ host: String) -> [String] {
        ["/feed", "/rss", "/rss.xml", "/feed.xml", "/feeds/news", "/feed/news", "/index.xml", "/atom.xml"]
            .flatMap { path in ["https://www.\(host)\(path)", "https://\(host)\(path)"] }
    }

    /// Google News keeps another list for each language: a Turkish site is looked up in Türkiye's first, any other in the
    /// American one.
    static func editions(_ host: String) -> [Region] {
        let r = suggestedRegion(host)
        if host.hasSuffix(".tr") || r == .turkiye || r == .kktc { return [.turkiye, .usa] }
        if let r, r != .usa { return [r, .usa, .turkiye] }
        return [.usa, .turkiye]
    }

    static func siteSearch(_ host: String, _ r: Region, window: String) -> String {
        "https://news.google.com/rss/search?q=" + enc("site:\(host) when:\(window)") + "&" + loc(r)
    }

    /// A site's stories from Google News, from the first edition that has any. Throws only when none could be reached.
    static func onGoogle(_ host: String, window: String = "7d") async throws -> [Article] {
        var failure: Error?
        for r in editions(host) {
            do {
                let list = try await rss(siteSearch(host, r, window: window), google: true).filter { fromSite($0, host) }
                if !list.isEmpty { return list }
            } catch { failure = error }
        }
        if let failure { throw failure }
        return []
    }

    /// The outlet under any of the names the feeds use for it ("Sozcu.com.tr").
    static func feeds(of name: String) -> [Publisher] {
        func key(_ n: String) -> String { Gundem.sourceKey(Article(title: "", link: "", source: n, time: 0)) }
        let wanted = key(name)
        var urls = Set<String>()
        return everyOutlet()
            .filter { ($0.name == name || key($0.name) == wanted) && urls.insert($0.url).inserted }
    }

    /// An outlet's stories, the newest first: everything its own feeds hold, filled up from Google News when little of
    /// that is recent. A site
    /// that doesn't answer this time gives what it gave before.
    static func latest(of name: String) async throws -> [Article] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.feed() }
        #endif
        let feeds = feeds(of: name)
        let lists: [[Article]] = await withTaskGroup(of: (Int, [Article]).self) { group in
            for (i, p) in feeds.enumerated() { group.addTask { (i, (try? await publisher(p, patient: true)) ?? []) } }
            var out = Array(repeating: [Article](), count: feeds.count)
            for await (i, l) in group { out[i] = l }
            return out
        }
        var found = lists.flatMap { $0 }
        let host = feeds.map(host(of:)).first { !$0.isEmpty }
        if recent(found) < 20 {
            do {
                if let host { found += try await onGoogle(host) }
                else if found.isEmpty {
                    let wanted = Gundem.sourceKey(Article(title: "", link: "", source: name, time: 0))
                    found = try await search(.turkiye, "\"" + name + "\"", window: "7d").filter { Gundem.sourceKey($0) == wanted }
                }
            } catch where found.isEmpty {
                if let before = kept(name) { return before }
                throw error
            } catch {}
        }
        let list = Array(oneOfEach(found, source: name).prefix(150))
        if list.isEmpty { return kept(name) ?? [] }
        keep(name, list)
        return list
    }

    /// The newest first, a story once: Google's copy of one the feed holds goes.
    /// A search inside one outlet: its own recent stories with the words and Google News for its site, newest first.
    static func find(_ words: String, in name: String) async throws -> [Article] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.search(words) }
        #endif
        var q = NewsQuery()
        q.words = words
        async let recent = try? await latest(of: name)
        let host = feeds(of: name).map(host(of:)).first { !$0.isEmpty }
        var google: [Article]?
        if let host {
            let u = "https://news.google.com/rss/search?q=" + enc(q.google(hosts: [host])) + "&" + loc(editions(host)[0])
            // An empty answer is asked for once more: Google now and then gives one for words it knows.
            for _ in 0..<2 where google?.isEmpty ?? true { google = (try? await rss(u, google: true).filter { fromSite($0, host) && !isListing($0.title) }) ?? google }
        }
        let own = await recent
        if own == nil && google == nil { throw URLError(.cannotLoadFromNetwork) }
        return oneOfEach((own ?? []).filter { q.finds($0) } + (google ?? []), source: name)
    }

    static func oneOfEach(_ list: [Article], source: String? = nil) -> [Article] {
        var titles = Set<String>()
        let limit = nowMillis() + 900_000
        return distinctByLink(list)
            .filter { $0.time <= limit && titles.insert(Breaking.norm(Breaking.cleanTitle($0.title))).inserted }
            .sorted { $0.time > $1.time }
            .map { a in
                var a = a
                if let source { a.source = source }
                return a
            }
    }

    private static let keptLock = NSLock()
    nonisolated(unsafe) private static var keptLists: [String: [Article]] = [:]
    private static func kept(_ name: String) -> [Article]? { keptLock.withLock { keptLists[name] } }
    private static func keep(_ name: String, _ list: [Article]) { keptLock.withLock { keptLists[name] = list } }
}
