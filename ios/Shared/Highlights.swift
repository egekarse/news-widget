import Foundation

/// Android's Highlights.kt: when Öne çıkan may go out, and which story (davranis.md, 28).
enum Highlights {
    /// Five a day, 09:00 to 22:00, an hour and a half apart; the fourth and fifth need more outlets in the last four hours.
    static let perDay = 5, lateOutlets = 6
    /// A much bigger story still goes when the day's ones are used up or the last went out recently: at most two more a day,
    /// an hour after any notification.
    static let bigOutlets = 8, bigExtra = 2

    private static func count(_ times: [Date], _ now: Date, _ c: Calendar) -> Int { times.filter { $0 <= now && c.isDate($0, inSameDayAs: now) }.count }
    private static func awake(_ now: Date, _ c: Calendar) -> Bool { (9..<22).contains(c.component(.hour, from: now)) }
    private static func within(_ minutes: Double, _ times: [Date], _ now: Date) -> Bool {
        times.contains { (0..<minutes * 60).contains(now.timeIntervalSince($0)) }
    }

    /// An ordinary one: an hour and a half after the last, half an hour after a breaking alert or Günün Özeti.
    static func due(_ times: [Date], now: Date, alerts: [Date] = [], calendar c: Calendar = .current) -> Bool {
        awake(now, c) && count(times, now, c) < perDay && !within(90, times, now) && !within(30, alerts, now)
    }

    /// The outlets an ordinary one needs in the last four hours: more once three have gone out today.
    static func minFresh(_ times: [Date], now: Date, calendar c: Calendar = .current) -> Int { count(times, now, c) >= 3 ? lateOutlets : 0 }

    static func bigDue(_ times: [Date], now: Date, others: [Date] = [], calendar c: Calendar = .current) -> Bool {
        awake(now, c) && count(times, now, c) < perDay + bigExtra && !within(60, times + others, now)
    }

    /// A disaster that put people at risk needs one outlet fewer to be the day's fourth or fifth; an ordinary accident doesn't
    /// (Ege, Dec 27: the Antalya flood waited two hours for its sixth).
    private static func atRisk(_ e: Digest.Entry) -> Bool { e.related.filter { AlertPriority.disaster($0.title) }.count >= 2 }

    static func freshOutlets(_ e: Digest.Entry, _ now: Int64) -> Int { Gundem.sourceCount(e.related.filter { (0...4 * 3_600_000).contains(now - $0.time) }) }

    /// The best story not yet sent in any notification, carried by several outlets in the last hours. `times` are the ones sent
    /// before, `alerts` the breaking ones and followed words', `digests` the bulletins'.
    static func pick(_ stories: [Story], _ language: String, now: Date, times: [Date], alerts: [Date], digests: [Date] = [],
                     calendar c: Calendar = .current, said: (Article) -> Bool = { _ in false }, interest: (Article) -> Double = { _ in 0 }) -> Digest.Entry? {
        let ordinary = due(times, now: now, alerts: alerts + digests, calendar: c)
        guard ordinary || bigDue(times, now: now, others: alerts + digests, calendar: c) else { return nil }
        let need = ordinary ? minFresh(times, now: now, calendar: c) : bigOutlets
        let at = Int64(now.timeIntervalSince1970 * 1000)
        return Digest.choose(stories, language: language, lastDigest: digests.filter { $0 <= now }.max(), now: at, highlight: true, said: said, interest: interest).first { e in
            // One the reader would rather not see is skipped.
            Gundem.sourceCount(e.related) >= 3 && freshOutlets(e, at) >= max(1, ordinary && atRisk(e) ? need - 1 : need) && interest(e.article) > -2
        }
    }
}
