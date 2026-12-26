import SwiftUI

/// "Gelişmiş arama": words in and out, outlets in or out, and the time. Nothing happens until Uygula.
struct AdvancedSearchView: View {
    @EnvironmentObject private var model: AppModel
    @FocusState private var field: Field?

    private enum Field { case words, without }

    private var q: Binding<NewsQuery> { $model.search }

    var body: some View {
        VStack(spacing: 0) {
            GroupsPage(title: "advanced.title") {
                box("advanced.words", "advanced.words_hint", q.words, .words)
                box("advanced.without", "advanced.without_hint", q.without, .without)
                outlets
                RowGroup("advanced.date", note: "advanced.date_note") {
                    ForEach([(NewsQuery.When.any, "search.any"), (.day, "search.day"), (.week, "search.week"), (.range, "advanced.range")], id: \.0) { w, name in
                        if w != .any { GroupLine() }
                        ChoiceRow(title: LocalizedStringKey(name), on: model.search.when == w) { withAnimation(.easeOut(duration: 0.2)) { model.search.when = w } }
                    }
                    if model.search.when == .range {
                        GroupLine()
                        day("advanced.from", q.from, "advanced-from")
                        GroupLine()
                        day("advanced.to", q.to, "advanced-to")
                    }
                }
            }
            HStack(spacing: 4) {
                Button { withAnimation { model.search = NewsQuery() } } label: {
                    Text("advanced.clear").typo(16, 22, .semibold).foregroundStyle(Color("Ink")).frame(minWidth: 96, minHeight: 50).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("advanced-clear")
                Button(action: apply) { Text("advanced.apply").frame(maxWidth: .infinity) }
                    .buttonStyle(InkButton())
                    .accessibilityIdentifier("advanced-apply")
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            .hairline(.top)
            .background(PageFill())
        }
        .background(PageBackground().ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
    }

    private func apply() {
        field = nil
        var s = model.search
        s.words = s.words.trimmingCharacters(in: .whitespacesAndNewlines)
        model.search = s
        model.searchText = s.words
        // Without words or chosen outlets the filters wait for the next search.
        model.asked = s.ready ? s : nil
        model.path.removeAll { $0 == .advancedSearch || $0 == .searchOutlets }
    }

    private func box(_ title: LocalizedStringKey, _ hint: LocalizedStringKey, _ text: Binding<String>, _ f: Field) -> some View {
        VStack(alignment: .leading, spacing: 7) {
            GroupTitle(title)
            TextField(text: text, prompt: Text(hint).foregroundColor(Color("Muted"))) { Text(title) }
                .font(.inter(16)).foregroundStyle(Color("Ink"))
                .autocorrectionDisabled()
                .submitLabel(.done)
                .focused($field, equals: f)
                .padding(.horizontal, 14)
                .frame(minHeight: 46)
                .background(Color("Card"), in: RoundedRectangle(cornerRadius: 14))
                .accessibilityIdentifier(f == .words ? "advanced-words" : "advanced-without")
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
    }

    private var outlets: some View {
        VStack(alignment: .leading, spacing: 9) {
            GroupTitle("sources.title")
            HStack(spacing: 8) {
                Pill(title: NSLocalizedString("advanced.only", comment: ""), on: !model.search.except) { model.search.except = false }
                Pill(title: NSLocalizedString("advanced.except", comment: ""), on: model.search.except) { model.search.except = true }
            }
            VStack(spacing: 0) {
                Button { field = nil; model.path.append(.searchOutlets) } label: {
                    HStack {
                        Text("advanced.choose").typo(16, 22, .medium).foregroundStyle(Color("Ink"))
                        Spacer(minLength: 8)
                        Text(verbatim: model.search.outlets.isEmpty ? "" : String(model.search.outlets.count)).typo(14.5, 20).foregroundStyle(Color("Muted"))
                        Chevron()
                    }
                    .groupRow()
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("advanced-choose")
            }
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 16))
            if !model.search.outlets.isEmpty && model.search.outlets.count <= 24 {
                Chips(names: model.search.outlets, mark: "close", hint: "common.remove") { name in
                    withAnimation { model.search.outlets.removeAll { $0 == name } }
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
    }

    private func day(_ title: LocalizedStringKey, _ date: Binding<Date>, _ id: String) -> some View {
        DatePicker(selection: date, in: ...Date(), displayedComponents: .date) { Text(title).typo(16, 22, .medium).foregroundStyle(Color("Ink")) }
            .datePickerStyle(.compact)
            .tint(Color("AccentColor"))
            .groupRow()
            .accessibilityIdentifier(id)
    }
}

/// Every outlet the app knows, the reader's own first, to choose several.
struct SearchOutletsView: View {
    @EnvironmentObject private var model: AppModel
    @State private var query = ""
    @FocusState private var looking: Bool
    private let own = OutletLists.names(Feeds.own())
    private let all: [String]

    init() {
        let mine = Set(own)
        all = OutletLists.names(Feeds.everyOutlet()).filter { !mine.contains($0) }
    }

    private func found(_ list: [String]) -> [String] {
        let q = Gundem.outletQuery(query)
        return q.isEmpty ? list : list.filter { Gundem.outletQuery($0).contains(q) }
    }

    var body: some View {
        let mine = found(own), others = found(all)
        GroupsPage(title: "advanced.choose") {
            SearchBox(prompt: Text("sources.search"), text: $query, focus: $looking, id: "sources-search") { looking = false }
                .padding(.horizontal, 16)
                .padding(.top, 14)
            if mine.isEmpty && others.isEmpty {
                Text("sources.none").typo(14.5, 20).foregroundStyle(Color("Muted")).padding(18)
            } else {
                HStack {
                    Text(verbatim: String(format: NSLocalizedString("selected_count", comment: ""), model.search.outlets.count))
                        .typo(13.5, 20, .semibold).foregroundStyle(Color("Muted"))
                    Spacer(minLength: 8)
                    let shown = Set(mine + others), chosen = Set(model.search.outlets)
                    AllButton(all: shown.isSubset(of: chosen)) { on in
                        model.search.outlets = model.search.outlets.filter { !shown.contains($0) } + (on ? mine + others : [])
                    }
                }
                .padding(.horizontal, 18)
                .padding(.top, 14)
            }
            if !mine.isEmpty { RowGroup("sources.mine") { rows(mine) } }
            if !others.isEmpty { RowGroup { rows(others) } }
        }
    }

    private func rows(_ names: [String]) -> some View {
        let chosen = Set(model.search.outlets)
        return LazyVStack(spacing: 0) {
            ForEach(names, id: \.self) { name in
                if name != names.first { GroupLine() }
                let on = chosen.contains(name)
                Button {
                    if on { model.search.outlets.removeAll { $0 == name } } else { model.search.outlets.append(name) }
                } label: {
                    HStack(spacing: 12) {
                        Text(verbatim: name).typo(16, 22, on ? .semibold : .medium).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                        Spacer(minLength: 0)
                        if on { Ico("check", 20).foregroundStyle(Color("AccentColor")) }
                    }
                    .groupRow()
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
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
