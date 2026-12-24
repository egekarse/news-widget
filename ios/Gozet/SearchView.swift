import SwiftUI

/// Android's "Ara": outlets while typing, news from Google News after Search is pressed. Searches aren't kept.
struct SearchView: View {
    @EnvironmentObject private var model: AppModel
    @State private var text = ""
    @State private var submitted = ""
    @State private var window = ""
    @State private var sort = SearchSort.relevant
    @FocusState private var focused: Bool

    private var outlets: [Publisher] { Feeds.matching(text, in: Feeds.directory(.turkiye)) }
    private var follows: Bool { model.settings.followed.contains { Breaking.norm($0) == Breaking.norm(submitted) } }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 14) {
                Logo()
                field
            }
            .padding(.horizontal, 16)
            .frame(minHeight: 50)
            .hairline()
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(spacing: 0) {
                        Color.clear.frame(height: 0).id("top")
                        if submitted.isEmpty { directory } else { results }
                    }
                    .padding(.bottom, 16)
                }
                .scrollDismissesKeyboard(.immediately)
                .onChange(of: model.topTaps) { _, _ in
                    guard model.tab == .search else { return }
                    withAnimation { proxy.scrollTo("top", anchor: .top) }
                    if submitted.isEmpty { focused = true }
                }
            }
        }
        #if DEBUG
        .task {
            // -search WORDS opens the results, for the pictures.
            let args = ProcessInfo.processInfo.arguments
            if text.isEmpty, let i = args.firstIndex(of: "-search"), i + 1 < args.count { text = args[i + 1]; submitted = text }
        }
        #endif
    }

    private var field: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass").font(.system(size: 16, weight: .medium)).foregroundStyle(Color("Muted")).accessibilityHidden(true)
            TextField(text: $text, prompt: Text("search.prompt").foregroundColor(Color("Muted"))) { Text("search.prompt") }
                .font(.system(size: 16))
                .foregroundStyle(Color("Ink"))
                .focused($focused)
                .autocorrectionDisabled()
                .submitLabel(.search)
                .onSubmit { submitted = text.trimmingCharacters(in: .whitespacesAndNewlines) }
                .onChange(of: text) { _, t in
                    if t.trimmingCharacters(in: .whitespacesAndNewlines) != submitted { submitted = "" }
                }
                .accessibilityIdentifier("search")
            if !text.isEmpty {
                Button { text = ""; focused = true } label: {
                    Image(systemName: "xmark").font(.system(size: 14, weight: .medium)).foregroundStyle(Color("Muted"))
                        .frame(width: 32, height: 40).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("search.clear"))
            }
        }
        .padding(.leading, 12)
        .padding(.trailing, text.isEmpty ? 12 : 6)
        .frame(minHeight: 40)
        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 14))
        .onTapGesture { focused = true }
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

    @ViewBuilder private var results: some View {
        HStack(spacing: 0) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach([("", "search.any"), ("1d", "search.day"), ("7d", "search.week")], id: \.0) { value, name in
                        Pill(title: NSLocalizedString(name, comment: ""), on: window == value) { window = value }
                    }
                }
                .padding(.leading, 16)
            }
            SortMenu(order: $sort).padding(.trailing, 3)
        }
        .frame(minHeight: 56)
        .hairline()
        if !follows {
            HStack(spacing: 12) {
                Text(verbatim: String(format: NSLocalizedString("search.follow", comment: ""), submitted))
                    .typo(15, 21, .medium).foregroundStyle(Color("Ink")).lineLimit(1)
                Spacer(minLength: 0)
                Button {
                    model.settings.followed = AppSettings.adding(submitted, to: model.settings.followed)
                    model.say("following.done")
                } label: { Text("search.follow_button").typo(15, 21, .semibold).foregroundStyle(Color("AccentColor")).touch(10, 12) }
                    .buttonStyle(.plain)
            }
            .padding(.horizontal, 16)
            .frame(minHeight: 46)
            RowLine()
        }
        if let p = outlets.first(where: { Gundem.outletQuery($0.name) == Gundem.outletQuery(submitted) }) { OutletRow(outlet: p) }
        StoryResults(id: "\(window)|\(submitted)", sort: sort, empty: "search.none", filter: StoryFilter(model.settings)) { [submitted, window] in
            try await Feeds.search(.turkiye, submitted, window: window.isEmpty ? nil : window)
        }
    }
}

/// One outlet's own stories, newest first. Opening a hidden outlet here doesn't unhide it.
struct OutletView: View {
    @EnvironmentObject private var model: AppModel
    let name: String

    private var filter: StoryFilter {
        var s = model.settings
        s.setMuted(name, false)
        return StoryFilter(s)
    }

    var body: some View {
        ScrollView {
            StoryResults(id: name, sort: .recent, empty: "search.outlet_none", filter: filter) {
                try await Feeds.latest(of: name, .turkiye)
            }
            .padding(.bottom, 16)
        }
        .background(PageBackground().ignoresSafeArea())
        .navigationTitle(Text(verbatim: name))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if !model.settings.isMuted(name) {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Button(role: .destructive) { model.hide(name) } label: {
                            Label(String(format: NSLocalizedString("sources.hide", comment: ""), name), systemImage: "eye.slash")
                        }
                    } label: { Image(systemName: "ellipsis") }
                        .accessibilityLabel(Text("common.more"))
                }
            }
        }
    }
}

/// A list that loads its own stories: loading, failed with a retry, nothing found, or the cards.
struct StoryResults: View {
    let id: String
    let sort: SearchSort
    let empty: LocalizedStringKey
    let filter: StoryFilter
    var hero = false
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
                EmptyNote(icon: "wifi.exclamationmark", title: "feed.failed", detail: "feed.failed.detail") { attempt += 1 }
            case .stories(let all):
                // Asked for by the reader, so a category they turned off doesn't hide these.
                let shown = sort.order(filter.apply(all, categories: false))
                if shown.isEmpty { EmptyNote(icon: "magnifyingglass", title: empty) }
                StoryList(stories: shown, hero: hero)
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
            if let list { state = .stories(AppModel.group(list)); loadedID = id } else { state = .failed; loadedID = nil }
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
                Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(Color("Muted")).accessibilityHidden(true)
            }
            .padding(.horizontal, 16)
            .frame(minHeight: 52)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .overlay(alignment: .bottom) { RowLine() }
    }
}
