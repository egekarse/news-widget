package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Son dakika without Google's front page (Ege, Dec 28): headlines as the outlets ran them, none of them in Google's first ten. */
class BreakingDec28Test {
    // In the machine's own time zone, as the phone's night is.
    private fun at(day: Int, clock: String) = LocalDateTime.of(2026, 12, day, clock.take(2).toInt(), clock.takeLast(2).toInt()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun line(day: Int, now: String, vararg news: Triple<String, String, String>, s: AppSettings = AppSettings(onboarded = true)): List<String> {
        val list = news.map { (clock, source, title) -> Article(title = title, link = "https://ornek.example/$source/$clock", source = source, time = at(day, clock)) }.sortedByDescending { it.time }
        return Breaking.candidates(emptyList(), list, emptyList(), s, at(day, now)).map { it.first().title }
    }

    private val cuba = arrayOf(
        Triple("10:14", "TRT Haber", "Trump: ABD Küba'yı vurdu"),
        Triple("10:14", "Bloomberg HT", "ABD'den Küba'ya nokta atışı saldırı"),
        Triple("10:15", "Hürriyet", "Son dakika... ABD Küba'ya saldırı başlattı Havana'da patlama sesleri! Küba ABD'ye meydan okudu: Vatan ya da ölüm"),
        Triple("10:16", "BirGün", "Haydut ABD, Küba'ya saldırdı: \"Vatan ya da ölüm, kazanacağız!\""),
        Triple("10:16", "Odatv", "ABD Küba'ya saldırdı"),
        Triple("10:16", "Sabah", "SON DAKİKA | ABD, Küba'ya askeri saldırı başlattığını açıkladı! Donald Trump'tan açıklama"),
    )

    @Test fun sixOutletsAtOnceNeedNoFrontPage() {
        assertEquals(1, line(28, "10:15", *cuba).size)
        assertTrue(line(28, "10:15", *cuba.take(5).toTypedArray()).isEmpty())
        assertTrue(line(28, "10:15", *cuba, s = AppSettings(onboarded = true, sensitivity = Sensitivity.LOW)).isEmpty())
    }

    @Test fun atNightTheStoryIsLeftForTheMorning() {
        val night = cuba.map { it.copy(first = "02" + it.first.drop(2)) }.toTypedArray()
        assertTrue(line(28, "02:30", *night).isEmpty())
        assertEquals(1, line(28, "02:30", *night, s = AppSettings(onboarded = true, quietNights = false)).size)
    }

    @Test fun aCollapseToldByFourOutletsNeedsNoFrontPage() {
        val esenyurt = arrayOf(
            Triple("14:57", "Hürriyet", "Esenyurt'ta yıkımı yapılan bina çöktü! Yol trafiğe kapatıldı, ekipler sevk edildi"),
            Triple("15:08", "Haber7", "Esenyurt'taki kontrolsüz yıkımda bina yola devrildi"),
            Triple("15:13", "DHA", "Esenyurt’ta yıkımı yapılan bina yola doğru devrildi"),
            Triple("15:37", "BirGün", "Esenyurt'ta yıkılan bina E5'e devrildi"),
        )
        assertTrue(line(28, "15:30", *esenyurt.take(3).toTypedArray()).isEmpty())
        assertEquals(1, line(28, "15:45", *esenyurt).size)
    }

    @Test fun aSpeechOrAVisitIsNoBreakingNews() {
        assertTrue(line(28, "14:00",
            Triple("13:44", "TELE1", "Cumhurbaşkanı Erdoğan: 2027'de GÖKBEY helikopter ambulansımız da milletimizin hizmetinde olacak"),
            Triple("13:45", "TRT Haber", "Cumhurbaşkanı Erdoğan: Milli gururumuz GÖKBEY 2027'de milletimizin hizmetinde olacak"),
            Triple("13:50", "NTV", "Cumhurbaşkanı Erdoğan: Sağlık hizmetlerinde devrim yaptık"),
            Triple("13:52", "Milliyet", "Cumhurbaşkanı Erdoğan: Sağlık alanında 24 senede devrim yaptık"),
            Triple("13:55", "Sabah", "Son dakika | Başkan Erdoğan: Sağlık alanında devrim yaptık"),
            Triple("13:59", "CNN Türk", "SON DAKİKA! Cumhurbaşkanı Erdoğan: \"Sağlıkta tam bir devrim yaptık\""),
            Triple("14:01", "Sözcü", "Cumhurbaşkanı Erdoğan: \"Sağlık alanında 24 senede devrim yaptık\""),
        ).isEmpty())
        assertTrue(line(24, "20:15",
            Triple("19:55", "Hürriyet", "Son dakika... Cumhurbaşkanı Erdoğan, AYM Başkanı İnce'yi kabul etti"),
            Triple("19:59", "İHA", "Cumhurbaşkanı Erdoğan, AYM Başkanı İnce’yi kabul etti"),
            Triple("20:00", "Sözcü", "Cumhurbaşkanı Erdoğan, AYM Başkanı İnce’yi kabul etti"),
            Triple("20:00", "CNN Türk", "SON DAKİKA | Cumhurbaşkanı Erdoğan, AYM Başkanı Muhterem İnce'yi kabul etti"),
            Triple("20:01", "BirGün", "Erdoğan, AYM Başkanı İnce ile Külliye'de görüştü"),
            Triple("20:02", "Sabah", "Başkan Erdoğan, AYM Başkanı İnce’yi kabul etti"),
            Triple("20:02", "Yeni Şafak", "Cumhurbaşkanı Erdoğan Külliye'de Anayasa Mahkemesi Başkanı İnce'yi kabul etti"),
        ).isEmpty())
    }
}
