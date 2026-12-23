import SwiftUI

/// Android's "Ülkeler ve kaynaklar": which outlets the news comes from, and outlets the reader adds.
struct SourcesView: View {
    @EnvironmentObject private var model: AppModel
    @State private var query = ""

    private var countries: [Region] { model.settings.countries }

    /// Topic outlets are Turkish ones, except World.
    private var sectors: [Topic] {
        let local = countries.contains(.turkiye)
        let list = Topic.presets.filter { TRADE_FEEDS[$0.id] != nil && (local || $0.id == Topic.world) }
        return list.filter { model.settings.topics.contains($0.id) } + list.filter { !model.settings.topics.contains($0.id) }
    }

    private func outlets(_ t: Topic) -> [String] {
        let list = (TRADE_FEEDS[t.id] ?? []) + (t.id == Topic.world && model.settings.internationalWorld ? Feeds.outlets(.world) : [])
        return names(list)
    }

    private func names(_ list: [Publisher]) -> [String] {
        Set(list.map(\.name)).sorted { Gundem.outletQuery($0) < Gundem.outletQuery($1) }
    }

    private var matches: [String] {
        let q = Gundem.outletQuery(query)
        let all = countries.flatMap(Feeds.outlets) + sectors.flatMap { TRADE_FEEDS[$0.id] ?? [] }
        return names(all).filter { Gundem.outletQuery($0).contains(q) }
    }

    var body: some View {
        List {
            Group {
                if !Gundem.outletQuery(query).isEmpty {
                    Section {
                        ForEach(matches, id: \.self) { OutletToggle(name: $0) }
                        if matches.isEmpty { Text("sources.none").foregroundStyle(.secondary) }
                    }
                } else {
                    if !model.settings.muted.isEmpty {
                        Section("sources.hidden") {
                            ForEach(model.settings.muted, id: \.self) { name in
                                Button { withAnimation { model.settings.setMuted(name, false) } } label: {
                                    Label(name, systemImage: "plus.circle")
                                }
                                .accessibilityHint(Text("sources.show_again"))
                            }
                        }
                    }
                    Section {
                        ForEach(countries) { r in OutletGroup(title: r.label, names: names(Feeds.outlets(r))) }
                    } header: { Text("settings.countries") } footer: { Text("sources.footer") }
                    Section("sources.sectors") {
                        ForEach(sectors) { t in OutletGroup(title: t.label, names: outlets(t)) }
                    }
                    if !model.settings.customOutlets.isEmpty {
                        Section("sources.yours") {
                            ForEach(model.settings.customOutlets) { o in
                                LabeledContent(o.name, value: o.region.label)
                            }
                            .onDelete { model.settings.customOutlets.remove(atOffsets: $0) }
                        }
                    }
                    AddOutletSection()
                }
            }
            .listRowBackground(Color("Card"))
        }
        .paperList()
        .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: Text("sources.search"))
        .navigationTitle(Text("sources.title"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { if !model.settings.customOutlets.isEmpty { EditButton() } }
    }
}

private struct OutletToggle: View {
    @EnvironmentObject private var model: AppModel
    let name: String

    var body: some View {
        Toggle(name, isOn: Binding(get: { !model.settings.isMuted(name) }, set: { model.settings.setMuted(name, !$0) }))
    }
}

private struct OutletGroup: View {
    @EnvironmentObject private var model: AppModel
    let title: String
    let names: [String]

    var body: some View {
        DisclosureGroup {
            ForEach(names, id: \.self) { OutletToggle(name: $0) }
        } label: {
            LabeledContent(title, value: String(format: NSLocalizedString("sources.active", comment: ""),
                                                names.filter { !model.settings.isMuted($0) }.count, names.count))
        }
    }
}

private struct AddOutletSection: View {
    @EnvironmentObject private var model: AppModel
    @State private var site = ""
    @State private var region: Region?
    @State private var busy = false
    @State private var note: String?

    private var country: Region { region ?? Feeds.suggestedRegion(site) ?? model.settings.home }

    var body: some View {
        Section {
            TextField("sources.site", text: $site)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .keyboardType(.URL)
                .submitLabel(.done)
                .onSubmit(add)
            Picker("countries.home_of", selection: Binding(get: { country }, set: { region = $0 })) {
                ForEach(Region.countries) { Text($0.label).tag($0) }
            }
            Button(action: add) {
                HStack {
                    Text("sources.add")
                    Spacer()
                    if busy { ProgressView() }
                }
            }
            .disabled(busy || Feeds.typedHost(site) == nil)
        } header: { Text("sources.add_title") } footer: { if let note { Text(note) } }
    }

    private func add() {
        guard !busy, Feeds.typedHost(site) != nil else { return }
        let (input, r) = (site, country)
        busy = true
        note = nil
        Task {
            let p = await Feeds.discover(input, r)
            busy = false
            guard let p else { note = NSLocalizedString("sources.not_found", comment: ""); return }
            let o = CustomOutlet(region: r, name: p.name, url: p.url)
            model.settings.customOutlets = model.settings.customOutlets.filter { $0.id != o.id } + [o]
            if !model.settings.countries.contains(r) { model.settings.countries.append(r) }
            note = String(format: NSLocalizedString("sources.added", comment: ""), p.name)
            site = ""
            region = nil
        }
    }
}

/// Followed or hidden words, one a row, with a field to add more.
struct WordsView: View {
    enum Kind { case followed, hidden }
    @EnvironmentObject private var model: AppModel
    let kind: Kind

    var body: some View {
        List {
            Group {
                Section {
                    WordField(kind: kind)
                    ForEach(words.wrappedValue, id: \.self) { Text($0) }
                        .onDelete { words.wrappedValue.remove(atOffsets: $0) }
                } footer: { Text(kind == .followed ? LocalizedStringKey("words.followed_footer") : LocalizedStringKey("words.hidden_footer")) }
            }
            .listRowBackground(Color("Card"))
        }
        .paperList()
        .navigationTitle(Text(kind == .followed ? LocalizedStringKey("words.followed") : LocalizedStringKey("words.hidden")))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { if !words.wrappedValue.isEmpty { EditButton() } }
    }

    private var words: Binding<[String]> { kind == .followed ? $model.settings.followed : $model.settings.mutedWords }
}

struct WordField: View {
    @EnvironmentObject private var model: AppModel
    let kind: WordsView.Kind
    @State private var word = ""

    var body: some View {
        HStack {
            TextField("words.add", text: $word).submitLabel(.done).onSubmit(add)
            Button("common.add", action: add).disabled(AppSettings.cleanWord(word).count < 2)
        }
    }

    private func add() {
        if kind == .followed { model.settings.followed = AppSettings.adding(word, to: model.settings.followed) }
        else { model.settings.mutedWords = AppSettings.adding(word, to: model.settings.mutedWords) }
        word = ""
    }
}
