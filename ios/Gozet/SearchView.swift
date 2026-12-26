import SwiftUI

/// Android's "Ara": outlets while typing, news after Search is pressed. Searches aren't kept.
struct SearchView: View {
    @EnvironmentObject private var model: AppModel
    @State private var text = ""
    @State private var sort = SearchSort.relevant
    @FocusState private var focused: Bool

    /// What the results are for; nil while the reader is still typing.
    private var query: NewsQuery? { model.asked }
    private var outlets: [Publisher] { Feeds.matching(text, in: Feeds.directory(model.settings.language)) }
    private var word: String { query?.words ?? "" }
    private var follows: Bool { model.settings.followed.contains { Breaking.norm($0) == Breaking.norm(word) } }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                Logo().padding(.trailing, 15)
                SearchBox(prompt: Text("search.prompt"), text: $text, focus: $focused, id: "search", submit: submit)
                filterButton
            }
            .padding(.leading, 16)
            .padding(.trailing, 2)
            .frame(minHeight: 50)
            .hairline()
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(spacing: 0) {
                        Color.clear.frame(height: 0).id("top")
                        if let query { results(query) } else { directory }
                    }
                    .padding(.bottom, 16)
                    .frame(maxWidth: .infinity)
                    .contentShape(Rectangle())
                    // Beside the rows: the keyboard goes.
                    .onTapGesture { focused = false }
                }
                .scrollDismissesKeyboard(.immediately)
                .modifier(KeyboardRoom())
                .onChange(of: model.topTaps) { _, _ in
                    guard model.tab == .search else { return }
                    withAnimation { proxy.scrollTo("top", anchor: .top) }
                    if query == nil { focused = true }
                }
            }
        }
        .onChange(of: text) { _, t in
            if t.trimmingCharacters(in: .whitespacesAndNewlines) != model.search.words { model.search.words = ""; model.asked = nil }
        }
        // Gelişmiş arama changed the words too.
        .onChange(of: model.asked) { _, q in
            guard let q else { return }
            text = q.words
            focused = false
            if q.filtered { sort = .recent }
        }
        #if DEBUG
        .task {
            // -search WORDS opens the results, for the pictures.
            let args = ProcessInfo.processInfo.arguments
            if text.isEmpty, let i = args.firstIndex(of: "-search"), i + 1 < args.count, !args[i + 1].hasPrefix("-") { text = args[i + 1]; submit() }
        }
        #endif
    }

    private func submit() {
        focused = false
        model.search.words = text.trimmingCharacters(in: .whitespacesAndNewlines)
        model.asked = model.search.ready ? model.search : nil
    }

    private var filterButton: some View {
        Button {
            focused = false
            model.search.words = text.trimmingCharacters(in: .whitespacesAndNewlines)
            model.path.append(.advancedSearch)
        } label: {
            Ico("tune").foregroundStyle(Color("Ink"))
                .overlay(alignment: .topTrailing) {
                    if model.search.filtered { Circle().fill(Color("Brand")).frame(width: 6, height: 6).offset(x: 3, y: -2) }
                }
                .frame(width: 48, height: 48)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("advanced.title"))
        .accessibilityValue(Text(model.search.filtered ? LocalizedStringKey("common.on") : ""))
        .accessibilityIdentifier("advanced-search")
    }

    @ViewBuilder private var directory: some View {
        if outlets.isEmpty {
            Text("search.press").typo(15, 21).foregroundStyle(Color("Muted")).multilineTextAlignment(.center)
                .padding(.horizontal, 32).padding(.vertical, 40)
        } else {
            Text("sources.title").typo(13, 20, .medium).foregroundStyle(Color("Muted"))
                .frame(maxWidth: .infinity, minHeight: 46, alignment: .leading).padding(.horizontal, 16)
                .accessibilityAddTraits(.isHeader)
            LazyVStack(spacing: 0) { ForEach(outlets, id: \.name) { OutletRow(outlet: $0) } }
        }
    }

    private func time(_ w: NewsQuery.When) {
        model.search.when = w
        model.asked?.when = w
    }

    @ViewBuilder private func results(_ q: NewsQuery) -> some View {
        HStack(spacing: 0) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    if q.when == .range {
                        Pill(title: NSLocalizedString("advanced.range", comment: ""), on: true) { model.path.append(.advancedSearch) }
                    }
                    ForEach([(NewsQuery.When.any, "search.any"), (.day, "search.day"), (.week, "search.week")], id: \.0) { value, name in
                        Pill(title: NSLocalizedString(name, comment: ""), on: q.when == value) { time(value) }
                    }
                }
                .padding(.leading, 16)
            }
            SortMenu(order: $sort).padding(.trailing, 5)
        }
        .frame(minHeight: 60)
        .hairline()
        if !word.isEmpty && !follows && !q.filtered {
            HStack(spacing: 12) {
                Text(verbatim: String(format: NSLocalizedString("search.follow", comment: ""), word))
                    .typo(14.5, 24, .medium).foregroundStyle(Color("Ink")).lineLimit(1)
                Spacer(minLength: 0)
                Button {
                    model.settings.followed = AppSettings.adding(word, to: model.settings.followed)
                    model.say("following.done")
                } label: { Text("search.follow_button").typo(14.5, 24, .semibold).foregroundStyle(Color("AccentColor")).touch(10, 12) }
                    .buttonStyle(.plain)
            }
            .padding(.horizontal, 16)
            .frame(minHeight: 50)
            Rectangle().fill(Color("Line")).frame(height: 1).padding(.horizontal, 16).accessibilityHidden(true)
        }
        if !word.isEmpty, let p = outlets.first(where: { Gundem.outletQuery($0.name) == Gundem.outletQuery(word) }) { OutletRow(outlet: p) }
        StoryResults(id: "\(q.hashValue)|\(model.settings.language.rawValue)", sort: sort, empty: "search.none", filter: filter(q)) { [language = model.settings.language] in
            try await Feeds.find(q, language, own: Feeds.own())
        }
    }

    /// An outlet chosen by name shows also when it is hidden elsewhere.
    private func filter(_ q: NewsQuery) -> StoryFilter {
        var s = model.settings
        if !q.except { s.setMuted(q.outlets, false) }
        return StoryFilter(s)
    }
}

