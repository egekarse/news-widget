import AVFoundation
import SafariServices
import SwiftUI

struct ReaderView: View {
    @EnvironmentObject private var model: AppModel
    let story: Story
    let home: Region

    @State private var shown: Article?
    @State private var result: ReadResult?
    @State private var safari: URL?
    @StateObject private var speech = Speech()
    /// Follow the phone's own text size, then the app's setting on top.
    @ScaledMetric(relativeTo: .title) private var titleSize = 26.0
    @ScaledMetric(relativeTo: .body) private var bodySize = 18.0

    private var article: Article { shown ?? story.lead }
    private var scale: Double { model.settings.textScale }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text(story.lead.title.isEmpty ? article.title : story.lead.title)
                    .font(.system(size: titleSize * scale, weight: .bold, design: .serif))
                    .foregroundStyle(Color("Ink"))
                    .textSelection(.enabled)
                meta
                if let shown, shown.link != story.lead.link, !shown.source.isEmpty,
                   Gundem.sourceKey(shown) != Gundem.sourceKey(story.lead) {
                    Text(String(format: NSLocalizedString("reader.alternative", comment: ""), story.lead.source, shown.source))
                        .font(.footnote)
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color("AccentColor").opacity(0.1), in: RoundedRectangle(cornerRadius: 8))
                }
                content
                if story.items.count > 1 { others }
            }
            .padding(20)
            .frame(maxWidth: 720, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
        .background(Color("Paper").ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                if case .text(let blocks) = result {
                    Button {
                        speech.toggle(title: article.title, paragraphs: blocks.compactMap { if case .para(let t) = $0 { return t }; return nil }, language: home.params.lang)
                    } label: { Image(systemName: speech.speaking ? "stop.circle" : "headphones") }
                        .accessibilityLabel(Text(speech.speaking ? LocalizedStringKey("reader.stop") : LocalizedStringKey("reader.listen")))
                }
                Button { safari = URL(string: article.link) } label: { Image(systemName: "safari") }
                    .accessibilityLabel(Text("reader.open_site"))
                Menu {
                    Picker("reader.text_size", selection: $model.settings.textScale) {
                        Text("size.small").tag(0.88)
                        Text("size.normal").tag(1.0)
                        Text("size.large").tag(1.15)
                        Text("size.huge").tag(1.3)
                    }
                } label: { Image(systemName: "textformat.size") }
                    .accessibilityLabel(Text("reader.text_size"))
                if let url = URL(string: article.link) {
                    ShareLink(item: url, subject: Text(article.title)) { Image(systemName: "square.and.arrow.up") }
                }
            }
        }
        .sheet(item: $safari) { SafariView(url: $0).ignoresSafeArea() }
        .task(id: story.id) {
            if model.settings.openInBrowser, !GoogleLinks.isGoogle(story.lead.link) {
                safari = URL(string: story.lead.link)
            }
            let (a, r) = await Reader.loadBest(story.lead, alternatives: Array(story.items.dropFirst()), home: home)
            shown = a
            result = r
            if model.settings.openInBrowser, safari == nil, GoogleLinks.isGoogle(story.lead.link) { safari = URL(string: a.link) }
        }
        .onDisappear { speech.stop() }
    }

    private var meta: some View {
        HStack(spacing: 6) {
            Text(article.source.isEmpty ? story.lead.source : article.source).fontWeight(.semibold)
            if story.lead.time > 0 { Text("·"); Text(timeAgo(story.lead.time)) }
            if case .text(let b) = result {
                let words = b.reduce(0) { if case .para(let t) = $1 { return $0 + t.split(separator: " ").count }; return $0 }
                Text("·")
                Text(String(format: NSLocalizedString("reader.minutes", comment: ""), max(1, words / 200)))
            }
        }
        .font(.footnote)
        .foregroundStyle(Color("Ink").opacity(0.65))
    }

    @ViewBuilder private var content: some View {
        switch result {
        case nil:
            VStack(alignment: .leading, spacing: 10) {
                ForEach(0..<6, id: \.self) { i in
                    RoundedRectangle(cornerRadius: 4).frame(height: 14).frame(maxWidth: i % 3 == 2 ? 220 : .infinity)
                }
            }
            .foregroundStyle(Color("Ink").opacity(0.07))
            .accessibilityLabel(Text("feed.loading"))
        case .text(let blocks)?:
            ForEach(Array(blocks.enumerated()), id: \.offset) { _, b in
                switch b {
                case .para(let t):
                    Text(t)
                        .font(.system(size: bodySize * scale, design: .serif))
                        .lineSpacing(5)
                        .foregroundStyle(Color("Ink"))
                        .textSelection(.enabled)
                case .img(let u):
                    AsyncImage(url: URL(string: u)) { phase in
                        if let image = phase.image { image.resizable().scaledToFit() } else { Color("Ink").opacity(0.06).frame(height: 180) }
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                    .accessibilityHidden(true)
                }
            }
        case .paywalled?, .unavailable?:
            VStack(alignment: .leading, spacing: 14) {
                if !article.summary.isEmpty {
                    Text(article.summary).font(.system(size: bodySize * scale, design: .serif)).foregroundStyle(Color("Ink"))
                }
                Text(result == .paywalled ? LocalizedStringKey("reader.paywall") : LocalizedStringKey("reader.unavailable"))
                    .font(.callout)
                    .foregroundStyle(Color("Ink").opacity(0.7))
                Button { safari = URL(string: article.link) } label: {
                    Label("reader.open_site", systemImage: "safari").frame(maxWidth: .infinity)
                }
                .buttonStyle(InkButton())
            }
        }
    }

    private var others: some View {
        VStack(alignment: .leading, spacing: 10) {
            Divider().padding(.vertical, 8)
            Text("reader.other_outlets").font(.headline).foregroundStyle(Color("Ink"))
            ForEach(story.items.dropFirst(), id: \.link) { a in
                Button { safari = URL(string: a.link) } label: {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(a.title).font(.subheadline.weight(.semibold)).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                        Text(a.source).font(.caption).foregroundStyle(Color("Ink").opacity(0.6))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .frame(minHeight: 44)
                }
                .buttonStyle(.plain)
            }
        }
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

    func toggle(title: String, paragraphs: [String], language: String) {
        if speaking { stop(); return }
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
        try? AVAudioSession.sharedInstance().setActive(true)
        let voice = AVSpeechSynthesisVoice(language: language == "tr" ? "tr-TR" : language)
        for text in [title] + paragraphs {
            let u = AVSpeechUtterance(string: text)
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
