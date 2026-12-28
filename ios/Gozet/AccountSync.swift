import CryptoKit
import Foundation

/// What an account keeps: the same document as Android's (Account.kt, users/{uid} with "settings", "interests" and
/// "updatedAt"), so one account works on both phones. Settings are a JSON text of {key: {"t": "b|i|l|s", "v": text}}.
struct SyncedState: Equatable {
    var settings: AppSettings
    var saved: [Article]
    /// What Bana Özel learned, in Android's own form.
    var interests: String
}

enum AccountFormat {
    /// One of Android's keys that this phone reads and writes too. `put` gets the text the account holds, for what this phone doesn't know in it.
    private struct Field {
        let key: String
        let type: String
        let get: (SyncedState, String) -> String
        let set: (inout SyncedState, String) -> Void
    }

    private static func flag(_ key: String, _ path: WritableKeyPath<AppSettings, Bool>) -> Field {
        Field(key: key, type: "b", get: { s, _ in String(s.settings[keyPath: path]) }, set: { s, v in if let b = Bool(v) { s.settings[keyPath: path] = b } })
    }

    private static func list(_ key: String, _ path: WritableKeyPath<AppSettings, [String]>) -> Field {
        Field(key: key, type: "s", get: { s, _ in s.settings[keyPath: path].joined(separator: "\n") }, set: { s, v in s.settings[keyPath: path] = lines(v) })
    }

    /// A choice with other names on Android. A name this phone doesn't know changes nothing.
    private static func choice<T: Hashable>(_ key: String, _ path: WritableKeyPath<AppSettings, T>, _ names: [(T, String)]) -> Field {
        Field(key: key, type: "s", get: { s, _ in names.first { $0.0 == s.settings[keyPath: path] }?.1 ?? "" },
              set: { s, v in if let n = names.first(where: { $0.1 == v }) { s.settings[keyPath: path] = n.0 } })
    }

    private static func lines(_ s: String) -> [String] {
        s.components(separatedBy: "\n").filter { !$0.allSatisfy(\.isWhitespace) }
    }

    private static let fields: [Field] = [
        Field(key: "topics", type: "s", get: { s, held in Topics.write(s.settings.topics, held) }, set: { s, v in s.settings.topics = Topics.read(v) }),
        // WALLPAPER is Android's name for following the phone's light and dark.
        choice("theme", \.theme, [(.system, "WALLPAPER"), (.light, "LIGHT"), (.dark, "DARK"), (.black, "BLACK")]),
        choice("open_mode", \.openMode, [(.reader, "READER"), (.inApp, "IN_APP"), (.browser, "BROWSER")]),
        flag("ad_block", \.adBlock), flag("show_images", \.showImages),
        Field(key: "feed_density", type: "i", get: { s, _ in String(s.settings.density) }, set: { s, v in s.settings.density = v == "2" ? 2 : 1 }),
        list("muted_words", \.mutedWords), list("alert_words", \.followed), list("muted", \.muted),
        Field(key: "custom_outlets", type: "s", get: { s, _ in s.settings.customOutlets.map { "\($0.region.rawValue)\t\(one($0.name))\t\(one($0.url))" }.joined(separator: "\n") },
              set: { s, v in
                  s.settings.customOutlets = lines(v).compactMap { l in
                      let p = l.components(separatedBy: "\t")
                      guard p.count >= 3, let r = Region(rawValue: p[0]) else { return nil }
                      return CustomOutlet(region: r, name: p[1], url: p[2])
                  }
              }),
        choice("sort", \.sort, [(.relevant, "TOP"), (.popular, "POPULAR"), (.recent, "RECENT")]),
        flag("quiet_nights", \.quietNights), flag("reading_default", \.readerTextOnly),
        choice("reader_font", \.readerSerif, [(true, "SERIF"), (false, "SANS")]),
        choice("reader_theme", \.readerTheme, [(.app, "APP"), (.paper, "PAPER"), (.dark, "DARK"), (.black, "BLACK")]),
        flag("breaking", \.breaking), flag("digest", \.digest), flag("highlights", \.highlights), flag("personalize", \.personalize),
        choice("sensitivity", \.sensitivity, [(.low, "LOW"), (.normal, "NORMAL"), (.high, "HIGH")]), flag("single_breaking", \.singleBreaking),
        Field(key: "alerts_per_hour", type: "i", get: { s, _ in String(s.settings.alertsPerHour) },
              set: { s, v in if let n = Int(v) { s.settings.alertsPerHour = min(10, max(1, n)) } }),
        // No time at all is Günün Özeti turned off.
        Field(key: "digest_times", type: "s", get: { s, _ in s.settings.digestTimes.map(String.init).joined(separator: ",") }, set: { s, v in
            let times = v.split(separator: ",").compactMap { Int($0) }
            if times.isEmpty { s.settings.digest = false } else { s.settings.digestTimes = AppSettings.times(times) }
        }),
        choice("voice", \.voice, [(.yazgi, "YAZGI"), (.ema, "EMA"), (.phone, "PHONE")]),
        Field(key: "speech_rate", type: "i", get: { s, _ in String(s.settings.speechRate) },
              set: { s, v in if let n = Int(v) { s.settings.speechRate = min(300, max(50, n)) } }),
        choice("content_language", \.language, ContentLanguage.allCases.map { ($0, $0.rawValue) }),
        flag("world_international", \.internationalWorld), flag("ai_summary", \.aiSummary),
        Field(key: "summary_language", type: "s", get: { s, _ in s.settings.summaryLanguage }, set: { s, v in s.settings.summaryLanguage = v }),
        Field(key: "saved", type: "s", get: { s, _ in Saved.write(s.saved) }, set: { s, v in s.saved = Saved.read(v) }),
    ]

