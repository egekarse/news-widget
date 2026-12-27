import SwiftUI
import WidgetKit

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> NewsEntry {
        NewsEntry(date: .now, updated: .now, title: "Gündem", stories: Array(Self.sample.prefix(Self.count(for: context.family))), thumbs: [:])
    }

    func getSnapshot(in context: Context, completion: @escaping (NewsEntry) -> Void) {
        if context.isPreview {
            completion(placeholder(in: context))
            return
        }
        let s = Store.load()
        let snap = Store.snapshot(s.home, s.widgetSection)
        completion(NewsEntry(date: .now, updated: snap?.updated, title: label(s), stories: Array(Self.shown(snap?.stories ?? [], s).prefix(Self.count(for: context.family))), thumbs: [:]))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<NewsEntry>) -> Void) {
        Task {
            let s = Store.load()
            Feeds.use(s)
            let count = Self.count(for: context.family)
            var stories: [Story] = []
            var updated: Date? = nil
            let snap = Store.snapshot(s.home, s.widgetSection)
            if let snap, !snap.stories.isEmpty, Date().timeIntervalSince(snap.updated) < 600, snap.updated > Store.refreshAsked {
                // The app or another widget has just loaded these: no second download.
                stories = snap.stories
                updated = snap.updated
            } else if let fetched = try? await Self.fetch(s), !fetched.isEmpty {
                stories = fetched
                updated = Date()
                Store.saveSnapshot(.init(stories: stories, updated: Date(), region: s.home, topic: s.widgetSection))
            } else if let snap {
                stories = snap.stories
                updated = snap.updated
            }
            let shown = Array(Self.shown(stories, s).prefix(count))
            let thumbs = context.family == .systemSmall ? [:] : await WidgetImages.thumbs(for: shown)
            #if DEBUG
            // The status bar of the store pictures says 9:41.
            if StoreDemo.on { updated = Calendar.current.date(bySettingHour: 9, minute: 38, second: 0, of: .now) }
            #endif
            let entry = NewsEntry(date: .now, updated: updated, title: label(s), stories: shown, thumbs: thumbs)
            completion(Timeline(entries: [entry], policy: .after(Date(timeIntervalSinceNow: 30 * 60))))
        }
    }

    private func label(_ s: AppSettings) -> String {
        Topic.of(s.widgetSection)?.label ?? ""
    }

    /// What the reader's choices leave, without an outlet's English headlines in the Türkiye widget.
    static func shown(_ stories: [Story], _ s: AppSettings) -> [Story] {
        let left = StoryFilter(s).apply(stories)
        // The reader's own outlets stay as they are, English ones too.
        return s.widgetSection == Topic.mine ? left : Gundem.inLanguage(left, s.home.params.lang)
    }

    static func fetch(_ s: AppSettings) async throws -> [Story] {
        let list: [Story]
        if s.widgetSection == Topic.top {
            list = try await Feeds.gundem(s.home)
        } else if s.widgetSection == Topic.kktc {
            list = try await Feeds.gundem(.kktc)
        } else if s.widgetSection == Topic.mine {
            list = try await Feeds.mine().map { Story(items: [$0]) }
        } else if let t = Topic.of(s.widgetSection) {
            let articles = try await Feeds.fetchTopic(s.home, t)
            list = Feeds.onePerStory(Feeds.fresh(articles))
        } else {
            list = []
        }
        return StoryFilter(s).apply(list)
    }

    static func count(for family: WidgetFamily) -> Int {
        switch family {
        case .systemSmall: return 1
        case .systemMedium: return 3
        case .systemLarge: return 5
        case .systemExtraLarge: return 8
        default: return 3
        }
    }

    static let sample: [Story] = [
        "Merkez Bankası faiz kararını açıkladı",
        "İstanbul'da kar yağışı ulaşımı etkiliyor",
        "Meclis'te yeni düzenleme kabul edildi",
        "Avrupa borsaları güne yükselişle başladı",
        "Yerli otomobilde yeni model tanıtıldı",
        "Bilim insanları yeni bir keşif duyurdu",
    ].map { Story(items: [Article(title: $0, link: "https://example.com/\($0.hashValue)", source: "Gözet", time: 0)]) }
}

struct GozetNewsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "GozetNews", provider: Provider()) { NewsWidgetView(entry: $0) }
            .configurationDisplayName("widget.name")
            .description("widget.description")
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

@main
struct GozetWidgets: WidgetBundle {
    var body: some Widget { GozetNewsWidget() }
}
