package com.ege.newswidget

import java.text.Normalizer

/**
 * Written Turkish in, text EMA Lightning can read out: numbers, dates, times, money, percentages,
 * ordinals, common abbreviations and acronyms become words, then the model's own lowercase alphabet.
 * A small Kotlin take on what normalizer-tr does for the Python package. Never throws.
 */
object TurkishText {
    private val ONES = listOf("", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
    private val TENS = listOf("", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan")
    private val BIG = listOf("", "bin", "milyon", "milyar", "trilyon", "katrilyon")
    private val MONTHS = listOf("ocak", "şubat", "mart", "nisan", "mayıs", "haziran", "temmuz", "ağustos", "eylül", "ekim", "kasım", "aralık")
    private val ORDINAL = mapOf(
        "bir" to "birinci", "iki" to "ikinci", "üç" to "üçüncü", "dört" to "dördüncü", "beş" to "beşinci",
        "altı" to "altıncı", "yedi" to "yedinci", "sekiz" to "sekizinci", "dokuz" to "dokuzuncu", "on" to "onuncu",
        "yirmi" to "yirminci", "otuz" to "otuzuncu", "kırk" to "kırkıncı", "elli" to "ellinci", "altmış" to "altmışıncı",
        "yetmiş" to "yetmişinci", "seksen" to "sekseninci", "doksan" to "doksanıncı", "yüz" to "yüzüncü", "bin" to "bininci",
        "milyon" to "milyonuncu", "milyar" to "milyarıncı", "trilyon" to "trilyonuncu", "sıfır" to "sıfırıncı",
    )
    private val LETTERS = mapOf(
        'A' to "a", 'B' to "be", 'C' to "ce", 'Ç' to "çe", 'D' to "de", 'E' to "e", 'F' to "fe", 'G' to "ge", 'Ğ' to "yumuşak ge",
        'H' to "he", 'I' to "ı", 'İ' to "i", 'J' to "je", 'K' to "ke", 'L' to "le", 'M' to "me", 'N' to "ne", 'O' to "o", 'Ö' to "ö",
        'P' to "pe", 'Q' to "kü", 'R' to "re", 'S' to "se", 'Ş' to "şe", 'T' to "te", 'U' to "u", 'Ü' to "ü", 'V' to "ve",
        'W' to "dabılyu", 'X' to "iks", 'Y' to "ye", 'Z' to "ze",
    )
    private val ABBREV = linkedMapOf(
        "vb." to "ve benzeri", "vs." to "vesaire", "Dr." to "doktor", "Prof." to "profesör", "Doç." to "doçent",
        "Av." to "avukat", "Uzm." to "uzman", "Sn." to "sayın", "No." to "numara", "St." to "saint", "Bkz." to "bakınız",
        "örn." to "örneğin", "yy." to "yüzyıl", "ö.ö." to "öğleden önce", "ö.s." to "öğleden sonra",
    )
    private val UNITS = mapOf(
        "km" to "kilometre", "kg" to "kilogram", "cm" to "santimetre", "mm" to "milimetre", "m" to "metre", "gr" to "gram",
        "lt" to "litre", "ml" to "mililitre", "sn" to "saniye", "dk" to "dakika", "km/s" to "kilometre hız", "°C" to "santigrat derece",
        "°" to "derece", "MW" to "megavat", "kW" to "kilovat", "GB" to "gigabayt", "MB" to "megabayt", "TB" to "terabayt",
    )
    /** Foreign names and brands as a Turkish reader says them; a suffix after an apostrophe stays. */
    private val FOREIGN = mapOf(
        "Trump" to "Tramp", "Biden" to "Bayden", "Musk" to "Mask", "Elon" to "İlon", "Zuckerberg" to "Zakırberg", "Bezos" to "Beyzos",
        "Macron" to "Makron", "Zelenskiy" to "Zelenski", "Zelensky" to "Zelenski", "Starmer" to "Starmır", "Merz" to "Merts",
        "Washington" to "Vaşington", "New York" to "Nüyork", "Los Angeles" to "Los Ancelıs", "White House" to "Vayt Haus",
        "Wall Street" to "Vol Strit", "Silicon Valley" to "Silikon Vadisi",
        "Google" to "Gugıl", "Apple" to "Epıl", "Microsoft" to "Maykrosoft", "Facebook" to "Feysbuk", "Instagram" to "İnstagram",
        "YouTube" to "Yutub", "Youtube" to "Yutub", "Twitter" to "Tivitır", "WhatsApp" to "Vatsap", "Whatsapp" to "Vatsap",
        "Netflix" to "Netfliks", "Spotify" to "Spotifay", "Amazon" to "Amazon", "Xiaomi" to "Şaomi", "Huawei" to "Huavey",
        "OpenAI" to "Open ey ay", "ChatGPT" to "Çet ci pi ti", "Nvidia" to "Envidya", "NVIDIA" to "Envidya", "iPhone" to "ayfon",
        "iPad" to "aypet", "Android" to "Android", "Windows" to "Vindovs", "Bitcoin" to "Bitkoin", "Ethereum" to "İteryum",
        "Starbucks" to "Starbaks", "Boeing" to "Boing", "Airbus" to "Erbas", "SpaceX" to "Speys iks", "Tesla" to "Tesla",
        "Bloomberg" to "Blumberg", "Reuters" to "Roytırs", "Financial Times" to "Faynenşıl Tayms", "Wall Street Journal" to "Vol Strit Curnıl",
        "The Guardian" to "Dı Gardiyın", "Guardian" to "Gardiyın", "New York Times" to "Nüyork Tayms", "Washington Post" to "Vaşington Post",
        "Associated Press" to "Asoşieytıd Pres", "Euronews" to "Yuronyus", "Deutsche Welle" to "Doyçe Velle",
        "Champions League" to "Şampiyonlar Ligi", "Premier League" to "Premiyır Lig", "Europa League" to "Avrupa Ligi",
        "Manchester" to "Mençestır", "Liverpool" to "Liverpul", "Chelsea" to "Çelsi", "Tottenham" to "Totınım", "Juventus" to "Yuventus",
        "Barcelona" to "Barselona", "Mourinho" to "Murinyo", "Mbappé" to "Mbape", "Mbappe" to "Mbape", "Haaland" to "Haland",
        "Taylor Swift" to "Teylır Svift", "Jensen Huang" to "Censın Huang",
        "CEO" to "si i o", "AI" to "ey ay", "BBC" to "bi bi si", "CNN" to "si en en", "FBI" to "ef bi ay", "CIA" to "si ay ey",
        "NBA" to "en bi ey", "UFC" to "yu ef si", "IMF" to "ay em ef", "OPEC" to "Opek", "USB" to "yu es bi", "BMW" to "be me ve",
        "WHO" to "Dünya Sağlık Örgütü", "UN" to "Birleşmiş Milletler", "EU" to "Avrupa Birliği", "LGS" to "le ge se",
    )
    private val FOREIGN_RX by lazy {
        FOREIGN.entries.sortedByDescending { it.key.length }.map { (k, v) -> Regex("(?<![\\p{L}])" + Regex.escape(k) + "(?![\\p{L}])") to v }
    }
    private val VOWELS = "aeıioöuüAEIİOÖUÜ"
    private val TYPO = mapOf('’' to '\'', '‘' to '\'', 'ʼ' to '\'', '´' to '\'', '`' to '\'', '“' to '"', '”' to '"', '„' to '"',
        '«' to '"', '»' to '"', '–' to '-', '—' to '-', '−' to '-')

    fun cardinal(n: Long): String {
        if (n == 0L) return "sıfır"
        if (n < 0) return "eksi " + cardinal(-n)
        val parts = mutableListOf<String>()
        var rest = n; var g = 0
        while (rest > 0 && g < BIG.size) {
            val chunk = (rest % 1000).toInt()
            if (chunk > 0) {
                val words = hundreds(chunk)
                parts.add(0, when {
                    g == 1 && chunk == 1 -> "bin"
                    g == 0 -> words
                    else -> "$words ${BIG[g]}"
                })
            }
            rest /= 1000; g++
        }
        return parts.joinToString(" ")
    }

    private fun hundreds(n: Int): String {
        val h = n / 100; val t = (n / 10) % 10; val o = n % 10
        return listOf(if (h == 0) "" else if (h == 1) "yüz" else ONES[h] + " yüz", TENS[t], ONES[o])
            .filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun ordinal(n: Long): String {
        val w = cardinal(n).split(' ')
        return (w.dropLast(1) + (ORDINAL[w.last()] ?: (w.last() + "inci"))).joinToString(" ")
    }

    /** "1.250.000" and "3,5" style numbers; "2,5" reads "iki virgül beş". */
    private fun number(s: String): String {
        val t = s.trim()
        if (Regex("\\d{1,3}(\\.\\d{3})+").matches(t)) return cardinal(t.replace(".", "").toLongOrNull() ?: return t)
        val m = Regex("(\\d+)(?:[.,](\\d+))?").matchEntire(t) ?: return t
        val whole = m.groupValues[1].toLongOrNull()?.let { cardinal(it) } ?: return t
        val frac = m.groupValues[2]
        if (frac.isEmpty()) return whole
        val f = if (frac.length <= 3 && !frac.startsWith("0")) cardinal(frac.toLong())
        else frac.map { ONES.getOrNull(it - '0')?.ifEmpty { "sıfır" } ?: "" }.joinToString(" ")
        return "$whole virgül $f"
    }

    private const val NUM = "\\d{1,3}(?:\\.\\d{3})+(?:,\\d+)?|\\d+(?:,\\d+)?"

    private fun spell(acr: String) = acr.mapNotNull { LETTERS[it] }.joinToString(" ")

    /** Read an all-caps word as a word when it sounds like one (NATO, TÜİK), else letter by letter (THY, ABD). */
    private fun acronym(a: String): String {
        if (a.length <= 2) return spell(a)
        val v = a.count { it in VOWELS }
        val sayable = v > 0 && !Regex("[^$VOWELS]{3}").containsMatchIn(a) &&
            !Regex("^[^$VOWELS]{2}").containsMatchIn(a) && !Regex("[^$VOWELS]{2}$").containsMatchIn(a)
        return if (sayable) a else spell(a)
    }

    fun spoken(input: String): String = runCatching {
        var t = input.map { TYPO[it] ?: it }.joinToString("").replace("…", "...")
        t = t.replace(Regex("[\\u0000-\\u0008\\u000B-\\u001F\\u007F-\\u009F\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), " ")
        ABBREV.forEach { (k, v) -> t = t.replace(Regex("(?<![\\p{L}])" + Regex.escape(k)), v) }
        // Dates: 17.12.2026 -> on yedi aralık iki bin yirmi altı
        t = Regex("\\b(\\d{1,2})[./](\\d{1,2})[./](\\d{4})\\b").replace(t) { m ->
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt()
            if (d in 1..31 && mo in 1..12) "${cardinal(d.toLong())} ${MONTHS[mo - 1]} ${cardinal(m.groupValues[3].toLong())}" else m.value
        }
        // Times: 14:30 -> on dört otuz; 09:05 -> dokuz sıfır beş
        t = Regex("\\b(\\d{1,2}):(\\d{2})\\b").replace(t) { m ->
            val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt()
            if (h > 24 || mi > 59) m.value
            else cardinal(h.toLong()) + if (mi == 0) "" else " " + (if (mi < 10) "sıfır " else "") + cardinal(mi.toLong())
        }
        // Percentages: %5, % 5,5, 5%
        t = Regex("%\\s?($NUM)").replace(t) { "yüzde " + number(it.groupValues[1]) }
        t = Regex("($NUM)\\s?%").replace(t) { "yüzde " + number(it.groupValues[1]) }
        // Money
        t = Regex("[₺]\\s?($NUM)").replace(t) { number(it.groupValues[1]) + " lira" }
        t = Regex("\\$\\s?($NUM)").replace(t) { number(it.groupValues[1]) + " dolar" }
        t = Regex("€\\s?($NUM)").replace(t) { number(it.groupValues[1]) + " avro" }
        t = Regex("£\\s?($NUM)").replace(t) { number(it.groupValues[1]) + " sterlin" }
        t = Regex("($NUM)\\s?(TL|₺)(?![\\p{L}])").replace(t) { number(it.groupValues[1]) + " lira" }
        t = Regex("($NUM)\\s?(\\$|USD)(?![\\p{L}])").replace(t) { number(it.groupValues[1]) + " dolar" }
        t = Regex("($NUM)\\s?(€|EUR)(?![\\p{L}])").replace(t) { number(it.groupValues[1]) + " avro" }
        // Units right after a number
        UNITS.entries.sortedByDescending { it.key.length }.forEach { (k, v) ->
            t = Regex("($NUM)\\s?" + Regex.escape(k) + "(?![\\p{L}\\d])").replace(t) { number(it.groupValues[1]) + " " + v }
        }
        // Ordinals: "3. toplantı" (a lowercase word follows)
        t = Regex("\\b(\\d+)\\.(?=\\s+[a-zçğıöşü])").replace(t) { ordinal(it.groupValues[1].toLong()) }
        // Numbers with a suffix: 2026'da -> iki bin yirmi altıda
        t = Regex("($NUM)'(\\p{L}+)").replace(t) { number(it.groupValues[1]) + it.groupValues[2] }
        // Ranges: 3-5 -> üç beş
        t = Regex("(\\d+)-(\\d+)").replace(t) { number(it.groupValues[1]) + " " + number(it.groupValues[2]) }
        t = Regex(NUM).replace(t) { number(it.value) }
        FOREIGN_RX.forEach { (rx, v) -> t = rx.replace(t, v) }
        // Acronyms, also with a suffix: THY'nin -> te he yenin
        t = Regex("(?<![\\p{L}])([A-ZÇĞİÖŞÜ]{2,6})(?:'(\\p{L}+))?(?![\\p{L}])").replace(t) { m ->
            acronym(m.groupValues[1]) + m.groupValues[2]
        }
        t.replace("&", " ve ").replace("+", " artı ").replace("=", " eşittir ")
    }.getOrDefault(input)

    /** The model's alphabet: Turkish lowercase, accents off other letters, anything unknown to a space. */
    fun alphabet(text: String, vocab: Set<Char>): String {
        val low = text.replace("İ", "i").replace("I", "ı").lowercase(java.util.Locale.forLanguageTag("tr"))
        val sb = StringBuilder()
        for (ch in low) {
            val c = if (ch in "çğıöşü") ch.toString()
            else Normalizer.normalize(ch.toString(), Normalizer.Form.NFKD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            sb.append(if (c.isNotEmpty() && c.all { it in vocab }) c else " ")
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    /** Pieces of about ten seconds, each ending on a sentence end, with the pause after it. */
    fun chunks(text: String, speed: Float): List<Pair<String, Float>> {
        val limit = minOf(250, (18f * 10f * speed).toInt())
        val cuts = listOf(Regex("[.!?]+[\"')]*(?= )") to 0.25f, Regex("[,;:](?= )") to 0.12f, Regex("\\S(?= )") to 0.12f)
        val out = mutableListOf<Pair<String, Float>>()
        var rest = text.trim()
        while (rest.isNotEmpty()) {
            var cut = rest.length; var pause = 0f
            if (rest.length > limit) {
                cut = limit
                for ((p, gap) in cuts) {
                    val end = p.findAll(rest.substring(0, minOf(rest.length, limit + 1))).lastOrNull()?.range?.last?.plus(1)
                    if (end != null) { cut = end; pause = gap; break }
                }
            }
            val piece = rest.substring(0, cut).trim(); rest = rest.substring(cut).trim()
            if (piece.any { it.isLetter() }) out += finish(piece) to pause
        }
        if (out.isNotEmpty()) out[out.lastIndex] = out.last().first to 0f
        return out
    }

    private fun finish(p: String): String =
        if (p.trimEnd('"', '\'', ')').lastOrNull() in listOf('.', '!', '?')) p else p.trimEnd(',', ';', ':', '-', ' ') + "."
}
