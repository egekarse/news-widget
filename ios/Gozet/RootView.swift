import SwiftUI
import WidgetKit

struct RootView: View {
    @EnvironmentObject private var model: AppModel
    @State private var screen = Topic.top
    @State private var region: Region = Store.load().home
    @State private var showSettings = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                TopicBar(screens: model.screens, selection: $screen)
                TabView(selection: $screen) {
                    ForEach(model.screens, id: \.self) { topic in
                        FeedView(region: region, topic: topic).tag(topic)
                    }
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
                .ignoresSafeArea(edges: .bottom)
            }
            .background(Color("Paper").ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Image("Wordmark").resizable().scaledToFit().frame(height: 24)
                        .accessibilityLabel("Gözet")
                }
                ToolbarItem(placement: .topBarLeading) {
                    if model.settings.countries.count > 1 {
                        Menu {
                            Picker("menu.country", selection: $region) {
                                ForEach(model.settings.countries) { Text($0.label).tag($0) }
                            }
                        } label: {
                            Label(region.label, systemImage: "globe").labelStyle(.titleAndIcon).font(.subheadline.weight(.semibold))
                        }
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button { showSettings = true } label: { Image(systemName: "gearshape") }
                        .accessibilityLabel(Text("settings.title"))
                }
            }
            .navigationDestination(item: $model.opened) { story in
                ReaderView(story: story, home: region)
            }
            .sheet(isPresented: $showSettings) { SettingsView().environmentObject(model) }
            #if DEBUG
            .sheet(item: Binding(get: { model.debugScreen.map(DebugScreen.init) }, set: { model.debugScreen = $0?.id })) { d in
                Group {
                    switch d.id {
                    case "settings": SettingsView()
                    case "categories": NavigationStack { CategoriesView() }
                    case "countries": NavigationStack { CountriesView() }
                    case "legal": NavigationStack { LegalView(doc: .privacy) }
                    default: WidgetPreviewScreen()
                    }
                }
                .environmentObject(model)
            }
            .task {
                let args = ProcessInfo.processInfo.arguments
                if let i = args.firstIndex(of: "-topic"), i + 1 < args.count { screen = args[i + 1] }
                if let i = args.firstIndex(of: "-outlet"), i + 1 < args.count,
                   let p = (PUBLISHERS.values.flatMap { $0 } + TRADE_FEEDS.values.flatMap { $0 }).first(where: { $0.name == args[i + 1] }),
                   let a = try? await Feeds.publisher(p).first {
                    model.open(Story(items: [a]), topic: nil)
                }
                guard args.contains("-reader") || args.contains("-alerts") else { return }
                for _ in 0..<120 {
                    if case .stories(let s)? = model.feeds[model.key(region, Topic.top)], let first = s.first {
                        if args.contains("-alerts") { await Alerts.demo(s) } else { model.open(first, topic: nil) }
                        return
                    }
                    try? await Task.sleep(for: .milliseconds(500))
                }
            }
            #endif
            .task { await model.rootAppeared() }
            .onChange(of: model.settings.countries) { _, list in
                if !list.contains(region) { region = list.first ?? .turkiye }
            }
            .onChange(of: model.screens) { _, list in
                if !list.contains(screen) { screen = Topic.top }
            }
        }
        .tint(Color("AccentColor"))
    }
}

/// The sections as a scrolling row with the selected one underlined.
struct TopicBar: View {
    let screens: [String]
    @Binding var selection: String

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 18) {
                    ForEach(screens, id: \.self) { id in
                        Button {
                            withAnimation(.easeOut(duration: 0.2)) { selection = id }
                        } label: {
                            VStack(spacing: 6) {
                                Text(Topic.of(id)?.label ?? id)
                                    .font(.subheadline.weight(selection == id ? .semibold : .regular))
                                    .foregroundStyle(selection == id ? Color("Ink") : Color("Ink").opacity(0.6))
                                Capsule().fill(selection == id ? Color("AccentColor") : .clear).frame(height: 3)
                            }
                            .fixedSize()
                            .frame(minHeight: 44)
                        }
                        .buttonStyle(.plain)
                        .id(id)
                    }
                }
                .padding(.horizontal, 16)
            }
            .onChange(of: selection) { _, id in withAnimation { proxy.scrollTo(id, anchor: .center) } }
        }
        .background(Color("Paper"))
        .overlay(alignment: .bottom) { Divider() }
    }
}

#if DEBUG
struct DebugScreen: Identifiable { let id: String }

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
            let s = Store.load()
            let stories = (try? await Feeds.gundem(s.home)) ?? []
            let thumbs = await WidgetImages.thumbs(for: Array(stories.prefix(5)))
            entry = NewsEntry(date: .now, updated: .now, title: "Gündem", stories: stories, thumbs: thumbs)
        }
    }
}
#endif
