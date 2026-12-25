import SwiftUI
import WebKit

/// Keeps the lists of AdBlockRules on the phone, built once and refreshed every week.
@MainActor
enum AdBlock {
    private static let sources = ["https://easylist.to/easylist/easylist.txt", "https://easylist.to/easylist/easyprivacy.txt",
                                  "https://filters.adtidy.org/extension/ublock/filters/13.txt"]
    private static let countKey = "adblock.parts", dateKey = "adblock.updated"
    private static var ready: [WKContentRuleList]?
    private static var updating: Task<Void, Never>?

    static func lists() async -> [WKContentRuleList] {
        if let ready { return ready }
        var found: [WKContentRuleList] = []
        for i in 0..<UserDefaults.standard.integer(forKey: countKey) {
            if let l = try? await WKContentRuleListStore.default()?.contentRuleList(forIdentifier: "ads-\(i)") { found.append(l) }
        }
        if !found.isEmpty { ready = found }
        return found
    }

    /// The old ones stay when a download fails. Only the first download may use mobile data.
    static func refresh() async {
        if let updating { return await updating.value }
        let have = await !lists().isEmpty
        let last = UserDefaults.standard.object(forKey: dateKey) as? Date ?? .distantPast
        guard !have || Date().timeIntervalSince(last) > 7 * 86400 else { return }
        let work = Task {
            let began = Date()
            var texts: [String] = []
            for s in sources { if let t = await download(s, mobile: !have) { texts.append(t) } }
            guard !texts.isEmpty else { return }
            let all = texts
            let (parts, count) = await Task.detached(priority: .utility) { () -> ([String], Int) in
                var rules = AdBlockRules()
                all.forEach { rules.read($0) }
                return (rules.hosts.isEmpty ? [] : rules.parts(), rules.hosts.count)
            }.value
            var made: [WKContentRuleList] = []
            for p in parts {
                if let l = try? await WKContentRuleListStore.default()?.compileContentRuleList(forIdentifier: "ads-\(made.count)", encodedContentRuleList: p) { made.append(l) }
            }
            guard !made.isEmpty else { return }
            ready = made
            UserDefaults.standard.set(made.count, forKey: countKey)
            UserDefaults.standard.set(Date(), forKey: dateKey)
            #if DEBUG && targetEnvironment(simulator)
            let line = "ad blocker: \(texts.count) lists, \(count) hosts, \(made.count) of \(parts.count) parts, \(Int(Date().timeIntervalSince(began))) s"
            try? line.write(toFile: "/tmp/shots/adblock.txt", atomically: true, encoding: .utf8)
            #endif
        }
        updating = work
        await work.value
        updating = nil
    }

    private static func download(_ address: String, mobile: Bool) async -> String? {
        guard let url = URL(string: address) else { return nil }
        var r = URLRequest(url: url, timeoutInterval: 30)
        r.allowsExpensiveNetworkAccess = mobile
        r.setValue("Mozilla/5.0 (iPhone) Gozet", forHTTPHeaderField: "User-Agent")
        guard let (data, response) = try? await URLSession.shared.data(for: r), (response as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        return String(decoding: data, as: UTF8.self)
    }
}

/// One page of Gözet's own browser.
@MainActor
final class SitePage: NSObject, ObservableObject, WKNavigationDelegate, WKUIDelegate {
    /// The page on screen, for the swipe that goes back.
    private(set) static weak var front: WKWebView?

    @Published private(set) var title = ""
    @Published private(set) var url: URL?
    @Published private(set) var progress = 0.0
    @Published private(set) var loading = true
    @Published private(set) var failed = false
    /// The first page has been drawn once.
    @Published private(set) var shown = false
    /// The reader went on to another page of the site.
    @Published private(set) var moved = false

    let web: WKWebView
    private var watches: [NSKeyValueObservation] = []
    private var start: URL?
    private var blocks = false

