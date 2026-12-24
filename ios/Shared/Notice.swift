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
