import SwiftUI

/// Kaynaklar ve dil: the news language first, then which outlets the news comes from and outlets the reader adds.
struct SourcesView: View {
    @EnvironmentObject private var model: AppModel
    @State private var query = ""
    @FocusState private var looking: Bool

    private var sectors: [Topic] { OutletLists.sectors(model.settings) }

    private func names(_ list: [Publisher]) -> [String] { OutletLists.names(list) }

    private var matches: [String] {
        let q = Gundem.outletQuery(query)
        let l = model.settings.language
        let all = Feeds.own() + Feeds.general(l) + Feeds.outlets(.kktc) + sectors.flatMap { Feeds.specialists($0.id, l) }
        return Set(names(all) + model.settings.muted).filter { Gundem.outletQuery($0).contains(q) }.sorted { Gundem.outletQuery($0) < Gundem.outletQuery($1) }
    }

    private var own: [String] { model.settings.customOutlets.map(\.name) }
    private var kktc: [String] { model.settings.topics.contains(Topic.kktc) ? names(Feeds.outlets(.kktc)) : [] }

    /// Hidden ones that stand in none of the groups, such as those of a news language no longer chosen.
    private var other: [String] {
        let grouped = Set(own + OutletLists.general(model.settings) + kktc + sectors.flatMap { OutletLists.outlets($0, model.settings) })
        return model.settings.muted.filter { !grouped.contains($0) }
    }

    private func remove(_ name: String) { withAnimation { model.settings.customOutlets.removeAll { $0.name == name } } }

    var body: some View {
        GroupsPage(title: "settings.sources_language") {
            // Out of the way while an outlet is looked for.
            if !looking && query.isEmpty {
                RowGroup("language.title", note: "language.note") {
                    ForEach(ContentLanguage.allCases) { l in
                        if l != .tr { GroupLine() }
                        ChoiceRow(title: LocalizedStringKey("language." + l.rawValue.lowercased()), on: model.settings.language == l) { model.settings.language = l }
                            .accessibilityIdentifier("language-" + l.rawValue)
                    }
                }
                GroupTitle("sources.title").padding(.horizontal, 16).padding(.top, 20).padding(.bottom, -5)
            }
            SearchBox(prompt: Text("sources.search"), text: $query, focus: $looking, id: "sources-search", submit: { looking = false })
                .padding(.horizontal, 16)
                .padding(.top, 14)

            if !Gundem.outletQuery(query).isEmpty {
                if matches.isEmpty {
                    Text("sources.none").typo(14.5, 20).foregroundStyle(Color("Muted")).padding(18)
                } else {
                    RowGroup { OutletToggles(names: matches) }
                }
            } else {
                AddOutletPart()
                RowGroup(note: "sources.footer") {
                    if !own.isEmpty {
                        OutletGroup(title: Topic.name(Topic.mine), names: own, remove: remove)
                        GroupLine()
                    }
                    OutletGroup(title: NSLocalizedString("sources.general", comment: ""), names: OutletLists.general(model.settings))
                    if !kktc.isEmpty {
                        GroupLine()
                        OutletGroup(title: Topic.name(Topic.kktc), names: kktc)
                    }
                }
                RowGroup("sources.sectors") {
                    ForEach(sectors) { t in
                        if t.id != sectors.first?.id { GroupLine() }
                        OutletGroup(title: t.label, names: OutletLists.outlets(t, model.settings))
                    }
                    // English has them in its own list.
                    if model.settings.language != .en {
                        GroupLine()
                        SwitchRow(Text("settings.world_international"), on: $model.settings.internationalWorld)
                    }
                }
                if !other.isEmpty { RowGroup { OutletGroup(title: NSLocalizedString("sources.other", comment: ""), names: other) } }
            }
        }
    }
}

/// The outlets by category, for Kaynaklar and the first steps.
enum OutletLists {
    static func general(_ s: AppSettings) -> [String] { names(Feeds.general(s.language)) }

    /// The reader's own categories first.
    static func sectors(_ s: AppSettings) -> [Topic] {
        let list = Topic.choosable.filter { !Feeds.specialists($0.id, s.language).isEmpty }
        return list.filter { s.topics.contains($0.id) } + list.filter { !s.topics.contains($0.id) }
    }

    static func outlets(_ t: Topic, _ s: AppSettings) -> [String] {
        names(Feeds.specialists(t.id, s.language) + (t.id == Topic.world && s.internationalWorld && s.language != .en ? Feeds.outlets(.world) : []))
    }

    static func names(_ list: [Publisher]) -> [String] {
        Set(list.map(\.name)).sorted { Gundem.outletQuery($0) < Gundem.outletQuery($1) }
    }
}