    override init() {
        let c = WKWebViewConfiguration()
        c.allowsInlineMediaPlayback = true
        c.mediaTypesRequiringUserActionForPlayback = .all
        web = WKWebView(frame: .zero, configuration: c)
        super.init()
        web.navigationDelegate = self
        web.uiDelegate = self
        web.allowsBackForwardNavigationGestures = true
        web.isOpaque = false
        web.backgroundColor = .clear
        watches = [
            web.observe(\.title) { [weak self] w, _ in MainActor.assumeIsolated { self?.title = w.title ?? "" } },
            web.observe(\.url) { [weak self] w, _ in MainActor.assumeIsolated { if let u = w.url { self?.url = u } } },
            web.observe(\.estimatedProgress) { [weak self] w, _ in MainActor.assumeIsolated { self?.progress = w.estimatedProgress } },
            web.observe(\.isLoading) { [weak self] w, _ in MainActor.assumeIsolated { self?.loading = w.isLoading } },
        ]
    }

    func open(_ link: String, blockAds: Bool) async {
        guard start == nil, var parts = URLComponents(string: link) else { return }
        // Sites answer over a safe connection, and iOS opens no other.
        if parts.scheme?.lowercased() == "http" { parts.scheme = "https" }
        start = parts.url
        url = start
        blocks = blockAds
        if blockAds { await add() }
        load()
        // Never holds up the page: the lists of a first time come to the next page.
        if blockAds {
            let had = await !AdBlock.lists().isEmpty
            await AdBlock.refresh()
            if !had { await add() }
        }
    }

    private func add() async { for l in await AdBlock.lists() { web.configuration.userContentController.add(l) } }

    func load() {
        failed = false
        if let start { web.load(URLRequest(url: start)) }
    }

    func reload() { if failed || web.url == nil { load() } else { web.reload() } }

    func appear() { Self.front = web }
    func leave() { if Self.front === web { Self.front = nil } }

    func webView(_ w: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
        guard let u = action.request.url, let scheme = u.scheme?.lowercased() else { return .cancel }
        if ["http", "https", "about", "blob", "data"].contains(scheme) { return .allow }
        // Only a tap in the page itself can hand off to another app.
        if action.navigationType == .linkActivated, action.sourceFrame.isMainFrame, ["mailto", "tel", "sms", "maps", "itms-apps", "itms-appss"].contains(scheme) {
            _ = await UIApplication.shared.open(u)
        }
        return .cancel
    }

    func webView(_ w: WKWebView, didCommit n: WKNavigation!) { failed = false }

    func webView(_ w: WKWebView, didFinish n: WKNavigation!) {
        if shown { moved = w.backForwardList.backItem != nil } else { shown = true }
    }

    func webView(_ w: WKWebView, didFailProvisionalNavigation n: WKNavigation!, withError e: Error) {
        let e = e as NSError
        // Another page was asked for, or a file that isn't a page.
        if e.code == NSURLErrorCancelled || e.domain == "WebKitErrorDomain" { return }
        failed = true
    }

    func webViewWebContentProcessDidTerminate(_ w: WKWebView) { w.reload() }

    /// Links that ask for a new window open here.
    func webView(_ w: WKWebView, createWebViewWith c: WKWebViewConfiguration, for a: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if a.targetFrame == nil, let u = a.request.url, ["http", "https"].contains(u.scheme?.lowercased() ?? "") { w.load(URLRequest(url: u)) }
        return nil
    }
}

private struct WebHost: UIViewRepresentable {
    let page: SitePage
    func makeUIView(context: Context) -> WKWebView { page.web }
    func updateUIView(_ v: WKWebView, context: Context) {}
}

/// The outlet's own page inside Gözet: close, its name and address, the reader, refresh, share, the phone's browser.
struct SiteView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    let story: Story
    let link: String
    @StateObject private var page = SitePage()
    @StateObject private var summary = StorySummary()
    @State private var paragraphs: [String]?
    @State private var boxHeight: CGFloat = 46

    private var host: String {
        let h = page.url?.host() ?? URL(string: link)?.host() ?? ""
        return h.hasPrefix("www.") ? String(h.dropFirst(4)) : h
    }
    private var current: URL? { page.moved ? page.url : URL(string: link) }

