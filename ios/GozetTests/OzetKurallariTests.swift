import XCTest

/// Ege, Dec 28 ("1,2,4 eklensin"): the day's big stories in Günün Özeti, none that went out in the hour and a half before it, and the
/// plain headline first. The three days are what the feeds held at each decision, with the choices Android's rules make of them.
final class OzetKurallariTests: XCTestCase {
    private let now = nowMillis()
    private func story(_ key: String, _ titles: [String], minutes: Int64 = 60) -> [Article] {
        titles.enumerated().map { Article(title: $1, link: "https://ornek.example/\(key)\($0)", source: "Gazete \($0)", time: now - minutes * 60_000) }
    }
    private lazy var crash = story("k", ["Kırşehir'de feci kaza! Aynı aileden 4 kişi hayatını kaybetti", "Kırşehir'de TIR otomobile çarptı: Aynı aileden 4 kişi yaşamını yitirdi",
                                         "Kırşehir’de feci kaza. 4 kişi hayatını kaybetti", "Kırşehir'de tır otomobile çarptı, aynı aileden 4 kişi öldü"])
    private lazy var cuba = story("c", ["ABD Küba'ya saldırdı", "Trump: ABD Küba'yı vurdu", "Haydut ABD, Küba'ya saldırdı", "ABD Küba'ya saldırı başlattı"])
    private func digest(_ list: [Article], justSent: [Set<String>] = []) -> [String] {
        Digest.choose(Feeds.onePerStory(list), language: "tr", now: now, digest: true, justSent: justSent).map(\.line)
    }

    override func setUp() { clear() }
    override func tearDown() { clear() }
    private func clear() { for k in ["alerts.sent", "digest.said"] { AppGroup.defaults.removeObject(forKey: k) } }

    func testAStoryJustSentIsNotTheDigestsToo() {
        XCTAssertTrue(digest(crash + cuba).contains { $0.contains("Kırşehir") })
        let lines = digest(crash + cuba, justSent: [Breaking.words(crash[0].title)])
        XCTAssertFalse(lines.contains { $0.contains("Kırşehir") }, "\(lines)")
        XCTAssertTrue(lines.contains { $0.contains("Küba") }, "\(lines)")
    }

    func testTheHourAndAHalfCountsBackFromTheDigestsOwnHour() throws {
        let slot = Date().addingTimeInterval(3600)
        func sent(_ minutes: Double, _ kind: String) throws -> Int {
            let s = Store.Sent(words: ["kırşeh", "otomob"], at: slot.addingTimeInterval(-minutes * 60), kind: kind)
            AppGroup.defaults.set(try JSONEncoder().encode([s]), forKey: "alerts.sent")
            return Store.justSent(before: slot).count
        }
        XCTAssertEqual(try sent(30, "breaking"), 1)
        XCTAssertEqual(try sent(89, "highlight"), 1)
        XCTAssertEqual(try sent(89, Store.topicKind), 1)
        XCTAssertEqual(try sent(90, "breaking"), 0)
        XCTAssertEqual(try sent(-1, "breaking"), 0)
        // Noted at night, never sent.
        XCTAssertEqual(try sent(30, Store.quietKind), 0)
    }

    func testAWaitingDigestWithNothingLeftIsForgotten() {
        let slot = Date().addingTimeInterval(3600), noon = Date().addingTimeInterval(-9 * 3600)
        let entry = Digest.Entry(article: cuba[0], line: cuba[0].title, related: cuba)
        Store.remember(Store.Bulletin(at: noon, entries: [entry]))
        Store.remember(Store.Bulletin(at: slot, entries: [entry]))
        Store.forgetDigest(at: slot)
        XCTAssertEqual(Store.digests().map(\.at), [noon])
    }

    func testThePlainHeadlineTellsTheStory() {
        XCTAssertTrue(digest(crash).first?.lowercased().contains("otomobile çarptı") ?? false, "\(digest(crash))")
        XCTAssertTrue(["ABD Küba'ya saldırdı", "ABD Küba'ya saldırı başlattı"].contains(digest(cuba).first), "\(digest(cuba))")
        // In an alert too, among headlines of the same weight.
        XCTAssertEqual(Breaking.alertLine(Array(cuba.reversed().dropFirst()), "tr")?.line, "Trump: ABD Küba'yı vurdu")
        XCTAssertTrue(Digest.loaded("Sosyal medyada şoke eden"))
        XCTAssertFalse(Digest.loaded("Şoför gözaltına alındı"))
        XCTAssertTrue(Digest.reaction("ABD'nin Küba'ya haydutça saldırması İstanbul'da protesto edildi"))
        XCTAssertFalse(Digest.reaction("ABD Küba'ya saldırdı"))
    }

