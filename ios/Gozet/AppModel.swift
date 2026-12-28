import SwiftUI
import WidgetKit

/// The screens opened over the four tabs.
enum Route: Hashable {
    /// `here` keeps a saved story in Gözet also when stories normally open in the browser.
    case story(Story, here: Bool)
    /// The outlet's own page in Gözet's browser.
    case site(Story, link: String)
    case outlet(String)
    case notices
    case settings(SettingsPage)
}

/// The panels that rise from the bottom.
enum AppSheet: Identifiable {
    case actions(Story)
    /// The reader's own three dots: follow and hide only.
    case more(Story)
    case outlets(Story)
    case follow(Article?)
    case reading
    /// Before the first summary: its language. The closure opens the summary.
    case summaryLanguage(() -> Void)
    case alertFrequency
    case digestTimes
    case player
    case listenSpeed
    case settingsSearch
    case advancedSearch
    /// The outlets of advanced search, opened from it and going back to it.
    case searchOutlets
    /// Its first and last day, likewise.
    case searchFrom, searchTo

    var id: String {
        switch self {
        case .actions(let s): "actions" + s.id
        case .more(let s): "more" + s.id
        case .outlets(let s): "outlets" + s.id
        case .follow(let a): "follow" + (a?.link ?? "")
        case .reading: "reading"
        case .summaryLanguage: "summaryLanguage"
        case .alertFrequency: "alertFrequency"
        case .digestTimes: "digestTimes"
        case .player: "player"
        case .listenSpeed: "listenSpeed"
        case .settingsSearch: "settingsSearch"
        case .advancedSearch: "advancedSearch"
        case .searchOutlets: "searchOutlets"
        case .searchFrom: "searchFrom"
        case .searchTo: "searchTo"
        }
    }
}

/// Loaded screens and settings. One per app.
@MainActor
final class AppModel: ObservableObject {
    @Published var settings: AppSettings {
        didSet {
            guard settings != oldValue else { return }
            Store.save(settings)
            Account.shared.changed()
            if settings.customOutlets != oldValue.customOutlets { Feeds.use(settings) }
            if settings.topics != oldValue.topics || settings.internationalWorld != oldValue.internationalWorld || settings.language != oldValue.language ||
                settings.customOutlets != oldValue.customOutlets {
                feeds.removeAll()
                raw.removeAll()
            } else if settings.followed != oldValue.followed || settings.personalize != oldValue.personalize {
                feeds[Topic.forYou] = nil
                raw[Topic.forYou] = nil
            }
            // Hiding an outlet or a word needs no download: the lists on screen are filtered again.
            if settings.muted != oldValue.muted || settings.mutedWords != oldValue.mutedWords { filterAgain() }
            if settings.theme != oldValue.theme || settings.readerTheme != oldValue.readerTheme { applyTheme() }
            WidgetCenter.shared.reloadAllTimelines()
        }
    }
    @Published var feeds: [String: FeedState] = [:]
    @Published var tab = Tab.news
    /// The section open in Akış.
    @Published var section = Topic.top
    @Published var path: [Route] = [] {
        didSet { if case .story? = path.last { readerOpen = true } else { readerOpen = false } }
    }
    @Published var sheet: AppSheet?
    /// The feed's side menu.
    @Published var menuOpen = false
    @Published var saved: [Article] = LocalFiles.saved
    /// What Bana Özel learned. Only on the phone.
    @Published private(set) var interests = LocalFiles.interests
    /// Addresses of the stories opened lately; their headlines are paler in the lists.
    @Published private(set) var read = Set(LocalFiles.opened)
    @Published private(set) var notices: [Notice] = LocalFiles.notices
    @Published private(set) var noticesSeen = AppGroup.defaults.object(forKey: "notices.seen") as? Date ?? .distantPast
    /// Counts taps on the tab already open: its list goes back to the top.
    @Published var topTaps = 0
    let places = FeedPlaces()
    /// Sentences chosen in place of headlines that say nothing, by the story's address, and the ones whose own headline is asked for.
    @Published private(set) var chosen: [String: String] = [:]
    @Published var ownTitles: Set<String> = []
    /// The first steps, opened again.
    @Published private(set) var setupAgain = false
    /// The tour's open step, and where the thing it shows is on the screen.
    @Published var tour: TourStep?
    @Published var tourFrame = CGRect.zero
    var tourWaits = false
    /// A short confirmation at the bottom of the screen.
    @Published var notice: String?
    /// Ara's words and filters, and the search whose results are on the screen. Gone when the app closes.
    @Published var search = NewsQuery()
    /// The same while Gelişmiş arama is open.
    @Published var draft = NewsQuery()
    /// What stands in its field.
    @Published var searchText = ""
    @Published var asked: NewsQuery?

