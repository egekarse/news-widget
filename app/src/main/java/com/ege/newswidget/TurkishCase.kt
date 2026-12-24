package com.ege.newswidget

/** Checks of case-insensitive matching on Turkish capitals, run on the JVM and on the device. */
internal object TurkishCase {
    fun probes(): List<Pair<String, Boolean>> = listOf(
        "raw işte~İşte" to Regex("işte", RegexOption.IGNORE_CASE).containsMatchIn("Yeni asgari ücret: İşte 2027 tutarları"),
        "raw istanbul~İSTANBUL" to Regex("istanbul", RegexOption.IGNORE_CASE).containsMatchIn("İSTANBUL'DA KAR"),
        "raw ılık~ILIK" to Regex("ılık", RegexOption.IGNORE_CASE).containsMatchIn("ILIK HAVA"),
        "raw şimdi~ŞİMDİ" to Regex("şimdi", RegexOption.IGNORE_CASE).containsMatchIn("ŞİMDİ"),
        "vague İşte tutarları" to Gundem.vague("Yeni asgari ücret birçok ödemeyi değiştirecek: İşte 2027 tutarları"),
        "vague İŞTE" to Gundem.vague("Asgari ücret belli oldu: İŞTE YENİ RAKAMLAR"),
        "bait İşte detaylar" to !Breaking.usableLine("Merkez Bankası faiz kararını açıkladı! İşte detaylar"),
        "bait MERAK EDİLEN" to !Breaking.usableLine("MERAK EDİLEN SORU YANITLANDI"),
    )
}
