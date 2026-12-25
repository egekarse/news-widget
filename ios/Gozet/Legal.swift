import SwiftUI

/// The legal texts from docs/legal, bundled as they are (the same files as Android's assets).
struct LegalDoc: Identifiable, Hashable {
    let id: String
    let tr: String
    let en: String
    var folder = "legal"
    var title: LocalizedStringKey { LocalizedStringKey("legal." + id) }

    static let terms = LegalDoc(id: "terms", tr: "kullanim-kosullari", en: "terms-of-use")
    static let privacy = LegalDoc(id: "privacy", tr: "gizlilik-politikasi", en: "privacy-policy")
    static let notice = LegalDoc(id: "notice", tr: "kvkk-aydinlatma-metni", en: "kvkk-information-notice")
    static let request = LegalDoc(id: "request", tr: "kvkk-basvuru-formu", en: "kvkk-request-form")
    static let imprint = LegalDoc(id: "imprint", tr: "kunye", en: "imprint")

    /// What differs on the iPhone: Sign in with Apple, App Attest, no ads, App Store terms.
    static let iphone = LegalDoc(id: "iphone", tr: "iphone-eki", en: "iphone-eki", folder: "legal-ios")

    static let all = [iphone, terms, privacy, notice, request, imprint]

    var text: String {
        let turkish = Locale.current.language.languageCode?.identifier != "en"
        let (dir, name) = turkish ? ("tr", tr) : ("en", en)
        guard let url = Bundle.main.url(forResource: name, withExtension: "md", subdirectory: "\(folder)/\(dir)"),
              let s = try? String(contentsOf: url, encoding: .utf8) else { return "" }
        return s
    }
}

struct LegalView: View {
    let doc: LegalDoc

    var body: some View {
        Page(Text(doc.title)) {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    if doc != .iphone && doc != .imprint && doc != .request {
                        NavigationLink(value: Route.settings(.legal(LegalDoc.iphone.id))) {
                            HStack(spacing: 10) { Ico("info", 22); Text("legal.iphone_note").typo(14.5, 20, .semibold) }
                                .multilineTextAlignment(.leading)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(14)
                                .background(Color("Card"), in: RoundedRectangle(cornerRadius: 12))
                        }
                    }
                    ForEach(Array(doc.text.components(separatedBy: "\n").enumerated()), id: \.offset) { _, line in
                        MarkdownLine(line: line)
                    }
                }
                .padding(20)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }
}

/// Enough Markdown for the legal texts: headings, lists, bold, links and tables shown as text.
struct MarkdownLine: View {
    let line: String

    var body: some View {
        let t = line.trimmingCharacters(in: .whitespaces)
        if t.isEmpty {
            EmptyView()
        } else if t.hasPrefix("#") {
            let level = t.prefix { $0 == "#" }.count
            Text(inline(String(t.drop { $0 == "#" }).trimmingCharacters(in: .whitespaces)))
                .typo(level <= 1 ? 21.5 : level == 2 ? 18 : 16, level <= 1 ? 27 : 23, level <= 2 ? .bold : .semibold)
                .padding(.top, 6)
        } else if t.hasPrefix("- ") || t.hasPrefix("* ") {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text("•")
                Text(inline(String(t.dropFirst(2))))
            }
            .typo(16, 24)
        } else if t.hasPrefix("|") {
            if !t.replacingOccurrences(of: "|", with: "").allSatisfy({ "-: ".contains($0) }) {
                Text(inline(t.split(separator: "|").map { $0.trimmingCharacters(in: .whitespaces) }.joined(separator: " · ")))
                    .typo(13, 18)
            }
        } else {
            Text(inline(t)).typo(16, 24)
        }
    }

    private func inline(_ s: String) -> AttributedString {
        (try? AttributedString(markdown: s, options: .init(interpretedSyntax: .inlineOnlyPreservingWhitespace))) ?? AttributedString(s)
    }
}

/// First run: age and terms are separate, unticked boxes; the privacy notice is shown on its own (as on Android).
struct WelcomeView: View {
    @EnvironmentObject private var model: AppModel
    @State private var adult = false
    @State private var terms = false
    @State private var reading: LegalDoc?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 22) {
                    Image("Wordmark").resizable().scaledToFit().frame(height: 48).padding(.top, 40)
                    Text("welcome.slogan").typo(21.5, 27.5, .semibold).foregroundStyle(Color("Ink"))
                    Text("welcome.body").typo(16, 24).foregroundStyle(Color("Ink").opacity(0.75))

                    VStack(alignment: .leading, spacing: 16) {
                        CheckRow(on: $adult, text: Text("welcome.age"))
                        CheckRow(on: $terms, text: Text("welcome.terms"))
                        VStack(alignment: .leading, spacing: 14) {
                            Button("legal.terms") { reading = .terms }
                            Button("legal.notice") { reading = .notice }
                            Button("legal.privacy") { reading = .privacy }
                        }
                        .font(.inter(14, .semibold))
                    }
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color("Card"), in: RoundedRectangle(cornerRadius: 14))

                    Button {
                        model.settings.acceptedTerms = AppSettings.termsVersion
                        model.settings.acceptedAt = Date()
                    } label: {
                        Text("welcome.continue").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(InkButton())
                    .disabled(!(adult && terms))
                }
                .padding(24)
            }
            .background(PageBackground().ignoresSafeArea())
            .navigationDestination(item: $reading) { LegalView(doc: $0) }
            .navigationDestination(for: Route.self) { if case .settings(let p) = $0 { p.view } }
        }
        .tint(Color("AccentColor"))
        .interactiveDismissDisabled()
    }
}

struct CheckRow: View {
    @Binding var on: Bool
    let text: Text

    var body: some View {
        Button { on.toggle() } label: {
            HStack(alignment: .top, spacing: 12) {
                RoundedRectangle(cornerRadius: 5).strokeBorder(on ? Color("AccentColor") : Color("Muted"), lineWidth: 2)
                    .background(on ? Color("AccentColor") : .clear, in: RoundedRectangle(cornerRadius: 5))
                    .overlay { if on { Ico("check", 16).foregroundStyle(Color("Paper")) } }
                    .frame(width: 22, height: 22)
                text.typo(16, 22).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                Spacer(minLength: 0)
            }
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
