import SwiftUI

/// The magnifier of Ayarlar. Only the names of pages and settings are looked through, never the reader's own words or address.
@MainActor
enum SettingsIndex {
    struct Entry: Identifiable {
        let page: SettingsPage
        let title: String
        var labels: [String] = []
        var id: String { title }
    }
    struct Hit: Identifiable {
        let page: SettingsPage
        let text: String
        /// The page's name when another line of it matched.
        let place: String
        var id: String { place + text }
    }

    nonisolated static func key(_ s: String) -> String {
        s.replacingOccurrences(of: "ı", with: "i").folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "en_US"))
            .replacingOccurrences(of: "ı", with: "i").trimmingCharacters(in: .whitespaces)
    }

    nonisolated private static func t(_ k: String) -> String { NSLocalizedString(k, comment: "") }

    static func entries(signedIn: Bool) -> [Entry] {
        var all: [Entry] = []
        if Account.shared.available {
            all.append(Entry(page: .account, title: t("account.title"), labels:
                (signedIn ? ["sign_out", "delete_account"] : ["email_login", "sign_in_google", "sign_in_apple", "create_account", "forgot_password"]).map(t)))
        }
        all += [
            Entry(page: .feed, title: t("settings.categories_words"), labels: ["settings.personalize", "settings.clear_history"].map(t)),
            Entry(page: .categories, title: t("settings.categories"), labels: [t("categories.shown"), t("categories.more")] + Topic.choosable.map(\.label)),
            Entry(page: .sources, title: t("language.title"), labels: ContentLanguage.allCases.map(\.title)),
            Entry(page: .sources, title: t("settings.sources_language"),
                  labels: ["sources.add_title", "sources.sectors", "sources.hidden", "sources.general", "settings.world_international"].map(t)),
            Entry(page: .notifications, title: t("settings.notifications"), labels:
                ["breaking_alerts", "alert_sensitivity", "alerts_per_hour", "single_breaking", "alert_words", "quiet_label", "digest_title", "digest_times", "highlights_title"].map(t)),
            Entry(page: .followed, title: t("words.followed"), labels: [t("alert_words")]),
            Entry(page: .hidden, title: t("words.hidden")),
            Entry(page: .reading(nil), title: t("settings.look")),
            Entry(page: .reading(.theme), title: t("settings.theme"), labels: AppTheme.allCases.map { t("theme." + $0.rawValue) }),
            Entry(page: .reading(.text), title: t("settings.text_size")),
            Entry(page: .reading(.density), title: t("density"), labels: ["balanced", "compact", "show_images"].map(t)),
            Entry(page: .reading(.open), title: t("settings.open_in"), labels:
                ["open_reader", "open_in_app_browser", "open_browser", "ad_block", "ai.summaries", "ai.language"].map(t)),
            Entry(page: .voice, title: t("set_audio"), labels: [t("voice_title"), t("listen_speed")] + VoiceChoice.allCases.map(\.name)),
            Entry(page: .general, title: t("settings.general"), labels: [t("settings.background")]),
            Entry(page: .widget, title: t("settings.widget"), labels: [t("settings.widget_section")]),
        ]
        if Feedback.available { all.append(Entry(page: .feedback, title: t("feedback_title"))) }
        all.append(Entry(page: .about, title: t("settings.about"), labels:
            ["revisit_setup", "settings.version", "settings.publisher"].map(t)))
        all += LegalDoc.all.map { Entry(page: .legal($0.id), title: t("legal." + $0.id)) }
        all.append(Entry(page: .licenses, title: t("settings.licenses")))
        return all
    }

    /// Every word has to be in the page's name, or in the name and one of its lines together.
    static func find(_ query: String, in entries: [Entry]) -> [Hit] {
        let words = key(query).split(separator: " ").map(String.init)
        return entries.compactMap { e in
            let name = key(e.title)
            if words.allSatisfy({ name.contains($0) }) { return Hit(page: e.page, text: e.title, place: "") }
            guard let line = e.labels.first(where: { l in let both = name + " " + key(l); return words.allSatisfy { both.contains($0) } }) else { return nil }
            return Hit(page: e.page, text: line, place: e.title)
        }
    }
}

struct SettingsSearchPanel: View {
    @EnvironmentObject private var model: AppModel
    @ObservedObject private var account = Account.shared
    @State private var text = ""
    @FocusState private var focused: Bool

    var body: some View {
        let hits = SettingsIndex.find(text, in: SettingsIndex.entries(signedIn: account.person?.verified == true))
        VStack(alignment: .leading, spacing: 0) {
            PanelTitle(text: Text("search_settings")).padding(.horizontal, 20)
            HStack(spacing: 8) {
                Ico("search", 22).foregroundStyle(Color("Muted"))
                TextField(text: $text, prompt: Text("search").foregroundColor(Color("Muted"))) { Text("search") }
                    .font(.inter(16, .medium)).foregroundStyle(Color("Ink"))
                    .focused($focused).autocorrectionDisabled().submitLabel(.search)
                    .onChange(of: text) { _, t in if t.count > 80 { text = String(t.prefix(80)) } }
                    .accessibilityIdentifier("settings-search")
                if !text.isEmpty {
                    Button { text = ""; focused = true } label: { Ico("close", 20).foregroundStyle(Color("Muted")).frame(width: 32, height: 44).contentShape(Rectangle()) }
                        .buttonStyle(.plain)
                        .accessibilityLabel(Text("search.clear"))
                }
            }
            .padding(.horizontal, 12)
            .frame(minHeight: 46)
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 14))
            .padding(.horizontal, 16)
            .padding(.top, 14)
            .padding(.bottom, 6)
            if hits.isEmpty { Text("no_settings").typo(14.5, 20).foregroundStyle(Color("Muted")).padding(.horizontal, 20).padding(.vertical, 18) }
            ForEach(hits) { h in
                if h.id != hits.first?.id { GroupLine() }
                PageRow(title: Text(verbatim: h.text), value: h.place) {
                    model.sheet = nil
                    model.path.append(.settings(h.page))
                }
                .accessibilityIdentifier("settings-hit")
            }
        }
        .task {
            #if DEBUG
            // -find WORDS, for the pictures.
            let args = ProcessInfo.processInfo.arguments
            if let i = args.firstIndex(of: "-find"), i + 1 < args.count { text = args[i + 1] }
            #endif
            try? await Task.sleep(for: .milliseconds(300))
            focused = true
        }
    }
}
