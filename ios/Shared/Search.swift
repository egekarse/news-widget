import Foundation

/// Android's SortMode, for search results.
enum SearchSort: String, Codable, CaseIterable, Identifiable {
    case relevant, popular, recent
    var id: String { rawValue }

    /// A card's date fits its place when the newest come first.
    func order(_ stories: [Story]) -> [Story] {
        func newest(_ s: Story) -> Int64 { s.items.map(\.time).max() ?? 0 }
        switch self {
        case .relevant: return stories
        case .popular:
            return stories.sorted { ($0.outletCount, newest($0)) > ($1.outletCount, newest($1)) }
        case .recent:
            return stories.map { Story(items: $0.items.sorted { $0.time > $1.time }) }.sorted { $0.lead.time > $1.lead.time }
        }
    }
}

extension Feeds {
    /// The outlets a reader can look up in a country: theirs, the country's and, in Türkiye, the specialist ones.
    static func directory(_ r: Region) -> [Publisher] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.publishers }
        #endif
        var seen = Set<String>()
        return (outlets(r) + (r == .turkiye ? TRADE_FEEDS.values.flatMap { $0 } : []))
            .sorted { (Gundem.outletQuery($0.name), $0.url) < (Gundem.outletQuery($1.name), $1.url) }
            .filter { seen.insert($0.name).inserted }
    }

    static func matching(_ query: String, in list: [Publisher]) -> [Publisher] {
        let q = Gundem.outletQuery(query)
        return q.isEmpty ? list : list.filter { Gundem.outletQuery($0.name).contains(q) }
    }

    /// An outlet's last week from all its feeds, or from Google News for its site when they give nothing (Outlet.kt latest).
    static func latest(of name: String, _ r: Region) async throws -> [Article] {
        var urls = Set<String>()
        // Google News spells some outlets differently ("Sozcu.com.tr").
        func key(_ n: String) -> String { Gundem.sourceKey(Article(title: "", link: "", source: n, time: 0)) }
        let wanted = key(name)
        let feeds = (outlets(r) + outlets(.kktc) + outlets(.world) + TRADE_FEEDS.values.flatMap { $0 })
            .filter { ($0.name == name || key($0.name) == wanted) && urls.insert($0.url).inserted }
        let now = nowMillis()
        let lists: [[Article]?] = await withTaskGroup(of: [Article]?.self) { group in
            for p in feeds { group.addTask { try? await publisher(p) } }
            var out: [[Article]?] = []
            for await l in group { out.append(l) }
            return out
        }
        let recent: ClosedRange<Int64> = (now - 7 * 86_400_000)...(now + 900_000)
        var found: [Article] = []
        for list in lists { found += (list ?? []).filter { $0.time == 0 || recent.contains($0.time) } }
        if found.isEmpty {
            if let host = feeds.map({ siteScope($0) ?? outletHost($0.url) }).first(where: { !$0.isEmpty }) {
                found = try await search(r, "site:" + host, window: "7d").filter { fromSite($0, host) }
            } else {
                found = try await search(r, "\"" + name + "\"", window: "7d").filter { key($0.source) == wanted }
            }
        }
        let newest = distinctByLink(found).sorted { $0.time > $1.time }.prefix(100)
        return newest.map { (story: Article) -> Article in var a = story; a.source = name; return a }
    }
}
