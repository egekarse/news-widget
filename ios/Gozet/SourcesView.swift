import SwiftUI

/// The sheets of Kaynaklar ve dil.
enum SourcesSheet: Hashable, Identifiable {
    case language, mine, sectors
    /// Türkiye's outlets, or the English ones.
    case general(ContentLanguage)
    var id: Self { self }
}

/// Kaynaklar ve dil: a short page whose rows each open a sheet of their own (davranis.md, 24).
struct SourcesView: View {
    @EnvironmentObject private var model: AppModel
    @State private var sheet: SourcesSheet?

    var body: some View {
        GroupsPage(title: "settings.sources_language") {
            RowGroup {
                Button { sheet = .language } label: {
                    HStack(spacing: 12) {
                        Text("language.title").typo(16, 22, .medium).foregroundStyle(Color("Ink"))
                        Spacer(minLength: 0)
                        Text(verbatim: model.settings.language.title).typo(14.5, 20, .medium).foregroundStyle(Color("AccentColor")).multilineTextAlignment(.trailing)
                        Chevron()
                    }
                    .groupRow()
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("news-language")
            }
            RowGroup("sources.title") {
                row("mine", Topic.name(Topic.mine), .mine)
                ForEach(model.settings.language.parts, id: \.self) { l in
                    GroupLine()
                    row("general-" + l.rawValue, OutletLists.country(l), .general(l))
                }
                GroupLine()
                row("sectors", NSLocalizedString("sources.sectors", comment: ""), .sectors)
                // English has them in its own list.
                if model.settings.language != .en {
                    GroupLine()
                    SwitchRow(Text("settings.world_international"), on: $model.settings.internationalWorld)
                }
            }
        }
        .sheet(item: $sheet) { s in
            Group {
                switch s {
                case .language: LanguageSheet()
                case .mine: MyOutletsSheet()
                case .general(let l): OutletListSheet(language: l)
                case .sectors: SectorsSheet()
                }
            }
            .environmentObject(model)
            .tint(Color("AccentColor"))
            .presentationDragIndicator(.visible)
            .presentationBackground(PageFill())
        }
        #if DEBUG
        .task {
            // -opensheet NAME, for the pictures.
            let args = ProcessInfo.processInfo.arguments
            guard let i = args.firstIndex(of: "-opensheet"), i + 1 < args.count, (try? await Task.sleep(for: .seconds(1))) != nil else { return }
            sheet = switch args[i + 1] { case "language": .language; case "mine": .mine; case "sectors": .sectors; default: .general(.tr) }
        }
        #endif
    }

    private func row(_ id: String, _ title: String, _ opens: SourcesSheet) -> some View {
        PageRow(title: Text(verbatim: title)) { sheet = opens }.accessibilityIdentifier("sources-" + id)
    }
}

/// The outlets by category, for Kaynaklar and the first steps.
enum OutletLists {
    /// The general outlets of one news language, without those the reader added.
    static func general(_ l: ContentLanguage) -> [Publisher] { unique(l == .en ? Feeds.english(Topic.top) : PUBLISHERS[.turkiye] ?? []) }

    static func country(_ l: ContentLanguage) -> String { l == .en ? Topic.name(Topic.world) : NSLocalizedString("sources.turkiye", comment: "") }

    /// The reader's own categories first.
    static func sectors(_ s: AppSettings) -> [Topic] {
        let list = Topic.choosable.filter { !outlets($0, s).isEmpty }
        return list.filter { s.topics.contains($0.id) } + list.filter { !s.topics.contains($0.id) }
    }

    static func outlets(_ t: Topic, _ s: AppSettings) -> [Publisher] {
        // KKTC's outlets stand here only for its readers.
        if t.id == Topic.kktc { return s.topics.contains(t.id) ? unique(PUBLISHERS[.kktc] ?? []) : [] }
        return unique(Feeds.specialists(t.id, s.language) + (t.id == Topic.world && s.internationalWorld && s.language != .en ? PUBLISHERS[.world] ?? [] : []))
    }

    /// Hidden ones that stand in no list, such as those of a news language no longer chosen.
    static func other(_ s: AppSettings) -> [Publisher] {
        let listed = Set(s.customOutlets.map(\.name) + (s.language.parts.flatMap(general) + sectors(s).flatMap { outlets($0, s) }).map(\.name))
        let known = Feeds.everyOutlet()
        return s.muted.filter { !listed.contains($0) }.map { name in known.first { $0.name == name } ?? Publisher(name: name, url: "") }
    }

    static func matching(_ query: String, _ list: [Publisher]) -> [Publisher] {
        let q = Gundem.outletQuery(query)
        return q.isEmpty ? list : list.filter { Gundem.outletQuery($0.name).contains(q) }
    }

    /// Once each, in the list's own order.
    static func unique(_ list: [Publisher]) -> [Publisher] {
        var seen = Set<String>()
        return list.filter { seen.insert($0.name).inserted }
    }

