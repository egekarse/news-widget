import XCTest

final class LogicTests: XCTestCase {
    private func a(_ title: String, _ source: String, link: String? = nil, minutesAgo: Int64 = 30, site: String = "") -> Article {
        Article(title: title, link: link ?? "https://\(Gundem.outletQuery(source)).com/\(abs(title.hashValue))", source: source,
                time: nowMillis() - minutesAgo * 60_000, site: site)
    }

    func testPatternsCompile() {
        // Touch every lazily built expression so a typo fails here, not in the app.
        _ = Gundem.isFiller("x"); _ = Gundem.vague("x"); _ = Gundem.highImpact("x")
        _ = AlertPriority.decisive("x"); _ = AlertPriority.isCritical("x"); _ = AlertPriority.publicMoney("x")
        _ = Classify.of(a("x", "y")); _ = Breaking.isMarked("x"); _ = Breaking.words("5,2 büyüklüğünde deprem 36 bin 521 lira")
        _ = Feeds.localHeadline("s:politics", a("Meclis toplandı", "X"))
    }

    func testFiller() {
        XCTAssertTrue(Gundem.isFiller("KPSS tercih kılavuzu yayımlandı"))
        XCTAssertTrue(Gundem.isFiller("Bugün hava nasıl olacak?"))
        XCTAssertTrue(Gundem.isFiller("Kızılcık Şerbeti yeni bölüm fragmanı"))
        XCTAssertFalse(Gundem.isFiller("Merkez Bankası politika faizini sabit tuttu"))
        XCTAssertFalse(Gundem.isFiller("Türkiye genelinde elektrik kesintisi yaşanıyor"))
    }

    func testCleanTitles() {
        XCTAssertEqual(Breaking.cleanTitle("SON DAKİKA | Meclis'te kabul edildi"), "Meclis'te kabul edildi")
        XCTAssertEqual(FeedParser.cleanGoogleTitle("Asgari ücret belli oldu - Hürriyet", "Hürriyet"), "Asgari ücret belli oldu")
        XCTAssertTrue(Breaking.isMarked("Son dakika: Ankara'da patlama"))
        XCTAssertFalse(Breaking.isMarked("Son dakikada gelen gol"))
    }

    func testClusterAndRank() {
        let t = [a("Asgari ücret 2027 için 32 bin 500 lira oldu", "Hürriyet")]
        let o = [
            a("2027 asgari ücret 32.500 lira olarak belirlendi", "Sözcü"),
            a("Asgari ücret belli oldu: 32 bin 500 lira", "CNN Türk"),
            a("İstanbul'da metro seferleri normale döndü", "Habertürk"),
        ]
        let stories = Gundem.rank(t, o)
        XCTAssertFalse(stories.isEmpty)
        XCTAssertEqual(Gundem.sourceCount(stories[0].items), 3)
        XCTAssertTrue(stories[0].lead.title.lowercased().contains("asgari"))
    }

    func testClassify() {
        XCTAssertEqual(Classify.of(a("Fenerbahçeli futbolcuya vergi cezası", "Habertürk")), "SPORTS")
        XCTAssertNil(Classify.of(a("Beşiktaş Belediyesi yeni parkı açtı", "Hürriyet")))
        XCTAssertEqual(Classify.of(a("Galatasaray derbiyi kazandı", "X", link: "https://www.ntv.com.tr/spor/123")), "SPORTS")
        XCTAssertTrue(Classify.hidden(a("Galatasaray'ın yeni transferi", "X"), topics: ["WORLD"]))
        XCTAssertFalse(Classify.hidden(a("Galatasaray'ın yeni transferi", "X"), topics: ["SPORTS"]))
    }

    func testAlertWords() {
        XCTAssertTrue(AlertPriority.disaster("Konya'da 5 katlı bina çöktü"))
        XCTAssertTrue(AlertPriority.decisive("Merkez Bankası politika faizini sabit tuttu"))
        XCTAssertFalse(AlertPriority.decisive("Faiz kararı ne zaman açıklanacak?"))
        XCTAssertTrue(Gundem.publicOutcome("6,1 büyüklüğünde deprem"))
    }

    func testSourceKeys() {
        XCTAssertEqual(Gundem.sourceKey(a("x", "Anadolu Ajansı")), "aa")
        XCTAssertEqual(Gundem.sourceKey(a("x", "AA")), "aa")
        XCTAssertEqual(Gundem.sourceKey(a("x", "Sozcu.com.tr")), "sozcu")
    }

