import SwiftUI

/// Android's "Kaynaklar": which outlets the news comes from, and outlets the reader adds.
struct SourcesView: View {
    @EnvironmentObject private var model: AppModel
    @State private var query = ""

    private var sectors: [Topic] { OutletLists.sectors(model.settings) }

    private func names(_ list: [Publisher]) -> [String] { OutletLists.names(list) }

    private var matches: [String] {
        let q = Gundem.outletQuery(query)
        let all = Feeds.outlets(.turkiye) + Feeds.outlets(.kktc) + sectors.flatMap { TRADE_FEEDS[$0.id] ?? [] }
        return names(all).filter { Gundem.outletQuery($0).contains(q) }
    }

    var body: some View {
        GroupsPage(title: "sources.title") {
            HStack(spacing: 9) {
                Ico("search", 22).foregroundStyle(Color("Muted"))
                TextField(text: $query, prompt: Text("sources.search").foregroundColor(Color("Muted"))) { Text("sources.search") }
                    .font(.inter(16)).foregroundStyle(Color("Ink")).autocorrectionDisabled().submitLabel(.search)
                if !query.isEmpty {
                    Button { query = "" } label: { Ico("close", 20).foregroundStyle(Color("Muted")).frame(width: 32, height: 42).contentShape(Rectangle()) }
                        .buttonStyle(.plain)
                        .accessibilityLabel(Text("search.clear"))
                }
            }
            .padding(.horizontal, 12)
            .frame(minHeight: 42)
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 14))
            .padding(.horizontal, 16)
            .padding(.top, 14)

            if !Gundem.outletQuery(query).isEmpty {
                if matches.isEmpty {
                    Text("sources.none").typo(14.5, 20).foregroundStyle(Color("Muted")).padding(18)
                } else {
                    RowGroup { OutletToggles(names: matches) }
                }
            } else {
                if !model.settings.muted.isEmpty {
                    VStack(alignment: .leading, spacing: 9) {
                        GroupTitle("sources.hidden")
                        Chips(names: model.settings.muted, mark: "add", hint: "sources.show_again") { name in
                            withAnimation { model.settings.setMuted(name, false) }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 16)
                }
                RowGroup(note: "sources.footer") {
                    OutletGroup(title: NSLocalizedString("sources.general", comment: ""), names: OutletLists.general)
                    if model.settings.topics.contains(Topic.kktc), let t = Topic.of(Topic.kktc) {
                        GroupLine()
                        OutletGroup(title: t.label, names: names(Feeds.outlets(.kktc)))
                    }
                }
                RowGroup("sources.sectors") {
                    ForEach(sectors) { t in
                        if t.id != sectors.first?.id { GroupLine() }
                        OutletGroup(title: t.label, names: OutletLists.outlets(t, model.settings))
                    }
                    GroupLine()
                    SwitchRow(Text("settings.world_international"), on: $model.settings.internationalWorld)
                }
                AddOutletPart()
                if !model.settings.customOutlets.isEmpty {
                    VStack(alignment: .leading, spacing: 9) {
                        GroupTitle("sources.yours")
                        Chips(names: model.settings.customOutlets.map(\.name), mark: "close", hint: "common.remove") { name in
                            withAnimation { model.settings.customOutlets.removeAll { $0.name == name } }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 16)
                }
            }
        }
    }
}

/// The outlets by category, for Kaynaklar and the first steps.
enum OutletLists {
    static var general: [String] { names(Feeds.outlets(.turkiye)) }

    /// The reader's own categories first.
    static func sectors(_ s: AppSettings) -> [Topic] {
        let list = Topic.presets.filter { TRADE_FEEDS[$0.id] != nil }
        return list.filter { s.topics.contains($0.id) } + list.filter { !s.topics.contains($0.id) }
    }

    static func outlets(_ t: Topic, _ s: AppSettings) -> [String] {
        names((TRADE_FEEDS[t.id] ?? []) + (t.id == Topic.world && s.internationalWorld ? Feeds.outlets(.world) : []))
    }

