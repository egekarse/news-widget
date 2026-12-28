import Foundation

/// Settings and small caches, shared with the widget through the app group. Nothing here leaves the phone.
enum AppGroup {
    static let id = "group.com.aegeanworks.gozet"
    static let defaults: UserDefaults = UserDefaults(suiteName: id) ?? .standard
}

/// The colours of the story screen; "app" follows the theme.
enum ReaderTheme: String, Codable, CaseIterable {
    case app, paper, dark, black
}

/// Where a story opens: Gözet's reader, its own browser, or the phone's.
enum OpenMode: String, Codable, CaseIterable {
    case reader, inApp, browser
}

enum AppTheme: String, Codable, CaseIterable {
    case system, light, dark, black
}

/// How many outlets a story needs before it interrupts (Android's Sensitivity).
enum AlertSensitivity: String, Codable, CaseIterable {
    case low, normal, high
    var outlets: Int { switch self { case .low: 5; case .normal: 4; case .high: 3 } }
}

/// Who reads stories aloud: Duru and Ekin once downloaded, or the phone's own voice.
enum VoiceChoice: String, Codable, CaseIterable {
    case yazgi, ema, phone
}

/// An outlet the reader added by its website.
struct CustomOutlet: Codable, Hashable, Identifiable {
    var region: Region
    var name: String
    var url: String
    var id: String { region.rawValue + "|" + url }
}

struct AppSettings: Codable, Equatable {
    /// The only edition. The countries an older version kept are not read.
    var home: Region { .turkiye }
    /// Sections shown after Gündem and Son haberler. A new reader picks them all in the first steps (Ege, Dec 27).
    var topics: [String] = []
    /// What earlier versions began with: a phone that has them and never wrote them down keeps them.
    static let usualTopics = ["WORLD", "s:economy", "s:politics", "TECHNOLOGY", "SCIENCE", "HEALTH", "SPORTS"]
    var internationalWorld = false
    /// Haber dili.
    var language = ContentLanguage.tr
    var textScale: Double = 1.0
    var openMode: OpenMode = .inApp
    /// In Gözet's own browser.
    var adBlock = true
    /// 1 with pictures, 2 the short cards, as Android keeps it.
    var density = 1
    /// Pictures and outlets' marks in the lists.
    var showImages = true
    var readerSerif = true
    var readerTheme: ReaderTheme = .app
    /// Reading mode: the text without pictures.
    var readerTextOnly = false
    var sort: SearchSort = .relevant
    /// Bana Özel learns from what the reader opens. Off, it shows only the followed words.
    var personalize = true
    var theme: AppTheme = .system
    /// A short summary by Gemini in the story, and a sentence of the story for a headline that says nothing.
    var aiSummary = true
    /// SummaryLanguage's name; empty until the reader opens the first summary.
    var summaryLanguage = ""

    /// Outlets turned off, by name.
    var muted: [String] = []
    /// Stories with one of these in the headline stay out everywhere.
    var mutedWords: [String] = []
    /// Followed names and topics: their own screen, a place in Bana Özel, and alerts.
    var followed: [String] = []
    var customOutlets: [CustomOutlet] = []

    var breaking = true
    var digest = true
    var highlights = true
    /// No breaking or followed-topic alerts from 23:00 to 07:00.
    var quietNights = true
    var sensitivity: AlertSensitivity = .normal
    /// Also alerts one outlet carries alone, when it marks them as breaking.
    var singleBreaking = false
    var alertsPerHour = 3
    /// Minutes of the day Günün Özeti comes at, in order.
    var digestTimes = [12 * 60, 21 * 60]

    var voice: VoiceChoice = .yazgi
    /// Listening speed in per cent.
    var speechRate = 100

    /// Terms version accepted on first run, with the time (kept on the phone only).
    var acceptedTerms: String? = nil
    var acceptedAt: Date? = nil
    /// The first steps are behind: categories, sources, reading, voice.
    var onboarded = false

    var widgetTopic: String = Topic.top
    /// The widget's section: Kaynaklarım only while there is an outlet the reader added.
    var widgetSection: String { widgetTopic == Topic.mine && customOutlets.isEmpty ? Topic.top : widgetTopic }

    static let termsVersion = "2026-12-22"

    var hasAccepted: Bool { acceptedTerms == Self.termsVersion }

    init() {}

