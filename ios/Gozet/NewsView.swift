import SwiftUI

/// Akış: the sections in one top row with the logo, and a page for each.
struct NewsView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.accessibilityReduceMotion) private var still
    /// Sections whose list has moved away from its top.
    @State private var scrolled: Set<String> = []
    @State private var barMoved = false

    private var folded: Bool { barMoved || scrolled.contains(model.section) }

    var body: some View {
        VStack(spacing: 0) {
            TopicBar(screens: model.screens, selection: $model.section, folded: folded, moved: $barMoved)
                .animation(still ? nil : .easeInOut(duration: 0.18), value: folded)
            TabView(selection: $model.section) {
                ForEach(model.screens, id: \.self) { topic in
                    FeedView(topic: topic) { away in
                        if away { scrolled.insert(topic) } else { scrolled.remove(topic) }
                    }
                    .tag(topic)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
        }
        .onChange(of: model.screens) { _, list in
            if !list.contains(model.section) { model.section = Topic.top }
        }
    }
}

private struct BarOffset: PreferenceKey {
    static let defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value += nextValue() }
}

/// Logo and sections on one line. While reading the logo folds to its G and the sections move closer.
struct TopicBar: View {
    @EnvironmentObject private var model: AppModel
    let screens: [String]
    @Binding var selection: String
    let folded: Bool
    @Binding var moved: Bool
    @ScaledMetric(relativeTo: .body) private var below = 5.5

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            // The logo stands on the sections' own text line: 10 points of room under them and what is below the letters.
            Logo(letters: !folded).padding(.bottom, 10 + below - 0.6)
            ScrollViewReader { proxy in
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(alignment: .bottom, spacing: 20) {
                        ForEach(screens, id: \.self) { id in tab(id).id(id) }
                        Button { model.path.append(.settings(.categories)) } label: { label("feed.edit", on: false) }
                            .buttonStyle(.plain)
                    }
                    .padding(.leading, 10)
                    .padding(.trailing, 28)
                    .background(GeometryReader { g in
                        Color.clear.preference(key: BarOffset.self, value: g.frame(in: .named("topics")).minX)
                    })
                }
                .coordinateSpace(name: "topics")
                .onPreferenceChange(BarOffset.self) { x in
                    let now = moved ? x < -2 : x < -10
                    if now != moved { moved = now }
                }
                .onChange(of: selection, initial: true) { _, id in withAnimation(.easeOut(duration: 0.2)) { proxy.scrollTo(id, anchor: .center) } }
            }
            .mask(alignment: .leading) {
                HStack(spacing: 0) {
                    LinearGradient(colors: [.clear, .black], startPoint: .leading, endPoint: .trailing).frame(width: 10)
                    Color.black
                    LinearGradient(colors: [.black, .clear], startPoint: .leading, endPoint: .trailing).frame(width: 28)
                }
            }
        }
        .padding(.leading, 16)
        .frame(minHeight: 50, alignment: .bottom)
        .hairline()
    }

    private func tab(_ id: String) -> some View {
        Button {
            if selection == id { model.topTaps += 1 } else { withAnimation(.easeOut(duration: 0.2)) { selection = id } }
        } label: { label(LocalizedStringKey(Topic.of(id)?.label ?? id), on: selection == id) }
            .buttonStyle(.plain)
            .accessibilityAddTraits(selection == id ? .isSelected : [])
    }

    private func label(_ text: LocalizedStringKey, on: Bool) -> some View {
        Text(text)
            .typo(15.5, 22, on ? .semibold : .medium)
            .foregroundStyle(on ? Color("Ink") : Color("Muted"))
            .fixedSize()
            .padding(.top, 18)
            .padding(.bottom, 10)
            .overlay(alignment: .bottom) { if on { Capsule().fill(Color("AccentColor")).frame(height: 3).padding(.bottom, 1) } }
            .contentShape(Rectangle())
    }
}

private struct ListOffset: PreferenceKey {
    static let defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value += nextValue() }
}