private struct OutletToggles: View {
    @EnvironmentObject private var model: AppModel
    let names: [String]
    /// The reader's own outlets have a cross too, which takes one off the list.
    var remove: ((String) -> Void)?

    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(names, id: \.self) { name in
                if name != names.first { GroupLine() }
                SwitchRow(Text(verbatim: name), on: Binding(get: { !model.settings.isMuted(name) }, set: { model.settings.setMuted(name, !$0) }), room: remove == nil ? 0 : 40)
                    .overlay(alignment: .trailing) {
                        if let remove {
                            Button { remove(name) } label: { Ico("close", 20).foregroundStyle(Color("Muted")).frame(width: 44, height: 44).contentShape(Rectangle()) }
                                .buttonStyle(.plain)
                                .padding(.trailing, 16 + 52 + 4)
                                .accessibilityLabel(Text("common.remove"))
                                .accessibilityHint(Text(verbatim: name))
                                .accessibilityIdentifier("remove-outlet")
                        }
                    }
            }
        }
    }
}

/// A category's outlets, which open under its row.
struct OutletGroup: View {
    @EnvironmentObject private var model: AppModel
    let title: String
    let names: [String]
    var remove: ((String) -> Void)?
    @State var open = false

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                Button { withAnimation(.easeOut(duration: 0.2)) { open.toggle() } } label: {
                    HStack(spacing: 10) {
                        Text(verbatim: title).typo(16, 22, .medium).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                        Chevron(turned: open ? -90 : 90)
                        Spacer(minLength: 0)
                    }
                    .groupRow()
                }
                .buttonStyle(.plain)
                .accessibilityValue(Text(LocalizedStringKey(open ? "common.expanded" : "common.collapsed")))
                AllButton(all: !names.contains(where: model.settings.isMuted)) { model.settings.setMuted(names, !$0) }
                    .accessibilityHint(Text(verbatim: title))
                    .padding(.trailing, 16)
            }
            if open {
                GroupLine()
                OutletToggles(names: names, remove: remove).padding(.leading, 16)
            }
        }
    }
}

private extension Feeds {
    /// The site is there, whatever it says: one that turns the app away isn't a mistyped address.
    static func answers(_ input: String) async -> Bool {
        guard let host = typedHost(input), !offline else { return false }
        for h in [host, "www." + host] {
            if let u = URL(string: "https://" + h), let (_, r) = try? await session.data(from: u), r is HTTPURLResponse { return true }
        }
        return false
    }
}

/// Under the search field: a row that opens the field for a website.
private struct AddOutletPart: View {
    @EnvironmentObject private var model: AppModel
    @State private var open = false
    @State private var site = ""
    @State private var busy = false
    @State private var note: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            Button { withAnimation(.easeOut(duration: 0.2)) { open.toggle() } } label: {
                HStack(spacing: 12) {
                    Ico("add", 22)
                    Text("sources.add_title").typo(16, 22, .semibold)
                    Spacer(minLength: 0)
                }
                .foregroundStyle(Color("AccentColor"))
                .groupRow()
            }
            .buttonStyle(.plain)
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 16))
            .accessibilityValue(Text(LocalizedStringKey(open ? "common.expanded" : "common.collapsed")))
            .accessibilityIdentifier("add-outlet")
            if open {
                AddField(prompt: "sources.site", button: "common.add", text: $site, ready: Feeds.typedHost(site) != nil, busy: busy, address: true, starts: true, add: add)
            }
            if let note { Text(verbatim: note).typo(13, 18).foregroundStyle(Color("Muted")).padding(.horizontal, 2) }
        }
        .padding(.horizontal, 16)
        .padding(.top, 14)
    }

    private func add() {
        guard !busy, Feeds.typedHost(site) != nil else { return }
        // The feed is looked for in the site's own country; the outlet's stories go with the rest.
        let (input, r) = (site, Feeds.suggestedRegion(site) ?? .turkiye)
        busy = true
        note = nil
        Task {
            let p = await Feeds.discover(input)
            let quiet = if let p { await Feeds.quiet(p) } else { false }
            if p != nil { busy = false }
            guard let p else {
                note = NSLocalizedString(await Feeds.answers(input) ? "sources.refused" : "sources.not_found", comment: "")
                busy = false
                return
            }
            let o = CustomOutlet(region: r, name: p.name, url: p.url)
            model.settings.customOutlets = model.settings.customOutlets.filter { $0.id != o.id } + [o]
            note = String(format: NSLocalizedString(quiet ? "sources.added_quiet" : "sources.added", comment: ""), p.name)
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