    static func names(_ list: [Publisher]) -> [String] {
        Set(list.map(\.name)).sorted { Gundem.outletQuery($0) < Gundem.outletQuery($1) }
    }
}

private struct OutletToggles: View {
    @EnvironmentObject private var model: AppModel
    let names: [String]

    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(names, id: \.self) { name in
                if name != names.first { GroupLine() }
                SwitchRow(Text(verbatim: name), on: Binding(get: { !model.settings.isMuted(name) }, set: { model.settings.setMuted(name, !$0) }))
            }
        }
    }
}

/// A category's outlets, which open under its row.
struct OutletGroup: View {
    @EnvironmentObject private var model: AppModel
    let title: String
    let names: [String]
    @State var open = false

    var body: some View {
        VStack(spacing: 0) {
            Button { withAnimation(.easeOut(duration: 0.2)) { open.toggle() } } label: {
                HStack(spacing: 10) {
                    Text(verbatim: title).typo(16, 22, .medium).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                    Spacer(minLength: 0)
                    Text(verbatim: String(format: NSLocalizedString("sources.active", comment: ""), names.filter { !model.settings.isMuted($0) }.count, names.count))
                        .typo(14.5, 20).foregroundStyle(Color("Muted"))
                    Chevron(turned: open ? -90 : 90)
                }
                .groupRow()
            }
            .buttonStyle(.plain)
            .accessibilityValue(Text(LocalizedStringKey(open ? "common.expanded" : "common.collapsed")))
            if open {
                GroupLine()
                OutletToggles(names: names).padding(.leading, 16)
            }
        }
    }
}

private struct AddOutletPart: View {
    @EnvironmentObject private var model: AppModel
    @State private var site = ""
    @State private var busy = false
    @State private var note: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            GroupTitle("sources.add_title")
            AddField(prompt: "sources.site", button: "common.add", text: $site, ready: Feeds.typedHost(site) != nil, busy: busy, address: true, add: add)
            if let note { Text(verbatim: note).typo(13, 18).foregroundStyle(Color("Muted")).padding(.horizontal, 2) }
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
    }

    private func add() {
        guard !busy, Feeds.typedHost(site) != nil else { return }
        // The feed is looked for in the site's own country; the outlet's stories go with the rest.
        let (input, r) = (site, Feeds.suggestedRegion(site) ?? .turkiye)
        busy = true
        note = nil
        Task {
            let p = await Feeds.discover(input, r)
            busy = false
            guard let p else { note = NSLocalizedString("sources.not_found", comment: ""); return }
            let o = CustomOutlet(region: r, name: p.name, url: p.url)
            model.settings.customOutlets = model.settings.customOutlets.filter { $0.id != o.id } + [o]
            note = String(format: NSLocalizedString("sources.added", comment: ""), p.name)
            site = ""
        }
    }
}

/// Followed or hidden words as chips, with a field to add more.
struct WordsView: View {
    enum Kind { case followed, hidden }
    @EnvironmentObject private var model: AppModel
    let kind: Kind
    @State private var word = ""

    private var words: Binding<[String]> { kind == .followed ? $model.settings.followed : $model.settings.mutedWords }

    var body: some View {
        GroupsPage(title: kind == .followed ? "words.followed" : "words.hidden") {
            VStack(alignment: .leading, spacing: 12) {
                if !words.wrappedValue.isEmpty {
                    Chips(names: words.wrappedValue, mark: "close", hint: "common.remove") { w in
                        withAnimation { words.wrappedValue.removeAll { $0 == w } }
                    }
                }
                AddField(prompt: "words.add", button: "common.add", text: $word, ready: AppSettings.cleanWord(word).count >= 2, add: add)
                Text(kind == .followed ? LocalizedStringKey("words.followed_footer") : LocalizedStringKey("words.hidden_footer"))
                    .typo(13, 18).foregroundStyle(Color("Muted")).padding(.horizontal, 2)
            }
            .padding(.horizontal, 16)
            .padding(.top, 16)
        }
    }

    private func add() {
        guard AppSettings.cleanWord(word).count >= 2 else { return }
        words.wrappedValue = AppSettings.adding(word, to: words.wrappedValue)
        word = ""
    }
}
