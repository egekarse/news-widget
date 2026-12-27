import XCTest

/// Android's TopicAlertsTest: a chosen category brings its notifications; sports is no Öne çıkan; a yellow warning isn't for everyone
/// (Ege, Dec 27).
final class TopicAlertsTests: XCTestCase {
    private let now: Int64 = 1_798_365_600_000 // Dec 27 2026, 13:00 in Türkiye
    private func story(_ key: String, _ titles: [String], minutes: Int64 = 30) -> [Article] {
        titles.enumerated().map { Article(title: $1, link: "https://example.org/\(key)\($0)", source: "Gazete \($0)", time: now - minutes * 60_000) }
    }
    private lazy var player = story("m", ["Fenerbahçe Mert Hakan Yandaş'la yollarını ayırdı", "Fenerbahçe, Mert Hakan Yandaş ile yollarını ayırdı",
        "Fenerbahçe'de Mert Hakan Yandaş ile yollar ayrıldı", "Mert Hakan Yandaş Fenerbahçe'den ayrıldı",
        "Fenerbahçe'de Mert Hakan Yandaş dönemi sona erdi", "Fenerbahçe Mert Hakan Yandaş'a veda etti"])
    private lazy var game = story("g", ["GTA 6'nın PC sürümü mart ayında çıkıyor", "GTA 6 PC sürümü mart ayında geliyor", "Rockstar duyurdu: GTA 6 PC sürümü mart ayında"])
    private func topic(_ id: String) -> Topic { Topic.of(id)! }
    private var tr: Calendar { var c = Calendar(identifier: .gregorian); c.timeZone = TimeZone(identifier: "Europe/Istanbul")!; return c }
    private var date: Date { Date(timeIntervalSince1970: Double(now) / 1000) }

    private func pick(_ id: String, _ feed: [Article], _ national: [Article] = [], _ change: (inout AppSettings) -> Void = { _ in },
                      said: (Article) -> Bool = { _ in false }) -> (topic: Topic, entry: Digest.Entry)? {
        var s = AppSettings()
        s.topics = [id]
        change(&s)
        let filter = StoryFilter(s)
        return TopicAlerts.pick([(topic(id), feed)], national: national, now: now, shows: { filter.shows($0) && !Classify.hidden($0, topics: s.topics) }, said: said)
    }

    func testSportsIsNoHighlightButReachesThoseWhoChoseIt() throws {
        XCTAssertNil(Highlights.pick([Story(items: player)], "tr", now: date, times: [], alerts: [], calendar: tr))
        let sent = try XCTUnwrap(pick("SPORTS", Array(player.prefix(1)), player))
        XCTAssertEqual(sent.topic.id, "SPORTS")
        XCTAssertTrue(sent.entry.line.contains("Mert Hakan"))
        // Not again once it has gone out; hidden words and outlets still hold.
        let links = Set(sent.entry.related.map(\.link))
        XCTAssertNil(pick("SPORTS", Array(player.prefix(1)), player, said: { links.contains($0.link) }))
        XCTAssertNil(pick("SPORTS", Array(player.prefix(1)), player, { $0.mutedWords = ["fenerbahçe"] }))
        XCTAssertNil(pick("SPORTS", Array(player.prefix(1)), player, { [player] in $0.muted = player.dropFirst().map(\.source) }))
    }

    func testOnlyRealCategoriesCountAsChosen() {
        XCTAssertTrue(TopicAlerts.chosen([Topic.top, Topic.latest, Topic.forYou, Topic.mine, "k:deprem"]).isEmpty)
        XCTAssertEqual(TopicAlerts.chosen([Topic.top, "s:gaming", "SPORTS", "SPORTS"]).map(\.id), ["s:gaming", "SPORTS"])
    }

    func testASmallSubjectNeedsFewerOutletsThanABusyOne() {
        XCTAssertNotNil(pick("s:gaming", game))
        XCTAssertNil(pick("s:gaming", Array(game.prefix(2))))
        XCTAssertNil(pick("SPORTS", Array(player.prefix(1)), Array(player.prefix(5))))
        // Old news, and a crash found by the word "otomobil".
        XCTAssertNil(pick("s:gaming", game.map { var a = $0; a.time = now - 5 * 3_600_000; return a }))
        XCTAssertNil(pick("s:cars", story("c", ["Otomobil şarampole devrildi: 3 yaralı", "Otomobil şarampole devrildi, 3 kişi yaralı", "Şarampole devrilen otomobilde 3 yaralı",
                                                "Otomobil şarampole devrildi: Yaralılar var", "Şarampole devrilen otomobil: 3 yaralı"])))
        // Of two, the one that passes its own bar by more.
        let more = game + story("h", ["GTA 6 PC sürümü mart ayında çıkacak", "GTA 6'nın PC sürümü mart ayında"]).map { a -> Article in
            var a = a
            a.source += " dergisi"
            return a
        }
        let both = TopicAlerts.pick([(topic("SPORTS"), Array(player.prefix(1))), (topic("s:gaming"), more)], national: player, now: now)
        XCTAssertEqual(both?.topic.id, "s:gaming")
    }

