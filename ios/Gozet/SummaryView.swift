import SwiftUI

/// The summary of the open story (Android's Reader.kt): closed at first, and Gemini is only asked when the reader opens it.
@MainActor
final class StorySummary: ObservableObject {
    @Published var open = false
    @Published private(set) var draft: String?
    @Published private(set) var text: String?
    @Published private(set) var failed = false
    /// Written out once already: from then on the box opens with the whole text.
    @Published private(set) var whole = false
    private var key = ""
    private static var written = Set<String>()

    func wroteOut() {
        guard !whole else { return }
        whole = true
        Self.written.insert(key)
    }

    /// Closing the box or leaving the story cancels it.
    func load(_ shown: Article, from lead: Article, _ paragraphs: [String], in language: SummaryLanguage) async {
        guard open, text == nil else { return }
        failed = false
        draft = nil
        key = shown.link + "|" + language.rawValue
        whole = Self.written.contains(key)
        let body = paragraphs.joined(separator: "\n")
        // The same story also under the Google News address it came with.
        let original = lead.link != shown.link && lead.source == shown.source ? lead.link : nil
        let got = await AiSummary.shared.article(shown.link, title: shown.title, text: body, original: original, language: language) { part in
            await MainActor.run { if !Task.isCancelled { self.draft = part } }
        }
        draft = nil
        if Task.isCancelled { return }
        text = got ?? (SummaryText.fits(language, body) ? LocalSummary.of(shown.title, paragraphs) : nil)
        failed = text == nil
    }

    /// There was no text to read.
    func fail() { failed = true }
}

struct SummaryBox: View {
    @EnvironmentObject private var model: AppModel
    @ObservedObject var summary: StorySummary
    let colors: ReaderColors
    let size: CGFloat
    let serif: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Button(action: tap) {
                HStack(spacing: 6) {
                    Text("ai.summary").typo(13, 18, .semibold)
                    Ico("chevron", 16).rotationEffect(.degrees(summary.open ? -90 : 90))
                    Spacer(minLength: 0)
                }
                .foregroundStyle(Color("AccentColor"))
                .padding(14)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityValue(Text(summary.open ? LocalizedStringKey("common.expanded") : LocalizedStringKey("common.collapsed")))
            .accessibilityIdentifier("summary")
            if summary.open {
                Group {
                    if let text = summary.text ?? summary.draft {
                        StreamedPoints(text: text, done: summary.text != nil, whole: summary.whole, colors: colors, size: size, serif: serif) { summary.wroteOut() }
                    } else if summary.failed {
                        Text("ai.unavailable").typo(13, 18).foregroundStyle(colors.muted)
                    } else {
                        ProgressView().tint(Color("AccentColor")).frame(maxWidth: .infinity).padding(.vertical, 4)
                            .accessibilityLabel(Text("ai.loading"))
                    }
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 14)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(colors.ink.opacity(0.06), in: RoundedRectangle(cornerRadius: 14))
        .accessibilityElement(children: .contain)
    }

    private func tap() {
        if SummaryLanguage(rawValue: model.settings.summaryLanguage) == nil {
            model.sheet = .summaryLanguage { summary.open = true }
        } else {
            summary.open.toggle()
        }
    }
}

/// The bullets as they are written, the first time only. A new one never moves the lines above it.
private struct StreamedPoints: View {
    @Environment(\.accessibilityReduceMotion) private var still
    let text: String
    let done: Bool
    let whole: Bool
    let colors: ReaderColors
    let size: CGFloat
    let serif: Bool
    let wroteOut: () -> Void
    @State private var shown = 0

    private var points: [String] { Array(SummaryText.points(text).prefix(5)) }

    var body: some View {
        let target = points.joined(separator: "\n")
        VStack(alignment: .leading, spacing: 9) {
            ForEach(Array(target.prefix(still || whole ? target.count : shown).split(separator: "\n").enumerated()), id: \.offset) { i, p in
                HStack(alignment: .firstTextBaseline, spacing: 9) {
                    Text(verbatim: "•").fontWeight(.bold).foregroundStyle(Color("AccentColor")).accessibilityHidden(true)
                    Text(verbatim: String(p))
                        .modifier(StoryText(size: size, serif: serif, weight: i == 0 ? .medium : .regular, line: 23.0 / 15))
                        .foregroundStyle(colors.ink)
                        .textSelection(.enabled)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier(done ? "summary-text" : "summary-draft")
        // Closed in the middle of it: the next time it stands there whole.
        .onDisappear { if done { wroteOut() } }
        .task(id: "\(done)\(target)") {
            if whole { return }
            // About seventy letters a second, whatever the display's own speed.
            let from = min(shown, target.count), start = Date()
            shown = from
            while shown < target.count, !Task.isCancelled {
                try? await Task.sleep(for: .milliseconds(33))
                shown = min(target.count, from + 1 + Int(Date().timeIntervalSince(start) / 0.014))
            }
            if done, !Task.isCancelled { wroteOut() }
        }
    }
}

/// The languages in the system's small menu; the value is SummaryLanguage's name.
struct SummaryLanguageMenu: View {
    @Binding var language: String
    /// Across its whole row, the name at the left.
    var wide = false

    var body: some View {
        Menu {
            Picker("ai.language", selection: $language) {
                ForEach(SummaryLanguage.allCases) { Self.name($0).tag($0.rawValue) }
            }
        } label: {
            HStack(spacing: 8) {
                Self.name(SummaryLanguage(rawValue: language) ?? .original).typo(wide ? 16 : 14.5, wide ? 22 : 20)
                    .foregroundStyle(wide ? Color("Ink") : Color("Muted"))
                if wide { Spacer(minLength: 0) }
                Chevron()
            }
            .foregroundStyle(Color("Muted"))
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("ai.language"))
        .accessibilityIdentifier("summary-language")
    }

    private static func name(_ l: SummaryLanguage) -> Text { l == .original ? Text("ai.original") : Text(verbatim: l.label) }
}

/// Before the first summary: which language, and where the story's text goes.
struct SummaryLanguagePanel: View {
    @EnvironmentObject private var model: AppModel
    let show: () -> Void
    @State private var choice = SummaryLanguage.original.rawValue

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("ai.language").typo(17.5, 24, .bold).foregroundStyle(Color("Ink")).accessibilityAddTraits(.isHeader)
            Text("ai.language_hint").typo(14.5, 21).foregroundStyle(Color("Ink"))
            SummaryLanguageMenu(language: $choice, wide: true)
            .padding(.horizontal, 16)
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 12))
            Text("ai.sends").typo(13, 18).foregroundStyle(Color("Muted"))
            Button {
                model.settings.summaryLanguage = choice
                model.sheet = nil
                show()
            } label: { Text("ai.show").frame(maxWidth: .infinity) }
                .buttonStyle(InkButton())
                .accessibilityIdentifier("summary-show")
                .padding(.top, 4)
        }
        .fixedSize(horizontal: false, vertical: true)
        .padding(.horizontal, 20)
    }
}
