import XCTest

/// What came with the design shared with Android: the story at the top, Bana Özel's learning, notifications, and the
/// rules ported from DigestChoiceTest and StoryLikesTest.
final class OrtakTests: XCTestCase {
    private let now = nowMillis()
    private func a(_ title: String, _ source: String, _ hoursAgo: Double = 1, link: String? = nil) -> Article {
        Article(title: title, link: link ?? "https://ornek.example/\(source)/\(abs(title.hashValue))", source: source, time: now - Int64(hoursAgo * 3_600_000))
    }
    private func digest(_ list: [Article]) -> [String] {
        Digest.choose(Feeds.onePerStory(list), language: "tr", now: now, digest: true).map(\.line)
    }

    // MARK: Alerts and Günün Özeti

    func testARegulatorsDecisionForThePublicAlerts() {
        let reports = [
            a("BDDK'dan kredi kartı limitlerine yeni düzenleme", "Bloomberg HT", 0.02,
              link: "https://www.bloomberght.com/bddk-dan-kredi-karti-limitlerine-yeni-duzenleme-3798793"),
            a("BDDK, kredi kartlarının kullanılmayan limitlerinin azaltılmasına ilişkin hükümleri yürürlükten kaldırdı", "Anadolu Ajansı", 0.08,
              link: "https://www.aa.com.tr/tr/ekonomi/bddk-kredi-kartlarinin-kullanilmayan-limitlerinin-azaltilmasina-iliskin-hukumleri-yururlukten-kaldirdi/4170374"),
            a("BDDK’dan kredi kartı limitlerine ilişkin yeni karar: Limit düşürme uygulaması kaldırıldı", "Karar", 0.22,
              link: "https://www.karar.com/ekonomi-haberleri/bddkdan-kredi-karti-limitlerine-iliskin-yeni-karar-limit-dusurme-2092380"),
            a("Kredi kartı limitlerinde yeni dönem", "Habertürk", 0.27,
              link: "https://www.haberturk.com/ekonomi/bddk-kredi-karti-limitlerinin-gelirle-uyumlu-hale-getirilmesi-icin-bankalara-sure-verdi-3937649"),
        ]
        XCTAssertGreaterThanOrEqual(AlertPriority.announced(reports, now: now).count, 3)
        XCTAssertTrue(AlertPriority.announced(Array(reports.suffix(2)), now: now).isEmpty)
        // The line says what BDDK did, not "yeni düzenleme".
        XCTAssertEqual(Breaking.alertLine(reports, "tr")?.line,
                       "BDDK, kredi kartlarının kullanılmayan limitlerinin azaltılmasına ilişkin hükümleri yürürlükten kaldırdı")
        XCTAssertFalse(AlertPriority.regulation("Kredi kartı limitleri düşecek mi? BDDK yeni kararını açıkladı"))
        XCTAssertFalse(AlertPriority.regulation("Hazine ve Maliye Bakanlığı vergi düzenlemesi için çalışma başlattı"))
        XCTAssertFalse(AlertPriority.regulation("AKP’li Savcı Sayan’dan Hazine ve Maliye Bakanlığı’na: ‘BDDK Başkanı Şahap Kavcıoğlu’nu kim koruyor?’"))
        XCTAssertTrue(AlertPriority.regulation("BDDK'dan kredi kartı limitlerine yeni düzenleme"))
    }

    func testAtMostOneAccidentOrCrimeAmongTheThree() {
        func story(_ title: String, _ sources: String...) -> [Article] {
            sources.enumerated().map { i, s in a(i == 0 ? title : title.replacingOccurrences(of: ":", with: " -"), s, 0.5 + Double(i) * 0.1) }
        }
        let railway = story("Kalkınma Yolu'nda tarihi imza", "TRT Haber", "Anadolu Ajansı")
        let truck = story("Tekirdağ'da kamyon ile otomobil kafa kafaya çarpıştı: 1 ölü", "Hürriyet", "Milliyet", "A Haber")
        let lines = digest(story("11 kişinin öldüğü zincirleme kazada karar: İki otobüs şoförüne 7,5 yıl hapis", "Sabah", "NTV", "Habertürk")
            + story("Artvin'de iş cinayeti: Otel inşaatındaki iskele çöktü, 2 işçi hayatını kaybetti", "BirGün", "Sözcü", "Cumhuriyet")
            + truck + railway + story("MSB: S-400'lerin sahipliğinden çıkma sürecini başlattık", "Yeni Şafak", "Karar"))
        XCTAssertEqual(lines.filter(Digest.incident).count, 1, "\(lines)")
        XCTAssertFalse(lines.contains { $0.contains("zincirleme kazada karar") }, "\(lines)")
        XCTAssertTrue(lines.contains { $0.contains("S-400") }, "\(lines)")
        // Three or more dead in the accident itself pass the limit.
        let both = digest(story("Ankara'da zincirleme kaza: 4 kişi hayatını kaybetti", "Sabah", "NTV", "Habertürk") + truck + railway)
        XCTAssertEqual(both.filter(Digest.incident).count, 2, "\(both)")
    }

