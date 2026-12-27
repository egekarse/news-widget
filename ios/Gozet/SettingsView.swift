import SwiftUI
import UserNotifications

struct SettingsView: View {
    @EnvironmentObject private var model: AppModel

    private var s: AppSettings { model.settings }

    var body: some View {
        VStack(spacing: 0) {
            TitleBar(title: "settings.title")
                .overlay(alignment: .trailing) {
                    Button { model.sheet = .settingsSearch } label: { Ico("search").foregroundStyle(Color("Ink")).frame(width: 44, height: 44).contentShape(Rectangle()) }
                        .buttonStyle(.plain)
                        .padding(.trailing, 5)
                        .accessibilityLabel(Text("search_settings"))
                        .accessibilityIdentifier("search-settings")
                }
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        AccountRow().id("top")
                        RowGroup("settings.feed") {
                            SettingsRow(.feed, "settings.categories_words", "feed")
                            SettingsRow(.sources, "settings.sources_language", "globe")
                            // The only value here (Ege, Dec 27): whether anything may knock.
                            SettingsRow(.notifications, "settings.notifications", "bell",
                                        value: NSLocalizedString(s.breaking || s.digest || s.highlights ? "common.on" : "common.off", comment: ""), last: true)
                        }
                        RowGroup("settings.app") {
                            SettingsRow(.reading(nil), "settings.look", "layout")
                            SettingsRow(.voice, "set_audio", "listen")
                            SettingsRow(.general, "settings.general", "settings", last: true)
                        }
                        RowGroup("settings.other") {
                            SettingsRow(.about, "settings.about", "info", last: !Feedback.available)
                            if Feedback.available { SettingsRow(.feedback, "feedback_title", "feedback", last: true) }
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

private struct SettingsRow: View {
    @EnvironmentObject private var model: AppModel
    let page: SettingsPage
    let title: LocalizedStringKey
    let icon: String
    var value = ""
    var last = false

    init(_ page: SettingsPage, _ title: LocalizedStringKey, _ icon: String, value: String = "", last: Bool = false) {
        self.page = page
        self.title = title
        self.icon = icon
        self.value = value
        self.last = last
    }

    var body: some View {
        Button { model.path.append(.settings(page)) } label: {
            HStack(spacing: 14) {
                Ico(icon).foregroundStyle(Color("Muted")).frame(width: 24)
                Text(title).typo(16, 22, .medium).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                Spacer(minLength: 8)
                if !value.isEmpty { Text(verbatim: value).typo(14.5, 20).foregroundStyle(Color("Muted")).lineLimit(1) }
                Chevron()
            }
            .groupRow()
        }
        .buttonStyle(.plain)
        .overlay(alignment: .bottom) { if !last { GroupLine(leading: 54) } }
    }
}

// MARK: Pages

/// Kategoriler ve kelimeler: the lists open their own pages, as they can be long.
struct FeedSettingsPage: View {
    @EnvironmentObject private var model: AppModel
    @State private var confirmClear = false

    private func count(_ n: Int) -> String { n == 0 ? "" : String(n) }

    var body: some View {
        GroupsPage(title: "settings.categories_words") {
            RowGroup {
                PageRow(title: Text("settings.categories"), value: count(model.settings.topics.count)) { model.path.append(.settings(.categories)) }
                GroupLine()
                PageRow(title: Text("words.followed"), value: count(model.settings.followed.count)) { model.path.append(.settings(.followed)) }
                GroupLine()
                PageRow(title: Text("words.hidden"), value: count(model.settings.mutedWords.count)) { model.path.append(.settings(.hidden)) }
            }
            RowGroup("settings.personal", note: "settings.personalize_footer") {
                SwitchRow(Text("settings.personalize"), on: $model.settings.personalize)
                GroupLine()
                PageRow(title: Text("settings.clear_history"), tone: Color("AccentColor"), opens: false) { confirmClear = true }
            }
        }
        .confirmationDialog("settings.clear_history", isPresented: $confirmClear, titleVisibility: .visible) {
            Button("settings.clear_history", role: .destructive) { model.forgetReading(); model.say("settings.history_cleared") }
        } message: { Text("settings.clear_history_detail") }
    }
}

enum ReadingPart: Hashable { case theme, text, density, open }

/// Görünüm ve okuma: the theme, the text's size, the lists' look and where a story opens, on one page.
struct ReadingPage: View {
    @EnvironmentObject private var model: AppModel
    @ScaledMetric(relativeTo: .body) private var size = 17.0
    var part: ReadingPart?

    var body: some View {
        GroupsPage(title: "settings.look", start: part) {
            RowGroup("settings.theme") {
                ForEach(AppTheme.allCases, id: \.self) { t in
                    if t != AppTheme.allCases.first { GroupLine() }
                    ChoiceRow(title: LocalizedStringKey("theme." + t.rawValue), on: model.settings.theme == t) { model.settings.theme = t }
                }
            }
            .id(ReadingPart.theme)
            RowGroup("settings.text_size", note: "size.footer") {
                TextSizeSlider(named: false).padding(.horizontal, 16).padding(.vertical, 6)
                GroupLine()
                Text("size.sample")
                    .modifier(StoryText(size: size * model.settings.textScale, serif: model.settings.readerSerif))
                    .foregroundStyle(Color("Ink"))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16)
            }
            .id(ReadingPart.text)
            RowGroup("density") { DensityRows(named: false) }.id(ReadingPart.density)
            RowGroup("settings.open_in") { OpenModeRows() }.id(ReadingPart.open)
            if model.settings.openMode == .inApp {
                RowGroup(note: "ad_block.footer") { SwitchRow(Text("ad_block"), on: $model.settings.adBlock) }
            }
            RowGroup(note: "ai.footer") {
                SwitchRow(Text("ai.summaries"), on: $model.settings.aiSummary)
                if model.settings.aiSummary {
                    GroupLine()
                    HStack(spacing: 12) {
                        Text("ai.language").typo(16, 22, .medium).foregroundStyle(Color("Ink"))
                        Spacer(minLength: 0)
                        SummaryLanguageMenu(language: $model.settings.summaryLanguage)
                    }
                    .groupRow()
                }
            }
        }
    }
}

struct GeneralPage: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.scenePhase) private var phase
    @State private var background = UIApplication.shared.backgroundRefreshStatus == .available

    var body: some View {
        GroupsPage(title: "settings.general") {
            RowGroup {
                PageRow(title: Text("settings.widget"), value: Topic.name(model.settings.widgetSection)) { model.path.append(.settings(.widget)) }
            }
            RowGroup(note: "settings.background_footer") {
                PageRow(title: Text("settings.background"), value: NSLocalizedString(background ? "common.on" : "common.off", comment: "")) {
                    if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                }
            }
        }
        // Back from the phone's settings.
        .onChange(of: phase) { _, _ in background = UIApplication.shared.backgroundRefreshStatus == .available }
    }
}

struct WidgetPage: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        GroupsPage(title: "settings.widget") {
            RowGroup("settings.widget_section") {
                ForEach([Topic.top, Topic.latest] + (model.settings.customOutlets.isEmpty ? [] : [Topic.mine]) + Topic.choosable.map(\.id), id: \.self) { id in
                    if id != Topic.top { GroupLine() }
                    ChoiceRow(title: LocalizedStringKey(Topic.of(id)?.label ?? id), on: model.settings.widgetSection == id) { model.settings.widgetTopic = id }
                }
            }
        }
    }
}

