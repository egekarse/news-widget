import Foundation

/// Lines an outlet puts into its story about itself: "Google'da favori kaynağınız olarak ekleyin", "Haberleri WhatsApp'tan
/// takip edin". Their logo is a picture, so without it such a line begins in the middle: "'u Favori Basketbol kaynağınız …".
enum Promo {
    private static let outlet = Rx(
        #"(?:favori|tercih(?:li| edilen| ettiğin(?:iz)?)?|öncelikli)\s(?:\p{L}+\s){0,3}kayna\p{L}*\s.{0,40}(?:kullanın|ekleyin|ekle\b|seçin|belirleyin|işaretleyin|yapın|ayarlayın)|"# +
        #"kayna\p{L}*\s(?:olarak\s)?(?:\p{L}+\s)?google.{0,20}(?:ekle|seç)|"# +
        #"(?:add|make|set|choose|pick)\s.{0,60}\b(?:preferred|favou?rite|trusted)\s(?:\p{L}+\s)?source|preferred source (?:on|in) google|"# +
        #"google (?:news|haberler).{0,30}(?:abone ol|takip et|follow us|subscribe)|(?:abone ol|takip et|follow us|subscribe).{0,40}google (?:news|haberler)|"# +
        #"(?:whatsapp|telegram).{0,40}(?:kanal|channel).{0,40}(?:katıl|abone|takip|join|follow)|"# +
        #"(?:uygulamamızı|uygulamasını) (?:indir|yükle)|download (?:our|the) app\b"#, ignoreCase: true)
    /// What is left behind a dropped logo: a Turkish ending with nothing before it.
    private static let cut = Rx(#"^['’‘]\s?(?:[yns]?[ıiuüaeoö]|[dt][ae]n?|n[ıiuü]n|[ıiuü]n|yl[ae]|l[ae])\s"#)

    private static let house = Rx(
        #"google\.com|news\.google|twitter|x\.com|facebook|instagram|whatsapp|t\.me|linkedin|/yazar|/author|"# +
        #"//(bit\.ly|t\.co|goo\.gl|tinyurl\.com|ow\.ly|buff\.ly|lnkd\.in|rebrand\.ly|cutt\.ly|shorturl\.at)/|"# +
        #"apps\.apple\.com|play\.google\.com|appgallery|/abone|abonelik|/uyelik|uyelik\.|subscribe|/subscription|/premium"#, ignoreCase: true)

    /// Where an outlet's own banner leads: a short link, any site's home page, a subscription or app page, a social profile
    /// (Sözcü's box between the paragraphs, Dec 27). A story's own photos aren't links to such places.
    static func houseLink(_ href: String) -> Bool {
        if href.isEmpty { return false }
        if house.matches(href) { return true }
        guard let u = URLComponents(string: href), u.host != nil else { return false }
        return (u.path.isEmpty || u.path == "/") && (u.query ?? "").isEmpty
    }

    /// Boxes that hold an outlet's own promotions between the paragraphs, by their usual names.
    static let box = Rx(#"inline-content-block|post-inline|house-?ad|\bpromo|\bcta\b|kaynak-?olarak-?ekle"#, ignoreCase: true)

    /// "Bu haberi, T24 abonelerinin de sağladığı katkıyla okuyorsunuz." Printed in capitals, so looked for in small letters.
    private static let subscribers = Rx(#"abone\p{L}*\s(?:\p{L}+\s){0,3}katkı\p{L}*\s(?:\p{L}+\s)?oku|abone ol(?:un|unuz)?[,.!]?\s(?:bağımsız|özgür)\s(?:\p{L}+\s)?gazetecili"#)

    static func matches(_ paragraph: String) -> Bool {
        let t = paragraph.trimmingCharacters(in: .whitespacesAndNewlines)
        // A real paragraph that happens to mention one of these is longer.
        return t.count < 220 && (cut.matches(t) || outlet.matches(t) || subscribers.matches(t.lowercased(with: Locale(identifier: "tr_TR"))))
    }
}
