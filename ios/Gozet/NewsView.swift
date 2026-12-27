import SwiftUI

/// THROWAWAY BRANCH, pictures only: 0 today's look, 1 Halit's idea, 2 one heading without the line in between.
let titleLook: Int = {
    let a = ProcessInfo.processInfo.arguments
    return a.firstIndex(of: "-baslik").flatMap { $0 + 1 < a.count ? Int(a[$0 + 1]) : nil } ?? 0
}()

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

/// Which lists are away from their start: the logo is whole over a list at its start and only the G over a moved one. Its own
/// object, so that a moving list draws nothing but the top row anew.
@MainActor
final class FeedPlaces: ObservableObject {
    @Published private(set) var moved: Set<String> = []

    /// Past 24 points the list counts as moved, and only back within 4 of its start as at the start: no flicker around one line.
    func now(_ topic: String, _ y: CGFloat) {
        if y > 24 { if !moved.contains(topic) { moved.insert(topic) } } else if y <= 4, moved.contains(topic) { moved.remove(topic) }
    }
}

/// Menu, logo, order and notifications, low on their line.
private struct FeedBar: View {
    @EnvironmentObject private var model: AppModel
    @EnvironmentObject private var places: FeedPlaces
    @Environment(\.accessibilityReduceMotion) private var still

    var body: some View {
        HStack(spacing: 0) {
            Button { model.menuOpen = true } label: {
                Ico("menu").foregroundStyle(Color("Ink")).frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(Text("menu.title"))
            .accessibilityIdentifier("menu")
            .tourTarget(.menu)
            .padding(.leading, 2.5)
            Button { model.topTaps += 1 } label: {
                Logo(letters: !places.moved.contains(model.section)).offset(y: -1).touch(0, 10)
                    .animation(still ? nil : .easeOut(duration: 0.22), value: places.moved.contains(model.section))
            }
                .buttonStyle(.plain)
                .padding(.leading, -0.5)
                .accessibilityHint(Text("menu.top"))
            if titleLook > 0, places.moved.contains(model.section) {
                Text(Topic.name(model.section)).typo(18, 24, .semibold).foregroundStyle(Color("Ink")).lineLimit(1).padding(.leading, 10).transition(.opacity)
            }
            Spacer(minLength: 0)
            SortMenu(tone: Color("Ink"), size: 24)
            bell
        }
        // Low on the line, as Ege chose: the drawings' middle is 19 points over it, the same as in Android's drawing. The line
        // stays where the other screens have theirs.
        .offset(y: titleLook == 0 ? 6 : 2)
        .frame(maxWidth: .infinity, minHeight: titleLook == 0 ? 50 : 46)
        .overlay(alignment: .bottom) { if titleLook != 2 || places.moved.contains(model.section) { Color.clear.frame(height: 1).hairline() } }
        .zIndex(1)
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
        .padding(.trailing, 5)
        .accessibilityLabel(Text("notices.title"))
        .accessibilityValue(Text(model.hasNewNotices ? LocalizedStringKey("notices.new") : ""))
        .accessibilityIdentifier("bell")
    }
}

/// Under the line: the section's name at the left, the day at the right. They leave with the stories.
private struct NameRow: View {
    let topic: String

    var body: some View {
        if titleLook > 0 {
            VStack(spacing: 0) {
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text(Topic.name(topic)).typo(23, 29, .bold, tracking: -0.01).foregroundStyle(Color("Ink")).lineLimit(1)
                    Spacer(minLength: 0)
                    Text(Date.now, format: .dateTime.day().month(.wide).weekday(.wide)).typo(13, 18).foregroundStyle(Color("Muted")).fixedSize()
                }
                .padding(.horizontal, 16)
                .padding(.top, titleLook == 1 ? 9 : 4)
                .padding(.bottom, 9)
                Color.clear.frame(height: 1).hairline()
                Color.clear.frame(height: 14)
            }
        } else { today }
    }

    private var today: some View {
        HStack(spacing: 8) {
            Text(Topic.name(topic)).typo(16, 22, .semibold).foregroundStyle(Color("Ink")).lineLimit(1)
                .accessibilityAddTraits(.isHeader)
                .accessibilityIdentifier("section-name")
            Spacer(minLength: 0)
            // Always whole; a long name is cut before it.
            Text(Date.now, format: .dateTime.day().month(.wide).weekday(.wide)).typo(13, 18).foregroundStyle(Color("Muted")).fixedSize()
                .accessibilityIdentifier("section-date")
        }
        .padding(.horizontal, 16)
        .frame(minHeight: 35)
    }
}

/// One section: its name and the day, the story for the top, then the rest.
struct FeedView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.scenePhase) private var phase
    @EnvironmentObject private var places: FeedPlaces
    let topic: String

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
                    NameRow(topic: topic)
                    content
                }
                .padding(.bottom, 16)
                .id("top")
                .onGeometryChange(for: CGFloat.self) { [topic] g in -g.frame(in: .named("feed-" + topic)).minY } action: { y in places.now(topic, y) }
            }
            .coordinateSpace(.named("feed-" + topic))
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
        .onChange(of: model.section) { _, now in if now == topic { Task { await model.load(topic) } } }
    }

    @ViewBuilder private var content: some View {
        switch state {
        case .stories(let stories) where stories.isEmpty:
            if topic == Topic.forYou && !model.settings.personalize {
                // Only followed words fill it now, and a word can be added from here.
                if model.settings.followed.isEmpty {
                    EmptyNote(icon: "tag", title: "foryou.empty", detail: "foryou.empty_detail", button: "foryou.add") { model.sheet = .follow(nil) }
                } else {
                    EmptyNote(icon: "tag", title: "foryou.none", button: "foryou.add") { model.sheet = .follow(nil) }
                }
            } else {
                EmptyNote(icon: "eyeoff", title: "feed.hidden", detail: "feed.hidden.detail")
            }
        case .stories(let stories):
            StoryList(stories: model.arranged(topic, stories), hero: true, choosesTitles: ![Topic.forYou, Topic.kktc, Topic.mine].contains(topic) && model.settings.language != .en)
            if topic == Topic.mine {
                OlderStories(outlets: model.settings.customOutlets.map(\.name), shown: stories, filter: StoryFilter(model.settings))
            }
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
    /// The first five headlines can give way to a sentence of the story when they say nothing.
    var choosesTitles = false

    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(Array(stories.enumerated()), id: \.element.id) { i, story in
                VStack(spacing: 0) {
                    StoryCard(story: story, hero: hero && i == 0, here: here, choosesTitle: choosesTitles && i < 5, first: hero && i == 0)
                    RowLine()
                }
                .id(story.id)
            }
        }
    }
}

/// The order of the lists: the system's small menu, its drawing in the accent's tone when the order isn't the usual one.
struct SortMenu: View {
    @EnvironmentObject private var model: AppModel
    var tone = Color("Muted")
    var size: CGFloat = 22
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
            Ico("sort", size)
                .foregroundStyle(value.wrappedValue == .relevant ? tone : Color("AccentColor"))
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("search.sort"))
        .accessibilityIdentifier("sort")
    }
}
