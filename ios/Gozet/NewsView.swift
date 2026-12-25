import SwiftUI

/// Akış: a page for each section; the menu or a swipe changes it.
struct NewsView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        VStack(spacing: 0) {
            FeedBar()
            TabView(selection: $model.section) {
                ForEach(model.screens, id: \.self) { topic in FeedView(topic: topic).tag(topic) }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
        }
        .onChange(of: model.screens) { _, list in
            if !list.contains(model.section) { model.section = Topic.top }
        }
    }
}

/// Menu, logo, the open section's name in the middle of the screen, notifications. It stays the same while the list moves.
private struct FeedBar: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.accessibilityReduceMotion) private var still
    @State private var width: CGFloat = 0
    @State private var name: CGFloat = 0
    private static let logo: CGFloat = 46
    /// Room a name keeps from the logo.
    private static let gap: CGFloat = 12

    /// A long name leaves only the G.
    private var letters: Bool { (width - name) / 2 - Self.logo - Logo.width(letters: true) >= Self.gap }

    var body: some View {
        let title = Text(Topic.name(model.section))
        ZStack {
            HStack(spacing: 0) {
                Button { model.menuOpen = true } label: {
                    Ico("menu").foregroundStyle(Color("Ink")).frame(width: 44, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("menu.title"))
                .accessibilityIdentifier("menu")
                .padding(.leading, 2.5)
                Button { model.topTaps += 1 } label: {
                    Logo(letters: letters).animation(still ? nil : .easeInOut(duration: 0.18), value: letters).touch(0, 10)
                }
                .buttonStyle(.plain)
                .padding(.leading, -0.5)
                .accessibilityHint(Text("menu.top"))
                Spacer(minLength: 0)
            }
            .accessibilitySortPriority(3)
            title.typo(17, 24, .semibold).foregroundStyle(Color("Ink")).lineLimit(1)
                .frame(maxWidth: max(0, width - 2 * (Self.logo + Logo.width(letters: false) + Self.gap)))
                .background { title.typo(17, 24, .semibold).fixedSize().hidden().onGeometryChange(for: CGFloat.self) { $0.size.width } action: { name = $0 } }
                .accessibilityAddTraits(.isHeader)
                .accessibilityIdentifier("section-name")
                .accessibilitySortPriority(2)
            bell.frame(maxWidth: .infinity, alignment: .trailing).accessibilitySortPriority(1)
        }
        .frame(maxWidth: .infinity, minHeight: 50)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .accessibilityElement(children: .contain)
        .hairline()
    }

    private var bell: some View {
        Button { model.path.append(.notices) } label: {
            Ico("bell", 23).foregroundStyle(Color("Ink"))
                .overlay(alignment: .topTrailing) {
                    if model.hasNewNotices {
                        // Cut out of the bell by a ring in the page's colour.
                        Circle().fill(Color("Brand")).frame(width: 7, height: 7).padding(1.5).background(PageFill(), in: Circle()).offset(x: 0.5, y: -1)
                    }
                }
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .padding(.trailing, 5.5)
        .accessibilityLabel(Text("notices.title"))
        .accessibilityValue(Text(model.hasNewNotices ? LocalizedStringKey("notices.new") : ""))
        .accessibilityIdentifier("bell")
    }
}

/// One section: in Bana Özel the followed words, then the story for the top and the rest.
struct FeedView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.scenePhase) private var phase
    let topic: String
    /// The followed word whose stories are shown alone in Bana Özel.
    @State private var word: String?

    private var state: AppModel.FeedState? { model.feeds[topic] }

    /// The open section and its neighbours. The pages are all made at once, and the far ones shouldn't download at the start.
    private var near: Bool {
        let all = model.screens
        guard let here = all.firstIndex(of: topic), let open = all.firstIndex(of: model.section) else { return false }
        return abs(here - open) <= 1
    }

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                VStack(spacing: 0) {
                    if topic == Topic.forYou { WordsRow(word: $word) }
                    if topic == Topic.forYou, let word {
                        StoryResults(id: word, sort: model.settings.sort, empty: "following.none", filter: StoryFilter(model.settings), hero: true) {
                            try await Feeds.following([word], .turkiye)
                        }
                    } else {
                        content
                    }
                }
                .padding(.top, topic == Topic.forYou ? 10 : 14)
                .padding(.bottom, 16)
                .id("top")
            }
            .refreshable { await model.load(topic, force: true) }
            .onChange(of: model.topTaps) { _, _ in
                if model.tab == .news, model.section == topic { withAnimation { proxy.scrollTo("top", anchor: .top) } }
            }
            #if DEBUG
            .task(id: state != nil) {
                // -scroll moves the list, for a picture.
                guard ProcessInfo.processInfo.arguments.contains("-scroll"), topic == model.section else { return }
                for _ in 0..<40 {
                    try? await Task.sleep(for: .milliseconds(500))
                    if case .stories(let list)? = state, list.count > 4 {
                        try? await Task.sleep(for: .seconds(2))
                        proxy.scrollTo(model.arranged(topic, list)[2].id, anchor: .top)
                        return
                    }
                }
            }
            #endif
        }
        .task(id: near) {
            guard near else { return }
            await model.load(topic)
            // A connection that comes back brings the news without a tap.
            for wait in [5, 10, 20, 40] where state == .failed {
                try? await Task.sleep(for: .seconds(wait))
                if Task.isCancelled { return }
                if state == .failed { await model.load(topic) }
            }
        }
        // Changing sections or outlets in Settings empties the lists while this screen stays up.
        .onChange(of: state == nil) { _, empty in if empty && near { Task { await model.load(topic) } } }
        .onChange(of: phase) { _, p in if p == .active && near { Task { await model.load(topic) } } }
        .onChange(of: model.settings.followed) { _, list in if let word, !list.contains(word) { self.word = nil } }
        .onChange(of: model.section) { _, now in if now == topic { Task { await model.load(topic) } } }
    }

    @ViewBuilder private var content: some View {
        switch state {
        case .stories(let stories) where stories.isEmpty:
            if topic == Topic.forYou && !model.settings.personalize && model.settings.followed.isEmpty {
                EmptyNote(icon: "tag", title: "foryou.empty", detail: "foryou.empty_detail")
            } else {
                EmptyNote(icon: "eyeoff", title: "feed.hidden", detail: "feed.hidden.detail")
            }
        case .stories(let stories):
            StoryList(stories: model.arranged(topic, stories), hero: true)
        case .failed:
            EmptyNote(icon: "refresh", title: "feed.failed", detail: "feed.failed.detail") {
                Task { await model.load(topic, force: true) }
            }
        default:
            FeedSkeleton()
        }
    }
}