    /// Android reads open_mode only beside this mark.
    private static let openModeMark = "open_mode_v2"

    private static func one(_ s: String) -> String { s.split(whereSeparator: \.isWhitespace).joined(separator: " ") }

    private static func parse(_ raw: String?) -> [String: Any] {
        raw.flatMap { try? JSONSerialization.jsonObject(with: Data($0.utf8)) as? [String: Any] } ?? [:]
    }

    /// The account's settings on this phone; whatever the account doesn't hold stays as it is here.
    static func apply(_ raw: String, to state: SyncedState) -> SyncedState {
        let all = parse(raw)
        var out = state
        for f in fields {
            guard let o = all[f.key] as? [String: Any], o["t"] as? String == f.type, let v = o["v"] as? String else { continue }
            if f.key == "open_mode", (all[openModeMark] as? [String: Any])?["v"] as? String != "true" { continue }
            f.set(&out, v)
        }
        return out
    }

    /// The text to store. Everything Android keeps that this phone doesn't know stays, and so does a value that already means
    /// what this phone has: Android's own choices aren't rewritten by an iPhone that only knows part of them.
    static func settings(_ state: SyncedState, held raw: String?) -> String {
        var all = parse(raw)
        for f in fields {
            let old = (all[f.key] as? [String: Any]).flatMap { $0["t"] as? String == f.type ? $0["v"] as? String : nil }
            if let old {
                var there = state
                f.set(&there, old)
                let stale = f.key == "topics" && !Topic.gone.isDisjoint(with: lines(old))
                if !stale, f.get(there, old) == f.get(state, old) { continue }
            }
            all[f.key] = ["t": f.type, "v": f.get(state, old ?? "")]
        }
        all[openModeMark] = ["t": "b", "v": "true"]
        let data = (try? JSONSerialization.data(withJSONObject: all, options: [.sortedKeys, .withoutEscapingSlashes])) ?? Data("{}".utf8)
        return String(decoding: data, as: UTF8.self)
    }

    static func fingerprint(_ settings: String, _ interests: String) -> String {
        SHA256.hash(data: Data((settings + "|" + interests).utf8)).prefix(16).map { String(format: "%02x", $0) }.joined()
    }

