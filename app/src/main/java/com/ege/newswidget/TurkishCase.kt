package com.ege.newswidget

/** Checks of case-insensitive matching on Turkish capitals, run on the JVM and on the device. */
internal object TurkishCase {
    fun probes(): List<Pair<String, Boolean>> = listOf(
        "işte~İşte" to turkishRegex("işte").containsMatchIn("Yeni asgari ücret: İşte 2027 tutarları"),
        "istanbul~İSTANBUL" to turkishRegex("istanbul").containsMatchIn("İSTANBUL'DA KAR"),
        "ılık~ILIK" to turkishRegex("ılık").containsMatchIn("ILIK HAVA"),
        "şimdi~ŞİMDİ" to turkishRegex("şimdi").containsMatchIn("ŞİMDİ"),
        "vague İşte tutarları" to Gundem.vague("Yeni asgari ücret birçok ödemeyi değiştirecek: İşte 2027 tutarları"),
        "vague İŞTE" to Gundem.vague("Asgari ücret belli oldu: İŞTE YENİ RAKAMLAR"),
        "bait İşte detaylar" to !Breaking.usableLine("Merkez Bankası faiz kararını açıkladı! İşte detaylar"),
        "bait MERAK EDİLEN" to !Breaking.usableLine("MERAK EDİLEN SORU YANITLANDI"),
        "son dakika label" to (Breaking.cleanTitle("SON DAKİKA | Meclis yeni yasayı kabul etti") == "Meclis yeni yasayı kabul etti"),
        "exact group keeps I" to !turkishRegex("(?-i:[ı])").containsMatchIn("IRAK"),
    )
}

/**
 * A case-insensitive regex that also matches Turkish capitals on Android. Android's engine folds İ and ı to
 * themselves, so "işte" missed "İşte" and "ılık" missed "ILIK" on phones while the JVM tests passed. Every i, ı and İ
 * in the pattern is given its other case; groups marked (?-i:...) stay as they are.
 */
internal fun turkishRegex(pattern: String, vararg options: RegexOption): Regex =
    Regex(TurkishCase.fold(pattern), setOf(RegexOption.IGNORE_CASE) + options)

internal fun TurkishCase.fold(p: String): String {
    val pairs = mapOf('i' to "iİ", 'ı' to "ıI", 'İ' to "İi")
    val out = StringBuilder(p.length + 16)
    val groups = ArrayDeque<Boolean>()  // true for a (?-i:...) group
    var exact = 0
    var inClass = false
    var i = 0
    fun copyTo(end: Char) { while (i < p.length) { val c = p[i++]; out.append(c); if (c == end) break } }
    while (i < p.length) {
        val c = p[i]
        when {
            c == '\\' -> {
                out.append(c); i++
                if (i < p.length) {
                    val e = p[i++]; out.append(e)
                    when {
                        (e == 'p' || e == 'P' || e == 'x') && i < p.length && p[i] == '{' -> copyTo('}')
                        e == 'u' -> repeat(4) { if (i < p.length) out.append(p[i++]) }
                        e == 'x' -> repeat(2) { if (i < p.length) out.append(p[i++]) }
                    }
                }
            }
            inClass -> {
                if (c == ']') inClass = false
                out.append(if (exact == 0) pairs[c] ?: c.toString() else c.toString()); i++
            }
            c == '[' -> {
                inClass = true; out.append(c); i++
                if (i < p.length && p[i] == '^') out.append(p[i++])
                if (i < p.length && p[i] == ']') out.append(p[i++])
            }
            c == '(' -> {
                out.append(c); i++
                if (i < p.length && p[i] == '?') {
                    out.append(p[i++])
                    if (i < p.length && p[i] == '<' && i + 1 < p.length && p[i + 1].isLetter()) {
                        copyTo('>'); groups.addLast(false)
                    } else if (i < p.length && (p[i].isLetter() || p[i] == '-')) {
                        val start = i
                        while (i < p.length && (p[i].isLetter() || p[i] == '-')) out.append(p[i++])
                        val flags = p.substring(start, i)
                        if (i < p.length && p[i] == ':') {
                            out.append(p[i++]); val off = "-" in flags && 'i' in flags.substringAfter('-')
                            groups.addLast(off); if (off) exact++
                        } else if (i < p.length) out.append(p[i++])  // (?flags) for the rest: not used here
                    } else groups.addLast(false)
                } else groups.addLast(false)
            }
            c == ')' -> { if (groups.removeLastOrNull() == true) exact--; out.append(c); i++ }
            c == '{' -> copyTo('}')
            else -> { out.append(if (exact == 0 && c in pairs) "[" + pairs[c] + "]" else c.toString()); i++ }
        }
    }
    return out.toString()
}
