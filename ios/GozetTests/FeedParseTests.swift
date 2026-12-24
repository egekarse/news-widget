import XCTest

/// The cases of Android's FeedParseTest: Türkiye outlets whose feeds lost stories, times or addresses.
final class FeedParseTests: XCTestCase {
    private func rss(_ items: String) -> String {
        #"<?xml version="1.0" encoding="utf-8"?><rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom" xmlns:media="http://search.yahoo.com/mrss/" xmlns:dc="http://purl.org/dc/elements/1.1/"><channel><title>Kanal</title>"# +
            items + "</channel></rss>"
    }
    private func parse(_ s: String) -> [Article] { FeedParser.parse(Data(s.utf8), google: false) }
    private func at(_ iso: String) -> Int64 { Int64(ISO8601DateFormatter().date(from: iso)!.timeIntervalSince1970 * 1000) }

    func testAPictureTitleDoesNotReplaceTheHeadline() {
        let a = parse(rss(#"<item><link>https://www.hurriyet.com.tr/a-1</link><title>Asıl başlık</title><pubDate>Thu, 24 Dec 2026 09:54:25 Z</pubDate><media:content url="https://image.hurimg.com/x.jpg"><media:title></media:title></media:content></item>"#))
        XCTAssertEqual(a.map(\.title), ["Asıl başlık"])
        XCTAssertEqual(a.first?.time, at("2026-12-24T09:54:25Z"))
        XCTAssertEqual(a.first?.image, "https://image.hurimg.com/x.jpg")
    }

    func testAnAtomLinkGivesTheAddressOnlyWhenThereIsNoOther() {
        let milliyet = parse(rss(#"<item><title>Milliyet haberi</title><atom:link href="https://www.milliyet.com.tr/m-7"/><pubDate>Thu, 24 Dec 2026 10:59:54  Z</pubDate></item>"#))
        XCTAssertEqual(milliyet.map(\.link), ["https://www.milliyet.com.tr/m-7"])
        XCTAssertEqual(milliyet.first?.time, at("2026-12-24T10:59:54Z"))
        let tele1 = parse(rss(#"<item><title>TELE1 haberi</title><link>https://www.tele1.com.tr/t</link><atom:link rel="self" href="https://www.tele1.com.tr/feed" type="application/rss+xml"/><link></link></item>"#))
        XCTAssertEqual(tele1.map(\.link), ["https://www.tele1.com.tr/t"])
        XCTAssertTrue(parse(rss(#"<item><title>Adressiz</title><atom:link rel="self" href="https://a.example/feed"/></item>"#)).isEmpty)
    }

    func testDublinCoreDatesAndByteOrderMarksAreRead() {
        let dw = #"<?xml version="1.0" encoding="UTF-8"?><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/" xmlns:dc="http://purl.org/dc/elements/1.1/"><item rdf:about="https://www.dw.com/tr/a"><title>DW haberi</title><link>https://www.dw.com/tr/a</link><dc:date>2026-12-24T12:05:11Z</dc:date></item></rdf:RDF>"#
        XCTAssertEqual(parse(dw).map(\.time), [at("2026-12-24T12:05:11Z")])
        let aa = rss("<item><title>AA haberi</title><link>https://www.aa.com.tr/a</link><pubDate>Thu, 24 Dec 2026 14:35:12 +0300</pubDate></item>")
        for start in ["\u{FEFF}", "\r\n ", "\u{FEFF}\n"] {
            XCTAssertEqual(parse(start + aa).map(\.title), ["AA haberi"])
            XCTAssertEqual(parse(start + aa).first?.time, at("2026-12-24T11:35:12Z"))
        }
    }

    func testAFeedThreeHoursInTheFutureIsMovedBack() {
        let now = at("2026-12-24T12:07:00Z")
        func a(_ minutes: Int64) -> Article { Article(title: "x", link: "https://a.example/\(minutes)", source: "CNN Türk", time: now + minutes * 60_000) }
        XCTAssertEqual(Feeds.corrected([a(169), a(100)], now: now).map(\.time), [now - 11 * 60_000, now - 80 * 60_000])
        XCTAssertEqual(Feeds.corrected([a(-1)], now: now).map(\.time), [now - 60_000])
        XCTAssertEqual(Feeds.corrected([a(400)], now: now).map(\.time), [now + 400 * 60_000])
        XCTAssertTrue(Feeds.corrected([], now: now).isEmpty)
    }

    /// With REPLAY_DIR (the replay-data branch): what is read from every Türkiye outlet's real feed, and the day's picks.
    func testSavedFeeds() throws {
        guard let dir = ProcessInfo.processInfo.environment["REPLAY_DIR"] else { throw XCTSkip("no saved feeds") }
        let raw = dir + "/raw/"
        let f = ISO8601DateFormatter()
        let stamp = try String(contentsOfFile: raw + "fetched-at", encoding: .utf8).trimmingCharacters(in: .whitespacesAndNewlines)
        let now = Int64(f.date(from: stamp.replacingOccurrences(of: "Z", with: ":00Z"))!.timeIntervalSince1970 * 1000)
        for file in try FileManager.default.contentsOfDirectory(atPath: raw).filter({ $0.hasSuffix(".xml") }).sorted() {
            let data = try Data(contentsOf: URL(fileURLWithPath: raw + file))
            let read = FeedParser.parse(data, google: false)
            let list = Feeds.corrected(read, now: now)
            let undated = list.filter { $0.time == 0 }.count
            let kept = list.filter { $0.time >= now - 72 * 3_600_000 && $0.time <= now + 900_000 }.count
            print("REPLAY \(file) read \(list.count) undated \(undated) kept \(kept) newest \(((list.map(\.time).max() ?? now) - now) / 60_000) min, moved \(read.first?.time != list.first?.time)")
            // The two servers that refused the machine that saved the feeds.
            if !["Euronews_Turkce.xml", "Halk_TV.xml"].contains(file) {
                XCTAssertGreaterThan(kept, 4, file)
                XCTAssertEqual(undated, 0, file)
            }
        }
        let name = DateFormatter()
        name.locale = Locale(identifier: "en_US_POSIX")
        name.timeZone = TimeZone(secondsFromGMT: 0)
        name.dateFormat = "yyyyMMdd-HHmm"
        func stories(_ path: String) throws -> [Article] {
            try String(contentsOfFile: path, encoding: .utf8).split(separator: "\n").compactMap { l in
                let c = l.split(separator: "\t", omittingEmptySubsequences: false).map(String.init)
                return c.count > 4 ? Article(title: c[0], link: c[1], source: c[2], time: Int64(c[3]) ?? 0, summary: c[4]) : nil
            }
        }
        for top in try FileManager.default.contentsOfDirectory(atPath: dir).filter({ $0.hasSuffix("-top.tsv") }).sorted() {
            let id = String(top.dropLast(8))
            let at = Int64(name.date(from: id)!.timeIntervalSince1970 * 1000)
            let ranked = Gundem.rank(try stories(dir + "/" + top), try stories(dir + "/" + id + "-outlets.tsv"), now: at)
            let picks = Digest.choose(ranked, language: "tr", now: at, digest: true)
            for e in picks { print("REPLAY \(id) digest: \(e.line) [\(e.article.source), \(Gundem.sourceCount(e.related))]") }
            for st in ranked where !AlertPriority.announced(st.items, now: at).isEmpty { print("REPLAY \(id) announced: \(st.lead.title)") }
            XCTAssertEqual(picks.count, 3)
        }
    }
}
