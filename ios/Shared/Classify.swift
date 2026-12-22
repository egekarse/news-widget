import Foundation

/// Android's Classify.kt: guesses sports and showbiz so turned-off categories stay out everywhere.
enum Classify {
    private static let sportsSites = [
        "fanatik", "fotomac", "ntvspor", "sporx", "ajansspor", "aspor", "beinsports", "trtspor", "fenerbahce.org",
        "galatasaray.org", "bjk.com", "trabzonspor", "goal.com", "espn", "skysports", "marca", "as.com", "mundodeportivo",
        "sport.es", "gazzetta", "corrieredellosport", "tuttosport", "kicker", "sport1", "lequipe", "rmcsport", "eurosport",
        "transfermarkt", "fotospor", "sabahspor", "haberturk.com/spor", "hurriyet.com.tr/sporarena", "milliyet.com.tr/skorer",
        "sozcu.com.tr/spor", "ntv.com.tr/spor", "bbc.com/sport", "bbc.co.uk/sport", "theathletic", "uefa.com", "fifa.com",
    ]
    private static let sportsPath = Rx(#"/(spor|sport|sports|futbol|football|deportes|calcio|fussball|basketbol|basketball|skorer|sporarena)(/|-|$)"#, ignoreCase: true)
    private static let sportsWords = [
        "süper lig", "superlig", "maçı", "maçta", "maçın", "golü", "gol attı", "teknik direktör", "transfer", "derbi",
        "milli takım", "şampiyonlar ligi",
        "avrupa ligi", "konferans ligi", "uefa", "fifa", "tff", "basketbol", "euroleague", "voleybol", "formula 1", "nba",
        "premier league", "la liga", "laliga", "serie a", "bundesliga", "champions league", "europa league", "world cup",
        "real madrid", "barcelona fc", "fc barcelona", "atlético", "manchester united", "manchester city",
        "chelsea", "juventus", "inter milan", "bayern", "psg", "tennis", "grand slam", "wimbledon",
        "fichaje", "entrenador", "golazo", "mundial de clubes",
    ]
    private static let sportsStems = Rx(
        #"(^|\W)(fenerbahçe|galatasaray|beşiktaşlı|beşiktaş(?![\p{L}])|trabzonspor|başakşehir|samsunspor|"# +
        #"futbolcu|basketbolcu|voleybolcu|kaleci|antrenör)"#)
    private static let notClub = Rx("belediye|üniversite|lisesi|ilçe|kaymakam", ignoreCase: true)

    private static let showbizSites = ["magazin", "medyafaresi", "showtv", "starbilgi", "ntvmsnbc.com/magazin"]
    private static let showbizPath = Rx(#"/(magazin|kelebek|televizyon|dizi|showbiz|entertainment|celebrity|gente|famosos)(/|-|$)"#, ignoreCase: true)
    private static let showbizWords = ["dizisi", "yeni bölüm", "fragman", "reyting", "ünlü oyuncu", "magazin", "netflix dizi", "sevdan bir ateş"]

    private static func pattern(_ words: [String]) -> Rx {
        Rx(#"(^|\W)("# + words.map(Rx.escape).joined(separator: "|") + #")(\W|$)"#)
    }
    private static let sportsPattern = pattern(sportsWords)
    private static let showbizPattern = pattern(showbizWords)

    /// "SPORTS", "ENTERTAINMENT", or nil when it can't tell.
    static func of(_ a: Article) -> String? {
        let place = (a.site + " " + a.link + " " + a.source).lowercased()
        let title = " " + Breaking.norm(a.title) + " "
        if sportsSites.contains(where: place.contains) || sportsPath.matches(a.link) { return "SPORTS" }
        if showbizSites.contains(where: place.contains) || showbizPath.matches(a.link) { return "ENTERTAINMENT" }
        if sportsPattern.matches(title) && !title.contains("ekonomi") { return "SPORTS" }
        if sportsStems.matches(title) && !notClub.matches(title) { return "SPORTS" }
        if showbizPattern.matches(title) { return "ENTERTAINMENT" }
        return nil
    }

    /// Whether a story's category is one the reader turned off.
    static func hidden(_ a: Article, topics: [String]) -> Bool {
        if topics.contains("ENTERTAINMENT") && topics.contains("SPORTS") { return false }
        guard let c = of(a) else { return false }
        if topics.contains(c) { return false }
        let t = Breaking.norm(a.title)
        if topics.contains(where: { $0.hasPrefix("k:") && t.contains(Breaking.norm(String($0.dropFirst(2)))) }) { return false }
        return true
    }
}
