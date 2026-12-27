import XCTest

/// What Halit's comments on build 18 asked for, as far as it can be told without a connection.
final class HalitTests: XCTestCase {
    private func story(_ title: String, _ source: String = "Bir", ago hours: Int64 = 1, link: String? = nil, summary: String = "") -> Article {
        Article(title: title, link: link ?? "https://\(abs(title.hashValue)).example/a", source: source, time: nowMillis() - hours * 3_600_000, summary: summary)
    }

    func testPromotionLinesLeaveTheStory() {
        for t in ["'u Favori Basketbol kaynağınız olarak kullanın", "Google'da Sözcü'yü tercih edilen kaynak olarak ekleyin",
                  "Add GameRant as a preferred source on Google", "Follow us on Google News for more", "WhatsApp kanalımıza katılın, haberleri kaçırmayın",
                  "BU HABERİ, T24 ABONELERİNİN DE SAĞLADIĞI KATKIYLA OKUYORSUNUZ. T24'E ABONE OL, BAĞIMSIZ GAZETECİLİĞİ DESTEKLE"] {
            XCTAssertTrue(Promo.matches(t), t)
        }
        for t in ["Avrupa'nın en güvenilir enerji kaynağı olarak görülen doğalgazda fiyatlar arttı.", "'O gün hepimiz oradaydık' diyen tanık olayı anlattı.",
                  "Google, yapay zekâ modellerinin kaynak olarak haber sitelerini kullandığını açıkladı.", "’Ya hep ya hiç’ dedi teknik direktör maçın ardından.",
                  "Telegram kanalı üzerinden dolandırıcılık yapan şebeke çökertildi.", "Bakan, öncelikli kaynak olarak kullanacağız dedi.",
                  "Kampanyaya abone olanlara devlet desteği verilecek.", "Gazete abonelerinin katkı payı bu yıl artırıldı."] {
            XCTAssertFalse(Promo.matches(t), t)
        }
    }

    func testAKnownFeedReplacesAGoogleSearchForTheSite() {
        let kept = Publisher(name: "Game Rant", url: Feeds.siteSearch("gamerant.com", .turkiye, window: "14d"))
        XCTAssertEqual(Feeds.host(of: kept), "gamerant.com")
        XCTAssertEqual(Feeds.mended(kept).url, "https://gamerant.com/feed/")
        // VG247's own feeds stopped: from Türkiye's edition, which hasn't its stories, to the American one, never to the feed.
        let vg = Feeds.mended(Publisher(name: "VG247", url: Feeds.siteSearch("vg247.com", .turkiye, window: "14d")))
        XCTAssertEqual(vg.url, Feeds.siteSearch("vg247.com", .usa, window: "14d"))
        XCTAssertEqual(Feeds.mended(vg), vg)
        XCTAssertEqual(Feeds.host(of: vg), "vg247.com")
        let unknown = Publisher(name: "Bir", url: Feeds.siteSearch("bir.example", .turkiye, window: "14d"))
        XCTAssertEqual(Feeds.mended(unknown), unknown)
        for h in ["gamespot.com", "vg247.com", "gamerant.com"] { XCTAssertNotNil(Feeds.known[h], h) }
        XCTAssertTrue(Feeds.usualFeeds("bir.example").contains("https://www.bir.example/feeds/news"))
        XCTAssertEqual(Feeds.editions("gamerant.com").first, .usa)
        XCTAssertEqual(Feeds.editions("sozcu.com.tr").first, .turkiye)
    }

    func testAFeedThatStopped() {
        XCTAssertFalse(Feeds.goesOn([story("Haziran haberi", ago: 24 * 180), story("Mayıs haberi", ago: 24 * 200)]))
        XCTAssertFalse(Feeds.goesOn([]))
        XCTAssertTrue(Feeds.goesOn([story("Eski", ago: 24 * 180), story("Dünkü", ago: 24)]))
        XCTAssertEqual(Feeds.recent([story("Eski", ago: 24 * 15), story("Yeni", ago: 24 * 13)]), 1)
    }

    func testGooglesCopyOfAStoryGoes() {
        let own = story("Yeni oyun duyuruldu", ago: 2, link: "https://a.example/1"), copy = story("Yeni oyun duyuruldu", ago: 2, link: "https://news.google.com/1")
        let other = story("Başka bir haber", link: "https://a.example/2")
        XCTAssertEqual(Feeds.oneOfEach([own, copy, other], source: "A").map(\.link), [other.link, own.link])
        XCTAssertEqual(Feeds.oneOfEach([own], source: "A")[0].source, "A")
    }

