import XCTest

/// The cases of Android's DigestChoiceTest: headlines as Turkish outlets ran them on 23 and 24 December 2026.
final class DigestTests: XCTestCase {
    private let now = nowMillis()
    private func a(_ title: String, _ source: String, _ hoursAgo: Double, summary: String = "") -> Article {
        Article(title: title, link: "https://ornek.example/\(abs(title.hashValue))", source: source, time: now - Int64(hoursAgo * 3_600_000), summary: summary)
    }
    private func stories(_ list: [Article]) -> [Story] { Feeds.onePerStory(list) }

    override func setUp() { clear() }
    override func tearDown() { clear() }
    private func clear() { for k in ["alerts.sent", "digest.said"] { AppGroup.defaults.removeObject(forKey: k) } }

    func testEnglishLineIsForeignInTurkish() {
        XCTAssertTrue(Gundem.foreign("Merdan Yanardağ has been released", "tr"))
        XCTAssertFalse(Gundem.foreign("Merdan Yanardağ tahliye edildi", "tr"))
        XCTAssertFalse(Gundem.foreign("MSB: S-400'den çıkma süreci başladı", "tr"))
        XCTAssertFalse(Gundem.foreign("Merdan Yanardağ has been released", "en"))
        let mixed = stories([a("Merdan Yanardağ has been released", "BirGün", 1), a("Merdan Yanardağ tahliye edildi", "T24", 1)])
        XCTAssertEqual(Gundem.inLanguage(mixed, "tr").flatMap(\.items).map(\.source), ["T24"])
    }

    func testTeasersAreVague() {
        XCTAssertTrue(Gundem.vague("Yeni asgari ücret birçok ödemeyi değiştirecek: İşte 2027 tutarları"))
        XCTAssertTrue(Gundem.vague("İsa Karakaş asgari ücret zammı sonrası değişen 269 kalemi tek tek açıkladı"))
        XCTAssertTrue(Gundem.vague("Asgari ücrette kimsenin bilmediği 70 bin TL'lik detay: 3 destek devreye girdi"))
        XCTAssertFalse(Gundem.vague("Yeni asgari ücret belli oldu"))
        XCTAssertFalse(Gundem.vague("MSB'den S-400, F-35 ve CAATSA açıklaması"))
    }

    func testCapitalDottedIMatches() {
        XCTAssertTrue(Gundem.vague("Yeni tutarlar: İşte liste"))
        XCTAssertEqual(Rx("işte (\\w+)", ignoreCase: true).find("Belli oldu: İşte İstanbul")?.last, "İstanbul")
        // How the bare engine, which Android phones use too, reads it.
        let bare = try! NSRegularExpression(pattern: "işte", options: .caseInsensitive)
        let s = "İşte liste"
        print("REPLAY bare engine finds İşte: \(bare.firstMatch(in: s, range: NSRange(s.startIndex..., in: s)) != nil)")
    }

    func testDigestHasThreeSubjectsInTurkish() {
        let lines = Digest.choose(stories([
            a("Merdan Yanardağ has been released", "BirGün", 2.5),
            a("Merdan Yanardağ tahliye edildi", "Habertürk", 15.0),
            a("Gazeteci Merdan Yanardağ 14 ayın ardından tahliye edildi", "T24", 13.6),
            a("Yeni asgari ücret birçok ödemeyi değiştirecek: İşte 2027 tutarları", "BirGün", 2.2),
            a("Asgari ücretle değişti: İşsizlik maaşı, kıdem tazminatı, GSS primi", "Diken", 1.6),
            a("Asgari ücretle birlikte birçok ödeme kalemi değişti: İşte 2027'de yeni ödenekler", "Karar", 1.4),
            a("MSB: S-400'den çıkma süreci başladı", "NTV", 0.1),
            a("MSB'den S-400, F-35 ve CAATSA açıklaması", "Habertürk", 0.2),
            a("MSB açıkladı: S-400'lerin sahipliğinden çıkılma süreci başladı", "Sabah", 0.2),
            a("Hızlı tren hattında sefer sayısı artırılıyor", "Kent Postası", 1.0),
            a("Hızlı tren seferlerinin sayısı artırılıyor", "Günlük Bülten", 1.1),
        ]), language: "tr", now: now, digest: true).map(\.line)
        XCTAssertEqual(lines.count, 3, "\(lines)")
        XCTAssertFalse(lines.contains { Gundem.foreign($0, "tr") || Gundem.vague($0) }, "\(lines)")
        XCTAssertLessThanOrEqual(lines.filter { Breaking.norm($0).contains("asgari") }.count, 1)
    }

