import Foundation

/// The same public lists as on Android (AdBlock.kt), as WebKit's own content rules. Only simple rules are kept, so pages keep working.
struct AdBlockRules {
    private(set) var hosts = Set<String>()
    /// Boxes hidden on every site, in the lists' order.
    private(set) var generic: [String] = []
    private var seen = Set<String>()
    private(set) var sites: [String: [String]] = [:]

    private static let simple: Set<Substring> = ["third-party", "3p", "script", "image"]
    private static let procedural = [":-abp", ":has-text", ":xpath", ":matches", ":upward", ":remove", ":style", ":min-text", "+js(", ":watch-attr"]

    private static func isHost(_ s: Substring) -> Bool {
        s.contains(".") && s.utf8.allSatisfy { (97...122).contains($0) || (48...57).contains($0) || $0 == 45 || $0 == 46 }
    }

    mutating func read(_ list: String) {
        for raw in list.split(whereSeparator: \.isNewline) {
            guard let first = raw.first, first != "!", first != "[", !raw.hasPrefix("@@") else { continue }
            let line = raw.trimmingCharacters(in: .whitespaces)
            if line.hasPrefix("||") {
                guard let end = line.firstIndex(of: "^") else { continue }
                let host = line[line.index(line.startIndex, offsetBy: 2)..<end], rest = line[line.index(after: end)...]
                // Rules for certain sites or other kinds of requests are left out.
                guard Self.isHost(host), rest.isEmpty || (rest.first == "$" && rest.dropFirst().split(separator: ",").allSatisfy({ Self.simple.contains($0) })) else { continue }
                hosts.insert(String(host))
                continue
            }
            guard let mark = line.range(of: "##"), !["#@#", "#?#", "#$#", "#%#"].contains(where: { line.contains($0) }) else { continue }
            let selector = String(line[mark.upperBound...])
            guard !selector.allSatisfy(\.isWhitespace), !selector.contains("\t"), !Self.procedural.contains(where: { selector.contains($0) }) else { continue }
            if mark.lowerBound == line.startIndex {
                if seen.insert(selector).inserted { generic.append(selector) }
            } else {
                for d in line[..<mark.lowerBound].split(separator: ",") where Self.isHost(d) { sites[String(d), default: []].append(selector) }
            }
        }
    }

    /// WebKit's rules in parts, so building one never needs much memory at once. The page's own site is never blocked.
    func parts(of size: Int = 25_000) -> [String] {
        func hide(_ selectors: [String], _ domain: String?) -> [[String: Any]] {
            // In small groups: WebKit drops a whole rule for one selector it doesn't know.
            stride(from: 0, to: selectors.count, by: 40).map { i in
                var trigger: [String: Any] = ["url-filter": ".*"]
                if let domain { trigger["if-domain"] = ["*" + domain] }
                return ["trigger": trigger, "action": ["type": "css-display-none", "selector": selectors[i..<min(i + 40, selectors.count)].joined(separator: ",")]]
            }
        }
        var rules: [[String: Any]] = hosts.sorted().map { h in
            ["trigger": ["url-filter": "^[^:]+://+([^:/]+\\.)?" + h.replacingOccurrences(of: ".", with: "\\.") + "[:/]", "url-filter-is-case-sensitive": true,
                         "load-type": ["third-party"]] as [String: Any],
             "action": ["type": "block"]]
        }
        rules += hide(generic, nil)
        for (domain, selectors) in sites.sorted(by: { $0.key < $1.key }) { rules += hide(selectors, domain) }
        return stride(from: 0, to: rules.count, by: size).compactMap { i in
            (try? JSONSerialization.data(withJSONObject: Array(rules[i..<min(i + size, rules.count)]))).map { String(decoding: $0, as: UTF8.self) }
        }
    }
}
