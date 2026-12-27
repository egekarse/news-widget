import XCTest

/// Android's InboxAndPriorityTest and the settings around it: which stories interrupt, by the reader's frequency.
final class AlertTests: XCTestCase {
    private let now = nowMillis()
    private let quake = "Van'da 5,7 büyüklüğünde deprem"

    private func reports(_ title: String, _ count: Int) -> [Article] {
        (1...count).map { Article(title: title, link: "https://example.org/\($0)", source: "Gazete \($0)", time: now) }
    }
    private func spread(_ titles: String..., from: Int = 0) -> [Article] {
        titles.enumerated().map { i, t in Article(title: t, link: "https://example.org/s\(from + i)", source: "Kaynak \(from + i)", time: now) }
    }
    private func varied(_ t: String) -> [Article] { spread(t, "Son dakika: " + t, t + ", ekipler bölgede") }
    private func alerts(_ news: [Article], front: Bool = true, _ change: (inout AppSettings) -> Void = { _ in }) -> [Story] {
        var s = AppSettings.usual
        change(&s)
        return AlertPriority.candidates(top: front ? Array(news.prefix(1)) : [], outlets: news, s, now: now)
    }

    func testLabelsAndVolumeAloneDoNotInterruptEvenOnHigh() {
        for t in ["Son dakika: Fenerbahçe yeni transferini duyurdu", "Son dakika: Valilik duyurdu, okullar tatil edildi",
                  "Son dakika: İzmir'deki fabrikada patlama meydana geldi", "Son dakika: Ticari araçlarda kamera zorunluluğu ertelendi",
                  "Son dakika: Başkentte yasa dışı bahis operasyonu düzenlendi", "Son dakika: Merkez Bankası faiz kararını yarın açıklayacak",
                  "Son dakika: Merkez Bankası rezervlerini artırdı", "Son dakika: Ateşkes ilan edildi iddiası yalanlandı",
                  "Son dakika: İstanbul'da deprem tatbikatı 15.30'da başladı",
                  "Van'da 5,7 büyüklüğünde deprem: Dondurucu soğukta arama kurtarma çalışmaları sürüyor",
                  "Son dakika: Van'da 5,7 büyüklüğünde deprem anı kamerada", "Son dakika: Van'da 4,9 büyüklüğünde deprem",
                  "Son dakika: MHP'de kurultay tarihi belli oldu"] {
            for count in [1, 7] {
                XCTAssertTrue(alerts(reports(t, count)) { $0.singleBreaking = true; $0.sensitivity = .high }.isEmpty, "\(count) \(t)")
            }
        }
    }

    func testDecisiveReportsCanArriveEarlyButOneHeadlineDoesNotConfirmItself() {
        let marked = reports("Son dakika: " + quake, 1)
        XCTAssertTrue(alerts(marked).isEmpty)
        XCTAssertEqual(alerts(marked) { $0.singleBreaking = true }.count, 1)
        XCTAssertEqual(alerts(reports(quake, 2)).count, 1)
        XCTAssertTrue(alerts(reports(quake, 1) + reports(quake + " iddiası yalanlandı", 2).suffix(1)).isEmpty)
        XCTAssertEqual(alerts(reports("Gazze'de ateşkes yürürlüğe girdi", 2)).count, 1)
        XCTAssertTrue(alerts(reports("Son dakika: Gazze'de ateşkes görüşmeleri sürüyor", 7)).isEmpty)
    }

    func testFrequencyAndFrontPageDecide() {
        let same = reports("Başkentte yolcu uçağı düştü", 3)
        var three = same
        three[1].title += ", ekipler bölgede"
        XCTAssertEqual(alerts(three).count, 1)
        XCTAssertTrue(alerts(Array(three.prefix(2))).isEmpty)
        XCTAssertEqual(alerts(Array(three.prefix(2))) { $0.sensitivity = .high }.count, 1)
        XCTAssertTrue(alerts(three) { $0.sensitivity = .low }.isEmpty)
        XCTAssertTrue(alerts(same).isEmpty, "one wire headline")
        XCTAssertTrue(alerts(three) { $0.muted = ["Gazete 2"] }.isEmpty)
        XCTAssertTrue(alerts(three, front: false).isEmpty)
        XCTAssertEqual(alerts(three.map { var a = $0; a.title = "Son dakika: " + a.title; return a }, front: false).count, 1)
    }

