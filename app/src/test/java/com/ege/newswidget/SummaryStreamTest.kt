package com.ege.newswidget

import com.google.firebase.ai.type.FinishReason
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SummaryStreamTest {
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