/// One outlet's own stories, newest first, with a search in them and the older ones at the end. Opening a hidden outlet here
/// doesn't unhide it.
struct OutletView: View {
    @EnvironmentObject private var model: AppModel
    let name: String
    @State private var looking = false
    @State private var text = ""
    @State private var loaded: [Story] = []
    /// The words Google News was asked for, for this outlet only.
    @State private var more: String?
    @FocusState private var focused: Bool

    private var filter: StoryFilter {
        var s = model.settings
        s.setMuted(name, false)
        return StoryFilter(s)
    }

    private var words: String { text.trimmingCharacters(in: .whitespacesAndNewlines) }

    var body: some View {
        Page(Text(verbatim: name), room: 100) {
            VStack(spacing: 0) {
                if looking {
                    SearchBox(prompt: Text(verbatim: String(format: NSLocalizedString("search.in_outlet", comment: ""), name)), text: $text, focus: $focused, id: "outlet-search") {
                        focused = false
                    } close: { stop() }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                }
                ScrollView {
                    VStack(spacing: 0) {
                        StoryResults(id: name, sort: .recent, empty: "search.outlet_none", filter: filter, alone: true, query: words, loaded: $loaded) {
                            try await Feeds.latest(of: name)
                        }
                        if words.isEmpty {
                            OlderStories(outlets: [name], shown: loaded, filter: filter)
                        } else if let more {
                            StoryResults(id: name + more, sort: .recent, empty: "search.none", filter: filter, alone: true, except: Set(loaded.map { OlderNews.key($0.lead) })) {
                                var q = NewsQuery()
                                q.words = more
                                q.outlets = [name]
                                return try await Feeds.find(q, .tr, own: [])
                            }
                        } else if !loaded.isEmpty {
                            TextButton(title: "search.more_results") { focused = false; more = words }.accessibilityIdentifier("more-results")
                        }
                    }
                    .padding(.bottom, 16)
                }
                .scrollDismissesKeyboard(.immediately)
            }
        } trailing: {
            Button { if looking { stop() } else { looking = true; focused = true } } label: {
                Ico("search", 24).frame(width: 48, height: 48).contentShape(Rectangle())
            }
            .accessibilityLabel(Text(verbatim: String(format: NSLocalizedString("search.in_outlet", comment: ""), name)))
            .accessibilityIdentifier("outlet-search-button")
            if !model.settings.isMuted(name) {
                Menu {
                    Button(String(format: NSLocalizedString("sources.hide", comment: ""), name), role: .destructive) { model.hide(name) }
                } label: { Ico("dots", 26).frame(width: 48, height: 48).contentShape(Rectangle()) }
                    .accessibilityLabel(Text("common.more"))
            }
        }
        .onChange(of: text) { _, _ in more = nil }
    }

    private func stop() {
        looking = false
        focused = false
        text = ""
    }
}

/// A text button in the middle of a list's end.
struct TextButton: View {
    let title: LocalizedStringKey
    let act: () -> Void