    func testTermsAndGooglesForm() {
        XCTAssertEqual(NewsQuery.terms("deprem  \"son dakika\" İzmir, Van"), ["deprem", "son dakika", "İzmir", "Van"])
        XCTAssertEqual(NewsQuery.terms("  \"\" "), [])
        var q = NewsQuery()
        q.words = "deprem \"son dakika\""
        q.without = "magazin"
        XCTAssertEqual(q.google(), "deprem \"son dakika\" -magazin")
        XCTAssertEqual(q.google(hosts: ["a.com", "b.com"]), "deprem \"son dakika\" -magazin (site:a.com OR site:b.com)")
        XCTAssertEqual(q.google(notHosts: ["a.com"]), "deprem \"son dakika\" -magazin -site:a.com")
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        q.when = .range
        q.from = Date(timeIntervalSince1970: 1_797_000_000)   // 2026-12-11
        q.to = Date(timeIntervalSince1970: 1_796_800_000)     // 2026-12-09, given the wrong way round
        XCTAssertEqual(q.google(calendar: cal), "deprem \"son dakika\" -magazin after:2026-12-08 before:2026-12-13")
        let span = q.span(calendar: cal)!
        XCTAssertEqual(span.upperBound - span.lowerBound + 1, 3 * 86_400_000)
    }

    func testFiltersOnThePhone() {
        var q = NewsQuery()
        q.words = "witcher songs"
        XCTAssertTrue(q.finds(story("The Witcher 3: Songs of the Past anlatıldı")))
        XCTAssertTrue(q.finds(story("Yeni ek paket", summary: "The Witcher 3 için Songs of the Past geldi")))
        XCTAssertFalse(q.finds(story("The Witcher dizisi")))
        q.without = "dizi"
        XCTAssertFalse(q.finds(story("Witcher songs: dizisi geliyor")))
        q = NewsQuery()
        q.words = "çıktı"
        XCTAssertTrue(q.finds(story("CIKTI alınan belgeler")))
        q.words = "van"
        XCTAssertTrue(q.finds(story("Van'da kar yolları kapattı")))
        XCTAssertFalse(q.finds(story("Divan toplandı")))
        q.when = .three
        XCTAssertFalse(q.finds(story("Van'da kar", ago: 80)))
        XCTAssertTrue(q.allows(story("Başka", ago: 3)))
    }

    /// "Bugün" begins at midnight, not a day ago.
    func testToday() {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        let noon = Date(timeIntervalSince1970: 1_796_990_400)
        let span = NewsQuery(when: .day).span(now: noon, calendar: cal)!
        XCTAssertEqual(span.lowerBound, Int64(noon.timeIntervalSince1970 - 43_200) * 1000)
        XCTAssertEqual(NewsQuery(words: "a", when: .three).google(), "a when:3d")
    }

    /// Words turn into chips and back.
    func testWordChips() {
        XCTAssertEqual(NewsQuery.adding("deprem ", to: ""), "deprem")
        XCTAssertEqual(NewsQuery.adding("\"son dakika\", Deprem", to: "deprem"), "deprem \"son dakika\"")
        XCTAssertEqual(NewsQuery.removing("son dakika", from: "deprem \"son dakika\" Van"), "deprem Van")
        XCTAssertTrue(NewsQuery.ended("deprem,"))
        XCTAssertFalse(NewsQuery.ended("deprem"))
        XCTAssertFalse(NewsQuery.ended("\"son,"), "the quotation is still open")
    }

    func testListingsAreNoStories() {
        XCTAssertTrue(Feeds.isListing("Güncel haberler, Tüm Haberler - Sözcü"))
        XCTAssertFalse(Feeds.isListing("Ankara'da yarın bazı yollar araç trafiğine kapatılacak"))
    }

    func testReadyAndFiltered() {
        var q = NewsQuery()
        XCTAssertFalse(q.ready || q.filtered)
        q.outlets = ["NTV"]
        XCTAssertTrue(q.ready && q.filtered)
        q.except = true
        XCTAssertFalse(q.ready)
        q = NewsQuery(words: "a", when: .week)
        XCTAssertTrue(q.ready && !q.filtered)
    }

    func testSavedSearchIgnoresCapitalsAndHats() {
        let st = Story(items: [story("İstanbul'da lâle zamanı", "Anadolu Ajansı")])
        for w in ["istanbul", "LALE", "ıstanbul lale", "anadolu"] { XCTAssertTrue(NewsQuery.matches(w, st), w) }
        XCTAssertFalse(NewsQuery.matches("ankara", st))
    }

