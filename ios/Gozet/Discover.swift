import Foundation
import SwiftSoup

extension Feeds {
    /// Finds a news feed for a website the reader typed (Feeds.kt discover): the feed the site itself points to,
    /// a usual feed address, or else Google News for that site. Nil when nothing has stories.
    static func discover(_ input: String, _ r: Region) async -> Publisher? {
        guard let host = typedHost(input) else { return nil }
        var name = host
        var found: [String] = []
        for base in ["https://\(host)", "https://www.\(host)"] {
            guard let url = URL(string: base), let html = await Reader.fetch(url), let doc = try? SwiftSoup.parse(html, base + "/") else { continue }
            let page = siteFeeds(doc)
            found = page.feeds
            if let n = page.name { name = n }
            break
        }
        if found.isEmpty { found = ["/feed", "/rss", "/rss.xml", "/feed.xml", "/index.xml", "/atom.xml"].map { "https://\(host)\($0)" } }
        for u in found.prefix(6) {
            if let data = try? await get(u), !FeedParser.parse(data, google: false, limit: 5).isEmpty { return Publisher(name: name, url: u) }
        }
        let g = googleURL(r, Topic(id: "k:site", keyword: "site:" + host))
        if let data = try? await get(g), !FeedParser.parse(data, google: true, limit: 5).isEmpty { return Publisher(name: name, url: g) }
        return nil
    }

    /// Feeds the page announces and the site's own name. iOS only opens secure addresses.
    static func siteFeeds(_ doc: Document) -> (feeds: [String], name: String?) {
        let links = ((try? doc.select("link[rel=alternate][type*=rss], link[rel=alternate][type*=atom]").array()) ?? [])
            .compactMap { try? $0.absUrl("href") }
            .map { $0.hasPrefix("http://") ? "https://" + $0.dropFirst(7) : $0 }
            .filter { $0.hasPrefix("https://") }
        var seen = Set<String>()
        let og = (try? doc.select("meta[property=og:site_name]").first()?.attr("content")) ?? ""
        let title = Rx(#"\s[|\-–—]\s"#).split((try? doc.title()) ?? "").first ?? ""
        let name = TextTools.flat(og.isEmpty ? title : og)
        return (links.filter { seen.insert($0).inserted }, (1...40).contains(name.count) ? name : nil)
    }
}
