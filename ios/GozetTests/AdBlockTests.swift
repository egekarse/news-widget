import WebKit
import XCTest

/// Which rules of the public lists are kept, and that WebKit takes what is made of them.
final class AdBlockTests: XCTestCase {
    private let list = """
    [Adblock Plus 2.0]
    ! comment
    ||reklam.example^
    ||olcum.example^$third-party
    ||resim.example^$script,image
    ||yalniz-burada.example^$domain=haber.example
    ||cerceve.example^$subdocument
    ||yol.example/ads/*
    @@||izinli.example^
    ##.reklam-kutusu
    ##.reklam-kutusu
    ##div[id^="ad_"]
    ##.x:has-text(Reklam)
    #@#.reklam
    haber.example,~blog.example,çarşı.example##.manset-reklam
    genel.*##.y
    """

    private var rules: AdBlockRules { var r = AdBlockRules(); r.read(list); return r }

    func testOnlySimpleRulesAreKept() {
        XCTAssertEqual(rules.hosts, ["reklam.example", "olcum.example", "resim.example"])
        XCTAssertEqual(rules.generic, [".reklam-kutusu", #"div[id^="ad_"]"#])
        XCTAssertEqual(rules.sites, ["haber.example": [".manset-reklam"]])
    }

    @MainActor func testWebKitTakesTheRules() async throws {
        let parts = rules.parts(of: 3)
        XCTAssertEqual(parts.count, 2)
        for (i, p) in parts.enumerated() {
            let made = try await WKContentRuleListStore.default().compileContentRuleList(forIdentifier: "test-\(i)", encodedContentRuleList: p)
            XCTAssertNotNil(made)
        }
    }
}

/// Android's FeedbackTest: a message is sent once, also when the first answer was lost.
final class FeedbackTests: XCTestCase {
    private final class Fake: FeedbackStore, @unchecked Sendable {
        var kept: [String: String] = [:]
        var losesAnswer = false
        var hangs = false
        func create(_ id: String, kind: String, message: String) async throws -> Bool {
            if hangs { try await Task.sleep(for: .seconds(20)) }
            if kept[id] != nil { return false }
            kept[id] = kind + message
            if losesAnswer { losesAnswer = false; throw URLError(.networkConnectionLost) }
            return true
        }
        func confirm(_ id: String, kind: String, message: String) async throws -> Bool { kept[id] == kind + message }
    }

    func testAMessageIsSentOnce() async {
        let f = Fake(), id = UUID()
        f.losesAnswer = true
        var sent = await Feedback.send(issue: true, " Liste açılmıyor ", id: id, store: f)
        XCTAssertFalse(sent)
        sent = await Feedback.send(issue: true, "Liste açılmıyor", id: id, store: f)
        XCTAssertTrue(sent)
        XCTAssertEqual(f.kept, [id.uuidString.lowercased(): "issueListe açılmıyor"])
        // Other words under the same number were never sent.
        sent = await Feedback.send(issue: true, "Başka bir şey", id: id, store: f)
        XCTAssertFalse(sent)
    }

    func testEmptyLongAndLateOnesFail() async {
        let f = Fake()
        var sent = await Feedback.send(issue: false, "  \n", id: UUID(), store: f)
        XCTAssertFalse(sent)
        sent = await Feedback.send(issue: false, String(repeating: "a", count: 1501), id: UUID(), store: f)
        XCTAssertFalse(sent)
        f.hangs = true
        let began = Date()
        sent = await Feedback.send(issue: false, "Öneri", id: UUID(), store: f, limit: 0.3)
        XCTAssertFalse(sent)
        XCTAssertLessThan(Date().timeIntervalSince(began), 5)
    }
}
