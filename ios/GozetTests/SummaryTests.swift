import XCTest

/// Ported from SummaryStreamTest, SharedSummariesTest, LocalSummaryTest and EditorialTest. The keys were worked out apart
/// from this code, by Android's rules: both phones have to find the same summary.
final class SummaryTests: XCTestCase {
    func testTheSameStoryHasAndroidsKey() {
        let key = "3c0e24a0b38f8e7d458a7d19ab6dec17_a"
        XCTAssertEqual(SummaryText.key("a", "https://www.Example.org/Story/one/?utm_source=rss&id=5&oc=3#top"), SummaryText.key("a", "example.org/Story/one/?id=5"))
        XCTAssertEqual(SummaryText.key("a", " HTTP://example.org/Story/one?id=5&utm_medium=x "), key)
        XCTAssertEqual(SummaryText.key("https://example.org/Story/one?id=5", in: .original), key)
        XCTAssertEqual(SummaryText.key("https://example.org/Story/one?id=5", in: .tr), "01d63e520cde97916771e31bc60e10f4_a")
        XCTAssertEqual(SummaryText.key("h", "https://news.google.com/rss/articles/CBMiX?oc=5&hl=tr"), "53212426a7d60f0c23db66775433704a_h")
        XCTAssertEqual(SummaryText.key("a", "https://www.example.org/story/?utm_source=rss"), "81d1719fbc05f306bc77f71da11c1970_a")
    }

    func testAParagraphStillRendersAsThreePoints() {
        let lines = ["İstanbul’daki asayiş denetiminde 1.160 kişi gözaltına alındı.", "Aralarında aranan 733 kişi vardı.", "Polis 13 ruhsatsız tabanca buldu."]
        let expected = lines.map { "• " + $0 }.joined(separator: "\n")
        XCTAssertEqual(SummaryText.formatted(lines.joined(separator: " ")), expected)
        XCTAssertEqual(SummaryText.formatted(expected), expected)
        XCTAssertEqual(SummaryText.formatted("1. " + lines.joined(separator: "\n- ")), expected)
        XCTAssertNil(SummaryText.formatted(lines[0]))
        XCTAssertNil(SummaryText.formatted(Array(repeating: lines[0], count: 3).joined(separator: "\n")))
        XCTAssertNil(SummaryText.formatted(lines.map { $0 + String(repeating: "x", count: 500) }.joined(separator: "\n")))
        XCTAssertEqual(SummaryText.points("Toplantıya Prof. Ayşe Demir katıldı. Karar yarın açıklanacak."), ["Toplantıya Prof. Ayşe Demir katıldı.", "Karar yarın açıklanacak."])
        XCTAssertTrue(SummaryText.prompt("Turkish").contains("olayın adını"))
        XCTAssertFalse(SummaryText.prompt("English").contains("olayın adını"))
    }

    private func stream(_ parts: [SummaryText.Part]) -> AsyncStream<SummaryText.Part> {
        AsyncStream { c in parts.forEach { c.yield($0) }; c.finish() }
    }

    func testShowsBeforeTheEndAndRejectsCutAnswers() async throws {
        var seen: [String] = []
        let full = try await SummaryText.assemble(stream([.init(text: "• Kurul"), .init(text: " kararını açıkladı.\n• Yeni"),
                                                          .init(text: " tarife yarın başlıyor.", end: .stop)])) { seen.append($0) }
        XCTAssertEqual(full, "• Kurul kararını açıkladı.\n• Yeni tarife yarın başlıyor.")
        XCTAssertEqual(seen.first, "• Kurul")
        XCTAssertEqual(seen.last, full)
        for end in [nil, SummaryText.Part.End.other] {
            let cut = try await SummaryText.assemble(stream([.init(text: "• Kurul kararını henüz açıklama"), .init(text: "", end: end)])) { _ in }
            XCTAssertNil(cut)
        }
    }

    private actor Store {
        var kept: [String: String] = [:]
        var calls = 0
        func read(_ id: String) -> SummaryLookup { kept[id].map(SummaryLookup.hit) ?? .missing }
        func put(_ id: String, _ t: String) -> String { if kept[id] == nil { kept[id] = t }; return kept[id]! }
        func call() { calls += 1 }
    }

    func testASecondPhoneAndConcurrentOpensUseTheFirstSummary() async {
        let store = Store()
        func phone() -> SharedSummaries { SharedSummaries(read: { await store.read($0) }, publish: { await store.put($0, $1) }) }
        let first = phone()
        let key = SummaryText.key("a", "https://www.example.org/story?utm_source=rss")
        let all = await withTaskGroup(of: String?.self) { g in
            for _ in 0..<4 { g.addTask { await first.resolve(key) { await store.call(); await Task.yield(); return "summary" } } }
            var out: [String?] = []
            for await r in g { out.append(r) }
            return out
        }
        XCTAssertEqual(all, Array(repeating: "summary", count: 4))
        let again = await phone().resolve(SummaryText.key("a", "https://example.org/story#top")) { await store.call(); return "other" }
        XCTAssertEqual(again, "summary")
        let calls = await store.calls
        XCTAssertEqual(calls, 1)
    }

