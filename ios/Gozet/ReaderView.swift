import AVFoundation
import NaturalLanguage
import SafariServices
import SwiftUI

/// The page and text colours of the story screen; "app" follows the theme.
struct ReaderColors {
    var page: Color? = nil
    var ink = Color("Ink")
    var muted = Color("Muted")
    var line = Color("Line")

    init(_ t: ReaderTheme) {
        switch t {
        case .app: break
        case .paper:
            page = Color(red: 0xF4 / 255, green: 0xEC / 255, blue: 0xD8 / 255)
            ink = Color(red: 0x3B / 255, green: 0x2F / 255, blue: 0x2F / 255)
            muted = ink.opacity(0.82)
            line = ink.opacity(0.18)
        case .dark: page = Color("Paper")
        case .black: page = .black
        }
    }
}

struct ReaderView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    let story: Story
    /// Saved stories always open here, also when stories normally open in the browser.
    var here = false

    @State private var shown: Article?
    @State private var result: ReadResult?
    @State private var safari: URL?
    @State private var opened = Date()
    @StateObject private var speech = Speech()
    @StateObject private var summary = StorySummary()
    /// Follow the phone's own text size, then the app's setting on top.
    @ScaledMetric(relativeTo: .body) private var titleSize = 25.5
    @ScaledMetric(relativeTo: .body) private var bodySize = 17.0

    private var article: Article { shown ?? story.lead }
    private var scale: Double { model.settings.textScale }
    private var colors: ReaderColors { ReaderColors(model.settings.readerTheme) }
    private var serif: Bool { model.settings.readerSerif }

    var body: some View {
        BarScreen(fill: Color.clear, room: StoryRow.room) {
            VStack(spacing: 0) {
                topRow
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        headline
                        meta.padding(.top, 10)
                        if let shown, shown.link != story.lead.link, !shown.source.isEmpty,
                           Gundem.sourceKey(shown) != Gundem.sourceKey(story.lead) {
                            Text(String(format: NSLocalizedString("reader.alternative", comment: ""), story.lead.source, shown.source))
                                .typo(13, 18)
                                .foregroundStyle(colors.muted)
                                .padding(.top, 10)
                        }
                        content.padding(.top, 14)
                    }
                    .padding(.horizontal, 20)
                    .padding(.bottom, 28)
                    .frame(maxWidth: 720, alignment: .leading)
                    .frame(maxWidth: .infinity)
                }
            }
        } bar: {
            bottomRow
        }
        .background { page.ignoresSafeArea() }
        .toolbar(.hidden, for: .navigationBar)
        .sheet(item: $safari) { SafariView(url: $0).ignoresSafeArea() }
        .task(id: story.id) { await load() }
        .task(id: summary.open && !paragraphs.isEmpty) {
            guard summary.open, let shown else { return }
            await summary.load(shown, from: story.lead, paragraphs, in: SummaryLanguage(rawValue: model.settings.summaryLanguage) ?? .original)
        }
        .onAppear {
            opened = Date()
            #if DEBUG
            if ProcessInfo.processInfo.arguments.contains("-summary") { summary.open = true }
            #endif
        }
        .onDisappear {
            speech.stop()
            let seconds = Date().timeIntervalSince(opened)
            if seconds >= 40 { model.record(story.lead, .read) } else if seconds < 5, !model.path.contains(.story(story, here: here)) {
                // Left at once, not just an outlet's page opened over it.
                model.record(story.lead, .backOut)
            }
        }
    }

    @ViewBuilder private var page: some View { if let p = colors.page { p } else { PageBackground() } }

    // MARK: Rows above and below

    private var topRow: some View {
        HStack(spacing: 0) {
            button("back", "common.back") { dismiss() }.accessibilityIdentifier("back")
            Spacer()
            if case .text = result {
                button(speech.speaking ? "stop" : "listen", speech.speaking ? "reader.stop" : "reader.listen") {
                    if !speech.speaking { model.record(story.lead, Interests.Signal.listen) }
                    speech.toggle(title: article.title, paragraphs: paragraphs)
                }
            }
            Button { model.sheet = .reading } label: {
                Text(verbatim: "Aa").font(.inter(18, .semibold)).frame(width: 52, height: 48).contentShape(Rectangle())
            }
            .accessibilityLabel(Text("reader.settings"))
            .accessibilityIdentifier("reading")
            Button { openSite() } label: { icon("external") }
                .accessibilityLabel(Text(siteLabel))
                .accessibilityIdentifier("site")
            button("dots", "common.more") { model.sheet = .more(story.with(article)) }.accessibilityIdentifier("more")
        }
        .buttonStyle(.plain)
        .foregroundStyle(colors.ink)
        // The arrow and the dots end on the text's own edges.
        .padding(.leading, 3)
        .padding(.trailing, 4)
        .frame(height: 50)
    }

    private func button(_ name: String, _ label: LocalizedStringKey, action: @escaping () -> Void) -> some View {
        Button(action: action) { icon(name) }.accessibilityLabel(Text(label))
    }

    private func icon(_ name: String) -> some View {
        Ico(name, 26).frame(width: 52, height: 48).contentShape(Rectangle())
    }

    private var bottomRow: some View {
        let rating = model.interests.rating(story.lead)
        let saved = model.isSaved(story.lead)
        return HStack(spacing: 0) {
            if model.settings.personalize {
                cell("rate.more", on: rating == .more) { Image(rating == .more ? "MoreFilled" : "More").resizable() } action: { model.rate(story.lead, .more) }
                cell("rate.less", on: rating == .less) { Image(rating == .less ? "LessFilled" : "Less").resizable() } action: { model.rate(story.lead, .less) }
            }
            cell("saved.save", on: saved) {
                Ico(saved ? "saved" : "save")
            } action: { model.toggleSaved(story) }
            cell("common.share", on: false) {
                Ico("share")
            } action: { model.share(story.with(article).lead) }
        }
        .buttonStyle(.plain)
        .padding(.horizontal, 8)
        .frame(minHeight: StoryRow.height)
        .overlay(alignment: .top) { Rectangle().fill(colors.line).frame(height: 1) }
    }

    private func cell(_ name: LocalizedStringKey, on: Bool, @ViewBuilder icon: () -> some View, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 0) {
                icon().frame(width: 24, height: 24).foregroundStyle(on ? Color("AccentColor") : colors.ink)
                BarName(name: name, on: on).foregroundStyle(on ? Color("AccentColor") : colors.muted).padding(.top, StoryRow.gap)
            }
            .padding(.top, StoryRow.top)
            .frame(maxWidth: .infinity)
            .frame(minHeight: StoryRow.height, alignment: .top)
            .contentShape(Rectangle())
        }
        .accessibilityAddTraits(on ? .isSelected : [])
    }

    private var siteLabel: String {
        let name = article.source
        return name.isEmpty ? NSLocalizedString("reader.site", comment: "") : String(format: NSLocalizedString("reader.open_site", comment: ""), name)
    }

    private func openSite() { safari = URL(string: article.link) }

    // MARK: The story

    private var headline: some View {
        let size = titleSize * scale
        return Text(verbatim: story.lead.title.isEmpty ? article.title : story.lead.title)
            .modifier(StoryText(size: size, serif: serif, weight: .bold, line: 33 / 25.5))
            .tracking(-0.008 * size)
            .foregroundStyle(colors.ink)
            .textSelection(.enabled)
            .accessibilityAddTraits(.isHeader)
            .padding(.top, 8)
    }

    private var facts: String {
        var parts: [String] = []
        if story.lead.time > 0 { parts.append(shortAgo(story.lead.time)) }
        if case .text(let b) = result {
            let words = b.reduce(0) { if case .para(let t) = $1 { return $0 + t.split(separator: " ").count }; return $0 }
            parts.append(String(format: NSLocalizedString("reader.minutes", comment: ""), max(1, words / 200)))
        }
        return parts.joined(separator: " · ")
    }

    private var meta: some View {
        OutletLine(article: article.source.isEmpty ? story.lead : article, more: story.outletCount - 1, large: true, facts: facts,
                   muted: colors.muted) { model.sheet = .outlets(story) }
    }

    private func paragraph(_ t: String) -> some View {
        let size = bodySize * scale
        return Text(verbatim: t)
            .modifier(StoryText(size: size, serif: serif))
            .foregroundStyle(colors.ink)
            .textSelection(.enabled)
    }

    private var paragraphs: [String] {
        guard case .text(let blocks) = result else { return [] }
        return blocks.compactMap { if case .para(let t) = $0 { t } else { nil } }
    }

    @ViewBuilder private var summaryBox: some View {
        if model.settings.aiSummary {
            SummaryBox(summary: summary, colors: colors, size: max(14, bodySize * scale * 15 / 17), serif: serif)
        }
    }

    @ViewBuilder private var content: some View {
        switch result {
        case nil:
            VStack(alignment: .leading, spacing: 12) {
                ForEach(0..<6, id: \.self) { i in
                    RoundedRectangle(cornerRadius: 4).frame(height: 14).frame(maxWidth: i % 3 == 2 ? 220 : .infinity)
                }
            }
            .foregroundStyle(colors.ink.opacity(0.07))
            .accessibilityElement()
            .accessibilityLabel(Text("feed.loading"))
        case .text(let blocks)?:
            let seen = model.settings.readerTextOnly ? blocks.filter { if case .para = $0 { true } else { false } } : blocks
            // The summary is under the picture the text starts with, else above the text.
            let after = seen.prefix(2).firstIndex { if case .img = $0 { true } else { false } }
            VStack(alignment: .leading, spacing: 16) {
                if after == nil { summaryBox }
                ForEach(Array(seen.enumerated()), id: \.offset) { i, b in
                    switch b {
                    case .para(let t): paragraph(t)
                    case .img(let u): StoryPicture(url: u)
                    }
                    if i == after { summaryBox }
                }
            }
        case .paywalled?, .unavailable?:
            VStack(alignment: .leading, spacing: 16) {
                if !article.summary.isEmpty { paragraph(article.summary) }
                Text(result == .paywalled ? LocalizedStringKey("reader.paywall") : LocalizedStringKey("reader.unavailable"))
                    .typo(14.5, 21)
                    .foregroundStyle(colors.muted)
                Button { openSite() } label: {
                    HStack(spacing: 10) { Ico("external", 22); Text(siteLabel).lineLimit(1) }.frame(maxWidth: .infinity)
                }
                .buttonStyle(InkButton())
            }
        }
    }

    private func load() async {
        let browser = model.settings.openInBrowser && !here
        if browser, !GoogleLinks.isGoogle(story.lead.link) { safari = URL(string: story.lead.link) }
        let (a, r): (Article, ReadResult)
        if let kept = TextCache.get(story.lead.link) {
            (a, r) = kept
        } else {
            (a, r) = await Reader.loadBest(story.lead, alternatives: Array(story.items.dropFirst()), home: .turkiye)
            if case .text(let blocks) = r { TextCache.put(story.lead.link, shown: a, blocks) }
        }
        shown = a
        result = r
        if browser, safari == nil, GoogleLinks.isGoogle(story.lead.link) { safari = URL(string: a.link) }
    }
}

