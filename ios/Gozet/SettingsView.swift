import SwiftUI
import UserNotifications

struct SettingsView: View {
    @EnvironmentObject private var model: AppModel

    private var s: AppSettings { model.settings }

    var body: some View {
        VStack(spacing: 0) {
            TitleBar(title: "settings.title")
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        SettingsCard("settings.feed") {
                            SettingsRow(.categories, "settings.categories", "newspaper", value: String(s.topics.count))
                            SettingsRow(.sources, "sources.title", "globe", value: s.muted.isEmpty ? "" :
                                String(format: NSLocalizedString("sources.hidden_count", comment: ""), s.muted.count))
                            SettingsRow(.notifications, "settings.notifications", "bell",
                                        value: NSLocalizedString(s.breaking || s.digest || s.highlights ? "common.on" : "common.off", comment: ""))
                            SettingsRow(.followed, "words.followed", "number", value: count(s.followed))
                            SettingsRow(.hidden, "words.hidden", "eye.slash", value: count(s.mutedWords), last: true)
                        }
                        .id("top")
                        SettingsCard("settings.look") {
                            SettingsRow(.theme, "settings.theme", "circle.lefthalf.filled", value: NSLocalizedString("theme." + s.theme.rawValue, comment: ""))
                            SettingsRow(.textSize, "settings.text_size", "textformat.size",
                                        value: s.textScale == 1 ? NSLocalizedString("size.normal", comment: "") : s.textScale.percent)
                            SettingsRow(.openIn, "settings.open_in", "arrow.up.right.square",
                                        detail: s.openInBrowser ? "settings.open_in.browser" : "settings.open_in.reader", last: true)
                        }
                        SettingsCard("settings.app") {
                            SettingsRow(.widget, "settings.widget", "square.grid.2x2", value: Topic.of(s.widgetTopic)?.label ?? "")
                            SettingsRow(.about, "settings.about", "info.circle", last: true)
                        }
                    }
                    .padding(.bottom, 24)
                }
                .onChange(of: model.topTaps) { _, _ in
                    if model.tab == .settings { withAnimation { proxy.scrollTo("top", anchor: .top) } }
                }
            }
        }
    }
}

private func count(_ list: [String]) -> String { list.isEmpty ? "" : String(list.count) }

private struct SettingsCard<Rows: View>: View {
    let title: LocalizedStringKey
    let rows: Rows

    init(_ title: LocalizedStringKey, @ViewBuilder rows: () -> Rows) {
        self.title = title
        self.rows = rows()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title).typo(13.5, 20, .semibold).foregroundStyle(Color("Muted")).padding(.leading, 2).accessibilityAddTraits(.isHeader)
            VStack(spacing: 0) { rows }.background(Color("Card"), in: RoundedRectangle(cornerRadius: 16))
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
    }
}

private struct SettingsRow: View {
    @EnvironmentObject private var model: AppModel
    let page: SettingsPage
    let title: LocalizedStringKey
    let icon: String
    var value = ""
    var detail: LocalizedStringKey?
    var last = false

    init(_ page: SettingsPage, _ title: LocalizedStringKey, _ icon: String, value: String = "", detail: LocalizedStringKey? = nil, last: Bool = false) {
        self.page = page
        self.title = title
        self.icon = icon
        self.value = value
        self.detail = detail
        self.last = last
    }

    var body: some View {
        Button { model.path.append(.settings(page)) } label: {
            HStack(spacing: 14) {
                Image(systemName: icon).font(.system(size: 17, weight: .medium)).foregroundStyle(Color("Muted")).frame(width: 22).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 0) {
                    Text(title).typo(16, 22, .medium).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                    if let detail { Text(detail).typo(13, 18).foregroundStyle(Color("Muted")) }
                }
                Spacer(minLength: 8)
                Text(verbatim: value).typo(14.5, 20).foregroundStyle(Color("Muted")).lineLimit(1)
                Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(Color("Muted")).accessibilityHidden(true)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
            .frame(minHeight: 47)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .overlay(alignment: .bottom) { if !last { Rectangle().fill(Color("Line")).frame(height: 1).padding(.leading, 50) } }
    }
}

// MARK: Pages

private extension View {
    func settingsPage(_ title: LocalizedStringKey) -> some View {
        paperList().navigationTitle(Text(title)).navigationBarTitleDisplayMode(.inline)
    }
}

private struct ChoiceRow: View {
    let title: LocalizedStringKey
    var detail: LocalizedStringKey?
    let on: Bool
    let choose: () -> Void

    var body: some View {
        Button(action: choose) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).foregroundStyle(Color("Ink"))
                    if let detail { Text(detail).font(.footnote).foregroundStyle(Color("Muted")) }
                }
                Spacer()
                if on { Image(systemName: "checkmark").fontWeight(.semibold).foregroundStyle(Color("AccentColor")) }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

struct ThemePage: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        List {
            ForEach(AppTheme.allCases, id: \.self) { t in
                ChoiceRow(title: LocalizedStringKey("theme." + t.rawValue), on: model.settings.theme == t) { model.settings.theme = t }
            }
            .listRowBackground(Color("Card"))
        }
        .settingsPage("settings.theme")
    }
}

struct TextSizePage: View {
    @EnvironmentObject private var model: AppModel
    @ScaledMetric(relativeTo: .body) private var size = 17.0

