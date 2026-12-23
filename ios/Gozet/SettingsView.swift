import SwiftUI
import UserNotifications

struct SettingsView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var notificationsDenied = false
    @State private var confirmClear = false

    var body: some View {
        NavigationStack {
            Form {
                Group {
                Section("settings.general") {
                    Picker("settings.theme", selection: $model.settings.theme) {
                        ForEach(AppTheme.allCases, id: \.self) { Text(LocalizedStringKey("theme." + $0.rawValue)).tag($0) }
                    }
                    Picker("settings.text_size", selection: $model.settings.textScale) {
                        Text("size.small").tag(0.88)
                        Text("size.normal").tag(1.0)
                        Text("size.large").tag(1.15)
                        Text("size.huge").tag(1.3)
                    }
                    Toggle("settings.open_in_browser", isOn: $model.settings.openInBrowser)
                }

                Section {
                    NavigationLink("settings.categories") { CategoriesView() }
                    NavigationLink("settings.countries") { CountriesView() }
                    NavigationLink { SourcesView() } label: {
                        LabeledContent("sources.title", value: model.settings.muted.isEmpty ? "" :
                            String(format: NSLocalizedString("sources.hidden_count", comment: ""), model.settings.muted.count))
                    }
                    NavigationLink { WordsView(kind: .hidden) } label: { LabeledContent("words.hidden", value: count(model.settings.mutedWords)) }
                    Toggle("settings.world_international", isOn: $model.settings.internationalWorld)
                } header: { Text("settings.personal") }

                Section {
                    Toggle("settings.breaking", isOn: $model.settings.breaking)
                    Toggle("settings.digest", isOn: $model.settings.digest)
                    Toggle("settings.highlights", isOn: $model.settings.highlights)
                    NavigationLink { WordsView(kind: .followed) } label: { LabeledContent("words.followed", value: count(model.settings.followed)) }
                    Toggle("settings.quiet_nights", isOn: $model.settings.quietNights)
                    if notificationsDenied {
                        Button("settings.notifications_open") {
                            if let u = URL(string: UIApplication.openNotificationSettingsURLString) { UIApplication.shared.open(u) }
                        }
                    }
                } header: { Text("settings.notifications") } footer: { Text("settings.notifications_footer") }

                Section {
                    Toggle("settings.offline_daily", isOn: $model.settings.offlineDaily)
                } header: { Text("settings.offline") } footer: { Text("settings.offline_footer") }

                Section("settings.widget") {
                    Picker("settings.widget_country", selection: $model.settings.widgetCountry) {
                        ForEach(Region.countries) { Text($0.label).tag($0) }
                    }
                    Picker("settings.widget_section", selection: $model.settings.widgetTopic) {
                        ForEach([Topic.top, Topic.latest] + Topic.choosable.map(\.id), id: \.self) { Text(Topic.of($0)?.label ?? $0).tag($0) }
                    }
                }

                Section("settings.privacy") {
                    ForEach(LegalDoc.all) { doc in
                        NavigationLink(doc.title) { LegalView(doc: doc) }
                    }
                    Button("settings.clear_history", role: .destructive) { confirmClear = true }
                }

                Section("settings.about") {
                    NavigationLink("settings.licenses") { LicensesView() }
                    LabeledContent("settings.version", value: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                    LabeledContent("settings.publisher", value: "Aegean Works")
                }
                }
                .listRowBackground(Color("Card"))
            }
            .paperList()
            .navigationTitle(Text("settings.title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("common.done") { dismiss() } } }
            .confirmationDialog("settings.clear_history", isPresented: $confirmClear, titleVisibility: .visible) {
                Button("settings.clear_history", role: .destructive) { Store.clearHistory() }
            } message: { Text("settings.clear_history_detail") }
            .task {
                let s = await UNUserNotificationCenter.current().notificationSettings()
                notificationsDenied = s.authorizationStatus == .denied
            }
            .onChange(of: [model.settings.breaking, model.settings.digest, model.settings.highlights]) { _, on in
                if on.contains(true) { Task { await Alerts.requestPermission() } }
                if !model.settings.digest { Alerts.cancelDigest() }
                Alerts.schedule()
            }
        }
        .tint(Color("AccentColor"))
    }
}

private func count(_ list: [String]) -> String { list.isEmpty ? "" : String(list.count) }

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
        .paperList()
        .environment(\.editMode, .constant(.active))
        .navigationTitle(Text("settings.categories"))
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct CountriesView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        List {
            Group {
            Section {
                Picker("countries.home", selection: Binding(get: { model.settings.home }, set: { r in
                    model.settings.home = r
                    model.settings.countries.removeAll { $0 == r }
                    model.settings.countries.insert(r, at: 0)
                })) {
                    ForEach(Region.countries) { Text($0.label).tag($0) }
                }
            }
            Section {
                ForEach(Region.countries) { r in
                    let on = model.settings.countries.contains(r)
                    Button {
                        if on { if r != model.settings.home { model.settings.countries.removeAll { $0 == r } } }
                        else { model.settings.countries.append(r) }
                    } label: {
                        HStack {
                            Text(r.label).foregroundStyle(Color("Ink"))
                            Spacer()
                            if on { Image(systemName: "checkmark").foregroundStyle(Color("AccentColor")) }
                        }
                    }
                    .disabled(r == model.settings.home)
                }
            } header: { Text("countries.tabs") }
            }
            .listRowBackground(Color("Card"))
        }
        .paperList()
        .navigationTitle(Text("settings.countries"))
        .navigationBarTitleDisplayMode(.inline)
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
        .paperList()
        .navigationTitle(Text("settings.licenses"))
        .navigationBarTitleDisplayMode(.inline)
    }
}

private struct BlackPageKey: EnvironmentKey { static let defaultValue = false }

extension EnvironmentValues {
    /// The "Black" theme: the dark theme on a pure black page.
    var blackPage: Bool {
        get { self[BlackPageKey.self] }
        set { self[BlackPageKey.self] = newValue }
    }
}

struct PageBackground: View {
    @Environment(\.blackPage) private var black
    var body: some View { black ? Color.black : Color("Paper") }
}

extension View {
    /// Gözet's page and panel colours in place of the system's greys.
    func paperList() -> some View {
        scrollContentBackground(.hidden).background(PageBackground().ignoresSafeArea())
    }
}

/// The main button: ink on the page colour, as on Android.
struct InkButton: ButtonStyle {
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.body.weight(.semibold))
            .foregroundStyle(Color("Paper"))
            .padding(.horizontal, 24)
            .frame(minHeight: 50)
            .background(Color("Ink").opacity(enabled ? (configuration.isPressed ? 0.8 : 1) : 0.3), in: Capsule())
    }
}