    /// Android's list holds Gündem and Son haberler too. A section that is gone (KKTC) is neither read nor written again, so a
    /// phone with an older version can't bring it back.
    private enum Topics {
        private static let own: Set<String> = [Topic.top, Topic.latest]

        private static func here(_ id: String) -> String {
            switch id { case "s:space": "s:aviation"; case "s:football": "SPORTS"; default: id }
        }

        static func read(_ v: String) -> [String] {
            var seen = Set<String>()
            return lines(v).map(here).filter { !own.contains($0) && $0 != Topic.forYou && $0 != Topic.mine && Topic.of($0) != nil && seen.insert($0).inserted }
        }

        static func write(_ topics: [String], _ held: String) -> String {
            let old = lines(held)
            let first = old.isEmpty ? [Topic.top, Topic.latest] : old.filter(own.contains)
            let unknown = old.filter { !own.contains($0) && !Topic.gone.contains($0) && Topic.of(here($0)) == nil }
            return (first + topics + unknown).joined(separator: "\n")
        }
    }

    /// Model.kt's lines: title, address, outlet, time, summary, picture and the outlet's site.
    private enum Saved {
        static func write(_ list: [Article]) -> String {
            list.map { a in
                [one(a.title), a.link, one(a.source), String(a.time), String(one(a.summary).prefix(600)), a.image, a.site].joined(separator: "\t")
            }.joined(separator: "\n")
        }

        static func read(_ v: String) -> [Article] {
            v.components(separatedBy: "\n").compactMap { l in
                let f = l.components(separatedBy: "\t")
                func at(_ i: Int) -> String { i < f.count ? f[i] : "" }
                guard f.count >= 2, !at(0).allSatisfy(\.isWhitespace) else { return nil }
                return Article(title: at(0), link: at(1), source: at(2), time: Int64(at(3)) ?? 0, summary: at(4), image: at(5), site: at(6))
            }
        }
    }
}

extension Interests {
    /// Android's snapshot: the scores and when they last faded. Marks of "Daha çok" and "Daha az" stay on the phone there too.
    var snapshot: String {
        var all: [String: Any] = scores.mapValues { ($0 * 10_000).rounded() / 10_000 }
        all["_decay"] = Int64(decayed.timeIntervalSince1970 * 1000)
        let data = (try? JSONSerialization.data(withJSONObject: all, options: .sortedKeys)) ?? Data("{}".utf8)
        return String(decoding: data, as: UTF8.self)
    }
}

/// The account's document, kept by Firestore or by a stand-in.
struct AccountRecord: Equatable, Sendable {
    var settings: String?
    var interests: String?
    var updated: Date?
}

protocol AccountStore: Sendable {
    func load(_ uid: String) async throws -> AccountRecord?
    func save(_ uid: String, settings: String, interests: String, at: Date) async throws
    func remove(_ uid: String) async throws
}

/// Android's sync and deletion rules. One thing at a time, never for another account than the one it began with.
@MainActor
final class AccountSync {
    private let store: any AccountStore
    private let kept: UserDefaults
    /// The account signed in now, or nil.
    private let uid: () -> String?
    private let state: () -> SyncedState
    private let use: (SyncedState) -> Void
    private var last: Task<Void, Never>?

    enum Stop: Error { case otherAccount, proofExpired }

    init(store: any AccountStore, kept: UserDefaults = .standard, uid: @escaping () -> String?,
         state: @escaping () -> SyncedState, use: @escaping (SyncedState) -> Void) {
        (self.store, self.kept, self.uid, self.state, self.use) = (store, kept, uid, state, use)
    }

    private func one<T: Sendable>(_ work: @escaping @MainActor () async throws -> T) async throws -> T {
        let before = last
        let task = Task { @MainActor in
            await before?.value
            return try await work()
        }
        last = Task { _ = try? await task.value }
        return try await task.value
    }

    private func check(_ id: String) throws { if uid() != id { throw Stop.otherAccount } }