    func testAReactionToTheDaysEventIsTheSameSubject() {
        let lines = digest([
            a("KAAN'ın P1 prototipi ilk uçuşunu gerçekleştirdi", "NTV", 1.0),
            a("Gökyüzünde milli gurur: KAAN P1 ilk uçuşunu yaptı", "Sözcü", 1.1),
            a("Milli savaş uçağı KAAN ilk uçuşunu gerçekleştirdi", "Karar", 1.2),
            a("Cumhurbaşkanı Erdoğan: Türkiye Yüzyılı, KAAN’ın kanatlarında yükselecek", "NTV", 0.9),
            a("Cumhurbaşkanı Erdoğan: Türkiye Yüzyılı, KAAN’ın kanatlarında yükselişini sürdürecek", "Milliyet", 0.95),
            a("Cumhurbaşkanı Erdoğan: Milli muharip uçak KAAN'ın seri üretime esas prototipi ilk uçuşunu gerçekleştirdi", "Anadolu Ajansı", 0.97),
            a("Mansur Yavaş, Özgür Özel'i ziyaret edecek", "Sözcü", 0.8),
            a("Mansur Yavaş'tan Özgür Özel'e ziyaret", "Cumhuriyet", 0.85),
            a("Van'da yolcu otobüsü devrildi: 12 yaralı", "Yeni Şafak", 1.5),
            a("Van'da yolcu otobüsü şarampole yuvarlandı", "Habertürk", 1.6),
        ])
        XCTAssertEqual(lines.filter { $0.contains("KAAN") }.count, 1, "\(lines)")
        func e(_ titles: String...) -> Digest.Entry {
            let list = titles.map { a($0, "X") }
            return .init(article: list[0], line: list[0].title, related: list)
        }
        let news: Set<String> = ["van", "özel", "kaan"]
        // Two stories that only share a place, or a politician who speaks in one and is visited in the other, stay apart.
        XCTAssertFalse(Digest.sameTopic(e("Van'da yolcu otobüsü devrildi: 12 yaralı", "Van'da yolcu otobüsü şarampole yuvarlandı"),
                                        e("Van'da 4,1 büyüklüğünde deprem", "Van'da korkutan deprem"), news))
        XCTAssertFalse(Digest.sameTopic(e("Özgür Özel: Erken seçim şart", "Özgür Özel: Seçim bir an önce yapılmalı"),
                                        e("Mansur Yavaş, Özgür Özel'i ziyaret edecek", "Mansur Yavaş'tan Özgür Özel'e ziyaret"), news))
        XCTAssertTrue(Digest.sameTopic(e("KAAN'ın P1 prototipi ilk uçuşunu gerçekleştirdi", "Milli savaş uçağı KAAN ilk uçuşunu gerçekleştirdi"),
                                       e("Cumhurbaşkanı Erdoğan: Türkiye Yüzyılı, KAAN’ın kanatlarında yükselecek", "Cumhurbaşkanı Erdoğan'dan KAAN paylaşımı"), news))
    }

    // MARK: The story at the top