struct StoryList: View {
    let stories: [Story]
    var hero = false
    var here = false

    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(Array(stories.enumerated()), id: \.element.id) { i, story in
                VStack(spacing: 0) {
                    StoryCard(story: story, hero: hero && i == 0, here: here)
                    RowLine()
                }
                .id(story.id)
            }
        }
    }
}

/// The followed words over Bana Özel. They move with the list.
private struct WordsRow: View {
    @EnvironmentObject private var model: AppModel
    @Binding var word: String?

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                Button { model.sheet = .follow(nil) } label: {
                    Ico("add", 22).foregroundStyle(Color("OnSelected"))
                        .frame(width: 36, height: 32)
                        .background(Color("Selected"), in: Capsule())
                        .touch(4, 6)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("words.add"))
                if model.settings.followed.isEmpty {
                    Text("foryou.follow_hint").typo(13, 20).foregroundStyle(Color("Muted")).fixedSize()
                }
                ForEach(model.settings.followed, id: \.self) { w in
                    Pill(title: w, on: word == w) { word = word == w ? nil : w }
                }
            }
            .padding(.leading, 16)
            .padding(.trailing, 28)
            // The pills' areas to touch reach over their edges.
            .padding(.vertical, 6)
        }
        .padding(.vertical, -6)
        .padding(.bottom, 12)
        .mask(alignment: .leading) {
            HStack(spacing: 0) {
                Color.black
                LinearGradient(colors: [.black, .clear], startPoint: .leading, endPoint: .trailing).frame(width: 28)
            }
        }
    }
}

/// The order of the lists: the system's small menu. Without a label of its own it is the drawing, in the accent's tone when the
/// order isn't the usual one.
struct SortMenu<Label: View>: View {
    @EnvironmentObject private var model: AppModel
    /// Search keeps its own order while it is open.
    var order: Binding<SearchSort>?
    let label: Label

    init(order: Binding<SearchSort>? = nil, @ViewBuilder label: () -> Label) {
        self.order = order
        self.label = label()
    }

    static func name(_ s: SearchSort) -> LocalizedStringKey {
        switch s {
        case .relevant: "sort.top"
        case .popular: "search.sort.popular"
        case .recent: "search.sort.recent"
        }
    }

    var body: some View {
        Menu {
            Picker("search.sort", selection: order ?? $model.settings.sort) {
                Text(order == nil ? LocalizedStringKey("sort.top") : LocalizedStringKey("search.sort.relevant")).tag(SearchSort.relevant)
                Text("search.sort.popular").tag(SearchSort.popular)
                Text("search.sort.recent").tag(SearchSort.recent)
            }
        } label: { label }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("search.sort"))
        .accessibilityIdentifier("sort")
    }
}

/// The button for it in Ara.
struct SortIcon: View {
    let on: Bool
    var body: some View {
        Ico("sort", 22).foregroundStyle(on ? Color("AccentColor") : Color("Muted")).frame(width: 44, height: 44).contentShape(Rectangle())
    }
}
