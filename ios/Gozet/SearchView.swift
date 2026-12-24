import SwiftUI

/// Android's "Ara": outlets while typing, news from Google News after Search is pressed. Searches aren't kept.
struct SearchView: View {
    @EnvironmentObject private var model: AppModel
    @State private var text = ""
    @State private var submitted = ""
    @State private var region: Region = Store.load().home
    @State private var window = ""
    @State private var sort = SearchSort.relevant
    @State private var path = NavigationPath()

    private var countries: [Region] { model.settings.countries }
    private var outlets: [Publisher] { Feeds.matching(text, in: Feeds.directory(region)) }

    private var sortMenu: some View {
        Menu {
            Picker("search.sort", selection: $sort) {
                Text("search.sort.relevant").tag(SearchSort.relevant)
                Text("search.sort.popular").tag(SearchSort.popular)
                Text("search.sort.recent").tag(SearchSort.recent)
            }
        } label: {
            Image(systemName: "arrow.up.arrow.down")
                .fontWeight(.semibold)
                .foregroundStyle(sort == .relevant ? Color("Ink") : Color("AccentColor"))
                .frame(width: 36, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("search.sort"))
    }

    var body: some View {
        NavigationStack(path: $path) {
            List {
                if countries.count > 1 {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(countries) { r in Chip(title: r.label, on: r == region) { region = r } }
                        }
                    }
                    .plainRow()
                }
                if submitted.isEmpty {
                    if !outlets.isEmpty {
                        Text("sources.title").font(.subheadline.weight(.semibold)).foregroundStyle(Color("AccentColor")).plainRow()
                    } else {
                        Text("search.press").foregroundStyle(Color("Ink").opacity(0.65)).plainRow()
                    }
                    ForEach(outlets, id: \.name) { OutletRow(name: $0.name, url: $0.url) { path.append(OutletPage(name: $0, region: region)) } }
                } else {
                    // The bar's own buttons are hidden while the search field is in use, so the order is set here.
                    HStack(spacing: 14) {
                        Picker("search.when", selection: $window) {
                            Text("search.any").tag("")
                            Text("search.day").tag("1d")
                            Text("search.week").tag("7d")
                        }
                        .pickerStyle(.segmented)
                        sortMenu
                    }
                    .plainRow()
                    if let p = outlets.first(where: { Gundem.outletQuery($0.name) == Gundem.outletQuery(submitted) }) {
                        OutletRow(name: p.name, url: p.url) { path.append(OutletPage(name: $0, region: region)) }
                    }
                    StoryResults(id: "\(region.rawValue)|\(window)|\(submitted)", sort: sort, empty: "search.none",
                                 filter: StoryFilter(model.settings)) { [region, submitted, window] in
                        try await Feeds.search(region, submitted, window: window.isEmpty ? nil : window)
                    } open: { path.append($0) }
                }
            }
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
            .contentMargins(.bottom, 24, for: .scrollContent)
            .background(PageBackground().ignoresSafeArea())
            .navigationTitle(Text("tab.search"))
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $text, placement: .navigationBarDrawer(displayMode: .always), prompt: Text("search.prompt"))
            .autocorrectionDisabled()
            .onSubmit(of: .search) { submitted = text.trimmingCharacters(in: .whitespacesAndNewlines) }
            .onChange(of: text) { _, t in
                if t.trimmingCharacters(in: .whitespacesAndNewlines) != submitted { submitted = "" }
            }
            .navigationDestination(for: Story.self) { ReaderView(story: $0, home: region) }
            .navigationDestination(for: OutletPage.self) { page in
                OutletView(page: page) { path.append($0) }
            }
        }
        .onChange(of: countries) { _, list in if !list.contains(region) { region = list.first ?? .turkiye } }
        #if DEBUG
        .task {
            // -search WORDS opens the results, for the store pictures.
            let args = ProcessInfo.processInfo.arguments
            if text.isEmpty, let i = args.firstIndex(of: "-search"), i + 1 < args.count { text = args[i + 1]; submitted = text }
        }
        #endif
    }
}

struct OutletPage: Hashable {
    let name: String
    let region: Region
}

/// One outlet's own stories, newest first. Opening a hidden outlet here doesn't unhide it.
private struct OutletView: View {
    @EnvironmentObject private var model: AppModel
    let page: OutletPage
    let open: (Story) -> Void

    private var filter: StoryFilter {
        var s = model.settings
        s.setMuted(page.name, false)
        return StoryFilter(s)
    }

    var body: some View {
        List {
            StoryResults(id: page.name, sort: .recent, empty: "search.outlet_none", filter: filter) {
                try await Feeds.latest(of: page.name, page.region)
            } open: { open($0) }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(PageBackground().ignoresSafeArea())
        .navigationTitle(Text(verbatim: page.name))
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// Rows of a list that loads its stories: loading, failed with a retry, nothing found, or the stories.
private struct StoryResults: View {
    let id: String
    let sort: SearchSort
    let empty: LocalizedStringKey
    let filter: StoryFilter
    let load: () async throws -> [Article]
    let open: (Story) -> Void

    private enum Loaded { case loading, failed, stories([Story]) }
    @State private var state = Loaded.loading
    @State private var loadedID: String?
    @State private var attempt = 0

    var body: some View {
        Group {
            switch state {
            case .loading:
                ProgressView().frame(maxWidth: .infinity).padding(.vertical, 24).plainRow()
            case .failed:
                VStack(spacing: 12) {
                    Text("feed.failed").font(.headline)
                    Text("feed.failed.detail").font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
                    Button("feed.retry") { attempt += 1 }.buttonStyle(InkButton())
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 24)
                .plainRow()
            case .stories(let all):
                // Asked for by the reader, so a category they turned off doesn't hide these.
                let shown = sort.order(filter.apply(all, categories: false))
                if shown.isEmpty { Text(empty).foregroundStyle(Color("Ink").opacity(0.65)).plainRow() }
                ForEach(shown) { st in
                    Button { open(st) } label: { StoryRow(story: st) }
                        .buttonStyle(.plain)
                        .contextMenu { StoryActions(story: st) }
                        .listRowBackground(Color.clear)
                }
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
    let name: String
    let url: String
    let open: (String) -> Void

    private var icon: String {
        let host = Feeds.siteScope(Publisher(name: name, url: url)) ?? Feeds.outletHost(url)
        return Article(title: "", link: "https://" + host, source: name, time: 0).icon
    }

    var body: some View {
        Button { open(name) } label: {
            HStack(spacing: 12) {
                Thumb(url: icon, icon: true)
                Text(verbatim: name).foregroundStyle(Color("Ink"))
                Spacer()
                Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(Color("Ink").opacity(0.35))
                    .accessibilityHidden(true)
            }
            .frame(minHeight: 36)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .listRowBackground(Color.clear)
    }
}

private struct Chip: View {
    let title: String
    let on: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title).font(.subheadline.weight(on ? .semibold : .regular))
                .foregroundStyle(on ? Color("Paper") : Color("Ink"))
                .padding(.horizontal, 14)
                .frame(minHeight: 36)
                .background(on ? Color("Ink") : Color("Card"), in: Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
