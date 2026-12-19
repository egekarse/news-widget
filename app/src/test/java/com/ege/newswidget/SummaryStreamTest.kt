package com.ege.newswidget

import com.google.firebase.ai.type.FinishReason
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SummaryStreamTest {
    @Test fun unmarkedParagraphStillRendersAsThreePoints() {
        val lines = listOf("İstanbul’daki asayiş denetiminde 1.160 kişi gözaltına alındı.",
            "Aralarında aranan 733 kişi vardı.", "Polis 13 ruhsatsız tabanca buldu.")
        val expected = lines.joinToString("\n") { "• $it" }
        assertEquals(expected, AiSummary.formatted(lines.joinToString(" ")))
        assertEquals(expected, AiSummary.formatted(expected))
        assertEquals(expected, AiSummary.formatted("1. " + lines.joinToString("\n- ")))
        assertNull(AiSummary.formatted(lines.first()))
        assertNull(AiSummary.formatted(lines.joinToString("\n") { lines.first() }))
        assertTrue(AiSummary.bulletPrompt("Turkish").contains("olayın adını"))
    }

    @Test fun rendersBeforeEndAndCollectsSplitBullets() = runBlocking {
        val updates = mutableListOf<String>()
        val full = AiSummary.assemble(flow {
            emit(AiSummary.Part("• Kurul"))
            assertEquals("• Kurul", updates.single())
            emit(AiSummary.Part(" kararını açıkladı.\n• Yeni"))
            emit(AiSummary.Part(" tarife yarın başlıyor.", FinishReason.STOP))
        }) { updates += it }
        assertEquals("• Kurul kararını açıkladı.\n• Yeni tarife yarın başlıyor.", full)
        assertEquals(full, updates.last())
    }

    @Test fun rejectsUnfinishedAndBlockedOutput() = runBlocking {
        for (reason in listOf(null, FinishReason.SAFETY, FinishReason.MAX_TOKENS)) {
            val partial = flowOf(AiSummary.Part("• Kurul kararını henüz açıklama"), AiSummary.Part("", reason))
            assertNull(AiSummary.assemble(partial) {})
        }
    }
}