    func deletionPending(_ id: String) -> Bool { kept.bool(forKey: "deleting_" + id) }

    /// After signing in the account's settings come first; an interrupted restore is tried again before anything is written.
    /// The time of the account's copy, or nil when nothing had changed.
    @discardableResult
    func sync(_ id: String, signingIn: Bool = false) async throws -> Date? {
        if signingIn {
            kept.set(true, forKey: "restore_first")
            kept.removeObject(forKey: "uploaded_" + id)
        }
        return try await one { [self] in
            try check(id)
            if deletionPending(id) { return nil }
            if kept.bool(forKey: "restore_first") {
                let record = try await store.load(id)
                try check(id)
                let found = record?.settings
                if let found {
                    kept.set(found, forKey: "remote_" + id)
                    var next = AccountFormat.apply(found, to: state())
                    if let learned = record?.interests, !learned.isEmpty { next.interests = learned }
                    use(next)
                }
                kept.removeObject(forKey: "restore_first")
                if found != nil { return record?.updated ?? Date() }
            }
            return try await upload(id)
        }
    }

    private func upload(_ id: String) async throws -> Date? {
        var held = kept.string(forKey: "remote_" + id)
        if held == nil { held = try await store.load(id)?.settings }
        try check(id)
        let now = state()
        let settings = AccountFormat.settings(now, held: held)
        let print = AccountFormat.fingerprint(settings, now.interests)
        if kept.string(forKey: "uploaded_" + id) == print { return nil }
        let at = Date()
        try await store.save(id, settings: settings, interests: now.interests, at: at)
        kept.set(print, forKey: "uploaded_" + id)
        kept.set(settings, forKey: "remote_" + id)
        return uid() == id ? at : nil
    }

    /// Who proved to be the account's owner, and when. Good for two minutes.
    struct Proof: Equatable { let uid: String; let at: Date }

    /// Marked first, so a closed app or a lost connection can't let the sync write the document again.
    func delete(_ id: String, proof: Proof, now: Date = Date(), revoke: @escaping @MainActor () async throws -> Void,
                identity: @escaping @MainActor () async throws -> Void) async throws {
        try await one { [self] in
            try check(id)
            guard proof.uid == id, (0...120).contains(now.timeIntervalSince(proof.at)) else { throw Stop.proofExpired }
            kept.set(true, forKey: "deleting_" + id)
            try await revoke()
            try await store.remove(id)
            try await identity()
            for k in ["deleting_", "uploaded_", "remote_", "registration_"] { kept.removeObject(forKey: k + id) }
        }
    }
}

/// At most five tries in a minute; then until the oldest one is a minute old.
struct AttemptWindow {
    private(set) var tries: [Date] = []
    var limit = 5
    var window: TimeInterval = 60

    mutating func wait(_ now: Date) -> TimeInterval {
        tries.removeAll { now.timeIntervalSince($0) >= window }
        return tries.count < limit ? 0 : window - now.timeIntervalSince(tries[0])
    }

    mutating func record(_ now: Date) {
        tries.removeAll { now.timeIntervalSince($0) >= window }
        tries.append(now)
    }
}

enum AccountRules {
    static let host = "pulse-9353c.firebaseapp.com"

    /// Eight letters or more, with both letters and numbers.
    static func strong(_ p: String) -> Bool { p.count >= 8 && p.contains(where: \.isLetter) && p.contains(where: \.isNumber) }

    static func isEmail(_ s: String) -> Bool { email.matches(s.trimmingCharacters(in: .whitespacesAndNewlines)) }
    private static let email = Rx(#"^[^@\s]+@[^@\s]+\.[^@\s]+$"#)

    /// The confirmation link of the email, and nothing else.
    static func isRegistration(_ url: URL) -> Bool {
        url.scheme == "https" && url.host() == host && url.port == nil && url.user() == nil &&
            ["/__/auth/links", "/__/auth/action"].contains(url.path()) && !(url.query() ?? "").isEmpty
    }
}
