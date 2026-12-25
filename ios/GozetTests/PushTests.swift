import XCTest

/// The server's message (ServerTest.kt on its branch writes the same form) against this reader's settings.
final class PushTests: XCTestCase {
    private func story() -> PushStory {
        PushStory(["v": "1", "id": "a-1", "r": "TURKIYE", "c": "politics", "t": "1700000000000", "n": "2", "f": "1", "l": "Meclis yeni yasayı kabul etti",
                   "a": "Meclis yeni yasayı kabul etti\thttps://bir.example/1\tBirinci\t1700000000\nYeni yasa Meclis'ten geçti, oylama gece bitti\thttps://iki.example/2\tİkinci\t1700000100"])!
    }
    private func settings(_ change: (inout AppSettings) -> Void = { _ in }) -> AppSettings {
        var s = AppSettings()
        s.acceptedTerms = AppSettings.termsVersion
        change(&s)
        return s
    }
    private func verdict(_ s: AppSettings, drop: Bool = false, sent: Bool = false, room: Int = 3, night: Bool = false) -> PushStory.Verdict {
        story().verdict(s, canDrop: drop, sent: { _ in sent }, room: room, night: night)
    }

    func testTheMessageIsRead() {
        XCTAssertEqual(story().articles.map(\.source), ["Birinci", "İkinci"])
        XCTAssertEqual(story().articles[1].time, 1_700_000_100_000)
        XCTAssertNil(PushStory(["v": "2", "id": "a", "l": "x", "a": "x\thttps://a.example\ts\t1"]))
        XCTAssertNil(PushStory(["v": "1", "id": "a", "l": "x", "a": "x\thttp://a.example\ts\t1"]))
        XCTAssertNil(PushStory(["url": "gozet://article"]))
    }

    func testAFittingStoryIsLoudAndTheRestSilentOrDropped() {
        let first = story().articles[0]
        XCTAssertEqual(verdict(settings()), .show("Meclis yeni yasayı kabul etti", first, loud: true))
        for (s, sent, room, night) in [(settings(), true, 3, false), (settings(), false, 0, false), (settings(), false, 3, true),
                                       (settings { $0.breaking = false }, false, 3, false), (settings { $0.mutedWords = ["yasa"] }, false, 3, false)] {
            XCTAssertEqual(verdict(s, sent: sent, room: room, night: night), .show("Meclis yeni yasayı kabul etti", first, loud: false))
            XCTAssertEqual(verdict(s, drop: true, sent: sent, room: room, night: night), .drop)
        }
        XCTAssertEqual(verdict(settings { $0.quietNights = false }, night: true), .show("Meclis yeni yasayı kabul etti", first, loud: true))
    }

    func testAnotherOutletSpeaksForAHiddenOne() {
        XCTAssertEqual(verdict(settings { $0.muted = ["Birinci"] }), .show("Yeni yasa Meclis'ten geçti, oylama gece bitti", story().articles[1], loud: true))
        XCTAssertEqual(verdict(settings { $0.muted = ["Birinci", "İkinci"] }, drop: true), .drop)
    }

    func testGroupsTellNothingAboutWordsAndOutlets() {
        func topics(_ filter: Bool = false, _ allowed: Bool = true, _ change: (inout AppSettings) -> Void = { _ in }) -> Set<String> {
            PushTopics.wanted(settings(change), allowed: allowed, canFilter: filter)
        }
        XCTAssertEqual(topics(), ["ios_son-dakika_TURKIYE_NORMAL_3"])
        XCTAssertEqual(topics { $0.sensitivity = .high; $0.alertsPerHour = 7; $0.quietNights = false }, ["ios_son-dakika_TURKIYE_HIGH_5", "ios_gece_TURKIYE_HIGH_5"])
        XCTAssertEqual(topics(false, false), [])
        XCTAssertEqual(topics { $0.breaking = false }, [])
        // Whoever hides something keeps the phone's own check until Apple's permission comes.
        XCTAssertEqual(topics { $0.mutedWords = ["futbol"] }, [])
        XCTAssertEqual(topics { $0.muted = ["Birinci"] }, [])
        XCTAssertEqual(topics(true) { $0.mutedWords = ["futbol"]; $0.muted = ["Birinci"] }, ["ios_son-dakika_TURKIYE_NORMAL_3"])
        XCTAssertEqual(PushTopics.wanted(AppSettings(), allowed: true, canFilter: true), [])
    }
}