    enum Tab: Hashable, CaseIterable { case news, search, saved, settings }

    /// Loaded lists before the reader's hidden outlets and words are taken out.
    private var raw: [String: [Story]] = [:]
    /// The story chosen for the top of each list when it was loaded, with its best headline first.
    private var featured: [String: (id: Story.ID, story: Story)] = [:]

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
            s.onboarded = !args.contains("-setup")
            if s.onboarded || args.contains("-picked") { s.topics = AppSettings.usualTopics }
            if args.contains("-tour") { tourWaits = true }
            if !args.contains("-keep") {
                LocalFiles.saved = []; LocalFiles.notices = []; LocalFiles.opened = []; LocalFiles.interests = Interests()
                saved = []; notices = []; read = []; interests = Interests()
            }
            // -store shows invented stories (StoreDemo), here and in the widget.
            AppGroup.defaults.set(StoreDemo.on, forKey: StoreDemo.flag)
            AppGroup.defaults.set(StoreDemo.local, forKey: StoreDemo.localFlag)
            if StoreDemo.on {
                LocalFiles.saved = StoreDemo.saved
                saved = StoreDemo.saved
                s.followed = StoreDemo.followed
                LocalFiles.notices = StoreDemo.notices
                notices = StoreDemo.notices
                AppGroup.defaults.removeObject(forKey: "notices.seen")
                noticesSeen = .distantPast
                read = StoreDemo.read
            }
            // Debug launch arguments for CI pictures (tools/screenshots.sh).
            if args.contains("-followed") { s.followed = StoreDemo.on ? StoreDemo.followed : ["Merkez Bankası", "TÜBİTAK"] }
            if args.contains("-tab-saved") { tab = .saved }
            if args.contains("-tab-settings") || args.contains("-settings") { tab = .settings }
            let pages: [(String, Route)] = [("-categories", .settings(.categories)), ("-sources", .settings(.sources)),
                                            ("-notifications", .settings(.notifications)), ("-about", .settings(.about)),
                                            ("-legal", .settings(.legal(LegalDoc.privacy.id))), ("-textsize", .settings(.reading(.text))),
                                            ("-theme", .settings(.reading(nil))), ("-words", .settings(.followed)),
                                            ("-language", .settings(.sources)), ("-feedwords", .settings(.feed)), ("-general", .settings(.general)),
                                            ("-outletpage", .outlet("Anadolu Ajansı")), ("-notices", .notices), ("-widget", .settings(.widgetPreview))]
            path = pages.filter { args.contains($0.0) }.map(\.1)
            if args.contains("-mine") {
                s.customOutlets = [CustomOutlet(region: .usa, name: "GameSpot", url: "https://www.gamespot.com/feeds/news"),
                                   CustomOutlet(region: .turkiye, name: "Webrazzi", url: "https://webrazzi.com/feed/")]
                section = Topic.mine
            }
            if args.contains("-english") { s.language = .en }
            if args.contains("-impersonal") { s.personalize = false; s.followed = [] }
            if args.contains("-follow") { sheet = .follow(nil) }
            // The drawing's sections in its order, then all the others and a word.
            if args.contains("-sidemenu") {
                let drawn = ["WORLD", "s:economy", "BUSINESS", "TECHNOLOGY", "SCIENCE", "HEALTH", "SPORTS", "ENTERTAINMENT", "s:politics", "s:culture", "s:travel", "s:aviation"]
                s.topics = drawn + Topic.choosable.map(\.id).filter { !drawn.contains($0) } + ["k:Merkez Bankası"]
            }
            if let i = args.firstIndex(of: "-topic"), i + 1 < args.count, Topic.choosable.contains(where: { $0.id == args[i + 1] }), !s.topics.contains(args[i + 1]) {
                s.topics.append(args[i + 1])
            }
            if args.contains("-search") { tab = .search }
            if args.contains("-accountpage") { path = [.settings(.account)] }
            if args.contains("-black") { s.theme = .black }
            if args.contains("-dark") { s.theme = .dark }
            if args.contains("-phonevoice") { s.voice = .phone }
            if args.contains("-ekin") { s.voice = .ema }
            if args.contains("-summary") { s.summaryLanguage = SummaryLanguage.original.rawValue }
            if args.contains("-openin") { path = [.settings(.reading(.open))] }
            if args.contains("-frequency") { path = [.settings(.notifications)]; sheet = .alertFrequency }
            if args.contains("-compact") { s.density = 2 }
            if args.contains("-nopictures") { s.showImages = false }
            // Most pictures and tests are of the reader; -firstopen keeps what a new reader gets.
            if !args.contains("-inapp"), !args.contains("-firstopen") { s.openMode = .reader }
            if args.contains("-find") { tab = .settings; sheet = .settingsSearch }
            if args.contains("-feedback") { path = [.settings(.feedback)] }
            if args.contains("-voices") { path = [.settings(.voice)] }
            if args.contains("-digesttimes") { path = [.settings(.notifications)]; sheet = .digestTimes }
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
        #if DEBUG
        if args.contains("-filters") {
            search.words = "deprem İzmir"; search.without = "magazin"; search.when = .range
            search.outlets = ["Anadolu Ajansı", "NTV", "BBC Türkçe"]
            if args.contains("-week") { search.when = .week }
        }
        draft = search
        if args.contains("-advanced") { sheet = .advancedSearch }
        if args.contains("-chooseoutlets") { sheet = .searchOutlets }
        #endif
        LocalFiles.removeDaily()
    }

    static var demo: Bool {
        #if DEBUG
        ProcessInfo.processInfo.arguments.contains("-demo")
        #else
        false
        #endif
    }

    /// A section chosen in the menu, from the top of its list.
    func show(section id: String) {
        menuOpen = false
        section = id
        topTaps += 1
    }

    /// The screens of the menu, in order: Bana Özel, Gündem, Son haberler, Kaynaklarım, then the reader's sections.
    var screens: [String] { ownScreens + settings.topics.filter { Topic.of($0) != nil } }

    /// Kaynaklarım comes with the first outlet the reader adds and goes with the last.
    var ownScreens: [String] { [Topic.forYou, Topic.top, Topic.latest] + (settings.customOutlets.isEmpty ? [] : [Topic.mine]) }

    private var loads: [String: Task<Void, Never>] = [:]
    private var loadedAt: [String: Date] = [:]

    /// Swiping past a section cancels the view's task, so the download runs on its own and is shared.
    func load(_ topic: String, force: Bool = false) async {
        // News older than ten minutes is refreshed behind the list when the reader comes back to it.
        // A list the reader has moved keeps its stories for an hour: back from one, they find it where they left it.
        if !force, case .stories = feeds[topic], Date().timeIntervalSince(loadedAt[topic] ?? .distantPast) < (places.moved.contains(topic) ? 3600 : 600) {
            if topic == Topic.forYou && forYouStale && !places.moved.contains(topic) { rankForYou() }
            return
        }
        if let running = loads[topic] { await running.value; return }
        if feeds[topic] == nil || feeds[topic] == .failed { feeds[topic] = .loading }
        let task = Task { await download(topic) }
        loads[topic] = task
        await task.value
        loads[topic] = nil
    }

    /// The sections one swipe away: the pages themselves start only when they come into sight, so a new section stood empty first and
    /// its pictures came last (measured, Dec 27). Their lists and first pictures are fetched while the open section is read.
    func prepare(around topic: String) async {
        await load(topic)
        aheadPictures(topic, 4..<14)
        let all = screens
        guard let here = all.firstIndex(of: topic), !Pictures.saving else { return }
        for i in [here + 1, here - 1] where all.indices.contains(i) && !Task.isCancelled {
            await load(all[i])
            aheadPictures(all[i], 0..<6)
        }
    }

    private func aheadPictures(_ topic: String, _ places: Range<Int>) {
        guard case .stories(let list)? = feeds[topic], settings.showImages, settings.density == 1 else { return }
        Pictures.ahead(arranged(topic, list).enumerated().filter { places.contains($0.offset) }.map { i, st in
            (url: st.picture.isEmpty && i > 0 ? PagePictures.known(st.lead.link) ?? "" : st.picture, pixels: i == 0 ? Pictures.hero : Pictures.row)
        })
    }

    private func download(_ topic: String) async {
        let s = settings
        var found: [Story] = []
        for attempt in 0..<2 where found.isEmpty {
            // A phone that has just woken up often has no connection for a moment.
            if attempt > 0 { try? await Task.sleep(for: .seconds(2)) }
            do {
                if topic == Topic.forYou {
                    let (pool, reached) = await Self.forYouPool(s)
                    forYouPool = pool
                    found = await Self.rank(pool, s, interests, read)
                    // Everything read or hidden is an empty list, not a lost connection.
                    if reached && found.isEmpty { break }
                    if !reached { throw URLError(.cannotLoadFromNetwork) }
                } else {
                    found = try await Self.fetch(topic, settings: s)
                }
            } catch { Self.trace("\(topic): \(error)") }
        }
        // Settings changed meanwhile: these stories may not fit them any more.
        if s.topics != settings.topics || s.internationalWorld != settings.internationalWorld || s.language != settings.language ||
            s.customOutlets != settings.customOutlets ||
            (topic == Topic.forYou && (s.followed != settings.followed || s.personalize != settings.personalize)) {
            await download(topic)
            return
        }
        if found.isEmpty && !(topic == Topic.forYou && (!forYouPool.isEmpty || !s.personalize)) {
            if case .stories = feeds[topic] { return }
            feeds[topic] = .failed
            return
        }
        if topic == Topic.forYou { forYouStale = false }
        loadedAt[topic] = Date()
        put(topic, found)
        if topic == Topic.top { saveWidgetStories() }
    }

    /// Shows a loaded list: hidden outlets and words taken out, the story for the top chosen.
    private func put(_ topic: String, _ stories: [Story]) {
        raw[topic] = stories
        let list = StoryFilter(settings).apply(stories)
        featured[topic] = nil
        if ![Topic.latest, Topic.forYou, Topic.mine].contains(topic), let f = Gundem.featured(list) {
            var items = f.items
            if let best = Gundem.headline(items, ContentLanguage.of(f.lead.title).code), let i = items.firstIndex(of: best), i > 0 {
                items.remove(at: i)
                items.insert(best, at: 0)
            }
            featured[topic] = (f.id, Story(items: items))
        }
        feeds[topic] = .stories(list)
    }

    private func saveWidgetStories() {
        // The widget stays in Turkish and loads its own news when Gündem is in another language.
        guard settings.language == .tr, case .stories(let list)? = feeds[Topic.top] else { return }
        Store.saveSnapshot(.init(stories: list, updated: loadedAt[Topic.top] ?? Date(), region: .turkiye, topic: Topic.top))
        WidgetCenter.shared.reloadAllTimelines()
    }

    /// The list in the reader's order. The chosen story leads, except where the order is by time or Bana Özel's own.
    func arranged(_ topic: String, _ list: [Story]) -> [Story] {
        var out = settings.sort.order(list)
        if settings.sort != .recent, let f = featured[topic], let i = out.firstIndex(where: { $0.id == f.id }) {
            out.remove(at: i)
            out.insert(f.story, at: 0)
        }
        return out
    }

    nonisolated static func fetch(_ topic: String, settings: AppSettings) async throws -> [Story] {
        switch topic {
        case Topic.top:
            return try await Feeds.gundem(settings.language)
        case Topic.latest:
            return try await Feeds.latest(settings.language).prefix(120).map { Story(items: [$0]) }
        case Topic.mine:
            return try await Feeds.mine().prefix(200).map { Story(items: [$0]) }
        default:
            guard let t = Topic.of(topic) else { return [] }
            let list = try await Feeds.section(t, settings.language, international: settings.internationalWorld)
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

    // MARK: Bana Özel

    private var forYouPool: [ForYou.Candidate] = []
    /// A mark or a followed word changed what the list should hold; it is put in order again on the next visit.
    private var forYouStale = false

    /// Candidates from the followed words, the reader's sections and the outlets (ForYou.kt). With learning off, only from
    /// the followed words. Also says whether anything could be reached.
    nonisolated private static func forYouPool(_ s: AppSettings) async -> (pool: [ForYou.Candidate], reached: Bool) {
        let own = Set(s.customOutlets.map(\.name))
        async let found = Feeds.searches(Array(s.followed.prefix(8)), s.language, window: "2d")
        var pool: [ForYou.Candidate] = []
        var reached = !s.personalize && s.followed.isEmpty
        if s.personalize {
            async let outlets = try? Feeds.latest(s.language)
            await withTaskGroup(of: [ForYou.Candidate]?.self) { group in
                for id in s.topics {
                    guard let t = Topic.of(id) else { continue }
                    group.addTask {
                        guard let list = try? await Feeds.section(t, s.language, international: s.internationalWorld) else { return nil }
                        return list.prefix(12).map { .init(article: $0, score: 2.5, why: "t:" + id) }
                    }
                }
                for await part in group { if let part { reached = true; pool += part } }
            }
            if let list = await outlets {
                reached = true
                pool += list.prefix(60).map { .init(article: $0, score: own.contains($0.source) ? 3 : 0, why: "o") }
            }
        }
        for (_, list) in await found {
            guard let list else { continue }
            reached = true
            pool += list.prefix(8).map { .init(article: $0, score: 6, why: "k") }
        }
        return (pool.filter { !Gundem.isFiller($0.article.title) }, reached)
    }

    nonisolated private static func rank(_ pool: [ForYou.Candidate], _ s: AppSettings, _ interests: Interests, _ read: Set<String>) async -> [Story] {
        await Task.detached(priority: .userInitiated) {
            ForYou.rank(pool, filter: StoryFilter(s), read: read, followed: s.followed) { s.personalize ? interests.score($0) : 0 }
        }.value
    }

    private func rankForYou() {
        guard !forYouPool.isEmpty else { return }
        forYouStale = false
        Task {
            let list = await Self.rank(forYouPool, settings, interests, read)
            withAnimation { put(Topic.forYou, list) }
        }
    }

    // MARK: Headlines

    /// The chosen sentence, unless the reader asked for the headline itself.
    func chosenTitle(_ a: Article) -> String? {
        settings.aiSummary && !ownTitles.contains(a.link) ? chosen[a.link] : nil
    }

    func chooseTitle(_ a: Article) async {
        guard settings.aiSummary, chosen[a.link] == nil, Gundem.vague(a.title) else { return }
        // Not for a card that only passes by.
        try? await Task.sleep(for: .milliseconds(900))
        guard !Task.isCancelled, let line = await AiSummary.shared.headline(a) else { return }
        chosen[a.link] = line
    }

    private static let files = DispatchQueue(label: "gozet.files", qos: .utility)

    func record(_ a: Article, _ signal: Interests.Signal) {
        guard settings.personalize else { return }
        interests.record(a, signal)
        saveInterests()
    }

    private func saveInterests() {
        let value = interests
        Self.files.async { LocalFiles.interests = value }
        Account.shared.changed()
    }

    /// "Daha çok" or "Daha az"; the same choice again takes it back.
    func rate(_ a: Article, _ r: Interests.Rating) {
        let undo = interests.rating(a) == r
        interests.rate(a, undo ? nil : r)
        saveInterests()
        forYouStale = true
        if undo { return }
        say(r == .more ? "rate.more_notice" : "rate.less_notice")
        // "Daha az" should show at once.
        if r == .less { rankForYou() }
    }

    /// The same choice made on a notification: nothing opens, and it isn't taken back by a second one.
    func rated(_ a: Article, _ r: Interests.Rating) {
        guard interests.rating(a) != r else { return }
        interests.rate(a, r)
        saveInterests()
        forYouStale = true
    }

    func forgetReading() {
        interests = Interests()
        read = []
        saveInterests()
        Self.files.async { LocalFiles.opened = [] }
        feeds[Topic.forYou] = nil
    }

    // MARK: Opening

    /// A panel dragged away or left with a tap above it. One opened from another goes back to it.
    func closeSheet() {
        switch sheet {
        case .searchOutlets, .searchFrom, .searchTo: sheet = .advancedSearch
        default: sheet = nil
        }
    }

    func open(_ s: Story, here: Bool = false) {
        record(s.lead, .open)
        markRead(s.lead)
        if here || settings.openMode == .reader { path.append(.story(s, here: here)) } else { openSite(s, s.lead.link) }
    }

    /// The outlet's own page: in the phone's browser when the reader chose that, else in Gözet's.
    func openSite(_ s: Story, _ link: String) {
        guard let url = URL(string: link), ["http", "https"].contains(url.scheme?.lowercased() ?? ""), url.host() != nil else { return say("link_unavailable") }
        guard settings.openMode == .browser else { return path.append(.site(s, link: link)) }
        Task {
            // Google News would show its own page first.
            let own = GoogleLinks.isGoogle(link) ? await GoogleLinks.decode(link) : nil
            if await !UIApplication.shared.open(own.flatMap { URL(string: $0) } ?? url) { say("link_unavailable") }
        }
    }

    /// The first steps and the tour once more, from Hakkında.
    func revisitSetup() {
        tour = nil
        setupAgain = true
    }

    /// The steps are done; the tour starts on the feed.
    func finishSetup() {
        settings.onboarded = true
        setupAgain = false
        tourWaits = true
        path = []
        sheet = nil
        tab = .news
        section = Topic.top
    }

    private func markRead(_ a: Article) {
        guard !a.link.isEmpty, read.insert(a.link).inserted else { return }
        Self.files.async { LocalFiles.opened = LocalFiles.opened + [a.link] }
    }

    func openOutlet(_ name: String) {
        guard !name.isEmpty, path.last != .outlet(name) else { return }
        path.append(.outlet(name))
    }

    func share(_ a: Article) {
        guard let url = URL(string: a.link) else { return }
        ShareSheet.present([url]) { [weak self] in self?.record(a, .share) }
    }

    // MARK: Notices

    func refreshNotices() {
        // What the server's alerts left while the app was closed.
        let pushed = Store.pushedNotices
        if !pushed.isEmpty {
            LocalFiles.notices = pushed.reduce(LocalFiles.notices) { Notice.adding($1, to: $0) }
            Store.pushedNotices = []
        }
        notices = LocalFiles.notices
    }

    /// Sent ones; a Günün Özeti waits for its hour.
    var sentNotices: [Notice] { notices.filter { $0.at <= Date() } }
    var hasNewNotices: Bool { sentNotices.contains { $0.at > noticesSeen } }

    func seeNotices() {
        noticesSeen = Date()
        AppGroup.defaults.set(noticesSeen, forKey: "notices.seen")
    }

    func clearNotices() {
        // A bulletin still waiting for its hour stays.
        LocalFiles.notices = LocalFiles.notices.filter { $0.at > Date() }
        refreshNotices()
    }

    // MARK: Hidden outlets and words

    private func filterAgain() {
        for (topic, list) in raw where feeds[topic] != nil { put(topic, list) }
        saveWidgetStories()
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
            record(st.lead, .save)
            say("saved.added")
        }
        LocalFiles.saved = saved
        fillSaved(st)
        Account.shared.changed()
    }

    // MARK: Account

    /// What the account keeps, and what it brings back to a phone where the reader signs in.
    private var synced: SyncedState {
        get { SyncedState(settings: settings, saved: saved, interests: interests.snapshot) }
        set {
            if newValue.interests != interests.snapshot {
                interests.restore(newValue.interests)
                saveInterests()
                forYouStale = true
            }
            if newValue.saved != saved {
                saved = newValue.saved
                LocalFiles.saved = saved
                fillSaved()
            }
            settings = newValue.settings
        }
    }

    /// The account page, from the link in the confirmation mail.
    func openAccount() {
        sheet = nil
        menuOpen = false
        tab = .settings
        path = [.settings(.account)]
    }

    private var filling: Task<Void, Never>?

    /// Downloads the texts of saved stories that aren't on the phone, one round at a time.
    func fillSaved(_ story: Story? = nil) {
        let before = filling
        filling = Task {
            await before?.value
            let list = saved.map { a in story.flatMap { $0.lead.link == a.link ? $0 : nil } ?? Story(items: [a]) }
            await Offline.fill(list, home: settings.home)
        }
    }

    /// When the app comes to the front.
    func resume() {
        Account.shared.start(state: { self.synced }, use: { self.synced = $0 })
        TextCache.cleanup(keep: saved.map(\.link))
        fillSaved()
        refreshNotices()
    }

    // MARK: Messages and theme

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
        var style: UIUserInterfaceStyle = switch settings.theme {
        case .system: .unspecified
        case .light: .light
        case .dark, .black: .dark
        }
        if readerOpen {
            switch settings.readerTheme {
            case .app: break
            case .paper: style = .light
            case .dark, .black: style = .dark
            }
        }
        for case let scene as UIWindowScene in UIApplication.shared.connectedScenes {
            for w in scene.windows { w.overrideUserInterfaceStyle = style }
        }
    }

    /// The story screen can have its own colours, status bar included.
    var readerOpen = false { didSet { if readerOpen != oldValue { applyTheme() } } }

    private var rootReady = false
    private var waiting: Story?

    /// A story from the widget or an alert can arrive while the app is still starting. Pushing it before the first
    /// screen is up leaves the window empty, so it waits (also behind the first-run screen).
    private func show(_ s: Story) {
        guard rootReady else { waiting = s; return }
        tab = .news
        sheet = nil
        path = []
        open(s)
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

    #if DEBUG
    /// Debug launch arguments that need the lists or the pages to be there first, for CI pictures (tools/screenshots.sh).
    func runArguments() async {
        let args = ProcessInfo.processInfo.arguments
        func after(_ n: String) -> String? { args.firstIndex(of: n).flatMap { $0 + 1 < args.count ? args[$0 + 1] : nil } }
        if let t = after("-topic") { section = t }
        if args.contains("-sidemenu") { menuOpen = true }
        if let name = after("-outlet"),
           let p = (PUBLISHERS.values.flatMap { $0 } + TRADE_FEEDS.values.flatMap { $0 }).first(where: { $0.name == name }),
           let a = try? await Feeds.publisher(p).first {
            open(Story(items: [a]))
        }
        if args.contains("-check") {
            await Alerts.requestPermission()
            await Alerts.check()
        }
        if args.contains("-samplenotices") { await Alerts.samples() }
        guard !Set(args).isDisjoint(with: ["-reader", "-alerts", "-menu", "-outlets", "-site"]) else { return }
        for _ in 0..<120 {
            if case .stories(let all)? = feeds[Topic.top], let first = arranged(Topic.top, all).first {
                if args.contains("-alerts") { await Alerts.demo(all) }
                if args.contains("-menu") { sheet = .actions(arranged(Topic.top, all).dropFirst().first ?? first) }
                if args.contains("-outlets") { sheet = .outlets(all.first { $0.outletCount > 2 } ?? first) }
                if args.contains("-site") {
                    // A page that stays, under an invented headline.
                    let page = "https://tr.wikipedia.org/wiki/Gazete"
                    openSite(Story(items: [Article(title: "Gazete", link: page, source: "Vikipedi", time: 0)]), page)
                }
                if args.contains("-reader") {
                    let story = StoreDemo.on ? StoreDemo.readerStory : first
                    open(story)
                    try? await Task.sleep(for: .seconds(3))
                    if args.contains("-aa") { sheet = .reading }
                    if args.contains("-more") { sheet = .more(story) }
                    if args.contains("-player") { try? await Task.sleep(for: .seconds(4)); sheet = .player }
                    if args.contains("-summarypick") { sheet = .summaryLanguage {} }
                }
                return
            }
            try? await Task.sleep(for: .milliseconds(500))
        }
    }
    #endif

    func rootAppeared() async {
        guard !rootReady else { return }
        Self.traceLaunch()
        try? await Task.sleep(for: .milliseconds(300))
        rootReady = true
        if let s = waiting { waiting = nil; show(s) }
    }

    /// gozet://article?link=…&title=…&source=…
    func handle(_ url: URL) {
        if let a = Article(deepLink: url) { show(Story(items: [a])) }
    }
}