    func testAFailedReadNeverAsksGemini() async {
        let store = Store()
        let offline = SharedSummaries(read: { _ in .unavailable }, publish: { await store.put($0, $1) })
        let none = await offline.resolve("story") { await store.call(); return "text" }
        XCTAssertNil(none)
        let redirect = SharedSummaries(read: { $0 == "google" ? .hit("old") : .missing }, publish: { $1 })
        let old = await redirect.resolve("direct", other: "google") { await store.call(); return "text" }
        XCTAssertEqual(old, "old")
        let race = SharedSummaries(read: { _ in .missing }, publish: { _, _ in "winner" })
        let winner = await race.resolve("story") { "my draft" }
        XCTAssertEqual(winner, "winner")
        let calls = await store.calls
        XCTAssertEqual(calls, 0)
    }

    func testTheStorysOwnSentences() {
        let paragraphs = [
            "Merkez Bankası politika faizini yüzde 45'ten yüzde 42,5'e indirdi. Karar piyasa beklentisiyle uyumlu oldu.",
            "Banka açıklamasında enflasyonun ana eğiliminin gerilediğini belirtti. Kurul, faiz kararlarını veri akışına göre vereceğini söyledi.",
            "Ayrıca toplantıya katılan üyelerin isimleri paylaşılmadı. Haberin devamı için tıklayın.",
            "Ekonomistler bir sonraki toplantıda da faiz indirimi bekliyor. Dolar kuru karar sonrası yatay seyretti.",
        ]
        let text = LocalSummary.of("Merkez Bankası faizi indirdi", paragraphs) ?? ""
        let lines = text.components(separatedBy: "\n")
        XCTAssertTrue((3...4).contains(lines.count), text)
        XCTAssertTrue(lines.allSatisfy { $0.hasPrefix("• ") })
        XCTAssertTrue(lines[0].contains("politika faizini"))
        let whole = paragraphs.joined(separator: " ")
        let order = lines.compactMap { whole.range(of: $0.dropFirst(2))?.lowerBound }
        XCTAssertEqual(order, order.sorted())
        XCTAssertEqual(order.count, lines.count)
        XCTAssertFalse(text.contains("tıklayın"))
        XCTAssertFalse(text.contains("Ayrıca"))
        XCTAssertNil(LocalSummary.of("Başlık", ["Tek cümlelik kısa bir haber metni burada yer alıyor."]))
        XCTAssertTrue(SummaryText.fits(.tr, whole))
        XCTAssertFalse(SummaryText.fits(.en, whole))
    }

    func testOnlyWholeSentencesOfBuiltInOutletsReplaceAHeadline() {
        let policy = "Merkez Bankası politika faizini sabit tuttu"
        let a = Article(title: policy, link: "a", source: "A", time: 0)
        let sentence = "Kurul önümüzdeki ay tekrar toplanacak."
        XCTAssertEqual(Editorial.candidates(a, "\(policy). \(sentence) İşte detaylar için tıklayın. Son açıklamada uzmanlar..."), [sentence])
        XCTAssertTrue(Editorial.candidates(a, "Başvurular yarın sabah saatlerinde yeniden").isEmpty)
        XCTAssertTrue(Editorial.allowed("https://webrazzi.com/haber"))
        XCTAssertFalse(Editorial.allowed("https://webrazzi.com.example.org/haber"))
        XCTAssertFalse(Editorial.allowed("https://someone@webrazzi.com/haber"))
        XCTAssertFalse(Editorial.allowed("http://webrazzi.com/haber"))
        XCTAssertEqual(Editorial.choice(" 1\n", [sentence]), sentence)
        XCTAssertEqual(Editorial.choice("0", [sentence]), "")
        XCTAssertNil(Editorial.choice("2", [sentence]))
        XCTAssertNil(Editorial.choice("Kurul toplandı", [sentence]))
    }

    func testAUsedUpAllowanceIsKnown() {
        struct Full: Error, CustomStringConvertible { let description = "BackendError(httpResponseCode: 429, status: RESOURCE_EXHAUSTED)" }
        XCTAssertTrue(SummaryText.isQuota(Full()))
        XCTAssertFalse(SummaryText.isQuota(URLError(.notConnectedToInternet)))
    }
}
