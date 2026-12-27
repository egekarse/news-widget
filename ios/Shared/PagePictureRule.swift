import Foundation

/// Pictures of a story. Which of a story page's own pictures (og:image) may stand in its row: an https photo, not an icon, a logo or a placeholder.
enum PagePictureRule {
    private static let file = Rx(#"\.(svg|gif|ico)(\?|$)"#, ignoreCase: true)
    private static let stock = Rx(#"logo|favicon|icon|placeholder|default[-_]?(image|og|share)|og[-_]default|share[-_]default|apple-touch"#, ignoreCase: true)

    /// The story's order in the reader: its picture, the summary, the text. A picture among the first two parts comes to the top.
    static func leadFirst<Part>(_ parts: [Part], isPicture: (Part) -> Bool) -> [Part] {
        guard let i = parts.prefix(2).firstIndex(where: isPicture), i > 0 else { return parts }
        var out = parts
        out.insert(out.remove(at: i), at: 0)
        return out
    }

    static func pick(_ candidates: [String]) -> String? {
        candidates.first { u in
            guard u.hasPrefix("https://"), !file.matches(u), let slash = u.dropFirst(8).firstIndex(of: "/") else { return false }
            return !stock.matches(String(u[slash...]))
        }
    }
}
