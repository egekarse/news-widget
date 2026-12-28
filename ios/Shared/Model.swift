import Foundation

/// Mirrors Android's Region (Model.kt). Raw values match the Android enum names for settings exports.
enum Region: String, CaseIterable, Codable, Hashable, Identifiable {
    case world = "WORLD", turkiye = "TURKIYE", spain = "SPAIN", uk = "UK", usa = "USA", germany = "GERMANY",
         france = "FRANCE", italy = "ITALY", netherlands = "NETHERLANDS", austria = "AUSTRIA", belgium = "BELGIUM",
         sweden = "SWEDEN",
         /// No outlets of its own since Dec 28; an outlet a reader added there still carries it.
         kktc = "KKTC"

    var id: String { rawValue }

    var params: (hl: String, gl: String, ceid: String, lang: String) {
        switch self {
        case .world, .usa: return ("en-US", "US", "US:en", "en")
        case .turkiye, .kktc: return ("tr", "TR", "TR:tr", "tr")
        case .spain: return ("es", "ES", "ES:es", "es")
        case .uk: return ("en-GB", "GB", "GB:en", "en")
        case .germany: return ("de", "DE", "DE:de", "de")
        case .france: return ("fr", "FR", "FR:fr", "fr")
        case .italy: return ("it", "IT", "IT:it", "it")
        case .netherlands: return ("nl", "NL", "NL:nl", "nl")
        case .austria: return ("de", "AT", "AT:de", "de")
        case .belgium: return ("nl", "BE", "BE:nl", "nl")
        case .sweden: return ("sv", "SE", "SE:sv", "sv")
        }
    }

}

struct Topic: Hashable, Identifiable {
    let id: String
    var section: String? = nil
    var queries: [String: String]? = nil
    var keyword: String? = nil

    var label: String {
        if let keyword { return keyword }
        if id == Topic.mine { return NSLocalizedString("sources.mine", comment: "") }
        let key = "topic_" + id.replacingOccurrences(of: "s:", with: "").lowercased()
        return NSLocalizedString(key, comment: "")
    }

    static func name(_ id: String) -> String { of(id)?.label ?? id }

    static let forYou = "FORYOU"
    static let top = "TOP"
    static let latest = "LATEST"
    static let world = "WORLD"
    /// Kaynaklarım: only the outlets the reader added. There while there is one.
    static let mine = "MINE"
    /// Sections earlier versions had, here and in the account's list. A reader who chose one loses it on the update.
    static let gone: Set<String> = ["KKTC", "s:kktc"]

    private static func q(_ en: String, _ tr: String, _ es: String, _ de: String, _ fr: String, _ it: String) -> [String: String] {
        ["en": en, "tr": tr, "es": es, "de": de, "fr": fr, "it": it]
    }

    static let presets: [Topic] = [
        Topic(id: forYou),
        Topic(id: top),
        Topic(id: latest),
        Topic(id: mine),
        Topic(id: "WORLD", section: "WORLD"),
        Topic(id: "NATION", section: "NATION"),
        Topic(id: "BUSINESS", section: "BUSINESS"),
        Topic(id: "TECHNOLOGY", section: "TECHNOLOGY"),
        Topic(id: "SCIENCE", section: "SCIENCE"),
        Topic(id: "HEALTH", section: "HEALTH"),
        Topic(id: "SPORTS", section: "SPORTS"),
        Topic(id: "ENTERTAINMENT", section: "ENTERTAINMENT"),
        Topic(id: "s:politics", queries: q("politics", "siyaset", "política", "Politik", "politique", "politica")),
        Topic(id: "s:economy", queries: q("economy", "ekonomi", "economía", "Wirtschaft", "économie", "economia")),
        Topic(id: "s:aviation", queries: q("aviation OR space exploration", "havacılık OR uzay", "aviación OR espacio", "Luftfahrt OR Raumfahrt", "aviation OR espace", "aviazione OR spazio")),
        Topic(id: "s:ai", queries: q("artificial intelligence", "yapay zeka", "inteligencia artificial", "künstliche Intelligenz", "intelligence artificielle", "intelligenza artificiale")),
        Topic(id: "s:crypto", queries: q("cryptocurrency", "kripto para", "criptomonedas", "Kryptowährung", "cryptomonnaie", "criptovalute")),
        Topic(id: "s:climate", queries: q("climate", "iklim", "clima", "Klima", "climat", "clima")),
        Topic(id: "s:travel", queries: q("travel", "seyahat", "viajes", "Reisen", "voyage", "viaggi")),
        Topic(id: "s:gaming", queries: q("video games", "video oyunları", "videojuegos", "Videospiele", "jeux vidéo", "videogiochi")),
        Topic(id: "s:cars", queries: q("cars", "otomobil", "coches", "Autos", "automobile", "auto")),
        Topic(id: "s:startups", queries: ["tr": "Girişimler", "en": "Startups"]),
        Topic(id: "s:energy", queries: ["tr": "Enerji", "en": "Energy"]),
        Topic(id: "s:defense", queries: ["tr": "Savunma sanayii", "en": "Defence industry"]),
        Topic(id: "s:logistics", queries: ["tr": "Lojistik", "en": "Logistics"]),
        Topic(id: "s:marketing", queries: ["tr": "Pazarlama", "en": "Marketing"]),
        Topic(id: "s:culture", queries: q("culture", "kültür sanat", "cultura", "Kultur", "culture", "cultura")),
    ]

