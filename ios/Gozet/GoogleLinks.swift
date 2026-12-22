import Foundation
import SwiftSoup

/// Android's GoogleLinks.kt: finds the outlet's own address behind a Google News link.
enum GoogleLinks {
    private static let cacheLock = NSLock()
    nonisolated(unsafe) private static var cache: [String: String] = [:]

    /// Google serves the page that carries the signature to browsers (Android sends the same string).
    private static let browser = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36"

    /// CI only: what Google answered, next to the screenshots.
    private static func trace(_ s: String) {
        #if DEBUG && targetEnvironment(simulator)
        let path = "/tmp/shots/google-links.txt"
        let old = (try? String(contentsOfFile: path, encoding: .utf8)) ?? ""
        try? (old + s + "\n").write(toFile: path, atomically: true, encoding: .utf8)
        #endif
    }

    static func isGoogle(_ link: String) -> Bool { link.contains("news.google.com") }

    static func decode(_ link: String) async -> String? {
        guard isGoogle(link) else { return link }
        if let hit = cacheLock.withLock({ cache[link] }) { return hit }
        guard let id = Rx(#"/articles/([^?/]+)"#).find(link)?[1] else { return nil }
        var found = oldStyle(id)
        if found == nil { found = await newStyle(id) }
        guard let url = found else { return nil }
        cacheLock.withLock { cache[link] = url }
        return url
    }

    /// Older links carry the address inside the id itself.
    private static func oldStyle(_ id: String) -> String? {
        var b64 = id.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while b64.count % 4 != 0 { b64 += "=" }
        guard let data = Data(base64Encoded: b64) else { return nil }
        let s = String(decoding: data.map { $0 < 0x80 ? $0 : 0x20 }, as: UTF8.self)
        if s.contains("AU_yqL") { return nil }
        return Rx(#"https?://[\x21-\x7e]+"#).find(s)?[0]
    }

    /// Newer links: Google's page gives a signature, and Google's service returns the address.
    private static func newStyle(_ id: String) async -> String? {
        do {
            var page = URLRequest(url: URL(string: "https://news.google.com/rss/articles/\(id)")!, timeoutInterval: 15)
            page.setValue(browser, forHTTPHeaderField: "User-Agent")
            let (pageData, response) = try await Feeds.session.data(for: page)
            let html = String(decoding: pageData, as: UTF8.self)
            trace("page \((response as? HTTPURLResponse)?.statusCode ?? 0) \(response.url?.host ?? "") \(html.count) characters")
            let doc = try SwiftSoup.parse(html)
            guard let div = try doc.select("[data-n-a-sg][data-n-a-ts]").first() else { trace("no signature"); return nil }
            let sg = try div.attr("data-n-a-sg")
            let ts = try div.attr("data-n-a-ts")
            let inner = "[\"garturlreq\",[[\"X\",\"X\",[\"X\",\"X\"],null,null,1,1,\"US:en\",null,1,null,null,null,null,null,0,1]," +
                "\"X\",\"X\",1,[1,1,1],1,1,null,0,0,null,0],\"\(id)\",\(ts),\"\(sg)\"]"
            let quoted = String(decoding: try JSONSerialization.data(withJSONObject: [inner], options: [.withoutEscapingSlashes]), as: UTF8.self)
                .dropFirst().dropLast()
            let freq = "[[[\"Fbv4je\"," + quoted + ",null,\"generic\"]]]"
            var req = URLRequest(url: URL(string: "https://news.google.com/_/DotsSplashUi/data/batchexecute")!)
            req.httpMethod = "POST"
            req.timeoutInterval = 15
            req.setValue(browser, forHTTPHeaderField: "User-Agent")
            req.setValue("application/x-www-form-urlencoded;charset=UTF-8", forHTTPHeaderField: "Content-Type")
            var allowed = CharacterSet.alphanumerics
            allowed.insert(charactersIn: "-._~")
            req.httpBody = Data(("f.req=" + (freq.addingPercentEncoding(withAllowedCharacters: allowed) ?? "")).utf8)
            let (data, _) = try await Feeds.session.data(for: req)
            let body = String(decoding: data, as: UTF8.self)
            trace("answer " + body.prefix(300))
            if let r = body.range(of: "\n\n") {
                let json = body[r.upperBound...].trimmingCharacters(in: .whitespacesAndNewlines)
                if let arr = try? JSONSerialization.jsonObject(with: Data(json.utf8)) as? [Any],
                   let first = arr.first as? [Any], first.count > 2, let payload = first[2] as? String,
                   let inner = try? JSONSerialization.jsonObject(with: Data(payload.utf8)) as? [Any],
                   inner.count > 1, let url = inner[1] as? String {
                    return url
                }
            }
            return Rx(#"garturlres\\",\\"(https?://[^\\"]+)"#).find(body)?[1]
        } catch {
            trace("error \(error)")
            return nil
        }
    }
}
