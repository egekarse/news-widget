import Foundation

/// A small wrapper so the Android regular expressions can be copied as they are (ICU and Java agree on the syntax used).
struct Rx {
    let re: NSRegularExpression
    private let ignoreCase: Bool

    init(_ pattern: String, ignoreCase: Bool = false) {
        // Patterns are constants. A bad one is a programming error caught by the unit tests.
        self.ignoreCase = ignoreCase
        re = try! NSRegularExpression(pattern: pattern, options: ignoreCase ? [.caseInsensitive] : [])
    }

    /// ICU's "ignore case" doesn't take İ for i, so "İşte" would slip past "işte". Both are one UTF-16 unit long: the
    /// ranges found in this text fit the original.
    private func folded(_ s: String) -> String {
        ignoreCase && s.unicodeScalars.contains("\u{130}") ? s.replacingOccurrences(of: "\u{130}", with: "i", options: .literal) : s
    }

    func matches(_ s: String) -> Bool {
        re.firstMatch(in: folded(s), range: NSRange(s.startIndex..., in: s)) != nil
    }

    /// The whole match and its groups, or nil.
    func find(_ s: String) -> [String]? {
        guard let m = re.firstMatch(in: folded(s), range: NSRange(s.startIndex..., in: s)) else { return nil }
        return (0..<m.numberOfRanges).map { i in
            Range(m.range(at: i), in: s).map { String(s[$0]) } ?? ""
        }
    }

    func findAll(_ s: String) -> [[String]] {
        re.matches(in: folded(s), range: NSRange(s.startIndex..., in: s)).map { m in
            (0..<m.numberOfRanges).map { i in Range(m.range(at: i), in: s).map { String(s[$0]) } ?? "" }
        }
    }

    /// Start offset (in characters) of the first match, for "take the text before".
    func firstRange(_ s: String) -> Range<String.Index>? {
        guard let m = re.firstMatch(in: folded(s), range: NSRange(s.startIndex..., in: s)) else { return nil }
        return Range(m.range, in: s)
    }

    func replace(_ s: String, with t: String) -> String {
        re.stringByReplacingMatches(in: s, range: NSRange(s.startIndex..., in: s), withTemplate: t)
    }

    func split(_ s: String) -> [String] {
        var out: [String] = []
        var last = s.startIndex
        for m in re.matches(in: s, range: NSRange(s.startIndex..., in: s)) {
            guard let r = Range(m.range, in: s) else { continue }
            out.append(String(s[last..<r.lowerBound]))
            last = r.upperBound
        }
        out.append(String(s[last...]))
        return out
    }

    static func escape(_ s: String) -> String { NSRegularExpression.escapedPattern(for: s) }
}

enum TextTools {
    private static let spaces = Rx(#"\s+"#)
    private static let sizeSuffix = Rx(#"-(?:\d{2,4}x\d{2,4}|scaled)(?=\.[a-zA-Z]{3,4}$)"#)

    private static let pictureFile = Rx(#"\.(?:jpe?g|png|webp|avif)$"#, ignoreCase: true)

    private static let size = #"(?:\d{2,4}x\d{2,4}|[wh]_?\d{2,4}|\d{2,4}[wh]|c_\w+|crop|resized?|thumbs?|small|medium|large|original)"#
    /// "/w_600,h_400/" and the like, as on Android.
    private static let sizeFolder = Rx("(?<=[^/])/" + size + "(?:," + size + ")*(?=/)", ignoreCase: true)

    /// The same picture in another size has the same key ("kus-1024x683.jpg?w=1" and "kus.jpg").
    static func pictureKey(_ url: String) -> String {
        let path = url.split(separator: "?", maxSplits: 1).first.map(String.init) ?? url
        // "resim.php?id=5" is told apart only by its query.
        return pictureFile.matches(path) ? sizeFolder.replace(sizeSuffix.replace(path, with: ""), with: "") : url
    }

    static func flat(_ s: String) -> String {
        spaces.replace(s, with: " ").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static let tags = Rx(#"<[^>]+>"#)

    /// HTML fragment to plain text, without a web view (works in the widget and in the background).
    static func plain(_ html: String) -> String {
        if !html.contains("<") && !html.contains("&") { return flat(html) }
        let noTags = tags.replace(html.replacingOccurrences(of: "<br", with: " <br"), with: " ")
        return flat(unescape(noTags))
    }

    private static let entity = Rx(#"&(#x?[0-9a-fA-F]+|[a-zA-Z]+);"#)
    private static let named: [String: String] = [
        "amp": "&", "lt": "<", "gt": ">", "quot": "\"", "apos": "'", "nbsp": " ", "uuml": "ü", "Uuml": "Ü",
        "ouml": "ö", "Ouml": "Ö", "ccedil": "ç", "Ccedil": "Ç", "rsquo": "’", "lsquo": "‘", "rdquo": "”", "ldquo": "“",
        "hellip": "…", "ndash": "–", "mdash": "—", "laquo": "«", "raquo": "»", "euro": "€", "deg": "°",
    ]

    static func unescape(_ s: String) -> String {
        guard s.contains("&") else { return s }
        var out = ""
        var last = s.startIndex
        for m in entity.re.matches(in: s, range: NSRange(s.startIndex..., in: s)) {
            guard let r = Range(m.range, in: s), let g = Range(m.range(at: 1), in: s) else { continue }
            out += s[last..<r.lowerBound]
            let code = String(s[g])
            var rep: String?
            if code.hasPrefix("#x") || code.hasPrefix("#X") {
                rep = UInt32(code.dropFirst(2), radix: 16).flatMap(Unicode.Scalar.init).map { String(Character($0)) }
            } else if code.hasPrefix("#") {
                rep = UInt32(code.dropFirst()).flatMap(Unicode.Scalar.init).map { String(Character($0)) }
            } else {
                rep = named[code]
            }
            out += rep ?? String(s[r])
            last = r.upperBound
        }
        out += s[last...]
        return out
    }
}
