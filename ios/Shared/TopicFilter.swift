import Foundation

/// What a section's stories are about. The rules come from the list both apps share (kaynaklar.json), like the outlets.
struct TopicRule {
    let words: Rx
    /// Outlets of a broader subject: a story of theirs has to name the section's.
    let mixed: Set<String>
    /// Outlets of another subject too: only a story that is clearly about that one is left out.
    let side: Set<String>
    let other: Rx?
    /// The section's own Google search has to name the subject; one loose word brought in unrelated sites.
    let search: Bool

    init(words: String, mixed: Set<String>, side: Set<String>, other: String, search: Bool) {
        self.words = Rx(words, ignoreCase: true)
        self.mixed = mixed
        self.side = side
        self.other = other.isEmpty ? nil : Rx(other, ignoreCase: true)
        self.search = search
    }
}

/// Android's TopicFilter.kt: keeps a section on its subject (Ege, Dec 27: Oyun showed design, film and "Google Play nedir").
enum TopicFilter {
    static func fits(_ topic: String, _ a: Article, search: Bool = false) -> Bool {
        guard let rule = TOPIC_RULES[topic] else { return true }
        if search {
            // "Girişimler" also means attempts: a club's transfer attempts led Girişimcilik on Dec 27.
            if topic == "s:startups" && Classify.of(a) == "SPORTS" { return false }
            return !rule.search || rule.words.matches(a.title)
        }
        if rule.mixed.contains(a.source) { return rule.words.matches(a.title + " " + a.summary.prefix(300)) }
        if let other = rule.other, rule.side.contains(a.source) { return !other.matches(a.title) || rule.words.matches(a.title) }
        return true
    }
}