/// One section: the date row (or the followed words), the story for the top, then the rest.
struct FeedView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.scenePhase) private var phase
    let topic: String
    /// Tells the top row whether the list has moved more than 24 points.
    let moved: (Bool) -> Void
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
                    DateRow(topic: topic, word: $word).id("top")
                    if topic == Topic.forYou, let word {
                        StoryResults(id: word, sort: model.settings.sort, empty: "following.none", filter: StoryFilter(model.settings), hero: true) {
                            try await Feeds.following([word], .turkiye)
                        }
                    } else {
                        content
                    }
                }
                .padding(.bottom, 16)
                .background(GeometryReader { g in
                    Color.clear.preference(key: ListOffset.self, value: g.frame(in: .named("list")).minY)
                })
            }
            .coordinateSpace(name: "list")
            .onPreferenceChange(ListOffset.self) { y in moved(y < -24) }
            .refreshable { await model.load(topic, force: true) }
            .onChange(of: model.topTaps) { _, _ in
                if model.tab == .news, model.section == topic { withAnimation { proxy.scrollTo("top", anchor: .top) } }
            }
            #if DEBUG
            .task(id: state != nil) {
                // -scroll moves the list, for the picture with the folded logo.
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
                    if i > 0 { RowLine() }
                    StoryCard(story: story, hero: hero && i == 0, here: here)
                }
                .id(story.id)
            }
        }
    }
}

/// The day at the left, in Bana Özel the followed words; order and notifications at the right.
private struct DateRow: View {
    @EnvironmentObject private var model: AppModel
    let topic: String
    @Binding var word: String?

    var body: some View {
        HStack(spacing: 0) {
            if topic == Topic.forYou {
                words
            } else {
                Text(Date.now, format: .dateTime.day().month(.wide).weekday(.wide))
                    .typo(13, 20, .medium).foregroundStyle(Color("Muted")).padding(.leading, 16)
                Spacer(minLength: 8)
            }
            SortMenu().padding(.trailing, 7)
            Button { model.path.append(.notices) } label: {
                Ico("bell").foregroundStyle(Color("Muted"))
                    .overlay(alignment: .topTrailing) {
                        if model.hasNewNotices {
                            // Cut out of the bell by a ring in the page's colour.
                            Circle().fill(Color("Brand")).frame(width: 8, height: 8).padding(1.5).background(PageFill(), in: Circle()).offset(x: 1.5, y: -1.5)
                        }
                    }
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(Text("notices.title"))
            .accessibilityValue(Text(model.hasNewNotices ? LocalizedStringKey("notices.new") : ""))
            .accessibilityIdentifier("bell")
        }
        .padding(.trailing, 6)
        .frame(minHeight: topic == Topic.forYou ? 56 : 46)
    }

    private var words: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                Button { model.sheet = .follow(nil) } label: {
                    Ico("add", 22).foregroundStyle(Color("OnSelected"))
                        .frame(width: 40, height: 36)
                        .background(Color("Selected"), in: Capsule())
                        .touch(2, 4)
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
            .padding(.trailing, 24)
        }
        .mask(alignment: .leading) {
            HStack(spacing: 0) {
                Color.black
                LinearGradient(colors: [.black, .clear], startPoint: .leading, endPoint: .trailing).frame(width: 24)
            }
        }
    }
}

/// The order of the lists; in the accent's tone when it isn't the usual one.
struct SortMenu: View {
    @EnvironmentObject private var model: AppModel
    /// Search keeps its own order while it is open.
    var order: Binding<SearchSort>?

    var body: some View {
        let value = order ?? $model.settings.sort
        Menu {
            Picker("search.sort", selection: value) {
                Text(order == nil ? LocalizedStringKey("sort.top") : LocalizedStringKey("search.sort.relevant")).tag(SearchSort.relevant)
                Text("search.sort.popular").tag(SearchSort.popular)
                Text("search.sort.recent").tag(SearchSort.recent)
            }
        } label: {
            Ico("sort", 22)
                .foregroundStyle(value.wrappedValue == .relevant ? Color("Muted") : Color("AccentColor"))
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("search.sort"))
        .accessibilityIdentifier("sort")
    }
}
