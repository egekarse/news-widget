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
        .task(id: model.section) { await model.prepare(around: model.section) }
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
    /// The strip has the section's name, so the list's own isn't read a second time.
    @Published private(set) var named = false
    let logo = LogoMotion()

    init() { logo.crossed = { [weak self] on in self?.named = on } }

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

/// The logo at the feed's top, drawn by where its list is: over a moved one only the G stays.
private struct FeedLogo: View {
    @ObservedObject var motion: LogoMotion

    var body: some View {
        let k = LogoMotion.fade(motion.p)
        HStack(spacing: 0) {
            Image("LogoG").resizable().frame(width: Logo.g, height: 24)
            Image("LogoLetters").resizable().frame(width: Logo.rest, height: 24).opacity(1 - k).offset(y: -3 * k)
        }
        .offset(y: -1)
        .touch(0, 10)
        .accessibilityElement()
        .accessibilityLabel("Gözet")
    }
}

/// The section's name in the strip over a moved list: it comes up from under the line to the middle of the screen, as Kayıtlar and
/// Ayarlar have theirs.
private struct FeedName: View {
    @ObservedObject var motion: LogoMotion
    let name: String
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 1
    /// From the name's middle to the strip's lower edge: 25 for half the strip, 6 back for the low line.
    private static let edge: CGFloat = 19

    var body: some View {
        let p = motion.p
        // The last 8 points soften; less under large text, whose letters reach lower.
        let soft: CGFloat = 8 / min(1.3, max(1, unit))
        // Not there at all over a list at its start: hidden only by its opacity, VoiceOver still found it.
        if p > 0 {
            StripName {
                Text(name).typo(17, 22, .semibold, most: 1.3).foregroundStyle(Color("Ink")).lineLimit(1)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier("strip-name")
                    .accessibilityHidden(p < 0.5)
            }
            .offset(y: motion.way * (1 - p))
            .frame(height: Self.edge * 2)
            // The window stands still; the name moves behind it.
            .mask {
                VStack(spacing: 0) {
                    Color.black
                    LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom).frame(height: soft)
                }
            }
            .allowsHitTesting(false)
        }
    }
}

/// Menu, logo, order and notifications, low on their line. Over a moved list only the G is left of the logo and the section's name
/// stands in the middle (Ege, Dec 27); at the start of the list the name is the page's title under the line.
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
                FeedLogo(motion: places.logo)
            }
                .buttonStyle(.plain)
                .padding(.leading, -0.5)
                .accessibilityHint(Text("menu.top"))
                .accessibilityIdentifier("logo")
            Spacer(minLength: 8)
            SortMenu(tone: Color("Ink"), size: 24)
            bell
        }
        .overlay { FeedName(motion: places.logo, name: Topic.name(model.section)) }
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

/// Under the line: the section's name as the page's title, the day at the right. They leave with the stories. 53 from the line to the
/// first picture, the name's middle at 28.
private struct NameRow: View {
    @EnvironmentObject private var places: FeedPlaces
    let topic: String

    var body: some View {
        // A long name first takes the weekday away, then the day, and is cut last.
        ViewThatFits(in: .horizontal) {
            row(Date.FormatStyle.dateTime.day().month(.wide).weekday(.wide), whole: true)
            row(Date.FormatStyle.dateTime.day().month(.wide), whole: true)
            row(nil, whole: false)
        }
        .padding(.vertical, 5)
        .padding(.top, 7)
        .padding(.bottom, 4)
        .padding(.horizontal, 16)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { h in
            // Under it 7 and half of the row without its lower 4, over it the 19 to the strip's name.
            let half: Double = (Double(h) - 11) / 2
            places.logo.way = 26 + half
        }
    }

    private func row(_ day: Date.FormatStyle?, whole: Bool) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Text(Topic.name(topic)).typo(26, 32, .bold, tracking: -0.014, most: 1.3).foregroundStyle(Color("Ink")).lineLimit(1)
                .fixedSize(horizontal: whole, vertical: false)
                .accessibilityAddTraits(.isHeader)
                .accessibilityIdentifier("section-name")
                .accessibilityHidden(places.named)
            Spacer(minLength: 8)
            if let day {
                Text(Date.now, format: day).typo(13, 18, most: 1.3).foregroundStyle(Color("Muted")).fixedSize()
                    .accessibilityIdentifier("section-date")
            }
        }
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
