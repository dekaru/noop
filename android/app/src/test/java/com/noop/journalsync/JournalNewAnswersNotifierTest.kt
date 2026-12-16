package com.noop.journalsync

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ZJS-2601 — unit tests for the new-answers notification: pure decision, once-per-sync firing,
 * and the exact visible text. The Android notification call itself mirrors JournalPendingNotifier.
 */
class JournalNewAnswersNotifierTest {

    @Test
    fun n0DoesNotNotify() {
        assertFalse(shouldNotifyNewAnswers(0))
        assertFalse(shouldNotifyNewAnswers(-1))
        assertFalse(JournalNewAnswersNotifier.shouldNotify(0))

        val events = mutableListOf<Int>()
        assertFalse(JournalNewAnswersNotifier.notifyIfNewAnswers(0) { events.add(it) })
        assertTrue(events.isEmpty())
    }

    @Test
    fun n3NotifiesOnceWithCorrectText() {
        val events = mutableListOf<Int>()
        assertTrue(JournalNewAnswersNotifier.notifyIfNewAnswers(3) { events.add(it) })
        assertEquals(listOf(3), events)

        // The Spanish values-es plural template for quantity=other renders exactly this text.
        val spanishPlural = "Journal: %1\$d respuestas nuevas de Marcos"
        assertEquals(
            "Journal: 3 respuestas nuevas de Marcos",
            JournalNewAnswersNotifier.formatText(spanishPlural, 3),
        )
    }

    @Test
    fun resyncWithoutNewAnswersDoesNotRenotify() = runBlocking {
        val api = FakeApi()
        val store = FakeStore()
        val runner = JournalSyncRunner(api, store)
        val events = mutableListOf<Int>()

        api.answerResults.addLast(
            pageOf(
                answer(1),
                answer(2, question = "Did you feel stressed?"),
                answer(3, question = "Did you go to bed early?"),
            ),
        )
        val first = runner.run() as SyncOutcome.Success
        JournalNewAnswersNotifier.notifyIfNewAnswers(first.newAnswers) { events.add(it) }
        assertEquals(3, first.newAnswers)
        assertEquals(listOf(3), events)

        // Re-sync of the same answers: upsert happens, but none are new -> no second notification.
        api.answerResults.addLast(
            pageOf(
                answer(1),
                answer(2, question = "Did you feel stressed?"),
                answer(3, question = "Did you go to bed early?"),
            ),
        )
        val second = runner.run() as SyncOutcome.Success
        JournalNewAnswersNotifier.notifyIfNewAnswers(second.newAnswers) { events.add(it) }
        assertEquals(0, second.newAnswers)
        assertEquals(listOf(3), events)
        Unit
    }
}
