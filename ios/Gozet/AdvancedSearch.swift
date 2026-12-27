import SwiftUI

/// "Gelişmiş arama" (drawn in gozet/halit-paketi/cizim): words in and out as chips, outlets in one row, ready-made times and
/// one button. Nothing changes until Ara.
struct AdvancedSearchPanel: View {
    @EnvironmentObject private var model: AppModel
    let room: CGFloat
    @State private var word = ""
    @State private var without = ""
    @FocusState private var field: Field?

    private enum Field { case words, without }

    private var q: NewsQuery { model.draft }
    private var untouched: Bool { q.words.isEmpty && !q.filtered && q.when == .any && word.isEmpty && without.isEmpty }

    var body: some View {
        PanelColumn(room: room) {
            HStack(spacing: 8) {
                Text("advanced.title").typo(20, 26, .semibold).foregroundStyle(Color("Ink")).accessibilityAddTraits(.isHeader)
                Spacer(minLength: 0)
                Button { withAnimation { model.draft = NewsQuery(); word = ""; without = "" } } label: {
                    Text("advanced.clear").typo(15, 22, .medium).foregroundStyle(untouched ? Color("Muted").opacity(0.6) : Color("AccentColor")).touch(8, 12)
                }
                .buttonStyle(.plain)
                .disabled(untouched)
                .accessibilityIdentifier("advanced-clear")
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 12)
        } content: {
            VStack(alignment: .leading, spacing: 0) {
                VStack(spacing: 0) {
                    WordField(title: "advanced.words", id: "advanced-words", terms: $model.draft.words, typed: $word, focus: $field, me: .words)
                    GroupLine()
                    WordField(title: "advanced.without", id: "advanced-without", terms: $model.draft.without, typed: $without, focus: $field, me: .without)
                }
                .background(Color("Card"), in: RoundedRectangle(cornerRadius: 20))
                .padding(.bottom, 12)
                Button { field = nil; take(); model.sheet = .searchOutlets } label: {
                    HStack(spacing: 8) {
                        Text("sources.title").typo(16, 22).foregroundStyle(Color("Ink"))
                        Spacer(minLength: 8)
                        Text(verbatim: chosen).typo(15, 22, .medium).foregroundStyle(q.outlets.isEmpty ? Color("Muted") : Color("AccentColor")).lineLimit(1)
                        Chevron()
                    }
                    .padding(.horizontal, 16)
                    .frame(minHeight: 60)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .background(Color("Card"), in: RoundedRectangle(cornerRadius: 20))
                .accessibilityIdentifier("advanced-choose")
                Text("advanced.date").typo(13, 18, .medium).foregroundStyle(Color("Muted")).padding(.horizontal, 4).padding(.top, 16).padding(.bottom, 8)
                    .accessibilityAddTraits(.isHeader)
                ChoiceChips(options: NewsQuery.When.allCases, chosen: Binding(get: { q.when }, set: { w in withAnimation(.easeOut(duration: 0.2)) { field = nil; model.draft.when = w } }), tight: true, name: q.name)
                if q.when == .range {
                    VStack(spacing: 0) {
                        day("advanced.from", q.from, .searchFrom, "advanced-from")
                        GroupLine()
                        day("advanced.to", q.to, .searchTo, "advanced-to")
                    }
                    .background(Color("Card"), in: RoundedRectangle(cornerRadius: 20))
                    .padding(.top, 12)
                }
            }
            .padding(.horizontal, 16)
        } footer: {
            Button(action: apply) { Text("advanced.apply").frame(maxWidth: .infinity) }
                .buttonStyle(InkButton())
                .accessibilityIdentifier("advanced-apply")
        }
    }

    private var chosen: String {
        if q.outlets.isEmpty { return NSLocalizedString("advanced.all", comment: "") }
        return NewsQuery.counted(q.except ? "advanced.except_count" : "advanced.only_count", q.outlets.count)
    }

    /// A word that is still being typed counts too.
    private func take() {
        model.draft.words = NewsQuery.adding(word, to: q.words)
        model.draft.without = NewsQuery.adding(without, to: q.without)
        word = ""
        without = ""
    }

    private func apply() {
        field = nil
        take()
        let s = model.draft
        model.sheet = nil
        model.search = s
        model.searchText = s.words
        // Without words or chosen outlets the filters wait for the next search.
        model.asked = s.ready ? s : nil
    }

    /// The day stands whole under its name; a tap opens Apple's calendar on it.
    private func day(_ title: LocalizedStringKey, _ date: Date, _ sheet: AppSheet, _ id: String) -> some View {
        Button { field = nil; take(); model.sheet = sheet } label: {
            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(title).typo(13, 18, .medium).foregroundStyle(Color("Muted"))
                    Text(verbatim: date.fullDay).typo(16, 22, .bold).foregroundStyle(Color("Ink"))
                }
                Spacer(minLength: 8)
                Chevron()
            }
            .padding(.vertical, 2)
            .groupRow()
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier(id)
    }