    func testACommemorationIsNoLineOfTheDigest() {
        let day = story("a", ["Mehmet Akif Ersoy vefatının 90. yılında anıldı", "Mehmet Akif Ersoy kabri başında anıldı", "Mehmet Akif Ersoy törenle anıldı"])
        XCTAssertEqual(digest(day), [])
    }

    func testAnOrdinaryHighlightWaitsHalfAnHourAfterTheDigest() {
        var tr = Calendar(identifier: .gregorian)
        tr.timeZone = TimeZone(identifier: "Europe/Istanbul")!
        let noon = tr.date(bySettingHour: 12, minute: 0, second: 0, of: Date())!
        func goes(_ minutes: Double) -> Bool {
            let at = noon.addingTimeInterval(minutes * 60), ms = Int64(at.timeIntervalSince1970 * 1000)
            let items = (0..<3).map { Article(title: "Kanal İstanbul köprüsünde son 30 metre kaldı", link: "https://ornek.example/\($0)", source: "Gazete \($0)", time: ms - 1_800_000) }
            return Highlights.pick([Story(items: items)], "tr", now: at, times: [], alerts: [], digests: [noon], calendar: tr) != nil
        }
        XCTAssertFalse(goes(29))
        XCTAssertTrue(goes(30))
        // The bulletin still waiting doesn't hold it back.
        XCTAssertTrue(goes(-10))
    }

    // MARK: Three days as the feeds had them

    private struct Moment: Decodable {
        struct Head: Decodable { var title, link, source, site: String; var time: Int64 }
        var kind: String, now: Int64, lastDigestAt: Int64, big: Bool, fresh: Int
        var topics: [String], ranked: [Head], sentStories: [String], digestSeen: [String], notified: [String], expected: [String]
    }

    private func choose(_ m: Moment) -> [String] {
        let list = m.ranked.map { h in
            var a = Article(title: h.title, link: h.link, source: h.source, time: h.time)
            a.site = h.site
            return a
        }
        var s = AppSettings()
        s.topics = m.topics
        let stories = StoryFilter(s).apply(Feeds.onePerStory(list))
        let digest = m.kind == "DIGEST"
        func words(_ l: String) -> Set<String> { Breaking.words(Breaking.cleanTitle(l)) }
        // As Store.Bulletin keeps them: Android's list still has the "Son dakika" labels.
        let seen = Set((m.digestSeen + (digest ? [] : m.notified)).map { Breaking.norm(Breaking.cleanTitle($0)) })
        let recent = (Array(m.digestSeen.suffix(12)) + (digest ? [] : Array(m.notified.suffix(80)))).map(words)
        func said(_ a: Article) -> Bool {
            if seen.contains(Breaking.norm(Breaking.cleanTitle(a.title))) { return true }
            let w = words(a.title)
            return recent.contains { Breaking.sameStory($0, w) }
        }
        let justSent = m.sentStories.compactMap { x -> Set<String>? in
            let p = x.split(separator: "|", maxSplits: 1)
            guard p.count == 2, let at = Int64(p[0]), (0..<90 * 60_000).contains(m.now - at) else { return nil }
            return Breaking.words(String(p[1]))
        }
        let picked = Digest.choose(stories, language: "tr", lastDigest: Date(timeIntervalSince1970: Double(m.lastDigestAt) / 1000), now: m.now, digest: digest,
                                   highlight: !digest, justSent: justSent, said: said)
        if digest { return picked.map(\.line) }
        let need = m.big ? Highlights.bigOutlets : m.fresh
        return picked.first { e in
            let risk = !m.big && e.related.filter { AlertPriority.disaster($0.title) }.count >= 2
            return Gundem.sourceCount(e.related) >= 3 && Highlights.freshOutlets(e, m.now) >= max(1, risk ? need - 1 : need)
        }.map { [$0.line] } ?? []
    }

    private func day(_ name: String) throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "ozet-" + name, withExtension: "json"))
        let moments = try JSONDecoder().decode([Moment].self, from: Data(contentsOf: url))
        XCTAssertEqual(moments.filter { $0.kind == "DIGEST" }.count, 2)
        for m in moments {
            let got = choose(m)
            print("REPLAY \(name) \(m.kind) \(m.now) \(got == m.expected ? "same" : "DIFFERS"): \(got)")
            XCTAssertEqual(got, m.expected, "\(name) \(m.kind) \(m.now)")
        }
    }

    func testDec24() throws { try day("2026-12-24") }
    func testDec27() throws { try day("2026-12-27") }
    func testDec28() throws { try day("2026-12-28") }
}
