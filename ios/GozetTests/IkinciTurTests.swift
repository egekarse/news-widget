import XCTest

/// Ege's notes of Dec 27, with the cases of Android's DigestMixTest, HighlightsTest, TopicFilterTest, HouseBannerTest and NoticeFormatTest.
final class IkinciTurTests: XCTestCase {
    private let now: Int64 = 1_798_362_000_000  // 27 Dec 2026, 12:00 Istanbul
    private var n = 0
    private func a(_ title: String, _ source: String, _ ago: Double) -> Article {
        n += 1
        return Article(title: title, link: "https://ornek.example/\(n)", source: source, time: now - Int64(ago * 3_600_000))
    }

    private lazy var pendik = [
        a("Pendik'te 5 katlı binada korkutan patlama: İstanbul Valiliği'nden açıklama geldi", "Yeni Şafak", 2.0),
        a("Pendik'te iş yerinde patlama: 1'i ağır 4 yaralı", "BirGün", 2.2),
        a("Pendik'te binada patlama. Molozların altında kalan 4 kişi yaralandı", "NTV", 2.1),
        a("Pendik'te binada patlama: Yaralılar var", "Sözcü", 2.3),
    ]
    private lazy var muradiye = [
        a("Van'da depremlerin merkez üssü Muradiye afet bölgesi ilan edildi", "Milliyet", 1.0),
        a("Van'ın Muradiye ilçesi afet bölgesi ilan edildi", "Sözcü", 1.1),
        a("Van'ın Muradiye ilçesi genel hayata etkili afet bölgesi ilan edildi", "T24", 1.2),
        a("Muradiye, afet bölgesi ilan edildi", "Sabah", 1.3),
    ]
    private lazy var damage = [
        a("Van Muradiye'de hasar tespit çalışmaları tamamlandı", "NTV", 0.5),
        a("Van'ın Muradiye ilçesindeki depremlerin ardından hasar tespit çalışmaları tamamlandı", "Anadolu Ajansı", 0.6),
        a("Van'da hasar tespit çalışmaları tamamlandı", "TRT Haber", 0.7),
        a("Murat Kurum duyurdu: Van'daki depremlerin ardından hasar tespiti tamamlandı", "Cumhuriyet", 0.8),
    ]
    private lazy var others = [
        a("Merkez Bankası faiz kararını açıkladı: Politika faizi yüzde 38'e indi", "NTV", 3.0),
        a("Merkez Bankası politika faizini yüzde 38'e indirdi", "Habertürk", 3.1),
        a("TBMM'de bütçe görüşmeleri tamamlandı", "Sözcü", 4.0),
        a("Meclis'te 2027 bütçesi kabul edildi", "T24", 4.1),
        a("Fenerbahçe deplasmanda Konyaspor'u 2-0 yendi", "NTV", 5.0),
        a("Galatasaray'dan transfer açıklaması", "Sabah", 5.0),
        // Another Van story the same day: a bus crash is not the earthquake.
        a("Van'da yolcu otobüsü devrildi: 12 yaralı", "Yeni Şafak", 6.0),
        a("Van'da yolcu otobüsü şarampole yuvarlandı", "Habertürk", 6.1),
    ]

    func testOneEventOneLineAndAMix() {
        let lines = Digest.choose(Feeds.onePerStory(pendik + muradiye + damage + others), language: "tr", now: now, digest: true).map(\.line)
        XCTAssertEqual(lines.count, 3, "\(lines)")
        XCTAssertEqual(lines.filter { $0.contains("Muradiye") || $0.contains("hasar") }.count, 1, "\(lines)")
        XCTAssertLessThanOrEqual(lines.filter(Digest.incident).count, 2, "\(lines)")
        XCTAssertFalse(lines.contains(where: Digest.teaser), "\(lines)")
    }

    func testTwoGroupsOfOneEventAreOne() {
        let spread = Digest.termSpread(pendik + muradiye + damage + others)
        func entry(_ g: [Article]) -> Digest.Entry { .init(article: g[0], line: g[0].title, related: g) }
        XCTAssertTrue(Digest.sameEvent(entry(muradiye), entry(damage), spread))
        XCTAssertFalse(Digest.sameEvent(entry(damage), entry(Array(others.suffix(2))), spread))
        XCTAssertFalse(Digest.sameEvent(entry(pendik), entry(damage), spread))
    }

    func testTeasersGiveWayToTheNews() {
        for t in ["Pendik'te 5 katlı binada korkutan patlama: İstanbul Valiliği'nden açıklama geldi",
                  "Pendik'teki doğalgaz patlamasının güvenlik kamerası görüntüleri ortaya çıktı",
                  "Antalya'da dereye düşen 10 yaşındaki Murat'tan acı haber"] { XCTAssertTrue(Digest.teaser(t), t) }
        XCTAssertFalse(Digest.teaser("Pendik'te iş yerinde patlama: 1'i ağır 4 yaralı"))
        XCTAssertFalse(Digest.teaser("Van'ın Muradiye ilçesi afet bölgesi ilan edildi"))
        let lines = Digest.choose([Story(items: pendik)], language: "tr", now: now, digest: true).map(\.line)
        XCTAssertEqual(lines.count, 1)
        XCTAssertFalse(lines.contains(where: Digest.teaser), "\(lines)")
        // A breaking alert too; a teaser alone is better than nothing.
        XCTAssertEqual(Breaking.alertLine(pendik, "tr")?.line, "Pendik'te iş yerinde patlama: 1'i ağır 4 yaralı")
        XCTAssertNotNil(Breaking.alertLine([pendik[0]], "tr"))
    }