    static func names(_ list: [Publisher]) -> [String] {
        Set(list.map(\.name)).sorted { Gundem.outletQuery($0) < Gundem.outletQuery($1) }
    }
}

/// An outlet's logo and name, as every list of them shows it.
private struct OutletName: View {
    @EnvironmentObject private var model: AppModel
    let outlet: Publisher

    private var icon: String {
        outlet.url.isEmpty ? "" : Article(title: "", link: "https://" + Feeds.host(of: outlet), source: outlet.name, time: 0).icon
    }

    var body: some View {
        HStack(spacing: 14) {
            OutletBadge(name: outlet.name, icon: icon, size: 26, letter: !model.settings.showImages)
            Text(verbatim: outlet.name).typo(16, 22, .medium).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
        }
        .padding(.vertical, 6)
        .frame(minHeight: 52)
    }
}

/// One switch per outlet, on while it is in the feed. The whole row turns it.
private struct OutletSwitch: View {
    @EnvironmentObject private var model: AppModel
    let outlet: Publisher

    var body: some View {
        Toggle(isOn: Binding(get: { !model.settings.isMuted(outlet.name) }, set: { model.settings.setMuted(outlet.name, !$0) })) { OutletName(outlet: outlet) }
            .toggleStyle(DrawnSwitch())
            // Without the letter that stands for a missing logo.
            .accessibilityLabel(Text(verbatim: outlet.name))
    }
}

/// The switches of a list, with "Tümünü seç" over them.
private struct OutletSwitches: View {
    @EnvironmentObject private var model: AppModel
    let outlets: [Publisher]
    var all = true

    var body: some View {
        if all && outlets.count > 1 {
            AllButton(all: !outlets.contains { model.settings.isMuted($0.name) }) { model.settings.setMuted(outlets.map(\.name), !$0) }
                .padding(.horizontal, 20)
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
        ForEach(outlets, id: \.name) { o in
            OutletSwitch(outlet: o).padding(.horizontal, 20)
            if o != outlets.last { GroupLine(leading: 20).padding(.trailing, 20) }
        }
    }
}

/// A category's outlets, which open under its row.
struct OutletGroup: View {
    let title: String
    let outlets: [Publisher]
    @State var open = false

    var body: some View {
        VStack(spacing: 0) {
            GroupHead(title: title, open: open) { open.toggle() }
            if open { LazyVStack(spacing: 0) { OutletSwitches(outlets: outlets) }.padding(.bottom, 8) }
        }
    }
}

private struct GroupHead: View {
    let title: String
    let open: Bool
    var side: CGFloat = 16
    let toggle: () -> Void

    var body: some View {
        Button { withAnimation(.easeOut(duration: 0.2)) { toggle() } } label: {
            HStack(spacing: 12) {
                Text(verbatim: title).typo(16, 22, .medium).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                Chevron(turned: open ? -90 : 90)
            }
            .padding(.horizontal, side)
            .padding(.vertical, 8)
            .frame(minHeight: 52)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityValue(Text(LocalizedStringKey(open ? "common.expanded" : "common.collapsed")))
    }
}

// MARK: The sheets

private struct SheetHead: View {
    @Environment(\.dismiss) private var dismiss
    let title: String

    var body: some View {
        HStack(spacing: 12) {
            Text(verbatim: title).typo(20, 26, .semibold).foregroundStyle(Color("Ink")).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            Button { dismiss() } label: {
                Ico("close", 18).foregroundStyle(Color("Ink")).frame(width: 32, height: 32).background(Color("Card"), in: Circle())
                    .frame(width: 44, height: 44).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(Text("common.close"))
            .accessibilityIdentifier("sheet-close")
        }
        .padding(.leading, 20)
        .padding(.trailing, 14)
        .padding(.top, 22)
        .padding(.bottom, 8)
    }
}

private struct LanguageSheet: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        VStack(spacing: 0) {
            SheetHead(title: NSLocalizedString("language.title", comment: ""))
            ScrollView {
                RowGroup(note: "language.note") {
                    ForEach(ContentLanguage.allCases) { l in
                        if l != .tr { GroupLine() }
                        ChoiceRow(title: LocalizedStringKey("language." + l.rawValue.lowercased()), on: model.settings.language == l) { model.settings.language = l }
                            .accessibilityIdentifier("language-" + l.rawValue)
                    }
                }
                .padding(.top, -8)
                .padding(.bottom, 20)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .presentationDetents([.medium, .large])
    }
}

/// Türkiye's outlets, or the English ones.
private struct OutletListSheet: View {
    @EnvironmentObject private var model: AppModel
    let language: ContentLanguage
    @State private var query = ""
    /// Kept from the opening: one that is turned on again stays where it was.
    @State private var other: [Publisher] = []
    @FocusState private var looking: Bool

