import Foundation

/// Android's SortMode, for search results.
enum SearchSort: String, CaseIterable, Identifiable {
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
        let feeds = (outlets(r) + TRADE_FEEDS.values.flatMap { $0 }).filter { $0.name == name && urls.insert($0.url).inserted }
        let now = nowMillis()
        let lists: [[Article]?] = await withTaskGroup(of: [Article]?.self) { group in
            for p in feeds { group.addTask { try? await publisher(p) } }
            var out: [[Article]?] = []
            for await l in group { out.append(l) }
            return out
        }
        var found = lists.compactMap { $0 }.flatMap { $0 }
            .filter { $0.time == 0 || ($0.time >= now - 7 * 86_400_000 && $0.time <= now + 900_000) }
        if found.isEmpty {
            let host = feeds.lazy.map { siteScope($0) ?? outletHost($0.url) }.first { !$0.isEmpty }
            let list = try await search(r, host.map { "site:" + $0 } ?? "\"\(name)\"", window: "7d")
            found = list.filter { a in host.map { fromSite(a, $0) } ?? (a.source == name) }
        }
        return distinctByLink(found).sorted { $0.time > $1.time }.prefix(100).map { var a = $0; a.source = name; return a }
    }
}
