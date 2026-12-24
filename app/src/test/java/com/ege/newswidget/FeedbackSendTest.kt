package com.ege.newswidget

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

/** Stands in for Firestore with the same rules: create once, identical repeat allowed, anything else refused. */
private class RulesStore(var refuseAll: Boolean = false, var loseAnswer: Boolean = false) : FeedbackStore {
    val docs = HashMap<String, Pair<String, String>>()
    private fun denied() = FirebaseFirestoreException("denied", Code.PERMISSION_DENIED)
    override suspend fun create(id: String, data: Map<String, Any>) {
        if (refuseAll || id in docs) throw denied()
        docs[id] = data["k"] as String to data["m"] as String
        if (loseAnswer) delay(60_000)  // stored, but the answer never comes back
    }
    override suspend fun confirm(id: String, kind: String, message: String) {
        if (refuseAll || docs[id] != (kind to message)) throw denied()
    }
}

class FeedbackSendTest {
    private val id = UUID.fromString("0b8f3a3e-6f1d-4c2a-9d7e-2f4b1c9a7e10")

    @Test fun twoRefusalsAreNotSent() = runBlocking {
        val store = RulesStore(refuseAll = true)
        assertEquals(FeedbackResult.FAILED, submitFeedback(false, "Widget boş kaldı", id, store))
        assertEquals(FeedbackResult.FAILED, submitFeedback(false, "Widget boş kaldı", id, store))
        assertEquals(0, store.docs.size)
    }

    @Test fun lostAnswerIsConfirmedOnRetryWithoutADuplicate() = runBlocking {
        val store = RulesStore(loseAnswer = true)
        assertEquals(FeedbackResult.FAILED, submitFeedback(true, "Bildirim gelmedi", id, store, timeoutMs = 200))
        store.loseAnswer = false
        assertEquals(FeedbackResult.SENT, submitFeedback(true, "Bildirim gelmedi", id, store))
        assertEquals(mapOf(id.toString() to ("issue" to "Bildirim gelmedi")), store.docs)
    }

    @Test fun refusalKeepsTheSameIdUsableForTheNextTry() = runBlocking {
        val store = RulesStore(refuseAll = true)
        assertEquals(FeedbackResult.FAILED, submitFeedback(false, "Öneri", id, store))
        store.refuseAll = false  // for example App Check passes on the next try
        assertEquals(FeedbackResult.SENT, submitFeedback(false, "Öneri", id, store))
        assertEquals(1, store.docs.size)
    }

    @Test fun anotherMessageUnderAnExistingIdIsNotSent() = runBlocking {
        val store = RulesStore()
        assertEquals(FeedbackResult.SENT, submitFeedback(false, "İlk metin", id, store))
        assertEquals(FeedbackResult.FAILED, submitFeedback(false, "Başka metin", id, store))
        assertEquals("İlk metin", store.docs[id.toString()]!!.second)
    }
}