    func testDifferentPlacesAreDifferentSubjects() {
        func e(_ line: String) -> Digest.Entry { .init(article: a(line, "X", 1), line: line, related: []) }
        XCTAssertEqual(Digest.oneLinePerTopic([e("Van'da şiddetli deprem paniğe yol açtı"), e("İzmir'de şiddetli deprem paniğe yol açtı")]).count, 2)
        XCTAssertEqual(Digest.oneLinePerTopic([e("Asgari ücret yüzde 27 arttı"), e("Yeni asgari ücret ocak ayında yatacak")]).count, 1)
    }

    func testOfficialAnnouncementAlerts() {
        let reports = [
            a("SON DAKİKA | MSB açıkladı: S-400'lerin sahipliğinden çıkılma süreci başladı!", "Sabah", 0.02),
            a("MSB'den açıklama! S-400'lerde sahiplikten çıkış süreci başladı: ABD ile gemi görüşmesi sürüyor", "A Haber", 0.02),
            a("MSB’den S-400 açıklaması: S-400’lerin sahipliğinden çıkma sürecini başlattık", "Yeni Şafak", 0),
        ]
        XCTAssertEqual(AlertPriority.announced(reports, now: now).count, 3)
        XCTAssertTrue(AlertPriority.announced(Array(reports.prefix(2)), now: now).isEmpty)
        XCTAssertTrue(AlertPriority.announced(reports, now: now + 40 * 60_000).isEmpty)
        XCTAssertFalse(Breaking.alertLine(reports, "tr")?.line.hasPrefix("SON DAKİKA") ?? true)
        XCTAssertTrue(AlertPriority.official("MSB'den S-400, F-35 ve CAATSA açıklaması"))
        XCTAssertFalse(AlertPriority.official("MSB: Son bir haftada 23 terörist etkisiz hale getirildi"))
    }

    func testDigestCarriesWhatAnAlertSentButNotWhatAnEarlierDigestSaid() {
        let bus = [
            a("Van'da yolcu otobüsü buzlanan yolda devrildi: 1'i ağır 12 yaralı", "Yeni Şafak", 1.0),
            a("Van'da yolcu otobüsü devrildi: 13 kişi yaralandı", "NTV", 1.1),
        ]
        let other = [a("Hızlı tren hattında sefer sayısı artırılıyor", "Kent Postası", 1.0), a("Hızlı tren seferlerinin sayısı artırılıyor", "Günlük Bülten", 1.1)]
        func bulletin(_ list: [Article]) -> [Digest.Entry] {
            Digest.choose(stories(list), language: "tr", now: now, digest: true, said: { a in Store.digests().contains { $0.says(a) } })
        }
        func highlights(_ list: [Article]) -> [Digest.Entry] {
            Digest.choose(stories(list), language: "tr", now: now, said: { Store.alreadySent($0) })
        }
        Store.remember(bus[0], kind: "breaking", related: bus)
        XCTAssertTrue(bulletin(bus + other).contains { $0.line.contains("otobüs") })
        XCTAssertFalse(highlights(bus + other).contains { $0.line.contains("otobüs") })

        // The noon bulletin carried it: the evening one doesn't repeat it, but a new headline can come back.
        clear()
        let noon = Date(timeIntervalSinceNow: -60)
        Store.remember(Store.Bulletin(at: noon, entries: bulletin(bus)))
        XCTAssertFalse(bulletin(bus + other).contains { $0.line.contains("otobüs") })
        XCTAssertTrue(Store.alreadySent(bus[1]))
        let update = [a("Van'daki otobüs kazasında ölü sayısı 3'e yükseldi, sürücü gözaltına alındı", "Habertürk", 0.2),
                      a("Van otobüs kazası: hayatını kaybedenlerin sayısı 3 oldu", "Sözcü", 0.3)]
        let lines = bulletin(bus + update + other).map(\.line)
        XCTAssertFalse(lines.contains { $0.hasPrefix("Van'da yolcu") }, "\(lines)")
        XCTAssertTrue(lines.contains { $0.contains("otobüs") }, "\(lines)")

        // A bulletin that is still waiting is written anew, and forgotten when the reader switches it off.
        Store.remember(Store.Bulletin(at: noon.addingTimeInterval(7200), entries: bulletin(update)))
        XCTAssertFalse(Store.alreadySent(update[0]))
        XCTAssertEqual(Store.digests().count, 2)
        Store.forgetWaitingDigests()
        XCTAssertEqual(Store.digests().count, 1)
    }

    func testASummarySentenceStandsInForATeaser() {
        let teaser = a("Emekliler merak ediyordu: İşte yeni tutar", "Karar", 1, summary: "Kısa. En düşük emekli aylığı ocakta 24 bin lira olacak. Detaylar haberimizde.")
        let picks = Digest.choose(stories([teaser, a("Emekli aylığı merak ediliyordu: İşte tutar", "T24", 1)]), language: "tr", now: now, digest: true)
        XCTAssertEqual(picks.map(\.line), ["En düşük emekli aylığı ocakta 24 bin lira olacak."])
    }
}