    /// Missing or unknown fields keep their defaults, so an update that adds a setting never resets the others.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        func v<T: Decodable>(_ k: CodingKeys, _ d: T) -> T { (try? c.decodeIfPresent(T.self, forKey: k)) ?? d }
        topics = v(.topics, Self.usualTopics).filter { !Topic.gone.contains($0) }
        internationalWorld = v(.internationalWorld, internationalWorld); language = v(.language, language)
        textScale = v(.textScale, textScale); openMode = v(.openMode, openMode); adBlock = v(.adBlock, adBlock)
        density = v(.density, density) == 2 ? 2 : 1; showImages = v(.showImages, showImages)
        theme = v(.theme, theme); sort = v(.sort, sort); personalize = v(.personalize, personalize)
        readerSerif = v(.readerSerif, readerSerif); readerTheme = v(.readerTheme, readerTheme)
        readerTextOnly = v(.readerTextOnly, readerTextOnly)
        aiSummary = v(.aiSummary, aiSummary); summaryLanguage = v(.summaryLanguage, summaryLanguage)
        muted = v(.muted, muted); mutedWords = v(.mutedWords, mutedWords); followed = v(.followed, followed)
        customOutlets = v(.customOutlets, customOutlets)
        breaking = v(.breaking, breaking); digest = v(.digest, digest); highlights = v(.highlights, highlights)
        quietNights = v(.quietNights, quietNights); sensitivity = v(.sensitivity, sensitivity)
        singleBreaking = v(.singleBreaking, singleBreaking)
        alertsPerHour = min(10, max(1, v(.alertsPerHour, alertsPerHour)))
        digestTimes = Self.times(v(.digestTimes, digestTimes))
        voice = v(.voice, voice); speechRate = min(300, max(50, v(.speechRate, speechRate)))
        acceptedTerms = try? c.decodeIfPresent(String.self, forKey: .acceptedTerms)
        acceptedAt = try? c.decodeIfPresent(Date.self, forKey: .acceptedAt)
        onboarded = v(.onboarded, onboarded)
        widgetTopic = v(.widgetTopic, widgetTopic)
        if Topic.gone.contains(widgetTopic) { widgetTopic = Topic.top }
    }

    /// Topics used to filter sports and showbiz everywhere.
    var filterTopics: [String] { topics }

    func isMuted(_ outlet: String) -> Bool { muted.contains(outlet) }

    mutating func setMuted(_ outlet: String, _ off: Bool) { setMuted([outlet], off) }

    mutating func setMuted(_ outlets: [String], _ off: Bool) {
        let these = Set(outlets)
        muted = muted.filter { !these.contains($0) } + (off ? outlets : [])
    }

    /// Günün Özeti is off without a time, so an account that holds none still leaves the usual ones.
    static func times(_ list: [Int]) -> [Int] {
        let fits = Set(list.filter { (0..<1440).contains($0) }).sorted()
        return fits.isEmpty ? [12 * 60, 21 * 60] : fits
    }

    /// Changes one of Günün Özeti's times, or adds one when `old` is nil. A time that is there already changes nothing.
    mutating func setDigestTime(_ old: Int?, _ new: Int) {
        guard (0..<1440).contains(new), !digestTimes.contains(new), old == nil || digestTimes.contains(old!) else { return }
        digestTimes = Self.times(digestTimes.filter { $0 != old } + [new])
    }

    static func cleanWord(_ w: String) -> String {
        String(w.split(whereSeparator: \.isWhitespace).joined(separator: " ").prefix(60))
    }

    /// Adds a word once, whatever its capitals.
    static func adding(_ word: String, to list: [String]) -> [String] {
        let w = cleanWord(word)
        guard w.count >= 2, !list.contains(where: { Breaking.norm($0) == Breaking.norm(w) }) else { return list }
        return list + [w]
    }
}

/// Android's AppSettings.shows, prepared once per list.
struct StoryFilter {
    private let names: Set<String>
    private let keys: Set<String>
    private let words: [String]
    private let topics: [String]

    init(_ s: AppSettings) {
        names = Set(s.muted)
        // Google News spells some outlets differently ("Sozcu.com.tr").
        keys = Set(s.muted.map { Gundem.sourceKey(Article(title: "", link: "", source: $0, time: 0)) }.filter { !$0.isEmpty })
        words = s.mutedWords.map(Breaking.norm).filter { !$0.isEmpty }
        topics = s.filterTopics
    }

    /// Not from a hidden outlet and without a hidden word.
    func shows(_ a: Article) -> Bool {
        if !names.isEmpty && (names.contains(a.source) || keys.contains(Gundem.sourceKey(a))) { return false }
        if !words.isEmpty {
            let title = Breaking.norm(a.title)
            if words.contains(where: title.contains) { return false }
        }
        return true
    }

    /// A story stays while another outlet still carries it. Followed topics skip the category filter.
    func apply(_ stories: [Story], categories: Bool = true) -> [Story] {
        stories.compactMap { st in
            if categories && Classify.hidden(st.lead, topics: topics) { return nil }
            let items = st.items.filter(shows)
            return items.isEmpty ? nil : Story(items: items)
        }
    }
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