    var body: some View {
        List {
            Section {
                TextSizeSlider().padding(.vertical, 4)
                Text("size.sample")
                    .font(.system(size: size * model.settings.textScale, design: model.settings.readerSerif ? .serif : .default))
                    .lineSpacing(size * model.settings.textScale * (27.0 / 17 - 1.193))
                    .foregroundStyle(Color("Ink"))
                    .padding(.vertical, 6)
            } footer: { Text("size.footer") }
            .listRowBackground(Color("Card"))
        }
        .settingsPage("settings.text_size")
    }
}

struct OpenInPage: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        List {
            Group {
                ChoiceRow(title: "settings.open_in.reader", detail: "settings.open_in.reader_detail", on: !model.settings.openInBrowser) { model.settings.openInBrowser = false }
                ChoiceRow(title: "settings.open_in.browser", detail: "settings.open_in.browser_detail", on: model.settings.openInBrowser) { model.settings.openInBrowser = true }
            }
            .listRowBackground(Color("Card"))
        }
        .settingsPage("settings.open_in")
    }
}

struct WidgetPage: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        List {
            Section {
                ForEach([Topic.top, Topic.latest] + Topic.choosable.map(\.id), id: \.self) { id in
                    ChoiceRow(title: LocalizedStringKey(Topic.of(id)?.label ?? id), on: model.settings.widgetTopic == id) { model.settings.widgetTopic = id }
                }
            } header: { Text("settings.widget_section") }
            .listRowBackground(Color("Card"))
        }
        .settingsPage("settings.widget")
    }
}

struct NotificationSettings: View {
    @EnvironmentObject private var model: AppModel
    @State private var denied = false

    var body: some View {
        Form {
            Group {
                if denied {
                    Section {
                        Button("settings.notifications_open") {
                            if let u = URL(string: UIApplication.openNotificationSettingsURLString) { UIApplication.shared.open(u) }
                        }
                    }
                }
                Section {
                    Toggle("settings.breaking", isOn: $model.settings.breaking)
                    Toggle("settings.digest", isOn: $model.settings.digest)
                    Toggle("settings.highlights", isOn: $model.settings.highlights)
                    Toggle("settings.quiet_nights", isOn: $model.settings.quietNights)
                } footer: { Text("settings.notifications_footer") }
            }
            .listRowBackground(Color("Card"))
        }
        .settingsPage("settings.notifications")
        .task {
            let s = await UNUserNotificationCenter.current().notificationSettings()
            denied = s.authorizationStatus == .denied
        }
        .onChange(of: [model.settings.breaking, model.settings.digest, model.settings.highlights]) { _, on in
            if on.contains(true) { Task { await Alerts.requestPermission() } }
            if !model.settings.digest { Alerts.cancelDigest() }
            Alerts.schedule()
        }
    }
}

struct AboutPage: View {
    @EnvironmentObject private var model: AppModel
    @State private var confirmClear = false

    var body: some View {
        Form {
            Group {
                Section {
                    Toggle("settings.personalize", isOn: $model.settings.personalize)
                    Button("settings.clear_history", role: .destructive) { confirmClear = true }
                } header: { Text("settings.personal") } footer: { Text("settings.personalize_footer") }
                Section("settings.privacy") {
                    ForEach(LegalDoc.all) { doc in
                        NavigationLink(value: Route.settings(.legal(doc.id))) { Text(doc.title) }
                    }
                }
                Section("settings.about_app") {
                    NavigationLink(value: Route.settings(.licenses)) { Text("settings.licenses") }
                    LabeledContent("settings.version", value: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                    LabeledContent("settings.publisher", value: "Aegean Works")
                }
            }
            .listRowBackground(Color("Card"))
        }
        .settingsPage("settings.about")
        .confirmationDialog("settings.clear_history", isPresented: $confirmClear, titleVisibility: .visible) {
            Button("settings.clear_history", role: .destructive) { model.forgetReading(); model.say("settings.history_cleared") }
        } message: { Text("settings.clear_history_detail") }
    }
}

struct CategoriesView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        List {
            Group {
                Section {
                    ForEach(model.settings.topics, id: \.self) { id in
                        Text(Topic.of(id)?.label ?? id)
                    }
                    .onMove { model.settings.topics.move(fromOffsets: $0, toOffset: $1) }
                    .onDelete { model.settings.topics.remove(atOffsets: $0) }
                } header: { Text("categories.shown") } footer: { Text("categories.footer") }
                Section("categories.more") {
                    ForEach(Topic.choosable.filter { !model.settings.topics.contains($0.id) }) { t in
                        Button { model.settings.topics.append(t.id) } label: {
                            Label(t.label, systemImage: "plus.circle")
                        }
                    }
                }
            }
            .listRowBackground(Color("Card"))
        }
        .environment(\.editMode, .constant(.active))
        .settingsPage("settings.categories")
    }
}

struct LicensesView: View {
    var body: some View {
        List {
            Group {
                Section {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("SwiftSoup").font(.headline)
                        Text("MIT License · Copyright (c) 2016 Nabil Chatbi").font(.footnote)
                    }
                }
                Section {
                    Text("licenses.feeds").font(.footnote)
                }
            }
            .listRowBackground(Color("Card"))
        }
        .settingsPage("settings.licenses")
    }
}