    var body: some View {
        let all = OutletLists.general(language)
        let shown = OutletLists.matching(query, all)
        let rest = OutletLists.matching(query, other)
        VStack(spacing: 0) {
            SheetHead(title: OutletLists.country(language))
            if all.count > 12 { OutletSearch(query: $query, looking: $looking) }
            ScrollView {
                LazyVStack(spacing: 0) {
                    OutletSwitches(outlets: shown, all: query.isEmpty)
                    if !rest.isEmpty {
                        GroupTitle("sources.other").padding(.horizontal, 20).padding(.top, 22).padding(.bottom, 4)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        OutletSwitches(outlets: rest, all: false)
                    }
                    if shown.isEmpty && rest.isEmpty { NoOutlet() }
                }
                .padding(.bottom, 20)
            }
            .scrollDismissesKeyboard(.immediately)
        }
        .onAppear { if language == model.settings.language.parts.first { other = OutletLists.other(model.settings) } }
    }
}

private struct SectorsSheet: View {
    @EnvironmentObject private var model: AppModel
    @State private var query = ""
    @State private var open: String?
    @FocusState private var looking: Bool

    var body: some View {
        let sectors = OutletLists.sectors(model.settings)
        VStack(spacing: 0) {
            SheetHead(title: NSLocalizedString("sources.sectors", comment: ""))
            OutletSearch(query: $query, looking: $looking)
            ScrollView {
                LazyVStack(spacing: 0) {
                    if Gundem.outletQuery(query).isEmpty {
                        ForEach(sectors) { t in
                            GroupHead(title: t.label, open: open == t.id, side: 20) { open = open == t.id ? nil : t.id }
                            if open == t.id { OutletSwitches(outlets: OutletLists.outlets(t, model.settings)) }
                            if t.id != sectors.last?.id { GroupLine(leading: 20).padding(.trailing, 20) }
                        }
                    } else {
                        let found = OutletLists.matching(query, OutletLists.unique(sectors.flatMap { OutletLists.outlets($0, model.settings) }))
                        OutletSwitches(outlets: found, all: false)
                        if found.isEmpty { NoOutlet() }
                    }
                }
                .padding(.bottom, 20)
            }
            .scrollDismissesKeyboard(.immediately)
        }
    }
}

/// Kaynaklarım: adding on top, a switch each, and Düzenle or a swipe to take one off, as in Apple's own lists.
private struct MyOutletsSheet: View {
    @EnvironmentObject private var model: AppModel
    @State private var editing = EditMode.inactive

    private var own: [CustomOutlet] { model.settings.customOutlets }

    var body: some View {
        VStack(spacing: 0) {
            SheetHead(title: Topic.name(Topic.mine))
            List {
                AddOutletPart().plainRow()
                if own.isEmpty {
                    Text("sources.mine_empty").typo(14.5, 20).foregroundStyle(Color("Muted")).padding(.horizontal, 20).padding(.top, 14).plainRow()
                } else {
                    Button { withAnimation { editing = editing.isEditing ? .inactive : .active } } label: {
                        Text(LocalizedStringKey(editing.isEditing ? "common.ok" : "feed.edit"))
                            .typo(13.5, 20, .semibold).foregroundStyle(Color("AccentColor")).touch(8, 12)
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("edit-outlets")
                    .padding(.horizontal, 20)
                    .padding(.top, 6)
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .plainRow()
                    ForEach(own) { o in
                        let p = Publisher(name: o.name, url: o.url)
                        Group {
                            if editing.isEditing { OutletName(outlet: p).frame(maxWidth: .infinity, alignment: .leading) } else { OutletSwitch(outlet: p) }
                        }
                        .listRowInsets(EdgeInsets(top: 0, leading: 20, bottom: 0, trailing: 20))
                        .listRowBackground(Color.clear)
                        .listRowSeparator(o == own.first ? .hidden : .visible, edges: .top)
                        .listRowSeparator(o == own.last ? .hidden : .visible, edges: .bottom)
                        .listRowSeparatorTint(Color("Line"))
                        .alignmentGuide(.listRowSeparatorLeading) { _ in 0 }
                    }
                    .onDelete(perform: remove)
                }
            }
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
            .environment(\.defaultMinListRowHeight, 1)
            .environment(\.editMode, $editing)
        }
        .presentationDetents([.medium, .large])
    }

    private func remove(_ at: IndexSet) {
        let gone = at.map { own[$0] }
        withAnimation {
            model.settings.customOutlets.removeAll(where: gone.contains)
            model.settings.setMuted(gone.map(\.name), false)
            if own.isEmpty { editing = .inactive }
        }
    }
}

private struct OutletSearch: View {
    @Binding var query: String
    var looking: FocusState<Bool>.Binding

    var body: some View {
        SearchBox(prompt: Text("sources.search"), text: $query, focus: looking, id: "sources-search", submit: { looking.wrappedValue = false })
            .padding(.horizontal, 16)
            .padding(.bottom, 4)
    }
}

private struct NoOutlet: View {
    var body: some View { Text("sources.none").typo(14.5, 20).foregroundStyle(Color("Muted")).padding(24) }
}

private extension View {
    /// A row of a list that isn't one of its items.
    func plainRow() -> some View { listRowInsets(EdgeInsets()).listRowBackground(Color.clear).listRowSeparator(.hidden) }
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

/// A row that opens the field for a website.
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
        .padding(.top, 6)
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
