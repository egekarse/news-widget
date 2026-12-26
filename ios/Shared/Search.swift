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
    /// The outlets a reader can look up: their own and the ones in the chosen language, the specialist ones too.
    static func directory(_ l: ContentLanguage) -> [Publisher] {
        #if DEBUG
        if StoreDemo.on { return StoreDemo.publishers }
        #endif
        var seen = Set<String>()
        return (own() + general(l) + (l == .en ? [] : TRADE_FEEDS.values.flatMap { $0 }) + (l == .tr ? [] : ENGLISH_FEEDS.values.flatMap { $0 }))
            .sorted { (Gundem.outletQuery($0.name), $0.url) < (Gundem.outletQuery($1.name), $1.url) }
            .filter { seen.insert($0.name).inserted }
    }

    static func matching(_ query: String, in list: [Publisher]) -> [Publisher] {
        let q = Gundem.outletQuery(query)
        return q.isEmpty ? list : list.filter { Gundem.outletQuery($0.name).contains(q) }
    }
}
