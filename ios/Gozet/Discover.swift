import Foundation
import SwiftSoup

extension Feeds {
    /// Finds a news feed for a website the reader typed (Feeds.kt discover): the feed the site itself points to,
    /// a usual feed address, or else Google News for that site. A feed that stopped weeks ago is taken only when Google News
    /// has nothing either. Nil when nothing has stories.
    static func discover(_ input: String) async -> Publisher? {
        guard let host = typedHost(input) else { return nil }
        if let p = known[host], await gives(p.url) == true { return p }
        var stopped: String?
        var name = known[host]?.name ?? host
        var found: [String] = []
        for base in ["https://\(host)", "https://www.\(host)"] {
            guard let url = URL(string: base), let html = await Reader.fetch(url), let doc = try? SwiftSoup.parse(html, base + "/") else { continue }
            let page = siteFeeds(doc)
            found = page.feeds
            if known[host] == nil, let n = page.name { name = n }
            break
        }
        for u in found.prefix(6) {
            guard let on = await gives(u) else { continue }
            if on { return Publisher(name: name, url: u) }
            stopped = stopped ?? u
        }
        // Four at a time: a site asked for everything at once may turn the phone away.
        let usual = usualFeeds(host).filter { !found.contains($0) }
        for i in stride(from: 0, to: usual.count, by: 4) {
            let batch = Array(usual[i..<min(i + 4, usual.count)])
            let good = await withTaskGroup(of: (String, Bool?).self) { group in
                for u in batch { group.addTask { (u, await gives(u)) } }
                var out: [String: Bool] = [:]
                for await (u, on) in group { if let on { out[u] = on } }
                return out
            }
            if let u = batch.first(where: { good[$0] == true }) { return Publisher(name: name, url: u) }
            stopped = stopped ?? batch.first { good[$0] == false }
        }
        for r in editions(host) {
            let g = siteSearch(host, r, window: "14d")
            if let data = try? await get(g), FeedParser.parse(data, google: true, limit: 20).contains(where: { fromSite($0, host) }) {
                return Publisher(name: name, url: g)
            }
        }
        return stopped.map { Publisher(name: name, url: $0) }
    }

    /// The feed is there, but its newest story is over two weeks old.
    static func quiet(_ p: Publisher) async -> Bool {
        guard let data = try? await get(p.url, patient: true) else { return false }
        let list = FeedParser.parse(data, google: siteScope(p) != nil, limit: 20)
        return !list.isEmpty && !goesOn(list)
    }

    /// Nil without stories; false when the feed stopped.
    private static func gives(_ url: String) async -> Bool? {
        guard let data = try? await get(url, patient: true) else { return nil }
        let list = FeedParser.parse(data, google: false, limit: 20)
        return list.isEmpty ? nil : goesOn(list)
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
