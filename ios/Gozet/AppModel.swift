import SwiftUI
import WidgetKit

/// Loaded screens and settings. One per app.
@MainActor
final class AppModel: ObservableObject {
    @Published var settings: AppSettings {
        didSet {
            guard settings != oldValue else { return }
            Store.save(settings)
            if settings.topics != oldValue.topics || settings.countries != oldValue.countries ||
                settings.internationalWorld != oldValue.internationalWorld { feeds.removeAll() }
            WidgetCenter.shared.reloadAllTimelines()
        }
    }
    @Published var feeds: [String: FeedState] = [:]
    @Published var opened: Story?
    /// Test hooks for CI screenshots, debug builds only (launch arguments, see tools/screenshots.sh):
    /// -fresh forgets the settings; -demo skips the first-run screen and the permission question; -widget, -settings, -categories, -countries,
    /// -legal and -reader open that screen; -topic ID starts on that section;
    /// -outlet NAME opens that outlet's newest story.
    @Published var debugScreen: String?

    enum FeedState: Equatable {
        case loading
        case stories([Story])
        case failed
    }

    init() {
        var s = Store.load()
        #if DEBUG
        let args = ProcessInfo.processInfo.arguments
        if args.contains("-fresh") { s = AppSettings() }
        if args.contains("-demo") {
            s = AppSettings()
            s.acceptedTerms = AppSettings.termsVersion
            s.acceptedAt = Date()
            Store.save(s)
            debugScreen = ["widget", "settings", "categories", "countries", "legal"].first { args.contains("-" + $0) }
        }
        #endif
        settings = s
    }

    static var demo: Bool {
        #if DEBUG
        ProcessInfo.processInfo.arguments.contains("-demo")
        #else
        false
        #endif
    }

    /// The screens of the menu, in order: Bana Özel, Gündem, Son haberler, then the reader's sections.
    var screens: [String] { [Topic.forYou, Topic.top, Topic.latest] + settings.topics.filter { Topic.of($0) != nil } }

    func key(_ r: Region, _ topic: String) -> String { r.rawValue + "|" + topic }

    private var loads: [String: Task<Void, Never>] = [:]
    private var loadedAt: [String: Date] = [:]

    /// Swiping past a section cancels the view's task, so the download runs on its own and is shared.
    func load(_ r: Region, _ topic: String, force: Bool = false) async {
        let k = key(r, topic)
        // News older than ten minutes is refreshed behind the list when the reader comes back to it.
        if !force, case .stories = feeds[k], Date().timeIntervalSince(loadedAt[k] ?? .distantPast) < 600 { return }
        if let running = loads[k] { await running.value; return }
        if feeds[k] == nil || feeds[k] == .failed { feeds[k] = .loading }
        let task = Task { await download(r, topic, key: k) }
        loads[k] = task
        await task.value
        loads[k] = nil
    }

    private func download(_ r: Region, _ topic: String, key k: String) async {
        let s = settings
        var found: [Story] = []
        for attempt in 0..<2 where found.isEmpty {
            // A phone that has just woken up often has no connection for a moment.
            if attempt > 0 { try? await Task.sleep(for: .seconds(2)) }
            found = (try? await Self.fetch(r, topic, settings: s))?.filter { !Classify.hidden($0.lead, topics: s.filterTopics) } ?? []
        }
        // Settings changed meanwhile: these stories may not fit them any more.
        if s.topics != settings.topics || s.internationalWorld != settings.internationalWorld {
            await download(r, topic, key: k)
            return
        }
        if found.isEmpty {
            if case .stories = feeds[k] { return }
            feeds[k] = .failed
            return
        }
        feeds[k] = .stories(found)
        loadedAt[k] = Date()
        if topic == Topic.top && r == s.home {
            Store.saveSnapshot(.init(stories: found, updated: Date(), region: r, topic: topic))
            WidgetCenter.shared.reloadAllTimelines()
        }
    }

