import SwiftUI
import WidgetKit

/// Loaded screens and settings. One per app.
@MainActor
final class AppModel: ObservableObject {
    @Published var settings: AppSettings {
        didSet {
            guard settings != oldValue else { return }
            Store.save(settings)
            if settings.customOutlets != oldValue.customOutlets { Feeds.use(settings) }
            if settings.topics != oldValue.topics || settings.countries != oldValue.countries ||
                settings.internationalWorld != oldValue.internationalWorld || settings.customOutlets != oldValue.customOutlets {
                feeds.removeAll()
                raw.removeAll()
            } else if settings.followed != oldValue.followed {
                for k in feeds.keys where k.hasSuffix("|" + Topic.forYou) { feeds[k] = nil; raw[k] = nil }
            }
            // Hiding an outlet or a word needs no download: the lists on screen are filtered again.
            if settings.muted != oldValue.muted || settings.mutedWords != oldValue.mutedWords { filterAgain() }
            if settings.theme != oldValue.theme { applyTheme() }
            if settings.offlineDaily != oldValue.offlineDaily { offlineDailyChanged() }
            WidgetCenter.shared.reloadAllTimelines()
        }
    }
    @Published var feeds: [String: FeedState] = [:]
    @Published var opened: Story?
    @Published var tab = Tab.news
    @Published var saved: [Article] = LocalFiles.saved
    @Published var daily: LocalFiles.Daily? = LocalFiles.daily
    /// Texts on the phone, so the saved list can say which stories open without a connection.
    @Published var ready: Set<String> = []
    /// A short confirmation at the bottom of the screen.
    @Published var notice: String?
    /// The story whose topic the reader is about to follow.
    @Published var following: Article?

    enum Tab: Hashable { case news, search, following, saved }