    func testLocalEventsAlertWhenSeveralOutletsReportThem() {
        for t in ["Askeri kargo uçağı düştü", "Ankara-İstanbul otoyolunda zincirleme kaza", "Hatay'da 2 asker şehit oldu",
                  "Antalya'da orman yangını: 3 mahalle tahliye edildi", "İstanbul Boğazı gemi trafiğine kapatıldı",
                  "Kar nedeniyle Erzurum il genelinde okullar tatil edildi", "Belediye başkanı Ahmet Yılmaz gözaltına alındı",
                  "Borsa İstanbul'da devre kesici devreye girdi", "Dolar rekor kırdı, 45 lirayı aştı", "Ankara'da apartmanda doğalgaz patlaması"] {
            XCTAssertEqual(alerts(varied(t)).count, 1, t)
        }
        for t in ["Bakan Yerlikaya: emniyet müdürü görevden alındı", "Belediye başkan yardımcısı gözaltına alındı",
                  "Ankara'da elektrik kesintisi yaşanacak", "Borsa güne düşüşle başladı", "Kadıköy'de silahlı saldırı: 1 yaralı",
                  "Bakan yardımcısı görevden alındı"] {
            XCTAssertTrue(alerts(varied(t)).isEmpty, t)
        }
    }

    func testAStoryManyOutletsCarryAtOnceAlertsWhateverItIsAbout() {
        let release = spread("SON DAKİKA! Cem Küçük ve Tahir Sarıkaya tahliye edildi", "Son dakika: Cem Küçük ve Tahir Sarıkaya tahliye edildi",
                             "Cem Küçük ve Tahir Sarıkaya tahliye edildi", "Cem Küçük ve Tahir Sarıkaya cezaevinden çıktı")
        XCTAssertEqual(alerts(release).count, 1)
        XCTAssertTrue(alerts(Array(release.prefix(3))).isEmpty)
        XCTAssertTrue(alerts(release, front: false).isEmpty)
        XCTAssertTrue(alerts(spread("Ünlü şarkıcı Ayla Demir yeni albümünü duyurdu", "Ayla Demir yeni albümünü duyurdu, tarih belli",
                                    "Ayla Demir'in yeni albümü geliyor: şarkıcı duyurdu", "Şarkıcı Ayla Demir yeni albümünü sevenleriyle paylaştı")).isEmpty)
        XCTAssertEqual(alerts(spread("2027 asgari ücret belli oldu", "Son dakika: 2027 asgari ücret belli oldu",
                                     "2027 asgari ücret belli oldu: İşte yeni rakam", "Asgari ücret 2027 için belli oldu"), front: false).count, 1)
    }

    func testTheMostPressingStoryComesFirstAndOldOnesStayOut() {
        let plane = varied("Başkentte yolcu uçağı düştü")
        let quakes = spread(quake, "Son dakika: " + quake, from: 10)
        XCTAssertEqual(alerts(plane + quakes).first?.items.contains { $0.title.contains("deprem") }, true)
        XCTAssertTrue(alerts(quakes.map { var a = $0; a.time -= 2 * 3_600_000; return a }).isEmpty)
    }

    func testDigestTimes() throws {
        var s = AppSettings.usual
        s.setDigestTime(nil, 8 * 60 + 30)
        XCTAssertEqual(s.digestTimes, [510, 720, 1260])
        s.setDigestTime(720, 1260)
        s.setDigestTime(600, 660)
        s.setDigestTime(nil, 1440)
        XCTAssertEqual(s.digestTimes, [510, 720, 1260], "taken, unknown or impossible times change nothing")
        s.setDigestTime(1260, 0)
        XCTAssertEqual(s.digestTimes, [0, 510, 720])
        XCTAssertEqual(AppSettings.times([]), [720, 1260])
        XCTAssertEqual(try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(s)), s)
        let old = try JSONDecoder().decode(AppSettings.self, from: Data(#"{"alertsPerHour":40,"sensitivity":"other"}"#.utf8))
        XCTAssertEqual([old.alertsPerHour, old.digestTimes.count], [10, 2])
        XCTAssertEqual(old.sensitivity, .normal)
    }
}