struct NotificationSettings: View {
    @EnvironmentObject private var model: AppModel
    @State private var denied = false

    var body: some View {
        GroupsPage(title: "settings.notifications") {
            if denied {
                RowGroup {
                    PageRow(title: Text("notifications_disabled"), value: NSLocalizedString("settings.title", comment: "")) {
                        if let u = URL(string: UIApplication.openNotificationSettingsURLString) { UIApplication.shared.open(u) }
                    }
                }
            }
            RowGroup(note: s.breaking ? "breaking.categories_note" : nil) {
                SwitchRow(Text("breaking_alerts"), icon: "bell", on: $model.settings.breaking.animation(.easeOut(duration: 0.2)))
                if s.breaking {
                    GroupLine()
                    PageRow(title: Text("alert_sensitivity"), value: String(format: NSLocalizedString("frequency_summary", comment: ""),
                                                                            NSLocalizedString(s.sensitivity.label, comment: ""), s.alertsPerHour)) { model.sheet = .alertFrequency }
                    GroupLine()
                    PageRow(title: Text("alert_words"), value: summary(s.followed)) { model.path.append(.settings(.followed)) }
                    GroupLine()
                    SwitchRow(Text("quiet_label"), detail: "quiet_hours", on: $model.settings.quietNights)
                }
            }
            RowGroup {
                SwitchRow(Text("digest_title"), detail: "daily_description", icon: "feed", on: $model.settings.digest.animation(.easeOut(duration: 0.2)))
                if s.digest {
                    GroupLine()
                    PageRow(title: Text("digest_times"), value: s.digestTimes.map(\.clock).joined(separator: " · ")) { model.sheet = .digestTimes }
                }
            }
            RowGroup(note: "settings.notifications_footer") { SwitchRow(Text("highlights_title"), detail: "highlights.detail", icon: "feed", on: $model.settings.highlights) }
        }
        .task {
            let s = await UNUserNotificationCenter.current().notificationSettings()
            denied = s.authorizationStatus == .denied
        }
        .onChange(of: [model.settings.breaking, model.settings.digest, model.settings.highlights]) { _, on in
            if on.contains(true) { Task { await Alerts.requestPermission() } }
            Alerts.schedule()
        }
        .onChange(of: [s.digest ? 1 : 0] + s.digestTimes) { _, _ in
            Task {
                await Alerts.cancelDigest()
                // A time soon enough gets the headlines the app already has.
                if model.settings.digest, model.settings.language == .tr, case .stories(let all)? = model.feeds[Topic.top] { await Alerts.prepareDigest(all, model.settings) }
            }
        }
    }

    private var s: AppSettings { model.settings }

