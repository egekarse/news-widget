import Foundation

/// Android's ArticleText.siteApi (Reader.kt).
enum SiteArticle {
    private static let kazani = Rx(#"^https://(?:www\.)?merlininkazani\.com/[^?#]*-(\d+)/?(?:[?#].*)?$"#)

    /// Some outlets build the story page in the browser from their own public article address, so the page itself
    /// holds no text. The reader asks that same address the outlet's page uses.
    static func api(_ link: String) -> URL? {
        guard let id = kazani.find(link)?[1] else { return nil }
        return URL(string: "https://www.merlininkazani.com/api/article/\(id)?includeBody=true")
    }

    static func html(_ json: String) -> String? {
        guard let o = try? JSONSerialization.jsonObject(with: Data(json.utf8)) as? [String: Any],
              o["bodyAvailable"] as? Bool == true, let body = o["body"] as? [Any] else { return nil }
        let html = body.compactMap { $0 as? String }.joined()
        return html.isEmpty ? nil : html
    }
}