    nonisolated static func fetch(_ r: Region, _ topic: String, settings: AppSettings) async throws -> [Story] {
        switch topic {
        case Topic.top:
            return try await Feeds.gundem(r)
        case Topic.forYou:
            return await forYou(r, settings: settings)
        case Topic.latest:
            return try await Feeds.fetchLatest(r).prefix(120).map { Story(items: [$0]) }
        default:
            guard let t = Topic.of(topic) else { return [] }
            let list = try await Feeds.fetchTopic(r, t, international: settings.internationalWorld)
            return group(Feeds.fresh(list))
        }
    }

    /// Same story from several outlets shown as one card, in feed order.
    nonisolated static func group(_ list: [Article]) -> [Story] {
        Breaking.cluster(list, keepAll: true).map { g in
            var keys = Set<String>()
            return Story(items: g.filter { keys.insert(Gundem.sourceKey($0)).inserted || Gundem.sourceKey($0).isEmpty })
        }
    }

    /// Bana Özel: the sections the reader opens most, then the rest, with outlets they read first.
    nonisolated static func forYou(_ r: Region, settings: AppSettings) async -> [Story] {
        let reads = Store.readTopics()
        let sources = Store.readSources()
        let ordered = settings.topics.sorted { (reads[$0] ?? 0) > (reads[$1] ?? 0) }
        let mix = await Feeds.mix(r, topicIDs: Array(ordered.prefix(6)), count: 80) { !Gundem.isFiller($0.title) }
        let stories = group(mix)
        return stories.enumerated().sorted { a, b in
            let sa = Double(sources[Gundem.sourceKey(a.element.lead)] ?? 0) * 0.3 - Double(a.offset) * 0.05
            let sb = Double(sources[Gundem.sourceKey(b.element.lead)] ?? 0) * 0.3 - Double(b.offset) * 0.05
            return sa > sb
        }.map(\.element)
    }

    func open(_ s: Story, topic: String?) {
        Store.noteRead(s.lead, topic: topic)
        opened = s
    }

    private var rootReady = false
    private var waiting: Story?

    /// A story from the widget or an alert can arrive while the app is still starting. Pushing it before the first
    /// screen is up leaves the window empty, so it waits (also behind the first-run screen).
    private func show(_ s: Story) {
        if rootReady { opened = s } else { waiting = s }
    }

    /// CI only: seconds from the start of the process to the first screen, next to the screenshots.
    private static func traceLaunch() {
        #if DEBUG && targetEnvironment(simulator)
        var info = kinfo_proc()
        var size = MemoryLayout<kinfo_proc>.stride
        var mib: [Int32] = [CTL_KERN, KERN_PROC, KERN_PROC_PID, getpid()]
        guard sysctl(&mib, 4, &info, &size, nil, 0) == 0 else { return }
        let t = info.kp_proc.p_starttime
        let started = Double(t.tv_sec) + Double(t.tv_usec) / 1_000_000
        let path = "/tmp/shots/launch-seconds.txt"
        let old = (try? String(contentsOfFile: path, encoding: .utf8)) ?? ""
        let line = String(format: "%.2f\n", Date().timeIntervalSince1970 - started)
        try? (old + line).write(toFile: path, atomically: true, encoding: .utf8)
        #endif
    }

    func rootAppeared() async {
        guard !rootReady else { return }
        Self.traceLaunch()
        try? await Task.sleep(for: .milliseconds(300))
        rootReady = true
        if let s = waiting { waiting = nil; opened = s }
    }

    /// gozet://article?link=…&title=…&source=…
    func handle(_ url: URL) {
        guard url.scheme == "gozet" else { return }
        let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
        func v(_ n: String) -> String { items.first { $0.name == n }?.value ?? "" }
        let link = v("link")
        guard link.hasPrefix("https://") || link.hasPrefix("http://") else { return }
        show(Story(items: [Article(title: v("title"), link: link, source: v("source"), time: Int64(v("time")) ?? 0, image: v("image"))]))
    }
}