    var body: some View {
        Button(action: act) {
            Text(title).typo(15, 22, .semibold).foregroundStyle(Color("AccentColor")).frame(maxWidth: .infinity, minHeight: 52).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// "Daha eski haberler" at the end of an outlet's list and of Kaynaklarım. The next stories are looked up when the reader gets
/// near the end, so the button is only there when it has something to bring.
struct OlderStories: View {
    let outlets: [String]
    let shown: [Story]
    let filter: StoryFilter

    @State private var added: [Story] = []
    @State private var next: [Story] = []
    @State private var pages: [OlderNews]?
    @State private var waiting = false
    @State private var looking = false
    /// The list this continues.
    @State private var start: Story.ID?

    var body: some View {
        LazyVStack(spacing: 0) {
            if !added.isEmpty { StoryList(stories: filter.apply(added, categories: false)) }
            Group {
                if waiting { ProgressView().frame(maxWidth: .infinity, minHeight: 52) }
                else if !next.isEmpty { TextButton(title: "older.title", act: show).accessibilityIdentifier("older") }
                else { Color.clear.frame(height: 1) }
            }
            .id("end\(added.count)\(start ?? "")")
            .onAppear { look() }
        }
        .onChange(of: shown.first?.id, initial: true) { _, id in
            guard id != start else { return }
            start = id
            added = []; next = []; pages = nil
        }
    }

    private func show() {
        added += next
        next = []
        look()
    }

    private func look() {
        guard !looking, next.isEmpty, !shown.isEmpty else { return }
        looking = true
        // A button pressed again right away waits; the first look is silent.
        waiting = !added.isEmpty
        let list = shown + added, for_ = start
        Task {
            var all = pages ?? outlets.flatMap { name in Feeds.feeds(of: name).prefix(1).map { OlderNews(Publisher(name: name, url: $0.url)) } }
            let links = Set(list.map(\.lead.link)), titles = Set(list.map { OlderNews.key($0.lead) })
            var found: [Article] = []
            await withTaskGroup(of: (Int, OlderNews, [Article]).self) { group in
                for (i, page) in all.enumerated() {
                    let own = list.filter { $0.lead.source == page.publisher.name }.map(\.lead.time).filter { $0 > 0 }.min() ?? nowMillis()
                    group.addTask {
                        var p = page
                        let l = await p.next(shown: links, titles: titles, oldest: own)
                        return (i, p, l)
                    }
                }
                for await (i, p, l) in group { all[i] = p; found += l.prefix(40) }
            }
            looking = false
            waiting = false
            // The list was loaded anew meanwhile.
            guard for_ == start else { return }
            pages = all
            next = found.sorted { $0.time > $1.time }.map { var a = $0; a.content = ""; return Story(items: [a]) }
        }
    }
}

/// A list that loads its own stories: loading, failed with a retry, nothing found, or the cards.
struct StoryResults: View {
    let id: String
    let sort: SearchSort
    let empty: LocalizedStringKey
    let filter: StoryFilter
    /// Each story by itself: one outlet's news is never the same story twice.
    var alone = false
    /// Only the loaded stories with these words.
    var query = ""
    /// Headlines that stand in the list above.
    var except: Set<String> = []
    var loaded: Binding<[Story]>?
    let load: () async throws -> [Article]

    private enum Loaded { case loading, failed, stories([Story]) }
    @State private var state = Loaded.loading
    @State private var loadedID: String?
    @State private var attempt = 0

    var body: some View {
        Group {
            switch state {
            case .loading:
                ProgressView().frame(maxWidth: .infinity).padding(.vertical, 48)
            case .failed:
                EmptyNote(icon: "refresh", title: "feed.failed", detail: "feed.failed.detail") { attempt += 1 }
            case .stories(let all):
                // Asked for by the reader, so a category they turned off doesn't hide these.
                let shown = sort.order(filter.apply(all, categories: false)).filter { st in
                    (query.isEmpty || NewsQuery.matches(query, st)) && (except.isEmpty || !except.contains(OlderNews.key(st.lead)))
                }
                if shown.isEmpty { EmptyNote(icon: "search", title: empty) }
                StoryList(stories: shown)
            }
        }
        .task(id: "\(id)#\(attempt)") {
            // Coming back from a story keeps the list.
            if loadedID == id { return }
            state = .loading
            var list = try? await load()
            if list == nil, !Task.isCancelled {
                try? await Task.sleep(for: .seconds(2))
                list = try? await load()
            }
            guard !Task.isCancelled else { return }
            if let list {
                let stories = alone ? list.map { Story(items: [$0]) } : AppModel.group(list)
                state = .stories(stories)
                loaded?.wrappedValue = stories
                loadedID = id
            } else { state = .failed; loadedID = nil }
        }
    }
}

private struct OutletRow: View {
    @EnvironmentObject private var model: AppModel
    let outlet: Publisher

    private var icon: String {
        let host = Feeds.siteScope(outlet) ?? Feeds.outletHost(outlet.url)
        return Article(title: "", link: "https://" + host, source: outlet.name, time: 0).icon
    }

    var body: some View {
        Button { model.openOutlet(outlet.name) } label: {
            HStack(spacing: 14) {
                OutletBadge(name: outlet.name, icon: icon, size: 28)
                Text(verbatim: outlet.name).typo(16, 22, .medium).foregroundStyle(Color("Ink"))
                Spacer(minLength: 0)
                Chevron()
            }
            .padding(.horizontal, 16)
            .frame(minHeight: 52)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("directory")
        .overlay(alignment: .bottom) { RowLine() }
    }
}