    func testFourADayAndOneEachForThoseWithManyCategories() {
        let c = tr
        func at(_ hour: Int, _ minute: Int = 0) -> Date { c.date(from: DateComponents(year: 2026, month: 12, day: 27, hour: hour, minute: minute))! }
        func sent(_ hour: Int, _ id: String) -> TopicAlerts.Sent { .init(at: at(hour), topic: id) }
        func due(_ list: [TopicAlerts.Sent], _ now: Date, night: Bool = true, others: [Date] = []) -> Bool {
            TopicAlerts.due(list, now: now, quietNights: night, others: others, calendar: c)
        }
        let noon = at(12)
        XCTAssertTrue(due([], noon))
        XCTAssertFalse(due([sent(11, "SPORTS")], noon))
        XCTAssertFalse(due([sent(7, "A"), sent(8, "B"), sent(9, "C"), sent(10, "D")], noon))
        XCTAssertFalse(due([], at(23, 5)))
        XCTAssertFalse(due([], at(6, 50)))
        XCTAssertTrue(due([], at(23, 5), night: false))
        XCTAssertFalse(due([], noon, others: [at(11, 50)]))
        let two = ["SPORTS", "s:gaming"].map(topic), three = two + [topic("SCIENCE")]
        XCTAssertEqual(TopicAlerts.next(two, sent: [sent(9, "SPORTS")], read: [:], now: noon, calendar: c).count, 2)
        XCTAssertEqual(TopicAlerts.next(three, sent: [sent(9, "SPORTS")], read: [:], now: noon, calendar: c).map(\.id), ["s:gaming", "SCIENCE"])
        // Once an hour each, three in one pass, the longest unread first.
        let many = three + ["WORLD", "HEALTH"].map(topic)
        XCTAssertEqual(TopicAlerts.next(many, sent: [], read: ["SPORTS": at(11, 30), "WORLD": at(10)], now: noon, calendar: c).map(\.id), ["s:gaming", "SCIENCE", "HEALTH"])
    }

    func testAYellowWarningIsNoHighlightAndAFloodStillIs() {
        let warning = story("w", ["5 il için sarı kodlu uyarı: Kuvvetli sağanak ve kar bekleniyor", "Sağanak, kuvvetli rüzgar ve kar geliyor: 5 ile sarı kodlu uyarı",
                                  "İçişleri Bakanlığından 5 il için sarı kodlu uyarı", "Kuvvetli sağanak ve kar için 5 ile sarı kodlu uyarı"])
        XCTAssertNil(Highlights.pick([Story(items: warning)], "tr", now: date, times: [], alerts: [], calendar: tr))
        XCTAssertFalse(Digest.choose([Story(items: warning)], language: "tr", now: now, digest: true).isEmpty)
        XCTAssertFalse(Digest.mildWarning("Antalya için kırmızı kodlu uyarı"))
        XCTAssertFalse(Digest.mildWarning("Meteoroloji uyarmıştı: Antalya'da sağanak evleri su bastı, 5 kişi mahsur kaldı"))
        XCTAssertTrue(Digest.mildWarning("Meteoroloji'den Antalya için kuvvetli yağış uyarısı"))
        // Someone who follows a province gets the warning when the headline names it, and only then.
        XCTAssertTrue(Breaking.follows("Antalya'ya sarı kodlu uyarı", "Antalya"))
        XCTAssertFalse(Breaking.follows("5 il için sarı kodlu uyarı", "Antalya"))
    }

    /// What went out under a category is remembered with it, and stops the same story elsewhere.
    func testATopicAlertIsRemembered() {
        let before = AppGroup.defaults.data(forKey: "alerts.sent")
        defer { AppGroup.defaults.set(before, forKey: "alerts.sent") }
        AppGroup.defaults.removeObject(forKey: "alerts.sent")
        let room = Store.hourlyRoom(3)
        Store.remember(game[0], kind: Store.topicKind, related: game, topic: "s:gaming")
        XCTAssertEqual(Store.topicAlerts().map(\.topic), ["s:gaming"])
        XCTAssertTrue(Store.alreadySent(game[2]))
        XCTAssertEqual(Store.hourlyRoom(3), room)
    }
}