    func testTheStoryWithTheMostOutletsLatelyLeads() {
        func story(_ title: String, _ reports: [(String, Double)]) -> Story { Story(items: reports.map { a(title, $0.0, $0.1) }) }
        let old = story("Dün çok yazılan haber", [("NTV", 9), ("Sabah", 9), ("Karar", 9), ("T24", 9), ("Sözcü", 9)])
        let two = story("İki kaynaklı yeni haber", [("NTV", 0.2), ("Sabah", 0.3)])
        let three = story("Üç kaynaklı yeni haber", [("NTV", 0.5), ("Sabah", 1), ("Karar", 1.5)])
        XCTAssertEqual(Gundem.featured([old, two, three], now: now), three)
        // Nothing with three in two hours: the last day's most written about.
        XCTAssertEqual(Gundem.featured([two, old], now: now), old)
        let alone = story("Tek kaynaklı haber", [("NTV", 0.1)])
        XCTAssertNil(Gundem.featured([alone], now: now))
        // The same outlet twice is one; on a tie the newest leads.
        let twice = story("Aynı kaynak iki kez", [("NTV", 0.1), ("NTV", 0.2), ("Sabah", 0.3)])
        let newer = story("Üç kaynaklı daha yeni haber", [("BBC Türkçe", 0.1), ("Sabah", 1), ("Karar", 1.5)])
        XCTAssertEqual(Gundem.featured([twice, three, newer], now: now), newer)
    }

    // MARK: Bana Özel

    func testMoreAndLessChangeTheScoreAndCanBeTakenBack() throws {
        let story = a("Ankara metrosunda yeni istasyon açıldı", "Karar", link: "https://example.com/news")
        let like = a("Ankara metrosunda sefer saatleri değişti", "T24")
        var i = Interests()
        XCTAssertEqual(i.score(like), 0)
        i.rate(story, .more)
        XCTAssertEqual(i.rating(story), .more)
        XCTAssertGreaterThan(i.score(like), 0)
        XCTAssertEqual(i.score(a("Ankara bugün yağmurlu", "T24")), 0)
        i.rate(story, .less)
        XCTAssertEqual(i.rating(story), .less)
        XCTAssertLessThan(i.score(like), 0)
        // Kept across restarts without the address, taken back also after the headline changes.
        let data = try JSONEncoder().encode(i)
        XCTAssertFalse(String(decoding: data, as: UTF8.self).contains("example.com"))
        var back = try JSONDecoder().decode(Interests.self, from: data)
        back.rate(a("Değişti", "Karar", link: story.link), nil)
        XCTAssertNil(back.rating(story))
        XCTAssertEqual(back.score(like), 0)
    }

    func testReadingTeachesAndFades() {
        var i = Interests()
        let read = a("Galatasaray derbide üç golle kazandı", "NTV Spor")
        i.record(read, .open)
        i.record(read, .read)
        let learned = i.score(a("Galatasaray derbide yeni kaleciyle çıkıyor", "NTV Spor"))
        XCTAssertGreaterThan(learned, 0)
        i.decay(now: Date().addingTimeInterval(40 * 86_400))
        XCTAssertLessThan(i.score(a("Galatasaray derbide yeni kaleciyle çıkıyor", "NTV Spor")), learned)
        var bored = Interests()
        bored.record(read, .backOut)
        XCTAssertLessThan(bored.score(read), 0)
    }

    func testForYouFollowsTheReader() {
        let train = a("Hızlı tren hattında sefer sayısı artırılıyor", "Kent Postası")
        let library = a("Kütüphaneler gece yarısına kadar açık kalacak", "Ortak Gazete")
        let solar = a("Güneş paneli desteğinde başvuru süresi uzatıldı", "Yeni Satır")
        let pool: [ForYou.Candidate] = [train, library, solar].map { .init(article: $0, score: 0, why: "o") }
        func order(_ f: @escaping (Article) -> Double, read: Set<String> = [], followed: [String] = []) -> [String] {
            ForYou.rank(pool, filter: StoryFilter(AppSettings.usual), read: read, followed: followed, now: now, interest: f).map(\.lead.source)
        }
        XCTAssertEqual(order({ _ in 0 }, followed: ["Güneş paneli"]).first, "Yeni Satır")
        XCTAssertFalse(order({ _ in 0 }, read: [train.link]).contains("Kent Postası"))
        var i = Interests()
        i.rate(a("Kütüphaneler gece yarısına dek açık", "Günlük Bülten"), .more)
        XCTAssertEqual(order(i.score).first, "Ortak Gazete")
        i.rate(a("Kütüphaneler gece yarısına dek açık", "Günlük Bülten"), .less)
        XCTAssertNotEqual(order(i.score).first, "Ortak Gazete")
        // A strong "Daha az" takes it out.
        XCTAssertFalse(order { $0.source == "Ortak Gazete" ? -6 : 0 }.contains("Ortak Gazete"))
    }