    /// Sections a reader can turn on and off (the fixed screens are always there).
    static let choosable: [Topic] = presets.filter { ![forYou, top, latest, mine].contains($0.id) }

    static func of(_ id: String) -> Topic? {
        if let t = presets.first(where: { $0.id == id }) { return t }
        if id.hasPrefix("k:") {
            let word = String(id.dropFirst(2)).trimmingCharacters(in: .whitespaces)
            return word.isEmpty ? nil : Topic(id: id, keyword: word)
        }
        return nil
    }
}

struct Publisher: Hashable, Codable {
    let name: String
    let url: String
}

struct Article: Hashable, Codable, Identifiable {
    var title: String
    var link: String
    var source: String
    /// Milliseconds since 1970, 0 when unknown (as on Android).
    var time: Int64
    var summary: String = ""
    /// Full HTML when the feed carries it. Not stored.
    var content: String = ""
    var image: String = ""
    var site: String = ""

    var id: String { link }

    var date: Date? { time > 0 ? Date(timeIntervalSince1970: TimeInterval(time) / 1000) : nil }

    /// The outlet's icon, used where a story has no picture.
    var icon: String {
        guard let host = URL(string: site.isEmpty ? link : site)?.host, !host.isEmpty, !host.contains("news.google.com") else { return "" }
        return "https://www.google.com/s2/favicons?domain=\(host)&sz=128"
    }

    enum CodingKeys: String, CodingKey { case title, link, source, time, summary, image, site }
}

/// One story and the same story from other outlets, best headline first.
struct Story: Hashable, Identifiable, Codable {
    var items: [Article]
    var id: String { items.first?.link ?? UUID().uuidString }
    var lead: Article { items[0] }
    var picture: String { items.first(where: { !$0.image.isEmpty })?.image ?? "" }
    var outletCount: Int { Set(items.map { Gundem.sourceKey($0) }).count }
}

/// "12 dk", "3 sa", "2 gün": short enough for a card's source line.
func shortAgo(_ t: Int64, now: Int64 = nowMillis()) -> String {
    guard t > 0 else { return "" }
    let minutes = Int(max(0, now - t) / 60_000)
    func s(_ key: String, _ n: Int) -> String { String(format: NSLocalizedString(key, comment: ""), n) }
    if minutes < 1 { return NSLocalizedString("feed.now", comment: "") }
    if minutes < 60 { return s("time.minutes", minutes) }
    if minutes < 24 * 60 { return s("time.hours", minutes / 60) }
    return s("time.days", minutes / (24 * 60))
}

func nowMillis() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

func timeAgo(_ t: Int64) -> String {
    guard t > 0 else { return "" }
    // Some outlets date a story a few minutes ahead: never "in 5 minutes".
    if t > nowMillis() - 60_000 { return NSLocalizedString("feed.now", comment: "") }
    let f = RelativeDateTimeFormatter()
    f.unitsStyle = .abbreviated
    return f.localizedString(for: Date(timeIntervalSince1970: TimeInterval(t) / 1000), relativeTo: Date())
}

extension Article {
    init?(deepLink url: URL) {
        guard url.scheme == "gozet" else { return nil }
        let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
        func v(_ n: String) -> String { items.first { $0.name == n }?.value ?? "" }
        let link = v("link")
        guard link.hasPrefix("https://") || link.hasPrefix("http://") else { return nil }
        self.init(title: v("title"), link: link, source: v("source"), time: Int64(v("time")) ?? 0, image: v("image"))
    }

    var deepLink: URL? {
        var c = URLComponents()
        c.scheme = "gozet"
        c.host = "article"
        c.queryItems = [.init(name: "link", value: link), .init(name: "title", value: title),
                        .init(name: "source", value: source), .init(name: "time", value: String(time)),
                        .init(name: "image", value: image)]
        return c.url
    }
}