    /// Loaded lists before the reader's hidden outlets and words are taken out.
    private var raw: [String: [Story]] = [:]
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
            if !args.contains("-keep") { LocalFiles.saved = []; LocalFiles.daily = nil; saved = []; daily = nil }
            debugScreen = ["widget", "settings", "categories", "countries", "legal", "sources"].first { args.contains("-" + $0) }
            // -store shows invented stories (StoreDemo), here and in the widget.
            AppGroup.defaults.set(StoreDemo.on, forKey: StoreDemo.flag)
            if StoreDemo.on { LocalFiles.saved = StoreDemo.saved; saved = StoreDemo.saved }
            if args.contains("-tab-following") { s.followed = StoreDemo.on ? StoreDemo.followed : ["Merkez Bankası", "TÜBİTAK"]; tab = .following }
            if args.contains("-tab-saved") { tab = .saved }
            if args.contains("-search") { tab = .search }
            if args.contains("-black") { s.theme = .black }
            // -check runs a real background pass for followed words, also at night.
            if args.contains("-check") {
                s.followed = ["İstanbul", "Ankara", "Erdoğan", "Türkiye"]
                s.quietNights = false
                AppGroup.defaults.removeObject(forKey: "alerts.sent")
                AppGroup.defaults.set(Date().addingTimeInterval(-6 * 3600), forKey: "following.checked")
            }
            Store.save(s)
        }
        #endif
        settings = s
        Feeds.use(s)
        refreshReady()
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
            do { found = try await Self.fetch(r, topic, settings: s) } catch { Self.trace("\(k): \(error)") }
        }
        // Settings changed meanwhile: these stories may not fit them any more.
        if s.topics != settings.topics || s.internationalWorld != settings.internationalWorld ||
            s.customOutlets != settings.customOutlets || (topic == Topic.forYou && s.followed != settings.followed) {
            await download(r, topic, key: k)
            return
        }
        if found.isEmpty {
            if case .stories = feeds[k] { return }
            feeds[k] = .failed
            return
        }
        raw[k] = found
        found = StoryFilter(settings).apply(found)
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
        async let mixed = Feeds.mix(r, topicIDs: Array(ordered.prefix(6)), count: 80) { !Gundem.isFiller($0.title) }
        async let found = Feeds.searches(Array(settings.followed.prefix(8)), r, window: "2d")
        let about = await found.flatMap { ($0.stories ?? []).prefix(8) }
        let own = Set(settings.customOutlets.map(\.name))
        let stories = group(Feeds.distinctByLink(await mixed + about))
        func score(_ i: Int, _ st: Story) -> Double {
            var n = Double(sources[Gundem.sourceKey(st.lead)] ?? 0) * 0.3 - Double(i) * 0.05
            if own.contains(st.lead.source) { n += 1 }
            // Followed topics come near the top, the newest first, without filling it.
            if settings.followed.contains(where: { w in st.items.contains { Breaking.follows($0.title, w) } }) {
                n += 3 - min(Double(max(0, nowMillis() - st.lead.time)) / 3_600_000, 48) * 0.1 + min(Double(i) * 0.05, 4)
            }
            return n
        }
        return stories.enumerated().map { (score($0.offset, $0.element), $0.element) }.sorted { $0.0 > $1.0 }.map(\.1)
    }

    func open(_ s: Story, topic: String?) {
        Store.noteRead(s.lead, topic: topic)
        opened = s
    }

    // MARK: Hidden outlets and words

    private func filterAgain() {
        let f = StoryFilter(settings)
        for (k, list) in raw where feeds[k] != nil { feeds[k] = .stories(f.apply(list)) }
        let k = key(settings.home, Topic.top)
        if case .stories(let list)? = feeds[k] {
            Store.saveSnapshot(.init(stories: list, updated: loadedAt[k] ?? Date(), region: settings.home, topic: Topic.top))
        }
    }

    func hide(_ outlet: String) {
        settings.setMuted(outlet, true)
        say("sources.hidden_notice")
    }

    // MARK: Saved stories

    func isSaved(_ a: Article) -> Bool { saved.contains { $0.link == a.link } }

    func toggleSaved(_ st: Story) {
        if isSaved(st.lead) {
            saved.removeAll { $0.link == st.lead.link }
            say("saved.removed")
        } else {
            saved.insert(st.lead, at: 0)
            say("saved.added")
        }
        LocalFiles.saved = saved
        fillSaved(st)
    }

    func removeSaved(at offsets: IndexSet) {
        saved.remove(atOffsets: offsets)
        LocalFiles.saved = saved
    }

    private var filling: Task<Void, Never>?

    /// Downloads the texts of saved stories that aren't on the phone, one round at a time.
    func fillSaved(_ story: Story? = nil) {
        let before = filling
        filling = Task {
            await before?.value
            let list = saved.map { a in story.flatMap { $0.lead.link == a.link ? $0 : nil } ?? Story(items: [a]) }
            await Offline.fill(list, home: settings.home)
            refreshReady()
        }
    }

    func refreshReady() {
        ready = Set((saved + (daily?.stories ?? [])).map(\.link).filter(TextCache.has))
    }

    /// When the app comes to the front.
    func resume() {
        TextCache.cleanup(keep: (saved + (daily?.stories ?? [])).map(\.link))
        fillSaved()
        Task { await Offline.daily() }
    }

    func dailyArrived() {
        daily = LocalFiles.daily
        refreshReady()
    }

    private func offlineDailyChanged() {
        if settings.offlineDaily {
            Task { await Offline.daily() }
        } else {
            LocalFiles.daily = nil
            daily = nil
        }
        Offline.schedule()
    }

    // MARK: Notices and theme

    private var noticeTask: Task<Void, Never>?

    func say(_ key: String) {
        notice = NSLocalizedString(key, comment: "")
        noticeTask?.cancel()
        noticeTask = Task {
            try? await Task.sleep(for: .seconds(2.5))
            if !Task.isCancelled { notice = nil }
        }
    }

    /// Set on the windows, so sheets, alerts and Safari follow it too.
    func applyTheme() {
        let style: UIUserInterfaceStyle = switch settings.theme {
        case .system: .unspecified
        case .light: .light
        case .dark, .black: .dark
        }
        for case let scene as UIWindowScene in UIApplication.shared.connectedScenes {
            for w in scene.windows { w.overrideUserInterfaceStyle = style }
        }
    }

    private var rootReady = false
    private var waiting: Story?

    /// A story from the widget or an alert can arrive while the app is still starting. Pushing it before the first
    /// screen is up leaves the window empty, so it waits (also behind the first-run screen).
    private func show(_ s: Story) {
        if rootReady { tab = .news; following = nil; opened = s } else { waiting = s }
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

    /// CI only: why a list could not be loaded, next to the screenshots.
    nonisolated private static func trace(_ line: String) {
        #if DEBUG && targetEnvironment(simulator)
        let path = "/tmp/shots/load-errors.txt"
        let old = (try? String(contentsOfFile: path, encoding: .utf8)) ?? ""
        try? (old + "\(Date()) \(line)\n").write(toFile: path, atomically: true, encoding: .utf8)
        #endif
    }

    func rootAppeared() async {
        guard !rootReady else { return }
        Self.traceLaunch()
        try? await Task.sleep(for: .milliseconds(300))
        rootReady = true
        if let s = waiting { waiting = nil; tab = .news; opened = s }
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
