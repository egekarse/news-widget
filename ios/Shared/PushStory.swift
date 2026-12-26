import Foundation

/// A breaking story as the project's own server sends it to iPhones (Android's PushStory.kt has the format). Off until Ege turns
/// sending on: see push.yml and docs/SUNUCU.md on the server's branch.
struct PushStory {
    let id: String
    let line: String
    /// The headline the line comes from is first.
    let articles: [Article]

    init?(_ info: [AnyHashable: Any]) {
        func text(_ k: String) -> String { info[k] as? String ?? "" }
        guard text("v") == "1", !text("id").isEmpty, !text("l").isEmpty else { return nil }
        articles = text("a").components(separatedBy: "\n").compactMap { row in
            let f = row.components(separatedBy: "\t")
            guard f.count >= 4, !f[0].isEmpty, f[1].hasPrefix("https://"), let time = Int64(f[3]) else { return nil }
            return Article(title: f[0], link: f[1], source: f[2], time: time * 1000)
        }
        guard !articles.isEmpty else { return nil }
        id = text("id")
        line = text("l")
    }

    /// Loud, or only in the list without a sound.
    struct Verdict: Equatable { let line: String, article: Article, loud: Bool }

    /// The server applies the frequency, the hourly limit and the night; the phone looks again, with what only it knows. iOS lets
    /// only a few kinds of app (none like Gözet) drop a message, so one that shouldn't have come arrives without a sound.
    func verdict(_ s: AppSettings, sent: (Article) -> Bool, room: Int, night: Bool) -> Verdict {
        let filter = StoryFilter(s)
        let open = articles.filter(filter.shows)
        let fits = s.hasAccepted && s.breaking && !open.isEmpty && room > 0 && !(night && s.quietNights)
            && !Classify.hidden(articles[0], topics: s.filterTopics) && !articles.contains(where: sent)
        if open.first == articles[0] || open.isEmpty { return .init(line: line, article: articles[0], loud: fits) }
        // The line's own outlet is hidden, another one tells the same.
        guard let other = open.first(where: { Breaking.usableLine(Breaking.cleanTitle($0.title)) }) else { return .init(line: line, article: articles[0], loud: false) }
        return .init(line: Breaking.cleanTitle(other.title), article: other, loud: fits)
    }
}

/// The server's groups this phone belongs in. They tell the frequency, the hourly limit and the night, nothing about words or outlets.
enum PushTopics {
    static let limits = [1, 2, 3, 5, 10]

    /// Empty: the phone's own background check is on its own, as before. So it always is for whoever hides words or outlets:
    /// the server never learns what they hide, and iOS doesn't let Gözet drop a message.
    static func wanted(_ s: AppSettings, allowed: Bool) -> Set<String> {
        // The server only looks at Türkiye's news.
        guard allowed, s.language == .tr, s.hasAccepted, s.breaking, s.muted.isEmpty, s.mutedWords.isEmpty else { return [] }
        let end = "_\(s.home.rawValue)_\(s.sensitivity.rawValue.uppercased())_\(limits.last { $0 <= s.alertsPerHour } ?? 1)"
        return s.quietNights ? ["ios_son-dakika" + end] : ["ios_son-dakika" + end, "ios_gece" + end]
    }
}

extension Store {
    static func isNight(_ now: Date = Date()) -> Bool {
        let h = Calendar.current.component(.hour, from: now)
        return h >= 23 || h < 7
    }

    /// Breaking and followed-topic alerts still allowed in this hour.
    static func hourlyRoom(_ limit: Int, now: Date = Date()) -> Int {
        max(0, limit - sent().filter { ["breaking", "following"].contains($0.kind) && now.timeIntervalSince($0.at) < 3600 }.count)
    }

    /// Alerts the notification extension showed; the app moves them into its history.
    static var pushedNotices: [Notice] {
        get { AppGroup.defaults.data(forKey: "push.notices").flatMap { try? JSONDecoder().decode([Notice].self, from: $0) } ?? [] }
        set { AppGroup.defaults.set(newValue.isEmpty ? nil : try? JSONEncoder().encode(newValue), forKey: "push.notices") }
    }
}
