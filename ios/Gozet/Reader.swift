import Foundation
import SwiftSoup

enum Block: Hashable, Codable {
    case para(String)
    case img(String)
}

enum ReadResult: Equatable {
    case text([Block])
    case paywalled
    case unavailable

    var length: Int {
        if case .text(let b) = self { return b.reduce(0) { if case .para(let t) = $1 { return $0 + t.count }; return $0 } }
        return 0
    }
}

/// Android's Reader.kt: the article's own text where the outlet gives it freely. No paywall bypass.
enum Reader {
    private static let paywallLD = Rx(#""isAccessibleForFree"\s*:\s*"?(false|False|FALSE)"?"#)

    static func loadBest(_ a: Article, alternatives: [Article], home: Region) async -> (Article, ReadResult) {
        #if DEBUG
        if StoreDemo.on, let t = StoreDemo.text(a.link) { return (a, .text([.img(t.image)] + t.paragraphs.map(Block.para))) }
        #endif
        var direct: Article? = a
        if GoogleLinks.isGoogle(a.link) {
            if let url = await GoogleLinks.decode(a.link) { direct!.link = url } else { direct = nil }
        }
        var first: ReadResult? = nil
        if let direct { first = await loadOne(direct) }
        if let direct, case .text? = first { return (direct, first!) }
        var others = alternatives.filter { !GoogleLinks.isGoogle($0.link) && $0.link != a.link }
        if first != .paywalled || alternatives.isEmpty {
            others += await sameStory(a, home: home).filter { !GoogleLinks.isGoogle($0.link) && $0.link != a.link }
        }
        for o in Feeds.distinctByLink(others).prefix(6) {
            let r = await loadOne(o)
            if case .text = r { return (o, r) }
        }
        var shown = direct ?? a
        if shown.summary.isEmpty { shown.summary = description(shown.link) }
        return (shown, first ?? .unavailable)
    }

    private static let descriptionLock = NSLock()
    nonisolated(unsafe) private static var descriptions: [String: String] = [:]
    private static func description(_ link: String) -> String { descriptionLock.withLock { descriptions[link] ?? "" } }
    private static func keepDescription(_ link: String, _ d: String) { descriptionLock.withLock { descriptions[link] = d } }

    private static func sameStory(_ a: Article, home: Region) async -> [Article] {
        let pool = (try? await Feeds.fetchLatest(home)) ?? []
        return Breaking.cluster([a] + pool).first { $0.first?.link == a.link }.map { Array($0.dropFirst()) } ?? []
    }

    /// The story's own page only, for the headline's sentence.
    static func original(_ a: Article) async -> ReadResult { GoogleLinks.isGoogle(a.link) ? .unavailable : await loadOne(a) }

    private static func loadOne(_ a: Article) async -> ReadResult {
        if !a.content.isEmpty, let feed = try? SwiftSoup.parse(a.content) {
            if isPaywalled(feed) { return .paywalled }
            let r = ReadResult.text(withLead(blocks(feed), a.image))
            // TRT Haber's feed carries only a teaser there, a few hundred letters long: the page has the whole story.
            if r.length > 900 { return r }
        }
        if let api = SiteArticle.api(a.link), let json = await fetch(api), let html = SiteArticle.html(json), let doc = try? SwiftSoup.parse(html) {
            let r = ReadResult.text(withLead(blocks(doc), a.image))
            if r.length > 200 { return r }
        }
        guard let url = URL(string: a.link), let html = await fetch(url), let doc = try? SwiftSoup.parse(html, a.link) else { return .unavailable }
        if isPaywalled(doc) { return .paywalled }
        if let d = try? doc.select("meta[property=og:description], meta[name=description]").first()?.attr("content")
            .trimmingCharacters(in: .whitespaces), d.count > 40 {
            keepDescription(a.link, d)
        }
        var lead = (try? doc.select("meta[property=og:image]").first()?.absUrl("content")) ?? ""
        if lead.isEmpty { lead = a.image }
        let body = ldBody(doc)
        var b = blocks(doc)
        if let body {
            let key = norm(body)
            let kept = b.filter { if case .para(let t) = $0 { return key.contains(String(norm(t).prefix(60))) }; return true }
            if paraLength(kept) >= body.count / 2 { b = kept }
        }
        let r = ReadResult.text(withLead(b, lead))
        if r.length > 200 && (body == nil || r.length >= body!.count / 2) { return r }
        if let body { return .text(withLead(paragraphs(body), lead)) }
        return r.length > 200 ? r : .unavailable
    }

    static func fetch(_ url: URL) async -> String? {
        if Feeds.offline { return nil }
        var req = URLRequest(url: url, timeoutInterval: 15)
        req.setValue(Feeds.userAgent, forHTTPHeaderField: "User-Agent")
        guard let (data, response) = try? await Feeds.session.data(for: req),
              (response as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        return String(data: data, encoding: .utf8) ?? String(data: data, encoding: .windowsCP1254) ?? String(decoding: data, as: UTF8.self)
    }

    private static func paraLength(_ b: [Block]) -> Int {
        b.reduce(0) { if case .para(let t) = $1 { return $0 + t.count }; return $0 }
    }

    static func isPaywalled(_ doc: Document) -> Bool {
        if let scripts = try? doc.select("script[type=application/ld+json]"),
           scripts.contains(where: { paywallLD.matches($0.data()) }) { return true }
        if let marks = try? doc.select("[itemprop=isAccessibleForFree]"),
           marks.contains(where: { ((try? $0.attr("content")) ?? "").trimmingCharacters(in: .whitespaces).lowercased() == "false" }) { return true }
        if let tiers = try? doc.select("meta[property=article:content_tier], meta[name=article:content_tier]") {
            let locked: Set<String> = ["locked", "metered", "paid", "premium", "subscriber"]
            return tiers.contains { locked.contains(((try? $0.attr("content")) ?? "").trimmingCharacters(in: .whitespaces).lowercased()) }
        }
        return false
    }

    /// Many sites also put the text in their structured data.
    private static func ldBody(_ doc: Document) -> String? {
        func find(_ x: Any) -> String? {
            if let d = x as? [String: Any] {
                if let b = d["articleBody"] as? String, b.count > 200 { return b }
                for v in d.values { if let f = find(v) { return f } }
            } else if let a = x as? [Any] {
                for v in a { if let f = find(v) { return f } }
            }
            return nil
        }
        guard let scripts = try? doc.select("script[type=application/ld+json]") else { return nil }
        for s in scripts {
            let raw = s.data().trimmingCharacters(in: .whitespacesAndNewlines)
            if let obj = try? JSONSerialization.jsonObject(with: Data(raw.utf8), options: [.fragmentsAllowed]), let b = find(obj) {
                return TextTools.unescape(b)
            }
        }
        return nil
    }

    private static func paragraphs(_ text: String) -> [Block] {
        let clean = TextTools.unescape((try? SwiftSoup.parse(text).text()) ?? text)
        let parts = text.components(separatedBy: .newlines).map { TextTools.plain($0) }.filter { !$0.isEmpty }
        let src: [String]
        if parts.count > 1 {
            src = parts
        } else {
            let sentences = Rx(#"(?<=[.!?])\s+"#).split(clean)
            src = stride(from: 0, to: sentences.count, by: 3).map { sentences[$0..<min($0 + 3, sentences.count)].joined(separator: " ") }
        }
        return src.filter { $0.count >= 25 && !Promo.matches($0) }.map { .para($0) }
    }

    private static func withLead(_ blocks: [Block], _ lead: String) -> [Block] {
        let hasImg = blocks.prefix(2).contains { if case .img = $0 { return true }; return false }
        guard lead.hasPrefix("https://"), !hasImg else { return blocks }
        // The lead moves to the top; the same picture further down goes.
        let key = TextTools.pictureKey(lead)
        return [.img(lead)] + blocks.filter { if case .img(let u) = $0 { return TextTools.pictureKey(u) != key }; return true }
    }

    private static func norm(_ t: String) -> String {
        Rx(#"[^\p{L}\p{N}]+"#).replace(t.lowercased(), with: " ").trimmingCharacters(in: .whitespaces)
    }

    private static let junkImg = Rx(
        #"logo|icon|ikon|avatar|author|yazar|profil|badge|rozet|sprite|emoji|button|btn|follow|takip|share|paylas|social|"# +
        #"google|gnews|placeholder|pixel|1x1|spacer|loading|banner|reklam|\bads?\b|app-?store|play-?store"#, ignoreCase: true)
    private static let junk = Rx(
        #"related|recommend|most-?read|popular|trending|\btags?\b|share|social|newsletter|comment|breadcrumb|promo|"# +
        #"outbrain|taboola|sponsor|sidebar|more-news|read-?also|also-?read|ilgili|diger-?haber|cok-?okunan|okunan|etiket|"# +
        #"haber-?listesi|news-?list|son-?dakika-?list|gallery-?list|video-?list"#, ignoreCase: true)
    private static let socialHref = Rx(#"google\.com|news\.google|twitter|x\.com|facebook|instagram|whatsapp|t\.me|linkedin|/yazar|/author"#, ignoreCase: true)
    private static let badSuffix = Rx(#"\.(svg|gif|ico)(\?|$)"#, ignoreCase: true)

    private static func imageURL(_ e: Element) -> String? {
        let url = ["src", "data-src", "data-lazy-src", "data-original"].lazy.map { a -> String in
            let abs = (try? e.absUrl(a)) ?? ""
            return abs.isEmpty ? ((try? e.attr(a)) ?? "") : abs
        }.first { $0.hasPrefix("https://") }
        guard let url, !badSuffix.matches(url) else { return nil }
        let path = url.components(separatedBy: "://").last.flatMap { $0.split(separator: "/", maxSplits: 1).last.map(String.init) } ?? ""
        if junkImg.matches(path) { return nil }
        var p: Element? = e
        for _ in 0..<4 {
            guard let el = p else { break }
            let names = ((try? el.className()) ?? "") + " " + el.id() + " " + ((try? el.attr("alt")) ?? "") + " " + ((try? el.attr("title")) ?? "")
            if junkImg.matches(names) { return nil }
            if el.tagName() == "a", let h = try? el.absUrl("href"), !h.isEmpty, socialHref.matches(h) { return nil }
            p = el.parent()
        }
        let w = Int((try? e.attr("width")) ?? "")
        let h = Int((try? e.attr("height")) ?? "")
        if let w, w < 200 { return nil }
        if let h, h < 150 { return nil }
        if let w, let h, w < 500, abs(w - h) < w / 8 { return nil }
        return url
    }

    private static func linkShare(_ e: Element) -> Double {
        let all = ((try? e.text()) ?? "").count
        guard all > 0 else { return 0 }
        let links = ((try? e.select("a").array()) ?? []).reduce(0) { $0 + (((try? $1.text()) ?? "").count) }
        return Double(links) / Double(all)
    }

    private static func trimTail(_ out: [Block]) -> [Block] {
        var end = out.count
        while end > 1 {
            switch out[end - 1] {
            case .img: end -= 1; continue
            case .para(let raw):
                let t = raw.trimmingCharacters(in: .whitespaces)
                let headline = t.count < 160 && (t.hasSuffix("...") || t.hasSuffix("…") || !".!?\"”’»)".contains(t.last ?? "."))
                if !headline { return Array(out.prefix(end)) }
                end -= 1
            }
        }
        return Array(out.prefix(end))
    }

    /// BBC puts picture credits, bylines and dates among the paragraphs.
    private static let credit = Rx(#"^(?:Kaynak, |Yazan, |Yayın tarihi |Fotoğraf altı yazısı, |Image source, |Image caption, |Published \d)"#)

    private static func blocks(_ doc: Document) -> [Block] {
        _ = try? doc.select("script, style, noscript, nav, header, footer, aside, figcaption, form, iframe, button").remove()
        if let named = try? doc.select("[class], [id]") {
            for e in named.array() {
                let n = ((try? e.className()) ?? "") + " " + e.id()
                if junk.matches(n) && e.tagName() != "body" && e.tagName() != "article" && linkShare(e) >= 0.35 { _ = try? e.remove() }
            }
        }
        let body = doc.body()
        guard let root = (try? doc.select("article").first()) ?? (try? doc.select("[itemprop=articleBody]").first()) ?? body else { return [] }
        func collect(_ r: Element) -> [Block] {
            var seen = Set<String>()
            var pictures = 0
            return ((try? r.select("p, h2, h3, li, img").array()) ?? []).compactMap { e in
                if e.tagName() == "img" {
                    guard pictures < 8, let u = imageURL(e), seen.insert(TextTools.pictureKey(u)).inserted else { return nil }
                    pictures += 1
                    return .img(u)
                }
                let t = ((try? e.text()) ?? "").trimmingCharacters(in: .whitespaces)
                guard t.count >= 25, linkShare(e) < 0.6, !(t.count < 160 && credit.matches(t)), !Promo.matches(t), seen.insert(t).inserted else { return nil }
                return .para(t)
            }
        }
        let out = collect(root)
        if paraLength(out) < 400, let body, root !== body { return trimTail(collect(body)) }
        return trimTail(out)
    }
}