    func testEarthquakesCountAsDisasters() {
        XCTAssertTrue(Digest.incident("Van'da depremlerin merkez üssü Muradiye afet bölgesi ilan edildi"))
        XCTAssertTrue(Digest.incident("Van Muradiye'de hasar tespit çalışmaları tamamlandı"))
        XCTAssertFalse(Digest.incident("Meclis'te 2027 bütçesi kabul edildi"))
        XCTAssertFalse(Digest.incident("Seçim sonuçları açıklandı"))
    }

    /// Öne çıkan sends an accident only when it is strong: five or more outlets, or three or more dead.
    func testAWeakAccidentGivesWayToTheNextStory() {
        func crash(_ count: Int, _ title: String) -> Story {
            Story(items: (0..<count).map { a($0 % 2 == 0 ? title : title + " (Son dakika)", "Haber \($0)", 0.3) })
        }
        let bridge = Story(items: ["Kanal İstanbul köprüsünün tamamlanmasına son 30 metre", "Kanal İstanbul köprüsünde son 30 metre kaldı",
                                   "Kanal İstanbul köprüsünün tamamlanmasına 30 metre kaldı"].enumerated().map { a($1, "Gazete \($0)", 0.5) })
        func first(_ s: Story...) -> String? { Digest.choose(s, language: "tr", now: now, highlight: true).first?.line }
        let weak = "İstanbul Sarıyer'de zincirleme kaza: 9 kişi yaralandı"
        XCTAssertNil(first(crash(4, weak)))
        XCTAssertEqual(first(crash(4, weak), bridge)?.hasPrefix("Kanal İstanbul"), true)
        XCTAssertEqual(first(crash(5, weak), bridge)?.contains("zincirleme kaza"), true)
        XCTAssertEqual(first(crash(4, "İstanbul Sarıyer'de zincirleme kaza: 3 kişi öldü"), bridge)?.contains("zincirleme kaza"), true)
    }

    // MARK: Sections

    private func keeps(_ topic: String, _ title: String, _ source: String, search: Bool = false) -> Bool {
        TopicFilter.fits(topic, a(title, source, 1), search: search)
    }

    func testOyunIsAboutGames() {
        XCTAssertFalse(keeps("s:gaming", "Avengers: Secret Wars Çekimleri Başladı", "FRPNET"))
        XCTAssertFalse(keeps("s:gaming", "Harry Potter Dizisine Yeni Oyuncular Katıldı", "FRPNET"))
        XCTAssertFalse(keeps("s:gaming", "2026'nın En İyi Bilimkurgu Filmleri", "FRPNET"))
        XCTAssertFalse(keeps("s:gaming", "Marvel is Officially Rebooting The Hulk in 2027", "Polygon"))
        XCTAssertFalse(keeps("s:gaming", "Save 50% Off a 1-Year Paramount+ Premium (Ad-Free) Subscription", "IGN"))
        XCTAssertTrue(keeps("s:gaming", "Mass Effect 5 footage appears online, showing planned features", "IGN"))
        XCTAssertTrue(keeps("s:gaming", "Avengers oyunu için yeni DLC duyuruldu", "FRPNET"))
        XCTAssertTrue(keeps("s:gaming", "Elden Ring Nightreign için yeni güncelleme yayınlandı", "FRPNET"))
        XCTAssertTrue(keeps("s:gaming", "Anything at all", "Oyungezer"))
        XCTAssertFalse(keeps("s:gaming", "Google Play nedir, nasıl çalışır ve ne işe yarar - Pasquale Pillitteri", "Pasquale Pillitteri", search: true))
        XCTAssertTrue(keeps("s:gaming", "Yılın en iyi video oyunları belli oldu - NTV", "NTV", search: true))
    }

