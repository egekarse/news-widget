import Foundation

/// The language the news comes in ("Haber dili"). The app's own language is the phone's.
enum ContentLanguage: String, Codable, CaseIterable, Identifiable {
    case tr = "TR", en = "EN", both = "BOTH"
    var id: String { rawValue }

    /// One or two lists of their own, Turkish first.
    var parts: [ContentLanguage] { self == .both ? [.tr, .en] : [self] }
    /// Google News's edition for one language.
    var edition: Region { self == .en ? .usa : .turkiye }
    var code: String { self == .en ? "en" : "tr" }

    var title: String { NSLocalizedString("language." + rawValue.lowercased(), comment: "") }

    /// The language a headline is in, as far as Türkiye's lists need to tell.
    static func of(_ title: String) -> ContentLanguage { Gundem.foreign(title, "tr") ? .en : .tr }
}

extension Feeds {
    static func english(_ topic: String) -> [Publisher] { ENGLISH_FEEDS[topic] ?? [] }

    /// The outlets behind Gündem and Son haberler.
    static func general(_ l: ContentLanguage) -> [Publisher] {
        l.parts.flatMap { $0 == .en ? english(Topic.top) : outlets(.turkiye) }
    }

    /// A category's own outlets.
    static func specialists(_ topic: String, _ l: ContentLanguage) -> [Publisher] {
        l.parts.flatMap { $0 == .en ? english(topic) : TRADE_FEEDS[topic] ?? [] }
    }

    /// Runs a list in each chosen language at once. One that fails is left out while the other has something.
    private static func each<T: Sendable>(_ l: ContentLanguage, _ load: @escaping @Sendable (ContentLanguage) async throws -> [T]) async throws -> [[T]] {
        if l != .both { return [try await load(l)] }
        async let a = try? load(.tr)
        async let b = try? load(.en)
        let lists = [await a, await b].compactMap { $0 }
        if lists.isEmpty { throw URLError(.cannotLoadFromNetwork) }
        return lists
    }

    /// One from each in turn, each keeping its own order.
    static func alternate<T>(_ lists: [[T]]) -> [T] {
        (0..<(lists.map(\.count).max() ?? 0)).flatMap { i in lists.compactMap { i < $0.count ? $0[i] : nil } }
    }

    static func gundem(_ l: ContentLanguage) async throws -> [Story] {
        alternate(try await each(l) { l in
            if l == .en { return try await englishGundem() }
            return try await gundem(Region.turkiye)
        })
    }

    /// Son haberler stays in the order of time in both languages together too.
    static func latest(_ l: ContentLanguage) async throws -> [Article] {
        let lists = try await each(l) { l in
            if l == .en { return try await newest(english(Topic.top)) }
            return try await fetchLatest(.turkiye)
        }
        return lists.count == 1 ? lists[0] : distinctByLink(lists.flatMap { $0 }).sorted { $0.time > $1.time }
    }

    static func section(_ t: Topic, _ l: ContentLanguage, international: Bool) async throws -> [Article] {
        distinctByLink(alternate(try await each(l) { l in
            if l == .en { return try await englishSection(t) }
            return try await fetchTopic(.turkiye, t, international: international)
        }))
    }

    /// The followed words, looked up in each language.
    static func searches(_ words: [String], _ l: ContentLanguage, window: String) async -> [(word: String, stories: [Article]?)] {
        var out: [(word: String, stories: [Article]?)] = []
        for part in l.parts { out += await searches(words, part.edition, window: window) }
        return out
    }

    /// Google's world page and the outlets, ranked by the same rule as Türkiye's Gündem.
    private static func englishGundem() async throws -> [Story] {
        async let outlets = (try? await newest(english(Topic.top))) ?? []
        let front = (try? await frontPage(.en)) ?? []
        let ranked = Gundem.rank(fresh(front).filter { !Gundem.isFiller($0.title) }, await outlets, language: "en")
        if ranked.isEmpty { throw URLError(.cannotLoadFromNetwork) }
        return ranked
    }

    /// Google News's first stories.
    static func frontPage(_ l: ContentLanguage) async throws -> [Article] {
        try await fetchTopic(l == .en ? .world : .turkiye, Topic.of(Topic.top)!)
    }

    private static func englishSection(_ t: Topic) async throws -> [Article] {
        let own = english(t.id)
        if t.id == Topic.world { return try await world(own.isEmpty ? outlets(.world) : own) }
        let lists = await many(own, window: 72 * 3_600_000, take: 8) { !Gundem.isFiller($0.title) && TopicFilter.fits(t.id, $0) }
        let direct = interleave(lists)
        // No outlet of its own, or hardly any story today: Google News's list for the subject.
        if direct.count >= 8 { return direct }
        let google = (try? await rss(googleURL(.usa, t), google: true).filter { TopicFilter.fits(t.id, $0, search: true) }) ?? []
        let all = distinctByLink(direct + google)
        if all.isEmpty { throw URLError(.cannotLoadFromNetwork) }
        return all
    }
}
