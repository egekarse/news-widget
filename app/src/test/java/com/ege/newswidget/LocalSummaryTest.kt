package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class LocalSummaryTest {
    private val paragraphs = listOf(
        "Merkez Bankası politika faizini yüzde 45'ten yüzde 42,5'e indirdi. Karar piyasa beklentisiyle uyumlu oldu.",
        "Banka açıklamasında enflasyonun ana eğiliminin gerilediğini belirtti. Kurul, faiz kararlarını veri akışına göre vereceğini söyledi.",
        "Ayrıca toplantıya katılan üyelerin isimleri paylaşılmadı. Haberin devamı için tıklayın.",
        "Ekonomistler bir sonraki toplantıda da faiz indirimi bekliyor. Dolar kuru karar sonrası yatay seyretti.",
    )

    @Test fun picksTheLeadAndKeepsOrder() {
        val text = LocalSummary.of("Merkez Bankası faizi indirdi", paragraphs)!!
        val lines = text.lines()
        assertTrue(lines.size in 3..4)
        assertTrue(lines.all { it.startsWith("• ") })
        assertTrue(lines.first().contains("politika faizini"))
        val order = lines.map { line -> paragraphs.joinToString(" ").indexOf(line.removePrefix("• ")) }
        assertEquals(order.sorted(), order)
        assertFalse(text.contains("tıklayın"))
        assertFalse(text.contains("Ayrıca"))
    }

    @Test fun refusesShortText() {
        assertNull(LocalSummary.of("Başlık", listOf("Tek cümlelik kısa bir haber metni burada yer alıyor.")))
    }
}