/// A picture in the text, at its own shape. Without a connection the text stands alone, with no grey boxes.
private struct StoryPicture: View {
    let url: String
    @State private var image: UIImage?
    @State private var failed = false

    init(url: String) {
        self.url = url
        _image = State(initialValue: Pictures.ready(url, 1200))
    }

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFit()
            } else if !failed {
                Color("Card").aspectRatio(16 / 9, contentMode: .fit)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .accessibilityHidden(true)
        .task {
            guard image == nil else { return }
            image = await Pictures.load(url, 1200)
            failed = image == nil
        }
    }
}

private extension Story {
    /// The story as shown: a Google News link gives way to the outlet's own address for sharing.
    func with(_ shown: Article) -> Story {
        var s = self
        if GoogleLinks.isGoogle(lead.link) || lead.title.isEmpty { s.items[0].link = shown.link }
        if lead.title.isEmpty { s.items[0].title = shown.title }
        return s
    }
}

extension URL: @retroactive Identifiable {
    public var id: String { absoluteString }
}

struct SafariView: UIViewControllerRepresentable {
    let url: URL

    func makeUIViewController(context: Context) -> SFSafariViewController {
        let c = SFSafariViewController(url: url)
        c.preferredControlTintColor = UIColor(named: "AccentColor")
        return c
    }

