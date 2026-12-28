import Foundation

/// Story matching from Android's Breaking.kt: the same words, the same thresholds.
enum Breaking {
    static let markers = ["son dakika", "breaking", "última hora", "ultima hora", "eilmeldung",
                          "dernière minute", "derniere minute", "ultim'ora", "ultimora"]

    static let stop: Set<String> = [
        "with", "from", "that", "this", "have", "after", "over", "about", "will", "says", "said", "into", "their",
        "more", "than", "been", "were", "what", "when", "where", "which", "while", "amid", "news", "live",
        "için", "olan", "daha", "sonra", "ilgili", "yeni", "açıklama", "nedeniyle", "kadar", "gibi", "oldu", "büyük",
        "para", "como", "este", "esta", "sobre", "tras", "pero", "desde", "entre", "años",
        "nach", "eine", "einen", "nicht", "über", "sich", "wird",
        "pour", "dans", "avec", "sont", "après", "plus",
        "della", "dopo", "sono", "alla", "nella", "anche",
    ]

    static func norm(_ s: String) -> String { s.replacingOccurrences(of: "İ", with: "i").lowercased() }

    private static let markerRx: Rx = {
        let label = "(?:" + markers.map(Rx.escape).joined(separator: "|") + ")"
        return Rx(#"^\W*"# + label + #"(?:\s*haber(?:i|leri)?)?(?:\s*[:|!\-–—.]|\s*$)|[:|\-–—]\s*"# + label + #"\s*$|[\[(]"# + label + #"[\])]"#)
    }()
    static let wordSeparator = Rx(#"[^\p{L}\p{N}]+"#)

    /// A breaking label, not "son dakikada" in the middle of a sentence.
    static func isMarked(_ title: String) -> Bool {
        markerRx.matches(norm(title).trimmingCharacters(in: .whitespaces))
    }

    private static let bait = Rx(#"\b(işte detaylar|merak edilen|haberimizde|bakın ne|neler söyledi|ne dedi|you won't|here's why)\b|(?:tarihi belli oldu|tarihi açıklandı|açıklaması|açıklama yaptı|açıklamalarda bulundu|detaylar)[.!…]*$|…$|\.{2,}$|\?"#, ignoreCase: true)

    /// A headline that tells the news by itself: no question, teaser or service listing.
    static func usableLine(_ title: String, headline: Bool = true) -> Bool {
        let t = cleanTitle(title)
        return !t.isEmpty && !bait.matches(t) && !Gundem.isFiller(t) && (!headline || !Gundem.vague(t))
    }

    /// The line of an alert and the story it comes from: a public outcome first, then a regulator's headline that says what
    /// changed, then any headline that tells the news,
    /// then a sentence of the summary. Nil when there is none.
    static func alertLine(_ items: [Article], _ language: String) -> Digest.Entry? {
        // The plain headline first ("tır otomobile çarptı: 4 ölü" before "feci kaza!"), otherwise the story's own order.
        let telling = items.filter { usableLine($0.title) && !Gundem.foreign($0.title, language) }
        let lines = telling.filter { !Digest.loaded(cleanTitle($0.title)) } + telling.filter { Digest.loaded(cleanTitle($0.title)) }
        // "Korkutan patlama: Valilik'ten açıklama geldi" says that something happened, not what: last resort.
        let usable = lines.filter { !Digest.teaser(cleanTitle($0.title)) }
        if let a = usable.first(where: { Gundem.publicOutcome(cleanTitle($0.title)) }) ??
            usable.first(where: { AlertPriority.statesRegulation($0.title) }) ?? usable.first {
            return Digest.Entry(article: a, line: cleanTitle(a.title), related: items)
        }
        var sentence: Digest.Entry?
        for a in items {
            let line = bestSentence(a, max: 165)
            guard !line.isEmpty && !Gundem.foreign(line, language) else { continue }
            if !Digest.teaser(line) { return Digest.Entry(article: a, line: line, related: items) }
            if sentence == nil { sentence = Digest.Entry(article: a, line: line, related: items) }
        }
        return lines.first.map { Digest.Entry(article: $0, line: cleanTitle($0.title), related: items) } ?? sentence
    }

    private static let sentenceEnd = Rx(#"(?<=[.!?])(?<!\d\.)\s+"#)
    private static let digits = Rx(#"\d+"#)
    private static let money = Rx(#"lira|tl|dolar|euro|avro|%|yüzde|milyon|milyar"#, ignoreCase: true)

    /// The sentence of the summary that says the most. Only whole sentences short enough for a line; nothing is cut.
    static func bestSentence(_ a: Article, max: Int = 95) -> String {
        let title = norm(cleanTitle(a.title))
        let titleWords = words(title)
        var best = "", top = -1
        for part in sentenceEnd.split(TextTools.flat(cleanTitle(a.summary))) {
            let s = part.trimmingCharacters(in: .whitespaces)
            guard (25...max).contains(s.count), let end = s.last, ".!”".contains(end), !title.contains(norm(s)),
                  usableLine(s, headline: false) else { continue }
            let names = s.split(separator: " ").dropFirst().filter { $0.first?.isUppercase == true }.count
            let shared = words(s).intersection(titleWords).count
            let score = digits.findAll(s).count * 2 + names + (money.matches(s) ? 2 : 0) + shared * 3
            if score > top { top = score; best = s }
        }
        return best
    }

    /// The word stands alone in the headline: "Van" is not in "Vandalizm", and is in "Van'da".
    static func follows(_ title: String, _ word: String) -> Bool {
        let term = norm(word).trimmingCharacters(in: .whitespaces)
        guard !term.isEmpty else { return false }
        let text = norm(title)
        var from = text.startIndex
        while let r = text.range(of: term, range: from..<text.endIndex) {
            let before = r.lowerBound == text.startIndex ? nil : text[text.index(before: r.lowerBound)]
            let after = r.upperBound == text.endIndex ? nil : text[r.upperBound]
            if before.map({ $0.isLetter || $0.isNumber }) != true && after.map({ $0.isLetter || $0.isNumber }) != true { return true }
            from = text.index(after: r.lowerBound)
        }
        return false
    }

    private static let parties: Set<String> = ["mhp", "chp", "dem", "akp", "bbp", "ysp", "hdp"]
    private static let shortNames = parties.union(["tff", "abd", "bm", "ysk", "msb"])
    private static let changes: Set<String> = ["ertele", "iptal", "değişt", "seçild", "sonuçl"]
    private static let calendarDate = Rx(#"\b\d{1,2}\s+(?:ocak|şubat|mart|nisan|mayıs|haziran|temmuz|ağustos|eylül|ekim|kasım|aralık)\b"#)
    private static let magnitude = Rx(#"(?<![\d.:,])([3-9][.,]\d)(?:['’]l[ıi]k|\s+büyüklüğünde(?:ki)?|\s+şiddetinde)\s+(?:bir\s+)?deprem"#)
    private static let locationSuffix = Rx(#"['’](?:da|de|ta|te|ın|in|un|ün)(?:ki)?\b"#)
    private static let quakeConnectors = Rx(#"\b(?:meydana\s+gelen|yaşanan|kaydedilen|gerçekleşen|hissedilen)\b"#)

    private static func quakeTerms(_ text: String) -> Set<String> {
        guard text.contains("deprem"), let r = magnitude.firstRange(text), let m = magnitude.find(text) else { return [] }
        var prefix = String(text[..<r.lowerBound])
        prefix = quakeConnectors.replace(locationSuffix.replace(prefix, with: " "), with: " ")
        let skip: Set<String> = ["son", "dakika", "canlı", "afad", "ilçesinde", "açıklarında", "merkezli", "körfezi"]
        let places = wordSeparator.split(prefix).filter { $0.count >= 3 && !stop.contains($0) && !skip.contains($0) }.suffix(2)
        if places.isEmpty { return [] }
        var out: Set<String> = ["mag:" + m[1].replacingOccurrences(of: ",", with: ".")]
        for p in places { out.insert("place:" + p) }
        return out
    }

    private static let thousands = Rx(#"(?<![\d.,])(\d{1,3})\s*bin\s*(\d{3})(?!\d)"#)
    private static let grouped = Rx(#"(?<![\d.,])\d{1,3}(?:[.,]\d{3})+(?!\d)"#)
    private static let plainNumber = Rx(#"(?<![\d.,])\d{4,}(?![\d.,])"#)

    private static func amounts(_ text: String) -> Set<String> {
        var out = Set<String>()
        for m in thousands.findAll(text) {
            if let a = Int(m[1]), let b = Int(m[2]) { out.insert("num:\(a * 1000 + b)") }
        }
        for m in grouped.findAll(text) {
            var digits = m[0].filter(\.isNumber)
            while digits.hasPrefix("0") { digits.removeFirst() }
            out.insert("num:" + digits)
        }
        for m in plainNumber.findAll(text) {
            if let v = Int64(m[0]), !(1900...2099).contains(v) { out.insert("num:\(v)") }
        }
        return out
    }

    private static let stages: [(String, Rx)] = [
        ("announced", Rx("belli oldu|açıklandı|açıkladı|lira oldu|liraya yükseldi|olarak belirlendi")),
        ("meeting", Rx("toplan")),
        ("rumor", Rx("kulis|iddia")),
    ]

    private static let death = Rx(
        #"\b(?:öldü|ölümü|hayatını kaybetti|hayatını kaybeden|yaşamını yitirdi|hayata gözlerini yumdu|aramızdan ayrıldı|"# +
        #"vefat|dies|died|dead at|passes away|passed away|muere|murió|fallece|falleció|ist tot|gestorben|verstorben|"# +
        #"est mort|décédé|décès|è morto|è morta|overleden|avliden)\b"#)

    static func words(_ title: String) -> Set<String> {
        let text = norm(title)
        var words = Set(wordSeparator.split(text)
            .filter { ($0.count >= 4 || shortNames.contains($0)) && !stop.contains($0) }
            .map { $0.hasPrefix("kurultay") ? "kongre" : String($0.prefix(6)) })
        words.formUnion(quakeTerms(text))
        words.formUnion(amounts(text))
        for (kind, rx) in stages where rx.matches(text) { words.insert("ev:" + kind) }
        // A death is worded many ways ("öldü", "hayatını kaybetti", "dies at 96"). The phrase counts once, so two
        // different people's deaths don't look alike through its words.
        let deaths = death.findAll(text)
        if !deaths.isEmpty {
            words.insert("act:death")
            for m in deaths { for w in wordSeparator.split(m[0]) { words.remove(String(w.prefix(6))) } }
        }
        if words.contains("kongre") {
            let date = calendarDate.find(text)?.first
            if words.contains("tarihi") || date != nil { words.insert("kongre-date") }
            if let date { words.insert("date:" + date) }
        }
        return words
    }

    private static let boilerplate: Set<String> = [
        "yasa", "dışı", "bahis", "operas", "gözalt", "soruşt", "tutukl",
        "şüphel", "merkez", "açıkla", "dakika", "kararı", "resmi", "gazete", "yayıml", "gelişm",
        "bugün", "hakkın", "yöneti", "kredi", "yakala", "saldır", "ilinde", "ilçesi", "meydan",
        "tarihi", "belli", "kongre-date", "yapıla", "olağan", "yaşınd",
    ]

    static func similar(_ a: Set<String>, _ b: Set<String>) -> Bool {
        if a == b { return true }
        let common = a.intersection(b)
        if a.contains(where: { $0.hasPrefix("mag:") }) && b.contains(where: { $0.hasPrefix("mag:") }) {
            return common.contains { $0.hasPrefix("mag:") } && common.contains { $0.hasPrefix("place:") }
        }
        if common.contains("kongre") {
            let organisers = a.intersection(parties)
            let other = b.intersection(parties)
            if !organisers.isEmpty && !other.isEmpty && organisers != other { return false }
            if a.intersection(changes) != b.intersection(changes) { return false }
            let d1 = a.first { $0.hasPrefix("date:") }
            let d2 = b.first { $0.hasPrefix("date:") }
            if let d1, let d2, d1 != d2 { return false }
            if common.contains("kongre-date") && !organisers.isEmpty && organisers == other { return true }
        }
        let stageA = a.filter { $0.hasPrefix("ev:") }
        let stageB = b.filter { $0.hasPrefix("ev:") }
        if !stageA.isEmpty && !stageB.isEmpty && stageA.isDisjoint(with: stageB) { return false }
        let amountA = a.filter { $0.hasPrefix("num:") }
        let amountB = b.filter { $0.hasPrefix("num:") }
        if !amountA.isEmpty && !amountB.isEmpty && amountA.isDisjoint(with: amountB) { return false }
        let core = common.filter { !boilerplate.contains($0) && !$0.hasPrefix("ev:") && !$0.hasPrefix("num:") }.count
        if core >= 1 && !amountA.isDisjoint(with: amountB) { return true }
        if core < 2 { return false }
        let ratio = Double(common.count) / Double(a.count + b.count - common.count)
        return common.count >= 4 || (common.count >= 3 && ratio >= 0.2) || ratio >= 0.33
    }

    static func sameStory(_ a: Set<String>, _ b: Set<String>) -> Bool { a.count >= 2 && b.count >= 2 && similar(a, b) }
    static func sameStory(_ a: Article, _ b: Article) -> Bool { sameStory(words(a.title), words(b.title)) }

    private static func coreOverlap(_ a: Set<String>, _ b: Set<String>) -> Int {
        a.intersection(b).filter { !boilerplate.contains($0) && !$0.hasPrefix("ev:") && !$0.hasPrefix("num:") }.count
    }

    /// Whether a headline joins a story: it may match any headline already in it, as long as it still shares two real
    /// words with the first. That keeps a chain of loosely related headlines from turning into one story.
    static func joins(_ terms: Set<String>, _ group: [Set<String>]) -> Bool {
        if similar(terms, group[0]) { return true }
        return group.count > 1 && coreOverlap(terms, group[0]) >= 2 && group.dropFirst().contains { similar(terms, $0) }
    }

    /// Groups headlines that look like the same story, in order. With keepAll, odd ones stand alone.
    static func cluster(_ items: [Article], keepAll: Bool = false) -> [[Article]] {
        var groups: [[Article]] = []
        var members: [[Set<String>]] = []
        var byWord: [String: Set<Int>] = [:]
        for article in items {
            let terms = words(article.title)
            if terms.count < 2 && !keepAll { continue }
            var hits: [Int: Int] = [:]
            if terms.count >= 2 {
                for term in terms { for i in byWord[term] ?? [] { hits[i, default: 0] += 1 } }
            }
            let match = hits.filter { $0.value >= 2 && joins(terms, members[$0.key]) }.keys.min()
            let index = match ?? groups.count
            if match != nil {
                groups[index].append(article)
                members[index].append(terms)
            } else {
                groups.append([article])
                members.append([terms])
            }
            if terms.count >= 2 { for term in terms { byWord[term, default: []].insert(index) } }
        }
        return groups
    }

    private static let prefix = Rx(#"^\s*(son dak[iİIı]ka|fla[sşŞ]|breaking( news)?|[úuÚU]ltima hora|eilmeldung|derni[eèÈ]re minute|ultim'?ora)\s*(haber(i|leri)?)?\s*[:|!\-–—.]*\s*"#, ignoreCase: true)

    /// The headline without its "SON DAKİKA |" label.
    static func cleanTitle(_ t: String) -> String {
        let c = prefix.replace(t, with: "").trimmingCharacters(in: .whitespaces)
        return c.isEmpty ? t : c
    }
}
