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

/// Which lists are away from their start: the logo is whole over a list at its start and only the G over a moved one. Its own
/// object, so that a moving list draws nothing but the top row anew.
@MainActor
final class FeedPlaces: ObservableObject {
    @Published private(set) var moved: Set<String> = []
    let logo = LogoMotion()

    /// Past 24 points the list counts as moved, and only back within 4 of its start as at the start: no flicker around one line.
    func now(_ topic: String, _ y: CGFloat) {
        logo.now(topic, y)
        if y > 24 { if !moved.contains(topic) { moved.insert(topic) } } else if y <= 4, moved.contains(topic) { moved.remove(topic) }
    }
}

#if DEBUG
/// Moves the list on the screen by points, for a picture.
@MainActor
private enum DebugScroll {
    static func move(to y: Double) {
        for case let scene as UIWindowScene in UIApplication.shared.connectedScenes { scene.windows.forEach { look($0, y) } }
    }

    private static func look(_ v: UIView, _ y: Double) {
        if let s = v as? UIScrollView, s.contentSize.height > s.bounds.height * 1.5, s.convert(s.bounds, to: nil).minX == 0 {
            s.setContentOffset(CGPoint(x: 0, y: y - s.adjustedContentInset.top), animated: false)
            return
        }
        v.subviews.forEach { look($0, y) }
    }
}
#endif

/// The logo at the feed's top, drawn by where its list is.
private struct FeedLogo: View {
    @ObservedObject var motion: LogoMotion
    let name: String
    /// The strip's lower edge under the logo's middle, where the name comes out: 25 for half the strip, 6 back for the low line.
    private static let edge: CGFloat = 19

    var body: some View {
        let p = motion.p, k = LogoMotion.fade(p)
        HStack(spacing: 10) {
            Image("LogoG").resizable().frame(width: Logo.g, height: 24)
                .overlay(alignment: .leading) {
                    Image("LogoLetters").resizable().frame(width: Logo.rest, height: 24)
                        .opacity(1 - k)
                        .offset(x: Logo.g, y: -3 * k)
                }
                .offset(y: -1)
            // A long name ends before the drawings, cut once for its last place; very large text stops growing here, as in the bars.
            Text(name).typo(17, 22, .semibold).foregroundStyle(Color("Ink")).lineLimit(1)
                .dynamicTypeSize(...DynamicTypeSize.xLarge)
                .offset(y: motion.way * (1 - p))
                .opacity(p > 0 ? 1 : 0)
                .frame(height: Self.edge * 2)
                // The window stands still and softens over its last 8 points; the name moves behind it.
                .mask {
                    LinearGradient(stops: [.init(color: .black, location: 0), .init(color: .black, location: 1 - 8 / (Self.edge * 2)), .init(color: .clear, location: 1)],
                                   startPoint: .top, endPoint: .bottom)
                }
                .frame(minWidth: Logo.rest - 10, alignment: .leading)
        }
        .frame(height: 24)
        .touch(0, 10)
        .accessibilityElement()
        .accessibilityLabel(Text(p < 0.5 ? "Gözet" : "Gözet, " + name))
        .accessibilityAddTraits(.isHeader)
    }
}

/// Menu, logo, order and notifications, low on their line. Over a moved list the logo is the G with the section's name beside it, so
/// that it is always known where one is (Ege, Dec 27); at the start of the list the name stands under the line.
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
                FeedLogo(motion: places.logo, name: Topic.name(model.section))
            }
                .buttonStyle(.plain)
                .padding(.leading, -0.5)
                .accessibilityHint(Text("menu.top"))
                .accessibilityIdentifier("logo")
            Spacer(minLength: 8)
            SortMenu(tone: Color("Ink"), size: 24)
            bell
        }
        // Low on the line, as Ege chose: the drawings' middle is 19 points over it, the same as in Android's drawing. The line
        // stays where the other screens have theirs.
        .offset(y: 6)
        .frame(maxWidth: .infinity, minHeight: 50)
        .hairline()
        .zIndex(1)
        .onAppear { places.logo.still = still; places.logo.show(model.section, at: true) }
        .onChange(of: still) { _, v in places.logo.still = v }
        .onChange(of: model.section) { _, now in places.logo.show(now) }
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
    @EnvironmentObject private var places: FeedPlaces
    let topic: String

    var body: some View {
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
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { h in places.logo.way = LogoMotion.way + max(0, h - 35) / 2 }
    }
}

/// Says whether a list is under a finger or still moving, where the system tells.
private struct HeldList: ViewModifier {
    let changed: (Bool) -> Void

    func body(content: Content) -> some View {
        if #available(iOS 18, *) {
            content.onScrollPhaseChange { _, now in changed(now != .idle) }
        } else {
            content
        }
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
            .modifier(HeldList { [topic] now in places.logo.phase(topic, held: now) })
            .refreshable { await model.load(topic, force: true) }
            .onChange(of: model.topTaps) { _, _ in
                if model.tab == .news, model.section == topic { withAnimation { proxy.scrollTo("top", anchor: .top) } }
            }
            #if DEBUG
            .task(id: state != nil) {
                if let y = ProcessInfo.processInfo.arguments.firstIndex(of: "-scrolly").flatMap({ Double(ProcessInfo.processInfo.arguments[$0 + 1]) }), topic == model.section, state != nil {
                    try? await Task.sleep(for: .seconds(3))
                    DebugScroll.move(to: y)
                    try? await Task.sleep(for: .milliseconds(100))
                    places.logo.hold()
                }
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
        .task(id: ahead) { if ahead > 0 { fetchAhead() } }
        // Changing sections or outlets in Settings empties the lists while this screen stays up.
        .onChange(of: state == nil) { _, empty in if empty && near { Task { await model.load(topic) } } }
        .onChange(of: phase) { _, p in if p == .active && near { Task { await model.load(topic) } } }
        .onChange(of: model.section) { _, now in if now == topic { Task { await model.load(topic) } } }
    }

    /// 1 for a loaded list beside the open one, 2 for the open one itself.
    private var ahead: Int {
        guard near, case .stories(let list)? = state, !list.isEmpty else { return 0 }
        return topic == model.section ? 2 : 1
    }

    /// A section opens with its pictures in place, and the open one has the next rows' ready.
    private func fetchAhead() {
        guard case .stories(let list)? = state, model.settings.showImages, model.settings.density == 1 else { return }
        let all = model.arranged(topic, list).prefix(ahead == 2 ? 14 : 6).enumerated().map { i, st in
            (url: st.picture.isEmpty && i > 0 ? PagePictures.known(st.lead.link) ?? "" : st.picture, pixels: i == 0 ? Pictures.hero : Pictures.row)
        }
        Pictures.ahead(ahead == 2 ? Array(all.dropFirst(4)) : all)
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