    func testRSS() throws {
        let xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/" xmlns:content="http://purl.org/rss/1.0/modules/content/">
        <channel><title>Kanal</title><link>https://ornek.com</link>
        <item><title><![CDATA[Meclis yeni yasayı kabul etti]]></title><link>https://ornek.com/a</link>
        <pubDate>Tue, 22 Dec 2026 18:30:00 +0300</pubDate>
        <description><![CDATA[<p>Yasa &amp; düzenleme <b>kabul</b> edildi.</p><img src="https://ornek.com/p.jpg">]]></description></item>
        <item><title>İkinci haber</title><link>https://ornek.com/b</link><media:content url="https://ornek.com/m.jpg" medium="image"/>
        <pubDate>2026-12-22T15:00:00Z</pubDate></item>
        </channel></rss>
        """
        let list = FeedParser.parse(Data(xml.utf8), google: false)
        XCTAssertEqual(list.count, 2)
        XCTAssertEqual(list[0].title, "Meclis yeni yasayı kabul etti")
        XCTAssertEqual(list[0].summary, "Yasa & düzenleme kabul edildi.")
        XCTAssertEqual(list[0].image, "https://ornek.com/p.jpg")
        XCTAssertEqual(list[0].time, 1_797_953_400_000)
        XCTAssertEqual(list[1].image, "https://ornek.com/m.jpg")
        XCTAssertEqual(list[1].time, 1_797_951_600_000)
    }

    func testGoogleRSS() {
        let xml = """
        <rss><channel><item><title>Ateşkes ilan edildi - BBC Türkçe</title><link>https://news.google.com/rss/articles/abc</link>
        <source url="https://www.bbc.com">BBC Türkçe</source><pubDate>Tue, 22 Dec 2026 12:00:00 GMT</pubDate></item></channel></rss>
        """
        let list = FeedParser.parse(Data(xml.utf8), google: true)
        XCTAssertEqual(list.first?.title, "Ateşkes ilan edildi")
        XCTAssertEqual(list.first?.source, "BBC Türkçe")
        XCTAssertEqual(list.first?.site, "https://www.bbc.com")
    }

    func testAtom() {
        let xml = """
        <?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom"><title>T</title>
        <entry><title>Yeni çip tanıtıldı</title><link rel="alternate" type="text/html" href="https://ornek.com/cip"/>
        <link rel="enclosure" type="image/jpeg" href="https://ornek.com/c.jpg"/><updated>2026-12-22T10:00:00Z</updated>
        <summary>Kısa özet metni</summary></entry></feed>
        """
        let list = FeedParser.parse(Data(xml.utf8), google: false)
        XCTAssertEqual(list.first?.link, "https://ornek.com/cip")
        XCTAssertEqual(list.first?.image, "https://ornek.com/c.jpg")
        XCTAssertEqual(list.first?.summary, "Kısa özet metni")
    }

    func testPublishersGenerated() {
        XCTAssertGreaterThan(PUBLISHERS[.turkiye]?.count ?? 0, 10)
        XCTAssertNotNil(TRADE_FEEDS["WORLD"])
        XCTAssertEqual(Feeds.siteScope(Publisher(name: "Platin", url: "https://news.google.com/rss/search?q=site%3Aplatinonline.com+when%3A14d&hl=tr")), "platinonline.com")
    }

    func testGoogleURLs() {
        XCTAssertEqual(Feeds.googleURL(.turkiye, Topic.of("TOP")!), "https://news.google.com/rss?hl=tr&gl=TR&ceid=TR:tr")
        XCTAssertTrue(Feeds.googleURL(.turkiye, Topic.of("s:economy")!).contains("q=ekonomi%20when%3A2d"))
    }

    func testTimesAheadOfTheClockReadAsNow() {
        XCTAssertEqual(timeAgo(nowMillis() + 5 * 60_000), timeAgo(nowMillis()))
        XCTAssertNotEqual(timeAgo(nowMillis() - 5 * 60_000), timeAgo(nowMillis()))
        XCTAssertEqual(timeAgo(0), "")
    }

    func testSiteArticle() {
        XCTAssertEqual(SiteArticle.api("https://www.merlininkazani.com/10-dakikalik-yeni-tomb-raider-oynanis-videosu-haber-265286")?.absoluteString,
                       "https://www.merlininkazani.com/api/article/265286?includeBody=true")
        XCTAssertEqual(SiteArticle.api("https://merlininkazani.com/unlu-twitch-yayincisi-haber-265285?utm_source=rss")?.absoluteString,
                       "https://www.merlininkazani.com/api/article/265285?includeBody=true")
        XCTAssertNil(SiteArticle.api("https://www.hurriyet.com.tr/gundem/haber-43423574"))
        XCTAssertNil(SiteArticle.api("https://www.merlininkazani.com/oyun/haberler"))
        XCTAssertNil(SiteArticle.api("https://evil.example/merlininkazani.com/x-265286"))
        XCTAssertEqual(SiteArticle.html(#"{"bodyAvailable":true,"body":["<p>a</p>","<p>b</p>"]}"#), "<p>a</p><p>b</p>")
        XCTAssertNil(SiteArticle.html(#"{"bodyAvailable":false,"body":["x"]}"#))
    }

    func testSettingsSurviveNewAndUnknownFields() throws {
        let old = #"{"home":"SPAIN","topics":["SPORTS"],"breaking":false,"acceptedTerms":"2026-12-22","removed":1,"textScale":"bad"}"#
        let s = try JSONDecoder().decode(AppSettings.self, from: Data(old.utf8))
        XCTAssertEqual(s.home, .turkiye)
        XCTAssertEqual(s.topics, ["SPORTS"])
        XCTAssertFalse(s.breaking)
        XCTAssertTrue(s.digest)
        XCTAssertTrue(s.hasAccepted)
        XCTAssertEqual(s.textScale, 1.0)
        XCTAssertEqual(try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(s)), s)
    }

    /// A whole refresh ranks about this many headlines. Even unoptimised it has to stay well under the widget's time.
    func testRankingIsQuick() {
        let subjects = ["Meclis", "Bakanlık", "Belediye", "Merkez Bankası", "Valilik", "Mahkeme", "Üniversite", "Hastane", "Borsa", "Orman"]
        let verbs = ["yeni kararı açıkladı", "toplantı sonrası konuştu", "çalışmaları tamamladı", "inceleme başlattı", "raporu yayımladı"]
        let list = (0..<1300).map { i in
            a("\(subjects[i % 10]) \(["İzmir", "Ankara", "Bursa", "Konya", "Van", "Rize", "Muğla"][i % 7]) için \(i / 3) numaralı \(verbs[i % 5])", "Kaynak \(i % 27)")
        }
        let start = Date()
        _ = Gundem.rank(Array(list.prefix(30)), list)
        let seconds = Date().timeIntervalSince(start)
        print("RANKING \(String(format: "%.2f", seconds)) s")
        XCTAssertLessThan(seconds, 15)
    }

    func testHiddenOutletsAndWords() {
        var s = AppSettings.usual
        s.setMuted("Sözcü", true)
        s.mutedWords = ["TOGG"]
        let f = StoryFilter(s)
        XCTAssertFalse(f.shows(a("Meclis toplandı", "Sözcü")))
        XCTAssertFalse(f.shows(a("Meclis toplandı", "Sozcu.com.tr")))
        XCTAssertFalse(f.shows(a("Togg'un yeni modeli tanıtıldı", "Hürriyet")))
        XCTAssertTrue(f.shows(a("Meclis toplandı", "Hürriyet")))
        // Another outlet still carries it, so the story stays with that outlet's headline.
        let kept = f.apply([Story(items: [a("Meclis toplandı", "Sözcü"), a("Meclis bugün toplandı", "Hürriyet")]), Story(items: [a("Kanun çıktı", "Sözcü")])])
        XCTAssertEqual(kept.map(\.lead.source), ["Hürriyet"])
        s.setMuted("Sözcü", false)
        XCTAssertTrue(s.muted.isEmpty)
    }

    /// The headlines of Android's StoryClusterTest.
    private func groups(_ titles: [String]) -> [[String]] {
        Breaking.cluster(titles.enumerated().map { a($1, "Kaynak \($0)", link: "https://example.org/\($0)") }, keepAll: true).map { $0.map(\.title) }
    }

    func testOneDeathReportedManyWaysIsOneStory() {
        XCTAssertEqual(groups([
            "Sinema dünyası bir efsaneyi kaybetti: Clint Eastwood öldü",
            "Hollywood efsanesi Clint Eastwood 96 yaşında hayatını kaybetti",
            "Clint Eastwood hayatını kaybetti",
            "Oscarlı oyuncu ve yönetmen Clint Eastwood 96 yaşında hayatını kaybetti",
            "Hollywood'da bir devir kapandı: Oyuncu ve yönetmen Clint Eastwood 96 yaşında yaşamını yitirdi",
            "Clint Eastwood 96 yaşında aramızdan ayrıldı",
            "Hollywood'un kovboyu Clint Eastwood hayatını kaybetti",
            "Efsane isim Clint Eastwood hayatını kaybetti",
            "Sinema Tarihinde Bir Devir Kapandı: 4 Oscarlı Efsane Clint Eastwood 96 Yaşında Hayatını Kaybetti! - Beyazperde",
        ]).count, 1)
        XCTAssertEqual(groups([
            "Clint Eastwood, Oscar-winning Hollywood director, dies aged 96",
            "Clint Eastwood dead at 96",
            "Oscar-winning director and actor Clint Eastwood dead at 96",
            "Clint Eastwood, Hollywood Giant, Quiet Tough Guy, Dies at 96",
        ]).count, 1)
    }

    func testOtherStoriesAboutTheSamePersonStayApart() {
        let all = groups([
            "Clint Eastwood 96 yaşında hayatını kaybetti",
            "Clint Eastwood'un yeni filmi vizyona girdi",
            "Trump, Eisenkot ile Beyaz Saray'da görüştü",
            "Trump İran'ı yeni yaptırımlarla uyardı",
            "Trump, Eisenkot ile görüşmesinin ardından açıklama yaptı",
        ])
        XCTAssertFalse(all.contains { g in g.contains { $0.contains("vizyona") } && g.contains { $0.contains("kaybetti") } })
        XCTAssertFalse(all.contains { g in g.contains { $0.contains("İran") } && g.contains { $0.contains("Eisenkot") } })
    }

    func testTwoDifferentDeathsDoNotMerge() {
        XCTAssertEqual(groups([
            "Clint Eastwood 96 yaşında hayatını kaybetti",
            "Usta sanatçı Müjdat Gezen hayatını kaybetti",
            "Ünlü yazar 80 yaşında hayatını kaybetti",
        ]).count, 3)
    }

    func testAlertLinesTellTheNews() {
        XCTAssertFalse(Breaking.usableLine("İstanbul'da elektrikler ne zaman gelecek? 23 Aralık BEDAŞ planlı kesinti listesi"))
        XCTAssertFalse(Breaking.usableLine("İstanbul için kritik açıklama: İşte detaylar"))
        XCTAssertTrue(Breaking.usableLine("Ankara Keçiörengücü yarın Kocaelispor'u ağırlayacak"))
    }

    func testSamePictureInAnotherSize() {
        XCTAssertEqual(TextTools.pictureKey("https://a.com/u/kus-1024x683.jpg?w=5"), TextTools.pictureKey("https://a.com/u/kus.jpg"))
        XCTAssertNotEqual(TextTools.pictureKey("https://a.com/u/kus-1.jpg"), TextTools.pictureKey("https://a.com/u/kus-2.jpg"))
        XCTAssertEqual(TextTools.pictureKey("https://img.a.com/w_600/abc.jpg"), TextTools.pictureKey("https://img.a.com/w_1200,h_800/abc.jpg"))
        XCTAssertNotEqual(TextTools.pictureKey("https://a.com/images/123/original.jpg"), TextTools.pictureKey("https://a.com/images/456/original.jpg"))
        XCTAssertNotEqual(TextTools.pictureKey("https://a.com/resim.php?id=1"), TextTools.pictureKey("https://a.com/resim.php?id=2"))
    }

    func testWidgetListHasOneHeadlinePerStory() {
        let titles = ["Clint Eastwood 96 yaşında aramızdan ayrıldı", "Merkez Bankası faiz kararını açıkladı",
                      "Hollywood efsanesi Clint Eastwood 96 yaşında hayatını kaybetti", "Clint Eastwood hayatını kaybetti"]
        let list = titles.enumerated().map { Article(title: $1, link: "https://a.example/\($0)", source: "K\($0)", time: Int64($0)) }
        XCTAssertEqual(Feeds.onePerStory(list).map(\.lead.link), ["https://a.example/0", "https://a.example/1"])
    }

    func testSearchSortsLikeAndroid() {
        func a(_ id: String, _ source: String, _ t: Int64) -> Article { Article(title: id, link: "https://x.example/" + id, source: source, time: t) }
        let one = Story(items: [a("1", "A", 50)])
        let two = Story(items: [a("2", "A", 10), a("2b", "B", 90)])
        let three = Story(items: [a("3", "A", 70), a("3b", "B", 20)])
        XCTAssertEqual(SearchSort.relevant.order([one, two, three]).map(\.lead.title), ["1", "2", "3"])
        XCTAssertEqual(SearchSort.popular.order([one, three, two]).map(\.lead.title), ["2", "3", "1"])
        XCTAssertEqual(SearchSort.recent.order([one, two, three]).map(\.lead.title), ["2b", "3", "1"])
    }

    func testSearchFindsOutletsOnAnAsciiKeyboard() {
        let list = Feeds.directory(.tr)
        XCTAssertEqual(Set(list.map(\.name)).count, list.count)
        XCTAssertTrue(Feeds.matching("sozcu", in: list).contains { $0.name == "Sözcü" })
        XCTAssertTrue(Feeds.matching("webrazzi", in: list).contains { $0.name == "Webrazzi" })
        XCTAssertTrue(Feeds.matching("zzzz", in: list).isEmpty)
        XCTAssertEqual(Feeds.matching(" ", in: list).count, list.count)
    }

    func testFollowedWordsStandAlone() {
        XCTAssertTrue(Breaking.follows("Van'da kar yağışı", "van"))
        XCTAssertFalse(Breaking.follows("Vandalizm arttı, Tavan fiyat", "Van"))
        XCTAssertTrue(Breaking.follows("Merkez Bankası faizi açıkladı", "merkez bankası"))
        XCTAssertTrue(Breaking.follows("İSTANBUL için uyarı", "İstanbul"))
        XCTAssertFalse(Breaking.follows("Herhangi bir başlık", " "))
    }

    func testAddingWords() {
        XCTAssertEqual(AppSettings.adding("  Merkez   Bankası ", to: []), ["Merkez Bankası"])
        XCTAssertEqual(AppSettings.adding("İSTANBUL", to: ["istanbul"]), ["istanbul"])
        XCTAssertEqual(AppSettings.adding("a", to: []), [])
    }

    func testTypedSites() {
        XCTAssertEqual(Feeds.typedHost(" https://www.Reuters.com/world?x=1 "), "reuters.com")
        XCTAssertNil(Feeds.typedHost("reuters"))
        XCTAssertNil(Feeds.typedHost("ege@ornek.com"))
        XCTAssertEqual(Feeds.suggestedRegion("lemonde.fr"), .france)
        XCTAssertEqual(Feeds.suggestedRegion("ornek.co.uk"), .uk)
        XCTAssertNil(Feeds.suggestedRegion("bilinmeyen-site.com"))
    }

    func testOwnOutletsJoinTheFeed() {
        var s = AppSettings.usual
        s.customOutlets = [CustomOutlet(region: .spain, name: "Örnek", url: "https://ornek.es/feed")]
        s.theme = .black
        s.followed = ["Van"]
        Feeds.use(s)
        // Also one an older version kept under another country.
        XCTAssertTrue(Feeds.outlets(.turkiye).contains { $0.name == "Örnek" })
        XCTAssertFalse(Feeds.outlets(.spain).contains { $0.name == "Örnek" })
        Feeds.use(AppSettings.usual)
        XCTAssertFalse(Feeds.outlets(.turkiye).contains { $0.name == "Örnek" })
        XCTAssertEqual(try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(s)), s)
    }

    func testNightStoriesDoNotAlertInTheMorning() {
        AppGroup.defaults.removeObject(forKey: "alerts.sent")
        let st = a("Konya'da beş katlı bina çöktü, ekipler bölgede", "NTV")
        Store.remember(st, kind: Store.quietKind)
        XCTAssertTrue(Store.alreadySent(st))
        AppGroup.defaults.removeObject(forKey: "alerts.sent")
    }

    func testSnapshotRoundTrip() {
        let s = Story(items: [a("Başlık", "Kaynak")])
        Store.saveSnapshot(.init(stories: [s], updated: Date(), region: .turkiye, topic: "TOP"))
        XCTAssertEqual(Store.snapshot(.turkiye, "TOP")?.stories.first?.lead.title, "Başlık")
        XCTAssertNil(Store.snapshot(.spain, "TOP"))
    }
}
