import Foundation

/// Settings and small caches, shared with the widget through the app group. Nothing here leaves the phone.
enum AppGroup {
    static let id = "group.com.aegeanworks.gozet"
    static let defaults: UserDefaults = UserDefaults(suiteName: id) ?? .standard
}

struct AppSettings: Codable, Equatable {
    var home: Region = .turkiye
    /// Country tabs, the home country first.
    var countries: [Region] = [.turkiye]
    /// Sections shown after Gündem and Son haberler.
    var topics: [String] = ["WORLD", "s:economy", "s:politics", "TECHNOLOGY", "SCIENCE", "HEALTH", "SPORTS"]
    var internationalWorld = false
    var textScale: Double = 1.0
    var openInBrowser = false

    var breaking = true
    var digest = true
    var highlights = true

    /// Terms version accepted on first run, with the time (kept on the phone only).
    var acceptedTerms: String? = nil
    var acceptedAt: Date? = nil

    var widgetCountry: Region = .turkiye
    var widgetTopic: String = Topic.top

    static let termsVersion = "2026-12-22"

    var hasAccepted: Bool { acceptedTerms == Self.termsVersion }

    init() {}

    /// Missing or unknown fields keep their defaults, so an update that adds a setting never resets the others.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        func v<T: Decodable>(_ k: CodingKeys, _ d: T) -> T { (try? c.decodeIfPresent(T.self, forKey: k)) ?? d }
        home = v(.home, home); countries = v(.countries, countries); topics = v(.topics, topics)
        internationalWorld = v(.internationalWorld, internationalWorld)
        textScale = v(.textScale, textScale); openInBrowser = v(.openInBrowser, openInBrowser)
        breaking = v(.breaking, breaking); digest = v(.digest, digest); highlights = v(.highlights, highlights)
        acceptedTerms = try? c.decodeIfPresent(String.self, forKey: .acceptedTerms)
        acceptedAt = try? c.decodeIfPresent(Date.self, forKey: .acceptedAt)
        widgetCountry = v(.widgetCountry, widgetCountry); widgetTopic = v(.widgetTopic, widgetTopic)
        if countries.isEmpty { countries = [home] }
    }

    /// Topics used to filter sports and showbiz everywhere.
    var filterTopics: [String] { topics }
}

enum Store {
    private static let settingsKey = "settings.v1"

    static func load() -> AppSettings {
        guard let data = AppGroup.defaults.data(forKey: settingsKey),
              let s = try? JSONDecoder().decode(AppSettings.self, from: data) else { return AppSettings() }
        return s
    }

    static func save(_ s: AppSettings) {
        if let data = try? JSONEncoder().encode(s) { AppGroup.defaults.set(data, forKey: settingsKey) }
    }

    // MARK: Widget cache

    struct Snapshot: Codable {
        var stories: [Story]
        var updated: Date
        var region: Region
        var topic: String
    }

    static func saveSnapshot(_ s: Snapshot) {
        var trimmed = s
        trimmed.stories = Array(s.stories.prefix(10)).map { st in
            Story(items: Array(st.items.prefix(4)).map { var a = $0; a.summary = String(a.summary.prefix(200)); return a })
        }
        let key = snapshotKey(s.region, s.topic)
        // One list per chosen section; the last few are enough.
        var keys = (AppGroup.defaults.stringArray(forKey: "snapshot.keys") ?? []).filter { $0 != key } + [key]
        while keys.count > 3 { AppGroup.defaults.removeObject(forKey: keys.removeFirst()) }
        AppGroup.defaults.set(keys, forKey: "snapshot.keys")
        if let data = try? JSONEncoder().encode(trimmed) { AppGroup.defaults.set(data, forKey: key) }
    }

    private static func snapshotKey(_ r: Region, _ topic: String) -> String { "snapshot." + r.rawValue + "|" + topic }

    static func snapshot(_ r: Region, _ topic: String) -> Snapshot? {
        guard let data = AppGroup.defaults.data(forKey: snapshotKey(r, topic)) else { return nil }
        return try? JSONDecoder().decode(Snapshot.self, from: data)
    }

    /// The widget's refresh button: headlines from before this moment are not good enough.
    static var refreshAsked: Date {
        get { AppGroup.defaults.object(forKey: "widget.refresh") as? Date ?? .distantPast }
        set { AppGroup.defaults.set(newValue, forKey: "widget.refresh") }
    }

    // MARK: Reading history (for Bana Özel; on the phone only)

    static func noteRead(_ a: Article, topic: String?) {
        var sources = AppGroup.defaults.dictionary(forKey: "read.sources") as? [String: Int] ?? [:]
        let key = Gundem.sourceKey(a)
        if !key.isEmpty { sources[key, default: 0] += 1 }
        AppGroup.defaults.set(sources, forKey: "read.sources")
        if let topic, !["TOP", "LATEST", "FORYOU"].contains(topic) {
            var topics = AppGroup.defaults.dictionary(forKey: "read.topics") as? [String: Int] ?? [:]
            topics[topic, default: 0] += 1
            AppGroup.defaults.set(topics, forKey: "read.topics")
        }
    }

    static func readTopics() -> [String: Int] { AppGroup.defaults.dictionary(forKey: "read.topics") as? [String: Int] ?? [:] }
    static func readSources() -> [String: Int] { AppGroup.defaults.dictionary(forKey: "read.sources") as? [String: Int] ?? [:] }

    static func clearHistory() {
        for k in ["read.sources", "read.topics"] { AppGroup.defaults.removeObject(forKey: k) }
    }

    // MARK: Alert history, shared by breaking news, highlights and the digest

    struct Sent: Codable {
        var words: [String]
        var at: Date
        var kind: String
    }

    static func sent() -> [Sent] {
        guard let data = AppGroup.defaults.data(forKey: "alerts.sent"),
              let list = try? JSONDecoder().decode([Sent].self, from: data) else { return [] }
        return list
    }

    static func remember(_ a: Article, kind: String) {
        var list = sent().filter { $0.at > Date().addingTimeInterval(-3 * 86_400) }
        list.append(Sent(words: Array(Breaking.words(Breaking.cleanTitle(a.title))), at: Date(), kind: kind))
        if let data = try? JSONEncoder().encode(Array(list.suffix(300))) { AppGroup.defaults.set(data, forKey: "alerts.sent") }
    }

    static func alreadySent(_ a: Article) -> Bool {
        let w = Breaking.words(Breaking.cleanTitle(a.title))
        return sent().contains { Breaking.sameStory(Set($0.words), w) }
    }
}
