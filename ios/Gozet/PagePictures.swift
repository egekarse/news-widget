import Foundation
import Network
import SwiftSoup

/// Android's PagePictures.kt: a story's picture from its own page (og:image) when the feed gives none (Oyun, Ege, Dec 27). Only for
/// rows that stay on the screen, three at a time, kept for later, and never in iOS's Low Data Mode. Google News links are turned into
/// the outlet's address first.
enum PagePictures {
    private static let none = "-"
    private static let limit = 1200
    private static let lock = NSLock()
    private static let file = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0].appendingPathComponent("page-pictures.json")
    nonisolated(unsafe) private static var kept: [String: String] =
        (try? Data(contentsOf: file)).flatMap { try? JSONDecoder().decode([String: String].self, from: $0) } ?? [:]

    private static let network: NWPathMonitor = {
        let m = NWPathMonitor()
        m.start(queue: .global(qos: .utility))
        return m
    }()

    /// Three pages at once at most.
    private actor Slots {
        private var free = 3
        private var waiting: [CheckedContinuation<Void, Never>] = []
        func take() async {
            if free > 0 { free -= 1; return }
            await withCheckedContinuation { waiting.append($0) }
        }
        func give() { if waiting.isEmpty { free += 1 } else { waiting.removeFirst().resume() } }
    }
    private static let slots = Slots()

    /// A picture found before, or nil.
    static func known(_ link: String) -> String? { lock.withLock { kept[link] }.flatMap { $0 == none ? nil : $0 } }

    static func find(_ link: String) async -> String? {
        #if DEBUG
        if StoreDemo.on { return nil }
        #endif
        if let hit = lock.withLock({ kept[link] }) { return hit == none ? nil : hit }
        if Feeds.offline || network.currentPath.isConstrained { return nil }
        await slots.take()
        defer { Task { await slots.give() } }
        // The row has left the screen meanwhile.
        if Task.isCancelled { return nil }
        let (reached, picture) = await look(link)
        // A page that couldn't be reached is asked again another time.
        if reached { keep(link, picture ?? none) }
        return picture
    }

    private static func look(_ link: String) async -> (Bool, String?) {
        guard let page = await GoogleLinks.decode(link), let url = URL(string: page) else { return (false, nil) }
        var req = URLRequest(url: url, timeoutInterval: 10)
        req.allowsConstrainedNetworkAccess = false
        guard let (data, response) = try? await Feeds.session.data(for: req), (response as? HTTPURLResponse)?.statusCode == 200 else { return (false, nil) }
        // The addresses stand in the page's head.
        let part = data.prefix(800_000)
        let html = String(data: part, encoding: .utf8) ?? String(decoding: part, as: UTF8.self)
        let head = html.range(of: "</head>", options: .caseInsensitive).map { String(html[..<$0.lowerBound]) } ?? html
        guard let doc = try? SwiftSoup.parse(head, page),
              let tags = try? doc.select("meta[property=og:image], meta[property=og:image:url], meta[name=twitter:image]") else { return (true, nil) }
        return (true, PagePictureRule.pick(tags.array().map { e in
            let whole = (try? e.absUrl("content")) ?? ""
            return whole.isEmpty ? ((try? e.attr("content")) ?? "") : whole
        }))
    }

    private static func keep(_ link: String, _ value: String) {
        lock.withLock {
            if kept.count >= limit { kept.removeAll() }
            kept[link] = value
            // Links and picture addresses only, in the folder iOS may empty.
            if let data = try? JSONEncoder().encode(kept) { try? data.write(to: file, options: .atomic) }
        }
    }
}
