import XCTest

/// The account's document must stay the one Android writes (Account.kt), so these texts are in Android's own form.
final class AccountTests: XCTestCase {
    private let android = #"{"topics":{"t":"s","v":"TOP\nLATEST\nSPORTS\ns:kktc\ns:yarin"},"theme":{"t":"s","v":"WALLPAPER"},"open_mode":{"t":"s","v":"BROWSER"},"open_mode_v2":{"t":"b","v":"true"},"voice":{"t":"s","v":"EMA"},"sensitivity":{"t":"s","v":"HIGH"},"alerts_per_hour":{"t":"i","v":"5"},"digest_times":{"t":"s","v":"540,1260"},"regions":{"t":"s","v":"TURKIYE,SPAIN"},"quiet_nights":{"t":"b","v":"false"},"feed_density":{"t":"i","v":"2"},"show_images":{"t":"b","v":"false"},"ad_block":{"t":"b","v":"false"},"reader_font":{"t":"s","v":"SANS"},"alert_words":{"t":"s","v":"Merkez Bankası\nTÜBİTAK"},"custom_outlets":{"t":"s","v":"TURKIYE\tÖrnek Gazete\thttps://ornek.example/feed"},"saved":{"t":"s","v":"Başlık\thttps://ornek.example/1\tÖrnek\t1700000000000\tÖzet\thttps://ornek.example/1.jpg\t"}}"#

    private func fresh() -> SyncedState { SyncedState(settings: AppSettings.usual, saved: [], interests: "{}") }
    private func value(_ raw: String, _ key: String) -> String? {
        let all = try? JSONSerialization.jsonObject(with: Data(raw.utf8)) as? [String: Any]
        return (all?[key] as? [String: Any])?["v"] as? String
    }

    func testAndroidsSettingsComeToThisPhone() {
        let s = AccountFormat.apply(android, to: fresh())
        XCTAssertEqual(s.settings.topics, ["SPORTS"])
        XCTAssertEqual(s.settings.theme, .system)
        XCTAssertEqual(s.settings.openMode, .browser)
        XCTAssertEqual(s.settings.density, 2)
        XCTAssertFalse(s.settings.showImages)
        XCTAssertFalse(s.settings.adBlock)
        XCTAssertFalse(s.settings.quietNights)
        XCTAssertFalse(s.settings.readerSerif)
        XCTAssertEqual(s.settings.digestTimes, [540, 1260])
        XCTAssertEqual(s.settings.sensitivity, .high)
        XCTAssertEqual(s.settings.alertsPerHour, 5)
        XCTAssertEqual(s.settings.followed, ["Merkez Bankası", "TÜBİTAK"])
        XCTAssertEqual(s.settings.customOutlets, [CustomOutlet(region: .turkiye, name: "Örnek Gazete", url: "https://ornek.example/feed")])
        XCTAssertEqual(s.saved, [Article(title: "Başlık", link: "https://ornek.example/1", source: "Örnek", time: 1_700_000_000_000, summary: "Özet", image: "https://ornek.example/1.jpg")])
        // Not in the account: stays as it was here.
        XCTAssertTrue(s.settings.breaking)
    }

    func testWhatThisPhoneDoesntKnowStaysInTheAccount() {
        var s = AccountFormat.apply(android, to: fresh())
        let same = AccountFormat.settings(s, held: android)
        for key in ["voice", "digest_times", "sensitivity", "alerts_per_hour", "regions", "theme", "open_mode", "saved", "custom_outlets"] {
            XCTAssertEqual(value(same, key), value(android, key), key)
        }
        // KKTC, which is gone, isn't written again; a section this phone doesn't know yet stays.
        XCTAssertEqual(value(same, "topics"), "TOP\nLATEST\nSPORTS\ns:yarin")
        s.settings.topics = ["s:culture"]
        s.settings.theme = .black
        s.saved = []
        let changed = AccountFormat.settings(s, held: same)
        XCTAssertEqual(value(changed, "topics"), "TOP\nLATEST\ns:culture\ns:yarin")
        XCTAssertEqual(value(changed, "theme"), "BLACK")
        XCTAssertEqual(value(changed, "saved"), "")
        XCTAssertEqual(value(changed, "voice"), "EMA")
        XCTAssertEqual(value(changed, "open_mode"), "BROWSER")
        XCTAssertEqual(AccountFormat.apply(changed, to: fresh()).settings.topics, ["s:culture"])
        // A first account from the iPhone has the two fixed sections too, or Android would lose them.
        XCTAssertTrue(value(AccountFormat.settings(fresh(), held: nil), "topics")!.hasPrefix("TOP\nLATEST\nWORLD"))
        XCTAssertEqual(AccountFormat.apply("bozuk", to: s), s)
    }