    var body: some View {
        VStack(spacing: 0) {
            bar
            Rectangle().fill(Color("Line")).frame(height: 1)
                .overlay(alignment: .leading) {
                    if page.loading && !page.failed {
                        GeometryReader { g in Color("AccentColor").frame(width: g.size.width * max(0.05, page.progress)) }.frame(height: 2)
                            .animation(.easeOut(duration: 0.2), value: page.progress)
                    }
                }
            if model.settings.aiSummary, page.shown, !page.moved {
                // A long summary scrolls on its own, so the page keeps most of the screen.
                let room = UIScreen.main.bounds.height * 0.42
                ScrollView {
                    box.background(GeometryReader { g in Color.clear.onChange(of: g.size.height, initial: true) { _, h in boxHeight = h } })
                }
                .scrollDisabled(boxHeight <= room)
                .frame(height: min(boxHeight, room))
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
            }
            if page.failed {
                EmptyNote(icon: "refresh", title: "link_unavailable", detail: "feed.failed.detail") { page.reload() }
                Spacer(minLength: 0)
            } else {
                WebHost(page: page)
            }
            NowPlayingBar()
        }
        .background(PageBackground().ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .task { await page.open(link, blockAds: model.settings.adBlock) }
        .task(id: summary.open) { await summarize() }
        .onAppear { page.appear() }
        .onDisappear { page.leave() }
    }

    private var box: some View { SummaryBox(summary: summary, colors: ReaderColors(.app), size: 15, serif: model.settings.readerSerif) }

    /// From the story's public text, as the reader gets it. Nothing from the page itself goes anywhere.
    private func summarize() async {
        guard summary.open else { return }
        var lead = story.lead
        // A Google News address has led to the outlet's own page by now.
        if GoogleLinks.isGoogle(lead.link), let u = page.url, !GoogleLinks.isGoogle(u.absoluteString) { lead.link = u.absoluteString }
        if paragraphs == nil {
            let kept = TextCache.get(story.lead.link)?.1
            let result: ReadResult = if let kept { kept } else { await Reader.original(lead) }
            if Task.isCancelled { return }
            if case .text(let blocks) = result { paragraphs = blocks.compactMap { if case .para(let t) = $0 { t } else { nil } } }
        }
        guard let paragraphs, !paragraphs.isEmpty else { return summary.fail() }
        await summary.load(lead, from: story.lead, paragraphs, in: SummaryLanguage(rawValue: model.settings.summaryLanguage) ?? .original)
    }

    private var bar: some View {
        HStack(spacing: 0) {
            button("close", "done_legal") { dismiss() }.accessibilityIdentifier("back")
            VStack(alignment: .leading, spacing: 0) {
                Text(verbatim: page.title.isEmpty ? host : page.title).typo(14.5, 19, .semibold).foregroundStyle(Color("Ink"))
                Text(verbatim: host).typo(12, 16).foregroundStyle(Color("Muted")).accessibilityIdentifier("site-host")
            }
            .lineLimit(1)
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityElement(children: .contain)
            Button(action: read) { Text(verbatim: "Aa").font(.inter(17, .semibold)).frame(width: 44, height: 48).contentShape(Rectangle()) }
                .accessibilityLabel(Text("open_reader"))
                .accessibilityIdentifier("site-reader")
            button("refresh", "refresh") { page.reload() }
            button("share", "common.share") {
                guard let u = page.url ?? current else { return }
                ShareSheet.present([u]) { if !page.moved { model.record(story.lead, .share) } }
            }
            button("external", "open_browser") {
                guard let u = page.url ?? current else { return }
                UIApplication.shared.open(u) { ok in if !ok { model.say("link_unavailable") } }
            }
        }
        .buttonStyle(.plain)
        .foregroundStyle(Color("Ink"))
        .padding(.leading, 2)
        .padding(.trailing, 4)
        .frame(height: 50)
    }

    private func button(_ icon: String, _ label: LocalizedStringKey, action: @escaping () -> Void) -> some View {
        Button(action: action) { Ico(icon, 23).frame(width: 44, height: 48).contentShape(Rectangle()) }.accessibilityLabel(Text(label))
    }

    /// The same story in Gözet's reader, or the page the reader went on to.
    private func read() {
        if page.moved, let u = page.url {
            let a = Article(title: page.title, link: u.absoluteString, source: host, time: 0)
            model.path.append(.story(Story(items: [a]), here: true))
        } else if case .story(let s, _)? = model.path.dropLast().last, s.id == story.id || s.lead.link == story.lead.link {
            dismiss()
        } else {
            model.path = Array(model.path.dropLast()) + [.story(story, here: true)]
        }
    }
}
