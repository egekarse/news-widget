import Foundation

/// RSS 2.0, RDF and Atom, as Android's Feeds.parse and Feeds.atom read them.
final class FeedParser: NSObject, XMLParserDelegate {
    private let google: Bool
    private let limit: Int
    private var out: [Article] = []

    private var inItem = false
    private var atom = false
    private var text = ""
    private var title = "", link = "", source = "", date = "", desc = "", body = "", image = "", site = ""
    private var atomLinks: [(href: String, rel: String, type: String)] = []
    private var atomLink = ""

    private init(google: Bool, limit: Int) {
        self.google = google
        self.limit = limit
    }

    static func parse(_ data: Data, google: Bool, limit: Int = .max) -> [Article] {
        let p = FeedParser(google: google, limit: limit)
        let parser = XMLParser(data: normalize(data))
        parser.shouldProcessNamespaces = false
        parser.delegate = p
        parser.parse()
        return Feeds.distinctByLink(p.out)
    }

    /// Two otherwise valid publisher feeds ship malformed channel metadata (PublisherSelection.kt). Others start with a
    /// byte order mark (Anadolu Ajansı, Cumhuriyet) or an empty line, which the parser may refuse.
    private static func normalize(_ raw: Data) -> Data {
        var rest = raw[...]
        if rest.starts(with: [0xEF, 0xBB, 0xBF]) { rest = rest.dropFirst(3) }
        rest = rest.drop { [0x20, 0x09, 0x0A, 0x0D].contains($0) }
        let data = Data(rest)
        // Not a strict reading: the first 1024 bytes can end in the middle of a letter.
        let head = String(decoding: data.prefix(1024), as: UTF8.self)
        let media = "xmlns:media=\"http://search.yahoo.com/mrss/\""
        if head.contains("\(media) \(media)"), let s = String(data: data, encoding: .utf8) {
            return Data(s.replacingOccurrences(of: "\(media) \(media)", with: media).utf8)
        }
        if head.contains("Fast Company T&uuml;rkiye"), let s = String(data: data, encoding: .utf8) {
            return Data(s.replacingOccurrences(of: "&uuml;", with: "ü").replacingOccurrences(of: "&nbsp;", with: " ").utf8)
        }
        return data
    }

    private static let imageTags: Set<String> = ["media:content", "media:thumbnail", "enclosure"]
    private static let imgRx = Rx(#"<img[^>]+src=["'](https://[^"']+)["']"#, ignoreCase: true)
    private static let imageSuffix = Rx(#"\.(jpe?g|png|webp)"#, ignoreCase: true)

    func parser(_ parser: XMLParser, didStartElement name: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String] = [:]) {
        let local = name.split(separator: ":").last.map(String.init) ?? name
        if name == "item" || (local == "entry") {
            inItem = true
            atom = local == "entry"
            title = ""; link = ""; source = ""; date = ""; desc = ""; body = ""; image = ""; site = ""
            atomLinks = []; atomLink = ""
        } else if inItem && Self.imageTags.contains(name) {
            let url = attributes["url"] ?? ""
            let type = (attributes["type"] ?? "") + (attributes["medium"] ?? "")
            let isImage = type.isEmpty || type.contains("image") || Self.imageSuffix.matches(url)
            if image.isEmpty && url.hasPrefix("https://") && isImage { image = url }
        } else if inItem && atom && local == "link" {
            atomLinks.append((attributes["href"] ?? "", attributes["rel"] ?? "", attributes["type"] ?? ""))
        } else if inItem && !atom && name.hasSuffix(":link") {
            // Milliyet gives the address only as an Atom link; TELE1's points to the feed itself.
            let href = attributes["href"] ?? ""
            if atomLink.isEmpty && ["", "alternate"].contains(attributes["rel"] ?? "") { atomLink = href }
        } else if inItem && name == "source" {
            site = attributes["url"] ?? ""
        }
        text = ""
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) { text += string }

    func parser(_ parser: XMLParser, foundCDATA CDATABlock: Data) {
        text += String(data: CDATABlock, encoding: .utf8) ?? String(decoding: CDATABlock, as: UTF8.self)
    }

    func parser(_ parser: XMLParser, didEndElement name: String, namespaceURI: String?, qualifiedName: String?) {
        guard inItem else { return }
        let local = name.split(separator: ":").last.map(String.init) ?? name
        switch name {
        case "title": title = text
        case "link": if !atom && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { link = text }
        case "source": source = text
        case "pubDate", "dc:date", "published": if date.isEmpty { date = text }
        case "updated": if date.isEmpty { date = text }
        case "description", "summary": desc = text
        case "content:encoded", "content": body = text
        default: break
        }
        if name == "item" || local == "entry" { finish(parser) }
        text = ""
    }

    private func finish(_ parser: XMLParser) {
        inItem = false
        if atom {
            link = atomLinks.first { l in
                ["", "alternate"].contains(l.rel) && ["", "text/html", "application/xhtml+xml"].contains(l.type.split(separator: ";").first.map(String.init) ?? "") &&
                    (l.href.hasPrefix("https://") || l.href.hasPrefix("http://"))
            }?.href ?? ""
            if image.isEmpty {
                image = atomLinks.first { $0.rel == "enclosure" && $0.type.hasPrefix("image/") && $0.href.hasPrefix("https://") }?.href ?? ""
            }
            if desc.isEmpty { desc = body }
        } else if link.isEmpty {
            link = atomLink
        }
        let t = TextTools.flat(TextTools.unescape(title))
        let l = link.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty, !l.isEmpty else { return }
        let src = TextTools.flat(source)
        if image.isEmpty && !google { image = Self.imgRx.find(desc + body)?[1] ?? "" }
        let summary = google ? "" : String(TextTools.plain(desc).prefix(1200))
        out.append(Article(title: google ? Self.cleanGoogleTitle(t, src) : t, link: l, source: src,
                           time: DateParse.millis(date), summary: summary, content: body, image: image, site: site))
        if out.count >= limit { parser.abortParsing() }
    }

    /// Google adds " - Source" to every title.
    static func cleanGoogleTitle(_ t: String, _ source: String) -> String {
        if !source.isEmpty && t.hasSuffix(" - " + source) { return String(t.dropLast(source.count + 3)) }
        if let r = t.range(of: " - ", options: .backwards), r.lowerBound > t.startIndex { return String(t[..<r.lowerBound]) }
        return t
    }
}

enum DateParse {
    private static let formats = [
        "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm:ss zzz", "dd MMM yyyy HH:mm:ss Z", "yyyy-MM-dd'T'HH:mm:ssXXXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXXXX",
    ]
    private static let formatters: [DateFormatter] = formats.map { f in
        let d = DateFormatter()
        d.locale = Locale(identifier: "en_US_POSIX")
        d.timeZone = TimeZone(secondsFromGMT: 0)
        d.dateFormat = f
        return d
    }
    private static let iso: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime]
        return f
    }()
    private static let isoFraction: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f
    }()
    private static let lock = NSLock()

    private static let bareZ = Rx(#"\s+Z$"#)

    static func millis(_ s: String) -> Int64 {
        // Hürriyet and Milliyet end their dates with a bare Z.
        let t = bareZ.replace(s.trimmingCharacters(in: .whitespacesAndNewlines), with: " GMT")
        if t.isEmpty { return 0 }
        lock.lock(); defer { lock.unlock() }
        if let d = iso.date(from: t) ?? isoFraction.date(from: t) { return Int64(d.timeIntervalSince1970 * 1000) }
        for f in formatters { if let d = f.date(from: t) { return Int64(d.timeIntervalSince1970 * 1000) } }
        return 0
    }
}