    func testOtherSectionsStayOnTheirSubject() {
        XCTAssertFalse(keeps("s:startups", "BEŞİKTAŞ'TAN İTALYA ÇIKARMASI! Transferde sıcak gelişme - Fanatik", "Fanatik", search: true))
        XCTAssertFalse(keeps("s:startups", "Beşiktaş'ta Italiano'nun listesi belli oldu: Girişimler kilitleyen hamle ortaya çıktı", "Halk TV", search: true))
        XCTAssertTrue(keeps("s:startups", "Yerli girişim 5 milyon dolar yatırım aldı", "Webrazzi", search: true))
        XCTAssertFalse(keeps("s:startups", "Paribu hacklendi: Para çekme işlemleri geçici olarak durduruldu - Swipeline", "Swipeline"))
        XCTAssertTrue(keeps("s:startups", "Fintek girişimi Colendi yeni yatırım turunu tamamladı", "Swipeline"))
        XCTAssertFalse(keeps("s:logistics", "Maserati’nin iki ikonik modeli Türkiye’ye geliyor", "Taşıma Dünyası"))
        XCTAssertTrue(keeps("s:logistics", "Liman konteyner trafiğinde rekor", "Taşıma Dünyası"))
        XCTAssertFalse(keeps("s:marketing", "TUSAŞ’tan KAAN’a yönelik eleştirilere yanıt", "Marketing Türkiye"))
        XCTAssertTrue(keeps("s:marketing", "Boyner yeni yıl reklam filmini yayınladı", "Marketing Türkiye"))
        XCTAssertFalse(keeps("s:marketing", "Friday, Dec. 18 Daily Cable News Ratings: Gutfeld! Wins Prime", "Adweek"))
        XCTAssertFalse(keeps("s:energy", "Tesla Delivers 1st Customer Cybercab Just Before Christmas", "CleanTechnica"))
        XCTAssertTrue(keeps("s:energy", "The world’s largest offshore wind farm just generated its first power", "Electrek"))
        XCTAssertFalse(keeps("s:crypto", "Microsoft Warns of Unpatched Windows File-Sharing Flaw", "The Defiant"))
        // No outlet stands in a section it was taken out of.
        XCTAssertFalse(TRADE_FEEDS["s:gaming"]!.contains { $0.name == "Bigumigu" })
        XCTAssertFalse(TRADE_FEEDS["s:aviation"]!.contains { $0.name == "Tolga Özbek" })
    }

    // MARK: Pictures

    func testAStoryPagesPicture() {
        XCTAssertEqual(PagePictureRule.pick(["http://a.example/1.jpg", "https://a.example/assets/logo.png", "https://a.example/2026/12/haber.jpg"]), "https://a.example/2026/12/haber.jpg")
        XCTAssertEqual(PagePictureRule.pick(["https://logo.example/2026/foto.webp?w=1200"]), "https://logo.example/2026/foto.webp?w=1200")
        for u in ["https://a.example/og-default.jpg", "https://a.example/default_image.png", "https://a.example/x.svg", "https://a.example/apple-touch-icon.png", ""] {
            XCTAssertNil(PagePictureRule.pick([u]), u)
        }
    }

    /// Always the picture, the summary, the text: a picture that stands second comes to the top.
    func testTheStorysPictureComesFirst() {
        func order(_ parts: [String]) -> [String] { PagePictureRule.leadFirst(parts) { $0.hasPrefix("pic") } }
        XCTAssertEqual(order(["text", "pic1", "text2", "pic2"]), ["pic1", "text", "text2", "pic2"])
        XCTAssertEqual(order(["pic1", "text", "pic2"]), ["pic1", "text", "pic2"])
        XCTAssertEqual(order(["text", "text2", "pic1"]), ["text", "text2", "pic1"])
        XCTAssertEqual(order(["text"]), ["text"])
        XCTAssertEqual(order([]), [])
    }

    func testAnOutletsOwnBannerLinks() {
        for u in ["https://bit.ly/4tJNENq", "https://www.sozcu.com.tr/", "https://www.sozcu.com.tr", "https://play.google.com/store/apps/details?id=x",
                  "https://www.hurriyet.com.tr/abonelik/"] { XCTAssertTrue(Promo.houseLink(u), u) }
        for u in ["", "https://www.sozcu.com.tr/pendik-te-binada-patlama-p393935", "https://image.hurimg.com/i/hurriyet/90/750x422/6b301e84.jpg"] {
            XCTAssertFalse(Promo.houseLink(u), u)
        }
        XCTAssertTrue(Promo.box.matches("post-inline-content-block"))
        XCTAssertFalse(Promo.box.matches("article-body news-photo"))
    }

    // MARK: Notifications

    func testAFollowedWordIsTheTitle() {
        XCTAssertEqual(NoticeFormat.wordTitle("deprem"), "Deprem")
        XCTAssertEqual(NoticeFormat.wordTitle("izmir"), "İzmir")
        XCTAssertEqual(NoticeFormat.wordTitle("\"hızlı tren\" "), "Hızlı tren")
        XCTAssertEqual(NoticeFormat.wordTitle("ıspanak"), "Ispanak")
        let story = [a("Kandilli: Ege Denizi'nde deprem", "NTV", 0)]
        XCTAssertEqual(NoticeFormat.matchedWord(story, ["Güneş paneli", "deprem"]), "deprem")
        XCTAssertNil(NoticeFormat.matchedWord(story, ["Güneş paneli"]))
        // "Daha fazla" on a notification knows its story from the address it opens.
        XCTAssertEqual(story[0].deepLink.flatMap(Article.init(deepLink:)), story[0])
    }
}