    func testLearnedScoresTravelInAndroidsForm() {
        var i = Interests()
        i.record(Article(title: "Merkez Bankası faiz kararını açıkladı", link: "a", source: "Örnek", time: 0), .save)
        var other = Interests()
        other.restore(i.snapshot)
        XCTAssertEqual(other.scores.count, i.scores.count)
        XCTAssertEqual(other.scores["src:Örnek"] ?? 0, 2, accuracy: 0.001)
        other.restore(#"{"src:x":50,"kind:y":-3,"avoid:a|b":-2,"_hearts":"z","odd":4,"_decay":\#(nowMillis())}"#)
        XCTAssertEqual(other.scores, ["src:x": 20, "avoid:a|b": -2])
    }

    private actor Memory: AccountStore {
        var record: AccountRecord?
        var writes = 0
        var down = false
        init(_ r: AccountRecord?) { record = r }
        func fail(_ on: Bool) { down = on }
        func load(_ uid: String) throws -> AccountRecord? { if down { throw URLError(.notConnectedToInternet) }; return record }
        func save(_ uid: String, settings: String, interests: String, at: Date) throws {
            if down { throw URLError(.notConnectedToInternet) }
            writes += 1
            record = AccountRecord(settings: settings, interests: interests, updated: at)
        }
        func remove(_ uid: String) throws { if down { throw URLError(.notConnectedToInternet) }; record = nil }
    }

    @MainActor private final class Phone {
        var state = SyncedState(settings: AppSettings.usual, saved: [], interests: "{}")
        var uid: String? = "u"
        let kept: UserDefaults
        lazy var sync = AccountSync(store: store, kept: kept, uid: { self.uid }, state: { self.state }, use: { self.state = $0 })
        let store: Memory
        init(_ store: Memory) {
            self.store = store
            let name = UUID().uuidString
            kept = UserDefaults(suiteName: name)!
        }
    }

    @MainActor func testSigningInBringsTheAccountsSettingsAndNeverOverwritesThem() async throws {
        let store = Memory(AccountRecord(settings: android, interests: "{}", updated: Date()))
        let phone = Phone(store)
        await store.fail(true)
        do { try await phone.sync.sync("u", signingIn: true); XCTFail("offline") } catch {}
        // The interrupted restore comes before any write.
        await store.fail(false)
        phone.state.settings.topics = ["HEALTH"]
        try await phone.sync.sync("u")
        XCTAssertEqual(phone.state.settings.topics, ["SPORTS"])
        var writes = await store.writes
        XCTAssertEqual(writes, 0)
        phone.state.settings.theme = .dark
        try await phone.sync.sync("u")
        try await phone.sync.sync("u")
        writes = await store.writes
        XCTAssertEqual(writes, 1)
        let kept = await store.record?.settings
        XCTAssertEqual(value(kept!, "theme"), "DARK")
        XCTAssertEqual(value(kept!, "voice"), "EMA")
        phone.uid = "other"
        do { try await phone.sync.sync("u"); XCTFail("another account") } catch {}
    }

    @MainActor func testDeletionNeedsAFreshProofAndStopsTheSync() async throws {
        let store = Memory(AccountRecord(settings: android, interests: "{}", updated: Date()))
        let phone = Phone(store)
        var steps: [String] = []
        func delete(_ proof: AccountSync.Proof) async throws {
            try await phone.sync.delete("u", proof: proof, revoke: { steps.append("revoke") }, identity: { steps.append("identity") })
        }
        do { try await delete(.init(uid: "u", at: Date().addingTimeInterval(-121))); XCTFail("old proof") } catch {}
        do { try await delete(.init(uid: "x", at: Date())); XCTFail("another person") } catch {}
        XCTAssertEqual(steps, [])
        XCTAssertFalse(phone.sync.deletionPending("u"))
        await store.fail(true)
        do { try await delete(.init(uid: "u", at: Date())); XCTFail("offline") } catch {}
        XCTAssertTrue(phone.sync.deletionPending("u"))
        await store.fail(false)
        phone.state.settings.theme = .black
        try await phone.sync.sync("u")
        let writes = await store.writes
        XCTAssertEqual(writes, 0, "nothing is written while a deletion waits")
        try await delete(.init(uid: "u", at: Date()))
        XCTAssertEqual(steps.last, "identity")
        let record = await store.record
        XCTAssertNil(record)
        XCTAssertFalse(phone.sync.deletionPending("u"))
    }

    func testRules() {
        XCTAssertTrue(AccountRules.strong("gozet2026"))
        XCTAssertFalse(AccountRules.strong("gozetgozet"))
        XCTAssertFalse(AccountRules.strong("goz2026"))
        XCTAssertTrue(AccountRules.isEmail(" deniz@ornek.com "))
        XCTAssertFalse(AccountRules.isEmail("deniz@ornek"))
        func link(_ s: String) -> Bool { AccountRules.isRegistration(URL(string: s)!) }
        XCTAssertTrue(link("https://pulse-9353c.firebaseapp.com/__/auth/links?link=x"))
        XCTAssertTrue(link("https://pulse-9353c.firebaseapp.com/__/auth/action?oobCode=x"))
        XCTAssertFalse(link("https://pulse-9353c.firebaseapp.com/__/auth/links"))
        XCTAssertFalse(link("http://pulse-9353c.firebaseapp.com/__/auth/links?link=x"))
        XCTAssertFalse(link("https://pulse-9353c.firebaseapp.com.ornek.com/__/auth/links?link=x"))
        XCTAssertFalse(link("https://a@pulse-9353c.firebaseapp.com/__/auth/links?link=x"))
        var w = AttemptWindow()
        let t = Date()
        for i in 0..<5 { XCTAssertEqual(w.wait(t.addingTimeInterval(Double(i))), 0); w.record(t.addingTimeInterval(Double(i))) }
        XCTAssertEqual(w.wait(t.addingTimeInterval(10)), 50, accuracy: 0.01)
        XCTAssertEqual(w.wait(t.addingTimeInterval(61)), 0)
    }
}
