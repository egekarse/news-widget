import SwiftUI
import WidgetKit

/// The four tabs, with stories, outlets, notifications and settings pages opening over them.
struct RootView: View {
    @EnvironmentObject private var model: AppModel
    /// A tab is built on its first visit and then keeps its place.
    @State private var visited: Set<AppModel.Tab> = []

    var body: some View {
        NavigationStack(path: $model.path) {
            BarScreen {
                ZStack {
                    ForEach(AppModel.Tab.allCases, id: \.self) { tab in
                        if tab == model.tab || visited.contains(tab) {
                            screen(tab)
                                .opacity(tab == model.tab ? 1 : 0)
                                .allowsHitTesting(tab == model.tab)
                                .accessibilityHidden(tab != model.tab)
                        }
                    }
                }
            } bar: {
                BottomBar()
            }
            .background(PageBackground().ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: Route.self, destination: page)
        }
        .tint(Color("AccentColor"))
        .sheet(item: $model.sheet) { SheetView(sheet: $0).environmentObject(model).environment(\.blackPage, model.settings.theme == .black) }
        .overlay(alignment: .bottom) {
            if let notice = model.notice {
                Text(notice)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(Color("Paper"))
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 12)
                    .background(Color("Ink"), in: RoundedRectangle(cornerRadius: 14))
                    .padding(.horizontal, 24)
                    .padding(.bottom, 56)
                    .allowsHitTesting(false)
                    .transition(.opacity)
            }
        }
        .animation(.easeOut(duration: 0.2), value: model.notice)
        .onChange(of: model.notice) { _, n in if let n { AccessibilityNotification.Announcement(n).post() } }
        .onChange(of: model.tab, initial: true) { _, t in visited.insert(t) }
        .task { await model.rootAppeared() }
        #if DEBUG
        .task { await model.runArguments() }
        #endif
    }

    @ViewBuilder private func screen(_ tab: AppModel.Tab) -> some View {
        switch tab {
        case .news: NewsView()
        case .search: SearchView()
        case .saved: SavedView()
        case .settings: SettingsView()
        }
    }

    @ViewBuilder private func page(_ route: Route) -> some View {
        switch route {
        case .story(let s, let here): ReaderView(story: s, here: here)
        case .outlet(let name): OutletView(name: name)
        case .notices: NoticesView()
        case .settings(let p): p.view
        }
    }
}

/// Swiping from the left edge goes back also where Gözet draws its own top row.
extension UINavigationController: @retroactive UIGestureRecognizerDelegate {
    override open func viewDidLoad() {
        super.viewDidLoad()
        interactivePopGestureRecognizer?.delegate = self
    }

    public func gestureRecognizerShouldBegin(_ g: UIGestureRecognizer) -> Bool { viewControllers.count > 1 }
}

/// Four equal cells on a flat bar. Tapping the open tab again takes its list to the top.
struct BottomBar: View {
    @EnvironmentObject private var model: AppModel

    private let tabs: [(AppModel.Tab, LocalizedStringKey, String)] = [
        (.news, "tab.news", "newspaper"), (.search, "tab.search", "magnifyingglass"),
        (.saved, "tab.saved", "bookmark"), (.settings, "settings.title", "slider.horizontal.3"),
    ]

    var body: some View {
        HStack(spacing: 0) {
            ForEach(tabs, id: \.0) { tab, name, icon in
                let on = model.tab == tab
                Button {
                    if on { model.topTaps += 1 } else { model.tab = tab }
                } label: {
                    VStack(spacing: 0) {
                        Image(systemName: icon)
                            .font(.system(size: 18, weight: .medium))
                            .foregroundStyle(on ? Color("OnSelected") : Color("Muted"))
                            .frame(width: Bar.pill.width, height: Bar.pill.height)
                            .background(on ? Color("Selected") : .clear, in: Capsule())
                            .padding(.top, Bar.icon - Bar.pill.height / 2)
                        Spacer(minLength: 0)
                        Text(name)
                            .font(.system(size: 11, weight: on ? .semibold : .medium))
                            .foregroundStyle(on ? Color("Ink") : Color("Muted"))
                            .lineLimit(1)
                            .frame(height: Bar.name)
                    }
                    .padding(.bottom, Bar.foot)
                    .frame(maxWidth: .infinity)
                    .frame(height: Bar.height)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
                .accessibilityShowsLargeContentViewer { Label(name, systemImage: icon) }
            }
        }
        .padding(.horizontal, 8)
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
        .hairline(.top)
        .background(Color("Card").ignoresSafeArea(edges: .bottom))
    }
}

/// Pages under Ayarlar and the ones other screens open straight away.
enum SettingsPage: Hashable {
    case categories, sources, notifications, followed, hidden, theme, textSize, openIn, widget, about, licenses
    case legal(String)
    #if DEBUG
    case widgetPreview
    #endif

    @ViewBuilder @MainActor var view: some View {
        switch self {
        case .categories: CategoriesView()
        case .sources: SourcesView()
        case .notifications: NotificationSettings()
        case .followed: WordsView(kind: .followed)
        case .hidden: WordsView(kind: .hidden)
        case .theme: ThemePage()
        case .textSize: TextSizePage()
        case .openIn: OpenInPage()
        case .widget: WidgetPage()
        case .about: AboutPage()
        case .licenses: LicensesView()
        case .legal(let id): LegalView(doc: LegalDoc.all.first { $0.id == id } ?? .privacy)
        #if DEBUG
        case .widgetPreview: WidgetPreviewScreen()
        #endif
        }
    }
}

#if DEBUG
/// Draws the Home Screen widget in its three sizes with today's headlines, for CI screenshots.
struct WidgetPreviewScreen: View {
    @State private var entry: NewsEntry?

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                if let entry {
                    ForEach([(WidgetFamily.systemSmall, CGSize(width: 170, height: 170)), (.systemMedium, CGSize(width: 364, height: 171)),
                             (.systemLarge, CGSize(width: 364, height: 382))], id: \.1.height) { family, size in
                        NewsWidgetView(entry: NewsEntry(date: entry.date, updated: entry.updated, title: entry.title,
                                                        stories: Array(entry.stories.prefix(family == .systemSmall ? 1 : family == .systemMedium ? 3 : 5)),
                                                        thumbs: entry.thumbs), forced: family)
                            .padding(16)
                            .frame(width: size.width, height: size.height)
                            .background(Color("Paper"), in: RoundedRectangle(cornerRadius: 22))
                            .shadow(radius: 6)
                    }
                } else {
                    ProgressView()
                }
            }
            .padding()
        }
        .background(Color.gray.opacity(0.3))
        .task {
            let stories = (try? await Feeds.gundem(.turkiye)) ?? []
            let thumbs = await WidgetImages.thumbs(for: Array(stories.prefix(5)))
            entry = NewsEntry(date: .now, updated: .now, title: "Gündem", stories: stories, thumbs: thumbs)
        }
    }
}
#endif
