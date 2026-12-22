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
        let snap = Store.snapshot()
        completion(NewsEntry(date: .now, updated: snap?.updated, title: label(Store.load()), stories: Array((snap?.stories ?? []).prefix(Self.count(for: context.family))), thumbs: [:]))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<NewsEntry>) -> Void) {
        Task {
            let s = Store.load()
            let count = Self.count(for: context.family)
            var stories: [Story] = []
            var updated: Date? = nil
            do {
                stories = try await Self.fetch(s)
                updated = Date()
                if s.widgetTopic == Topic.top && s.widgetCountry == s.home {
                    Store.saveSnapshot(.init(stories: stories, updated: updated!, region: s.widgetCountry, topic: s.widgetTopic))
                }
            } catch {
                if let snap = Store.snapshot(), snap.region == s.widgetCountry, snap.topic == s.widgetTopic {
                    stories = snap.stories
                    updated = snap.updated
                }
            }
            let shown = Array(stories.prefix(count))
            let thumbs = context.family == .systemSmall ? [:] : await WidgetImages.thumbs(for: shown)
            let entry = NewsEntry(date: .now, updated: updated, title: label(s), stories: shown, thumbs: thumbs)
            completion(Timeline(entries: [entry], policy: .after(Date(timeIntervalSinceNow: 15 * 60))))
        }
    }

    private func label(_ s: AppSettings) -> String {
        let section = Topic.of(s.widgetTopic)?.label ?? ""
        return s.countries.count > 1 || s.widgetCountry != s.home ? "\(s.widgetCountry.label) · \(section)" : section
    }

    static func fetch(_ s: AppSettings) async throws -> [Story] {
        let list: [Story]
        if s.widgetTopic == Topic.top {
            list = try await Feeds.gundem(s.widgetCountry)
        } else if let t = Topic.of(s.widgetTopic) {
            let articles = try await Feeds.fetchTopic(s.widgetCountry, t)
            var seen = Set<String>()
            list = Feeds.fresh(articles).filter { seen.insert($0.title.lowercased()).inserted }.map { Story(items: [$0]) }
        } else {
            list = []
        }
        return list.filter { !Classify.hidden($0.lead, topics: s.filterTopics) }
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
