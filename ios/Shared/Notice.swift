import Foundation

/// Something the phone notified the reader about (Android's NotificationInbox). A Günün Özeti is written down before its time
/// and shows from then on.
struct Notice: Codable, Equatable, Identifiable {
    enum Kind: String, Codable { case breaking, following, digest, highlight }
    struct Line: Codable, Equatable { var article: Article; var line: String }
    var at: Date
    var kind: Kind
    var lines: [Line]
    var id: String { "\(at.timeIntervalSince1970)|\(kind.rawValue)|\(lines.first?.article.link ?? "")" }

    static let limit = 50

    /// A bulletin prepared again replaces the one waiting for the same hour.
    static func adding(_ n: Notice, to list: [Notice]) -> [Notice] {
        let kept = list.filter { !(n.kind == .digest && $0.kind == .digest && $0.at == n.at) }
        return Array(([n] + kept).sorted { $0.at > $1.at }.prefix(limit))
    }
}

/// The one notification format (Ege, Dec 27): the kind as the title (Son dakika, Öne çıkan, Günün Özeti, or a followed story's own
/// word), the whole headline as the text, and no outlet. iOS writes the app's name and the time itself.
enum NoticeFormat {
    /// The kind of notification that has the "Daha fazla" and "Daha az" buttons.
    static let rated = "rated"

    /// "deprem" becomes "Deprem", "izmir" "İzmir": the first letter by Turkish rules, the rest as the reader wrote it.
    static func wordTitle(_ word: String) -> String {
        let w = word.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "\""))
        return w.prefix(1).uppercased(with: Locale(identifier: "tr_TR")) + w.dropFirst()
    }

    /// The followed word that the story's headline matches, the lead headline first.
    static func matchedWord(_ items: [Article], _ words: [String]) -> String? {
        for a in items { if let w = words.first(where: { Breaking.follows(a.title, $0) }) { return w } }
        return nil
    }
}