    /// Each word becomes a chip at a comma or Return; words between quotation marks stay together.
    private struct WordField: View {
        let title: LocalizedStringKey
        let id: String
        @Binding var terms: String
        @Binding var typed: String
        var focus: FocusState<Field?>.Binding
        let me: Field

        var body: some View {
            VStack(alignment: .leading, spacing: 6) {
                Text(title).typo(13, 18, .medium).foregroundStyle(Color("Muted")).accessibilityHidden(true)
                FlowRows(spacing: 8) {
                    ForEach(NewsQuery.terms(terms), id: \.self) { t in
                        Button { withAnimation { terms = NewsQuery.removing(t, from: terms) } } label: {
                            HStack(spacing: 6) {
                                Text(verbatim: t).typo(14, 20, .medium).lineLimit(1)
                                Ico("close", 16)
                            }
                            .foregroundStyle(Color("OnSelected"))
                            .padding(.leading, 14)
                            .padding(.trailing, 10)
                            .frame(minHeight: 36)
                            .background(Color("Selected"), in: Capsule())
                            .touch(0, 4)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(Text(verbatim: t))
                        .accessibilityHint(Text("common.remove"))
                    }
                    TextField(text: $typed, prompt: Text("advanced.add_word").foregroundColor(Color("Muted"))) { Text(title) }
                        .font(.inter(16)).foregroundStyle(Color("Ink"))
                        .autocorrectionDisabled()
                        .submitLabel(.done)
                        .focused(focus, equals: me)
                        .onSubmit { let more = !typed.isEmpty; add(); if more { focus.wrappedValue = me } }
                        .frame(minWidth: 120, minHeight: 36)
                        .accessibilityIdentifier(id)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.top, 13)
            .padding(.bottom, 10)
            .contentShape(Rectangle())
            .onTapGesture { focus.wrappedValue = me }
            .onChange(of: typed) { _, t in if NewsQuery.ended(t) { add() } }
        }

        private func add() {
            terms = NewsQuery.adding(typed, to: terms)
            typed = ""
        }
    }
}

/// Every outlet the app knows to choose several, for only these or all but these. What is chosen already stands first, then
/// the reader's own.
struct SearchOutletsPanel: View {
    @EnvironmentObject private var model: AppModel
    let room: CGFloat
    @State private var query = ""
    @State private var chosen: Set<String> = []
    @State private var except = false
    @State private var names: [String] = []
    @FocusState private var looking: Bool

    private var shown: [String] {
        let q = Gundem.outletQuery(query)
        return q.isEmpty ? names : names.filter { Gundem.outletQuery($0).contains(q) }
    }