    // MARK: Alert history, shared by breaking news, highlights and the digest

    struct Sent: Codable {
        var words: [String]
        var at: Date
        var kind: String
        /// The words of the story's other headlines, so it doesn't come again under another outlet's.
        var others: [[String]]?
        /// The category a notification went out under (kind "topic").
        var topic: String?
    }

    /// Notifications of the chosen categories.
    static let topicKind = "topic"
    static func topicAlerts() -> [TopicAlerts.Sent] { sent().compactMap { s in s.topic.map { .init(at: s.at, topic: $0) } } }

    /// When each category's own feed was last read for them.
    static var topicsRead: [String: Date] {
        get { (AppGroup.defaults.dictionary(forKey: "topics.read") as? [String: Date]) ?? [:] }
        set { AppGroup.defaults.set(newValue, forKey: "topics.read") }
    }

    static func sent() -> [Sent] {
        guard let data = AppGroup.defaults.data(forKey: "alerts.sent"),
              let list = try? JSONDecoder().decode([Sent].self, from: data) else { return [] }
        return list
    }

    static func remember(_ a: Article, kind: String, related: [Article] = [], topic: String? = nil) {
        var list = sent().filter { $0.at > Date().addingTimeInterval(-3 * 86_400) }
        func terms(_ a: Article) -> [String] { Array(Breaking.words(Breaking.cleanTitle(a.title))) }
        list.append(Sent(words: terms(a), at: Date(), kind: kind, others: related.filter { $0.link != a.link }.prefix(topic == nil ? 8 : 20).map(terms), topic: topic))
        if let data = try? JSONEncoder().encode(Array(list.suffix(300))) { AppGroup.defaults.set(data, forKey: "alerts.sent") }
    }

    /// What went out in the hour and a half before Günün Özeti's hour, so the bulletin doesn't repeat it right away. The hour itself
    /// counts, not the moment the bulletin is prepared, which can be three hours earlier.
    static func justSent(before slot: Date) -> [Set<String>] {
        sent().filter { $0.kind != quietKind && (0..<90 * 60).contains(slot.timeIntervalSince($0.at)) }.map { Set($0.words) }
    }

    /// Kind of a story that came at night and was only noted, so the morning doesn't start with old alerts.
    static let quietKind = "quiet"

    /// In an alert, or in a Günün Özeti whose time has come.
    static func alreadySent(_ a: Article, now: Date = Date()) -> Bool {
        let w = Breaking.words(Breaking.cleanTitle(a.title))
        return sent().contains { s in ([s.words] + (s.others ?? [])).contains { Breaking.sameStory(Set($0), w) } } ||
            digests().contains { $0.at <= now && $0.says(a) }
    }

    // MARK: What each Günün Özeti said

    /// One bulletin. It is written anew until its time comes, since the bulletin itself is.
    struct Bulletin: Codable {
        var at: Date
        var titles: [String]
        var lines: [[String]]

        init(at: Date, entries: [Digest.Entry]) {
            self.at = at
            titles = entries.flatMap { e in e.related.map { Breaking.norm(Breaking.cleanTitle($0.title)) } + [Breaking.norm(e.line)] }
            lines = entries.map { Array(Breaking.words($0.line)) }
        }

        /// The same headline, or another one that tells the same.
        func says(_ a: Article) -> Bool {
            let title = Breaking.cleanTitle(a.title)
            if titles.contains(Breaking.norm(title)) { return true }
            let w = Breaking.words(title)
            return lines.contains { Breaking.sameStory(Set($0), w) }
        }
    }

    static func digests() -> [Bulletin] {
        guard let data = AppGroup.defaults.data(forKey: "digest.said") else { return [] }
        return (try? JSONDecoder().decode([Bulletin].self, from: data)) ?? []
    }

    static func remember(_ b: Bulletin) {
        saveDigests(digests().filter { $0.at != b.at && $0.at > b.at.addingTimeInterval(-3 * 86_400) } + [b])
    }

    /// Bulletins that were waiting when the reader switched them off never came.
    static func forgetWaitingDigests(now: Date = Date()) { saveDigests(digests().filter { $0.at <= now }) }

    /// A waiting bulletin with nothing left to say.
    static func forgetDigest(at slot: Date) { saveDigests(digests().filter { $0.at != slot }) }

    private static func saveDigests(_ list: [Bulletin]) {
        if let data = try? JSONEncoder().encode(list) { AppGroup.defaults.set(data, forKey: "digest.said") }
    }
}
