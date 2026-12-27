import Foundation

extension Rx {
    /// Replaces every match with what `make` returns for it and its groups.
    func replace(_ s: String, _ make: ([String]) -> String) -> String {
        var out = "", last = s.startIndex
        for m in re.matches(in: s, range: NSRange(s.startIndex..., in: s)) {
            guard let r = Range(m.range, in: s) else { continue }
            out += s[last..<r.lowerBound]
            out += make((0..<m.numberOfRanges).map { i in Range(m.range(at: i), in: s).map { String(s[$0]) } ?? "" })
            last = r.upperBound
        }
        return out + s[last...]
    }
}

/// Android's TurkishText.kt: written Turkish in, text the natural voices can read out. Numbers, dates, times, money,
/// percentages, ordinals, common abbreviations and acronyms become words, then the model's own lowercase alphabet.
enum TurkishText {
    private static let ones = ["", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz"]
    private static let tens = ["", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan"]
    private static let big = ["", "bin", "milyon", "milyar", "trilyon", "katrilyon"]
    private static let months = ["ocak", "şubat", "mart", "nisan", "mayıs", "haziran", "temmuz", "ağustos", "eylül", "ekim", "kasım", "aralık"]
    private static let ordinals = [
        "bir": "birinci", "iki": "ikinci", "üç": "üçüncü", "dört": "dördüncü", "beş": "beşinci",
        "altı": "altıncı", "yedi": "yedinci", "sekiz": "sekizinci", "dokuz": "dokuzuncu", "on": "onuncu",
        "yirmi": "yirminci", "otuz": "otuzuncu", "kırk": "kırkıncı", "elli": "ellinci", "altmış": "altmışıncı",
        "yetmiş": "yetmişinci", "seksen": "sekseninci", "doksan": "doksanıncı", "yüz": "yüzüncü", "bin": "bininci",
        "milyon": "milyonuncu", "milyar": "milyarıncı", "trilyon": "trilyonuncu", "sıfır": "sıfırıncı",
    ]
    private static let letters: [Character: String] = [
        "A": "a", "B": "be", "C": "ce", "Ç": "çe", "D": "de", "E": "e", "F": "fe", "G": "ge", "Ğ": "yumuşak ge",
        "H": "he", "I": "ı", "İ": "i", "J": "je", "K": "ke", "L": "le", "M": "me", "N": "ne", "O": "o", "Ö": "ö",
        "P": "pe", "Q": "kü", "R": "re", "S": "se", "Ş": "şe", "T": "te", "U": "u", "Ü": "ü", "V": "ve",
        "W": "dabılyu", "X": "iks", "Y": "ye", "Z": "ze",
    ]
    private static let abbreviations: [(Rx, String)] = [
        ("vb.", "ve benzeri"), ("vs.", "vesaire"), ("Dr.", "doktor"), ("Prof.", "profesör"), ("Doç.", "doçent"),
        ("Av.", "avukat"), ("Uzm.", "uzman"), ("Sn.", "sayın"), ("No.", "numara"), ("St.", "saint"), ("Bkz.", "bakınız"),
        ("örn.", "örneğin"), ("yy.", "yüzyıl"), ("ö.ö.", "öğleden önce"), ("ö.s.", "öğleden sonra"),
    ].map { (Rx(#"(?<![\p{L}])"# + Rx.escape($0.0)), $0.1) }
    private static let units: [(Rx, String)] = [
        "km": "kilometre", "kg": "kilogram", "cm": "santimetre", "mm": "milimetre", "m": "metre", "gr": "gram",
        "lt": "litre", "ml": "mililitre", "sn": "saniye", "dk": "dakika", "km/s": "kilometre hız", "°C": "santigrat derece",
        "°": "derece", "MW": "megavat", "kW": "kilovat", "GB": "gigabayt", "MB": "megabayt", "TB": "terabayt",
    ].sorted { ($0.key.count, $0.key) > ($1.key.count, $1.key) }.map { (Rx("(\(num))\\s?" + Rx.escape($0.key) + #"(?![\p{L}\d])"#), $0.value) }
    /// Foreign names and brands as a Turkish reader says them; a suffix after an apostrophe stays.
    private static let foreign: [(Rx, String)] = [
        "Trump": "Tramp", "Biden": "Bayden", "Musk": "Mask", "Elon": "İlon", "Zuckerberg": "Zakırberg", "Bezos": "Beyzos",
        "Macron": "Makron", "Zelenskiy": "Zelenski", "Zelensky": "Zelenski", "Starmer": "Starmır", "Merz": "Merts",
        "Washington": "Vaşington", "New York": "Nüyork", "Los Angeles": "Los Ancelıs", "White House": "Vayt Haus",
        "Wall Street": "Vol Strit", "Silicon Valley": "Silikon Vadisi",
        "Google": "Gugıl", "Apple": "Epıl", "Microsoft": "Maykrosoft", "Facebook": "Feysbuk", "Instagram": "İnstagram",
        "YouTube": "Yutub", "Youtube": "Yutub", "Twitter": "Tivitır", "WhatsApp": "Vatsap", "Whatsapp": "Vatsap",
        "Netflix": "Netfliks", "Spotify": "Spotifay", "Xiaomi": "Şaomi", "Huawei": "Huavey",
        "OpenAI": "Open ey ay", "ChatGPT": "Çet ci pi ti", "Nvidia": "Envidya", "NVIDIA": "Envidya", "iPhone": "ayfon",
        "iPad": "aypet", "Windows": "Vindovs", "Bitcoin": "Bitkoin", "Ethereum": "İteryum",
        "Starbucks": "Starbaks", "Boeing": "Boing", "Airbus": "Erbas", "SpaceX": "Speys iks",
        "Bloomberg": "Blumberg", "Reuters": "Roytırs", "Financial Times": "Faynenşıl Tayms", "Wall Street Journal": "Vol Strit Curnıl",
        "The Guardian": "Dı Gardiyın", "Guardian": "Gardiyın", "New York Times": "Nüyork Tayms", "Washington Post": "Vaşington Post",
        "Associated Press": "Asoşieytıd Pres", "Euronews": "Yuronyus", "Deutsche Welle": "Doyçe Velle",
        "Champions League": "Şampiyonlar Ligi", "Premier League": "Premiyır Lig", "Europa League": "Avrupa Ligi",
        "Manchester": "Mençestır", "Liverpool": "Liverpul", "Chelsea": "Çelsi", "Tottenham": "Totınım", "Juventus": "Yuventus",
        "Barcelona": "Barselona", "Mourinho": "Murinyo", "Mbappé": "Mbape", "Mbappe": "Mbape", "Haaland": "Haland",
        "Taylor Swift": "Teylır Svift", "Jensen Huang": "Censın Huang",
        "CEO": "si i o", "AI": "ey ay", "BBC": "bi bi si", "CNN": "si en en", "FBI": "ef bi ay", "CIA": "si ay ey",
        "NBA": "en bi ey", "UFC": "yu ef si", "IMF": "ay em ef", "OPEC": "Opek", "USB": "yu es bi", "BMW": "be me ve",
        "WHO": "Dünya Sağlık Örgütü", "UN": "Birleşmiş Milletler", "EU": "Avrupa Birliği", "LGS": "le ge se",
    ].sorted { ($0.key.count, $0.key) > ($1.key.count, $1.key) }.map { (Rx(#"(?<![\p{L}])"# + Rx.escape($0.key) + #"(?![\p{L}])"#), $0.value) }
    private static let vowels = "aeıioöuüAEIİOÖUÜ"
    private static let typography: [Character: Character] = ["’": "'", "‘": "'", "ʼ": "'", "´": "'", "`": "'", "“": "\"", "”": "\"", "„": "\"",
                                                             "«": "\"", "»": "\"", "–": "-", "—": "-", "−": "-"]

    static func cardinal(_ n: Int) -> String {
        if n == 0 { return "sıfır" }
        if n < 0 { return "eksi " + cardinal(-n) }
        var parts: [String] = []
        var rest = n, group = 0
        while rest > 0 && group < big.count {
            let chunk = rest % 1000
            if chunk > 0 {
                parts.insert(group == 1 && chunk == 1 ? "bin" : group == 0 ? hundreds(chunk) : hundreds(chunk) + " " + big[group], at: 0)
            }
            rest /= 1000
            group += 1
        }
        return parts.joined(separator: " ")
    }

    private static func hundreds(_ n: Int) -> String {
        let h = n / 100
        return [h == 0 ? "" : h == 1 ? "yüz" : ones[h] + " yüz", tens[n / 10 % 10], ones[n % 10]].filter { !$0.isEmpty }.joined(separator: " ")
    }

    static func ordinal(_ n: Int) -> String {
        var w = cardinal(n).split(separator: " ").map(String.init)
        let last = w.removeLast()
        return (w + [ordinals[last] ?? last + "inci"]).joined(separator: " ")
    }

    private static let grouped = Rx(#"^\d{1,3}(\.\d{3})+$"#)
    private static let decimal = Rx(#"^(\d+)(?:[.,](\d+))?$"#)

    /// "1.250.000" and "3,5" style numbers; "2,5" reads "iki virgül beş".
    private static func number(_ s: String) -> String {
        let t = s.trimmingCharacters(in: .whitespaces)
        if grouped.matches(t) { return Int(t.replacingOccurrences(of: ".", with: "")).map(cardinal) ?? t }
        guard let m = decimal.find(t), let whole = Int(m[1]) else { return t }
        let frac = m[2]
        if frac.isEmpty { return cardinal(whole) }
        let f = frac.count <= 3 && !frac.hasPrefix("0") ? cardinal(Int(frac) ?? 0)
            : frac.map { c in c.wholeNumberValue.map { $0 == 0 ? "sıfır" : ones[$0] } ?? "" }.joined(separator: " ")
        return cardinal(whole) + " virgül " + f
    }

    private static let num = #"\d{1,3}(?:\.\d{3})+(?:,\d+)?|\d+(?:,\d+)?"#
    private static let control = Rx(#"[\x{0000}-\x{0008}\x{000B}-\x{001F}\x{007F}-\x{009F}\x{200E}\x{200F}\x{202A}-\x{202E}\x{2066}-\x{2069}]"#)
    private static let date = Rx(#"\b(\d{1,2})[./](\d{1,2})[./](\d{4})\b"#)
    private static let time = Rx(#"\b(\d{1,2}):(\d{2})\b"#)
    private static let ordinalRx = Rx(#"\b(\d+)\.(?=\s+[a-zçğıöşü])"#)
    private static let suffixed = Rx("(\(num))'(\\p{L}+)")
    private static let range = Rx(#"(\d+)-(\d+)"#)
    private static let anyNumber = Rx(num)
    private static let acronymRx = Rx(#"(?<![\p{L}])([A-ZÇĞİÖŞÜ]{2,6})(?:'(\p{L}+))?(?![\p{L}])"#)
    private static let before: [(Rx, String)] = [
        (Rx("%\\s?(\(num))"), "yüzde "), (Rx("(\(num))\\s?%"), "yüzde "),
    ]
    private static let money: [(Rx, String)] = [
        (Rx("₺\\s?(\(num))"), " lira"), (Rx("\\$\\s?(\(num))"), " dolar"), (Rx("€\\s?(\(num))"), " avro"), (Rx("£\\s?(\(num))"), " sterlin"),
        (Rx("(\(num))\\s?(?:TL|₺)(?![\\p{L}])"), " lira"), (Rx("(\(num))\\s?(?:\\$|USD)(?![\\p{L}])"), " dolar"),
        (Rx("(\(num))\\s?(?:€|EUR)(?![\\p{L}])"), " avro"),
    ]

    private static let consonants = (Rx("[^\(vowels)]{3}"), Rx("^[^\(vowels)]{2}"), Rx("[^\(vowels)]{2}$"))

    /// An all-caps word is read as a word when it sounds like one (NATO, TÜİK), else letter by letter (THY, ABD).
    private static func acronym(_ a: String) -> String {
        let spelled = a.compactMap { letters[$0] }.joined(separator: " ")
        if a.count <= 2 { return spelled }
        let sayable = a.contains { vowels.contains($0) } && !consonants.0.matches(a) && !consonants.1.matches(a) && !consonants.2.matches(a)
        return sayable ? a : spelled
    }

    static func spoken(_ input: String) -> String {
        var t = String(input.precomposedStringWithCanonicalMapping.map { typography[$0] ?? $0 }).replacingOccurrences(of: "…", with: "...")
        t = control.replace(t, with: " ")
        for (rx, v) in abbreviations { t = rx.replace(t, with: v) }
        // 17.12.2026 -> on yedi aralık iki bin yirmi altı
        t = date.replace(t) { m in
            guard let d = Int(m[1]), let mo = Int(m[2]), let y = Int(m[3]), (1...31).contains(d), (1...12).contains(mo) else { return m[0] }
            return "\(cardinal(d)) \(months[mo - 1]) \(cardinal(y))"
        }
        // 14:30 -> on dört otuz; 09:05 -> dokuz sıfır beş
        t = time.replace(t) { m in
            guard let h = Int(m[1]), let mi = Int(m[2]), h <= 24, mi <= 59 else { return m[0] }
            return cardinal(h) + (mi == 0 ? "" : " " + (mi < 10 ? "sıfır " : "") + cardinal(mi))
        }
        for (rx, word) in before { t = rx.replace(t) { word + number($0[1]) } }
        for (rx, word) in money { t = rx.replace(t) { number($0[1]) + word } }
        for (rx, word) in units { t = rx.replace(t) { number($0[1]) + " " + word } }
        // "3. toplantı": a lowercase word follows.
        t = ordinalRx.replace(t) { ordinal(Int($0[1]) ?? 0) }
        // 2026'da -> iki bin yirmi altıda
        t = suffixed.replace(t) { number($0[1]) + $0[2] }
        t = range.replace(t) { number($0[1]) + " " + number($0[2]) }
        t = anyNumber.replace(t) { number($0[0]) }
        for (rx, v) in foreign { t = rx.replace(t, with: v) }
        // THY'nin -> te he yenin
        t = acronymRx.replace(t) { acronym($0[1]) + $0[2] }
        return t.replacingOccurrences(of: "&", with: " ve ").replacingOccurrences(of: "+", with: " artı ").replacingOccurrences(of: "=", with: " eşittir ")
    }

    private static let spaces = Rx(#"\s+"#)

    static func lower(_ s: String) -> String {
        s.replacingOccurrences(of: "İ", with: "i", options: .literal).replacingOccurrences(of: "I", with: "ı", options: .literal).lowercased()
    }

    /// The model's alphabet: Turkish lowercase, accents off other letters, anything unknown to a space.
    static func alphabet(_ text: String, _ vocab: Set<Character>) -> String {
        var out = ""
        for ch in lower(text) {
            let c = "çğıöşü".contains(ch) ? String(ch)
                : String(String.UnicodeScalarView(String(ch).decomposedStringWithCompatibilityMapping.unicodeScalars.filter { $0.properties.generalCategory != .nonspacingMark }))
            out += !c.isEmpty && c.allSatisfy(vocab.contains) ? c : " "
        }
        return spaces.replace(out, with: " ").trimmingCharacters(in: .whitespaces)
    }

    private static let cuts: [(Rx, Float)] = [(Rx(#"[.!?]+["')]*(?= )"#), 0.25), (Rx(#"[,;:](?= )"#), 0.12), (Rx(#"\S(?= )"#), 0.12)]

    /// Pieces of about ten seconds, each ending on a sentence end, with the pause after it.
    static func chunks(_ text: String) -> [(text: String, pause: Float)] {
        let limit = 180
        var out: [(text: String, pause: Float)] = []
        var rest = text.trimmingCharacters(in: .whitespaces)
        while !rest.isEmpty {
            var cut = rest.count
            var pause: Float = 0
            if rest.count > limit {
                cut = limit
                let head = String(rest.prefix(limit + 1))
                for (rx, gap) in cuts {
                    guard let m = rx.re.matches(in: head, range: NSRange(head.startIndex..., in: head)).last, let r = Range(m.range, in: head) else { continue }
                    cut = head.distance(from: head.startIndex, to: r.upperBound)
                    pause = gap
                    break
                }
            }
            let piece = rest.prefix(cut).trimmingCharacters(in: .whitespaces)
            rest = String(rest.dropFirst(cut)).trimmingCharacters(in: .whitespaces)
            if piece.contains(where: \.isLetter) { out.append((finish(piece), pause)) }
        }
        if !out.isEmpty { out[out.count - 1].pause = 0 }
        return out
    }

    private static func finish(_ p: String) -> String {
        if let last = p.trimmingCharacters(in: CharacterSet(charactersIn: "\"')")).last, ".!?".contains(last) { return p }
        var t = p
        while let last = t.last, ",;:- ".contains(last) { t.removeLast() }
        return t + "."
    }

    private static let sentence = Rx(#"(?<=[.!?…:])\s+(?=["'“(]?[A-ZÇĞİÖŞÜ0-9])"#)
    private static let clause = Rx(#"[,;]\s"#)

    /// Whole sentences, packed into pieces of up to `max` characters, made one after another so playback starts after the first.
    static func pieces(_ text: String, max: Int = 260) -> [String] {
        var sentences: [String] = []
        for part in sentence.split(text.trimmingCharacters(in: .whitespacesAndNewlines)) {
            var p = part.trimmingCharacters(in: .whitespacesAndNewlines)
            while p.count > max {
                let head = String(p.prefix(max))
                let clauses = clause.re.matches(in: head, range: NSRange(head.startIndex..., in: head)).compactMap { Range($0.range, in: head) }
                    .map { head.distance(from: head.startIndex, to: $0.upperBound) }
                let space = head.lastIndex(of: " ").map { head.distance(from: head.startIndex, to: $0) + 1 }
                let cut = clauses.last { $0 >= 40 } ?? space.flatMap { $0 > 1 ? $0 : nil } ?? max
                sentences.append(p.prefix(cut).trimmingCharacters(in: .whitespaces))
                p = p.dropFirst(cut).trimmingCharacters(in: .whitespaces)
            }
            if !p.isEmpty { sentences.append(p) }
        }
        var out: [String] = []
        for s in sentences {
            // The first piece stays short so the voice starts quickly.
            let limit = out.count <= 1 ? max / 2 : max
            if let last = out.last, last.count + 1 + s.count <= limit { out[out.count - 1] = last + " " + s } else { out.append(s) }
        }
        return out
    }

    /// The breath after a piece: longer after a full stop.
    static func pause(after piece: String) -> Double { piece.last.map { ".!?…".contains($0) } == true ? 0.35 : 0.2 }
}

/// What is read of a story: its text, not its headline, which the reader has just seen (Ege, Dec 27). A story with nothing else is
/// read by its headline.
enum ReadAloud {
    static func paragraphs(title: String, _ text: [String]) -> [String] {
        func bare(_ s: String) -> String { Breaking.norm(s).trimmingCharacters(in: .whitespacesAndNewlines.union(.punctuationCharacters)) }
        var head = Breaking.cleanTitle(title)
        var out = text.filter { !$0.allSatisfy(\.isWhitespace) }
        // Some pages repeat the headline as their first line.
        while let first = out.first, bare(first) == bare(head) || bare(first) == bare(title) { out.removeFirst() }
        if !out.isEmpty { return out }
        while head.hasSuffix(".") { head.removeLast() }
        return head.isEmpty ? [] : [head + "."]
    }
}