    var body: some View {
        let shown = shown
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Text("sources.title").typo(20, 26, .semibold).foregroundStyle(Color("Ink")).accessibilityAddTraits(.isHeader)
                Spacer(minLength: 0)
                if !shown.isEmpty { AllButton(all: chosen.isSuperset(of: shown)) { on in if on { chosen.formUnion(shown) } else { chosen.subtract(shown) } } }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 12)
            HStack(spacing: 0) {
                side("advanced.only", false)
                side("advanced.except", true)
            }
            .background(Color("Card"), in: Capsule())
            .padding(.horizontal, 16)
            .padding(.bottom, 12)
            SearchBox(prompt: Text("sources.search"), text: $query, focus: $looking, id: "sources-search", submit: { looking = false })
                .padding(.horizontal, 16)
                .padding(.bottom, 6)
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(shown, id: \.self) { row($0) }
                    if shown.isEmpty { Text("sources.none").typo(14.5, 20).foregroundStyle(Color("Muted")).padding(24) }
                }
                .padding(.horizontal, 20)
            }
            .scrollDismissesKeyboard(.immediately)
            Button(action: apply) {
                Text(verbatim: chosen.isEmpty ? NSLocalizedString("advanced.apply_none", comment: "") : NewsQuery.counted("advanced.apply_count", chosen.count))
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(InkButton())
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .accessibilityIdentifier("outlets-apply")
        }
        .frame(height: room)
        .onAppear {
            chosen = Set(model.draft.outlets)
            except = model.draft.except
            let first = model.draft.outlets + OutletLists.names(Feeds.own())
            var seen = Set<String>()
            names = (first + OutletLists.names(Feeds.everyOutlet())).filter { seen.insert($0).inserted }
        }
    }

    private func side(_ title: LocalizedStringKey, _ value: Bool) -> some View {
        let on = except == value
        return Button { withAnimation(.easeOut(duration: 0.15)) { except = value } } label: {
            Text(title).typo(14, 20, on ? .semibold : .medium).lineLimit(1).minimumScaleFactor(0.8)
                .foregroundStyle(on ? Color("OnSelected") : Color("Ink"))
                .frame(maxWidth: .infinity, minHeight: 38)
                .background(on ? Color("Selected") : .clear, in: Capsule())
                .padding(3)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }

    private func row(_ name: String) -> some View {
        let on = chosen.contains(name)
        return Button { if on { chosen.remove(name) } else { chosen.insert(name) } } label: {
            HStack(spacing: 12) {
                Text(verbatim: name).typo(16, 22).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                if on { Ico("check", 16).foregroundStyle(Color("OnSelected")).frame(width: 24, height: 24).background(Color("Selected"), in: Circle()) }
                else { Circle().strokeBorder(Color("Muted"), lineWidth: 1.6).frame(width: 24, height: 24) }
            }
            .frame(minHeight: 52)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
        .overlay(alignment: .bottom) { Rectangle().fill(Color("RowLine")).frame(height: 1).accessibilityHidden(true) }
    }

    private func apply() {
        // Every outlet chosen is the same as no choice.
        model.draft.outlets = !except && chosen.count == names.count ? [] : names.filter(chosen.contains)
        model.draft.except = except
        model.sheet = .advancedSearch
    }
}

/// The first or the last day of a search, in Apple's own calendar. Its month's name opens the month and year wheels.
struct SearchDayPanel: View {
    @EnvironmentObject private var model: AppModel
    let first: Bool
    @State private var day: Date?

    /// Google News's archive reaches back about this far.
    private static let start = Calendar.current.date(from: DateComponents(year: 2005, month: 1, day: 1)) ?? .distantPast
    private var kept: Date { first ? model.draft.from : model.draft.to }
    private var shown: Date { day ?? kept }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 2) {
                Text(first ? LocalizedStringKey("advanced.from") : LocalizedStringKey("advanced.to")).typo(20, 26, .semibold).foregroundStyle(Color("Ink"))
                    .accessibilityAddTraits(.isHeader)
                Text(verbatim: shown.fullDay).typo(16, 22, .bold).foregroundStyle(Color("Ink")).accessibilityIdentifier("chosen-day")
            }
            .padding(.horizontal, 20)
            DatePicker(selection: Binding(get: { min(shown, Date()) }, set: { day = $0 }), in: Self.start...Date(), displayedComponents: .date) { EmptyView() }
                .datePickerStyle(.graphical)
                .tint(Color.picker)
                .padding(.horizontal, 12)
                .accessibilityIdentifier("day-picker")
            PickerButtons { model.closeSheet() } save: {
                if first { model.draft.from = shown } else { model.draft.to = shown }
                model.closeSheet()
            }
        }
    }
}