    private func summary(_ words: [String]) -> String {
        switch words.count {
        case 0: NSLocalizedString("common.add", comment: "")
        case 1: words[0]
        default: String(format: NSLocalizedString("selection_summary", comment: ""), words[0], words.count - 1)
        }
    }
}

/// A row that opens a page, or does something of its own.
struct PageRow: View {
    let title: Text
    var value = ""
    var tone = Color("Ink")
    var opens = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                title.typo(16, 22, .medium).foregroundStyle(tone).multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                if !value.isEmpty { Text(verbatim: value).typo(14.5, 20).foregroundStyle(Color("Muted")).lineLimit(1) }
                if opens { Chevron() }
            }
            .groupRow()
        }
        .buttonStyle(.plain)
    }
}

struct AboutPage: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        GroupsPage(title: "settings.about") {
            RowGroup("settings.privacy") {
                ForEach(LegalDoc.all) { doc in
                    if doc != LegalDoc.all.first { GroupLine() }
                    PageRow(title: Text(doc.title)) { model.path.append(.settings(.legal(doc.id))) }
                }
            }
            RowGroup("settings.about_app") {
                PageRow(title: Text("revisit_setup")) { model.revisitSetup() }
                GroupLine()
                PageRow(title: Text("settings.licenses")) { model.path.append(.settings(.licenses)) }
                GroupLine()
                fact("settings.version", Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                GroupLine()
                fact("settings.publisher", "Aegean Works")
            }
        }
    }

    private func fact(_ name: LocalizedStringKey, _ value: String) -> some View {
        HStack(spacing: 12) {
            Text(name).typo(16, 22, .medium).foregroundStyle(Color("Ink"))
            Spacer(minLength: 0)
            Text(verbatim: value).typo(14.5, 20).foregroundStyle(Color("Muted"))
        }
        .groupRow()
        .accessibilityElement(children: .combine)
    }
}

/// The order is changed by dragging, so this one keeps the system's own list.
struct CategoriesView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        Page(Text("settings.categories")) {
            List {
                Group {
                    Section {
                        ForEach(model.settings.topics, id: \.self) { id in
                            Text(Topic.of(id)?.label ?? id).typo(16, 22, .medium).foregroundStyle(Color("Ink"))
                        }
                        .onMove { model.settings.topics.move(fromOffsets: $0, toOffset: $1) }
                        .onDelete { model.settings.topics.remove(atOffsets: $0) }
                    } header: { GroupTitle("categories.shown").listRowInsets(EdgeInsets(top: 14, leading: 0, bottom: 7, trailing: 0)) } footer: { Text("categories.footer").typo(13, 18).foregroundStyle(Color("Muted")) }
                    Section {
                        Chips(names: more.map(\.label), mark: "add", hint: "common.add") { name in
                            if let t = more.first(where: { $0.label == name }) { withAnimation { model.settings.topics.append(t.id) } }
                        }
                        .listRowBackground(Color.clear)
                        .listRowInsets(EdgeInsets())
                    } header: { if !more.isEmpty { GroupTitle("categories.more").listRowInsets(EdgeInsets(top: 14, leading: 0, bottom: 7, trailing: 0)) } }
                }
                .listRowBackground(Color("Card"))
                .listRowSeparatorTint(Color("Line"))
                .textCase(nil)
            }
            .environment(\.editMode, .constant(.active))
            .contentMargins(.horizontal, 16, for: .scrollContent)
            .paperList()
        }
    }

    private var more: [Topic] { Topic.choosable.filter { !model.settings.topics.contains($0.id) } }
}

struct LicensesView: View {
    /// Inter's licence asks to travel with the font.
    private var inter: String {
        Bundle.main.url(forResource: "inter-ofl", withExtension: "txt").flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? ""
    }

    var body: some View {
        GroupsPage(title: "settings.licenses") {
            RowGroup {
                Text("licenses.feeds").typo(13, 18).foregroundStyle(Color("Muted")).padding(16).frame(maxWidth: .infinity, alignment: .leading)
            }
            RowGroup { licence("SwiftSoup", "MIT License · Copyright (c) 2016 Nabil Chatbi") }
            RowGroup { licence("Inter", inter) }
            RowGroup { licence("ONNX Runtime", text("onnx.txt")) }
            RowGroup { licence("EMA Lightning (Ekin)", text("ema.txt")) }
            RowGroup { licence("yazgı-tts-1 (Duru)", ["yazgi/NOTICE", "yazgi/MODIFIED", "yazgi/ATTRIBUTION.md"].map(text).joined(separator: "\n\n")) }
            RowGroup { licence("Firebase, GoogleSignIn", "Apache License 2.0 · Copyright Google LLC") }
            RowGroup { licence("Apache License 2.0", text("yazgi/LICENSE")) }
        }
    }

    /// The same files the Android app carries.
    private func text(_ name: String) -> String {
        (try? String(contentsOf: Bundle.main.bundleURL.appending(path: "licenses/" + name), encoding: .utf8)) ?? ""
    }

    private func licence(_ name: String, _ text: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(verbatim: name).typo(16, 22, .semibold).foregroundStyle(Color("Ink"))
            Text(verbatim: text).typo(13, 18).foregroundStyle(Color("Muted")).textSelection(.enabled)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