    func updateUIViewController(_ c: SFSafariViewController, context: Context) {}
}

/// Listening uses the phone's own voice (free, on the device). Android's yazgı model is not ported yet.
@MainActor
final class Speech: NSObject, ObservableObject, AVSpeechSynthesizerDelegate {
    @Published var speaking = false
    private let synth = AVSpeechSynthesizer()

    override init() {
        super.init()
        synth.delegate = self
    }

    func toggle(title: String, paragraphs: [String]) {
        if speaking { stop(); return }
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
        try? AVAudioSession.sharedInstance().setActive(true)
        // World stories can be in another language.
        let text = NLLanguageRecognizer.dominantLanguage(for: ([title] + paragraphs.prefix(3)).joined(separator: " "))?.rawValue ?? "tr"
        let voice = AVSpeechSynthesisVoice(language: text == "tr" ? "tr-TR" : text) ?? AVSpeechSynthesisVoice(language: "tr-TR")
        for part in [title] + paragraphs {
            let u = AVSpeechUtterance(string: part)
            u.voice = voice
            u.postUtteranceDelay = 0.25
            synth.speak(u)
        }
        speaking = true
    }

    func stop() {
        synth.stopSpeaking(at: .immediate)
        speaking = false
    }

    nonisolated func speechSynthesizer(_ s: AVSpeechSynthesizer, didFinish u: AVSpeechUtterance) {
        Task { @MainActor in if !self.synth.isSpeaking { self.speaking = false } }
    }
}