/// Vazgeç and Kaydet under one of Apple's pickers.
struct PickerButtons: View {
    let cancel: () -> Void
    let save: () -> Void

    var body: some View {
        HStack(spacing: 8) {
            Spacer(minLength: 0)
            Button(action: cancel) {
                Text("cancel").typo(16, 22, .semibold).foregroundStyle(Color("Ink")).padding(.horizontal, 16).frame(minHeight: 50).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("picker-cancel")
            Button(action: save) { Text("common.save") }.buttonStyle(InkButton()).accessibilityIdentifier("picker-save")
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
        .padding(.bottom, 12)
    }
}

extension Color {
    /// The accent under the white number of Apple's chosen day: on dark pages a deeper one, or the number would be hard to read.
    static let picker = Color(UIColor { t in
        t.userInterfaceStyle == .dark ? UIColor(red: 0.84, green: 0.35, blue: 0.23, alpha: 1) : UIColor(red: 0.635, green: 0.188, blue: 0.082, alpha: 1)
    })
}

extension Date {
    /// "15 Aralık 2010".
    var fullDay: String { formatted(.dateTime.day().month(.wide).year()) }
}

/// A panel with a fixed top and a button that stays in place while what is between scrolls, when it has to.
struct PanelColumn<Top: View, Content: View, Footer: View>: View {
    let room: CGFloat
    @ViewBuilder let top: Top
    @ViewBuilder let content: Content
    @ViewBuilder let footer: Footer
    @State private var height: CGFloat = 0
    @State private var rest: CGFloat = 0

    var body: some View {
        VStack(spacing: 0) {
            measured($rest) { top }
            ScrollView {
                measured($height) { content.padding(.bottom, 8) }
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollDismissesKeyboard(.interactively)
            .frame(height: max(0, min(height, room - rest - 74)))
            footer.padding(.horizontal, 16).padding(.vertical, 12)
        }
    }

    private func measured<V: View>(_ size: Binding<CGFloat>, @ViewBuilder _ view: () -> V) -> some View {
        view().background(GeometryReader { c in
            Color.clear.onAppear { size.wrappedValue = c.size.height }.onChange(of: c.size.height) { _, h in size.wrappedValue = h }
        })
    }
}

extension NewsQuery {
    static func counted(_ key: String, _ n: Int) -> String {
        String(format: NSLocalizedString(n == 1 ? key + ".one" : key, comment: ""), n)
    }

    /// "Bugün", or the chosen days themselves.
    func name(_ w: When) -> String {
        guard w == .range else { return NSLocalizedString(["search.any", "search.day", "search.three", "search.week"][When.allCases.firstIndex(of: w)!], comment: "") }
        guard when == .range else { return NSLocalizedString("advanced.range", comment: "") }
        return [min(from, to), max(from, to)].map { $0.formatted(.dateTime.day().month(.abbreviated).year()) }.joined(separator: " – ")
    }
}

/// "Haber dili".
struct LanguagePage: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        GroupsPage(title: "language.title") {
            RowGroup(note: "language.note") {
                ForEach(ContentLanguage.allCases) { l in
                    if l != .tr { GroupLine() }
                    ChoiceRow(title: LocalizedStringKey("language." + l.rawValue.lowercased()), on: model.settings.language == l) { model.settings.language = l }
                        .accessibilityIdentifier("language-" + l.rawValue)
                }
            }
        }
    }
}
