import Foundation

/// Which of a story page's own pictures (og:image) may stand in its row: an https photo, not an icon, a logo or a placeholder.
enum PagePictureRule {
    private static let file = Rx(#"\.(svg|gif|ico)(\?|$)"#, ignoreCase: true)
    private static let stock = Rx(#"logo|favicon|icon|placeholder|default[-_]?(image|og|share)|og[-_]default|share[-_]default|apple-touch"#, ignoreCase: true)

    static func pick(_ candidates: [String]) -> String? {
        candidates.first { u in
            guard u.hasPrefix("https://"), !file.matches(u), let slash = u.dropFirst(8).firstIndex(of: "/") else { return false }
            return !stock.matches(String(u[slash...]))
        }
    }
}