    // MARK: Notifications, sections and outlets

    func testNoticesKeepTheLastFifty() {
        func n(_ minutes: Double, _ kind: Notice.Kind, _ title: String = "x") -> Notice {
            Notice(at: Date(timeIntervalSince1970: 1_800_000_000 + minutes * 60), kind: kind, lines: [.init(article: a(title, "NTV"), line: title)])
        }
        var list: [Notice] = []
        for m in 0..<60 { list = Notice.adding(n(Double(m), .breaking), to: list) }
        XCTAssertEqual(list.count, 50)
        XCTAssertEqual(list.first?.at, n(59, .breaking).at)
        // Tonight's bulletin written again replaces the waiting one.
        list = Notice.adding(n(100, .digest, "ilk"), to: [])
        list = Notice.adding(n(100, .digest, "son"), to: list)
        XCTAssertEqual(list.map { $0.lines[0].line }, ["son"])
    }

    /// Ege, Dec 28: stories open on the outlet's site until the reader is chosen. A choice already kept stays.
    func testStoriesOpenOnTheSiteUnlessChosen() throws {
        XCTAssertEqual(AppSettings().openMode, .inApp)
        for m in OpenMode.allCases {
            var s = AppSettings()
            s.openMode = m
            XCTAssertEqual(try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(s)).openMode, m)
        }
    }

    /// Ege, Dec 28: the KKTC section is gone. Who had it loses it quietly; words and the reader's own outlets stay.
    func testKKTCIsGone() throws {
        for id in ["KKTC", "s:kktc"] {
            XCTAssertNil(Topic.of(id))
            XCTAssertFalse(Topic.choosable.contains { $0.id == id })
            XCTAssertTrue(TopicAlerts.chosen([id]).isEmpty)
        }
        XCTAssertTrue((PUBLISHERS[.kktc] ?? []).isEmpty)
        XCTAssertFalse(Feeds.everyOutlet().contains { ["Yenidüzen", "Kıbrıs Gazetesi", "Yeni Bakış"].contains($0.name) })

        func read(_ json: String) throws -> AppSettings { try JSONDecoder().decode(AppSettings.self, from: Data(json.utf8)) }
        let old = try read(#"{"onboarded":true,"topics":["SPORTS","KKTC","s:gaming"],"widgetTopic":"KKTC","followed":["KKTC"],"customOutlets":[{"region":"KKTC","name":"Örnek","url":"https://ornek.example/rss"}]}"#)
        XCTAssertEqual(old.topics, ["SPORTS", "s:gaming"])
        XCTAssertEqual(old.widgetSection, Topic.top)
        XCTAssertEqual(old.followed, ["KKTC"])
        XCTAssertEqual(old.customOutlets.map(\.name), ["Örnek"])
        XCTAssertNotNil(Topic.of("k:KKTC"))
        // Their only section: none is picked, and the seven usual ones don't come in its place.
        XCTAssertEqual(try read(#"{"onboarded":true,"topics":["KKTC"]}"#).topics, [])

        // An older phone's list in the account doesn't bring it back.
        var phone = SyncedState(settings: old, saved: [], interests: "{}")
        phone = AccountFormat.apply(#"{"topics":{"t":"s","v":"TOP\nLATEST\ns:kktc"}}"#, to: phone)
        XCTAssertEqual(phone.settings.topics, [])
        phone = AccountFormat.apply(#"{"topics":{"t":"s","v":"TOP\nLATEST\nKKTC\nHEALTH"}}"#, to: phone)
        XCTAssertEqual(phone.settings.topics, ["HEALTH"])
    }

    func testShortTimes() {
        XCTAssertEqual(shortAgo(0), "")
        XCTAssertEqual(shortAgo(now + 5 * 60_000, now: now), shortAgo(now, now: now))
        XCTAssertNotEqual(shortAgo(now - 59 * 60_000, now: now), shortAgo(now - 60 * 60_000, now: now))
    }
}