    func testOlderPages() {
        XCTAssertEqual(Feeds.paged("https://havahaber.com/feed/", 2), "https://havahaber.com/feed/?paged=2")
        XCTAssertNil(Feeds.paged("https://www.hurriyet.com.tr/rss/anasayfa", 2), "its feed has no older pages")
        XCTAssertEqual(Feeds.paged("https://www.cntraveler.com/feed/rss", 2), "https://www.cntraveler.com/feed/rss?page=2")
        XCTAssertEqual(Feeds.paged("https://a.example/rss?cat=3&paged=2", 3), "https://a.example/rss?cat=3&paged=3")
        XCTAssertNil(Feeds.paged(Feeds.siteSearch("a.example", .usa, window: "7d"), 2))
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        let d = Date(timeIntervalSince1970: 1_797_000_000)
        XCTAssertEqual(Feeds.olderSearch("a.example", before: d, days: 14, calendar: cal), "site:a.example after:2026-11-27 before:2026-12-12")
        XCTAssertEqual(Feeds.olderSearch("a.example", before: d, days: nil, calendar: cal), "site:a.example before:2026-12-12")
    }

    func testLanguage() throws {
        XCTAssertEqual(AppSettings().language, .tr)
        XCTAssertEqual(try JSONDecoder().decode(AppSettings.self, from: Data(#"{"language":"XX"}"#.utf8)).language, .tr)
        XCTAssertEqual(try JSONDecoder().decode(AppSettings.self, from: Data(#"{"language":"BOTH"}"#.utf8)).language, .both)
        XCTAssertEqual(ContentLanguage.both.parts, [.tr, .en])
        XCTAssertEqual(Feeds.alternate([[1, 3, 5], [2]]), [1, 2, 3, 5])
        XCTAssertEqual(Feeds.general(.tr), Feeds.outlets(.turkiye))
        XCTAssertFalse(Feeds.general(.en).contains { $0.name == "Sözcü" })
        XCTAssertGreaterThanOrEqual(Feeds.english(Topic.top).count, 10)
        for t in Topic.choosable where t.id != Topic.kktc { XCTAssertTrue(Feeds.googleURL(.usa, t).contains("hl=en-US"), t.id) }
        // The Turkish edition asks what it always asked.
        XCTAssertEqual(ContentLanguage.tr.edition, .turkiye)
    }

    func testEnglishServicePiecesStayOut() {
        for t in ["How to watch the Ryder Cup online", "Wordle today: hints and answer", "Best Black Friday laptop deals", "Today's NYT Connections hints"] { XCTAssertTrue(Gundem.isFiller(t), t) }
        for t in ["EU agrees trade deal with India", "President resigns after protests", "Earthquake hits northern Japan"] { XCTAssertFalse(Gundem.isFiller(t), t) }
    }

    func testAnEnglishBreakingStoryAlerts() {
        let now = nowMillis()
        func a(_ t: String, _ s: String) -> Article { Article(title: t, link: "https://\(s).example/1", source: s, time: now - 10 * 60_000) }
        let list = [a("Breaking: 7.4-magnitude earthquake strikes northern Japan", "BBC News"), a("Powerful 7.4 magnitude earthquake hits northern Japan", "Al Jazeera"),
                    a("Northern Japan hit by magnitude 7.4 earthquake", "NPR"), a("7.4 magnitude earthquake shakes northern Japan coast", "CBC")]
        let picked = AlertPriority.candidates(top: list, outlets: list, AppSettings.usual, now: now)
        XCTAssertFalse(picked.isEmpty)
        XCTAssertNotNil(picked.first.flatMap { Breaking.alertLine($0.items, "en") })
    }

    func testManyOutletsAtOnce() {
        var s = AppSettings.usual
        s.setMuted("Diken", true)
        s.setMuted(["NTV", "Sözcü"], true)
        XCTAssertEqual(s.muted, ["Diken", "NTV", "Sözcü"])
        s.setMuted(["NTV", "Sözcü"], true)
        XCTAssertEqual(s.muted.count, 3)
        s.setMuted(["NTV", "Sözcü", "Diken"], false)
        XCTAssertEqual(s.muted, [])
    }

    func testMySourcesIsNoCategory() {
        XCTAssertFalse(Topic.choosable.contains { $0.id == Topic.mine })
        XCTAssertNotNil(Topic.of(Topic.mine))
    }
}
